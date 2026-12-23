package app.memix.engine.video

import app.memix.core.domain.voiceover.VoiceRoute
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionMediaServicesWereResetNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothA2DP
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVAudioSessionPortBluetoothA2DP
import platform.AVFAudio.AVAudioSessionPortBluetoothHFP
import platform.AVFAudio.AVAudioSessionPortBluetoothLE
import platform.AVFAudio.AVAudioSessionPortDescription
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.currentRoute
import platform.AVFAudio.outputLatency
import platform.AVFAudio.outputVolume
import platform.AVFAudio.setActive
import platform.AVFAudio.AVAudioSessionPortBuiltInReceiver
import platform.AVFAudio.AVAudioSessionPortBuiltInSpeaker
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create

/** What a holder of the audio session does with it; a louder use wins while several are held. */
internal enum class SessionUse {
    /** A muted preview that must never interrupt the user's music. */
    AMBIENT,

    /** Sound the user chose to hear: heard with the silent switch on, other apps' audio paused while it plays. */
    PLAYBACK,

    /** A voiceover take: the microphone is open and the project's sound still plays. */
    RECORD,
}

/**
 * The one owner of the app's `AVAudioSession` (P7-06a). Everything that plays or records takes a [Lease] for as long as it needs the session and gives it back
 * when done: the editor's preview, the sounds sheet's previews, the Exported screen's player, the template preview and the voiceover recorder. The owner derives the
 * category from the leases held, so no two of them fight over it:
 * - **Playback** by default. Unlike the default category it is not muted by the ring/silent switch, so the editor preview, a sound preview and the result
 *   player are heard with the switch on, like Android's media stream.
 * - **Play and record** only while a [SessionUse.RECORD] lease is held (the project keeps playing in the headphones, and a Bluetooth headset is used for
 *   playback only: no hands-free profile, so the phone's own microphone records). It goes back to playback when the take ends.
 * - **Ambient** while only a muted template preview is held, which mixes with the user's music.
 * - With no lease left the session is deactivated with `notifyOthersOnDeactivation`, so another app's music resumes after a sound preview and after leaving the editor.
 *
 * Taking a lease sets the category on the spot (cheap) but does not activate the session: `AVPlayer` and `AVAudioPlayer` activate it when they start playing,
 * which is when the user's music should pause. Activation and deactivation can block while the hardware route changes, so they run on a serial queue of their own,
 * never on the main thread; [activateForRecording] waits for it. Main thread only, except the queue's own blocks.
 */
@OptIn(ExperimentalForeignApi::class)
internal object IosAudioSession {
    private val leases = ArrayList<Lease>()
    private val queue = dispatch_queue_create("app.memix.audio-session", null)
    private var appliedUse: SessionUse? = null

    // Bumped by every acquire and close: a deactivation queued before one of them is stale (a new lease took the session meanwhile) and gives up.
    @kotlin.concurrent.Volatile
    private var generation = 0L

    private val mutableEvents = MutableSharedFlow<SessionEvent>(extraBufferCapacity = EVENT_BUFFER)

    /** What the system did to the session: an interruption began (a call, Siri, an alarm), or the media services were reset. Emitted on the main thread. */
    val events: SharedFlow<SessionEvent> = mutableEvents.asSharedFlow()

    init {
        // One observer each for the life of the app: the owner is the only place that listens to the session.
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(AVAudioSessionInterruptionNotification, null, NSOperationQueue.mainQueue) { note ->
            val type = (note?.userInfo?.get(AVAudioSessionInterruptionTypeKey) as? Number)?.toLong()
            if (type == AVAudioSessionInterruptionTypeBegan.toLong()) mutableEvents.tryEmit(SessionEvent.INTERRUPTED)
        }
        center.addObserverForName(AVAudioSessionMediaServicesWereResetNotification, null, NSOperationQueue.mainQueue) { _ ->
            // The category and the leases' effect are gone with the media services: set them again.
            appliedUse = null
            apply()
            mutableEvents.tryEmit(SessionEvent.MEDIA_SERVICES_RESET)
        }
    }

    /** A claim on the session; [close] gives it back, and closing twice does nothing. Main thread only. */
    class Lease internal constructor(internal val use: SessionUse) : AutoCloseable {
        private var open = true

        override fun close() {
            if (!open) return
            open = false
            leases.remove(this)
            generation++
            apply()
        }
    }

    /** Takes the session for [use]; the category follows at once. */
    fun acquire(use: SessionUse): Lease {
        val lease = Lease(use)
        leases += lease
        generation++
        apply()
        return lease
    }

    /**
     * Makes the session active with the record category, off the main thread. False when the system refuses (a call, or another app holds the microphone). Needs a
     * [SessionUse.RECORD] lease to be held first.
     */
    suspend fun activateForRecording(): Boolean = suspendCancellableCoroutine { continuation ->
        dispatch_async(queue) {
            val activated = AVAudioSession.sharedInstance().setActive(true, error = null)
            continuation.resume(activated)
        }
    }

    /**
     * Makes the session active, on the main thread, right before a player starts: the player would do it itself, but the user's music must pause for sound they
     * chose, never earlier. A few milliseconds when the route is already up; refused (and ignored) while a call holds the audio.
     */
    fun activateForPlayback() {
        AVAudioSession.sharedInstance().setActive(true, error = null)
    }

    /** Where the project's sound goes now, for deciding whether the preview plays silent while a take records. */
    fun route(): VoiceRoute {
        val outputs = AVAudioSession.sharedInstance().currentRoute.outputs.filterIsInstance<AVAudioSessionPortDescription>().map { it.portType }
        return when {
            outputs.any { it in BLUETOOTH_PORTS } -> VoiceRoute.BLUETOOTH
            outputs.any { it != AVAudioSessionPortBuiltInSpeaker && it != AVAudioSessionPortBuiltInReceiver } -> VoiceRoute.HEADPHONES
            else -> VoiceRoute.PHONE_SPEAKER
        }
    }

    /** How long sound takes from the player to the ear on the current route, µs: a speaker is a few ms, Bluetooth about 200. */
    fun outputLatencyUs(): Long = (AVAudioSession.sharedInstance().outputLatency * MICROS_PER_SECOND).toLong().coerceAtLeast(0L)

    /** The volume the buttons set, 0 to 1, read with the playback category but without activating, so the user's music isn't paused by a look at the volume. */
    fun outputVolume(): Float {
        if (leases.isEmpty()) setCategory(SessionUse.PLAYBACK)
        return AVAudioSession.sharedInstance().outputVolume
    }

    private fun apply() {
        val wanted = leases.maxByOrNull { it.use.ordinal }?.use
        if (wanted == null) return deactivate()
        if (wanted != appliedUse) setCategory(wanted)
    }

    // Runs on the main thread, also while the session is active (a take starting, a template preview unmuted): the system re-routes then, which can take a
    // few milliseconds, once per change of use.
    private fun setCategory(use: SessionUse) {
        val session = AVAudioSession.sharedInstance()
        when (use) {
            SessionUse.AMBIENT -> session.setCategory(AVAudioSessionCategoryAmbient, error = null)
            SessionUse.PLAYBACK -> session.setCategory(AVAudioSessionCategoryPlayback, error = null)
            SessionUse.RECORD -> session.setCategory(
                AVAudioSessionCategoryPlayAndRecord,
                AVAudioSessionModeDefault,
                AVAudioSessionCategoryOptionDefaultToSpeaker or AVAudioSessionCategoryOptionAllowBluetoothA2DP,
                error = null,
            )
        }
        appliedUse = use
    }

    // Refused while a player of ours still plays (which is fine: the last lease to close asks again); the system's answer is not needed. A lease taken after
    // this was queued makes it stale: it must not deactivate a session somebody holds again.
    private fun deactivate() {
        appliedUse = null
        val queuedAt = generation
        dispatch_async(queue) {
            if (generation != queuedAt) return@dispatch_async
            AVAudioSession.sharedInstance().setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
        }
    }

    private val BLUETOOTH_PORTS = setOf(AVAudioSessionPortBluetoothA2DP, AVAudioSessionPortBluetoothHFP, AVAudioSessionPortBluetoothLE)
    private const val MICROS_PER_SECOND = 1_000_000.0
    private const val EVENT_BUFFER = 4
}

/** What [IosAudioSession.events] tells a player. */
internal enum class SessionEvent { INTERRUPTED, MEDIA_SERVICES_RESET }

/**
 * A playback lease kept only while sound plays: [hold] takes it (and activates the session) right before a player starts, [release] gives it back after
 * [RELEASE_AFTER_MS], so a pause, a scrub or a loop doesn't toggle the session and the user's music comes back once the editor has been idle. Android gives up
 * audio focus on pause the same way. Main thread only; [scope] must run on it.
 */
internal class PlaybackHold(private val scope: CoroutineScope) {
    private var lease: IosAudioSession.Lease? = null
    private var pendingRelease: Job? = null

    fun hold() {
        pendingRelease?.cancel()
        pendingRelease = null
        if (lease == null) lease = IosAudioSession.acquire(SessionUse.PLAYBACK)
        IosAudioSession.activateForPlayback()
    }

    fun release() {
        if (lease == null || pendingRelease != null) return
        pendingRelease = scope.launch {
            delay(RELEASE_AFTER_MS)
            closeNow()
        }
    }

    fun closeNow() {
        pendingRelease?.cancel()
        pendingRelease = null
        lease?.close()
        lease = null
    }

    private companion object {
        const val RELEASE_AFTER_MS = 3_000L
    }
}
