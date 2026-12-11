package app.memix.engine.segmentation

import android.content.Context
import android.graphics.Bitmap
import app.memix.core.domain.cutout.CutOutMask
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The MediaPipe Image Segmenter in VIDEO mode with the selfie segmenter model (P4-13; Apache-2.0, 249,537 bytes, 256 x 256 float16, one "selfie" label). Video
 * mode carries a little state from frame to frame, so one instance cuts one clip, frames in time order; [close] frees the native graph. Not thread safe.
 *
 * The model file is a Java resource of this module ([MODEL_RESOURCE]) read into a direct buffer, so there is nothing to download.
 */
internal class PersonMaskModel(context: Context) : AutoCloseable {
    private val segmenter: ImageSegmenter = ImageSegmenter.createFromOptions(
        context,
        ImageSegmenter.ImageSegmenterOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(modelBuffer()).build())
            .setRunningMode(RunningMode.VIDEO)
            .setOutputConfidenceMasks(true)
            .setOutputCategoryMask(false)
            .build(),
    )

    /**
     * The person mask of [frame] at its own size, or null when the model gave no mask. [timestampMs] must rise with every call (a MediaPipe video-mode rule).
     * The selfie model has one class, so its only confidence mask is the person; a model with a background class first has the person last: [last] reads both.
     */
    fun maskOf(frame: Bitmap, timestampMs: Long): CutOutMask? {
        // Both the input image and the masks hold native memory; closed every frame, not left to the garbage collector.
        val input = BitmapImageBuilder(frame).build()
        try {
            val result = segmenter.segmentForVideo(input, timestampMs)
            val masks = result.confidenceMasks().orElse(null) ?: return null
            try {
                val person = masks.lastOrNull() ?: return null
                return alphaOf(person)
            } finally {
                masks.forEach { it.close() }
            }
        } finally {
            input.close()
        }
    }

    private fun alphaOf(person: com.google.mediapipe.framework.image.MPImage): CutOutMask? {
        val confidence = ByteBufferExtractor.extract(person).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val width = person.width
        val height = person.height
        if (confidence.remaining() < width * height) return null
        val alpha = ByteArray(width * height)
        for (index in alpha.indices) alpha[index] = (confidence.get(index).coerceIn(0f, 1f) * MAX_LEVEL + ROUND).toInt().toByte()
        return CutOutMask(width, height, alpha)
    }

    override fun close() = segmenter.close()

    private companion object {
        const val MODEL_RESOURCE = "memix/selfie_segmenter.tflite"
        const val MAX_LEVEL = 255
        const val ROUND = 0.5f

        // Direct, as MediaPipe requires; read once per model instance (250 KB).
        fun modelBuffer(): ByteBuffer {
            val stream = PersonMaskModel::class.java.classLoader?.getResourceAsStream(MODEL_RESOURCE) ?: throw IOException("model resource $MODEL_RESOURCE is missing")
            val bytes = stream.use { it.readBytes() }
            return ByteBuffer.allocateDirect(bytes.size).put(bytes).also { it.rewind() }
        }
    }
}
