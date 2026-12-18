package app.memix.engine.video.compositor

import app.memix.core.model.project.PixelSize
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFNumberDoubleType
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSURL
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.CGImageSourceRef
import platform.ImageIO.kCGImagePropertyOrientation
import platform.ImageIO.kCGImagePropertyPixelHeight
import platform.ImageIO.kCGImagePropertyPixelWidth

/** The first EXIF orientation value that turns the picture on its side (5 to 8). */
private const val FIRST_SIDEWAYS_ORIENTATION = 5.0

/** The picture [index] of [source] as shown (EXIF turn applied) from its header, with no decode; null when the header can't be read. */
@OptIn(ExperimentalForeignApi::class)
internal fun shownPixelSize(source: CGImageSourceRef, index: Int): PixelSize? = memScoped {
    val properties = CGImageSourceCopyPropertiesAtIndex(source, index.toULong(), null) ?: return@memScoped null
    fun number(key: kotlinx.cinterop.CPointer<*>?): Double? {
        val value = CFDictionaryGetValue(properties, key) ?: return null
        val out = alloc<DoubleVar>()
        return if (CFNumberGetValue(value.reinterpret(), kCFNumberDoubleType, out.ptr)) out.value else null
    }
    val width = number(kCGImagePropertyPixelWidth)
    val height = number(kCGImagePropertyPixelHeight)
    val orientation = number(kCGImagePropertyOrientation) ?: 1.0
    CFRelease(properties)
    if (width == null || height == null || width < 1 || height < 1) return@memScoped null
    if (orientation >= FIRST_SIDEWAYS_ORIENTATION) PixelSize(height.toInt(), width.toInt()) else PixelSize(width.toInt(), height.toInt())
}

/** The picture at [url] as shown, from its header; null when the file isn't there or isn't a picture. */
@OptIn(ExperimentalForeignApi::class)
internal fun shownPixelSize(url: NSURL): PixelSize? {
    val urlRef = CFBridgingRetain(url) ?: return null
    val source = CGImageSourceCreateWithURL(urlRef.reinterpret(), null)
    CFRelease(urlRef)
    if (source == null) return null
    val size = shownPixelSize(source, 0)
    CFRelease(source)
    return size
}
