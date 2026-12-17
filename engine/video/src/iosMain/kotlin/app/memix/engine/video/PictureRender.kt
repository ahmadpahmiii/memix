package app.memix.engine.video

import app.memix.core.model.project.ClipGeometry
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGContextRotateCTM
import platform.CoreGraphics.CGContextSetInterpolationQuality
import platform.CoreGraphics.kCGInterpolationHigh
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIGraphicsImageRendererFormatRangeStandard
import platform.UIKit.UIImage

/** The shape a [renderPicture] result has. */
internal sealed interface PictureShape {
    /** The middle square of the kept part, [sizePx] wide and tall (a timeline tile). */
    data class Square(val sizePx: Int) : PictureShape

    /** The whole kept part in its own shape, [longSidePx] on its long side, never scaled up (an overlay's stand-in). */
    data class Fitted(val longSidePx: Int) : PictureShape
}

private const val QUARTER_TURNS = 4
private const val CENTER = 2.0

/**
 * [image] turned, mirrored and cropped by [geometry] in that order (the same rules as Android's `withGeometry`, P4-16), cut to [shape] and drawn once into a
 * bitmap of exactly the output size: one pass, so no full-size copy of the turned picture ever exists. [opaque] false keeps transparency. Null when the picture is empty.
 * The caller releases [image].
 */
@OptIn(ExperimentalForeignApi::class)
internal fun renderPicture(image: CGImageRef, geometry: ClipGeometry, shape: PictureShape, opaque: Boolean): UIImage? {
    val width = CGImageGetWidth(image).toDouble()
    val height = CGImageGetHeight(image).toDouble()
    if (width < 1.0 || height < 1.0) return null
    val turns = geometry.quarterTurns.mod(QUARTER_TURNS)
    val sideways = turns % 2 == 1
    val turnedWidth = if (sideways) height else width
    val turnedHeight = if (sideways) width else height
    // The kept part, in pixels of the turned picture.
    val crop = geometry.crop
    val left = (crop.left * turnedWidth).toInt().coerceIn(0, turnedWidth.toInt() - 1).toDouble()
    val top = (crop.top * turnedHeight).toInt().coerceIn(0, turnedHeight.toInt() - 1).toDouble()
    val keptWidth = max(1, (crop.width * turnedWidth).toInt()).coerceAtMost((turnedWidth - left).toInt()).toDouble()
    val keptHeight = max(1, (crop.height * turnedHeight).toInt()).coerceAtMost((turnedHeight - top).toInt()).toDouble()
    // The part that is drawn, and the factor from its pixels to the output's.
    val drawn: DoubleArray
    val outWidth: Int
    val outHeight: Int
    val factor: Double
    when (shape) {
        is PictureShape.Square -> {
            val side = min(keptWidth, keptHeight)
            drawn = doubleArrayOf(left + (keptWidth - side) / CENTER, top + (keptHeight - side) / CENTER)
            outWidth = shape.sizePx
            outHeight = shape.sizePx
            factor = shape.sizePx / side
        }
        is PictureShape.Fitted -> {
            drawn = doubleArrayOf(left, top)
            factor = min(1.0, shape.longSidePx / max(keptWidth, keptHeight))
            outWidth = max(1, (keptWidth * factor).toInt())
            outHeight = max(1, (keptHeight * factor).toInt())
        }
    }
    // Built by hand, not from preferredFormat(): on a wide-colour phone the automatic range picks a 16-bit float context, about 4 times the memory per tile.
    val format = UIGraphicsImageRendererFormat()
    format.scale = 1.0
    format.preferredRange = UIGraphicsImageRendererFormatRangeStandard
    format.opaque = opaque
    val picture = UIImage.imageWithCGImage(image)
    return UIGraphicsImageRenderer(CGSizeMake(outWidth.toDouble(), outHeight.toDouble()), format).imageWithActions { rendererContext ->
        val context = rendererContext?.CGContext ?: return@imageWithActions
        // The context's y points down and a positive turn is clockwise, like the screen. The calls compose from the output back to the file's pixels:
        // scale to the output, move the drawn part to the corner, mirror and turn about the turned picture's middle, then center the file's picture on that middle.
        CGContextSetInterpolationQuality(context, kCGInterpolationHigh)
        CGContextScaleCTM(context, factor, factor)
        CGContextTranslateCTM(context, turnedWidth / CENTER - drawn[0], turnedHeight / CENTER - drawn[1])
        CGContextScaleCTM(context, if (geometry.flipH) -1.0 else 1.0, if (geometry.flipV) -1.0 else 1.0)
        CGContextRotateCTM(context, turns * PI / CENTER)
        CGContextTranslateCTM(context, -width / CENTER, -height / CENTER)
        picture.drawInRect(CGRectMake(0.0, 0.0, width, height))
    }
}
