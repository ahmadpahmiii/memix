package app.memix.engine.video

import app.memix.core.domain.project.SlideReach
import app.memix.core.domain.project.TextAnimationFrame
import app.memix.core.model.project.ItemLook
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.Transform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * How a clip, an overlay or a sticker arrives, leaves and moves (L-43), laid over its place and keyframes. The same math as a caption's ([TextAnimationFrame]), so the four look alike,
 * and one answer for both engines: the preview and the export ask it at the frame's time within the item.
 */
internal data class ClipMotion(
    val set: TextAnimationSet,
    /** The whole item's length on the timeline: Out counts back from its end even where the video cuts the item short. */
    val lengthUs: Long,
    /** How much of the item's head lies before the video's start (an item that begins before 0). */
    val headCutUs: Long,
    /** Keeps one item's Shake from moving in step with another's. */
    val seed: Int,
    val canvas: PixelSize,
    /** A main clip: it slides in whole from the canvas's edge, and a loop enlarges it a little, so its edges never come into the picture. */
    val fillsFrame: Boolean = false,
) {
    private val shortSide: Float get() = min(canvas.widthPx, canvas.heightPx).toFloat()

    /** [look] as the animations have it [relativeUs] after the item starts showing; [ItemLook.opacity] carries the fade. */
    fun moved(look: ItemLook, relativeUs: Long): ItemLook {
        val frame = frameAt(relativeUs)
        return look.copy(
            centerX = look.centerX + frame.offsetXShare * shortSide / canvas.widthPx,
            centerY = look.centerY + frame.offsetYShare * shortSide / canvas.heightPx,
            scale = drawnScale(look.scale * frame.scale),
            rotationDegrees = look.rotationDegrees + frame.rotationDegrees,
            opacity = look.opacity * frame.alpha,
        )
    }

    /** [transform] as [moved] has it: a main clip's framing, which has no opacity of its own ([alphaAt]). */
    fun moved(transform: Transform, relativeUs: Long): Transform {
        val frame = frameAt(relativeUs)
        return Transform(
            centerX = transform.centerX + frame.offsetXShare * shortSide / canvas.widthPx,
            centerY = transform.centerY + frame.offsetYShare * shortSide / canvas.heightPx,
            scale = drawnScale(transform.scale * frame.scale),
            rotationDegrees = transform.rotationDegrees + frame.rotationDegrees,
        )
    }

    /** How solid the item is [relativeUs] after it starts showing, 0 to 1. */
    fun alphaAt(relativeUs: Long): Float = frameAt(relativeUs).alpha

    /** Without In or Out at an end where something else brings the clip in or takes it out: a transition (P4-08). Null when nothing is left. */
    fun without(animIn: Boolean, animOut: Boolean): ClipMotion? {
        val left = set.copy(animIn = set.animIn.takeUnless { animIn }, animOut = set.animOut.takeUnless { animOut })
        return if (left.isEmpty) null else copy(set = left)
    }

    private fun frameAt(relativeUs: Long): TextAnimationFrame = TextAnimationFrame().apply {
        val reach = if (fillsFrame) SlideReach(canvas.widthPx / shortSide, canvas.heightPx / shortSide, fades = false) else SlideReach.Near
        evaluate(set.animIn, set.animOut, set.animLoop, set.loopOffsetUs, lengthUs, clusterCount = 0, seed, relativeUs + headCutUs, reach)
    }

    // A size of exactly 0 has no way back in the matrices that place the picture (they are inverted to sample it); 1% for the one frame it lasts isn't seen.
    private fun drawnScale(scale: Float): Float = max(SMALLEST, if (fillsFrame) scale * loopCover(set.animLoop) else scale)

    // How much a clip that fills the frame is enlarged for as long as its loop runs, so the most the loop moves or turns it leaves no gap at an edge.
    private fun loopCover(loop: TextAnim?): Float = when (loop?.id) {
        TextAnimationCatalog.LOOP_SHAKE -> 1f + 2f * TextAnimationCatalog.SHAKE_SHARE
        TextAnimationCatalog.LOOP_BOUNCE -> 1f + 2f * TextAnimationCatalog.BOUNCE_SHARE
        TextAnimationCatalog.LOOP_FLOAT -> 1f + 2f * TextAnimationCatalog.FLOAT_SHARE
        TextAnimationCatalog.LOOP_WOBBLE -> {
            val turn = TextAnimationCatalog.WOBBLE_DEGREES * PI / HALF_TURN
            val longOverShort = max(canvas.widthPx, canvas.heightPx) / shortSide
            (cos(turn) + sin(turn) * longOverShort).toFloat()
        }
        else -> 1f
    }

    private companion object {
        const val SMALLEST = 0.01f
        const val HALF_TURN = 180.0
    }
}

/** The motion of item [itemId] of [lengthUs], or null when [set] has nothing to play. */
internal fun clipMotionOf(set: TextAnimationSet?, itemId: String, lengthUs: Long, headCutUs: Long, canvas: PixelSize, fillsFrame: Boolean = false): ClipMotion? =
    set?.takeUnless { it.isEmpty }?.let { ClipMotion(it, lengthUs, headCutUs, itemId.hashCode(), canvas, fillsFrame) }
