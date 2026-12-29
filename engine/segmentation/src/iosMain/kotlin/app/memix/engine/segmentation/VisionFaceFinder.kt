package app.memix.engine.segmentation

import app.memix.core.domain.Logger
import app.memix.core.domain.spot.FaceFinder
import app.memix.core.domain.spot.MOST_FACES
import app.memix.core.domain.spot.PictureBox
import app.memix.core.model.project.FaceShape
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
import platform.Vision.VNDetectFaceLandmarksRequest
import platform.Vision.VNDetectFaceRectanglesRequest
import platform.Vision.VNFaceObservation
import platform.Vision.VNImageBasedRequest
import platform.Vision.VNImageRequestHandler

/** Faces with Vision (L-30), the twin of Android's `MediaPipeFaceFinder`: the model is part of iOS, nothing is downloaded. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class VisionFaceFinder(private val workDispatcher: CoroutineDispatcher, private val logger: Logger) : FaceFinder {
    override suspend fun facesIn(jpegBytes: ByteArray): List<PictureBox> = lookAt(jpegBytes, VNDetectFaceRectanglesRequest()) { it.box }

    override suspend fun linesIn(encoded: ByteArray): List<FaceShape> = lookAt(encoded, VNDetectFaceLandmarksRequest()) { face -> face.landmarks?.let(::faceShapeOf) }.take(MOST_FACES)

    // What [read] makes of each face [request] finds, the biggest face first.
    private suspend fun <T : Any> lookAt(encoded: ByteArray, request: VNImageBasedRequest, read: (VNFaceObservation) -> T?): List<T> = withContext(workDispatcher) {
        if (encoded.isEmpty()) return@withContext emptyList()
        autoreleasepool {
            val data = encoded.usePinned { NSData.create(bytes = it.addressOf(0), length = encoded.size.toULong()) }
            memScoped {
                val error = alloc<ObjCObjectVar<NSError?>>()
                if (!VNImageRequestHandler(data = data, options = emptyMap<Any?, Any?>()).performRequests(listOf(request), error.ptr)) {
                    logger.error(TAG, "Finding faces failed with code ${error.value?.code}", null)
                    return@autoreleasepool emptyList()
                }
            }
            request.results.orEmpty().filterIsInstance<VNFaceObservation>().sortedByDescending { face -> face.box.let { it.width * it.height } }.mapNotNull(read)
        }
    }

    // Vision counts from the lower left corner.
    private val VNFaceObservation.box: PictureBox
        get() = boundingBox.useContents { PictureBox((origin.x + size.width / 2).toFloat(), (1 - origin.y - size.height / 2).toFloat(), size.width.toFloat(), size.height.toFloat()) }

    private companion object {
        const val TAG = "MemixFaces"
    }
}
