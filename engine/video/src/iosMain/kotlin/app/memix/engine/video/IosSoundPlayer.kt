@file:OptIn(ExperimentalForeignApi::class)

package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.sound.SoundPlayer
import app.memix.core.model.project.MediaRef
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.darwin.NSObject

/**
 * Plays single sounds with one `AVAudioPlayer` (the sounds sheet's previews; pause, resume and the position for the Sounds screen's waveform), the
 * same contract as Android's `Media3SoundPlayer`: one sound at a time, [playing] and [paused] never both set, an ended, stopped or failed sound clears both.
 * Previews hold a playback lease of [IosAudioSession] while a sound is loaded, so they are heard with the ring/silent switch on, like Android's music stream,
 * and another app's music resumes when the sound stops. Main thread only. [close] releases the player and the lease.
 */
internal class IosSoundPlayer(private val logger: Logger) : SoundPlayer {
    private val mutablePlaying = MutableStateFlow<MediaRef?>(null)
    override val playing: StateFlow<MediaRef?> = mutablePlaying.asStateFlow()
    private val mutablePaused = MutableStateFlow<MediaRef?>(null)
    override val paused: StateFlow<MediaRef?> = mutablePaused.asStateFlow()
    private val mutableFailures = MutableSharedFlow<MediaRef>(extraBufferCapacity = 1)
    override val failures: Flow<MediaRef> = mutableFailures.asSharedFlow()

    private var player: AVAudioPlayer? = null
    private var sessionLease: IosAudioSession.Lease? = null

    // AVAudioPlayer keeps its delegate weakly, so this object is held here.
    private val delegate = object : NSObject(), AVAudioPlayerDelegateProtocol {
        override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
            clearState()
            releaseSession()
        }

        override fun audioPlayerDecodeErrorDidOccur(player: AVAudioPlayer, error: platform.Foundation.NSError?) {
            logger.error(TAG, "Sound preview failed to decode")
            (mutablePlaying.value ?: mutablePaused.value)?.let { mutableFailures.tryEmit(it) }
            clearState()
            releaseSession()
        }
    }

    // The player is made per sound (AVAudioPlayer has one file for life), so there is nothing to keep warm but the session.
    override fun warmUp() {
        if (sessionLease == null) sessionLease = IosAudioSession.acquire(SessionUse.PLAYBACK)
    }

    override fun play(sound: MediaRef) {
        val file = sound.cachedCopyPath?.let { IosAppFiles.existingFile(it) }
        val next = file?.let { AVAudioPlayer(contentsOfURL = it, error = null) }
        releasePlayer()
        if (next == null || !startPlaying(next)) {
            logger.error(TAG, "Sound preview could not start")
            mutableFailures.tryEmit(sound)
            clearState()
            releaseSession()
            return
        }
        player = next
        mutablePaused.value = null
        mutablePlaying.value = sound
    }

    private fun startPlaying(next: AVAudioPlayer): Boolean {
        warmUp()
        // The user's music pauses now, for the sound they chose.
        IosAudioSession.activateForPlayback()
        next.delegate = delegate
        return next.prepareToPlay() && next.play()
    }

    override fun pause() {
        val sound = mutablePlaying.value ?: return
        player?.pause()
        // Paused first, so a reader never sees the sound in neither.
        mutablePaused.value = sound
        mutablePlaying.value = null
    }

    override fun resume() {
        val sound = mutablePaused.value ?: return
        player?.play()
        mutablePaused.value = null
        mutablePlaying.value = sound
    }

    override fun stop() {
        releasePlayer()
        clearState()
        releaseSession()
    }

    override fun positionUs(): Long {
        if (mutablePlaying.value == null && mutablePaused.value == null) return 0L
        return ((player?.currentTime ?: 0.0) * MICROS_PER_SECOND).toLong()
    }

    override fun close() = stop()

    private fun releasePlayer() {
        player?.stop()
        player?.delegate = null
        player = null
    }

    // Other apps' music was paused when the player started; giving the lease back lets the owner end the session so it resumes.
    private fun releaseSession() {
        sessionLease?.close()
        sessionLease = null
    }

    private fun clearState() {
        mutablePlaying.value = null
        mutablePaused.value = null
    }

    private companion object {
        const val TAG = "MemixSounds"
        const val MICROS_PER_SECOND = 1_000_000.0
    }
}
