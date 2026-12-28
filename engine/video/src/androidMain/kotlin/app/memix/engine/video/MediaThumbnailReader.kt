package app.memix.engine.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.video.Thumbnail
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Android [ThumbnailReader]: video frames from `MediaMetadataRetriever` (the platform's hardware decoders, frame
 * rotation applied), photos from `ImageDecoder` (EXIF orientation applied), each center-cropped to a square and
 * encoded as JPEG. Reads the app's own copy of each file only, and a finished export by its gallery address (L-42).
 *
 * Everything runs on one worker on [ioDispatcher], one picture at a time: a retriever isn't thread-safe, and one
 * extra decoder beside the preview's stays inside every phone's codec limit. The last [MAX_OPEN_VIDEOS] videos stay
 * open, because opening a file costs more than reading one frame from it.
 */
internal class MediaThumbnailReader(
    private val context: Context,
    ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : ThumbnailReader {
    private val worker = ioDispatcher.limitedParallelism(1)

    // Only the worker touches these; close() hands their release to the worker too.
    private val openVideos = LinkedHashMap<String, OpenVideo>(MAX_OPEN_VIDEOS, LOAD_FACTOR, /* accessOrder= */ true)

    @Volatile
    private var closed = false

    override suspend fun thumbnail(source: MediaRef, timeUs: Long, sizePx: Int, geometry: ClipGeometry): Outcome<Thumbnail> = withContext(worker) {
        if (closed) return@withContext Outcome.Failure(AppError.Unexpected(IllegalStateException("The thumbnail reader is closed")))
        val file = locationOf(source) ?: return@withContext Outcome.Failure(AppError.NotFound)
        try {
            val picture = when (source.kind) {
                MediaKind.VIDEO -> videoFrame(file, timeUs, sizePx)
                MediaKind.IMAGE -> photo(File(file), sizePx)
                MediaKind.AUDIO -> null
            } ?: return@withContext unreadable(IllegalStateException("No picture in this ${source.kind} file"))
            Outcome.Success(Thumbnail(picture.withGeometry(geometry).toSquareJpeg(sizePx), sizePx))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // MediaMetadataRetriever and ImageDecoder report damaged or unsupported files with several exception types.
            unreadable(e)
        } catch (e: OutOfMemoryError) {
            // A picture too large for this phone's memory: the tile stays empty, the editor goes on.
            unreadable(e)
        }
    }

    override suspend fun frame(source: MediaRef, timeUs: Long, longSidePx: Int, geometry: ClipGeometry): Outcome<Thumbnail> = withContext(worker) {
        if (closed) return@withContext Outcome.Failure(AppError.Unexpected(IllegalStateException("The thumbnail reader is closed")))
        val file = locationOf(source) ?: return@withContext Outcome.Failure(AppError.NotFound)
        try {
            val picture = when (source.kind) {
                MediaKind.VIDEO -> videoFrameFitting(file, timeUs, longSidePx)
                MediaKind.IMAGE -> photoFitting(File(file), longSidePx)
                MediaKind.AUDIO -> null
            } ?: return@withContext unreadable(IllegalStateException("No picture in this ${source.kind} file"))
            Outcome.Success(Thumbnail(picture.withGeometry(geometry).toFittedBytes(longSidePx), longSidePx))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            unreadable(e)
        } catch (e: OutOfMemoryError) {
            unreadable(e)
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        // On the worker, after a picture still being decoded, so no retriever is released while in use.
        CoroutineScope(worker).launch {
            openVideos.values.forEach { it.release() }
            openVideos.clear()
        }
    }

    private fun videoFrame(file: String, timeUs: Long, sizePx: Int): Bitmap? {
        val video = openVideo(file)
        val box = boxForShortSide(video.shownWidth, video.shownHeight, sizePx)
        val frameUs = timeUs.coerceIn(0, video.lastFrameUs)
        // The closest frame, not the closest keyframe: zoomed in, neighbouring tiles must show different frames.
        // Choosing RGB_565 needs Android 11; Android 10 gets the default ARGB_8888.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            video.retriever.getScaledFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST, box.first, box.second, FRAME_PARAMS)
        } else {
            video.retriever.getScaledFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST, box.first, box.second)
        }
    }

    // The frame in its own shape, [longSidePx] on its long side.
    private fun videoFrameFitting(file: String, timeUs: Long, longSidePx: Int): Bitmap? {
        val video = openVideo(file)
        val box = boxForLongSide(video.shownWidth, video.shownHeight, longSidePx)
        val frameUs = timeUs.coerceIn(0, video.lastFrameUs)
        return video.retriever.getScaledFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST, box.first, box.second)
    }

    private fun photoFitting(file: File, longSidePx: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(sampleSizeFor(max(info.size.width, info.size.height), longSidePx))
        }

    // A path, or the gallery address of a finished export; null when the file isn't there.
    private fun locationOf(source: MediaRef): String? {
        val path = source.cachedCopyPath ?: return null
        return if (path.startsWith(GALLERY_SCHEME)) path else File(context.filesDir, path).takeIf { it.isFile }?.path
    }

    private fun openVideo(file: String): OpenVideo {
        openVideos[file]?.let { return it }
        val retriever = MediaMetadataRetriever()
        try {
            if (file.startsWith(GALLERY_SCHEME)) retriever.setDataSource(context, Uri.parse(file)) else retriever.setDataSource(file)
        } catch (e: RuntimeException) {
            retriever.release()
            throw e
        }
        val video = OpenVideo(retriever)
        openVideos[file] = video
        if (openVideos.size > MAX_OPEN_VIDEOS) {
            val eldest = openVideos.keys.first()
            openVideos.remove(eldest)?.release()
        }
        return video
    }

    // Decoded at the smallest power-of-two reduction that still covers the tile, so a 12 MP photo never loads whole.
    private fun photo(file: File, sizePx: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(sampleSizeFor(min(info.size.width, info.size.height), sizePx))
        }

    private fun unreadable(cause: Throwable): Outcome<Thumbnail> {
        // Only the exception type: messages can quote a path.
        logger.debug(TAG, "No thumbnail: ${cause::class.simpleName}")
        return Outcome.Failure(AppError.Unexpected(cause))
    }

    /** An open video file and the facts needed to ask it for frames. */
    private class OpenVideo(val retriever: MediaMetadataRetriever) {
        private val rotated = retriever.metadataInt(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % HALF_TURN_DEGREES != 0
        private val codedWidth = retriever.metadataInt(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        private val codedHeight = retriever.metadataInt(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)

        /** The frame's size as shown, rotation applied (the retriever returns frames rotated). */
        val shownWidth = if (rotated) codedHeight else codedWidth
        val shownHeight = if (rotated) codedWidth else codedHeight

        /** About one frame before the end: asking past the last frame returns nothing on some phones. */
        val lastFrameUs = max(0L, retriever.metadataInt(MediaMetadataRetriever.METADATA_KEY_DURATION) * MICROS_PER_MILLI - LAST_FRAME_MARGIN_US)

        fun release() {
            try {
                retriever.release()
            } catch (e: Exception) {
                // Nothing to do: the file is being let go of anyway.
            }
        }
    }

    private companion object {
        const val TAG = "MemixThumbnails"
        const val MAX_OPEN_VIDEOS = 2
        const val GALLERY_SCHEME = "content:"
        const val LOAD_FACTOR = 0.75f
        const val HALF_TURN_DEGREES = 180
        const val MICROS_PER_MILLI = 1_000L
        const val LAST_FRAME_MARGIN_US = 40_000L

        // RGB_565 halves the full-size frame the retriever decodes before scaling; a thumbnail doesn't need alpha.
        val FRAME_PARAMS = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.RGB_565 }
    }
}

/** A box whose short side is [sizePx] in the frame's own shape, so the retriever's scale-to-fit gives that short side. */
private fun boxForShortSide(width: Int, height: Int, sizePx: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return sizePx to sizePx
    return if (width <= height) {
        sizePx to ceil(sizePx.toDouble() * height / width).toInt()
    } else {
        ceil(sizePx.toDouble() * width / height).toInt() to sizePx
    }
}

/** A box whose long side is [longSidePx] in the frame's own shape. */
private fun boxForLongSide(width: Int, height: Int, longSidePx: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return longSidePx to longSidePx
    return if (width >= height) {
        longSidePx to max(1, (longSidePx.toDouble() * height / width).toInt())
    } else {
        max(1, (longSidePx.toDouble() * width / height).toInt()) to longSidePx
    }
}

/** The largest power of two that keeps a side of [shortSidePx] at least [sizePx] after reduction. */
private fun sampleSizeFor(shortSidePx: Int, sizePx: Int): Int {
    var sample = 1
    while (shortSidePx / (sample * 2) >= sizePx) sample *= 2
    return sample
}

private fun MediaMetadataRetriever.metadataInt(key: Int): Int = extractMetadata(key)?.toIntOrNull() ?: 0

/**
 * This picture turned, mirrored and cropped by [geometry] (P4-16), in that order, as the clip is drawn; this one is recycled when a new one is made. A tile cut
 * from it is the middle of the part the clip keeps; a stand-in drawn from it has the clip's own shape.
 */
private fun Bitmap.withGeometry(geometry: ClipGeometry): Bitmap {
    if (geometry.isNone) return this
    val matrix = Matrix().apply {
        postRotate(QUARTER_TURN_DEGREES * geometry.quarterTurns.mod(QUARTER_TURNS))
        if (geometry.flipH || geometry.flipV) postScale(if (geometry.flipH) -1f else 1f, if (geometry.flipV) -1f else 1f)
    }
    val turned = if (matrix.isIdentity) this else Bitmap.createBitmap(this, 0, 0, width, height, matrix, /* filter= */ true)
    val crop = geometry.crop
    val left = (crop.left * turned.width).toInt().coerceIn(0, turned.width - 1)
    val top = (crop.top * turned.height).toInt().coerceIn(0, turned.height - 1)
    val cropWidth = max(1, (crop.width * turned.width).toInt()).coerceAtMost(turned.width - left)
    val cropHeight = max(1, (crop.height * turned.height).toInt()).coerceAtMost(turned.height - top)
    val cropped = Bitmap.createBitmap(turned, left, top, cropWidth, cropHeight)
    if (turned !== this && turned !== cropped) turned.recycle()
    if (cropped !== this) recycle()
    return cropped
}

private const val QUARTER_TURNS = 4
private const val QUARTER_TURN_DEGREES = 90f

/** The center square of this picture at [sizePx], as JPEG. Recycles the in-between bitmaps, which are never drawn. */
private fun Bitmap.toSquareJpeg(sizePx: Int): ByteArray {
    val side = min(width, height)
    val cropped = if (width == height) this else Bitmap.createBitmap(this, (width - side) / 2, (height - side) / 2, side, side)
    val square = if (side == sizePx) cropped else Bitmap.createScaledBitmap(cropped, sizePx, sizePx, /* filter= */ true)
    val bytes = ByteArrayOutputStream().also { square.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY_PERCENT, it) }.toByteArray()
    listOf(this, cropped, square).distinct().forEach { it.recycle() }
    return bytes
}

/** The whole picture scaled down to [longSidePx] on its long side (never up): PNG when it has transparency, else JPEG. */
private fun Bitmap.toFittedBytes(longSidePx: Int): ByteArray {
    val longSide = max(width, height)
    val scaled = if (longSide <= longSidePx) this else Bitmap.createScaledBitmap(this, max(1, width * longSidePx / longSide), max(1, height * longSidePx / longSide), /* filter= */ true)
    val format = if (scaled.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
    val bytes = ByteArrayOutputStream().also { scaled.compress(format, JPEG_QUALITY_PERCENT, it) }.toByteArray()
    listOf(this, scaled).distinct().forEach { it.recycle() }
    return bytes
}

// Thumbnails are small and decoded once; 85 keeps edges clean at a few kilobytes each.
private const val JPEG_QUALITY_PERCENT = 85
