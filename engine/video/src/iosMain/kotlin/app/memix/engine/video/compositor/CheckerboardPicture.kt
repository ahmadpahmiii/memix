package app.memix.engine.video.compositor

import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.PixelSize
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextFillRect
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextSetRGBFillColor
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreImage.CIImage

/**
 * The transparency pattern of the cut-out view (P4-13, spec -> View), the twin of Android's `CheckerboardPicture`: two grays in cells that are
 * [CutOutVideoCatalog.CHECKER_CELLS_ACROSS] across the frame's shorter side, the first cell (top left) the dark one. The grays are content values of the spec (the canvas and
 * surface-raised grays), not chrome. Made once per frame size.
 */
@OptIn(ExperimentalForeignApi::class)
internal object CheckerboardPicture {
    private const val BYTE_MAX = 255.0

    /** The pattern as a Core Image picture of the frame's size starting at (0, 0); null when the bitmap can't be made (the caller draws black). */
    fun of(frame: PixelSize): CIImage? {
        val space = CGColorSpaceCreateDeviceRGB()
        val context = CGBitmapContextCreate(null, frame.widthPx.toULong(), frame.heightPx.toULong(), 8u, 0u, space, CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little)
        CGColorSpaceRelease(space)
        if (context == null) return null
        // Drawn from the top left, as Android's canvas is.
        CGContextTranslateCTM(context, 0.0, frame.heightPx.toDouble())
        CGContextScaleCTM(context, 1.0, -1.0)
        val cell = max(1, min(frame.widthPx, frame.heightPx) / CutOutVideoCatalog.CHECKER_CELLS_ACROSS)
        var row = 0
        var y = 0
        while (y < frame.heightPx) {
            var column = 0
            var x = 0
            while (x < frame.widthPx) {
                val argb = if ((row + column) % 2 == 0) CutOutVideoCatalog.CHECKER_DARK_ARGB else CutOutVideoCatalog.CHECKER_LIGHT_ARGB
                CGContextSetRGBFillColor(context, red(argb), green(argb), blue(argb), 1.0)
                CGContextFillRect(context, CGRectMake(x.toDouble(), y.toDouble(), cell.toDouble(), cell.toDouble()))
                x += cell
                column++
            }
            y += cell
            row++
        }
        val image = CGBitmapContextCreateImage(context)
        CGContextRelease(context)
        if (image == null) return null
        val picture = CIImage(cGImage = image, options = SharedCoreImage.uncolouredImage)
        CGImageRelease(image)
        return picture
    }

    private fun red(argb: Int) = ((argb shr 16) and 0xFF) / BYTE_MAX

    private fun green(argb: Int) = ((argb shr 8) and 0xFF) / BYTE_MAX

    private fun blue(argb: Int) = (argb and 0xFF) / BYTE_MAX
}
