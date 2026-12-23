package app.memix.engine.video.compositor

import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Stroke
import app.memix.core.model.project.StrokeMode
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextAddLineToPoint
import platform.CoreGraphics.CGContextBeginPath
import platform.CoreGraphics.CGContextFillEllipseInRect
import platform.CoreGraphics.CGContextMoveToPoint
import platform.CoreGraphics.CGContextRef
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextSetLineCap
import platform.CoreGraphics.CGContextSetLineJoin
import platform.CoreGraphics.CGContextSetLineWidth
import platform.CoreGraphics.CGContextSetRGBFillColor
import platform.CoreGraphics.CGContextSetRGBStrokeColor
import platform.CoreGraphics.CGContextStrokePath
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGLineCap
import platform.CoreGraphics.CGLineJoin
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreImage.CIImage
import platform.Foundation.NSNull
import platform.CoreImage.kCIImageColorSpace

/**
 * The Refine brush's strokes of a cut-out as one picture (P4-13b), the twin of Android's `CutOutStrokes`: drawn once, in the file's own picture, in the order they were made, so the
 * kernel forces the cut in every frame of the clip. Each pixel holds the last state painted there (white restores, black erases) with its coverage as alpha. Strokes are vectors,
 * so the picture is made at a fixed size (1024 pixels on the longer side) and looks the same at any output size.
 */
@OptIn(ExperimentalForeignApi::class)
internal object CutOutStrokePicture {
    private const val LONG_SIDE_PX = 1024
    private const val UNITS_PER_LONG_SIDE = 1000.0

    /** The strokes of a picture [frame] pixels in size, as a Core Image picture that starts at (0, 0); null when the context can't be made. */
    fun of(strokes: List<Stroke>, frame: PixelSize): CIImage? {
        val longer = max(frame.widthPx, frame.heightPx).toDouble()
        val scale = LONG_SIDE_PX / longer
        val width = max(1, (frame.widthPx * scale).roundToInt())
        val height = max(1, (frame.heightPx * scale).roundToInt())
        val space = CGColorSpaceCreateDeviceRGB()
        // Premultiplied RGBA, like the Android bitmap the shader reads.
        val context = CGBitmapContextCreate(null, width.toULong(), height.toULong(), 8u, 0u, space, CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little)
        CGColorSpaceRelease(space)
        if (context == null) return null
        // Drawn y down, as the strokes' units are and as Android's canvas is.
        CGContextTranslateCTM(context, 0.0, height.toDouble())
        CGContextScaleCTM(context, 1.0, -1.0)
        CGContextSetLineCap(context, CGLineCap.kCGLineCapRound)
        CGContextSetLineJoin(context, CGLineJoin.kCGLineJoinRound)
        for (stroke in strokes) drawStroke(context, stroke, width, height)
        val image = CGBitmapContextCreateImage(context)
        CGContextRelease(context)
        if (image == null) return null
        val picture = CIImage(cGImage = image, options = mapOf<Any?, Any?>(kCIImageColorSpace to NSNull.`null`()))
        CGImageRelease(image)
        return picture
    }

    private fun drawStroke(context: CGContextRef, stroke: Stroke, width: Int, height: Int) {
        if (stroke.pointCount == 0) return
        val level = if (stroke.mode == StrokeMode.ERASE) 0.0 else 1.0
        val brush = stroke.widthS * LONG_SIDE_PX
        fun x(index: Int) = width / 2.0 + stroke.points[index * 2] / UNITS_PER_LONG_SIDE * LONG_SIDE_PX
        fun y(index: Int) = height / 2.0 + stroke.points[index * 2 + 1] / UNITS_PER_LONG_SIDE * LONG_SIDE_PX
        if (stroke.pointCount == 1) {
            CGContextSetRGBFillColor(context, level, level, level, 1.0)
            CGContextFillEllipseInRect(context, CGRectMake(x(0) - brush / 2.0, y(0) - brush / 2.0, brush.toDouble(), brush.toDouble()))
            return
        }
        CGContextSetRGBStrokeColor(context, level, level, level, 1.0)
        CGContextSetLineWidth(context, brush.toDouble())
        CGContextBeginPath(context)
        CGContextMoveToPoint(context, x(0), y(0))
        for (index in 1 until stroke.pointCount) CGContextAddLineToPoint(context, x(index), y(index))
        CGContextStrokePath(context)
    }
}
