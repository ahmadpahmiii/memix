package app.memix.core.domain.sticker

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.StickerAnimationCatalog
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Brings one picked GIF, WebP or PNG into My stickers (spec docs/ux/specs/P4-12-stickers-in-video.md → Add from your files): refuses what is not one of those or is over the
 * limits ([StickerAnimationCatalog]) before copying what it can, copies it into the [StickerStore] under a name that carries its type, reads it once to measure it and keeps it
 * only if it passes. Nothing is uploaded; no file name, path or size reaches [Analytics]. Logs `sticker_import` once, for the outcome that ends the attempt.
 * A cancelled import leaves no file. [onBigFile] is called once, before the copy, when the file is over [StickerAnimationCatalog.ADDING_LINE_OVER_BYTES].
 */
class ImportStickerFileUseCase(
    private val mediaFiles: MediaFiles,
    private val analytics: Analytics,
    private val clock: Clock,
) {
    suspend operator fun invoke(origin: MediaOrigin, onBigFile: () -> Unit = {}): StickerImport {
        val picked = mediaFiles.describe(origin) ?: return refused(StickerImportFailure.UNREADABLE, null)
        // The picker is filtered to the three types, but a phone whose picker lists others can hand over a photo or a video.
        val format = StickerFormat.ofMimeType(picked.mimeType) ?: StickerFormat.ofExtension(picked.extension)
        if (format == null) return refused(StickerImportFailure.UNSUPPORTED, null)
        val sizeBytes = picked.sizeBytes ?: 0L
        if (sizeBytes > StickerAnimationCatalog.MAX_FILE_BYTES) return refused(StickerImportFailure.TOO_BIG, format)
        // A file this big takes a moment to copy and read: the sheet says "Adding…" meanwhile (spec → Wait).
        if (sizeBytes > StickerAnimationCatalog.ADDING_LINE_OVER_BYTES) onBigFile()
        val path = StickerStore.newPath(clock.now().toEpochMilliseconds(), format)
        try {
            // A provider that reported no size is still held to the limit: the copy stops one byte past it (and the file is deleted).
            val copied = try {
                mediaFiles.copy(origin, path) { bytes -> if (bytes > StickerAnimationCatalog.MAX_FILE_BYTES) throw TooBigWhileCopying() }
            } catch (e: TooBigWhileCopying) {
                withContext(NonCancellable) { mediaFiles.delete(listOf(path)) }
                return refused(StickerImportFailure.TOO_BIG, format)
            }
            when (copied) {
                CopyResult.COPIED -> Unit
                CopyResult.UNREADABLE -> return refused(StickerImportFailure.UNREADABLE, format)
                CopyResult.STORAGE_FULL -> return refused(StickerImportFailure.STORAGE, format)
            }
            return judge(path, format)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { mediaFiles.delete(listOf(path)) }
            throw e
        }
    }

    // The copy is measured from its own bytes, so the answer is about the file the app now holds (the size claimed by a provider can be wrong).
    private suspend fun judge(path: String, format: StickerFormat): StickerImport {
        // Checked before the file is read into memory.
        if ((mediaFiles.sizeOf(path) ?: 0L) > StickerAnimationCatalog.MAX_FILE_BYTES) return refusedAfterCopy(path, format, StickerImportFailure.TOO_BIG)
        val bytes = mediaFiles.read(path) ?: return refusedAfterCopy(path, format, StickerImportFailure.UNREADABLE)
        val facts = StickerFileFacts.read(bytes) ?: return refusedAfterCopy(path, format, StickerImportFailure.UNREADABLE)
        val failure = facts.refusal()
        if (failure != null) return refusedAfterCopy(path, format, failure)
        // The name carries the file's real type, not the picker's label: a WebP handed over as image/png is a .webp.
        val storedPath = if (facts.format == format) path else renamedByType(path, facts.format) ?: return refusedAfterCopy(path, format, StickerImportFailure.STORAGE)
        analytics.log(AnalyticsEvent.StickerImport(success = true, format = facts.format.code, reason = null))
        return StickerImport.Added(storedPath)
    }

    private suspend fun renamedByType(path: String, format: StickerFormat): String? {
        val renamed = path.substringBeforeLast('.') + "." + format.extension
        if (mediaFiles.copyFile(path, renamed) {} != CopyResult.COPIED) return null
        mediaFiles.delete(listOf(path))
        return renamed
    }

    private suspend fun refusedAfterCopy(path: String, format: StickerFormat, failure: StickerImportFailure): StickerImport.Failed {
        mediaFiles.delete(listOf(path))
        return refused(failure, format)
    }

    private fun refused(failure: StickerImportFailure, format: StickerFormat?): StickerImport.Failed {
        analytics.log(AnalyticsEvent.StickerImport(success = false, format = format?.code, reason = failure))
        return StickerImport.Failed(failure)
    }
}

/** How [ImportStickerFileUseCase] ended. */
sealed interface StickerImport {
    /** The file is in the store at [storePath] (relative to the files directory), ready to be placed. */
    data class Added(val storePath: String) : StickerImport

    data class Failed(val failure: StickerImportFailure) : StickerImport
}

private class TooBigWhileCopying : CancellationException("The file is over the size limit")

/** Why a file with these facts is more than the editors can play, or null when it is fine. */
fun StickerFileFacts.refusal(): StickerImportFailure? = when {
    maxOf(size.widthPx, size.heightPx) > (if (isAnimated) StickerAnimationCatalog.MAX_ANIMATED_LONG_SIDE_PX else StickerAnimationCatalog.MAX_LONG_SIDE_PX) -> StickerImportFailure.TOO_BIG
    frameDelaysUs.size > StickerAnimationCatalog.MAX_FRAMES -> StickerImportFailure.TOO_LONG
    (timeline()?.loopUs ?: 0L) > StickerAnimationCatalog.MAX_LOOP_US -> StickerImportFailure.TOO_LONG
    else -> null
}
