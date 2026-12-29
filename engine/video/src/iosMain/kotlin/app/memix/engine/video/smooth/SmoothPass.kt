package app.memix.engine.video.smooth

import app.memix.engine.video.AppActivity
import app.memix.engine.video.MediaException
import app.memix.engine.video.awaitForeground
import app.memix.engine.video.awaitReady
import app.memix.engine.video.cfKey
import app.memix.engine.video.cmTimeToMicros
import app.memix.engine.video.compositor.PictureKernels
import app.memix.engine.video.compositor.asImage
import app.memix.engine.video.compositor.vector2
import app.memix.engine.video.copies.CopyException
import app.memix.engine.video.copies.SmoothSlow
import app.memix.engine.video.finish
import app.memix.engine.video.microsToCMTime
import app.memix.engine.video.problemOf
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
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
import kotlinx.coroutines.ensureActive
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderOutput
import platform.AVFoundation.AVAssetReaderStatusFailed
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterInputPixelBufferAdaptor
import platform.CoreFoundation.CFRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreImage.CIContext
import platform.CoreImage.CIImage
import platform.CoreImage.kCIContextCacheIntermediates
import platform.CoreImage.kCIContextOutputColorSpace
import platform.CoreImage.kCIContextWorkingColorSpace
import platform.CoreImage.kCIContextWorkingFormat
import platform.CoreImage.kCIFormatRGBAh
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMTimeMake
import platform.CoreVideo.CVBufferPropagateAttachments
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferPoolCreatePixelBuffer
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferRetain
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferHeightKey
import platform.CoreVideo.kCVPixelBufferIOSurfacePropertiesKey
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelBufferMetalCompatibilityKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelBufferWidthKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSData
import platform.Foundation.NSNull
import platform.Foundation.create

/**
 * Draws the pictures of a smooth copy (L-59), the iOS twin of Android's `SmoothEffect`: the file's pictures ([widthPx] x [heightPx], 32BGRA, with the file's own times) come in through a reader,
 * and the ones filmed at [filmedUs] go to the writer, evenly spaced at the usual rate. `IosCopyMaker` gives them their places in the file afterwards. Used once; blocks the thread it runs on.
 */
@OptIn(ExperimentalForeignApi::class)
internal class SmoothPass(private val filmedUs: LongArray, private val widthPx: Int, private val heightPx: Int) {
    private val steps = SmoothSteps(filmedUs)
    private val moves = SmoothShading.smallSizeOf(widthPx, heightPx).let { (width, height) -> PictureMoves(width, height) }

    // The file's last two pictures, held until the next one comes.
    private var before: CVPixelBufferRef? = null
    private var after: CVPixelBufferRef? = null

    // Where things moved between those two, there and back; null while it isn't known, or when they are different scenes.
    private var isMeasured = false
    private var measured: Pair<CIImage, CIImage>? = null

    // Its own, in half floats: the movement has a sign and finer steps than the 8 bits of the app's shared context. No colour management, as there.
    private val context: CIContext by lazy {
        val none = NSNull.`null`()
        CIContext.contextWithOptions(
            mapOf<Any?, Any?>(kCIContextWorkingColorSpace to none, kCIContextOutputColorSpace to none, kCIContextWorkingFormat to kCIFormatRGBAh, kCIContextCacheIntermediates to false),
        )
    }

    /** Writes every picture and finishes the file. [input] is not added to [writer] yet, [reader] and [writer] are not started. [onProgress] gets 0 to 1. */
    suspend fun run(reader: AVAssetReader, output: AVAssetReaderOutput, writer: AVAssetWriter, input: AVAssetWriterInput, onProgress: (Float) -> Unit) {
        val adaptor = AVAssetWriterInputPixelBufferAdaptor.assetWriterInputPixelBufferAdaptorWithAssetWriterInput(input, bufferAttributes())
        writer.addInput(input)
        if (!reader.startReading()) throw MediaException(problemOf(reader.error, reading = true, AppActivity.wasLeftWhileHolding), "The source couldn't be read: ${reader.error?.code}")
        if (!writer.startWriting()) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The file couldn't be started: ${writer.error?.code}")
        writer.startSessionAtSourceTime(microsToCMTime(0L))
        try {
            var isLast = false
            while (true) {
                coroutineContext.ensureActive()
                awaitForeground()
                val step = steps.take(isLast)
                if (step != null) {
                    input.awaitReady(writer)
                    autoreleasepool { write(step, adaptor, writer) }
                    onProgress((step.index + 1f) / filmedUs.size)
                    if (step.index % PICTURES_PER_COLLECTION == 0) collect()
                } else if (isLast) {
                    break
                } else {
                    isLast = !autoreleasepool { readNext(reader, output) }
                }
            }
        } finally {
            before?.let { CVPixelBufferRelease(it) }
            after?.let { CVPixelBufferRelease(it) }
            before = null
            after = null
            measured = null
        }
        input.markAsFinished()
        finish(writer)
    }

    // Each picture leaves Core Image wrappers that hold frame buffers until Kotlin's collector runs, and it can't see how big those are.
    @OptIn(NativeRuntimeApi::class)
    private fun collect() = GC.schedule()

    private fun readNext(reader: AVAssetReader, output: AVAssetReaderOutput): Boolean {
        val sample = output.copyNextSampleBuffer()
        if (sample == null) {
            if (reader.status == AVAssetReaderStatusFailed) throw MediaException(problemOf(reader.error, reading = true, AppActivity.wasLeftWhileHolding), "The source stopped: ${reader.error?.code}")
            return false
        }
        try {
            val picture = CMSampleBufferGetImageBuffer(sample) ?: return true
            CVPixelBufferRetain(picture)
            before?.let { CVPixelBufferRelease(it) }
            before = after
            after = picture
            moves.onPicture()
            isMeasured = false
            measured = null
            steps.onPicture(cmTimeToMicros(CMSampleBufferGetPresentationTimeStamp(sample)))
        } finally {
            CFRelease(sample)
        }
        return true
    }

    private fun write(step: SmoothSteps.Step, adaptor: AVAssetWriterInputPixelBufferAdaptor, writer: AVAssetWriter) {
        val earlier = before
        val later = checkNotNull(after)
        // Across a cut the last picture before it stays.
        val moved = if (step.isInBetween && earlier != null) measure(earlier, later) else null
        val drawn = if (moved != null && earlier != null) between(earlier, later, moved, step.share, adaptor) else null
        try {
            val picture = drawn ?: if (step.share == 1f || earlier == null) later else earlier
            val appended = adaptor.appendPixelBuffer(picture, withPresentationTime = CMTimeMake(step.index.toLong(), SmoothSlow.PICTURES_PER_SECOND.toInt()))
            if (!appended) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The file stopped: ${writer.error?.code}")
        } finally {
            drawn?.let { CVPixelBufferRelease(it) }
        }
    }

    private fun measure(earlier: CVPixelBufferRef, later: CVPixelBufferRef): Pair<CIImage, CIImage>? {
        if (!isMeasured) {
            isMeasured = true
            measured = moves.find({ grayOf(earlier) }, { grayOf(later) })?.let { movePicture(it, from = 0) to movePicture(it, from = 2) }
        }
        return measured
    }

    private fun between(earlier: CVPixelBufferRef, later: CVPixelBufferRef, moved: Pair<CIImage, CIImage>, share: Float, adaptor: AVAssetWriterInputPixelBufferAdaptor): CVPixelBufferRef = memScoped {
        val kernel = PictureKernels.smoothBetween ?: throw CopyException("Core Image refused the in-between kernel")
        val whole = CGRectMake(0.0, 0.0, widthPx.toDouble(), heightPx.toDouble())
        val small = CGRectMake(0.0, 0.0, moves.width.toDouble(), moves.height.toDouble())
        val arguments = listOf<Any?>(
            earlier.asImage(), later.asImage(), moved.first, moved.second,
            share, vector2(widthPx.toFloat(), heightPx.toFloat()), vector2(moves.width.toFloat(), moves.height.toFloat()),
        )
        // A pixel can come from anywhere in the pictures.
        val picture = kernel.applyWithExtent(whole, { index, _ -> if (index < 2) whole else small }, arguments) ?: throw CopyException("The in-between kernel returned no picture")
        val out = alloc<CVPixelBufferRefVar>()
        val status = CVPixelBufferPoolCreatePixelBuffer(null, adaptor.pixelBufferPool, out.ptr)
        val buffer = out.value?.takeIf { status == 0 } ?: throw CopyException("No picture could be started (status $status)")
        context.render(picture, toCVPixelBuffer = buffer, bounds = whole, colorSpace = null)
        // It states the same colours as the pictures it is made of.
        CVBufferPropagateAttachments(earlier, buffer)
        buffer
    }

    // The mean brightness of 4 x 4 places in the square each small pixel stands for, rows from the top (Android's `SmoothShaders.SHRINK`).
    private fun grayOf(picture: CVPixelBufferRef): FloatArray {
        val columns = IntArray(moves.width * TAPS) { placeOf(it, moves.width, widthPx) * BYTES_PER_PIXEL }
        val sums = FloatArray(moves.width * moves.height)
        CVPixelBufferLockBaseAddress(picture, kCVPixelBufferLock_ReadOnly)
        try {
            val bytes = CVPixelBufferGetBaseAddress(picture)?.reinterpret<UByteVar>() ?: throw CopyException("A picture couldn't be looked at")
            val rowBytes = CVPixelBufferGetBytesPerRow(picture).toLong()
            for (tap in 0 until moves.height * TAPS) {
                val row = checkNotNull(bytes + placeOf(tap, moves.height, heightPx) * rowBytes)
                val line = tap / TAPS * moves.width
                for (i in columns.indices) {
                    val at = columns[i]
                    sums[line + i / TAPS] += BLUE * row[at].toInt() + GREEN * row[at + 1].toInt() + RED * row[at + 2].toInt()
                }
            }
        } finally {
            CVPixelBufferUnlockBaseAddress(picture, kCVPixelBufferLock_ReadOnly)
        }
        for (i in sums.indices) sums[i] /= (TAPS * TAPS).toFloat()
        return sums
    }

    private fun placeOf(tap: Int, small: Int, whole: Int): Int = ((tap + 0.5f) * whole / (small * TAPS)).toInt().coerceAtMost(whole - 1)

    // Two of the four numbers of each small pixel ([from] and the one after it) as the red and green of a half-float picture, opaque so that Core Image leaves them as they are.
    private fun movePicture(shares: FloatArray, from: Int): CIImage {
        val values = ShortArray(shares.size) { i ->
            when (i % 4) {
                0 -> halfOf(shares[i + from])
                1 -> halfOf(shares[i + from])
                2 -> 0
                else -> HALF_ONE
            }
        }
        val rowBytes = moves.width * 4 * Short.SIZE_BYTES
        // The picture keeps the data it is made from.
        val data = values.usePinned { NSData.create(bytes = it.addressOf(0), length = (values.size * Short.SIZE_BYTES).toULong()) }
        return CIImage.imageWithBitmapData(data, rowBytes.toULong(), CGSizeMake(moves.width.toDouble(), moves.height.toDouble()), kCIFormatRGBAh, null)
    }

    // [value] as a 16-bit float. A step under 0.00006 of the picture counts as none.
    private fun halfOf(value: Float): Short {
        val bits = value.toRawBits()
        val exponent = (bits ushr 23 and 0xFF) - 112
        if (exponent <= 0 || abs(value) > HALF_LIMIT) return 0
        return ((bits ushr 16 and 0x8000) or (exponent shl 10) or (bits ushr 13 and 0x3FF)).toShort()
    }

    private fun bufferAttributes(): Map<Any?, Any?> = mapOf(
        cfKey(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_32BGRA,
        cfKey(kCVPixelBufferWidthKey) to widthPx,
        cfKey(kCVPixelBufferHeightKey) to heightPx,
        cfKey(kCVPixelBufferMetalCompatibilityKey) to true,
        cfKey(kCVPixelBufferIOSurfacePropertiesKey) to emptyMap<Any?, Any?>(),
    )

    private companion object {
        const val TAPS = 4
        const val BYTES_PER_PIXEL = 4
        const val RED = 0.2126f
        const val GREEN = 0.7152f
        const val BLUE = 0.0722f
        const val HALF_ONE: Short = 0x3C00
        const val HALF_LIMIT = 60_000f
        const val PICTURES_PER_COLLECTION = 4
    }
}
