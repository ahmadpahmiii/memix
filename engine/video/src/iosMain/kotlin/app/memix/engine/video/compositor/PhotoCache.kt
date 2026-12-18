package app.memix.engine.video.compositor

import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.coveredImageSize
import app.memix.engine.video.IosAppFiles
import app.memix.engine.video.reducedPicture
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateWithName
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreGraphics.kCGColorSpaceSRGB
import platform.CoreImage.CIImage

/** A decoded photo: the picture and its size in pixels, EXIF turn applied, in sRGB. */
@OptIn(ExperimentalForeignApi::class)
internal class DecodedPhoto(val image: CIImage, val widthPx: Int, val heightPx: Int, val hasAlpha: Boolean) {
    val bytes: Long get() = widthPx.toLong() * heightPx * BYTES_PER_PIXEL
}

private const val BYTES_PER_PIXEL = 4L

/**
 * The photos (main stills, photo overlays, the canvas background picture) the compositor draws, each decoded once at the size it is drawn at, never above its own
 * size, and kept for the next frames. [beginFrame] marks a new frame: what the frame in hand uses is never put out, the rest goes least recently used first while
 * more than [MAX_BYTES] are held (so a segment with many photos holds them all, over the limit if it must, and a long project stays bounded). All go on [clear].
 * Used on the render queue only (one thread), so it takes no lock.
 *
 * The decode reads the file once, with the EXIF orientation applied (ImageIO's thumbnail path), and is redrawn into sRGB, so a wide-colour (Display P3) photo has the
 * same values as the video beside it; a 48 MP photo never sits in memory at its own size.
 */
@OptIn(ExperimentalForeignApi::class)
internal class PhotoCache {
    private class Entry(val path: String, val requestedLongSide: Int, val photo: DecodedPhoto?, var lastFrame: Long)

    private val entries = ArrayList<Entry>()
    private val sizes = HashMap<String, PixelSize?>()
    private var frame = 0L

    fun beginFrame() {
        frame += 1
    }

    /** The photo at [path] decoded to at most [longSidePx] on its long side (and no more than its own); null when it is missing or can't be decoded. */
    fun photo(path: String, longSidePx: Int): DecodedPhoto? {
        val wanted = longSidePx.coerceIn(1, MAX_LONG_SIDE_PX)
        val held = entries.firstOrNull { it.path == path && it.requestedLongSide >= wanted }
        if (held != null) {
            held.lastFrame = frame
            return held.photo
        }
        entries.removeAll { it.path == path }
        val decoded = decode(path, wanted)
        entries += Entry(path, wanted, decoded, frame)
        trim()
        return decoded
    }

    /** The picture at [path] scaled to cover [frame] (the background image, P2-12): decoded at the cover size, which the caller centres and crops. */
    fun cover(path: String, frame: PixelSize): DecodedPhoto? {
        val shown = shownSizeOf(path) ?: return null
        val covered = coveredImageSize(shown, frame)
        return photo(path, ceil(max(covered.width, covered.height)).toInt())
    }

    fun clear() {
        entries.clear()
        sizes.clear()
    }

    private fun shownSizeOf(path: String): PixelSize? = sizes.getOrPut(path) { IosAppFiles.existingFile(path)?.let { shownPixelSize(it) } }

    private fun trim() {
        while (entries.sumOf { it.photo?.bytes ?: 0L } > MAX_BYTES) {
            val victim = entries.filter { it.lastFrame < frame }.minByOrNull { it.lastFrame } ?: return
            entries.remove(victim)
        }
    }

    private fun decode(path: String, wantedLongSide: Int): DecodedPhoto? {
        val url = IosAppFiles.existingFile(path) ?: return null
        val own = shownSizeOf(path)
        val limit = if (own == null) wantedLongSide else minOf(wantedLongSide, max(own.widthPx, own.heightPx))
        val picture = reducedPicture(url, limit) ?: return null
        val srgb = inSrgb(picture.image)
        val image = CIImage.imageWithCGImage(srgb, SharedCoreImage.uncolouredImage)
        val decoded = DecodedPhoto(image, CGImageGetWidth(srgb).toInt(), CGImageGetHeight(srgb).toInt(), picture.hasAlpha)
        // The CIImage keeps the bitmap alive; these are the references this function holds.
        CGImageRelease(srgb)
        if (srgb != picture.image) CGImageRelease(picture.image)
        return decoded
    }

    // Redrawn into an 8-bit sRGB bitmap; the picture as it was when drawing isn't possible (an empty context), which leaves the decoded one.
    private fun inSrgb(image: CGImageRef): CGImageRef {
        val width = CGImageGetWidth(image)
        val height = CGImageGetHeight(image)
        val space = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
        val context = CGBitmapContextCreate(null, width, height, 8u, 0u, space, CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little)
        CGColorSpaceRelease(space)
        if (context == null) return image
        CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
        val redrawn = CGBitmapContextCreateImage(context)
        CGContextRelease(context)
        return redrawn ?: image
    }

    companion object {
        const val MAX_BYTES = 64L * 1024 * 1024
        const val MAX_LONG_SIDE_PX = 4096
    }
}

/** The long side to decode a photo at so its shown part ([neededScale] canvas pixels per source pixel) is sharp, never above its own size. */
internal fun photoDecodeLongSide(sourceWidthPx: Int?, sourceHeightPx: Int?, neededScale: Double, fallbackPx: Int): Int {
    if (sourceWidthPx == null || sourceHeightPx == null || sourceWidthPx <= 0 || sourceHeightPx <= 0) return fallbackPx
    val long = max(sourceWidthPx, sourceHeightPx)
    return ceil(long * neededScale.coerceAtMost(1.0)).toInt().coerceIn(1, PhotoCache.MAX_LONG_SIDE_PX)
}
