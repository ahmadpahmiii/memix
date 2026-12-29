package app.memix.engine.segmentation

import android.content.Context
import app.memix.core.domain.Logger
import app.memix.core.domain.eyes.EyeFinder
import app.memix.core.domain.eyes.EyeWatcher
import app.memix.core.domain.steady.FilmPicture
import app.memix.core.model.project.EyePair
import app.memix.core.model.project.EyeShape
import com.google.mediapipe.framework.image.ByteBufferImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Eyes in a video (L-68) with the Face Mesh model the app has for photos ([MediaPipeFaceFinder]). It sees the iris in a gray picture nearly as well as in a colored one. */
internal class MediaPipeEyeFinder(private val context: Context, private val logger: Logger) : EyeFinder {
    override fun watcher(): EyeWatcher? = try {
        MeshEyeWatcher(
            FaceLandmarker.createFromOptions(
                context,
                FaceLandmarker.FaceLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(bundledModel(FACES_RESOURCE)).build())
                    .setRunningMode(RunningMode.VIDEO)
                    // With one face it evens the points out over time, which lags behind a quick eye.
                    .setNumFaces(MOST_PEOPLE)
                    .build(),
            ),
            logger,
        )
    } catch (e: Exception) {
        // MediaPipe reports everything from a missing processor feature to a broken graph as one of several runtime exceptions.
        logger.error(TAG, "No eye finder", e)
        null
    } catch (e: UnsatisfiedLinkError) {
        logger.error(TAG, "No eye finder for this processor", e)
        null
    }

    private class MeshEyeWatcher(private val model: FaceLandmarker, private val logger: Logger) : EyeWatcher {
        // Kept from picture to picture: a new one for each would be 2 MB of garbage 60 times a second.
        private var pixels: ByteBuffer = ByteBuffer.allocateDirect(0)
        private var colors = IntArray(0)

        override fun eyesIn(picture: FilmPicture): List<EyePair> {
            val input = pictureOf(picture)
            return try {
                model.detectForVideo(input, picture.timeUs / MICROS_PER_MILLI).faceLandmarks().mapNotNull { face ->
                    EyePair.of(eyeOf(face, RIGHT_EYE, RIGHT_IRIS, picture) ?: return@mapNotNull null, eyeOf(face, LEFT_EYE, LEFT_IRIS, picture) ?: return@mapNotNull null)
                }
            } catch (e: RuntimeException) {
                logger.error(TAG, "Looking for eyes failed", e)
                emptyList()
            } finally {
                input.close()
            }
        }

        private fun pictureOf(picture: FilmPicture): MPImage {
            val levels = picture.levels()
            if (colors.size != levels.size) {
                colors = IntArray(levels.size)
                pixels = ByteBuffer.allocateDirect(levels.size * BYTES).order(ByteOrder.LITTLE_ENDIAN)
            }
            for (i in levels.indices) colors[i] = levels[i].toInt() * GRAY or OPAQUE
            pixels.asIntBuffer().put(colors)
            return ByteBufferImageBuilder(pixels, picture.width, picture.height, MPImage.IMAGE_FORMAT_RGBA).build()
        }

        private fun eyeOf(face: List<NormalizedLandmark>, line: IntArray, iris: Int, picture: FilmPicture): EyeShape? {
            val outline = FloatArray(line.size * 2) { at -> face[line[at / 2]].let { if (at % 2 == 0) it.x() * picture.width else it.y() * picture.height } }
            return EyeShape.of(outline, face[iris].x() * picture.width, face[iris].y() * picture.height, picture.width, picture.height)
        }

        override fun close() = model.close()
    }

    private companion object {
        const val TAG = "MemixEyes"
        const val MOST_PEOPLE = 4
        const val MICROS_PER_MILLI = 1_000
        const val BYTES = 4
        const val GRAY = 0x010101
        const val OPAQUE = 0xFF shl 24
    }
}
