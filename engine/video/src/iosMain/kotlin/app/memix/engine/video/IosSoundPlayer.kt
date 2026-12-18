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
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.darwin.NSObject

/**
 * Plays single sounds with one `AVAudioPlayer` (the sounds sheet's previews; pause, resume and the position for the Sounds screen's waveform), the
 * same contract as Android's `Media3SoundPlayer`: one sound at a time, [playing] and [paused] never both set, an ended, stopped or failed sound clears both.
 * Previews use the playback category so they are heard with the ring/silent switch on, like Android's music stream (P7-06a owns the editor's audio
 * session and may move this). Main thread only. [close] releases the player.
 */
internal class IosSoundPlayer(private val logger: Logger) : SoundPlayer {
    private val mutablePlaying = MutableStateFlow<MediaRef?>(null)
    override val playing: StateFlow<MediaRef?> = mutablePlaying.asStateFlow()
    private val mutablePaused = MutableStateFlow<MediaRef?>(null)
    override val paused: StateFlow<MediaRef?> = mutablePaused.asStateFlow()
    private val mutableFailures = MutableSharedFlow<MediaRef>(extraBufferCapacity = 1)
    override val failures: Flow<MediaRef> = mutableFailures.asSharedFlow()

    private var player: AVAudioPlayer? = null

    // AVAudioPlayer keeps its delegate weakly, so this object is held here.
    private val delegate = object : NSObject(), AVAudioPlayerDelegateProtocol {
        override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
            clearState()
            deactivateSession()
        }

        override fun audioPlayerDecodeErrorDidOccur(player: AVAudioPlayer, error: platform.Foundation.NSError?) {
            logger.error(TAG, "Sound preview failed to decode")
            (mutablePlaying.value ?: mutablePaused.value)?.let { mutableFailures.tryEmit(it) }
            clearState()
        }
    }

    // The player is made per sound (AVAudioPlayer has one file for life), so there is nothing to keep warm but the session.
    override fun warmUp() {
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
    }

    override fun play(sound: MediaRef) {
        val file = sound.cachedCopyPath?.let { IosAppFiles.existingFile(it) }
        val next = file?.let { AVAudioPlayer(contentsOfURL = it, error = null) }
        releasePlayer()
        if (next == null || !startPlaying(next)) {
            logger.error(TAG, "Sound preview could not start")
            mutableFailures.tryEmit(sound)
            clearState()
            return
        }
        player = next
        mutablePaused.value = null
        mutablePlaying.value = sound
    }

    private fun startPlaying(next: AVAudioPlayer): Boolean {
        warmUp()
        AVAudioSession.sharedInstance().setActive(true, error = null)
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
        deactivateSession()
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

    // Other apps' music was paused when the session went active; this lets it resume. (P7-06a owns the audio session once the editor plays sound.)
    private fun deactivateSession() {
        AVAudioSession.sharedInstance().setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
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
