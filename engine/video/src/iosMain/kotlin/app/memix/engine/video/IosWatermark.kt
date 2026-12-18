package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.text.CaptionFontSource
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.WatermarkCatalog
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.AVVideoCompositionCoreAnimationTool
import platform.CoreGraphics.CGFontCreateWithDataProvider
import platform.CoreGraphics.CGFontRef
import platform.CoreGraphics.CGDataProviderCreateWithData
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreText.CTFontCreateWithGraphicsFont
import platform.CoreText.CTFontCreateUIFontForLanguage
import platform.CoreText.CTFontGetAscent
import platform.CoreText.CTFontGetCapHeight
import platform.CoreText.CTFontGetDescent
import platform.CoreText.CTFontRef
import platform.CoreText.kCTFontUIFontEmphasizedSystem
import platform.Foundation.NSData
import platform.Foundation.create
import platform.QuartzCore.CALayer
import platform.QuartzCore.CATextLayer
import platform.QuartzCore.kCAAlignmentLeft
import platform.UIKit.UIColor

private const val WHITE_ALPHA = 0.8
private const val SHADOW_ALPHA = 0.5f

/**
 * The "Memix" mark of a free export (spec P1-13): the same text, size, margins, color and shadow as Android's `WatermarkOverlay`, top-left, drawn in
 * the wordmark font Anton. It is a Core Animation layer composited by `AVVideoCompositionCoreAnimationTool`, which AVFoundation applies after its own
 * instructions in an export, so the frame size is all it needs.
 *
 * **Seam for P7-04a1:** the animation tool only works with the built-in compositor. The custom compositor of P7-04a1 draws the mark itself, as the last
 * thing in each frame, and stops calling [attach]. A Core Animation layer's origin is at the lower left in video, which is why the top margin is
 * measured down from the frame's height. The mark's left edge is the text origin, not the ink: Android trims the font's left side bearing and this does
 * not, which moves the mark about one pixel at 1080p (a hand check compares both).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosWatermark(private val fonts: CaptionFontSource, private val logger: Logger) {
    // The provider reads the font's bytes in place for as long as the font lives, so the data is kept with it: both last as long as the process.
    private var fontData: NSData? = null
    private var wordmark: CGFontRef? = null

    /** Reads the bundled wordmark font once. Call before [attach]. */
    suspend fun prepare() {
        if (wordmark != null) return
        try {
            val file = CaptionCatalog.fonts.first { it.id == WatermarkCatalog.FONT_ID }.fileName
            val bytes = fonts.read(file)
            val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
            wordmark = CGFontCreateWithDataProvider(CGDataProviderCreateWithData(null, data.bytes, data.length, null))
            fontData = data
        } catch (e: Exception) {
            logger.error(TAG, "The wordmark font couldn't be read; the mark uses the system's bold font", e)
        }
    }

    /** Puts the mark on [composition], which renders frames of [widthPx] x [heightPx]. */
    fun attach(composition: AVMutableVideoComposition, widthPx: Int, heightPx: Int) {
        val shortSidePx = minOf(widthPx, heightPx)
        val fontSizePx = WatermarkCatalog.fontSizePx(shortSidePx).toDouble()
        val font = fontOf(fontSizePx)
        val ascent = CTFontGetAscent(font)
        val capHeight = CTFontGetCapHeight(font)
        val lineHeight = ascent + CTFontGetDescent(font)
        // The layer's top sits so the capital letters' top edge is the margin below the frame's top (origin at the lower left).
        val layerTop = heightPx - WatermarkCatalog.marginTopPx(shortSidePx) + ascent - capHeight

        val mark = CATextLayer()
        mark.string = WatermarkCatalog.TEXT
        mark.font = font
        mark.fontSize = fontSizePx
        mark.alignmentMode = kCAAlignmentLeft
        // Pixels, not points: the frame is rendered offscreen at its own size.
        mark.contentsScale = 1.0
        mark.foregroundColor = UIColor.whiteColor.colorWithAlphaComponent(WHITE_ALPHA).CGColor
        mark.shadowColor = UIColor.blackColor.CGColor
        mark.shadowOpacity = SHADOW_ALPHA
        mark.shadowRadius = fontSizePx * WatermarkCatalog.SHADOW_BLUR_OF_FONT_SIZE
        mark.shadowOffset = CGSizeMake(0.0, 0.0)
        // A little wider and taller than the text so the shadow isn't cut off.
        mark.frame = CGRectMake(WatermarkCatalog.marginLeftPx(shortSidePx).toDouble(), layerTop - lineHeight, fontSizePx * MARK_WIDTH_EM, lineHeight)

        val frame = CGRectMake(0.0, 0.0, widthPx.toDouble(), heightPx.toDouble())
        val parent = CALayer()
        parent.frame = frame
        val video = CALayer()
        video.frame = frame
        parent.addSublayer(video)
        parent.addSublayer(mark)
        composition.setAnimationTool(AVVideoCompositionCoreAnimationTool.videoCompositionCoreAnimationToolWithPostProcessingAsVideoLayer(video, inLayer = parent))
    }

    private fun fontOf(sizePx: Double): CTFontRef? {
        val cgFont = wordmark
        return if (cgFont != null) CTFontCreateWithGraphicsFont(cgFont, sizePx, null, null) else CTFontCreateUIFontForLanguage(kCTFontUIFontEmphasizedSystem, sizePx, null)
    }

    private companion object {
        const val TAG = "IosWatermark"

        /** "Memix" in a condensed face is about 2.2 em wide; this leaves room for the shadow. */
        const val MARK_WIDTH_EM = 3.0
    }
}
