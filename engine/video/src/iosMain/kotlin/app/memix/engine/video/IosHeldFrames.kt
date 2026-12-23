package app.memix.engine.video

import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.engine.video.compositor.shownPixelSize
import kotlin.math.max
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.duration
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.timeIntervalSinceNow
import platform.Foundation.writeToURL
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation

/**
 * The held frames of the transitions (P4-08, iOS twin of Android's `HeldFrames`): where a clip has no footage beyond its trim, its edge frame is held for the stretch of
 * the window the missing footage would have filled. Each frame is read once from the clip's own file by `AVAssetImageGenerator` (the file's own turn applied, the exact
 * frame) into a JPEG in the Caches directory (a week and 50 MB at most) and played like a photo, so a hold is the same picture in the preview and the export. A hold that can't be read is
 * left out by the caller (that side of the cut has nothing beneath it, as on Android).
 *
 * Reads and writes files, and the generator's synchronous call blocks: call it off the main thread (the composition builder is). `copyCGImageAtTime` is deprecated since
 * iOS 16 but still supported; Kotlin/Native's bindings don't expose the asynchronous call (see [IosThumbnailReader]).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosHeldFrames {
    /** A held frame: the JPEG's absolute path (Caches) and its real size. */
    class Held(val path: String, val size: PixelSize)

    /** The JPEG of [source]'s frame at [atUs] (µs in the source), made if it isn't there; null when the frame can't be read. */
    fun still(source: MediaRef, atUs: Long): Held? {
        pruneOnce()
        val sourcePath = source.cachedCopyPath ?: return null
        val folder = cacheFolder() ?: return null
        val path = "$folder/${stableName("$sourcePath@$atUs")}.jpg"
        val manager = NSFileManager.defaultManager
        if (manager.fileExistsAtPath(path)) {
            manager.setAttributes(mapOf(NSFileModificationDate to NSDate()), ofItemAtPath = path, error = null)
        } else if (!write(sourcePath, atUs, path)) {
            return null
        }
        // The size the picture really has (never more than 1920 on a side): the clip's own size no longer describes it.
        val size = shownPixelSize(NSURL.fileURLWithPath(path)) ?: return null
        return Held(path, size)
    }

    private fun write(sourcePath: String, atUs: Long, path: String): Boolean = autoreleasepool {
        val url = IosAppFiles.existingFile(sourcePath) ?: return@autoreleasepool false
        val target = NSURL.fileURLWithPath(path)
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val generator = AVAssetImageGenerator(asset)
        generator.appliesPreferredTrackTransform = true
        generator.setRequestedTimeToleranceBefore(microsToCMTime(0L))
        generator.setRequestedTimeToleranceAfter(microsToCMTime(0L))
        generator.setMaximumSize(CGSizeMake(MAX_SIDE_PX, MAX_SIDE_PX))
        // Asking for the very last instant can return nothing: stay one frame inside the file.
        val lastUs = max(0L, cmTimeToMicros(asset.duration) - LAST_FRAME_MARGIN_US)
        val frame = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            generator.copyCGImageAtTime(microsToCMTime(atUs.coerceIn(0L, lastUs)), null, error.ptr)
        } ?: return@autoreleasepool false
        try {
            val bytes = UIImageJPEGRepresentation(UIImage.imageWithCGImage(frame), JPEG_QUALITY) ?: return@autoreleasepool false
            // Written whole (atomically), so a half-written file never looks like a finished hold.
            bytes.writeToURL(target, atomically = true)
        } finally {
            CGImageRelease(frame)
        }
    }

    // The Caches directory (Android's cacheDir twin): the system may empty it, and a hold is simply made again.
    private fun cacheFolder(): String? {
        val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        val folder = "$caches/$FOLDER"
        val made = NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
        return if (made) folder else null
    }

    // Once per process, at the first read (already off the main thread): holds not used for a week go, then the oldest until the folder is within the cap.
    private fun pruneOnce() {
        if (pruned) return
        pruned = true
        val folder = cacheFolder() ?: return
        val manager = NSFileManager.defaultManager
        class Entry(val path: String, val ageSeconds: Double, val bytes: Long)
        val kept = ArrayList<Entry>()
        for (name in manager.contentsOfDirectoryAtPath(folder, error = null).orEmpty()) {
            val path = "$folder/$name"
            val attributes = manager.attributesOfItemAtPath(path, error = null) ?: continue
            val modified = attributes[NSFileModificationDate] as? NSDate ?: continue
            val age = -modified.timeIntervalSinceNow
            if (age > MAX_AGE_SECONDS) {
                manager.removeItemAtPath(path, error = null)
            } else {
                kept += Entry(path, age, (attributes[NSFileSize] as? NSNumber)?.longLongValue ?: 0L)
            }
        }
        var total = kept.sumOf { it.bytes }
        for (entry in kept.sortedByDescending { it.ageSeconds }) {
            if (total <= MAX_TOTAL_BYTES) break
            manager.removeItemAtPath(entry.path, error = null)
            total -= entry.bytes
        }
    }

    // A name that is the same on every launch: FNV-1a over the text's UTF-8 bytes (never an identity hash, never String.hashCode, which collides too easily for 64 bits of file name).
    private fun stableName(text: String): String {
        var hash = FNV_OFFSET
        for (byte in text.encodeToByteArray()) hash = (hash xor (byte.toLong() and BYTE_MASK)) * FNV_PRIME
        return hash.toULong().toString(HEX)
    }

    private companion object {
        const val FOLDER = "transition-holds"
        const val MAX_SIDE_PX = 1920.0
        const val JPEG_QUALITY = 0.95
        const val LAST_FRAME_MARGIN_US = 40_000L
        const val MAX_AGE_SECONDS = 7.0 * 24 * 60 * 60
        const val MAX_TOTAL_BYTES = 50L * 1024 * 1024
        const val HEX = 16
        const val BYTE_MASK = 0xFFL
        const val FNV_OFFSET = -3750763034362895579L // 0xCBF29CE484222325
        const val FNV_PRIME = 1099511628211L

        // Set on a build thread: a worst case of two prunes at the same time, which is harmless, so it needs no lock.
        @kotlin.concurrent.Volatile
        var pruned = false
    }
}
