package app.memix.engine.segmentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.memix.core.domain.Logger
import app.memix.core.domain.spot.FaceFinder
import app.memix.core.domain.spot.PictureBox
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Faces with MediaPipe's BlazeFace short-range model (L-30; Apache-2.0, 229,746 bytes, 128 x 128 input): people within about two meters, looking more or less at the camera. The model is a
 * Java resource of this module, so nothing is downloaded. The detector is made on first use and kept: making it costs more than using it, and it holds a few megabytes.
 */
internal class MediaPipeFaceFinder(private val context: Context, workDispatcher: CoroutineDispatcher, private val logger: Logger) : FaceFinder {
    // The detector isn't thread safe.
    private val worker = workDispatcher.limitedParallelism(1)
    private val detector: FaceDetector by lazy {
        FaceDetector.createFromOptions(
            context,
            FaceDetector.FaceDetectorOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(bundledModel(MODEL_RESOURCE)).build())
                .setRunningMode(RunningMode.IMAGE)
                .setMinDetectionConfidence(MIN_CONFIDENCE)
                .build(),
        )
    }

    override suspend fun facesIn(jpegBytes: ByteArray): List<PictureBox> = withContext(worker) {
        val picture = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
            ?: return@withContext emptyList()
        try {
            detect(picture)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // MediaPipe reports everything from a missing processor feature to a broken graph as one of several runtime exceptions: the user then places the square.
            logger.error(TAG, "Finding faces failed", e)
            emptyList()
        } catch (e: UnsatisfiedLinkError) {
            logger.error(TAG, "No face finder for this processor", e)
            emptyList()
        }
    }

    private fun detect(picture: Bitmap): List<PictureBox> {
        val input = BitmapImageBuilder(picture).build()
        try {
            return detector.detect(input).detections().map { found ->
                val box = found.boundingBox()
                PictureBox(box.centerX() / picture.width, box.centerY() / picture.height, box.width() / picture.width, box.height() / picture.height)
            }.sortedByDescending { it.width * it.height }
        } finally {
            input.close()
        }
    }

    private companion object {
        const val TAG = "MemixFaces"
        const val MODEL_RESOURCE = "memix/blaze_face_short_range.tflite"
        const val MIN_CONFIDENCE = 0.5f
    }
}
