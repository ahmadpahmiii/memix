package app.memix.engine.segmentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import app.memix.core.domain.Logger
import app.memix.core.domain.spot.FaceFinder
import app.memix.core.domain.spot.MOST_FACES
import app.memix.core.domain.spot.PictureBox
import app.memix.core.model.project.FaceShape
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The Face Mesh model and the finder it starts with. */
internal const val FACES_RESOURCE = "memix/face_landmarker.task"

/**
 * Faces with MediaPipe's BlazeFace short-range model (L-30; Apache-2.0, 128 x 128 input): people within about two meters, looking more or less at the camera, and farther
 * in a wide or tall picture, which is looked at in square parts too ([squarePartsOf]). The model is a
 * Java resource of this module, so nothing is downloaded. The detector is made on first use and kept: making it costs more than using it, and it holds a few megabytes.
 * A face's lines (L-60) come from the Face Mesh model of the same bundle (Apache-2.0), which looks at each found face by itself; it is bigger and used once a photo, so it isn't kept.
 */
internal class MediaPipeFaceFinder(private val context: Context, workDispatcher: CoroutineDispatcher, private val logger: Logger) : FaceFinder {
    // The detector isn't thread safe.
    private val worker = workDispatcher.limitedParallelism(1)
    private val detector: FaceDetector by lazy {
        FaceDetector.createFromOptions(
            context,
            FaceDetector.FaceDetectorOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(bundledModel(FACES_RESOURCE, FINDER_PART)).build())
                .setRunningMode(RunningMode.IMAGE)
                .setMinDetectionConfidence(MIN_CONFIDENCE)
                .build(),
        )
    }

    override suspend fun facesIn(jpegBytes: ByteArray): List<PictureBox> = lookAt(jpegBytes) { detect(it) }

    override suspend fun linesIn(encoded: ByteArray): List<FaceShape> = lookAt(encoded) { picture ->
        // Looking for faces gives the picture back to the system.
        val faces = detect(picture.copy(Bitmap.Config.ARGB_8888, false))
        if (faces.isEmpty()) return@lookAt emptyList()
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(bundledModel(FACES_RESOURCE)).build())
            .setRunningMode(RunningMode.IMAGE)
            .build()
        FaceLandmarker.createFromOptions(context, options).use { model -> faces.take(MOST_FACES).mapNotNull { linesOf(it, picture, model) } }
    }

    // One face by itself, with room around it: as big as the model can take it, however small it is in the photo.
    private fun linesOf(face: PictureBox, picture: Bitmap, model: FaceLandmarker): FaceShape? {
        val width = picture.width
        val height = picture.height
        val reach = max(face.width * width, face.height * height) * AROUND_FACE / 2
        val left = (face.centerX * width - reach).toInt().coerceIn(0, width - 1)
        val top = (face.centerY * height - reach).toInt().coerceIn(0, height - 1)
        val right = ceil(face.centerX * width + reach).toInt().coerceIn(left + 1, width)
        val bottom = ceil(face.centerY * height + reach).toInt().coerceIn(top + 1, height)
        // createBitmap gives back the picture itself when the part is all of it, and the model lets go of what it was given.
        val part = Bitmap.createBitmap(picture, left, top, right - left, bottom - top).let { if (it === picture) it.copy(Bitmap.Config.ARGB_8888, false) else it }
        val points = BitmapImageBuilder(part).build().use { model.detect(it).faceLandmarks().firstOrNull() } ?: return null
        return faceShapeOf { at -> (left + points[at].x() * (right - left)) / width to (top + points[at].y() * (bottom - top)) / height }
    }

    private suspend fun <T> lookAt(encoded: ByteArray, look: (Bitmap) -> List<T>): List<T> = withContext(worker) {
        val picture = BitmapFactory.decodeByteArray(encoded, 0, encoded.size, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
            ?: return@withContext emptyList()
        try {
            look(picture)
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
        val width = picture.width.toFloat()
        val height = picture.height.toFloat()
        val inParts = squarePartsOf(picture.width, picture.height).flatMap { part ->
            boxesIn(Bitmap.createBitmap(picture, part.left, part.top, part.side, part.side)).map { it.apply { offset(part.left.toFloat(), part.top.toFloat()) } }
        }
        // The whole picture last: looking at it gives it back to the system.
        val found = inParts + boxesIn(picture)
        return eachOnce(found.map { PictureBox(it.centerX() / width, it.centerY() / height, it.width() / width, it.height() / height) })
    }

    // The faces in [picture] in its own pixels; it can't be used afterwards.
    private fun boxesIn(picture: Bitmap): List<RectF> {
        val input = BitmapImageBuilder(picture).build()
        return try {
            detector.detect(input).detections().map { RectF(it.boundingBox()) }
        } finally {
            input.close()
        }
    }

    private companion object {
        const val TAG = "MemixFaces"
        const val FINDER_PART = "face_detector.tflite"
        const val MIN_CONFIDENCE = 0.5f

        /** The side of the part the lines are looked for in, for a face 1 wide. */
        const val AROUND_FACE = 2f
    }
}
