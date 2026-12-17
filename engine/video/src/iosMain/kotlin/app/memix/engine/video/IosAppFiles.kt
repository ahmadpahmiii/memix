package app.memix.engine.video

import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * The app's files directory on iOS, the base of every `cachedCopyPath` (TECHNICAL_DESIGN, Media references: paths are relative because iOS moves the app
 * container on every update, so the absolute path is looked up on each use and never stored). Application Support is the place for files the app owns and the
 * user doesn't browse; it is included in backups. Choice for owner review (P7-03a); the platform services of P7-08 must write media copies under the same folder.
 */
internal object IosAppFiles {
    /** The file at [relativePath] under the files directory, or null when it isn't there. */
    fun existingFile(relativePath: String): NSURL? {
        val directory = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        val path = "$directory/$relativePath"
        return if (NSFileManager.defaultManager.fileExistsAtPath(path)) NSURL.fileURLWithPath(path) else null
    }
}
