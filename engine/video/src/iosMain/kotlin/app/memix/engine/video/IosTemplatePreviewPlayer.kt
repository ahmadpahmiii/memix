package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.domain.template.TemplatePreviewPlayers
import app.memix.core.domain.template.TemplatePreviewState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerActionAtItemEndPause
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.actionAtItemEnd
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.muted
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.rate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.darwin.NSObjectProtocol

private const val TAG = "MemixTemplates"
private const val ITEM_WATCH_MS = 100L
private const val MILLIS_PER_SECOND_US = 1_000L

/** Opens the Template screen's previews (P4-05a on iOS): each file is read through one on-disk cache, so a preview that has played once plays offline. */
internal class IosTemplatePreviewPlayers(private val logger: Logger) : TemplatePreviewPlayers {
    private val cache = TemplatePreviewCache(logger)

    override fun open(url: String, startPlaying: Boolean, startPositionMs: Long): TemplatePreviewPlayer =
        IosTemplatePreviewPlayer(url, startPlaying, startPositionMs, cache, logger)
}

/**
 * One preview, the iOS twin of `Media3TemplatePreviewPlayer`: muted, [TemplatePreviewPlayer.LOOP_COUNT] plays, then paused on the first frame. The file comes
 * from [TemplatePreviewCache] (downloaded once, kept, played from disk), so until it has arrived the state says "not playing yet" and the screen keeps the
 * poster; a file that can't be fetched and was never played before is a failure, which keeps the poster for good. Main thread only. The end observer captures
 * only the player and the counters, never this object, and is removed in [close].
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosTemplatePreviewPlayer(
    private val url: String,
    startPlaying: Boolean,
    private val startPositionMs: Long,
    private val cache: TemplatePreviewCache,
    private val logger: Logger,
) : TemplatePreviewPlayer {
    /** What the surface draws; it has no picture until the file has arrived. */
    val player = AVPlayer()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(TemplatePreviewState(playing = startPlaying))
    override val state: StateFlow<TemplatePreviewState> = mutableState

    private var endObserver: NSObjectProtocol? = null
    private var sessionLease: IosAudioSession.Lease? = null
    private var wantsToPlay = startPlaying
    private val plays = PlayCounter()

    init {
        // Muted from the first frame; Ambient so a muted preview never interrupts the user's music.
        player.muted = true
        player.actionAtItemEnd = AVPlayerActionAtItemEndPause
        sessionLease = IosAudioSession.acquire(SessionUse.AMBIENT)
        scope.launch { open() }
    }

    private suspend fun open() {
        val file = cache.cachedFile(url) ?: cache.fetch(url)
        if (file == null) return fail("the preview isn't on the phone and couldn't be fetched")
        val item = AVPlayerItem(uRL = file)
        player.replaceCurrentItemWithPlayerItem(item)
        val avPlayer = player
        val counter = plays
        endObserver = NSNotificationCenter.defaultCenter.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ ->
            counter.finished++
            avPlayer.seekToTime(microsToCMTime(0L))
            if (counter.finished < TemplatePreviewPlayer.LOOP_COUNT) avPlayer.play() else avPlayer.pause()
        }
        if (startPositionMs > 0) player.seekToTime(microsToCMTime(startPositionMs * MILLIS_PER_SECOND_US))
        if (wantsToPlay) playAudibly()
        watch(item)
    }

    private var watchJob: Job? = null

    // No KVO: a 10 Hz look at the item while there is something to see (it can't show a picture yet, or it plays); it stops once the item is ready and paused,
    // and togglePlayback starts it again.
    private fun watch(item: AVPlayerItem) {
        watchJob?.cancel()
        watchJob = scope.launch {
            while (true) {
                val status = item.status
                if (status == AVPlayerItemStatusFailed) return@launch fail("the player item failed: ${item.error?.localizedDescription}")
                val playing = player.rate > 0f
                mutableState.update { it.copy(playing = playing, firstFrameShown = it.firstFrameShown || status == AVPlayerItemStatusReadyToPlay) }
                // Between two loops the rate is zero for an instant while the player is still wanted playing.
                val settled = !playing && !wantsToPlay && status == AVPlayerItemStatusReadyToPlay
                if (plays.finished >= TemplatePreviewPlayer.LOOP_COUNT) {
                    mutableState.update { it.copy(playing = false) }
                    return@launch
                }
                if (settled) return@launch
                delay(ITEM_WATCH_MS)
            }
        }
    }

    override fun togglePlayback() {
        if (player.currentItem == null) return
        if (player.rate > 0f) return pause()
        if (plays.finished >= TemplatePreviewPlayer.LOOP_COUNT) plays.finished = 0
        wantsToPlay = true
        playAudibly()
        player.currentItem?.let(::watch)
    }

    // The session is taken for the sound only while the preview is unmuted; a muted one is ambient and never pauses the user's music.
    private fun playAudibly() {
        if (!mutableState.value.muted) IosAudioSession.activateForPlayback()
        player.play()
    }

    override fun pause() {
        wantsToPlay = false
        player.pause()
        mutableState.update { it.copy(playing = false) }
    }

    override fun positionMs(): Long = if (player.currentItem == null) startPositionMs else cmTimeToMicros(player.currentTime()) / MILLIS_PER_SECOND_US

    override fun toggleMuted() {
        val muted = !mutableState.value.muted
        // The session takes the sound's side only while there is sound: the new lease is taken before the old one is given back, so the session never lapses between them.
        val next = IosAudioSession.acquire(if (muted) SessionUse.AMBIENT else SessionUse.PLAYBACK)
        sessionLease?.close()
        sessionLease = next
        if (!muted && player.rate > 0f) IosAudioSession.activateForPlayback()
        player.muted = muted
        mutableState.update { it.copy(muted = muted) }
    }

    override fun close() {
        scope.cancel()
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = null
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        mutableState.update { it.copy(playing = false) }
        sessionLease?.close()
        sessionLease = null
    }

    private fun fail(reason: String) {
        logger.error(TAG, "A template preview couldn't play: $reason")
        mutableState.update { it.copy(playing = false, failed = true) }
    }

    /** How many plays have ended; shared with the end observer, which must not hold this player. */
    private class PlayCounter {
        var finished = 0
    }
}
