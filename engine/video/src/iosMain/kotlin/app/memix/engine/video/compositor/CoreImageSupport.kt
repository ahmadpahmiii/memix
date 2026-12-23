package app.memix.engine.video.compositor

import kotlinx.cinterop.CPointed
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFRelease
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
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNull
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification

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
        val made = CIContext.contextWithOptions(
            mapOf<Any?, Any?>(
                kCIContextWorkingColorSpace to none,
                kCIContextOutputColorSpace to none,
                kCIContextWorkingFormat to kCIFormatRGBA8,
                kCIContextCacheIntermediates to false,
            ),
        )
        // The system asks apps to give memory back: Core Image's own caches are the first to go.
        NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidReceiveMemoryWarningNotification, null, null) { _ -> made.clearCaches() }
        made
    }

    /** Lets Core Image drop its caches, when an export ends. */
    fun clearCaches() = context.clearCaches()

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
 * [toFrame] (top-left pixels to top-left pixels) applied to this picture, which is [sourceHeight] tall, into a frame [targetHeight] tall. Told to sample
 * down-scaled pictures with Core Image's high-quality downsample when the map shrinks them a lot.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun CIImage.placedBy(toFrame: Affine, sourceHeight: Double, targetHeight: Double): CIImage {
    val scale = minOf(kotlin.math.abs(toFrame.a) + kotlin.math.abs(toFrame.b), kotlin.math.abs(toFrame.c) + kotlin.math.abs(toFrame.d))
    return imageByApplyingTransform(toFrame.flipped(sourceHeight, targetHeight).toCg(), scale < DOWNSAMPLE_BELOW_SCALE)
}

private const val DOWNSAMPLE_BELOW_SCALE = 0.6

/** Lets go of a Core Foundation object this code made or retained; one that was never made (null) is left alone, which `CFRelease` itself would crash on. */
@OptIn(ExperimentalForeignApi::class)
internal fun CPointer<out CPointed>?.releaseIfSet() {
    if (this != null) CFRelease(this)
}

@OptIn(ExperimentalForeignApi::class)
internal fun CVPixelBufferRef.asImage(): CIImage = CIImage.imageWithCVPixelBuffer(this, SharedCoreImage.uncolouredImage)

private const val ALPHA_SHIFT = 24
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val BYTE = 0xFFL
private const val BYTE_MAX = 255.0
