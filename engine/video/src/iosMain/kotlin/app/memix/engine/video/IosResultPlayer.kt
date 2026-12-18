package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.video.ResultPlayer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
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
 * playback audio category, so the silent switch doesn't mute a video the user chose to play. A phone call or another app's audio that interrupts it
 * leaves it paused. Main thread only. The notification observers capture only the player and the state, never this object, and are removed in [close].
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosResultPlayer(location: String, logger: Logger) : ResultPlayer {
    /** What the surface draws. */
    val player = AVPlayer()

    private val mutablePlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = mutablePlaying

    private val observers = ArrayList<NSObjectProtocol>()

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
            val center = NSNotificationCenter.defaultCenter
            observers += center.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ ->
                avPlayer.seekToTime(microsToCMTime(0L))
                playing.value = false
            }
            // A call or another app's audio pauses the player itself; the play disc must come back.
            observers += center.addObserverForName(AVAudioSessionInterruptionNotification, null, NSOperationQueue.mainQueue) { _ -> playing.value = false }
            // The system changes the rate too (AirPods taken out, the control centre): the play disc follows what the player really does.
            observers += center.addObserverForName(AVPlayerRateDidChangeNotification, avPlayer, NSOperationQueue.mainQueue) { _ -> playing.value = avPlayer.rate > 0f }
        }
    }

    override fun togglePlayback() {
        if (player.currentItem == null) return
        if (mutablePlaying.value) return pause()
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
        AVAudioSession.sharedInstance().setActive(true, error = null)
        player.play()
        mutablePlaying.value = true
    }

    override fun pause() {
        player.pause()
        mutablePlaying.value = false
    }

    override fun close() {
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observers.clear()
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        mutablePlaying.value = false
        // Lets other apps' audio come back; refused while another player of ours still plays, which is fine.
        AVAudioSession.sharedInstance().setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
    }

    private fun urlOf(location: String): NSURL? = when {
        location.startsWith("file:") -> NSURL.URLWithString(location)
        location.startsWith("/") -> NSURL.fileURLWithPath(location)
        else -> null
    }
}
