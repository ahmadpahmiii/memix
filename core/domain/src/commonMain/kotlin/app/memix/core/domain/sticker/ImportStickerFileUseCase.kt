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
            when (mediaFiles.copy(origin, path) {}) {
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
        val bytes = mediaFiles.read(path)
        if (bytes == null || bytes.size > StickerAnimationCatalog.MAX_FILE_BYTES) return refusedAfterCopy(path, format, if (bytes == null) StickerImportFailure.UNREADABLE else StickerImportFailure.TOO_BIG)
        val facts = StickerFileFacts.read(bytes)
        val failure = when {
            facts == null || facts.format != format -> StickerImportFailure.UNREADABLE
            maxOf(facts.size.widthPx, facts.size.heightPx) > StickerAnimationCatalog.MAX_LONG_SIDE_PX -> StickerImportFailure.TOO_BIG
            facts.frameDelaysUs.size > StickerAnimationCatalog.MAX_FRAMES -> StickerImportFailure.TOO_LONG
            (facts.timeline()?.loopUs ?: 0L) > StickerAnimationCatalog.MAX_LOOP_US -> StickerImportFailure.TOO_LONG
            else -> null
        }
        if (failure != null) return refusedAfterCopy(path, format, failure)
        analytics.log(AnalyticsEvent.StickerImport(success = true, format = format.code, reason = null))
        return StickerImport.Added(path)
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
