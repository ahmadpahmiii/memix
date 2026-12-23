package app.memix.engine.video

import app.memix.core.domain.Logger
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.downloadTaskWithURL
import platform.Foundation.NSUserDomainMask

/**
 * The on-disk cache of the Template screen's preview files, the iOS twin of Android's `SimpleCache` (spec P4-05 → Posters and the cache): a preview that has
 * played once plays again offline. One file per URL in the caches folder, named by a hash of the URL, at most [MAX_BYTES] in all, the least recently used
 * dropped first. Safe from any thread: two fetches of one URL download twice and the later move wins, and a trim that meets a file another fetch is moving only
 * skips it; both are harmless. The caches folder is the system's to clear when the phone is short of room, which is right for files that can be downloaded again.
 */
@OptIn(ExperimentalForeignApi::class)
internal class TemplatePreviewCache(private val logger: Logger) {
    /** The file of [url] if it was fetched before; marks it used now. */
    fun cachedFile(url: String): NSURL? {
        val file = fileOf(url) ?: return null
        val path = file.path ?: return null
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return null
        NSFileManager.defaultManager.setAttributes(mapOf(NSFileModificationDate to NSDate()), ofItemAtPath = path, error = null)
        return file
    }

    /** Downloads [url] into the cache; null when it can't be fetched (offline, a bad answer, cancelled). */
    suspend fun fetch(url: String): NSURL? {
        val source = NSURL.URLWithString(url) ?: return null
        val target = fileOf(url) ?: return null
        val fetched = suspendCancellableCoroutine { continuation ->
            val task = NSURLSession.sharedSession.downloadTaskWithURL(source) { location, response, error ->
                val ok = error == null && location != null && (response as? NSHTTPURLResponse)?.statusCode in HTTP_OK_RANGE
                // The system deletes the downloaded file when this block returns, so it moves now.
                val moved = ok && location != null && move(location, target)
                continuation.resume(moved)
            }
            continuation.invokeOnCancellation { task.cancel() }
            task.resume()
        }
        if (!fetched) return null
        // A walk over the folder: off the main thread.
        withContext(Dispatchers.Default) { trim() }
        return target
    }

    private fun move(from: NSURL, to: NSURL): Boolean {
        val files = NSFileManager.defaultManager
        files.removeItemAtURL(to, null)
        return files.moveItemAtURL(from, toURL = to, error = null)
    }

    // Drops the least recently used files until the folder is within the limit.
    private fun trim() {
        val folder = folder() ?: return
        val files = NSFileManager.defaultManager
        val names = files.contentsOfDirectoryAtPath(folder, null).orEmpty().filterIsInstance<String>()
        val entries = names.mapNotNull { name ->
            val attributes = files.attributesOfItemAtPath("$folder/$name", null) ?: return@mapNotNull null
            Entry("$folder/$name", (attributes[NSFileSize] as? Number)?.toLong() ?: 0L, (attributes[NSFileModificationDate] as? NSDate)?.timeIntervalSinceReferenceDate ?: 0.0)
        }.sortedBy { it.usedAt }
        var total = entries.sumOf { it.bytes }
        for (entry in entries) {
            if (total <= MAX_BYTES) break
            if (files.removeItemAtPath(entry.path, null)) total -= entry.bytes
            else logger.debug(TAG, "A cached preview couldn't be removed")
        }
    }

    private class Entry(val path: String, val bytes: Long, val usedAt: Double)

    private fun fileOf(url: String): NSURL? {
        val folder = folder() ?: return null
        var hash = FNV_OFFSET
        for (character in url) hash = (hash xor character.code.toLong()) * FNV_PRIME
        return NSURL.fileURLWithPath("$folder/${hash.toULong().toString(HEX)}.mp4")
    }

    private fun folder(): String? {
        val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        val path = "$caches/template-previews"
        return path.takeIf { NSFileManager.defaultManager.createDirectoryAtPath(it, withIntermediateDirectories = true, attributes = null, error = null) }
    }

    private companion object {
        const val TAG = "MemixTemplates"

        // About fifty previews at their 2 MB limit (spec P4-05 → Posters and the cache).
        const val MAX_BYTES = 100L * 1024 * 1024
        val HTTP_OK_RANGE = 200L..299L
        const val FNV_OFFSET = -3750763034362895579L
        const val FNV_PRIME = 1099511628211L
        const val HEX = 16
    }
}
