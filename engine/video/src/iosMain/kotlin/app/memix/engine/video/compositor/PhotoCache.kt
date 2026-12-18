package app.memix.engine.video.compositor

import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.coveredImageSize
import app.memix.engine.video.IosAppFiles
import app.memix.engine.video.reducedPicture
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import kotlinx.cinterop.DoubleVar
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFNumberDoubleType
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.CoreImage.CIImage
import platform.Foundation.CFBridgingRetain
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.kCGImagePropertyOrientation
import platform.ImageIO.kCGImagePropertyPixelHeight
import platform.ImageIO.kCGImagePropertyPixelWidth

/** A decoded photo: the picture and its size in pixels, EXIF turn applied. */
@OptIn(ExperimentalForeignApi::class)
internal class DecodedPhoto(val image: CIImage, val widthPx: Int, val heightPx: Int) {
    val bytes: Long get() = widthPx.toLong() * heightPx * PhotoCache.BYTES_PER_PIXEL
}

/**
 * The photos (main stills, photo overlays, the canvas background picture) the compositor draws, each decoded once at the size it is drawn at and kept for the
 * next frames; the least recently used go when more than [MAX_PHOTOS] or [MAX_BYTES] are held, and all go on [clear]. Used on the render queue only (one thread), so
 * it takes no lock; [clear] is called by [CompositorQueue.run].
 *
 * The decode reads the file once, at no more than the size asked for, with the EXIF orientation applied (ImageIO's thumbnail path), so a 48 MP photo never
 * sits in memory at its own size.
 */
@OptIn(ExperimentalForeignApi::class)
internal class PhotoCache {
    private class Entry(val key: String, val photo: DecodedPhoto?)

    // Most recently used last. A photo that can't be read is kept as null, so a bad file is tried once, not on every frame.
    private val entries = ArrayList<Entry>()

    /** The photo at [path] decoded to at most [longSidePx] on its long side; null when it is missing or can't be decoded. */
    fun photo(path: String, longSidePx: Int): DecodedPhoto? {
        val key = "$path@$longSidePx"
        val at = entries.indexOfFirst { it.key == key }
        if (at >= 0) return entries.removeAt(at).also { entries += it }.photo
        val decoded = decode(path, longSidePx)
        entries += Entry(key, decoded)
        trim()
        return decoded
    }

    /** The picture at [path] scaled to cover [frame] (the background image, P2-12): decoded at the cover size, which the caller centres and crops. */
    fun cover(path: String, frame: PixelSize): DecodedPhoto? {
        val shown = shownSize(path) ?: return null
        val covered = coveredImageSize(shown, frame)
        return photo(path, ceil(max(covered.width, covered.height)).toInt().coerceIn(1, MAX_LONG_SIDE_PX))
    }

    fun clear() {
        entries.clear()
    }

    private fun trim() {
        while (entries.size > MAX_PHOTOS || entries.sumOf { it.photo?.bytes ?: 0L } > MAX_BYTES) {
            if (entries.size <= 1) return
            entries.removeAt(0)
        }
    }

    private fun decode(path: String, longSidePx: Int): DecodedPhoto? {
        val url = IosAppFiles.existingFile(path) ?: return null
        val picture = reducedPicture(url, longSidePx.coerceIn(1, MAX_LONG_SIDE_PX)) ?: return null
        val image = CIImage.imageWithCGImage(picture.image, SharedCoreImage.uncolouredImage)
        val width = CGImageGetWidth(picture.image).toInt()
        val height = CGImageGetHeight(picture.image).toInt()
        // The CIImage keeps the bitmap alive; this is the reference reducedPicture handed over.
        CGImageRelease(picture.image)
        return DecodedPhoto(image, width, height)
    }

    companion object {
        const val MAX_PHOTOS = 4
        const val MAX_BYTES = 64L * 1024 * 1024
        const val MAX_LONG_SIDE_PX = 4096
        const val BYTES_PER_PIXEL = 4L
        private const val FIRST_SIDEWAYS_ORIENTATION = 5.0
    }

    // The photo's size as shown (EXIF turn applied) from its header, with no decode.
    private fun shownSize(path: String): PixelSize? = memScoped {
        val url = IosAppFiles.existingFile(path) ?: return@memScoped null
        val urlRef = CFBridgingRetain(url) ?: return@memScoped null
        val source = CGImageSourceCreateWithURL(urlRef.reinterpret(), null)
        CFRelease(urlRef)
        if (source == null) return@memScoped null
        val properties = CGImageSourceCopyPropertiesAtIndex(source, 0u, null)
        CFRelease(source)
        if (properties == null) return@memScoped null
        fun number(key: Any?): Double? {
            val value = CFDictionaryGetValue(properties, key as? kotlinx.cinterop.CPointer<*>) ?: return null
            val out = alloc<DoubleVar>()
            return if (CFNumberGetValue(value.reinterpret(), kCFNumberDoubleType, out.ptr)) out.value else null
        }
        val width = number(kCGImagePropertyPixelWidth)
        val height = number(kCGImagePropertyPixelHeight)
        val orientation = number(kCGImagePropertyOrientation) ?: 1.0
        CFRelease(properties)
        if (width == null || height == null) return@memScoped null
        if (orientation >= FIRST_SIDEWAYS_ORIENTATION) PixelSize(height.toInt(), width.toInt()) else PixelSize(width.toInt(), height.toInt())
    }
}

/** The long side to decode a photo at so its shown part ([neededScale] canvas pixels per source pixel) is sharp, never above its own size. */
internal fun photoDecodeLongSide(sourceWidthPx: Int?, sourceHeightPx: Int?, neededScale: Double, fallbackPx: Int): Int {
    if (sourceWidthPx == null || sourceHeightPx == null || sourceWidthPx <= 0 || sourceHeightPx <= 0) return fallbackPx
    val long = max(sourceWidthPx, sourceHeightPx)
    return ceil(long * neededScale.coerceAtMost(1.0)).toInt().coerceIn(1, PhotoCache.MAX_LONG_SIDE_PX)
}
