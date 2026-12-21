package app.memix.engine.photo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.memix.core.model.project.ImageEdit
import app.memix.core.ui.scene.ImageToolRenderer
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * The picture helpers of the photo cut-out on iOS (P7-07a), on Skia, which Compose Multiplatform draws with: [bitmapOf] makes the cut-out's picture from ARGB pixels and [encodePng]
 * writes a saved sticker as a PNG that keeps its alpha, the same two calls Android's `AndroidImageToolRenderer` serves. [isSupported] stays false and [process] reports that
 * the color tools can't run: they come with the image pipeline of P7-09, which replaces this class.
 */
internal class IosImageToolRenderer(private val cpuDispatcher: CoroutineDispatcher) : ImageToolRenderer {
    override val isSupported = false

    // TODO(P7-09): ImagePipeline on these same pixels (the Android renderer's loop), with the LUT files from the shared resources.
    override suspend fun process(picture: ImageBitmap, edit: ImageEdit): ImageBitmap? = null

    override suspend fun bitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap? = withContext(cpuDispatcher) {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return@withContext null
        // 0xAARRGGBB ints are B, G, R, A in little-endian memory: the pixels as they are, not premultiplied (the cut-out's alpha is straight, as Android's bitmap is made).
        val bytes = ByteArray(width * height * BYTES_PER_PIXEL)
        for (index in 0 until width * height) {
            val argb = pixels[index]
            val at = index * BYTES_PER_PIXEL
            bytes[at] = argb.toByte()
            bytes[at + 1] = (argb shr 8).toByte()
            bytes[at + 2] = (argb shr 16).toByte()
            bytes[at + 3] = (argb shr 24).toByte()
        }
        Image.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), bytes, width * BYTES_PER_PIXEL).toComposeImageBitmap()
    }

    override suspend fun encodePng(image: ImageBitmap): ByteArray? = withContext(cpuDispatcher) {
        try {
            Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val BYTES_PER_PIXEL = 4
    }
}
