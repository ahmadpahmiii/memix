package app.memix.engine.video

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberCreate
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
import platform.ImageIO.CGImageSourceRef
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceShouldCacheImmediately
import platform.ImageIO.kCGImagePropertyHasAlpha
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize

/** A photo decoded at a reduced size. The caller releases [image] with `CGImageRelease`. */
@OptIn(ExperimentalForeignApi::class)
internal class ReducedPicture(val image: CGImageRef, val hasAlpha: Boolean)

/**
 * The photo at [url] decoded straight to at most [maxPixels] on its long side (ImageIO never loads the full-size picture), with its EXIF turn applied. Null when
 * the file can't be read. Everything made here but the picture is released before it returns.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun reducedPicture(url: NSURL, maxPixels: Int): ReducedPicture? = memScoped {
    val urlRef = CFBridgingRetain(url) ?: return@memScoped null
    val source = CGImageSourceCreateWithURL(urlRef.reinterpret(), null)
    CFRelease(urlRef)
    if (source == null) return@memScoped null
    val hasAlpha = fileHasAlpha(source)
    val limit = alloc<IntVar>().also { it.value = maxPixels }
    val limitNumber = CFNumberCreate(null, kCFNumberIntType, limit.ptr)
    val options = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
    CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
    CFDictionarySetValue(options, kCGImageSourceShouldCacheImmediately, kCFBooleanTrue)
    CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, limitNumber)
    val image = CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
    CFRelease(options)
    CFRelease(limitNumber)
    CFRelease(source)
    image?.let { ReducedPicture(it, hasAlpha) }
}

// The file's own answer: ImageIO often hands back an opaque PNG as premultiplied RGBA, so the decoded picture's alpha info can't tell.
@OptIn(ExperimentalForeignApi::class)
private fun fileHasAlpha(source: CGImageSourceRef): Boolean {
    val properties = CGImageSourceCopyPropertiesAtIndex(source, 0u, null) ?: return false
    val hasAlpha = CFDictionaryGetValue(properties, kCGImagePropertyHasAlpha) == kCFBooleanTrue
    CFRelease(properties)
    return hasAlpha
}
