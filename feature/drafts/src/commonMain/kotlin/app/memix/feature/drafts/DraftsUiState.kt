package app.memix.feature.drafts

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import app.memix.core.domain.drafts.EditedTime
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.ProjectType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.StateFlow

/** What the Drafts tab, its sheets and its toast show (spec docs/ux/specs/P1-14-drafts.md → States). */
@Immutable
data class DraftsUiState(
    /** The rows' pictures, decoded once and kept in memory; compared by identity. */
    val thumbnails: DraftThumbnailImages,
    val list: DraftsList = DraftsList.Loading,
    /** The rename sheet, while it's open. */
    val renaming: RenameUi? = null,
    /** The copying or "Not enough space" sheet of a duplicate or a draft file, while it's up. */
    val copySheet: CopySheetUi? = null,
    val toast: DraftsToast? = null,
    /** Focus to move to a row (after Rename, Delete, Undo or coming back from the editor); a new serial each time. */
    val focus: FocusRequestUi? = null,
    /** A draft to open in its editor; the screen navigates, then sends [DraftsIntent.DraftOpened]. */
    val openDraftId: String? = null,
    /** The kind of [openDraftId]'s project, which decides the editor (video or photo). */
    val openDraftType: ProjectType? = null,
    /** The kinds of drafts that can be shared as templates now (L-27); empty hides the menu row. */
    val shareableTypes: Set<ProjectType> = emptySet(),
    /** A photo is posted to the meme hub (L-73), not shared as a template. */
    val hubOpen: Boolean = false,
    /** False once the phone's storage screen failed to open, so Free up space hides. */
    val canFreeUpSpace: Boolean = true,
    /** Reset only the horizontal Home strip when a brand-new draft takes the first place. */
    val homeDraftGeneration: Long = 0L,
) {
    /** A sheet is up, so the tabs and the navigation behind it are hidden from screen readers and the keyboard. */
    val sheetUp: Boolean get() = renaming != null || copySheet != null
}

@Immutable
sealed interface DraftsList {
    /** Reading the database: only the title shows (no spinner, spec → States). */
    data object Loading : DraftsList

    /** The database can't be read: a message and Try again. */
    data object LoadFailed : DraftsList

    /** Newest edit first; empty shows the empty state. */
    data class Loaded(val rows: ImmutableList<DraftRowUi>) : DraftsList
}

/** One draft row. [name] is empty for an unnamed draft, which shows a stand-in in the user's language. */
@Immutable
data class DraftRowUi(
    val id: String,
    val name: String,
    val type: ProjectType,
    /** Null for a draft saved by a newer Memix ([needsNewerApp]): its meta line says so instead. */
    val edited: EditedTime?,
    val needsNewerApp: Boolean,
    /** Relative to the app's files directory; null shows the placeholder. */
    val thumbnailPath: String?,
)

/** The rename sheet for [draftId], prefilled with [name] (empty for an unnamed draft: its stand-in is the hint). New [serial] per opening. */
@Immutable
data class RenameUi(val draftId: String, val name: String, val type: ProjectType, val serial: Long)

@Immutable
sealed interface CopySheetUi {
    /** Copying the draft's media (shown only once copying takes more than 300 ms); [progress] goes from 0 to 1. */
    data class Copying(val job: CopyJob, val progress: CopyProgress) : CopySheetUi

    /** Sizes include the headroom. */
    data class NotEnoughSpace(val neededBytes: Long, val freeBytes: Long) : CopySheetUi
}

/** What the copying is for: a second draft, a file to send (L-70), or the draft in such a file. */
enum class CopyJob { DUPLICATE, SEND, OPEN }

/** The copy's progress, read only by the sheet's bar, so a new value doesn't recompose the list. */
@Stable
class CopyProgress(val fraction: StateFlow<Float>)

@Immutable
sealed interface DraftsToast {
    val serial: Long

    /** "Draft deleted." with Undo, for as long as the delete can be undone. */
    data class Deleted(val draftId: String, override val serial: Long) : DraftsToast

    data class Duplicated(override val serial: Long) : DraftsToast

    /** "This draft can't be opened. Update Memix, or delete it." */
    data class CantOpen(override val serial: Long) : DraftsToast

    /** "Couldn't open this template. Try again." (D2 / EXP-07). */
    data class TemplateCantOpen(override val serial: Long) : DraftsToast

    /** "Couldn't rename this draft. Try again." (a write failed; nothing changed). */
    data class RenameFailed(override val serial: Long) : DraftsToast

    /** "Couldn't duplicate this draft. Try again." (a write failed; the half-made copy is cleaned up). */
    data class DuplicateFailed(override val serial: Long) : DraftsToast

    /** "Couldn't delete this draft. Try again." (the row stays). */
    data class DeleteFailed(override val serial: Long) : DraftsToast

    /** What came of a draft file (L-70). */
    data class DraftFile(val notice: DraftFileNotice, override val serial: Long) : DraftsToast
}

enum class DraftFileNotice {
    /** The file to send couldn't be made, or nothing on the phone takes it. */
    NOT_SENT,

    /** The picked file is no draft, or a part of it is missing. */
    NOT_A_DRAFT,
    NEEDS_NEWER_APP,
    NOT_OPENED,

    /** The phone has no app that can pick files. */
    NO_PICKER,
}

/** Focus [draftId]'s row, scrolling to the top first when [scrollToTop] (the draft just edited is now first). */
@Immutable
data class FocusRequestUi(val draftId: String, val scrollToTop: Boolean, val serial: Long)

sealed interface DraftsIntent {
    /** The tab is on screen (and on every return to the foreground): the list loads and the edit times refresh. */
    data object Shown : DraftsIntent

    /** Home shows its row of drafts (L-74): pictures without times or focus to move. */
    data object ShownOnHome : DraftsIntent

    /** The tab left the screen or the app went to the background: the minute tick stops. */
    data object Hidden : DraftsIntent

    data object TryAgain : DraftsIntent
    data class Open(val draftId: String) : DraftsIntent
    data object DraftOpened : DraftsIntent

    data class Rename(val draftId: String) : DraftsIntent
    data class SaveName(val typedName: String) : DraftsIntent
    data object CloseRename : DraftsIntent

    data class Duplicate(val draftId: String) : DraftsIntent

    /** Make another like this (L-26): a copy that opens in the editor with its words and pictures to change. */
    data class MakeAnother(val draftId: String) : DraftsIntent

    /** "Send as a file" (L-70). */
    data class SendAsFile(val draftId: String) : DraftsIntent

    /** The file picked for "Open a file" (L-70); null when nothing was picked. */
    data class DraftFilePicked(val origin: MediaOrigin?) : DraftsIntent
    data object FilePickerUnavailable : DraftsIntent
    data object CancelCopy : DraftsIntent
    data object CloseSpaceSheet : DraftsIntent
    data object FreeUpSpaceUnavailable : DraftsIntent

    /** The app is in the foreground again, maybe after the user freed space: a copy that didn't fit tries again. */
    data object AppResumed : DraftsIntent

    /** [undoWindowMillis]: 8 s, or longer when the user's "Time to take action" setting asks for it. */
    data class Delete(val draftId: String, val undoWindowMillis: Long) : DraftsIntent
    data class Undo(val draftId: String) : DraftsIntent

    data class ToastTimedOut(val serial: Long) : DraftsIntent
    data class FocusDone(val serial: Long) : DraftsIntent

    /** The editor or template starter couldn't open a draft/template; [serial] says which time. */
    data class EditorCouldntOpen(val serial: Long, val isTemplate: Boolean = false) : DraftsIntent
}
