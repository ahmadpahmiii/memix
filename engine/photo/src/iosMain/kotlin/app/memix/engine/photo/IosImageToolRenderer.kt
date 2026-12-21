package app.memix.engine.photo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.memix.core.domain.Logger
import app.memix.core.domain.image.ImagePipeline
import app.memix.core.domain.image.Lut
import app.memix.core.model.project.ImageEdit
import app.memix.core.ui.scene.ImageToolRenderer
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import memix.core.ui.generated.resources.Res
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * The image tools on iOS (spec docs/ux/specs/P2-04-image-tools.md), the twin of Android's `AndroidImageToolRenderer` on Skia, which Compose Multiplatform draws with:
 * [process] runs the shared [ImagePipeline] (pure Kotlin, the same maths and the same LUT files as Android) on the picture's straight ARGB pixels on a background
 * dispatcher, so the colours match Android and no Core Image approximation is involved. [bitmapOf] makes the cut-out's picture from ARGB pixels and [encodePng] writes a
 * saved sticker as a PNG that keeps its alpha.
 */
internal class IosImageToolRenderer(private val cpuDispatcher: CoroutineDispatcher, private val logger: Logger) : ImageToolRenderer {
    private val luts = HashMap<String, Lut>()
    private val lutsLock = Mutex()

    override val isSupported = true

    override suspend fun process(picture: ImageBitmap, edit: ImageEdit): ImageBitmap? {
        val lut = edit.filter?.let { lutOf(it.id) }
        return withContext(cpuDispatcher) {
            val context = currentCoroutineContext()
            try {
                val width = picture.width
                val height = picture.height
                val pixels = straightPixelsOf(picture) ?: return@withContext null
                ImagePipeline.process(pixels, width, height, edit, lut) { context.ensureActive() }
                bitmapOf(pixels, width, height)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                logger.error(TAG, "Out of memory processing a picture", e)
                null
            }
        }
    }

    // The picture as 0xAARRGGBB ints with the alpha straight (not premultiplied), what the pipeline and Android's `Bitmap.getPixels` work on.
    private fun straightPixelsOf(picture: ImageBitmap): IntArray? {
        val width = picture.width
        val height = picture.height
        val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        val bytes = picture.asSkiaBitmap().readPixels(info, width * BYTES_PER_PIXEL, 0, 0) ?: return null
        if (bytes.size < width * height * BYTES_PER_PIXEL) return null
        // B, G, R, A bytes are one little-endian 0xAARRGGBB int.
        return IntArray(width * height) { index ->
            val at = index * BYTES_PER_PIXEL
            (bytes[at].toInt() and BYTE_MASK) or ((bytes[at + 1].toInt() and BYTE_MASK) shl 8) or ((bytes[at + 2].toInt() and BYTE_MASK) shl 16) or ((bytes[at + 3].toInt() and BYTE_MASK) shl 24)
        }
    }

    // The filter's table from the shared resources, parsed once; a filter this build doesn't have (a newer build's draft) is left out.
    private suspend fun lutOf(filterId: String): Lut? {
        lutsLock.withLock { luts[filterId] }?.let { return it }
        return try {
            Lut(Res.readBytes("files/filters/$filterId.lut")).also { lut -> lutsLock.withLock { luts[filterId] = lut } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "No LUT for filter '$filterId'", e)
            null
        }
    }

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
        const val TAG = "MemixPhotoEngine"
        const val BYTE_MASK = 0xFF
    }
}
