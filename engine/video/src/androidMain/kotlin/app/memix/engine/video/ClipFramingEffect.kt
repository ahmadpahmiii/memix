package app.memix.engine.video

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlMatrixTransformation

/**
 * A main clip's framing (P4-16): its move, size and turn on top of Fit or Fill, drawn by [FramingMatrix]. A matrix transformation: when it directly follows
 * the clip's Presentation, Media3 folds the two into one pass and the picture is sampled once; with a mask between them it is a pass of its own over the
 * frame-sized picture. The clip may move over time: [framingAt] gets the frame's time within the clip, the keyframes' look or the clip's fixed one, or
 * [live]'s place while a finger holds it.
 *
 * [clipStartUs] is where the clip starts in the composition. Frame times reach a clip's effects as composition times in the preview and the export alike
 * (Media3 adds each item's place in its sequence; see [TransitionEffect]).
 */
@OptIn(UnstableApi::class)
internal class ClipFramingEffect(
    private val clip: VisualClip,
    private val clipStartUs: Long,
    private val frameWidthPx: Int,
    private val frameHeightPx: Int,
    private val live: LiveFraming?,
) : GlMatrixTransformation {
    // Written and read on the GL thread only, one frame at a time.
    private val matrix = FloatArray(FramingMatrix.SIZE)

    override fun getGlMatrixArray(presentationTimeUs: Long): FloatArray {
        val framing = live?.override ?: clip.framingAt(presentationTimeUs - clipStartUs)
        FramingMatrix.write(matrix, frameWidthPx, frameHeightPx, framing)
        return matrix
    }

    /** How solid the clip is at a composition time (L-43); null when nothing fades it. A finger that holds the clip sees it solid. */
    val fade: ((timeUs: Long) -> Float)? = if (clip.motion == null) null else { timeUs -> if (live?.override != null) 1f else clip.fadeAt(timeUs - clipStartUs) }
}
