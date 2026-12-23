package app.memix.engine.segmentation

import app.memix.core.domain.cutout.CutOutCacheLayout
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.posix.memcpy

/**
 * Where the segmenter reads and writes on iOS. The files directory is the one `:engine:video` resolves every `cachedCopyPath` against (Application Support; the container
 * moves on each app update, so the path is looked up on each use and never stored); the cut-out cache is under Caches, which the system may empty, as on Android's cache
 * dir, and which the reader in `:engine:video` finds by the same [CutOutCacheLayout] names.
 */
internal object IosSegmentationPaths {
    fun filesDirectory(): String? = directory(NSApplicationSupportDirectory)

    // The reader in `:engine:video` (`IosCutOutMasks`) builds the same Caches/cutout path on its own; change both together.
    fun cutOutCacheRoot(): String? = directory(NSCachesDirectory)?.let { "$it/${CutOutCacheLayout.ROOT_NAME}" }

    private fun directory(kind: ULong): String? = NSSearchPathForDirectoriesInDomains(kind, NSUserDomainMask, true).firstOrNull() as? String
}

/** The bytes as an NSData (copied: the array is free to move afterwards). */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

/** The bytes of this NSData, copied. */
@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val result = ByteArray(length.toInt())
    if (result.isNotEmpty()) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}
