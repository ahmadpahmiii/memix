package app.memix.engine.photo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGBitmapInfo
import platform.CoreGraphics.CGColorSpaceCreateWithName
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextClearRect
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextSetInterpolationQuality
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.kCGInterpolationHigh
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreGraphics.kCGColorSpaceSRGB
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * Pixels between Core Graphics and Skia, the two sides of every iOS photo path. Every picture the engine holds is sRGB, premultiplied, one byte each of blue, green,
 * red and alpha in memory (Skia's BGRA_8888, which a little-endian ARGB `Int` is too). Core Graphics converts from whatever colour space the file was in (Display P3
 * photos included) when it draws.
 */
internal const val BYTES_PER_PIXEL = 4

// Premultiplied alpha, first byte order 32 little: the bytes are B, G, R, A.
internal val PREMULTIPLIED_BGRA: CGBitmapInfo = kCGBitmapByteOrder32Little or CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value

// The same bytes with the alpha byte ignored, for pictures that are opaque by construction (the exported scene).
internal val OPAQUE_BGRA: CGBitmapInfo = kCGBitmapByteOrder32Little or CGImageAlphaInfo.kCGImageAlphaNoneSkipFirst.value

/** The pixels of [image] as premultiplied BGRA bytes, [CGImageGetWidth] by [CGImageGetHeight]; null when a context can't be made. */
@OptIn(ExperimentalForeignApi::class)
internal fun CGImageRef.toBgraBytes(): ByteArray? {
    val width = CGImageGetWidth(this).toInt()
    val height = CGImageGetHeight(this).toInt()
    val bytes = ByteArray(width * height * BYTES_PER_PIXEL)
    val space = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    try {
        val drawn = bytes.usePinned { pinned ->
            val context = CGBitmapContextCreate(pinned.addressOf(0), width.toULong(), height.toULong(), BITS_PER_COMPONENT.toULong(), (width * BYTES_PER_PIXEL).toULong(), space, PREMULTIPLIED_BGRA)
                ?: return@usePinned false
            CGContextClearRect(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()))
            CGContextSetInterpolationQuality(context, kCGInterpolationHigh)
            CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), this)
            CGContextRelease(context)
            true
        }
        return if (drawn) bytes else null
    } finally {
        CGColorSpaceRelease(space)
    }
}

/** [image] as a Compose picture (premultiplied sRGB), or null when it can't be drawn. */
@OptIn(ExperimentalForeignApi::class)
internal fun CGImageRef.toImageBitmap(): ImageBitmap? {
    val width = CGImageGetWidth(this).toInt()
    val height = CGImageGetHeight(this).toInt()
    val bytes = toBgraBytes() ?: return null
    return Image.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL), bytes, width * BYTES_PER_PIXEL).toComposeImageBitmap()
}

/**
 * Runs [block] with a Core Graphics image of the [width] x [height] ARGB [pixels], treated as opaque. The image lives only inside [block]: it is released before this
 * returns, and [pixels] stay pinned until then. Null when the image can't be made.
 */
@OptIn(ExperimentalForeignApi::class)
internal inline fun <T> withOpaqueImage(pixels: IntArray, width: Int, height: Int, block: (CGImageRef) -> T): T? {
    val space = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    try {
        return pixels.usePinned { pinned ->
            val context = CGBitmapContextCreate(pinned.addressOf(0), width.toULong(), height.toULong(), BITS_PER_COMPONENT.toULong(), (width * BYTES_PER_PIXEL).toULong(), space, OPAQUE_BGRA)
                ?: return@usePinned null
            val image = CGBitmapContextCreateImage(context)
            CGContextRelease(context)
            if (image == null) return@usePinned null
            try {
                block(image)
            } finally {
                CGImageRelease(image)
            }
        }
    } finally {
        CGColorSpaceRelease(space)
    }
}

internal const val BITS_PER_COMPONENT = 8

/**
 * [image] scaled to fit inside a [sizePx] square (smaller pictures grow, as on Android) and centred on a transparent background, as premultiplied BGRA bytes. Null when a
 * context can't be made.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun fitInSquare(image: CGImageRef, sizePx: Int): ByteArray? {
    val width = CGImageGetWidth(image).toInt()
    val height = CGImageGetHeight(image).toInt()
    val scale = sizePx.toDouble() / maxOf(width, height)
    val drawnWidth = maxOf(1.0, kotlin.math.round(width * scale))
    val drawnHeight = maxOf(1.0, kotlin.math.round(height * scale))
    val bytes = ByteArray(sizePx * sizePx * BYTES_PER_PIXEL)
    val space = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    try {
        return bytes.usePinned { pinned ->
            val context = CGBitmapContextCreate(pinned.addressOf(0), sizePx.toULong(), sizePx.toULong(), BITS_PER_COMPONENT.toULong(), (sizePx * BYTES_PER_PIXEL).toULong(), space, PREMULTIPLIED_BGRA)
                ?: return@usePinned null
            CGContextClearRect(context, CGRectMake(0.0, 0.0, sizePx.toDouble(), sizePx.toDouble()))
            CGContextSetInterpolationQuality(context, kCGInterpolationHigh)
            CGContextDrawImage(context, CGRectMake((sizePx - drawnWidth) / 2.0, (sizePx - drawnHeight) / 2.0, drawnWidth, drawnHeight), image)
            CGContextRelease(context)
            bytes
        }
    } finally {
        CGColorSpaceRelease(space)
    }
}

/** Runs [block] with a Core Graphics image of the premultiplied BGRA [bytes] ([widthPx] x [heightPx]); the image is released before this returns. Null when it can't be made. */
@OptIn(ExperimentalForeignApi::class)
internal inline fun <T> withPremultipliedImage(bytes: ByteArray, widthPx: Int, heightPx: Int, block: (CGImageRef) -> T): T? {
    val space = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    try {
        return bytes.usePinned { pinned ->
            val context = CGBitmapContextCreate(pinned.addressOf(0), widthPx.toULong(), heightPx.toULong(), BITS_PER_COMPONENT.toULong(), (widthPx * BYTES_PER_PIXEL).toULong(), space, PREMULTIPLIED_BGRA)
                ?: return@usePinned null
            val image = CGBitmapContextCreateImage(context)
            CGContextRelease(context)
            if (image == null) return@usePinned null
            try {
                block(image)
            } finally {
                CGImageRelease(image)
            }
        }
    } finally {
        CGColorSpaceRelease(space)
    }
}
