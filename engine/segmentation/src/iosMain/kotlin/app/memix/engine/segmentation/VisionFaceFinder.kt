package app.memix.engine.segmentation

import app.memix.core.domain.Logger
import app.memix.core.domain.spot.FaceFinder
import app.memix.core.domain.spot.PictureBox
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.create
import platform.Vision.VNDetectFaceRectanglesRequest
import platform.Vision.VNFaceObservation
import platform.Vision.VNImageRequestHandler

/** Faces with Vision (L-30), the twin of Android's `MediaPipeFaceFinder`: the model is part of iOS, nothing is downloaded. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class VisionFaceFinder(private val workDispatcher: CoroutineDispatcher, private val logger: Logger) : FaceFinder {
    override suspend fun facesIn(jpegBytes: ByteArray): List<PictureBox> = withContext(workDispatcher) {
        if (jpegBytes.isEmpty()) return@withContext emptyList()
        autoreleasepool {
            val data = jpegBytes.usePinned { NSData.create(bytes = it.addressOf(0), length = jpegBytes.size.toULong()) }
            val request = VNDetectFaceRectanglesRequest()
            memScoped {
                val error = alloc<ObjCObjectVar<NSError?>>()
                if (!VNImageRequestHandler(data = data, options = emptyMap<Any?, Any?>()).performRequests(listOf(request), error.ptr)) {
                    logger.error(TAG, "Finding faces failed with code ${error.value?.code}", null)
                    return@autoreleasepool emptyList()
                }
            }
            // Vision counts from the lower left corner.
            request.results.orEmpty().filterIsInstance<VNFaceObservation>().map { face ->
                face.boundingBox.useContents {
                    PictureBox((origin.x + size.width / 2).toFloat(), (1 - origin.y - size.height / 2).toFloat(), size.width.toFloat(), size.height.toFloat())
                }
            }.sortedByDescending { it.width * it.height }
        }
    }

    private companion object {
        const val TAG = "MemixFaces"
    }
}
