@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.numberWithBool

/**
 * The app's files directory on iOS: Application Support, the base of every path the domain calls "relative to the app's files directory" (the same
 * folder `IosAppFiles` in `:engine:video` reads; the absolute path is looked up on each use because iOS moves the container on every update).
 *
 * Application Support does not exist on a fresh install, so a folder is made when the first file is written to it ([prepareFolderFor]), never at start-up.
 * The folders Android leaves out of backups ([BACKUP_EXCLUDED_ROOTS]) are marked `isExcludedFromBackup` when they are made: iCloud backup has
 * a 5 GB free quota that one video would eat, and everything in them is a copy the app can get again (TECHNICAL_DESIGN, iOS platform services).
 */
internal object AppFileSystem {
    /** Same folders as `androidApp/src/main/res/xml/data_extraction_rules.xml`: media copies, the shared sound files and My sounds. */
    private val BACKUP_EXCLUDED_ROOTS = setOf("media", "sounds", "mysounds")

    private val fileManager: NSFileManager get() = NSFileManager.defaultManager

    // Roots already made and marked in this run, so a copy of 200 files checks the disk once.
    private val preparedRoots = mutableSetOf<String>()

    val rootPath: String
        get() = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String
            ?: error("No Application Support directory")

    fun absolutePath(relativePath: String): String = "$rootPath/$relativePath"

    /** Makes the folder that will hold [relativePath] (and the files directory above it), marking the backup-excluded roots on the way. False when it can't be made. */
    fun prepareFolderFor(relativePath: String): Boolean {
        val root = relativePath.substringBefore('/')
        if (root in BACKUP_EXCLUDED_ROOTS && root !in preparedRoots) {
            if (!createFolder("$rootPath/$root") || !excludeFromBackup("$rootPath/$root")) return false
            preparedRoots += root
        }
        return createFolder(absolutePath(relativePath).substringBeforeLast('/'))
    }

    private fun createFolder(path: String): Boolean = fileManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)

    private fun excludeFromBackup(path: String): Boolean = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        NSURL.fileURLWithPath(path).setResourceValue(NSNumber.numberWithBool(true), forKey = NSURLIsExcludedFromBackupKey, error = error.ptr)
    }

    fun exists(path: String): Boolean = fileManager.fileExistsAtPath(path)
}
