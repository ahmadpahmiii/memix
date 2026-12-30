package app.memix.engine.segmentation

import app.memix.core.domain.Logger
import app.memix.core.domain.eyes.EyeFinder
import app.memix.core.domain.eyes.EyeWatcher
import app.memix.core.domain.steady.FilmPicture
import app.memix.core.model.project.EyePair
import app.memix.core.model.project.EyeShape
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.plus
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.value
import platform.CoreVideo.CVPixelBufferCreate
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelFormatType_OneComponent8
import platform.Foundation.NSError
import platform.Vision.VNDetectFaceLandmarksRequest
import platform.Vision.VNFaceLandmarkRegion2D
import platform.Vision.VNFaceObservation
import platform.Vision.VNSequenceRequestHandler

/** Eyes in a video (L-68) with Vision, the twin of Android's `MediaPipeEyeFinder`: the model is part of iOS, nothing is downloaded. */
internal class VisionEyeFinder(private val logger: Logger) : EyeFinder {
    override fun watcher(): EyeWatcher = VisionEyeWatcher(logger)
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class VisionEyeWatcher(private val logger: Logger) : EyeWatcher {
    private val handler = VNSequenceRequestHandler()
    private var buffer: CVPixelBufferRef? = null
    private var width = 0
    private var height = 0

    override fun eyesIn(picture: FilmPicture): List<EyePair> = autoreleasepool {
        val input = pictureOf(picture) ?: return@autoreleasepool emptyList()
        val request = VNDetectFaceLandmarksRequest()
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!handler.performRequests(listOf(request), onCVPixelBuffer = input, error = error.ptr)) {
                logger.error(TAG, "Looking for eyes failed with code ${error.value?.code}", null)
                return@autoreleasepool emptyList()
            }
        }
        request.results.orEmpty().filterIsInstance<VNFaceObservation>().mapNotNull { face ->
            val lines = face.landmarks ?: return@mapNotNull null
            EyePair.of(eyeOf(lines.leftEye, lines.leftPupil, picture) ?: return@mapNotNull null, eyeOf(lines.rightEye, lines.rightPupil, picture) ?: return@mapNotNull null)
        }
    }

    private fun eyeOf(outline: VNFaceLandmarkRegion2D?, pupil: VNFaceLandmarkRegion2D?, picture: FilmPicture): EyeShape? {
        fun pixels(region: VNFaceLandmarkRegion2D?) = lineOf(region).mapIndexed { at, share -> share * if (at % 2 == 0) picture.width else picture.height }
        // The pupil is a point or a few around it.
        val middle = pixels(pupil).chunked(2)
        if (middle.isEmpty()) return null
        return EyeShape.of(pixels(outline).toFloatArray(), middle.map { it[0] }.average().toFloat(), middle.map { it[1] }.average().toFloat(), picture.width, picture.height)
    }

    // The gray picture as Vision takes it, in one buffer kept from picture to picture.
    private fun pictureOf(picture: FilmPicture): CVPixelBufferRef? {
        val levels = picture.levels()
        if (buffer == null || width != picture.width || height != picture.height) {
            close()
            width = picture.width
            height = picture.height
            buffer = memScoped {
                val made = alloc<CVPixelBufferRefVar>()
                CVPixelBufferCreate(null, width.toULong(), height.toULong(), kCVPixelFormatType_OneComponent8, null, made.ptr)
                made.value
            }
        }
        val target = buffer ?: return null
        CVPixelBufferLockBaseAddress(target, 0u)
        try {
            val bytes = CVPixelBufferGetBaseAddress(target)?.reinterpret<ByteVar>() ?: return null
            val rowBytes = CVPixelBufferGetBytesPerRow(target).toLong()
            for (y in 0 until height) {
                val row = bytes + y * rowBytes ?: return null
                for (x in 0 until width) row[x] = levels[y * width + x].toInt().toByte()
            }
        } finally {
            CVPixelBufferUnlockBaseAddress(target, 0u)
        }
        return target
    }

    override fun close() {
        buffer?.let { CVPixelBufferRelease(it) }
        buffer = null
    }

    private companion object {
        const val TAG = "MemixEyes"
    }
}
