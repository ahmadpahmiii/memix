package app.memix.engine.video.compositor

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFRetain
import platform.CoreGraphics.CGAffineTransform
import platform.CoreGraphics.CGAffineTransformMake
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIColor
import platform.CoreImage.CIContext
import platform.CoreImage.CIImage
import platform.CoreImage.kCIContextCacheIntermediates
import platform.CoreImage.kCIContextOutputColorSpace
import platform.CoreImage.kCIContextWorkingColorSpace
import platform.CoreImage.kCIContextWorkingFormat
import platform.CoreImage.kCIFormatRGBA8
import platform.CoreImage.kCIImageColorSpace
import platform.CoreVideo.CVPixelBufferRef
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSNull
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointed

/**
 * The one Core Image context of the app's video compositing, shared by the preview, the export and every frame (a context holds the GPU state and its caches, so
 * it is made once). Created without an explicit Metal device: on iOS a `CIContext` made from options is GPU-backed by Metal. No colour management (working and
 * output colour space `NSNull`): the pixels the decoder hands over are written back unchanged, with BT.709 stated on the output buffer, so a frame with and
 * without the watermark has the same colours (hand check 19). 8-bit working format: the video is 8-bit, half the memory traffic of the default.
 */
@OptIn(ExperimentalForeignApi::class)
internal object SharedCoreImage {
    val context: CIContext by lazy {
        val none = NSNull.`null`()
        CIContext.contextWithOptions(
            mapOf<Any?, Any?>(
                kCIContextWorkingColorSpace to none,
                kCIContextOutputColorSpace to none,
                kCIContextWorkingFormat to kCIFormatRGBA8,
                kCIContextCacheIntermediates to false,
            ),
        )
    }

    /** Options for an image made from a decoded buffer: its pixels are already in the working space. */
    val uncolouredImage: Map<Any?, Any?> by lazy { mapOf<Any?, Any?>(kCIImageColorSpace to NSNull.`null`()) }
}

/** The map as the `CGAffineTransform` Core Image applies; [Affine.flipped] has already moved it to Core Image's bottom-left origin. */
@OptIn(ExperimentalForeignApi::class)
internal fun Affine.toCg(): CValue<CGAffineTransform> = CGAffineTransformMake(a, b, c, d, tx, ty)

/** [rect] (top-left origin) in a frame [frameHeight] tall as Core Image's rectangle (bottom-left origin). */
@OptIn(ExperimentalForeignApi::class)
internal fun PixelRect.toCi(frameHeight: Double): CValue<CGRect> = CGRectMake(x, frameHeight - y - height, width, height)

/** A solid colour as a Core Image picture of infinite extent; [argb] is 0xAARRGGBB. */
@OptIn(ExperimentalForeignApi::class)
internal fun solidColour(argb: Long): CIImage {
    val alpha = ((argb shr ALPHA_SHIFT) and BYTE) / BYTE_MAX
    val red = ((argb shr RED_SHIFT) and BYTE) / BYTE_MAX
    val green = ((argb shr GREEN_SHIFT) and BYTE) / BYTE_MAX
    val blue = (argb and BYTE) / BYTE_MAX
    return CIImage.imageWithColor(CIColor.colorWithRed(red, green, blue, alpha))
}

/**
 * A CoreFoundation string constant as the Foundation object a Kotlin map must hold as a key: the constants of CoreVideo come as `CFStringRef` pointers, which
 * Kotlin would box as a pointer value, not as the `NSString` the dictionary needs.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun cfKey(constant: CPointer<out CPointed>?): Any? = CFBridgingRelease(CFRetain(constant))

@OptIn(ExperimentalForeignApi::class)
internal fun CVPixelBufferRef.asImage(): CIImage = CIImage.imageWithCVPixelBuffer(this, SharedCoreImage.uncolouredImage)

private const val ALPHA_SHIFT = 24
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val BYTE = 0xFFL
private const val BYTE_MAX = 255.0
