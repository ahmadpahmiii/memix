package app.memix.engine.video

import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.video.Thumbnail
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.duration
import platform.AVFoundation.tracksWithMediaType
import platform.AVFoundation.AVAssetTrack
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePNGRepresentation
import platform.posix.memcpy

private const val TAG = "MemixThumbnails"
private const val MAX_OPEN_VIDEOS = 2
private const val JPEG_QUALITY = 0.85
private const val LAST_FRAME_MARGIN_US = 40_000L

/**
 * The iOS [ThumbnailReader]: video frames from `AVAssetImageGenerator` (the file's own turn applied, the closest frame: both tolerances are zero so
 * neighbouring tiles of a zoomed-in timeline differ), photos from ImageIO (`ImageIo.kt`, a reduced decode with EXIF turn applied), each turned, mirrored,
 * cropped and cut to a square in one drawing pass (`renderPicture`) and encoded as JPEG (PNG for a photo with transparency in [frame]). Reads the app's own copy only.
 *
 * Everything runs on one worker, one picture at a time, off the main thread, like Android's: a call made after the caller was cancelled never starts, one
 * already decoding finishes (the generator can't be interrupted) and its result is dropped. The last [MAX_OPEN_VIDEOS] generators stay open, because opening a
 * file costs more than reading one frame. No picture cache here: the UI caches decoded tiles, as with Android. Each call runs in its own autorelease pool and
 * releases every `CGImage` it made, so a long scroll keeps memory flat. Closing or evicting a generator cancels its requests, but the object itself is released
 * when the garbage collector next runs, not at once.
 *
 * `copyCGImageAtTime` is the synchronous call (deprecated since iOS 16, still supported); it suits this serial background worker, which is never the main
 * thread. P7-05a looked at the asynchronous image call (iOS 16's `generateCGImageAsynchronouslyForTime`): Kotlin/Native's AVFoundation bindings don't expose it, and
 * the older multi-time call hands a result to another thread, which would break the per-call autorelease pool and the `CGImage` release below. Kept on purpose.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, ExperimentalCoroutinesApi::class)
internal class IosThumbnailReader(private val logger: Logger) : ThumbnailReader {
    private val worker = Dispatchers.Default.limitedParallelism(1)

    // Only the worker touches this; close() hands the release to the worker too.
    private val openVideos = LinkedHashMap<String, OpenVideo>()
    @kotlin.concurrent.Volatile
    private var closed = false

    override suspend fun thumbnail(source: MediaRef, timeUs: Long, sizePx: Int, geometry: ClipGeometry): Outcome<Thumbnail> =
        read(source) { path ->
            val shape = PictureShape.Square(sizePx)
            val bytes = when (source.kind) {
                MediaKind.VIDEO -> videoBytes(path, timeUs, shortSideBox(sizePx), geometry, shape, opaque = true)
                MediaKind.IMAGE -> photoBytes(path, maxPixels = sizePx * PHOTO_ASPECT_ALLOWANCE, geometry, shape)
                MediaKind.AUDIO -> null
            }
            bytes?.let { Thumbnail(it, sizePx) }
        }

    override suspend fun frame(source: MediaRef, timeUs: Long, longSidePx: Int, geometry: ClipGeometry): Outcome<Thumbnail> =
        read(source) { path ->
            val shape = PictureShape.Fitted(longSidePx)
            val bytes = when (source.kind) {
                MediaKind.VIDEO -> videoBytes(path, timeUs, longSideBox(longSidePx), geometry, shape, opaque = true)
                MediaKind.IMAGE -> photoBytes(path, maxPixels = longSidePx, geometry, shape)
                MediaKind.AUDIO -> null
            }
            bytes?.let { Thumbnail(it, longSidePx) }
        }

    override fun close() {
        if (closed) return
        closed = true
        CoroutineScope(worker).launch {
            openVideos.values.forEach { it.generator.cancelAllCGImageGeneration() }
            openVideos.clear()
        }
    }

    private suspend fun read(source: MediaRef, make: (String) -> Thumbnail?): Outcome<Thumbnail> = withContext(worker) {
        if (closed) return@withContext Outcome.Failure(AppError.Unexpected(IllegalStateException("The thumbnail reader is closed")))
        val path = source.cachedCopyPath?.takeIf { IosAppFiles.existingFile(it) != null } ?: return@withContext Outcome.Failure(AppError.NotFound)
        try {
            val thumbnail = autoreleasepool { make(path) }
            if (thumbnail == null) unreadable(IllegalStateException("No picture in this ${source.kind} file")) else Outcome.Success(thumbnail)
        } catch (e: Exception) {
            unreadable(e)
        }
    }

    private fun unreadable(cause: Exception): Outcome<Thumbnail> {
        // Only the exception type: messages can quote a path.
        logger.debug(TAG, "No thumbnail: ${cause::class.simpleName}")
        return Outcome.Failure(AppError.Unexpected(cause))
    }

    private fun videoBytes(path: String, timeUs: Long, box: (ShownSize) -> ShownSize, geometry: ClipGeometry, shape: PictureShape, opaque: Boolean): ByteArray? {
        val video = openVideo(path) ?: return null
        val limit = box(video.shown)
        video.generator.setMaximumSize(CGSizeMake(limit.width, limit.height))
        val frame = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val image = video.generator.copyCGImageAtTime(microsToCMTime(timeUs.coerceIn(0L, video.lastFrameUs)), null, error.ptr)
            // The code only: the message and user info can quote a path.
            if (image == null) logger.debug(TAG, "No frame: NSError code ${error.value?.code}")
            image
        } ?: return null
        try {
            return renderPicture(frame, geometry, shape, opaque)?.let(::encode)
        } finally {
            CGImageRelease(frame)
        }
    }

    private fun photoBytes(path: String, maxPixels: Int, geometry: ClipGeometry, shape: PictureShape): ByteArray? {
        val url = IosAppFiles.existingFile(path) ?: return null
        val picture = reducedPicture(url, maxPixels) ?: return null
        try {
            // Only a whole-picture stand-in keeps transparency; a tile is a flat JPEG.
            val keepsAlpha = shape is PictureShape.Fitted && picture.hasAlpha
            return renderPicture(picture.image, geometry, shape, opaque = !keepsAlpha)?.let { if (keepsAlpha) encodePng(it) else encode(it) }
        } finally {
            CGImageRelease(picture.image)
        }
    }

    private fun openVideo(path: String): OpenVideo? {
        openVideos.remove(path)?.let { openVideos[path] = it; return it }
        val url = IosAppFiles.existingFile(path) ?: return null
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val track = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: return null
        val generator = AVAssetImageGenerator(asset)
        generator.appliesPreferredTrackTransform = true
        // The closest frame, not the closest keyframe: zoomed in, neighbouring tiles must show different frames.
        generator.setRequestedTimeToleranceBefore(microsToCMTime(0L))
        generator.setRequestedTimeToleranceAfter(microsToCMTime(0L))
        val video = OpenVideo(generator, track.shownSize(), max(0L, cmTimeToMicros(asset.duration) - LAST_FRAME_MARGIN_US))
        openVideos[path] = video
        if (openVideos.size > MAX_OPEN_VIDEOS) openVideos.remove(openVideos.keys.first())?.generator?.cancelAllCGImageGeneration()
        return video
    }

    /** An open video file: the generator, the picture's shown size and about one frame before the end (asking past the last frame can return nothing). */
    private class OpenVideo(val generator: AVAssetImageGenerator, val shown: ShownSize, val lastFrameUs: Long)

    private companion object {
        // A photo is decoded at this many tile widths on its long side: enough for a 2:1 picture's short side to reach the tile.
        const val PHOTO_ASPECT_ALLOWANCE = 2
    }
}

/** A box whose short side is [sizePx] in the frame's own shape, so the generator's scale-to-fit gives that short side. */
private fun shortSideBox(sizePx: Int): (ShownSize) -> ShownSize = { shown ->
    when {
        shown.width <= 0.0 || shown.height <= 0.0 -> ShownSize(sizePx.toDouble(), sizePx.toDouble())
        shown.width <= shown.height -> ShownSize(sizePx.toDouble(), ceil(sizePx * shown.height / shown.width))
        else -> ShownSize(ceil(sizePx * shown.width / shown.height), sizePx.toDouble())
    }
}

/** A box whose long side is [longSidePx] in the frame's own shape. */
private fun longSideBox(longSidePx: Int): (ShownSize) -> ShownSize = { shown ->
    when {
        shown.width <= 0.0 || shown.height <= 0.0 -> ShownSize(longSidePx.toDouble(), longSidePx.toDouble())
        shown.width >= shown.height -> ShownSize(longSidePx.toDouble(), max(1.0, longSidePx * shown.height / shown.width))
        else -> ShownSize(max(1.0, longSidePx * shown.width / shown.height), longSidePx.toDouble())
    }
}

private fun encode(picture: UIImage): ByteArray? = UIImageJPEGRepresentation(picture, JPEG_QUALITY)?.toByteArray()

private fun encodePng(picture: UIImage): ByteArray? = UIImagePNGRepresentation(picture)?.toByteArray()

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    return ByteArray(size).also { bytes -> bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) } }
}
