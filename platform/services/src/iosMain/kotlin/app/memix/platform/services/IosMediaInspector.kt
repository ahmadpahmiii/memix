@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import app.memix.core.domain.media.MediaFacts
import app.memix.core.domain.media.MediaInspector
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.PixelSize
import kotlin.math.abs
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAsset
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.duration
import platform.AVFoundation.isPlayable
import platform.AVFoundation.naturalSize
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.tracksWithMediaType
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
import platform.CoreGraphics.CGImageRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSURL
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.kCGImagePropertyOrientation
import platform.ImageIO.kCGImagePropertyPixelHeight
import platform.ImageIO.kCGImagePropertyPixelWidth
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize

/**
 * Checks copies with Apple's own media frameworks: AVFoundation for videos and sounds (a track the phone can decode, and a length), ImageIO for photos
 * (the header gives the shown size; a small decode proves the picture opens). Nothing is played or fully decoded, so a check takes milliseconds.
 */
internal class IosMediaInspector(private val ioDispatcher: CoroutineDispatcher) : MediaInspector {
    override suspend fun inspect(path: String, kind: MediaKind): MediaFacts? = withContext(ioDispatcher) {
        val url = NSURL.fileURLWithPath(AppFileSystem.absolutePath(path))
        if (!AppFileSystem.exists(AppFileSystem.absolutePath(path))) return@withContext null
        when (kind) {
            MediaKind.VIDEO -> inspectVideo(url)
            MediaKind.IMAGE -> inspectPhoto(url)
            MediaKind.AUDIO -> inspectSound(url)
        }
    }

    private fun inspectVideo(url: NSURL): MediaFacts? {
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val video = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: return null
        val durationUs = asset.durationUs()
        val size = video.shownSize()
        if (!asset.isPlayable() || durationUs <= 0 || size.widthPx <= 0 || size.heightPx <= 0) return null
        return MediaFacts(durationUs, size, hasAudio = asset.tracksWithMediaType(AVMediaTypeAudio).isNotEmpty())
    }

    private fun inspectSound(url: NSURL): MediaFacts? {
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val durationUs = asset.durationUs()
        if (!asset.isPlayable() || asset.tracksWithMediaType(AVMediaTypeAudio).isEmpty() || durationUs <= 0) return null
        return MediaFacts(durationUs, pixelSize = null, hasAudio = true)
    }

    private fun AVAsset.durationUs(): Long = duration.useContents { if (timescale <= 0) 0L else value * MICROS_PER_SECOND / timescale }

    // The picture as shown: the file's own turn applied, so a phone video held upright is tall.
    private fun AVAssetTrack.shownSize(): PixelSize {
        val (width, height) = naturalSize.useContents { width.toInt() to height.toInt() }
        val turnedSideways = preferredTransform.useContents { abs(b) > abs(a) }
        return if (turnedSideways) PixelSize(height, width) else PixelSize(width, height)
    }

    private fun inspectPhoto(url: NSURL): MediaFacts? = memScoped {
        val urlRef = CFBridgingRetain(url) ?: return@memScoped null
        val source = CGImageSourceCreateWithURL(urlRef.reinterpret(), null)
        CFRelease(urlRef)
        if (source == null) return@memScoped null
        try {
            val properties = CGImageSourceCopyPropertiesAtIndex(source, 0u, null) ?: return@memScoped null
            val width = properties.intValue(kCGImagePropertyPixelWidth)
            val height = properties.intValue(kCGImagePropertyPixelHeight)
            val orientation = properties.intValue(kCGImagePropertyOrientation)
            CFRelease(properties)
            if (width <= 0 || height <= 0) return@memScoped null
            // Decoding a small version proves the picture opens, even for a 50 MP photo.
            val preview = decodePreview(source) ?: return@memScoped null
            CGImageRelease(preview)
            // EXIF orientations 5 to 8 are the quarter turns.
            val turned = orientation in FIRST_QUARTER_TURN_ORIENTATION..LAST_QUARTER_TURN_ORIENTATION
            MediaFacts(durationUs = null, pixelSize = if (turned) PixelSize(height, width) else PixelSize(width, height), hasAudio = false)
        } finally {
            CFRelease(source)
        }
    }

    private fun decodePreview(source: platform.ImageIO.CGImageSourceRef) = memScoped {
        val limit = alloc<IntVar>().also { it.value = CHECK_DECODE_MAX_SIDE_PX }
        val limitNumber = CFNumberCreate(null, kCFNumberIntType, limit.ptr)
        val options = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
        CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, limitNumber)
        val image = CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
        CFRelease(options)
        CFRelease(limitNumber)
        image
    }

    private fun platform.CoreFoundation.CFDictionaryRef.intValue(key: platform.CoreFoundation.CFStringRef?): Int = memScoped {
        val number = CFDictionaryGetValue(this@intValue, key) ?: return@memScoped 0
        val out = alloc<IntVar>()
        CFNumberGetValue(number.reinterpret(), kCFNumberIntType, out.ptr)
        out.value
    }

    private companion object {
        const val MICROS_PER_SECOND = 1_000_000L
        const val CHECK_DECODE_MAX_SIDE_PX = 512
        const val FIRST_QUARTER_TURN_ORIENTATION = 5
        const val LAST_QUARTER_TURN_ORIENTATION = 8
    }
}
