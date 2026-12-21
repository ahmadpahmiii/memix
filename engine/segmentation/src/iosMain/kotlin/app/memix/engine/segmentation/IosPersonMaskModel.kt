package app.memix.engine.segmentation

import app.memix.core.domain.cutout.CutOutMask
import app.memix.core.model.project.CutOutVideoCatalog
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetPixelFormatType
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelFormatType_OneComponent8
import platform.Foundation.NSError
import platform.Vision.VNGeneratePersonSegmentationRequest
import platform.Vision.VNGeneratePersonSegmentationRequestQualityLevelBalanced
import platform.Vision.VNPixelBufferObservation
import platform.Vision.VNSequenceRequestHandler

/** Vision refused a frame (an unsupported device or Simulator, a model that couldn't load); [code] is the NSError's. */
internal class VisionException(message: String, val code: Long?) : RuntimeException(message)

/**
 * `VNGeneratePersonSegmentationRequest` on one [VNSequenceRequestHandler] (P7-07a), the iOS twin of Android's `PersonMaskModel`: the request is stateful, so the handler carries a
 * little state from frame to frame and one instance cuts one clip, frames in time order. Nothing is downloaded: the model is part of iOS. Quality Balanced (512 x 288 masks),
 * 8-bit output, which [maskOf] shrinks to the cache's 256 pixels on the longer side. Not thread safe; the caller wraps each call in an autorelease pool, which is what frees the
 * observation's buffer. Objective-C objects can't be released by hand from Kotlin, so [close] cancels the request and drops both.
 */
internal class IosPersonMaskModel : AutoCloseable {
    private var handler: VNSequenceRequestHandler? = VNSequenceRequestHandler()
    private var request: VNGeneratePersonSegmentationRequest? = VNGeneratePersonSegmentationRequest().apply {
        setQualityLevel(VNGeneratePersonSegmentationRequestQualityLevelBalanced)
        setOutputPixelFormat(kCVPixelFormatType_OneComponent8)
    }

    /** The person mask of [frame] (an upright BGRA picture), or null when Vision gave no mask. Throws [VisionException] when Vision fails. */
    @OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
    fun maskOf(frame: CVPixelBufferRef): CutOutMask? {
        val active = request ?: return null
        val sequence = handler ?: return null
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!sequence.performRequests(listOf(active), onCVPixelBuffer = frame, error = error.ptr)) {
                throw VisionException("Vision couldn't segment the frame: ${error.value?.localizedDescription}", error.value?.code)
            }
        }
        val buffer = (active.results?.firstOrNull() as? VNPixelBufferObservation)?.pixelBuffer() ?: return null
        return shrunk(buffer)
    }

    override fun close() {
        request?.cancel()
        request = null
        handler = null
    }

    // The 8-bit one-component buffer averaged down to at most MASK_LONG_SIDE_PX on its longer side (area average: a plain pick would make the edge crawl).
    @OptIn(ExperimentalForeignApi::class)
    private fun shrunk(buffer: CVPixelBufferRef): CutOutMask? {
        if (CVPixelBufferGetPixelFormatType(buffer) != kCVPixelFormatType_OneComponent8) return null
        CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
        try {
            val base: CPointer<ByteVar> = CVPixelBufferGetBaseAddress(buffer)?.reinterpret() ?: return null
            val width = CVPixelBufferGetWidth(buffer).toInt()
            val height = CVPixelBufferGetHeight(buffer).toInt()
            if (width <= 0 || height <= 0) return null
            return averaged(base, CVPixelBufferGetBytesPerRow(buffer).toInt(), width, height)
        } finally {
            CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun averaged(base: CPointer<ByteVar>, rowBytes: Int, width: Int, height: Int): CutOutMask {
        val scale = min(1.0, CutOutVideoCatalog.MASK_LONG_SIDE_PX.toDouble() / max(width, height))
        val outWidth = max(1, (width * scale).roundToInt())
        val outHeight = max(1, (height * scale).roundToInt())
        val alpha = ByteArray(outWidth * outHeight)
        for (y in 0 until outHeight) {
            val fromY = y * height / outHeight
            val toY = max(fromY + 1, (y + 1) * height / outHeight)
            for (x in 0 until outWidth) {
                val fromX = x * width / outWidth
                val toX = max(fromX + 1, (x + 1) * width / outWidth)
                var sum = 0
                for (sourceY in fromY until toY) for (sourceX in fromX until toX) sum += base[sourceY * rowBytes + sourceX].toInt() and BYTE
                alpha[y * outWidth + x] = (sum / ((toX - fromX) * (toY - fromY))).toByte()
            }
        }
        return CutOutMask(outWidth, outHeight, alpha)
    }

    private companion object {
        const val BYTE = 0xFF
    }
}
