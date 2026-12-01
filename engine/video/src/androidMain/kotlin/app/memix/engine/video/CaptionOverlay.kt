package app.memix.engine.video

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.PorterDuff
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import app.memix.core.domain.project.TextAnimationFrame
import app.memix.core.model.project.Transform

/**
 * The captions of a composition, drawn with [AndroidCaptionRenderer] into one frame-sized overlay on the composited
 * video (a composition-level effect, so it sees composition time and a caption spans clip cuts; Media3 1.11.1 adds each
 * item's offset before any effect, in CompositionPlayer and Transformer alike). The picture is redrawn only when the
 * set of captions shown, where one is drawn (keyframes, P4-02) or how one is animated (P4-11) changes, so most frames reuse the uploaded
 * texture. A keyframed or animated caption costs one full-frame redraw and upload per frame while it moves: measure it on the phone
 * (hand checks P4-02a, P4-11).
 *
 * The preview hides the caption being edited ([visibility]), which the editor's stand-in draws instead.
 */
@OptIn(UnstableApi::class)
internal class CaptionOverlay(
    private val captions: List<CaptionClip>,
    renderer: AndroidCaptionRenderer,
    private val canvasWidthPx: Int,
    private val canvasHeightPx: Int,
    private val visibility: CaptionVisibility = CaptionVisibility(),
) : CanvasOverlay(/* useInputFrameSize= */ true) {
    // Laid out once, when the composition is built (off the main thread), in caption order.
    private val layouts = captions.map { renderer.layout(it.text, it.style, canvasWidthPx, canvasHeightPx) }

    // What the last picture shows, per caption: whether it was shown, where it was drawn and how it was animated, so a keyframed or animated caption
    // redraws as it moves and a still one doesn't. Filled in place every frame, so asking "did anything change" allocates nothing (P4-02, P4-11).
    private val shown = BooleanArray(captions.size)
    private val transforms = arrayOfNulls<Transform>(captions.size)
    private val animations = Array(captions.size) { TextAnimationFrame() }
    private val drawnShown = BooleanArray(captions.size)
    private val drawnTransforms = arrayOfNulls<Transform>(captions.size)
    private val drawnAnimations = Array(captions.size) { TextAnimationFrame() }
    private var hasDrawn = false
    private var drawnWidth = 0
    private var drawnHeight = 0

    // core-ktx's withScale isn't a declared dependency of this module; save and restore do the same.
    @SuppressLint("UseKtx")
    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        if (!readFrame(presentationTimeUs, canvas.width, canvas.height)) return
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        canvas.save()
        // The frame may be smaller than the canvas (a lower export resolution): the layout stays, only the scale changes.
        canvas.scale(canvas.width / canvasWidthPx.toFloat(), canvas.height / canvasHeightPx.toFloat())
        for (index in captions.indices) {
            val transform = transforms[index]
            if (shown[index] && transform != null) layouts[index].draw(canvas, transform, animations[index])
        }
        canvas.restore()
    }

    // Fills this frame's state and returns whether the picture has to be drawn again; remembers it as drawn when so.
    private fun readFrame(presentationTimeUs: Long, width: Int, height: Int): Boolean {
        val hidden = visibility.hiddenItemId
        var changed = !hasDrawn || width != drawnWidth || height != drawnHeight
        for (index in captions.indices) {
            val caption = captions[index]
            val isShown = caption.isShownAt(presentationTimeUs) && caption.itemId != hidden
            shown[index] = isShown
            if (isShown) {
                transforms[index] = caption.transformAt(presentationTimeUs)
                caption.animateInto(animations[index], presentationTimeUs)
            } else {
                transforms[index] = null
                animations[index].setIdentity()
            }
            if (isShown != drawnShown[index] || transforms[index] != drawnTransforms[index] || !animations[index].sameAs(drawnAnimations[index])) changed = true
        }
        if (!changed) return false
        for (index in captions.indices) {
            drawnShown[index] = shown[index]
            drawnTransforms[index] = transforms[index]
            drawnAnimations[index].copyFrom(animations[index])
        }
        hasDrawn = true
        drawnWidth = width
        drawnHeight = height
        return true
    }
}

/**
 * Which caption the preview leaves out while the editor's stand-in draws it (a caption being typed or moved). Written
 * on the main thread, read on the GL thread.
 */
internal class CaptionVisibility {
    @Volatile
    var hiddenItemId: String? = null
}

/**
 * Which overlay the preview leaves out while the editor's stand-in follows a finger (P4-01b): the compositor draws it at alpha 0.
 * Written on the main thread, read on the GL thread, like [CaptionVisibility].
 */
internal class OverlayVisibility {
    @Volatile
    var hiddenItemId: String? = null

    /** The overlay the Opacity slider is moving with the opacity it draws at meanwhile, set as one value so the GL thread never reads half of it; null when none. */
    @Volatile
    var liveOpacity: LiveOpacity? = null
}

/** [itemId] drawn at [opacity] while the Opacity slider moves. */
internal class LiveOpacity(val itemId: String, val opacity: Float)
