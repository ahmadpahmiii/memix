package app.memix.engine.video

import app.memix.core.domain.voiceover.VoiceRoute
import kotlin.coroutines.resume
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

    /** A claim on the session; [close] gives it back, and closing twice does nothing. Main thread only. */
    class Lease internal constructor(internal val use: SessionUse) : AutoCloseable {
        private var open = true

        override fun close() {
            if (!open) return
            open = false
            leases.remove(this)
            apply()
        }
    }

    /** Takes the session for [use]; the category follows at once. */
    fun acquire(use: SessionUse): Lease {
        val lease = Lease(use)
        leases += lease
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

    // Refused while a player of ours still plays (which is fine: the last lease to close asks again); the system's answer is not needed.
    private fun deactivate() {
        appliedUse = null
        dispatch_async(queue) {
            AVAudioSession.sharedInstance().setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
        }
    }

    private val BLUETOOTH_PORTS = setOf(AVAudioSessionPortBluetoothA2DP, AVAudioSessionPortBluetoothHFP, AVAudioSessionPortBluetoothLE)
    private const val MICROS_PER_SECOND = 1_000_000.0
}
