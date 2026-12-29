package app.memix.engine.video.copies

import app.memix.core.domain.Logger
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.engine.video.IosAppFiles
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.days
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLContentModificationDateKey
import platform.Foundation.NSURLIsRegularFileKey
import platform.Foundation.timeIntervalSinceNow

/** How a prepared copy stands for the export or the preview that asked (P4-10, L-59). */
internal sealed interface CopyOutcome {
    /** The copy is on disk: [piece] is what the plan swaps the clip for. */
    data class Ready(val piece: PreparedPiece) : CopyOutcome

    /** The file has pictures enough for the slow clip as it is, so no copy is made (L-59). */
    data object NotNeeded : CopyOutcome

    /** Making it failed; [noSpace] is true when the phone is full and [tooLong] when the clip is past the limit. */
    data class Failed(val noSpace: Boolean, val tooLong: Boolean) : CopyOutcome
}

/**
 * The prepared copies of the app on iOS (reversed P4-10, smooth L-59): finished copies in `Application Support/reversed/` with stable names (so a copy made for the preview serves the
 * export), made one at a time by [IosCopyMaker] (each holds a reader, a writer and the GPU). A copy lives a week after its last use. The folder is the
 * app's files directory's, so a copy is a [MediaRef] with a relative path like any media file, and it is left out of backups.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPreparedCopies(private val logger: Logger) {
    private val maker = IosCopyMaker()
    private val oneAtATime = Mutex()
    private var tidied = false

    /** The copy of [key] if it is already made; never starts one. */
    fun readyCopy(key: CopyKey): PreparedPiece? {
        val name = nameOf(key) ?: return null
        if (IosAppFiles.existingFile("$FOLDER/$name") == null) return null
        IosAppFiles.touch("$FOLDER/$name")
        return pieceOf(key, name)
    }

    /** Makes the copy of [key] (the one at a time that is allowed) and returns it; [onProgress] gets 0 to 1. Cancelling leaves nothing behind. */
    suspend fun make(key: CopyKey, onProgress: (Float) -> Unit): CopyOutcome = oneAtATime.withLock {
        readyCopy(key)?.let { return CopyOutcome.Ready(it) }
        val name = nameOf(key) ?: return CopyOutcome.Failed(noSpace = false, tooLong = false)
        val source = key.source.cachedCopyPath?.let { IosAppFiles.existingFile(it) } ?: return CopyOutcome.Failed(noSpace = false, tooLong = false)
        val target = IosAppFiles.newFile("$FOLDER/$name", excludeFromBackup = true) ?: return CopyOutcome.Failed(noSpace = false, tooLong = false)
        tidyOnce()
        try {
            if (maker.hasPicturesEnough(key, source)) return CopyOutcome.NotNeeded
            maker.make(key, source, target, onProgress)
            CopyOutcome.Ready(pieceOf(key, name))
        } catch (e: CancellationException) {
            throw e
        } catch (e: CopyException) {
            logger.debug(TAG, "No prepared copy: ${e.message}")
            CopyOutcome.Failed(e.noSpace, e.tooLong)
        } catch (e: Exception) {
            logger.error(TAG, "A prepared copy failed", e)
            CopyOutcome.Failed(noSpace = false, tooLong = false)
        }
    }

    private fun pieceOf(key: CopyKey, name: String): PreparedPiece {
        val copy = MediaRef(
            origin = MediaOrigin.CatalogItem("reversed/$name"),
            kind = MediaKind.VIDEO,
            cachedCopyPath = "$FOLDER/$name",
            durationUs = key.spanUs,
            pixelSize = key.source.pixelSize,
            hasAudio = key.source.hasAudio,
        )
        return if (key.reversed) PreparedPiece.Backward(copy, key.endUs, gridFromUs = key.startUs, smooth = key.smooth != null) else PreparedPiece.Forward(copy, key.startUs)
    }

    // A name that stays the same for the same file, range and kind, so the preview's copy serves the export. The 64-bit FNV-1a of the path keeps names short and
    // makes a collision of two media files with the same range practically impossible.
    private fun nameOf(key: CopyKey): String? {
        val path = key.source.cachedCopyPath ?: return null
        var hash = FNV_OFFSET
        for (character in path) hash = (hash xor character.code.toLong()) * FNV_PRIME
        return "${hash.toULong().toString(HEX)}-${key.startUs}-${key.endUs}${if (key.tag.isEmpty()) "" else "-${key.tag}"}.mp4"
    }

    // Once per run, before the first copy: leftovers of a copy that was cut short, and copies not used for a week.
    private fun tidyOnce() {
        if (tidied) return
        tidied = true
        val folder = IosAppFiles.folder(FOLDER) ?: return
        val files = NSFileManager.defaultManager
        val entries = files.contentsOfDirectoryAtURL(folder, listOf(NSURLContentModificationDateKey, NSURLIsRegularFileKey), 0u, null).orEmpty()
        for (entry in entries.filterIsInstance<NSURL>()) {
            val name = entry.lastPathComponent.orEmpty()
            val modified = entry.resourceValuesForKeys(listOf(NSURLContentModificationDateKey), null)?.get(NSURLContentModificationDateKey) as? NSDate
            val unfinished = name.endsWith(".part.mp4") || name.endsWith(".intra.mp4")
            val stale = modified != null && -modified.timeIntervalSinceNow > KEEP_FOR.inWholeSeconds
            if (unfinished || stale) files.removeItemAtURL(entry, null)
        }
    }

    private companion object {
        const val TAG = "IosPreparedCopies"
        const val FOLDER = "reversed"
        const val FNV_OFFSET = -3750763034362895579L
        const val FNV_PRIME = 1099511628211L
        const val HEX = 16
        val KEEP_FOR = 7.days
    }
}
