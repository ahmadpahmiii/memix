package app.memix.engine.video

import platform.Foundation.NSApplicationSupportDirectory
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * The app's files directory on iOS, the base of every `cachedCopyPath` (TECHNICAL_DESIGN, Media references: paths are relative because iOS moves the app
 * container on every update, so the absolute path is looked up on each use and never stored). Application Support is the place for files the app owns and the
 * user doesn't browse; it is included in backups. Choice for owner review (P7-03a); the platform services of P7-08 must write media copies under the same folder.
 */
@OptIn(ExperimentalForeignApi::class)
internal object IosAppFiles {
    /**
     * The file at [relativePath] under the files directory, or null when it isn't there. A path that starts with `/` is an absolute path and is used as it is: only for
     * files outside the project that a composition makes for itself and never saves (the held frames of the transitions, in the Caches directory).
     */
    fun existingFile(relativePath: String): NSURL? {
        if (relativePath.startsWith("/")) return if (NSFileManager.defaultManager.fileExistsAtPath(relativePath)) NSURL.fileURLWithPath(relativePath) else null
        val directory = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        val path = "$directory/$relativePath"
        return if (NSFileManager.defaultManager.fileExistsAtPath(path)) NSURL.fileURLWithPath(path) else null
    }

    private fun base(): String? = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String

    /** The folder at [relativePath] under the files directory, made if it isn't there; null when it can't be made. */
    fun folder(relativePath: String): NSURL? {
        val path = "${base() ?: return null}/$relativePath"
        val made = NSFileManager.defaultManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
        return if (made) NSURL.fileURLWithPath(path, isDirectory = true) else null
    }

    /** Where a new file at [relativePath] goes: its folder is made, and left out of backups when [excludeFromBackup]. The file itself isn't created. */
    fun newFile(relativePath: String, excludeFromBackup: Boolean = false): NSURL? {
        val parent = folder(relativePath.substringBeforeLast('/', missingDelimiterValue = "")) ?: return null
        if (excludeFromBackup) parent.setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
        return NSURL.fileURLWithPath("${base() ?: return null}/$relativePath")
    }

    /** Marks the file at [relativePath] as used now, so a cache that drops what nothing has used for a while keeps it. */
    fun touch(relativePath: String) {
        val path = "${base() ?: return}/$relativePath"
        NSFileManager.defaultManager.setAttributes(mapOf(NSFileModificationDate to NSDate()), ofItemAtPath = path, error = null)
    }
}
