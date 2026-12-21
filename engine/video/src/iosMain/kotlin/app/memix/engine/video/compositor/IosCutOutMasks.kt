package app.memix.engine.video.compositor

import app.memix.core.domain.Logger
import app.memix.core.domain.cutout.CutOutCacheLayout
import app.memix.core.domain.cutout.CutOutMask
import app.memix.core.domain.cutout.CutOutMaskCodec
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.engine.video.ClipCutOut
import kotlin.time.TimeSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_attr_make_with_qos_class
import platform.darwin.dispatch_queue_create
import platform.posix.QOS_CLASS_USER_INITIATED
import platform.posix.memcpy

/**
 * The cached masks of `:engine:segmentation` in memory (P7-07a), read from `Caches/cutout/<folder>/<index>.m` on a serial queue of their own. Memory is bounded: at most
 * [MAX_MASKS] decoded masks (a 256 x 144 mask is 36 KB, so about 2 MB), the least recently asked for go first, and all of them go on a memory warning or when a composition
 * closes ([release]). A file that isn't there yet (the cut is still running) is remembered as missing for [MISSING_MS] (the same as Android's reader answering null for a frame not cut yet), so a frame drawn thirty times a second doesn't stat the
 * same name thirty times a second; a frame the cut writes after that is found by the next check.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosCutOutMasks(private val logger: Logger?) : CutOutMaskSource {
    private val queue = dispatch_queue_create("app.memix.cutout.masks", dispatch_queue_attr_make_with_qos_class(null, QOS_CLASS_USER_INITIATED, 0))
    private val lock = NSLock()
    // Caches/cutout: the same path rule as `IosSegmentationPaths.cutOutCacheRoot` in `:engine:segmentation` (the writer); change both together.
    private val cacheRoot: String? = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull()?.let { "$it/${CutOutCacheLayout.ROOT_NAME}" }
    private val clock = TimeSource.Monotonic.markNow()

    // Behind the lock. Keys are (folder number, frame index) in one Long.
    private val masks = HashMap<Long, Held>()
    private val missingUntilMs = HashMap<Long, Long>()
    private val folderNumbers = HashMap<String, Int>()
    private var useCounter = 0L
    private var lookAheadQueued = false

    private class Held(val mask: CutOutMask, var lastUse: Long)

    init {
        // The system asks apps to give memory back: the masks are only a copy of files, so they go first.
        NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidReceiveMemoryWarningNotification, null, null) { _ -> locked { masks.clear() } }
    }

    override fun maskAt(clip: ClipCutOut, frameIndex: Int): CutOutMask? = locked {
        val held = masks[keyOf(folderOf(clip), frameIndex)] ?: return@locked null
        held.lastUse = ++useCounter
        held.mask
    }

    override fun ensure(needs: List<CutOutNeed>, ready: () -> Unit) {
        if (cacheRoot == null || needs.all(::isSettled)) {
            lookAhead(needs)
            return ready()
        }
        dispatch_async(queue) {
            // The frame request is finished exactly once, whatever the read does.
            try {
                autoreleasepool { needs.forEach(::load) }
            } finally {
                ready()
            }
            lookAheadNow(needs)
        }
    }

    override fun release(clips: Collection<ClipCutOut>) {
        locked {
            val folders = clips.map(::folderOf).toSet()
            masks.keys.removeAll { key -> (key shr INDEX_BITS).toInt() in folders }
            missingUntilMs.keys.removeAll { key -> (key shr INDEX_BITS).toInt() in folders }
        }
    }

    // Every frame of the need's window is in memory or known not to be cut: nothing to read.
    private fun isSettled(need: CutOutNeed): Boolean = locked {
        val folder = folderOf(need.clip)
        (need.centreIndex - need.radius..need.centreIndex + need.radius).all { index -> index < 0 || isSettled(keyOf(folder, index)) }
    }

    private fun isSettled(key: Long): Boolean = key in masks || (missingUntilMs[key] ?: -1L) > nowMs()

    // Reads the missing frames of the window (on the queue), file by file; the lock is held for a map access, never for a read.
    private fun load(need: CutOutNeed) {
        val root = cacheRoot ?: return
        val folder = locked { folderOf(need.clip) }
        val path = "$root/${CutOutCacheLayout.folderName(need.clip.sourcePath, need.clip.settings.modelVersion)}"
        for (index in need.centreIndex - need.radius..need.centreIndex + need.radius) {
            if (index < 0 || locked { isSettled(keyOf(folder, index)) }) continue
            read(keyOf(folder, index), "$path/${CutOutCacheLayout.frameFileName(index)}")
        }
    }

    private fun read(key: Long, file: String) {
        val exists = NSFileManager.defaultManager.fileExistsAtPath(file)
        val mask = if (exists) NSData.dataWithContentsOfFile(file)?.let { CutOutMaskCodec.decode(it.toBytes()) } else null
        // A file that is there but isn't a whole frame (a cut-short write of an older build): drawn as not cut, and the editor's cache check cuts it again.
        if (exists && mask == null) logger?.debug(TAG, "Cut-out frame ${file.substringAfterLast('/')} can't be read")
        locked {
            if (mask == null) {
                missingUntilMs[key] = nowMs() + MISSING_MS
                if (missingUntilMs.size > MAX_MISSING) missingUntilMs.clear()
            } else {
                masks[key] = Held(mask, ++useCounter)
                missingUntilMs.remove(key)
                trimToLimit()
            }
        }
    }

    // Reads 9 frames (AHEAD_FRAMES / 2 each side of a centre that many past the window's edge), in the direction the clip plays, so the next frames are in memory when asked for. One batch waits at a time.
    private fun lookAhead(needs: List<CutOutNeed>) {
        if (cacheRoot == null || needs.isEmpty()) return
        val queued = locked { (lookAheadQueued).also { lookAheadQueued = true } }
        if (queued) return
        dispatch_async(queue) { lookAheadNow(needs) }
    }

    private fun lookAheadNow(needs: List<CutOutNeed>) {
        autoreleasepool {
            for (need in needs) {
                val step = if (need.clip.reversed) -1 else 1
                val from = need.centreIndex + step * (need.radius + 1)
                load(CutOutNeed(need.clip, from + step * (AHEAD_FRAMES / 2), AHEAD_FRAMES / 2))
            }
        }
        locked { lookAheadQueued = false }
    }

    // Behind the lock: the least recently used masks go until the limit holds.
    private fun trimToLimit() {
        while (masks.size > MAX_MASKS) {
            val oldest = masks.entries.minByOrNull { it.value.lastUse } ?: return
            masks.remove(oldest.key)
        }
    }

    // Behind the lock.
    private fun folderOf(clip: ClipCutOut): Int {
        val name = "${clip.sourcePath}@${clip.settings.modelVersion}"
        return folderNumbers.getOrPut(name) { folderNumbers.size }
    }

    private fun keyOf(folder: Int, index: Int): Long = (folder.toLong() shl INDEX_BITS) or (index.toLong() and INDEX_MASK)

    private fun nowMs(): Long = clock.elapsedNow().inWholeMilliseconds

    private fun NSData.toBytes(): ByteArray {
        val bytes = ByteArray(length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
        return bytes
    }

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    private companion object {
        const val TAG = "IosCutOutMasks"
        const val MAX_MASKS = 64
        const val MAX_MISSING = 512
        const val MISSING_MS = 200L
        const val AHEAD_FRAMES = 8
        const val INDEX_BITS = 32
        const val INDEX_MASK = 0xFFFFFFFFL
    }
}
