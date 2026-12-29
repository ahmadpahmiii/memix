package app.memix.core.domain.drafts

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.image.importedLookPath
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.media.withMediaCopyPaths
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.project.nowEpochUs
import app.memix.core.model.project.ImportedLook
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.text.takeGraphemes
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * "Open a file" (L-70): the draft in a file that [SendDraftUseCase] made, on this phone or another, as a new draft of its own. Anybody can hand the user such a file, so
 * nothing in it is trusted: its size must be what it says, its files go only into the new draft's folder under plain names, and its project is read as strictly as a saved one.
 */
class OpenDraftFileUseCase(
    private val repository: ProjectRepository,
    private val mediaFiles: MediaFiles,
    private val bundles: FileBundles,
    private val leftoverCleaner: LeftoverMediaCleaner,
    private val clock: Clock,
) {
    suspend operator fun invoke(origin: MediaOrigin, onProgress: (Float) -> Unit): DraftFileOutcome {
        // The launch cleanup deletes folders without a saved draft, which this one is until the end.
        leftoverCleaner.awaitDone()
        val id = Uuid.random().toString()
        var isSaved = false
        try {
            return open(origin, id, onProgress).also { isSaved = it is DraftFileOutcome.Opened }
        } finally {
            withContext(NonCancellable) {
                if (isSaved) mediaFiles.delete(listOf(incoming(id))) else mediaFiles.deleteFolder(MediaPaths.projectFolder(id))
            }
        }
    }

    // shortcut: the file is copied before it is taken apart, so it needs its size twice for a moment; read it straight from the picker if people send videos of gigabytes.
    private suspend fun open(origin: MediaOrigin, id: String, onProgress: (Float) -> Unit): DraftFileOutcome {
        val pickedBytes = mediaFiles.describe(origin)?.sizeBytes ?: 0L
        val neededBytes = 2 * pickedBytes + ImportMediaUseCase.HEADROOM_BYTES
        if (mediaFiles.allocatableBytes() < neededBytes) return DraftFileOutcome.NotEnoughSpace(neededBytes, mediaFiles.allocatableBytes())
        when (mediaFiles.copy(origin, incoming(id)) { copied -> if (pickedBytes > 0) onProgress((copied.toFloat() / pickedBytes).coerceIn(0f, 1f) / 2) }) {
            CopyResult.COPIED -> Unit
            CopyResult.UNREADABLE -> return DraftFileOutcome.NotADraft
            CopyResult.STORAGE_FULL -> return DraftFileOutcome.NotEnoughSpace(neededBytes, mediaFiles.allocatableBytes())
        }

        val bundle = bundles.head(incoming(id)) ?: return DraftFileOutcome.NotADraft
        val head = DraftFileHead.decode(bundle.bytes) ?: return DraftFileOutcome.NotADraft
        // Cut short on its way, or not made by Memix.
        if (mediaFiles.sizeOf(incoming(id)) != head.files.fold(bundle.filesStartAt) { sum, file -> sum + file.sizeBytes }) return DraftFileOutcome.NotADraft
        if (head.schemaVersion > Project.CURRENT_SCHEMA_VERSION) return DraftFileOutcome.NeedsNewerApp
        val project = (repository.read(head.storedProject) as? Outcome.Success)?.value?.takeIf(::isUsable) ?: return DraftFileOutcome.NotADraft

        when (bundles.unpack(incoming(id), bundle, head.files.map { UnpackedFile(placeOf(it, id), it.sizeBytes) }) { onProgress((1 + it) / 2) }) {
            CopyResult.COPIED -> Unit
            CopyResult.UNREADABLE -> return DraftFileOutcome.Failed
            CopyResult.STORAGE_FULL -> return DraftFileOutcome.NotEnoughSpace(neededBytes, mediaFiles.allocatableBytes())
        }
        bringLooks(head, id)
        val now = clock.nowEpochUs()
        // Media without a copy of its own would be played from the address the file gives, which can be anything on this phone or on the web.
        val draft = project.withMediaCopyPaths(withoutCopy = MISSING) { name -> MediaPaths.inFolderOf(id, name.takeIf(DraftFileHead::isSafe) ?: MISSING) }
            .copy(id = id, name = project.name.takeGraphemes(MAX_DRAFT_NAME_CHARACTERS), createdAtEpochUs = now, updatedAtEpochUs = now)
        return when (val saved = repository.saveWithThumbnail(draft, head.files.firstOrNull { it.isThumbnail }?.let { placeOf(it, id) })) {
            is Outcome.Success -> DraftFileOutcome.Opened(id, draft.type)
            is Outcome.Failure ->
                if (saved.error == AppError.StorageFull) DraftFileOutcome.NotEnoughSpace(neededBytes, mediaFiles.allocatableBytes()) else DraftFileOutcome.Failed
        }
    }

    // A look this phone has already stays as it is; one of another size than a look's table is left out, and the clip shows without it.
    private suspend fun bringLooks(head: DraftFileHead, id: String) {
        val looks = head.files.filter { it.lookId != null }
        for (look in looks) {
            val path = importedLookPath(ImportedLook.ID_PREFIX + look.lookId) ?: continue
            if (look.sizeBytes == LOOK_BYTES && mediaFiles.sizeOf(path) == null) mediaFiles.copyFile(placeOf(look, id), path) {}
        }
        if (looks.isNotEmpty()) mediaFiles.delete(looks.map { placeOf(it, id) })
    }

    // Numbers no editor writes would only stop the app when the draft is opened.
    private fun isUsable(project: Project): Boolean {
        val items = project.video?.tracks.orEmpty().flatMap { it.items }
        return (if (project.type == ProjectType.VIDEO) project.video != null else project.photo != null) &&
            project.canvas.widthPx in CANVAS_PX && project.canvas.heightPx in CANVAS_PX &&
            items.size <= MOST_ITEMS && items.all { it.startUs in 0..LONGEST_US && it.durationUs in 1..LONGEST_US }
    }

    private fun incoming(id: String) = MediaPaths.inFolderOf(id, "incoming")

    private fun placeOf(file: DraftFileHead.File, id: String) = MediaPaths.inFolderOf(id, file.name)

    private companion object {
        const val MISSING = "missing"
        const val LOOK_BYTES = 33L * 33 * 33 * 3
        const val LONGEST_US = 24L * 3600 * 1_000_000
        const val MOST_ITEMS = 20_000
        val CANVAS_PX = 16..8192
    }
}

/** How [OpenDraftFileUseCase] ended, when it wasn't cancelled. */
sealed interface DraftFileOutcome {
    data class Opened(val draftId: String, val type: ProjectType) : DraftFileOutcome

    /** Another kind of file, or one that lost a part on its way. */
    data object NotADraft : DraftFileOutcome

    data object NeedsNewerApp : DraftFileOutcome
    data class NotEnoughSpace(val neededBytes: Long, val freeBytes: Long) : DraftFileOutcome
    data object Failed : DraftFileOutcome
}
