package app.memix.engine.photo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.get
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.set
import org.jetbrains.skia.Bitmap
import app.memix.core.domain.Logger
import app.memix.core.domain.image.ImagePipeline
import app.memix.core.domain.image.Lut
import app.memix.core.domain.image.importedLookPath
import app.memix.core.domain.media.MediaFiles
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
@OptIn(ExperimentalForeignApi::class)
internal class IosImageToolRenderer(private val cpuDispatcher: CoroutineDispatcher, private val files: MediaFiles, private val logger: Logger) : ImageToolRenderer {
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

    // The picture as 0xAARRGGBB ints with the alpha straight (not premultiplied), what the pipeline and Android's `Bitmap.getPixels` work on. Skia converts into a
    // straight-alpha bitmap of its own, whose memory is read once into the ints the pipeline needs (a BGRA pixel is one little-endian ARGB int).
    private fun straightPixelsOf(picture: ImageBitmap): IntArray? {
        val width = picture.width
        val height = picture.height
        val straight = Bitmap()
        try {
            if (!straight.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))) return null
            val pixmap = straight.peekPixels() ?: return null
            try {
                val image = Image.makeFromBitmap(picture.asSkiaBitmap())
                try {
                    if (!image.readPixels(pixmap, 0, 0, false)) return null
                } finally {
                    image.close()
                }
                val source = interpretCPointer<IntVar>(pixmap.addr) ?: return null
                val rowInts = (pixmap.rowBytes / BYTES_PER_PIXEL).toInt()
                return IntArray(width * height).also { pixels -> for (y in 0 until height) for (x in 0 until width) pixels[y * width + x] = source[y * rowInts + x] }
            } finally {
                pixmap.close()
            }
        } finally {
            straight.close()
        }
    }

    // The filter's table from the shared resources, parsed once; a filter this build doesn't have (a newer build's draft) is left out.
    private suspend fun lutOf(filterId: String): Lut? {
        lutsLock.withLock { luts[filterId] }?.let { return it }
        return try {
            Lut(importedLookPath(filterId)?.let { files.read(it) } ?: Res.readBytes("files/filters/$filterId.lut")).also { lut -> lutsLock.withLock { luts[filterId] = lut } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "No LUT for filter '$filterId'", e)
            null
        }
    }

    override suspend fun bitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap? = withContext(cpuDispatcher) {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return@withContext null
        // 0xAARRGGBB ints are B, G, R, A in little-endian memory: the pixels as they are, not premultiplied (the cut-out's alpha is straight, as Android's bitmap is made),
        // written straight into the bitmap's own memory.
        val bitmap = Bitmap()
        if (!bitmap.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))) return@withContext null
        val pixmap = bitmap.peekPixels() ?: return@withContext null
        try {
            val target = interpretCPointer<IntVar>(pixmap.addr) ?: return@withContext null
            val rowInts = (pixmap.rowBytes / BYTES_PER_PIXEL).toInt()
            for (y in 0 until height) for (x in 0 until width) target[y * rowInts + x] = pixels[y * width + x]
        } finally {
            pixmap.close()
        }
        // Immutable, so Compose's picture shares these pixels instead of copying them.
        bitmap.setImmutable()
        bitmap.asComposeImageBitmap()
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
    }
}
