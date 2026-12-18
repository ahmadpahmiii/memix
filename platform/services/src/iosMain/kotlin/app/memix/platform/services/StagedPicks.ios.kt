@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import kotlin.uuid.ExperimentalUuidApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.uuid.Uuid
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.timeIntervalSinceNow

/**
 * Where the pickers leave what the user picked until `IosMediaFiles.copy` copies it into the app's files (the origin handed to the import is a `file://`
 * URL here). PHPicker and the document picker give out files that are deleted when their callback returns, so each one is moved here at once (a rename
 * on the same volume, no second copy). The folder is in the temporary directory, which iOS clears when space runs low; anything older than a day is
 * deleted at the next pick, long after any import has finished with it.
 */
internal object StagedPicks {
    private const val FOLDER = "memix-picks"
    private const val KEEP_SECONDS = 24 * 60 * 60.0

    private val fileManager: NSFileManager get() = NSFileManager.defaultManager
    private val folderPath: String get() = NSTemporaryDirectory().trimEnd('/') + "/" + FOLDER

    /** Moves the file at [source] here, keeping its extension, and returns its `file://` URL, or null when it can't be moved. */
    @OptIn(ExperimentalUuidApi::class)
    fun stage(source: NSURL): String? {
        fileManager.createDirectoryAtPath(folderPath, withIntermediateDirectories = true, attributes = null, error = null)
        val extension = source.pathExtension?.takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
        val target = NSURL.fileURLWithPath("$folderPath/${Uuid.random()}$extension")
        val moved = fileManager.moveItemAtURL(source, toURL = target, error = null)
        return if (moved) target.absoluteString else null
    }

    /** A URL no file is at: a pick that could not be loaded (an iCloud item that did not download) stays in the list, so the import reports it like any unreadable item. */
    @OptIn(ExperimentalUuidApi::class)
    fun unavailable(): String = "file://$folderPath/unavailable-${Uuid.random()}"

    fun deleteOldFiles() {
        val names = fileManager.contentsOfDirectoryAtPath(folderPath, null).orEmpty().filterIsInstance<String>()
        for (name in names) {
            val path = "$folderPath/$name"
            val modified = fileManager.attributesOfItemAtPath(path, null)?.get(NSFileModificationDate) as? NSDate
            if (modified != null && -modified.timeIntervalSinceNow > KEEP_SECONDS) fileManager.removeItemAtPath(path, null)
        }
    }
}
