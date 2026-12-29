package app.memix.engine.video.compositor

import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.MaskCatalog
import app.memix.core.model.project.MaskShape
import app.memix.core.model.project.figure
import app.memix.core.model.project.writeFigure
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage
import platform.CoreImage.CIVector

/**
 * A clip's shape mask (P4-03b; spec docs/ux/specs/P4-03b-shape-masks-and-blend.md): the picture is kept and its alpha is multiplied by the shape's, one for
 * inside, zero outside, a smoothstep across the softness; Invert swaps. The kernel is `MaskEffect`'s fragment shader ([PictureKernels.mask]) and this class is its
 * `updateUniforms`: the mask's fractions of the box become pixels of the picture, once per (mask, size) pair. Render queue only.
 *
 * The mask lives in the clip's own box. On an overlay the picture is exactly that box; on a main clip the effect runs on the frame after Fit, where the box is the
 * picture fitted inside the frame, or the whole frame with Fill or a picture of the frame's shape. Cut-out masks (a person) are not this: they are [CutOutStage]'s.
 */
@OptIn(ExperimentalForeignApi::class)
internal class MaskStage(private val once: OnceLog) {
    private var lastMask: ClipMask? = null
    private var lastWidth = 0.0
    private var lastHeight = 0.0
    private var lastBoxWidth = 0.0
    private var lastBoxHeight = 0.0
    private var arguments: Array<Any?> = emptyArray()

    /**
     * [picture] (which starts at (0, 0) and is [widthPx] x [heightPx]) drawn through [mask]; [boxWidthPx] x [boxHeightPx] is the box the mask's fractions are
     * of, centred in the picture.
     */
    fun apply(picture: CIImage, mask: ClipMask, widthPx: Double, heightPx: Double, boxWidthPx: Double, boxHeightPx: Double): CIImage {
        val kernel = PictureKernels.mask
        if (kernel == null) {
            once.say("mask-kernel", "The shape mask kernel was refused: clips are drawn unmasked")
            return picture
        }
        val boxWidth = min(boxWidthPx, widthPx)
        val boxHeight = min(boxHeightPx, heightPx)
        if (mask !== lastMask || widthPx != lastWidth || heightPx != lastHeight || boxWidth != lastBoxWidth || boxHeight != lastBoxHeight) {
            lastMask = mask
            lastWidth = widthPx
            lastHeight = heightPx
            lastBoxWidth = boxWidth
            lastBoxHeight = boxHeight
            arguments = argumentsOf(mask, widthPx, heightPx, boxWidth, boxHeight)
        }
        return kernel.applied(once, "mask", picture.extent(), 0.0, picture, *arguments) ?: picture
    }

    // MaskEffect.updateUniforms: the numbers are fractions of the box, the kernel works in pixels of the picture with the box centred in it.
    private fun argumentsOf(mask: ClipMask, widthPx: Double, heightPx: Double, boxWidth: Double, boxHeight: Double): Array<Any?> {
        val shorter = min(boxWidth, boxHeight)
        val centerX = widthPx / 2.0 + (mask.centerX - MaskCatalog.CENTER) * boxWidth
        val centerY = heightPx / 2.0 + (mask.centerY - MaskCatalog.CENTER) * boxHeight
        val radians = mask.rotationDegrees * PI / HALF_TURN_DEGREES
        var halfX = 0.0
        var halfY = 0.0
        var cornerRadius = 0.0
        when (mask.shape) {
            MaskShape.RECTANGLE -> {
                halfX = mask.width * boxWidth / 2.0
                halfY = mask.height * boxHeight / 2.0
                cornerRadius = mask.cornerRoundness * MaskCatalog.CORNER_RADIUS_SHARE * min(halfX, halfY)
            }
            MaskShape.LINEAR -> Unit
            MaskShape.MIRROR -> halfX = mask.width * shorter / 2.0
            // Circle and the figures.
            else -> {
                halfX = mask.width * shorter / 2.0
                halfY = mask.height * shorter / 2.0
            }
        }
        val figure = mask.shape.figure
        val figureScale = FloatArray(FIGURE_NUMBERS)
        val figureEdge = FloatArray(FIGURE_NUMBERS)
        writeFigure(figure, halfX.toFloat(), halfY.toFloat(), figureScale, figureEdge)
        val edgeWidth = max(mask.softness * MaskCatalog.FEATHER_SHARE * shorter, MaskCatalog.MIN_EDGE_PX.toDouble())
        return arrayOf(
            vector2(centerX.toFloat(), centerY.toFloat()),
            vector2(halfX.toFloat(), halfY.toFloat()),
            vector2(cos(radians).toFloat(), sin(radians).toFloat()),
            shapeWeights(mask.shape),
            cornerRadius.toFloat(),
            edgeWidth.toFloat(),
            if (mask.invert) 1f else 0f,
            heightPx.toFloat(),
            vector2(if (figure != null && figure.points > 0) 1f else 0f, if (figure != null && figure.points == 0) 1f else 0f),
            vector4(figureScale[0], figureScale[1], figureScale[2], figureScale[3]),
            vector4(figureEdge[0], figureEdge[1], figureEdge[2], figureEdge[3]),
        )
    }

    // One-hot weights over (rectangle, circle, linear, mirror), none of them for a figure: the kernel computes every distance and takes the one that is 1, as it can't branch on an argument.
    private fun shapeWeights(shape: MaskShape): CIVector = when (shape) {
        MaskShape.RECTANGLE -> vector4(1f, 0f, 0f, 0f)
        MaskShape.CIRCLE -> vector4(0f, 1f, 0f, 0f)
        MaskShape.LINEAR -> vector4(0f, 0f, 1f, 0f)
        MaskShape.MIRROR -> vector4(0f, 0f, 0f, 1f)
        else -> vector4(0f, 0f, 0f, 0f)
    }

    private companion object {
        const val HALF_TURN_DEGREES = 180.0
        const val FIGURE_NUMBERS = 4
    }
}
