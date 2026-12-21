package app.memix.engine.photo

import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * Where the photo engine's files are on iOS. A project path is relative to the app's files directory (Application Support, the same folder `AppFileSystem` in
 * `:platform:services` writes to); the container moves on every update, so the absolute path is looked up on each use and never stored. A location that starts with
 * `/` or `file:` is a file the engine made itself (an export in the caches folder) and is used as it is.
 */
@OptIn(ExperimentalForeignApi::class)
internal object ImageFiles {
    private val fileManager: NSFileManager get() = NSFileManager.defaultManager

    fun filesDirectory(): String? = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String

    fun cachesDirectory(): String? = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String

    /** The absolute path [location] names, whether or not the file is there. */
    fun absolutePathOf(location: String): String? = when {
        location.startsWith("file:") -> NSURL.URLWithString(location)?.path
        location.startsWith("/") -> location
        else -> filesDirectory()?.let { "$it/$location" }
    }

    /** Whether a **file** is at [location]: a folder of that name is not a picture. */
    fun exists(location: String): Boolean = absolutePathOf(location)?.let { isFile(it) } == true

    private fun isFile(path: String): Boolean = memScoped {
        val isDirectory = alloc<BooleanVar>()
        fileManager.fileExistsAtPath(path, isDirectory.ptr) && !isDirectory.value
    }

    /** The file at [location] as a URL, or null when it isn't there. */
    fun existingUrl(location: String): NSURL? {
        val path = absolutePathOf(location) ?: return null
        return if (isFile(path)) NSURL.fileURLWithPath(path) else null
    }

    /** The folder [name] in the caches directory (made when missing), or null when it can't be made. */
    fun cacheFolder(name: String): String? {
        val path = "${cachesDirectory() ?: return null}/$name"
        return if (fileManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)) path else null
    }

    /** Deletes the folder [name] of the caches directory and what is in it. */
    fun deleteCacheFolder(name: String) {
        val path = "${cachesDirectory() ?: return}/$name"
        fileManager.removeItemAtPath(path, error = null)
    }

    fun delete(path: String) {
        fileManager.removeItemAtPath(path, error = null)
    }

    /** Free bytes on the volume of the app's files, or null when the system doesn't say. */
    fun freeBytes(): Long? {
        val attributes = fileManager.attributesOfFileSystemForPath(filesDirectory() ?: return null, error = null) ?: return null
        return (attributes[NSFileSystemFreeSize] as? Number)?.toLong()
    }

    /** The size of the file at [path] in bytes, or null when it isn't there. */
    fun sizeOf(path: String): Long? = (fileManager.attributesOfItemAtPath(path, error = null)?.get(NSFileSize) as? Number)?.toLong()
}
