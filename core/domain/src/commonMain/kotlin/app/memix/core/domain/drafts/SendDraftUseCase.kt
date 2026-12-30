package app.memix.core.domain.drafts

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.image.importedLookPath
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.media.mediaCopyPaths
import app.memix.core.domain.media.withMediaCopyPaths
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.Sharer
import app.memix.core.model.project.ImportedLook
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.text.takeGraphemes
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * "Send as a file" (L-70, docs/ux/specs/L-70-draft-file.md): a draft with everything it uses in one `.memix` file, handed to the phone's share sheet. The user keeps it wherever
 * they like, Drive for one, or sends it to another phone, and [OpenDraftFileUseCase] opens it. Memix uploads nothing.
 *
 * The file waits in [OUTBOX], where the next one, or the next start's [LeftoverMediaCleaner], deletes it.
 */
class SendDraftUseCase(
    private val repository: ProjectRepository,
    private val mediaFiles: MediaFiles,
    private val bundles: FileBundles,
    private val places: AppFilePlaces,
    private val sharer: Sharer,
    private val leftoverCleaner: LeftoverMediaCleaner,
) {
    /** [untitled] names the file of a draft that has no name. */
    suspend operator fun invoke(draftId: String, untitled: String, shareSheetTitle: String, onProgress: (Float) -> Unit): SendOutcome {
        leftoverCleaner.awaitDone()
        val draft = when (val loaded = repository.get(draftId)) {
            is Outcome.Failure -> return SendOutcome.Failed(loaded.error)
            is Outcome.Success -> loaded.value
        }
        val names = HashMap<String, String>()
        draft.mediaCopyPaths().forEach { names[it] = freeName(it.substringAfterLast('/'), names.values) }
        val thumbnail = (repository.thumbnailPath(draftId) as? Outcome.Success)?.value
        if (thumbnail != null) names[thumbnail] = freeName(DraftFileHead.THUMBNAIL_PREFIX + thumbnail.substringAfterLast('/').removePrefix(DraftFileHead.THUMBNAIL_PREFIX), names.values)
        val stored = repository.stored(draft.withMediaCopyPaths(rewriteOrigin = ::withoutAddress) { names.getValue(it) })
        // A look the user imported is no part of the draft: its table comes along, whatever clip or picture names it.
        LOOK_ID.findAll(stored).map { it.value }.distinct().forEach { id ->
            importedLookPath(id)?.let { names[it] = DraftFileHead.LOOK_PREFIX + id.removePrefix(ImportedLook.ID_PREFIX) + DraftFileHead.LOOK_SUFFIX }
        }
        // A file that is gone is left out: its clip says so on the other phone too.
        val files = names.mapNotNull { (path, name) -> mediaFiles.sizeOf(path)?.let { path to DraftFileHead.File(name, it) } }
        val head = DraftFileHead(draft.schemaVersion, files.map { it.second }, stored).encode()

        mediaFiles.deleteFolder(OUTBOX)
        val neededBytes = head.size + files.sumOf { it.second.sizeBytes } + ImportMediaUseCase.HEADROOM_BYTES
        if (mediaFiles.allocatableBytes() < neededBytes || !mediaFiles.reserveBytes(neededBytes)) return SendOutcome.NotEnoughSpace(neededBytes, mediaFiles.allocatableBytes())
        val path = "$OUTBOX/${fileName(draft.name.ifBlank { untitled })}"
        val packed = try {
            bundles.pack(head, files.map { it.first }, path, onProgress)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { mediaFiles.deleteFolder(OUTBOX) }
            throw e
        }
        return when (packed) {
            CopyResult.STORAGE_FULL -> SendOutcome.NotEnoughSpace(neededBytes, mediaFiles.allocatableBytes())
            CopyResult.UNREADABLE -> SendOutcome.Failed(AppError.NotFound)
            CopyResult.COPIED ->
                if (sharer.open(ShareTarget.MORE, SharedFile(places.forOthers(path), MIME_TYPE), shareSheetTitle)) SendOutcome.Sent else SendOutcome.Failed(AppError.NotFound)
        }
    }

    // An address in this phone's gallery means nothing on another one, and it can hold the name of a file or a folder.
    private fun withoutAddress(origin: MediaOrigin): MediaOrigin = when (origin) {
        is MediaOrigin.GalleryUri -> MediaOrigin.GalleryUri("")
        is MediaOrigin.PhotoAsset -> MediaOrigin.PhotoAsset("")
        is MediaOrigin.CatalogItem, is MediaOrigin.MySound, MediaOrigin.Recording -> origin
    }

    private fun freeName(name: String, taken: Collection<String>): String {
        val safe = name.map { if (it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '.' || it == '-') it else '_' }.joinToString("").takeLast(MAX_NAME).trimStart('.')
            .ifEmpty { "file" }
        return generateSequence(0) { it + 1 }.map { if (it == 0) safe else "$it-$safe" }.first { it !in taken }
    }

    private fun fileName(draftName: String): String =
        draftName.map { if (it in NOT_IN_FILE_NAMES || it < ' ') ' ' else it }.joinToString("").trim(' ', '.').takeGraphemes(MAX_DRAFT_NAME_CHARACTERS).ifEmpty { "Memix" } + EXTENSION

    companion object {
        /** No draft has this id, so the cleaner takes what is in it for the media of a draft that was never saved. */
        private const val OUTBOX = "${MediaPaths.ROOT}/outbox"
        private const val EXTENSION = ".memix"
        private const val MIME_TYPE = "application/octet-stream"
        private const val MAX_NAME = 140
        private const val NOT_IN_FILE_NAMES = "/\\:*?\"<>|"
        private val LOOK_ID = Regex("${ImportedLook.ID_PREFIX}[A-Za-z0-9-]+")
    }
}

/** How [SendDraftUseCase] ended, when it wasn't cancelled. */
sealed interface SendOutcome {
    /** The phone's share sheet is up. */
    data object Sent : SendOutcome

    data class NotEnoughSpace(val neededBytes: Long, val freeBytes: Long) : SendOutcome
    data class Failed(val error: AppError) : SendOutcome
}
