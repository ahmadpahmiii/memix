package app.memix.feature.photoeditor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import app.memix.core.ui.scene.SceneBitmap
import app.memix.core.ui.scene.SceneImageSource
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The moving stickers of the open canvas (P4-12b, spec docs/ux/specs/P4-12-stickers-in-video.md → Photo editor changes): one clock for the editor, and for each animated
 * sticker file a loop that shows the frame the clock says, decoded at the size it is drawn at. The frame is a pure function of the clock ([positionUs]), never of how many
 * redraws happened, so a slow phone skips frames instead of slowing the loop, and the GIF export (drawn at the same frame times) matches the canvas.
 *
 * The clock starts at 0 when the editor opens and again whenever a new animated file joins the canvas (spec: "starting at frame 0 when the layer lands"). [playing] false
 * (the Pause control, or the system's "remove animations" at open) freezes the clock and the frames where they are. What the scene draws reads [frameOf] in the draw phase, so a
 * new frame redraws only the scene. Lives with the editor screen; [release] closes the decoders.
 */
@Stable
internal class StickerAnimations(private val source: SceneImageSource, private val scope: CoroutineScope) {
    /** Whether the loops are running; the Pause / Play control flips it. */
    var playing by mutableStateOf(true)
        private set

    // Counts clock restarts, so a paused loop notices that the frame to show has changed.
    private var restarts by mutableIntStateOf(0)

    // Counts growths of a sticker's drawn size, so a paused loop decodes its frame again at the new size (a pinch-enlarge must not leave it blurry).
    private var enlargements by mutableIntStateOf(0)
    private val frames = mutableStateMapOf<String, SceneBitmap>()
    private val loops = HashMap<String, Loop>()
    private var elapsedBeforeUs = 0L
    private var resumedAt: TimeMark? = TimeSource.Monotonic.markNow()

    private class Loop(var longSidePx: Int) {
        lateinit var job: Job
    }

    /** The frame of the animated sticker [path] to draw now, or null before the first one is decoded (the scene then draws the file's first frame). */
    fun frameOf(path: String): SceneBitmap? = frames[path]

    /** Where the clock stands, µs: the time the editor has been playing, from its last restart. */
    fun positionUs(): Long = elapsedBeforeUs + (resumedAt?.elapsedNow()?.inWholeMicroseconds ?: 0L)

    /** Starts paused or playing; call before the first [sync]. The system's "remove animations" starts paused. */
    fun startWith(playing: Boolean) {
        this.playing = playing
        restartClock()
    }

    fun toggle() {
        playing = !playing
        if (playing) {
            resumedAt = TimeSource.Monotonic.markNow()
        } else {
            elapsedBeforeUs = positionUs()
            resumedAt = null
        }
    }

    /**
     * Makes the running loops match [wanted] (file path to the long side it is drawn at): a file that left the canvas lets go of its decoder and frame, a new one opens and the
     * clock restarts at 0.
     */
    fun sync(wanted: Map<String, Int>) {
        for (path in loops.keys - wanted.keys) {
            loops.remove(path)?.job?.cancel()
            frames.remove(path)
        }
        val joined = wanted.keys - loops.keys
        if (joined.isNotEmpty()) restartClock()
        for ((path, longSide) in wanted) {
            val running = loops[path]
            if (running != null) {
                if (longSide > running.longSidePx) {
                    running.longSidePx = longSide
                    enlargements++
                }
                continue
            }
            val loop = Loop(longSide)
            loop.job = scope.launch { run(path, loop) }
            loops[path] = loop
        }
    }

    /** Lets go of every decoder and frame; the editor is closing. */
    fun release() {
        loops.values.forEach { it.job.cancel() }
        loops.clear()
        frames.clear()
    }

    private fun restartClock() {
        restarts++
        elapsedBeforeUs = 0L
        resumedAt = if (playing) TimeSource.Monotonic.markNow() else null
    }

    private suspend fun run(path: String, loop: Loop) {
        val picture = source.openAnimation(path) ?: return
        try {
            var shownIndex = -1
            var shownLongSidePx = 0
            while (currentCoroutineContext().isActive) {
                val index = picture.timeline.frameAtLoopPosition(positionUs())
                if (index != shownIndex || loop.longSidePx > shownLongSidePx) {
                    val wanted = loop.longSidePx
                    picture.frame(index, wanted)?.let {
                        frames[path] = it
                        shownIndex = index
                        shownLongSidePx = wanted
                    }
                }
                // One look per screen frame while playing; paused, the shown frame is the answer until the clock moves again.
                val seenRestarts = restarts
                val seenEnlargements = enlargements
                if (playing) {
                    withFrameNanos { }
                } else {
                    snapshotFlow { Triple(playing, restarts, enlargements) }.first { (isPlaying, restartCount, enlargementCount) -> isPlaying || restartCount != seenRestarts || enlargementCount != seenEnlargements }
                }
            }
        } finally {
            picture.close()
        }
    }
}
