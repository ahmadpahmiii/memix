package app.memix.engine.photo

import app.memix.core.model.project.PixelSize
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.CPointer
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
import platform.CoreFoundation.kCFNumberIntType
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGImageRef
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSURL
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.CGImageSourceGetCount
import platform.ImageIO.CGImageSourceRef
import platform.ImageIO.kCGImagePropertyOrientation
import platform.ImageIO.kCGImagePropertyPixelHeight
import platform.ImageIO.kCGImagePropertyPixelWidth
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceShouldCacheImmediately
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize

/**
 * A picture file opened with ImageIO (JPEG, PNG, HEIC, GIF, WebP and what else the system reads). Decoding goes through the thumbnail call, which scales while it
 * decodes (a 48 MP photo never exists in memory at full size for a layer drawn at screen size) and applies the file's EXIF orientation. Never scales up: the limit is
 * capped by the picture's own size, because ImageIO would otherwise stretch a small file to the limit. The caller closes it.
 */
@OptIn(ExperimentalForeignApi::class)
internal class ImageIoSource private constructor(private val source: CGImageSourceRef) {
    /** How many pictures the file holds (frames of a GIF or WebP; 1 for a still). */
    val frameCount: Int get() = CGImageSourceGetCount(source).toInt()

    /** The size of picture [index] as shown (the EXIF turn applied: a portrait phone photo is taller than wide). Null when the file doesn't say. */
    fun shownSize(index: Int = 0): PixelSize? = withProperties(index) { properties ->
        val width = intIn(properties, kCGImagePropertyPixelWidth) ?: return@withProperties null
        val height = intIn(properties, kCGImagePropertyPixelHeight) ?: return@withProperties null
        val turnsSideways = (intIn(properties, kCGImagePropertyOrientation) ?: 1) in SIDEWAYS_ORIENTATIONS
        if (turnsSideways) PixelSize(height, width) else PixelSize(width, height)
    }

    /** Runs [block] with the property dictionary of picture [index] (released after it); null when the file has none. */
    fun <T> withProperties(index: Int, block: (CPointer<cnames.structs.__CFDictionary>) -> T?): T? {
        val properties = CGImageSourceCopyPropertiesAtIndex(source, index.toULong(), null) ?: return null
        try {
            return block(properties)
        } finally {
            CFRelease(properties)
        }
    }

    /**
     * Picture [index] scaled down so its long side is at most [maxLongSidePx], turned upright. The caller releases it with `CGImageRelease`; null when it can't be
     * decoded.
     */
    fun decode(index: Int, maxLongSidePx: Int): CGImageRef? = memScoped {
        val own = shownSize(index)
        val limit = if (own == null) maxLongSidePx else min(maxLongSidePx, max(own.widthPx, own.heightPx))
        val limitValue = alloc<IntVar>().also { it.value = max(1, limit) }
        val limitNumber = CFNumberCreate(null, kCFNumberIntType, limitValue.ptr)
        val options = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceShouldCacheImmediately, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, limitNumber)
        val image = CGImageSourceCreateThumbnailAtIndex(source, index.toULong(), options)
        CFRelease(options)
        CFRelease(limitNumber)
        image
    }

    fun close() = CFRelease(source)

    companion object {
        /** The file at [url] opened, or null when the system can't read it. */
        fun open(url: NSURL): ImageIoSource? {
            val urlRef = CFBridgingRetain(url) ?: return null
            val source = CGImageSourceCreateWithURL(urlRef.reinterpret(), null)
            CFRelease(urlRef)
            return source?.let { ImageIoSource(it) }
        }

        // EXIF orientations 5 to 8 turn the picture a quarter, so width and height swap.
        private val SIDEWAYS_ORIENTATIONS = 5..8

        private fun intIn(properties: CPointer<cnames.structs.__CFDictionary>, key: CPointer<cnames.structs.__CFString>?): Int? = memScoped {
            val value = CFDictionaryGetValue(properties, key) ?: return@memScoped null
            val out = alloc<IntVar>()
            if (CFNumberGetValue(value.reinterpret(), kCFNumberIntType, out.ptr)) out.value else null
        }
    }
}
