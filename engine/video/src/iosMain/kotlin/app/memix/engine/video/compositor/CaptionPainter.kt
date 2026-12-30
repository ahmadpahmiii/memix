package app.memix.engine.video.compositor

import app.memix.core.domain.text.BentWords
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.ShadowSoftness
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.cValue
import kotlinx.cinterop.get
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import platform.CoreFoundation.CFRange
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGBitmapContextGetData
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextAddPath
import platform.CoreGraphics.CGContextFillPath
import platform.CoreGraphics.CGContextRef
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextRestoreGState
import platform.CoreGraphics.CGContextRotateCTM
import platform.CoreGraphics.CGContextSaveGState
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextSetAllowsFontSmoothing
import platform.CoreGraphics.CGContextSetLineCap
import platform.CoreGraphics.CGContextSetLineJoin
import platform.CoreGraphics.CGContextSetLineWidth
import platform.CoreGraphics.CGContextSetRGBFillColor
import platform.CoreGraphics.CGContextSetRGBStrokeColor
import platform.CoreGraphics.CGContextSetShouldSmoothFonts
import platform.CoreGraphics.CGContextSetTextDrawingMode
import platform.CoreGraphics.CGContextSetTextPosition
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGLineCap
import platform.CoreGraphics.CGLineJoin
import platform.CoreGraphics.CGPathCreateWithRoundedRect
import platform.CoreGraphics.CGPathRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGTextDrawingMode
import platform.CoreText.CTLineDraw
import platform.CoreText.CTRunDraw
import platform.CoreImage.CIImage
import platform.CoreImage.kCIImageColorSpace
import platform.Foundation.NSNull

/**
 * A caption as one transparent, premultiplied picture: [image] is [widthPx] x [heightPx] pixels, the block with [marginPx] (canvas pixels at scale 1) around it,
 * [unitsWide] x [unitsHigh] canvas pixels in all. [pixels] are the same picture as RGBA bytes, top row first, kept only when asked for (the editor's stand-in draws them).
 */
@OptIn(ExperimentalForeignApi::class)
internal class CaptionPicture(
    val image: CIImage,
    val widthPx: Int,
    val heightPx: Int,
    val marginPx: Float,
    val unitsWide: Float,
    val unitsHigh: Float,
    val pixels: ByteArray? = null,
) {
    val bytes: Long get() = widthPx.toLong() * heightPx * BYTES_PER_PIXEL

    private companion object {
        const val BYTES_PER_PIXEL = 4L
    }
}

/**
 * Draws a [CoreTextCaptionLayout] into a [CaptionPicture]: bottom to top the box, the shadow of the words, the outline and the fill, each line centred in the
 * words' block (spec P2-11 → How a shadow and a box draw), the order and rules of `CaptionLayout.draw` on Android.
 *
 * - **Box:** a rounded rectangle round the block, the corner radius `CaptionCatalog.boxCornerEm` of the em and never past half of the shorter side.
 * - **Shadow:** the words' silhouette (with the outline's width when the style is outlined, as Android's FILL_AND_STROKE) in one colour, blurred with Skia's sigma rule
 *   ([ShadowBlur]), moved by the em rules and laid in at `CaptionCatalog.shadowOpacity`. Made as one coverage mask, so overlapping letters never darken each other.
 * - **Outline:** the glyph outlines stroked `em / 12` wide with round joins, under the fill.
 *
 * The picture is made at [scale] pixels per canvas pixel (so a caption scaled up stays sharp) and holds its colours as they are (no colour management), like every
 * picture of the compositor. Text is drawn without LCD smoothing, which a transparent bitmap can't hold. Anything the system's emoji font draws keeps its colours.
 */
@OptIn(ExperimentalForeignApi::class)
internal object CaptionPainter {
    /**
     * Which parts of the caption a picture holds. A caption whose words are revealed bit by bit (Typewriter, Erase) is two pictures, the box and the rest, because Android
     * clips the shadow, outline and fill to the revealed part but never the box (`CaptionLayout.draw`); every other caption is one picture, [ALL].
     */
    enum class Part { ALL, BOX_ONLY, WITHOUT_BOX }

    /** [shown] is how many clusters of bent words (L-44) are drawn; straight words are always drawn whole and cut afterwards. */
    fun paint(layout: CoreTextCaptionLayout, scale: Double, keepPixels: Boolean = false, part: Part = Part.ALL, shown: Int = Int.MAX_VALUE): CaptionPicture? {
        val shadowReach = layout.style.shadow?.let { shadowReachPx(layout) } ?: 0f
        val margin = ceil(max(shadowReach, layout.strokeWidthPx / 2f) + MARGIN_PX).toFloat()
        val unitsWide = layout.blockWidthPx + 2f * margin
        val unitsHigh = layout.blockHeightPx + 2f * margin
        val fitted = min(scale, MAX_SIDE_PX / max(unitsWide, unitsHigh).toDouble())
        val widthPx = ceil(unitsWide * fitted).toInt().coerceAtLeast(1)
        val heightPx = ceil(unitsHigh * fitted).toInt().coerceAtLeast(1)
        val pixelsPerUnitX = widthPx / unitsWide.toDouble()
        val pixelsPerUnitY = heightPx / unitsHigh.toDouble()

        val space = CGColorSpaceCreateDeviceRGB()
        val context = CGBitmapContextCreate(null, widthPx.toULong(), heightPx.toULong(), BITS.toULong(), (widthPx * BYTES).toULong(), space, CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value)
        CGColorSpaceRelease(space)
        if (context == null) return null
        try {
            CGContextScaleCTM(context, pixelsPerUnitX, pixelsPerUnitY)
            CGContextSetAllowsFontSmoothing(context, false)
            CGContextSetShouldSmoothFonts(context, false)
            val geometry = Geometry(layout, margin, unitsHigh, shown)
            if (part != Part.WITHOUT_BOX) drawBox(context, geometry)
            if (part != Part.BOX_ONLY) drawWords(context, geometry, widthPx, heightPx, pixelsPerUnitX, pixelsPerUnitY)
            val pixels = if (keepPixels) CGBitmapContextGetData(context)?.readBytes(widthPx * heightPx * BYTES) else null
            val image = CGBitmapContextCreateImage(context) ?: return null
            val picture = CIImage(cGImage = image, options = mapOf<Any?, Any?>(kCIImageColorSpace to NSNull.`null`()))
            image.releaseIfSet()
            return CaptionPicture(picture, widthPx, heightPx, margin, unitsWide, unitsHigh, pixels)
        } finally {
            CGContextRelease(context)
        }
    }

    // Bottom to top the shadow of the words, the outline and the fill.
    private fun drawWords(context: CGContextRef?, geometry: Geometry, widthPx: Int, heightPx: Int, pixelsPerUnitX: Double, pixelsPerUnitY: Double) {
        val layout = geometry.layout
        layout.style.shadow?.let { drawShadow(context, geometry, it.color, it.softness, widthPx, heightPx, pixelsPerUnitX, pixelsPerUnitY) }
        layout.style.outlineColor?.let { strokeLines(context, geometry, it) }
        fillLines(context, geometry, layout.style.color)
    }

    // Where the words and the block sit in the picture, in canvas pixels at scale 1 with the origin at the bottom-left (Core Graphics') of a picture [unitsHigh] tall.
    private class Geometry(val layout: CoreTextCaptionLayout, val margin: Float, val unitsHigh: Float, val shown: Int) {
        val wordsX: Double = (margin + layout.wordsLeftPx).toDouble()
        val wordsTopFromTop: Double = (margin + layout.wordsTopPx).toDouble()
    }

    private fun drawBox(context: CGContextRef?, geometry: Geometry) {
        val layout = geometry.layout
        val box = layout.box ?: return
        setFill(context, box.color)
        val radius = min(CaptionCatalog.boxCornerEm(box.corners) * layout.emPx, min(layout.blockWidthPx, layout.blockHeightPx) / 2f).toDouble()
        val rect = CGRectMake(geometry.margin.toDouble(), (geometry.unitsHigh - geometry.margin - layout.blockHeightPx).toDouble(), layout.blockWidthPx.toDouble(), layout.blockHeightPx.toDouble())
        val path = CGPathCreateWithRoundedRect(rect, radius, radius, null)
        CGContextAddPath(context, path)
        CGContextFillPath(context)
        CGPathRelease(path)
    }

    private fun fillLines(context: CGContextRef?, geometry: Geometry, color: ArgbColor) {
        setFill(context, color)
        CGContextSetTextDrawingMode(context, CGTextDrawingMode.kCGTextFill)
        drawLines(context, geometry)
    }

    private fun strokeLines(context: CGContextRef?, geometry: Geometry, color: ArgbColor) {
        CGContextSetRGBStrokeColor(context, color.red(), color.green(), color.blue(), 1.0)
        CGContextSetLineWidth(context, geometry.layout.strokeWidthPx.toDouble())
        CGContextSetLineJoin(context, CGLineJoin.kCGLineJoinRound)
        CGContextSetLineCap(context, CGLineCap.kCGLineCapRound)
        CGContextSetTextDrawingMode(context, CGTextDrawingMode.kCGTextStroke)
        drawLines(context, geometry)
    }

    // Each line aligned in the words' block (not in the wrap width), its baseline where its ascent puts it below the line's top.
    private fun drawLines(context: CGContextRef?, geometry: Geometry) {
        val layout = geometry.layout
        if (layout.bent != null) return drawBent(context, geometry, layout.bent)
        for (line in layout.lines) {
            val x = geometry.wordsX + layout.lineX(line)
            val baselineFromTop = geometry.wordsTopFromTop + line.topPx + line.ascentPx
            CGContextSetTextPosition(context, x, geometry.unitsHigh - baselineFromTop)
            CTLineDraw(line.ref, context)
        }
    }

    // Bent words cluster by cluster: each moved to the middle of the words, then turned about the circle's centre (Android's `drawBent`; the turn's sign flips because y runs up here).
    private fun drawBent(context: CGContextRef?, geometry: Geometry, words: BentWords) {
        val layout = geometry.layout
        val centerX = geometry.wordsX + words.centerXPx
        val centerY = geometry.unitsHigh - (geometry.wordsTopFromTop + words.centerYPx)
        val placed = words.clusters.associateBy { it.cluster.index }
        layout.glyphs.forEachIndexed { index, parts ->
            val line = layout.lines[index]
            val x = geometry.wordsX + layout.lineX(line)
            val y = geometry.unitsHigh - (geometry.wordsTopFromTop + line.topPx + line.ascentPx)
            for (part in parts) {
                val piece = placed[part.cluster]?.takeIf { part.cluster < geometry.shown } ?: continue
                CGContextSaveGState(context)
                CGContextTranslateCTM(context, centerX, centerY)
                CGContextRotateCTM(context, -piece.degrees * PI / HALF_TURN)
                CGContextTranslateCTM(context, piece.shiftPx - centerX, -centerY)
                CGContextSetTextPosition(context, x, y)
                CTRunDraw(part.run, context, cValue<CFRange> { location = part.first.toLong(); length = part.count.toLong() })
                CGContextRestoreGState(context)
            }
        }
    }

    private fun setFill(context: CGContextRef?, color: ArgbColor) = CGContextSetRGBFillColor(context, color.red(), color.green(), color.blue(), 1.0)

    // How far the shadow reaches past the words: its offset, the blur's reach and the outline's width (ShadowLook.reachPx on Android).
    private fun shadowReachPx(layout: CoreTextCaptionLayout): Float {
        val shadow = layout.style.shadow ?: return 0f
        val outlined = if (layout.style.outlineColor != null) layout.strokeWidthPx else 0f
        val blur = CaptionCatalog.shadowBlurEm(shadow.softness) * layout.emPx
        return max(CaptionCatalog.shadowOffsetXEm(shadow.softness), CaptionCatalog.shadowOffsetYEm(shadow.softness)) * layout.emPx + CaptionCatalog.SHADOW_BLUR_REACH * blur + outlined
    }

    // The words' silhouette as a coverage mask, blurred, moved by the offset and laid under the text at the shadow's opacity, straight into the context's pixels.
    private fun drawShadow(
        context: CGContextRef?,
        geometry: Geometry,
        color: ArgbColor,
        softness: ShadowSoftness,
        widthPx: Int,
        heightPx: Int,
        pixelsPerUnitX: Double,
        pixelsPerUnitY: Double,
    ) {
        val layout = geometry.layout
        val coverage = silhouette(geometry, widthPx, heightPx, pixelsPerUnitX, pixelsPerUnitY)
        val sigma = ShadowBlur.sigmaOfRadius(CaptionCatalog.shadowBlurEm(softness) * layout.emPx) * ((pixelsPerUnitX + pixelsPerUnitY) / 2.0).toFloat()
        val soft = ShadowBlur.blurred(coverage, widthPx, heightPx, sigma)
        val pixels = CGBitmapContextGetData(context)?.reinterpret<UByteVar>() ?: return
        val shiftX = (CaptionCatalog.shadowOffsetXEm(softness) * layout.emPx * pixelsPerUnitX).roundToInt()
        // The picture's rows run top to bottom in memory; a shadow offset down is down in the picture.
        val shiftY = (CaptionCatalog.shadowOffsetYEm(softness) * layout.emPx * pixelsPerUnitY).roundToInt()
        val opacity = CaptionCatalog.shadowOpacity(softness)
        val red = color.red()
        val green = color.green()
        val blue = color.blue()
        for (y in 0 until heightPx) {
            val sourceY = y - shiftY
            if (sourceY < 0 || sourceY >= heightPx) continue
            for (x in 0 until widthPx) {
                val sourceX = x - shiftX
                if (sourceX < 0 || sourceX >= widthPx) continue
                val covered = (soft[sourceY * widthPx + sourceX].toInt() and BYTE_MASK) / BYTE_MAX * opacity
                // A glow is laid over itself (CaptionCatalog.GLOW_PASSES, two): what the first pass lets through, the second covers again.
                val shadowAlpha = if (softness == ShadowSoftness.GLOW) 1f - (1f - covered) * (1f - covered) else covered
                if (shadowAlpha <= 0f) continue
                val at = (y * widthPx + x) * BYTES
                // Premultiplied "over": shadow + destination x (1 - shadow alpha).
                val keep = 1f - shadowAlpha
                pixels[at] = (red * BYTE_MAX * shadowAlpha + pixels[at].toInt() * keep).roundToInt().coerceIn(0, BYTE_MASK).toUByte()
                pixels[at + 1] = (green * BYTE_MAX * shadowAlpha + pixels[at + 1].toInt() * keep).roundToInt().coerceIn(0, BYTE_MASK).toUByte()
                pixels[at + 2] = (blue * BYTE_MAX * shadowAlpha + pixels[at + 2].toInt() * keep).roundToInt().coerceIn(0, BYTE_MASK).toUByte()
                pixels[at + 3] = (BYTE_MAX * shadowAlpha + pixels[at + 3].toInt() * keep).roundToInt().coerceIn(0, BYTE_MASK).toUByte()
            }
        }
    }

    // The words (and their outline, when there is one) drawn in one colour into a one-byte-per-pixel coverage context, the picture's size, top row first.
    private fun silhouette(geometry: Geometry, widthPx: Int, heightPx: Int, pixelsPerUnitX: Double, pixelsPerUnitY: Double): ByteArray {
        val context = CGBitmapContextCreate(null, widthPx.toULong(), heightPx.toULong(), BITS.toULong(), widthPx.toULong(), null, CGImageAlphaInfo.kCGImageAlphaOnly.value) ?: return ByteArray(widthPx * heightPx)
        try {
            CGContextScaleCTM(context, pixelsPerUnitX, pixelsPerUnitY)
            CGContextSetAllowsFontSmoothing(context, false)
            CGContextSetShouldSmoothFonts(context, false)
            CGContextSetRGBFillColor(context, 0.0, 0.0, 0.0, 1.0)
            CGContextSetRGBStrokeColor(context, 0.0, 0.0, 0.0, 1.0)
            if (geometry.layout.style.outlineColor != null) {
                CGContextSetLineWidth(context, geometry.layout.strokeWidthPx.toDouble())
                CGContextSetLineJoin(context, CGLineJoin.kCGLineJoinRound)
                CGContextSetLineCap(context, CGLineCap.kCGLineCapRound)
                CGContextSetTextDrawingMode(context, CGTextDrawingMode.kCGTextFillStroke)
            } else {
                CGContextSetTextDrawingMode(context, CGTextDrawingMode.kCGTextFill)
            }
            drawLines(context, geometry)
            val data = CGBitmapContextGetData(context) ?: return ByteArray(widthPx * heightPx)
            return data.readBytes(widthPx * heightPx)
        } finally {
            CGContextRelease(context)
        }
    }

    private const val MARGIN_PX = 2f
    private const val MAX_SIDE_PX = 4096.0
    private const val BITS = 8
    private const val BYTES = 4
    private const val BYTE_MASK = 0xFF
    private const val BYTE_MAX = 255f
    private const val HALF_TURN = 180.0
}
