@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import app.memix.core.domain.media.MediaPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
    private const val KEEP_SECONDS = 24 * 60 * 60.0

    // A process-lifetime scope for this one fire-and-forget job: no screen or ViewModel owns it.
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val fileManager: NSFileManager get() = NSFileManager.defaultManager
    private val folderPath: String get() = NSTemporaryDirectory().trimEnd('/') + "/" + MediaPaths.PICKS_FOLDER

    /** Moves the file at [source] here, keeping its extension, and returns its `file://` URL, or null when it can't be moved. */
    fun stage(source: NSURL): String? = stagedFile(source)?.absoluteString

    /** Like [stage], but returns the staged file. */
    @OptIn(ExperimentalUuidApi::class)
    fun stagedFile(source: NSURL): NSURL? {
        fileManager.createDirectoryAtPath(folderPath, withIntermediateDirectories = true, attributes = null, error = null)
        val extension = source.pathExtension?.takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
        val target = NSURL.fileURLWithPath("$folderPath/${Uuid.random()}$extension")
        val moved = fileManager.moveItemAtURL(source, toURL = target, error = null)
        return if (moved) target else null
    }

    /** Deletes the staged file at [path] (a file path or `file://` URL) once it is copied. Only files in this folder: anything else is not ours. */
    fun deleteIfStaged(path: String) {
        val file = if (path.startsWith("file:")) NSURL.URLWithString(path)?.path else path
        if (file != null && file.startsWith("$folderPath/")) fileManager.removeItemAtPath(file, null)
    }

    /** Clears day-old files on a background thread: the folder can hold a few large videos, and the picker opens on the main thread. */
    fun deleteOldFilesInBackground() {
        cleanupScope.launch { deleteOldFiles() }
    }

    private fun deleteOldFiles() {
        val names = fileManager.contentsOfDirectoryAtPath(folderPath, null).orEmpty().filterIsInstance<String>()
        for (name in names) {
            val path = "$folderPath/$name"
            val modified = fileManager.attributesOfItemAtPath(path, null)?.get(NSFileModificationDate) as? NSDate
            if (modified != null && -modified.timeIntervalSinceNow > KEEP_SECONDS) fileManager.removeItemAtPath(path, null)
        }
    }
}
