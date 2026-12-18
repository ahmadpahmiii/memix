package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.text.CaptionFontSource
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.WatermarkCatalog
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterInputPixelBufferAdaptor
import platform.CoreImage.CIContext
import platform.CoreImage.CIImage
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMSampleBufferRef
import platform.CoreVideo.CVPixelBufferPoolCreatePixelBuffer
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.kCVPixelBufferHeightKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelBufferWidthKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetCurrentContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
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


/**
 * The "Memix" mark of a free export (spec P1-13): the same text, size (4% of the short side), margins (3% from the left and from the top), white 80% fill and
 * 50% shadow as Android's `WatermarkOverlay`, top-left, in the wordmark font Anton.
 *
 * It is drawn by the export itself, not by Core Animation: `AVVideoCompositionCoreAnimationTool` is documented for export sessions, raises on a player item, and
 * nothing promises it for `AVAssetReaderVideoCompositionOutput`. The mark is rendered once into a transparent picture of the frame's size (a `CATextLayer`
 * drawn into an image context), and [WatermarkedFrames] lays it over each frame with Core Image into a buffer of the writer's pool, keeping the frame's time.
 *
 * **P7-04a1:** the custom compositor draws the mark itself, as the last thing in each frame, and the export stops using [frames]. The mark's left edge is the
 * text origin, not the ink: Android trims the font's left side bearing and this does not (about one pixel at 1080p; a hand check compares both).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosWatermark(private val fonts: CaptionFontSource, private val logger: Logger) {
    // The provider reads the font's bytes in place for as long as the font lives, so the data is kept with it: both last as long as the process.
    private var fontData: NSData? = null
    private var wordmark: CGFontRef? = null

    /** Reads the bundled wordmark font once. Call before [frames]. */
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

    /**
     * The mark drawn over each frame of [widthPx] x [heightPx] before it goes to [input] (which must not be added to a started writer yet); null when the mark or
     * the writer's buffer pool can't be made, which the export treats as a failure: a free export never goes out without its mark.
     */
    fun frames(widthPx: Int, heightPx: Int, input: AVAssetWriterInput): WatermarkedFrames? {
        val mark = markPicture(widthPx, heightPx) ?: return null
        val attributes: Map<Any?, Any?> = mapOf(
            kCVPixelBufferPixelFormatTypeKey to kCVPixelFormatType_32BGRA,
            kCVPixelBufferWidthKey to widthPx,
            kCVPixelBufferHeightKey to heightPx,
        )
        val adaptor = AVAssetWriterInputPixelBufferAdaptor.assetWriterInputPixelBufferAdaptorWithAssetWriterInput(input, attributes)
        return WatermarkedFrames(adaptor, mark, CIContext.contextWithOptions(null))
    }

    // A transparent picture of the whole frame with the mark in it, rendered once. UIKit's image context has its origin at the top left, like the margins.
    private fun markPicture(widthPx: Int, heightPx: Int): CIImage? {
        val shortSidePx = minOf(widthPx, heightPx)
        val fontSizePx = WatermarkCatalog.fontSizePx(shortSidePx).toDouble()
        val font = fontOf(fontSizePx)
        val ascent = CTFontGetAscent(font)
        val capHeight = CTFontGetCapHeight(font)
        val lineHeight = ascent + CTFontGetDescent(font)

        val mark = CATextLayer()
        mark.string = WatermarkCatalog.TEXT
        mark.font = font
        mark.fontSize = fontSizePx
        mark.alignmentMode = kCAAlignmentLeft
        // Pixels, not points: the picture is made at the frame's own size.
        mark.contentsScale = 1.0
        mark.foregroundColor = UIColor.whiteColor.colorWithAlphaComponent(WHITE_ALPHA).CGColor
        mark.shadowColor = UIColor.blackColor.CGColor
        mark.shadowOpacity = SHADOW_ALPHA
        mark.shadowRadius = fontSizePx * WatermarkCatalog.SHADOW_BLUR_OF_FONT_SIZE
        mark.shadowOffset = CGSizeMake(0.0, 0.0)
        // The layer's top sits so the capital letters' top edge is the margin below the frame's top; a little wider than the text so the shadow isn't cut off.
        val layerTop = WatermarkCatalog.marginTopPx(shortSidePx) - (ascent - capHeight)
        mark.frame = CGRectMake(WatermarkCatalog.marginLeftPx(shortSidePx).toDouble(), layerTop, fontSizePx * MARK_WIDTH_EM, lineHeight)

        val parent = CALayer()
        parent.frame = CGRectMake(0.0, 0.0, widthPx.toDouble(), heightPx.toDouble())
        parent.addSublayer(mark)
        UIGraphicsBeginImageContextWithOptions(CGSizeMake(widthPx.toDouble(), heightPx.toDouble()), false, 1.0)
        val context = UIGraphicsGetCurrentContext()
        parent.renderInContext(context)
        val picture = UIGraphicsGetImageFromCurrentImageContext()
        UIGraphicsEndImageContext()
        val cgImage = picture?.CGImage ?: return null
        return CIImage(cGImage = cgImage)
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

/** Lays the mark over each frame and appends the result with the frame's own time. One per export; used from the export's copy loop only. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class WatermarkedFrames(private val adaptor: AVAssetWriterInputPixelBufferAdaptor, private val mark: CIImage, private val context: CIContext) {
    /** Draws the mark on [sample]'s picture and appends it; false when anything fails (the writer's error says why). The sample stays the caller's. */
    fun append(sample: CMSampleBufferRef): Boolean {
        val source = CMSampleBufferGetImageBuffer(sample) ?: return false
        val pool = adaptor.pixelBufferPool ?: return false
        return memScoped {
            val out = alloc<CVPixelBufferRefVar>()
            if (CVPixelBufferPoolCreatePixelBuffer(null, pool, out.ptr) != 0) return@memScoped false
            val target = out.value ?: return@memScoped false
            try {
                val frame = CIImage.imageWithCVPixelBuffer(source)
                context.render(mark.imageByCompositingOverImage(frame), toCVPixelBuffer = target)
                adaptor.appendPixelBuffer(target, withPresentationTime = CMSampleBufferGetPresentationTimeStamp(sample))
            } finally {
                CVPixelBufferRelease(target)
            }
        }
    }
}

private const val WHITE_ALPHA = 0.8
private const val SHADOW_ALPHA = 0.5f
