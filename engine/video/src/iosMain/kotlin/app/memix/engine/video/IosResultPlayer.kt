package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.video.ResultPlayer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerActionAtItemEndPause
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerRateDidChangeNotification
import platform.AVFoundation.rate
import platform.AVFoundation.actionAtItemEnd
import platform.AVFoundation.currentItem
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.darwin.NSObjectProtocol

private const val TAG = "MemixExport"

/**
 * Plays the exported file once with sound (the Exported screen, P1-12), the iOS twin of `Media3ResultPlayer`: an `AVPlayer` on the file, prepared paused so its
 * first frame shows behind the play disc, back at the start and paused when it ends. [location] is the absolute path or `file:` URL of the export. Takes the
 * playback lease of [IosAudioSession] while it plays (given back about 3 s after a pause or the end), so the silent switch doesn't mute a video the user chose to play, and gives it back in [close], which lets other apps' audio come back. A phone call or another app's audio that interrupts it
 * leaves it paused. Main thread only. The notification observers capture only the player and the state, never this object, and are removed in [close].
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosResultPlayer(location: String, logger: Logger) : ResultPlayer {
    /** What the surface draws. */
    val player = AVPlayer()

    private val mutablePlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = mutablePlaying

    private val observers = ArrayList<NSObjectProtocol>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sessionHold = PlaybackHold(scope)

    init {
        val url = urlOf(location)
        if (url == null) {
            logger.error(TAG, "The exported video's location isn't a file: it can't be played")
        } else {
            val item = AVPlayerItem(uRL = url)
            player.actionAtItemEnd = AVPlayerActionAtItemEndPause
            player.replaceCurrentItemWithPlayerItem(item)
            val avPlayer = player
            val playing = mutablePlaying
            val hold = sessionHold
            val center = NSNotificationCenter.defaultCenter
            observers += center.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ ->
                avPlayer.seekToTime(microsToCMTime(0L))
                playing.value = false
                hold.release()
            }
            // A call or another app's audio pauses the player itself; the play disc must come back. The session owner is the one place that hears the interruption.
            scope.launch {
                IosAudioSession.events.collect {
                    avPlayer.pause()
                    playing.value = false
                    sessionHold.release()
                }
            }
            // The system changes the rate too (AirPods taken out, the control centre): the play disc follows what the player really does.
            observers += center.addObserverForName(AVPlayerRateDidChangeNotification, avPlayer, NSOperationQueue.mainQueue) { _ -> playing.value = avPlayer.rate > 0f }
        }
    }

    override fun togglePlayback() {
        if (player.currentItem == null) return
        if (mutablePlaying.value) return pause()
        sessionHold.hold()
        player.play()
        mutablePlaying.value = true
    }

    override fun pause() {
        player.pause()
        mutablePlaying.value = false
        sessionHold.release()
    }

    override fun close() {
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observers.clear()
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        mutablePlaying.value = false
        // Lets other apps' audio come back (the owner keeps the session while another player of ours still holds it).
        scope.cancel()
        sessionHold.closeNow()
    }

    private fun urlOf(location: String): NSURL? = when {
        location.startsWith("file:") -> NSURL.URLWithString(location)
        location.startsWith("/") -> NSURL.fileURLWithPath(location)
        else -> null
    }
}
