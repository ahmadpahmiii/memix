package app.memix.engine.segmentation

import app.memix.core.domain.Logger
import app.memix.core.domain.segmentation.CutoutMask
import app.memix.core.domain.segmentation.SegmentationFailure
import app.memix.core.domain.segmentation.SegmentationLimits
import app.memix.core.domain.segmentation.SegmentationOutcome
import app.memix.core.domain.segmentation.SegmentationTimings
import app.memix.core.model.project.PixelSize
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeSource
import kotlinx.cinterop.BetaInteropApi
import cnames.structs.__CFNumber
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.plus
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberIntType
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGDataProviderCreateWithCFData
import platform.CoreGraphics.CGDataProviderRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageCreate
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGColorRenderingIntent
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetPixelFormatType
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelFormatType_OneComponent32Float
import platform.CoreVideo.kCVPixelFormatType_OneComponent8
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSError
import platform.Foundation.NSMutableData
import platform.Foundation.NSURL
import platform.ImageIO.CGImageDestinationAddImage
import platform.ImageIO.CGImageDestinationCreateWithData
import platform.ImageIO.CGImageDestinationFinalize
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceRef
import platform.ImageIO.kCGImagePropertyPixelHeight
import platform.ImageIO.kCGImagePropertyPixelWidth
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceShouldCacheImmediately
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize
import platform.Vision.VNGenerateForegroundInstanceMaskRequest
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNInstanceMaskObservation

/**
 * Photo cut-out on iOS (P7-07a): `VNGenerateForegroundInstanceMaskRequest` (iOS 17, always there at our deployment target; the model is part of iOS, nothing to download),
 * the twin of Android's `MlKitSegmenter`. One photo at a time. The picture is decoded by ImageIO at [SegmentationLimits.INPUT_LONG_SIDE_PX] on its long side with its EXIF turn
 * applied (so the mask has the picture's proportions at the size Android's has), Vision finds the foreground instances, and the mask of **all** of them together is written as a
 * grayscale PNG: ML Kit's foreground confidence mask also joins every subject, so a person with a pet and an object comes out as one cut, which the refine brush then trims.
 *
 * Vision can't be interrupted once it runs (a second or two on a phone), so a cancel lands between the steps; every Core Foundation object made here is released on every path.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class VisionPhotoSegmenter(
    private val filesDirectory: String,
    private val workDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) {
    private val onePhotoAtATime = Mutex()

    suspend fun segment(sourcePath: String): SegmentationOutcome = onePhotoAtATime.withLock {
        withContext(workDispatcher) {
            try {
                segmentNow(sourcePath)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                logger.error(TAG, "Out of memory segmenting a picture", e)
                SegmentationOutcome.Failed(SegmentationFailure.OUT_OF_MEMORY)
            } catch (e: Exception) {
                logger.error(TAG, "Segmentation failed", e)
                SegmentationOutcome.Failed(SegmentationFailure.UNEXPECTED)
            }
        }
    }

    private suspend fun segmentNow(sourcePath: String): SegmentationOutcome {
        val started = TimeSource.Monotonic.markNow()
        val picture = decode("$filesDirectory/$sourcePath") ?: return SegmentationOutcome.Failed(SegmentationFailure.SOURCE_UNREADABLE)
        try {
            val decoded = started.elapsedNow()
            currentCoroutineContext().ensureActive()
            val levels = autoreleasepool { foregroundLevels(picture) } ?: return SegmentationOutcome.Failed(SegmentationFailure.UNEXPECTED)
            val modelled = started.elapsedNow()
            currentCoroutineContext().ensureActive()
            val timings = { SegmentationTimings(decoded.inWholeMilliseconds, (modelled - decoded).inWholeMilliseconds, (started.elapsedNow() - modelled).inWholeMilliseconds) }
            if (levels.foregroundShare < SegmentationLimits.NOTHING_FOUND_BELOW_COVERAGE) return SegmentationOutcome.NothingFound(timings())
            val png = grayPng(levels.bytes, levels.width, levels.height) ?: return SegmentationOutcome.Failed(SegmentationFailure.UNEXPECTED)
            val result = timings()
            logger.debug(TAG, "Segmented ${levels.width}x${levels.height}: decode ${result.decodeMillis} ms, model ${result.modelMillis} ms, mask ${result.maskMillis} ms")
            return SegmentationOutcome.Found(CutoutMask(png, PixelSize(levels.width, levels.height)), result)
        } finally {
            CGImageRelease(picture)
        }
    }

    // The picture upright, at most INPUT_LONG_SIDE_PX on its long side, never scaled up; null when the file is missing or isn't a picture. The caller releases it.
    private fun decode(path: String): CGImageRef? = memScoped {
        val url = CFBridgingRetain(NSURL.fileURLWithPath(path)) ?: return@memScoped null
        val source = CGImageSourceCreateWithURL(url.reinterpret(), null)
        CFRelease(url)
        if (source == null) return@memScoped null
        // ImageIO scales a small picture UP to the thumbnail size, so the limit is never above the file's own long side.
        val limit = alloc<IntVar>().also { it.value = minOf(SegmentationLimits.INPUT_LONG_SIDE_PX, longSideOf(source)) }
        val limitNumber = CFNumberCreate(null, kCFNumberIntType, limit.ptr)
        val options = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceShouldCacheImmediately, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, limitNumber)
        val image = CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
        CFRelease(options)
        CFRelease(limitNumber)
        CFRelease(source)
        image
    }

    // The file's own long side in pixels (its coded size: a turn doesn't change the longer side); the limit when ImageIO can't say.
    private fun longSideOf(source: CGImageSourceRef): Int = memScoped {
        val properties = CGImageSourceCopyPropertiesAtIndex(source, 0u, null) ?: return@memScoped SegmentationLimits.INPUT_LONG_SIDE_PX
        val width = alloc<IntVar>()
        val height = alloc<IntVar>()
        // CFNumberGetValue crashes on a null number: only a property that is there is read.
        val widthNumber = CFDictionaryGetValue(properties, kCGImagePropertyPixelWidth)?.reinterpret<__CFNumber>()
        val heightNumber = CFDictionaryGetValue(properties, kCGImagePropertyPixelHeight)?.reinterpret<__CFNumber>()
        val hasWidth = widthNumber != null && CFNumberGetValue(widthNumber, kCFNumberIntType, width.ptr)
        val hasHeight = heightNumber != null && CFNumberGetValue(heightNumber, kCFNumberIntType, height.ptr)
        CFRelease(properties)
        if (hasWidth && hasHeight) maxOf(1, width.value, height.value) else SegmentationLimits.INPUT_LONG_SIDE_PX
    }

    private class Levels(val bytes: ByteArray, val width: Int, val height: Int, val foregroundShare: Float)

    // Runs Vision on [picture] and reads the mask of every foreground instance, at the picture's size, as 0..255 levels. Null when Vision fails.
    private fun foregroundLevels(picture: CGImageRef): Levels? {
        val handler = VNImageRequestHandler(cGImage = picture, options = emptyMap<Any?, Any?>())
        val request = VNGenerateForegroundInstanceMaskRequest()
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!handler.performRequests(listOf(request), error.ptr)) {
                logger.error(TAG, "Vision failed with code ${error.value?.code}: ${error.value?.localizedDescription}", null)
                return null
            }
        }
        val observation = request.results?.firstOrNull() as? VNInstanceMaskObservation ?: return Levels(ByteArray(0), 0, 0, 0f)
        val instances = observation.allInstances
        if (instances.count == 0uL) return Levels(ByteArray(0), 0, 0, 0f)
        // Created for the caller to release (CF_RETURNS_RETAINED in Vision's header).
        val buffer = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            observation.generateScaledMaskForImageForInstances(instances, handler, error.ptr)
        } ?: return null
        try {
            return levelsOf(buffer, CGImageGetWidth(picture).toInt(), CGImageGetHeight(picture).toInt())
        } finally {
            CVPixelBufferRelease(buffer)
        }
    }

    // The mask buffer (a float per pixel, or a byte) as levels. Vision's scaled mask has the handler's image size; a different size is read as it is.
    private fun levelsOf(buffer: CVPixelBufferRef, expectedWidth: Int, expectedHeight: Int): Levels? {
        val width = CVPixelBufferGetWidth(buffer).toInt()
        val height = CVPixelBufferGetHeight(buffer).toInt()
        if (width <= 0 || height <= 0) return null
        if (width != expectedWidth || height != expectedHeight) logger.debug(TAG, "Vision's mask is ${width}x$height for a ${expectedWidth}x$expectedHeight picture")
        val format = CVPixelBufferGetPixelFormatType(buffer)
        if (format != kCVPixelFormatType_OneComponent32Float && format != kCVPixelFormatType_OneComponent8) return null
        CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
        try {
            val base = CVPixelBufferGetBaseAddress(buffer) ?: return null
            val rowBytes = CVPixelBufferGetBytesPerRow(buffer).toInt()
            val bytes = ByteArray(width * height)
            var foreground = 0
            for (y in 0 until height) {
                val row = (base.reinterpret<ByteVar>() + (y * rowBytes).toLong()) ?: return null
                for (x in 0 until width) {
                    val level = if (format == kCVPixelFormatType_OneComponent32Float) {
                        (row.reinterpret<FloatVar>()[x].coerceIn(0f, 1f) * MAX_LEVEL + ROUND).toInt()
                    } else {
                        row[x].toInt() and MAX_LEVEL
                    }
                    if (level >= HALF_LEVEL) foreground++
                    bytes[y * width + x] = level.toByte()
                }
            }
            return Levels(bytes, width, height, foreground.toFloat() / (width * height))
        } finally {
            CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
        }
    }

    // One byte per pixel as an 8-bit grayscale PNG (opaque; red = green = blue = the level once decoded), through a CGImage whose rows are top first.
    private fun grayPng(levels: ByteArray, width: Int, height: Int): ByteArray? {
        val data = levels.toNSData()
        val dataRef = CFBridgingRetain(data)
        val provider = CGDataProviderCreateWithCFData(dataRef?.reinterpret())
        val space = CGColorSpaceCreateDeviceGray()
        val image = CGImageCreate(width.toULong(), height.toULong(), BITS.toULong(), BITS.toULong(), width.toULong(), space, CGImageAlphaInfo.kCGImageAlphaNone.value, provider, null, false, CGColorRenderingIntent.kCGRenderingIntentDefault)
        CGColorSpaceRelease(space)
        CGDataProviderRelease(provider)
        if (dataRef != null) CFRelease(dataRef)
        if (image == null) return null
        try {
            val output = NSMutableData()
            val outputRef = CFBridgingRetain(output)
            val typeName = CFBridgingRetain(PNG_TYPE)
            val destination = CGImageDestinationCreateWithData(outputRef?.reinterpret(), typeName?.reinterpret(), 1u, null)
            if (typeName != null) CFRelease(typeName)
            val written = destination != null && run {
                CGImageDestinationAddImage(destination, image, null)
                CGImageDestinationFinalize(destination)
            }
            if (destination != null) CFRelease(destination)
            if (outputRef != null) CFRelease(outputRef)
            return if (written) output.toByteArray() else null
        } finally {
            CGImageRelease(image)
        }
    }

    private companion object {
        const val TAG = "VisionPhotoSegmenter"
        const val PNG_TYPE = "public.png"
        const val MAX_LEVEL = 255
        const val HALF_LEVEL = 128
        const val ROUND = 0.5f
        const val BITS = 8
    }
}
