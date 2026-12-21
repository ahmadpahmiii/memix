package app.memix.engine.video

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.memix.core.model.project.WatermarkCatalog
import app.memix.engine.video.compositor.CaptionTypefaces
import app.memix.engine.video.compositor.ShadowBlur
import app.memix.engine.video.compositor.releaseIfSet
import kotlin.math.ceil
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import platform.CoreFoundation.CFAttributedStringCreateMutable
import platform.CoreFoundation.CFAttributedStringReplaceString
import platform.CoreFoundation.CFAttributedStringSetAttribute
import platform.CoreFoundation.CFRange
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextGetData
import platform.CoreGraphics.CGColorCreateGenericRGB
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextSetRGBFillColor
import platform.CoreGraphics.CGContextSetShadowWithColor
import platform.CoreGraphics.CGContextSetTextPosition
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGSizeMake
import platform.CoreText.CTFontCreateUIFontForLanguage
import platform.CoreText.kCTFontUIFontEmphasizedSystem
import platform.CoreText.CTFontGetCapHeight
import platform.CoreText.CTFontGetDescent
import platform.CoreText.CTLineCreateWithAttributedString
import platform.CoreText.CTLineDraw
import platform.CoreText.CTLineGetTypographicBounds
import platform.CoreText.kCTFontAttributeName
import platform.Foundation.CFBridgingRetain
import kotlinx.cinterop.cValue
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * The "Memix" mark of a free photo export (spec P1-13, P2-08 → What the file is): the same text, size (4% of the short side), margins, white 80% fill and 50% blurred
 * shadow as the video's mark ([WatermarkCatalog]), in the wordmark font Anton, top-left. Drawn with Core Text into a transparent picture just big enough for the mark
 * and its shadow, which the scene lays at the picture's top-left, last. The shadow's blur follows Skia's sigma rule (as Android's `setShadowLayer`), Core Graphics' blur
 * being twice a sigma. The mark's left edge is the text origin, not the ink: Android trims the font's left side bearing and this does not (about one pixel at 1080 px).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal object SceneWatermark {
    /** The mark for a picture [widthPx] x [heightPx] as a picture of its own, drawn at the top-left corner; null when it can't be made. */
    fun make(typefaces: CaptionTypefaces, widthPx: Int, heightPx: Int): ImageBitmap? {
        val shortSidePx = minOf(widthPx, heightPx)
        val fontSizePx = WatermarkCatalog.fontSizePx(shortSidePx).toDouble()
        // Anton, or when it can't be made the system's bold face: a free export never goes out unmarked.
        val font = typefaces.fontOf(WatermarkCatalog.FONT_ID, fontSizePx) ?: CTFontCreateUIFontForLanguage(kCTFontUIFontEmphasizedSystem, fontSizePx, null) ?: return null
        val text = CFBridgingRetain(WatermarkCatalog.TEXT)?.reinterpret<cnames.structs.__CFString>()
        val attributed = CFAttributedStringCreateMutable(null, 0)
        try {
            CFAttributedStringReplaceString(attributed, range(0, 0), text)
            CFAttributedStringSetAttribute(attributed, range(0, WatermarkCatalog.TEXT.length), kCTFontAttributeName, font)
            val line = CTLineCreateWithAttributedString(attributed) ?: return null
            try {
                val textWidth = CTLineGetTypographicBounds(line, null, null, null)
                val capHeight = CTFontGetCapHeight(font)
                val blur = 2.0 * ShadowBlur.sigmaOfRadius((fontSizePx * WatermarkCatalog.SHADOW_BLUR_OF_FONT_SIZE).toFloat())
                val marginLeft = WatermarkCatalog.marginLeftPx(shortSidePx).toDouble()
                val marginTop = WatermarkCatalog.marginTopPx(shortSidePx).toDouble()
                val reach = ceil(blur * SHADOW_REACH_OF_BLUR) + 1.0
                val width = ceil(marginLeft + textWidth + reach).toInt().coerceAtMost(widthPx).coerceAtLeast(1)
                val height = ceil(marginTop + capHeight + CTFontGetDescent(font) + reach).toInt().coerceAtMost(heightPx).coerceAtLeast(1)
                // The mark's top is the capital letters' top edge, which sits the margin below the frame's top: the baseline is a cap height lower.
                val baselineFromTop = marginTop + capHeight
                return draw(line, width, height, marginLeft, height - baselineFromTop, blur)
            } finally {
                line.releaseIfSet()
            }
        } finally {
            attributed.releaseIfSet()
            text.releaseIfSet()
            font.releaseIfSet()
        }
    }

    private fun draw(line: platform.CoreText.CTLineRef, width: Int, height: Int, x: Double, baselineY: Double, blur: Double): ImageBitmap? {
        val space = CGColorSpaceCreateDeviceRGB()
        val context = CGBitmapContextCreate(null, width.toULong(), height.toULong(), BITS.toULong(), (width * BYTES).toULong(), space, CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value)
        CGColorSpaceRelease(space)
        if (context == null) return null
        try {
            val shadow = CGColorCreateGenericRGB(0.0, 0.0, 0.0, SHADOW_ALPHA)
            CGContextSetShadowWithColor(context, CGSizeMake(0.0, 0.0), blur, shadow)
            shadow.releaseIfSet()
            CGContextSetRGBFillColor(context, 1.0, 1.0, 1.0, WHITE_ALPHA)
            CGContextSetTextPosition(context, x, baselineY)
            CTLineDraw(line, context)
            val bytes = CGBitmapContextGetData(context)?.readBytes(width * height * BYTES) ?: return null
            return Image.makeRaster(ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL), bytes, width * BYTES).toComposeImageBitmap()
        } finally {
            CGContextRelease(context)
        }
    }

    private fun range(start: Int, length: Int) = cValue<CFRange> {
        location = start.toLong()
        this.length = length.toLong()
    }

    private const val WHITE_ALPHA = 0.8
    private const val SHADOW_ALPHA = 0.5

    // A Gaussian is all but gone three sigmas out, which is one and a half of Core Graphics' blur.
    private const val SHADOW_REACH_OF_BLUR = 1.5
    private const val BITS = 8
    private const val BYTES = 4
}
