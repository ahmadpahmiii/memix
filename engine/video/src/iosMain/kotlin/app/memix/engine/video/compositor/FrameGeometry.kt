package app.memix.engine.video.compositor

import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Transform
import app.memix.core.model.project.hasSameShape
import app.memix.engine.video.OverlayPlacement
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The compositor's geometry, the twin of Android's effect chain (`CanvasFraming`, `geometryEffects`, `FramingMatrix`, `OverlayCompositorSettings`), as [Affine] maps
 * in top-left pixel space. Every map goes from a picture's own pixels (origin top-left) to the frame's pixels.
 */
internal object FrameGeometry {
    /** A picture after the clip's turns, mirrors and crop: the map that gets it there and its new size. */
    class Shaped(val map: Affine, val width: Double, val height: Double)

    /**
     * The clip's turns (clockwise quarter turns), mirrors (as seen after the turn) and crop (fractions of the turned, mirrored picture from its top-left), in that
     * order (spec P4-16). [width] and [height] are the picture as shown, after the file's own turn.
     */
    fun shape(width: Double, height: Double, geometry: ClipGeometry): Shaped {
        val turns = geometry.quarterTurns.mod(QUARTER_TURNS)
        var map = quarterTurn(turns)
        map = map.then(originOf(map.boundsOf(width, height)))
        val turned = map.boundsOf(width, height)
        val w1 = turned.width
        val h1 = turned.height
        if (geometry.flipH) map = map then Affine(-1.0, 0.0, 0.0, 1.0, w1, 0.0)
        if (geometry.flipV) map = map then Affine(1.0, 0.0, 0.0, -1.0, 0.0, h1)
        val crop = geometry.crop
        map = map then Affine.translate(-crop.left * w1, -crop.top * h1)
        return Shaped(map, (crop.right - crop.left) * w1, (crop.bottom - crop.top) * h1)
    }

    /**
     * The picture of a steadied clip (L-58), [width] x [height] as shown, moved to its steady place before its own turns and crop; [numbers] are those of `SteadyMoves.at`, which lead the other way,
     * from the steady picture to the filmed one. What then lies outside the picture is cut off with the crop.
     */
    fun steadied(shaped: Shaped, width: Double, height: Double, numbers: FloatArray): Shaped {
        val side = max(width, height)
        val a = numbers[0].toDouble()
        val b = numbers[1].toDouble()
        val size = a * a + b * b
        val steady = Affine.translate(-width / 2 - numbers[2] * side, -height / 2 - numbers[3] * side)
            .then(Affine(a / size, -b / size, b / size, a / size, 0.0, 0.0))
            .then(Affine.translate(width / 2, height / 2))
        return Shaped(steady then shaped.map, shaped.width, shaped.height)
    }

    // Exact matrices, so a quarter turn leaves no 1e-16 in the picture's corners.
    private fun quarterTurn(turns: Int): Affine = when (turns) {
        1 -> Affine(0.0, 1.0, -1.0, 0.0, 0.0, 0.0)
        2 -> Affine(-1.0, 0.0, 0.0, -1.0, 0.0, 0.0)
        3 -> Affine(0.0, -1.0, 1.0, 0.0, 0.0, 0.0)
        else -> Affine.IDENTITY
    }

    private fun originOf(bounds: Affine.Bounds) = Affine.translate(-bounds.left, -bounds.top)

    /** Where a picture of [pictureWidth] x [pictureHeight] lies in a [frame] by Fit or Fill: whole pixels, like Media3's Presentation (spec P1-11). */
    class Placed(val x: Double, val y: Double, val width: Double, val height: Double, val scaleX: Double, val scaleY: Double) {
        val map: Affine get() = Affine.scale(scaleX, scaleY) then Affine.translate(x, y)
        fun rect() = PixelRect(x, y, width, height)
    }

    /** A Fit picture within 1% of the frame's shape is stretched to it (no hairline bars), but only when its size is known, as on Android. */
    fun place(pictureWidth: Double, pictureHeight: Double, frame: PixelSize, fit: FrameFit, stretchSameShape: Boolean = true): Placed {
        val frameW = frame.widthPx.toDouble()
        val frameH = frame.heightPx.toDouble()
        val sameShape = hasSameShape(PixelSize(pictureWidth.roundToInt().coerceAtLeast(1), pictureHeight.roundToInt().coerceAtLeast(1)), frame)
        val width: Double
        val height: Double
        when {
            fit == FrameFit.FIT && sameShape && stretchSameShape -> { width = frameW; height = frameH }
            else -> {
                val scale = if (fit == FrameFit.FILL) max(frameW / pictureWidth, frameH / pictureHeight) else min(frameW / pictureWidth, frameH / pictureHeight)
                width = (pictureWidth * scale).roundToInt().coerceAtLeast(1).toDouble()
                height = (pictureHeight * scale).roundToInt().coerceAtLeast(1).toDouble()
            }
        }
        return Placed(kotlin.math.floor((frameW - width) / 2), kotlin.math.floor((frameH - height) / 2), width, height, width / pictureWidth, height / pictureHeight)
    }

    /** A main clip's framing (P4-16, [app.memix.engine.video.FramingMatrix]): the whole frame scaled and turned about its center, then moved so the center is at the framing's. */
    fun framing(frame: PixelSize, framing: Transform): Affine {
        val centerX = frame.widthPx / 2.0
        val centerY = frame.heightPx / 2.0
        return Affine.translate(-centerX, -centerY)
            .then(Affine.scale(framing.scale.toDouble(), framing.scale.toDouble()))
            .then(Affine.rotateClockwise(framing.rotationDegrees.toDouble()))
            .then(Affine.translate(centerX + (framing.centerX - CENTER) * frame.widthPx, centerY + (framing.centerY - CENTER) * frame.heightPx))
    }

    /**
     * An overlay's drawing ([OverlayPlacement]): its picture, [shapedWidth] x [shapedHeight] after the crop and turns, is stretched to the texture size, drawn at the
     * texture's pixels times the scale, turned about its center (the placement turns counterclockwise, GL's way) and put at the anchor (-1..1, y up).
     */
    fun overlay(placement: OverlayPlacement, shapedWidth: Double, shapedHeight: Double, frame: PixelSize): Affine =
        Affine.scale(placement.textureSize.widthPx / shapedWidth, placement.textureSize.heightPx / shapedHeight).then(overlayFromTexture(placement, frame))

    /** The part of [overlay] after the picture is stretched to the texture size: what an overlay that is filtered or masked in its texture is drawn with. */
    fun overlayFromTexture(placement: OverlayPlacement, frame: PixelSize): Affine {
        val textureW = placement.textureSize.widthPx.toDouble()
        val textureH = placement.textureSize.heightPx.toDouble()
        val centerX = (placement.anchorX + 1.0) / 2.0 * frame.widthPx
        val centerY = (1.0 - placement.anchorY) / 2.0 * frame.heightPx
        return Affine.translate(-textureW / 2, -textureH / 2)
            .then(Affine.scale(placement.scaleX.toDouble(), placement.scaleY.toDouble()))
            .then(Affine.rotateClockwise(-placement.rotationDegrees.toDouble()))
            .then(Affine.translate(centerX, centerY))
    }

    /** A sticker's box ([boxWidth] x [boxHeight], already at the frame's scale) drawn from a picture of [pictureWidth] x [pictureHeight]. */
    fun sticker(pictureWidth: Double, pictureHeight: Double, boxWidth: Double, boxHeight: Double, centerX: Float, centerY: Float, scale: Float, rotationDegrees: Float, frame: PixelSize): Affine =
        Affine.scale(boxWidth / pictureWidth, boxHeight / pictureHeight)
            .then(Affine.translate(-boxWidth / 2, -boxHeight / 2))
            .then(Affine.scale(scale.toDouble(), scale.toDouble()))
            .then(Affine.rotateClockwise(rotationDegrees.toDouble()))
            .then(Affine.translate(centerX * frame.widthPx.toDouble(), centerY * frame.heightPx.toDouble()))

    private const val QUARTER_TURNS = 4
    private const val CENTER = 0.5f
}
