package app.memix.engine.photo

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.refTo
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.kCFNumberDoubleType
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGImageRef
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSMutableData
import platform.Foundation.NSURL
import platform.ImageIO.CGImageDestinationAddImage
import platform.ImageIO.CGImageDestinationCreateWithData
import platform.ImageIO.CGImageDestinationCreateWithURL
import platform.ImageIO.CGImageDestinationFinalize
import platform.ImageIO.CGImageDestinationRef
import platform.ImageIO.kCGImageDestinationLossyCompressionQuality
import platform.posix.memcpy

/**
 * JPEG and PNG written by ImageIO (spec P2-08 → What the file is): sRGB, and no EXIF, because nothing is added to the destination but the picture itself, so a source
 * photo's location and camera data never travel. ImageIO's JPEG is not libjpeg's: the same quality number gives a file of a similar, not an identical, size.
 * (WebP is not here: ImageIO decodes it on iOS but has no WebP encoder, see [SkiaWebp].)
 */
@OptIn(ExperimentalForeignApi::class)
internal object ImageIoEncoder {
    private const val JPEG = "public.jpeg"
    private const val PNG = "public.png"
    private const val PERCENT = 100.0

    /** Writes [image] as a JPEG at [quality] (1 to 100) to the file at [url]. False when the file can't be written. */
    fun writeJpeg(image: CGImageRef, quality: Int, url: NSURL): Boolean = writeTo(url, JPEG, image, quality)

    /** Writes [image] as a PNG to the file at [url]. False when the file can't be written. */
    fun writePng(image: CGImageRef, url: NSURL): Boolean = writeTo(url, PNG, image, null)

    /** [image] as JPEG bytes at [quality], or null when it can't be encoded. */
    fun jpegBytes(image: CGImageRef, quality: Int): ByteArray? = bytesOf(JPEG, image, quality)

    /** [image] as PNG bytes, or null when it can't be encoded. */
    fun pngBytes(image: CGImageRef): ByteArray? = bytesOf(PNG, image, null)

    private fun writeTo(url: NSURL, type: String, image: CGImageRef, quality: Int?): Boolean {
        val typeRef = CFBridgingRetain(type)?.reinterpret<cnames.structs.__CFString>() ?: return false
        val urlRef = CFBridgingRetain(url)
        if (urlRef == null) {
            CFRelease(typeRef)
            return false
        }
        val destination = CGImageDestinationCreateWithURL(urlRef.reinterpret(), typeRef, 1u, null)
        CFRelease(urlRef)
        CFRelease(typeRef)
        return finish(destination, image, quality)
    }

    private fun bytesOf(type: String, image: CGImageRef, quality: Int?): ByteArray? {
        val data = NSMutableData()
        val dataRef = CFBridgingRetain(data)?.reinterpret<cnames.structs.__CFData>() ?: return null
        val typeRef = CFBridgingRetain(type)?.reinterpret<cnames.structs.__CFString>()
        val destination = if (typeRef == null) null else CGImageDestinationCreateWithData(dataRef.reinterpret(), typeRef, 1u, null)
        typeRef?.let { CFRelease(it) }
        val finished = finish(destination, image, quality)
        CFRelease(dataRef)
        if (!finished) return null
        return ByteArray(data.length.toInt()).also { if (it.isNotEmpty()) memcpy(it.refTo(0), data.bytes, data.length) }
    }

    // Adds the picture (with the lossy quality when there is one), finalizes and releases the destination.
    private fun finish(destination: CGImageDestinationRef?, image: CGImageRef, quality: Int?): Boolean = memScoped {
        if (destination == null) return@memScoped false
        var properties: kotlinx.cinterop.CPointer<cnames.structs.__CFDictionary>? = null
        var number: kotlinx.cinterop.CPointer<cnames.structs.__CFNumber>? = null
        if (quality != null) {
            val value = alloc<kotlinx.cinterop.DoubleVar>().also { it.value = quality.coerceIn(1, 100) / PERCENT }
            number = CFNumberCreate(null, kCFNumberDoubleType, value.ptr)
            properties = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
            CFDictionarySetValue(properties, kCGImageDestinationLossyCompressionQuality, number)
        }
        CGImageDestinationAddImage(destination, image, properties)
        val finished = CGImageDestinationFinalize(destination)
        properties?.let { CFRelease(it) }
        number?.let { CFRelease(it) }
        CFRelease(destination)
        finished
    }
}
