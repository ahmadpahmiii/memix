package app.memix.engine.video.compositor

import app.memix.core.model.project.AnimationInfo
import app.memix.core.model.project.FrameTimeline
import app.memix.engine.video.IosAppFiles
import app.memix.engine.video.StickerClip
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberDoubleType
import platform.CoreFoundation.kCFNumberIntType
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.CoreImage.CIImage
import platform.Foundation.CFBridgingRetain
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.CGImageSourceGetCount
import platform.ImageIO.CGImageSourceRef
import platform.ImageIO.kCGImagePropertyGIFDelayTime
import platform.ImageIO.kCGImagePropertyGIFDictionary
import platform.ImageIO.kCGImagePropertyGIFUnclampedDelayTime
import platform.ImageIO.kCGImagePropertyWebPDelayTime
import platform.ImageIO.kCGImagePropertyWebPDictionary
import platform.ImageIO.kCGImagePropertyWebPUnclampedDelayTime
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceShouldCacheImmediately
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize

/** One sticker picture ready to draw. */
@OptIn(ExperimentalForeignApi::class)
internal class StickerFrame(val image: CIImage, val widthPx: Int, val heightPx: Int)

/**
 * One sticker's picture file, opened for drawing (the twin of Android's `StickerPicture`): a still, or an animation whose frame the caller chooses from the
 * item's timeline time ([indexAt], the shared [FrameTimeline], so the preview and the export show the same frame). ImageIO decodes a frame when it is asked for
 * and the last [MAX_CACHED_FRAMES] stay, so an animation costs a few pictures of memory, not all of its frames. Used on the render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class StickerPicture private constructor(
    private val source: CGImageSourceRef,
    private val timeline: FrameTimeline?,
    private val maxPixels: Int,
) {
    private class Cached(val index: Int, val frame: StickerFrame?)

    private val cache = ArrayList<Cached>()

    fun indexAt(timeUs: Long, startUs: Long, trimInUs: Long): Int = timeline?.frameAt(timeUs, startUs, trimInUs) ?: 0

    /** Frame [index] (0 for a still); null when it can't be decoded. A bad frame is remembered as null, so it isn't decoded again every frame. */
    fun frame(index: Int): StickerFrame? {
        val at = cache.indexOfFirst { it.index == index }
        if (at >= 0) return cache.removeAt(at).also { cache += it }.frame
        val decoded = decode(index)
        cache += Cached(index, decoded)
        while (cache.size > MAX_CACHED_FRAMES) cache.removeAt(0)
        return decoded
    }

    fun close() {
        cache.clear()
        CFRelease(source)
    }

    private fun decode(index: Int): StickerFrame? = memScoped {
        val limit = alloc<IntVar>().also { it.value = maxPixels }
        val limitNumber = CFNumberCreate(null, kCFNumberIntType, limit.ptr)
        val options = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceShouldCacheImmediately, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, limitNumber)
        val image = CGImageSourceCreateThumbnailAtIndex(source, index.toULong(), options)
        CFRelease(options)
        CFRelease(limitNumber)
        if (image == null) return@memScoped null
        val frame = StickerFrame(CIImage.imageWithCGImage(image, SharedCoreImage.uncolouredImage), CGImageGetWidth(image).toInt(), CGImageGetHeight(image).toInt())
        CGImageRelease(image)
        frame
    }

    companion object {
        const val MAX_CACHED_FRAMES = 3

        /**
         * Opens the sticker file of [clip]; null when it is missing or can't be read (the sticker isn't drawn, like a missing clip). A picture is decoded at no
         * more than [maxPixels] on its long side. An animation whose frame count disagrees with the one measured at import ([AnimationInfo]) draws its first frame.
         */
        fun open(clip: StickerClip, maxPixels: Int): StickerPicture? {
            val path = clip.source.cachedCopyPath ?: return null
            val url = IosAppFiles.existingFile(path) ?: return null
            val urlRef = CFBridgingRetain(url) ?: return null
            val source = CGImageSourceCreateWithURL(urlRef.reinterpret(), null)
            CFRelease(urlRef)
            if (source == null) return null
            // Never decoded above the file's own size: ImageIO would scale a small sticker up to the limit.
            val own = shownPixelSize(source, 0)
            val limit = if (own == null) maxPixels else minOf(maxPixels, maxOf(own.widthPx, own.heightPx))
            val count = CGImageSourceGetCount(source).toInt()
            val measured = clip.source.animation
            val animated = count > 1 && (measured == null || measured.frameCount == count)
            return StickerPicture(source, if (animated) FrameTimeline(delaysOf(source, count)) else null, limit)
        }

        // The file's own delays, in µs, as the GIF or WebP dictionary of each frame gives them (the unclamped value when there is one).
        private fun delaysOf(source: CGImageSourceRef, count: Int): List<Long> = List(count) { index ->
            val properties = CGImageSourceCopyPropertiesAtIndex(source, index.toULong(), null)
            val seconds = if (properties == null) null else delaySeconds(properties)
            if (properties != null) CFRelease(properties)
            ((seconds ?: DEFAULT_DELAY_SECONDS) * MICROS_PER_SECOND).toLong()
        }

        private fun delaySeconds(properties: kotlinx.cinterop.CPointer<cnames.structs.__CFDictionary>): Double? {
            val gif = CFDictionaryGetValue(properties, kCGImagePropertyGIFDictionary)
            if (gif != null) return numberIn(gif.reinterpret(), kCGImagePropertyGIFUnclampedDelayTime) ?: numberIn(gif.reinterpret(), kCGImagePropertyGIFDelayTime)
            val webp = CFDictionaryGetValue(properties, kCGImagePropertyWebPDictionary) ?: return null
            return numberIn(webp.reinterpret(), kCGImagePropertyWebPUnclampedDelayTime) ?: numberIn(webp.reinterpret(), kCGImagePropertyWebPDelayTime)
        }

        private fun numberIn(dictionary: kotlinx.cinterop.CPointer<cnames.structs.__CFDictionary>, key: kotlinx.cinterop.CPointer<cnames.structs.__CFString>?): Double? = memScoped {
            val value = CFDictionaryGetValue(dictionary, key) ?: return@memScoped null
            val out = alloc<DoubleVar>()
            if (CFNumberGetValue(value.reinterpret(), kCFNumberDoubleType, out.ptr)) out.value else null
        }

        private const val DEFAULT_DELAY_SECONDS = 0.1
        private const val MICROS_PER_SECOND = 1_000_000.0
    }
}

/**
 * The sticker pictures of one composition, opened about [OPEN_LEAD_US] before a sticker shows and closed [CLOSE_MARGIN_US] after it is over, so memory holds only
 * what is near the playhead (the same windows as Android's `StickerOverlay`; the project allows 4 moving stickers at once). Render queue only.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class StickerPictures(private val maxPixels: Int) {
    private val open = HashMap<String, StickerPicture?>()

    /** The picture of [clip] if it is within the open window at [timeUs] and could be opened; also lets go of pictures that are far away. */
    fun pictureFor(clip: StickerClip, timeUs: Long): StickerPicture? {
        if (timeUs < clip.startUs - OPEN_LEAD_US || timeUs >= clip.endUs + CLOSE_MARGIN_US) return null
        // A file that can't be opened is remembered as null, so it isn't tried again on every frame.
        if (!open.containsKey(clip.itemId)) open[clip.itemId] = StickerPicture.open(clip, maxPixels)
        return open[clip.itemId]
    }

    /** Closes the pictures whose stickers are not near [timeUs]. */
    fun trim(clips: List<StickerClip>, timeUs: Long) {
        if (open.isEmpty()) return
        val keep = clips.filter { timeUs >= it.startUs - OPEN_LEAD_US - CLOSE_MARGIN_US && timeUs < it.endUs + CLOSE_MARGIN_US }.mapTo(HashSet()) { it.itemId }
        val iterator = open.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in keep) {
                entry.value?.close()
                iterator.remove()
            }
        }
    }

    fun clear() {
        open.values.forEach { it?.close() }
        open.clear()
    }

    private companion object {
        const val OPEN_LEAD_US = 500_000L
        const val CLOSE_MARGIN_US = 1_000_000L
    }
}
