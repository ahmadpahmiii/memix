package app.memix.feature.drafts

import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.community.ObserveTemplateSharingUseCase
import app.memix.core.domain.hub.HubOpenUseCase
import app.memix.core.domain.drafts.DeleteDraftUseCase
import app.memix.core.domain.drafts.DescribeEditTimeUseCase
import app.memix.core.domain.drafts.DraftFileOutcome
import app.memix.core.domain.drafts.DuplicateDraftUseCase
import app.memix.core.domain.drafts.DuplicateOutcome
import app.memix.core.domain.drafts.OpenDraftFileUseCase
import app.memix.core.domain.drafts.ReadDraftThumbnailUseCase
import app.memix.core.domain.drafts.RenameDraftUseCase
import app.memix.core.domain.drafts.SendDraftUseCase
import app.memix.core.domain.drafts.SendOutcome
import app.memix.core.domain.drafts.UndoableDelete
import app.memix.core.domain.project.ObserveProjectSummariesUseCase
import app.memix.core.domain.template.MadeAnother
import app.memix.core.domain.template.MakeAnotherUseCase
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.ProjectSummary
import app.memix.core.model.project.ProjectType
import app.memix.core.ui.MemixViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import memix.feature.drafts.generated.resources.Res
import memix.feature.drafts.generated.resources.drafts_copy_name
import memix.feature.drafts.generated.resources.drafts_copy_name_n
import memix.feature.drafts.generated.resources.drafts_send
import memix.feature.drafts.generated.resources.drafts_untitled_photo
import memix.feature.drafts.generated.resources.drafts_untitled_video
import org.jetbrains.compose.resources.getString

/**
 * The Drafts tab (spec docs/ux/specs/P1-14-drafts.md): every saved draft, last edited first, with open, rename,
 * duplicate and delete with undo. Lives with the tabs (the app's main destination), so its sheets and toast can cover
 * the bottom navigation and its list is ready when the tab comes back from an editor.
 *
 * Nothing here marks a draft as edited: rename, duplicate and undo go through use cases that keep the edit times, so
 * the order only changes when a draft is edited (PM, 20 Oct 2026). No analytics event fires (spec → Analytics).
 * [decodeDispatcher] decodes thumbnails off the main thread.
 */
class DraftsViewModel(
    private val observeDrafts: ObserveProjectSummariesUseCase,
    private val renameDraft: RenameDraftUseCase,
    private val duplicateDraft: DuplicateDraftUseCase,
    private val makeAnother: MakeAnotherUseCase,
    private val sendDraft: SendDraftUseCase,
    private val openDraftFile: OpenDraftFileUseCase,
    private val deleteDraft: DeleteDraftUseCase,
    private val describeEditTime: DescribeEditTimeUseCase,
    observeTemplateSharing: ObserveTemplateSharingUseCase,
    hubOpen: HubOpenUseCase,
    readThumbnail: ReadDraftThumbnailUseCase,
    decodeDispatcher: CoroutineDispatcher,
) : MemixViewModel<DraftsUiState, DraftsIntent>(
    DraftsUiState(thumbnails = DraftThumbnailImages({ path -> readThumbnail(path) }, decodeDispatcher)),
) {
    private var summaries: List<ProjectSummary> = emptyList()
    private var listJob: Job? = null
    // True once the list has been read, until reading it fails.
    private var listLoaded = false
    private var minuteTick: Job? = null
    private var copyJob: Job? = null
    // The copy that is being made or didn't fit, from the start.
    private var copyAgain: (() -> Unit)? = null
    private val copyFraction = MutableStateFlow(0f)
    private var nextSerial = 0L
    private var lastEditorFailure = -1L
    // The delete that can still be undone; its toast comes back after another toast has gone (spec → Interactions → Delete).
    private var undoableDelete: UndoableDelete? = null
    // The draft opened from this list, as it was, to tell on return whether it was edited (spec → Entry and exit).
    private var openedDraft: OpenedDraft? = null
    private var returningTo: OpenedDraft? = null
    private var returnWatchJob: Job? = null
    // Draft ids seen since the list first loaded, so a brand-new draft prepended at index 0 scrolls into view
    // (including slow imports saved before ON_STOP) without disturbing scroll on normal returns (BUG-007).
    private var knownDraftIds: MutableSet<String>? = null
    private var pendingNewTopId: String? = null
    private var isShown = false

    init {
        viewModelScope.launch { deleteDraft.undoable.collect(::showUndoable) }
        viewModelScope.launch { hubOpen().collect { open -> updateState { it.copy(hubOpen = open) } } }
        viewModelScope.launch { observeTemplateSharing().collect { types -> updateState { it.copy(shareableTypes = types) } } }
    }

    override fun onIntent(intent: DraftsIntent) {
        when (intent) {
            DraftsIntent.Shown -> {
                isShown = true
                onShown()
                startMinuteTick()
            }
            DraftsIntent.ShownOnHome -> {
                readOrRefresh()
                openedDraft = null
                clearReturnWatch()
            }
            DraftsIntent.Hidden -> {
                isShown = false
                stopMinuteTick()
                clearReturnWatch()
            }
            DraftsIntent.TryAgain -> startList()
            is DraftsIntent.Open -> open(intent.draftId)
            DraftsIntent.DraftOpened -> updateState { it.copy(openDraftId = null, openDraftType = null) }
            is DraftsIntent.Rename -> startRename(intent.draftId)
            is DraftsIntent.SaveName -> saveName(intent.typedName)
            DraftsIntent.CloseRename -> closeRename(focusRow = true)
            is DraftsIntent.Duplicate -> duplicate(intent.draftId, opens = false)
            is DraftsIntent.MakeAnother -> duplicate(intent.draftId, opens = true)
            is DraftsIntent.SendAsFile -> sendAsFile(intent.draftId)
            is DraftsIntent.DraftFilePicked -> intent.origin?.let(::openFile)
            DraftsIntent.FilePickerUnavailable -> showFileNotice(DraftFileNotice.NO_PICKER)
            DraftsIntent.CancelCopy -> cancelCopy()
            DraftsIntent.CloseSpaceSheet -> closeSpaceSheet()
            DraftsIntent.FreeUpSpaceUnavailable -> updateState { it.copy(canFreeUpSpace = false) }
            DraftsIntent.AppResumed -> retryCopyAfterSpace()
            is DraftsIntent.Delete -> delete(intent.draftId, intent.undoWindowMillis)
            is DraftsIntent.Undo -> undo(intent.draftId)
            is DraftsIntent.ToastTimedOut -> toastTimedOut(intent.serial)
            is DraftsIntent.FocusDone -> updateState { if (it.focus?.serial == intent.serial) it.copy(focus = null) else it }
            is DraftsIntent.EditorCouldntOpen -> editorCouldntOpen(intent.serial, intent.isTemplate)
        }
    }

    private fun readOrRefresh() = if (listJob == null) startList() else showRows()

    private fun onShown() {
        readOrRefresh()
        val newTopId = pendingNewTopId
        pendingNewTopId = null
        val opened = openedDraft
        if (opened != null) {
            openedDraft = null
            clearReturnWatch()
            // A brand-new draft prepended at index 0 while another draft was open (e.g. Photo Editor -> Make video meme)
            // takes priority over returning focus to the older draft so it isn't hidden above the LazyColumn anchor.
            if (newTopId != null && summaries.firstOrNull()?.id == newTopId) {
                requestFocus(newTopId, scrollToTop = true)
                return
            }
            returningTo = opened
            checkReturn()
            if (returningTo != null) {
                // The editor's last save lands just after its screen has gone, so the edited draft may move up a moment later.
                returnWatchJob = viewModelScope.launch {
                    delay(RETURN_WATCH)
                    returningTo = null
                    returnWatchJob = null
                }
            }
            return
        }
        if (newTopId != null && summaries.firstOrNull()?.id == newTopId) requestFocus(newTopId, scrollToTop = true)
    }

    private fun clearReturnWatch() {
        returnWatchJob?.cancel()
        returnWatchJob = null
        returningTo = null
    }

    // The list is read from the first time Home or the tab shows, off the main thread, so neither waits for it.
    private fun startList() {
        listJob?.cancel()
        listLoaded = false
        updateState { it.copy(list = DraftsList.Loading) }
        listJob = viewModelScope.launch {
            observeDrafts()
                .catch { _ ->
                    listLoaded = false
                    updateState { it.copy(list = DraftsList.LoadFailed) }
                }
                .collect { drafts ->
                    summaries = drafts
                    listLoaded = true
                    showRows()
                    checkReturn()
                    trackNewTop(drafts)
                }
        }
    }

    private fun showRows() {
        if (!listLoaded) return
        val nowUs = describeEditTime.nowEpochUs()
        val rows = summaries.map { draft ->
            DraftRowUi(
                id = draft.id,
                name = draft.name,
                type = draft.type,
                edited = if (draft.needsNewerApp) null else describeEditTime(draft.updatedAtEpochUs, nowUs),
                needsNewerApp = draft.needsNewerApp,
                thumbnailPath = draft.thumbnailPath,
            )
        }
        updateState { it.copy(list = DraftsList.Loaded(rows.toImmutableList())) }
    }

    // One tick for every row (spec → Interactions: relative times update on return and once a minute).
    private fun startMinuteTick() {
        minuteTick?.cancel()
        minuteTick = viewModelScope.launch {
            while (isActive) {
                delay(1.minutes)
                showRows()
            }
        }
    }

    private fun stopMinuteTick() {
        minuteTick?.cancel()
        minuteTick = null
    }

    private fun open(draftId: String) {
        val draft = summaries.firstOrNull { it.id == draftId } ?: return
        if (draft.needsNewerApp) return showToast(DraftsToast.CantOpen(newSerial()))
        clearReturnWatch()
        openedDraft = OpenedDraft(draft.id, draft.updatedAtEpochUs)
        updateState { it.copy(openDraftId = draftId, openDraftType = draft.type) }
    }

    // Edited in the editor: it's first now, so the list goes to the top; otherwise focus just returns to its row.
    private fun checkReturn() {
        val returning = returningTo ?: return
        val draft = summaries.firstOrNull { it.id == returning.draftId }
        if (draft == null) {
            // The editor deleted it (no clips left) or couldn't open it.
            clearReturnWatch()
            return
        }
        if (draft.updatedAtEpochUs != returning.updatedAtEpochUs) {
            clearReturnWatch()
            requestFocus(draft.id, scrollToTop = true)
        } else if (!returning.focused) {
            returningTo = returning.copy(focused = true)
            requestFocus(draft.id, scrollToTop = false)
        }
    }

    // A brand-new draft prepended at index 0 (e.g. started via Create (+) from Drafts, Photo Editor -> Make video meme,
    // or a slow save landing after return) scrolls to top so it isn't hidden above the LazyColumn anchor (BUG-007).
    private fun trackNewTop(drafts: List<ProjectSummary>) {
        val seen = knownDraftIds
        if (seen == null) {
            knownDraftIds = drafts.mapTo(HashSet()) { it.id }
            return
        }
        val topId = drafts.firstOrNull()?.id
        val isNewTop = topId != null && topId !in seen
        drafts.forEach { seen += it.id }
        if (isNewTop) {
            if (isShown) {
                clearReturnWatch()
                requestFocus(topId, scrollToTop = true)
            } else {
                pendingNewTopId = topId
            }
        }
    }

    private fun startRename(draftId: String) {
        val draft = summaries.firstOrNull { it.id == draftId } ?: return
        if (draft.needsNewerApp) return showToast(DraftsToast.CantOpen(newSerial()))
        updateState { it.copy(renaming = RenameUi(draft.id, draft.name, draft.type, newSerial())) }
    }

    private fun saveName(typedName: String) {
        val renaming = state.value.renaming ?: return
        closeRename(focusRow = true)
        viewModelScope.launch {
            when (val renamed = renameDraft(renaming.draftId, typedName)) {
                is Outcome.Success -> Unit
                // Saved by a newer app, or damaged: it can't be read, so it can't be renamed either.
                is Outcome.Failure -> showToast(
                    if (renamed.error == AppError.ProjectUnreadable) DraftsToast.CantOpen(newSerial()) else DraftsToast.RenameFailed(newSerial()),
                )
            }
        }
    }

    private fun closeRename(focusRow: Boolean) {
        val renaming = state.value.renaming ?: return
        updateState { it.copy(renaming = null) }
        if (focusRow) requestFocus(renaming.draftId, scrollToTop = false)
    }

    private fun duplicate(draftId: String, opens: Boolean) {
        val draft = summaries.firstOrNull { it.id == draftId } ?: return
        if (draft.needsNewerApp) return showToast(DraftsToast.CantOpen(newSerial()))
        copy(CopyJob.DUPLICATE, again = { duplicate(draftId, opens) }) { onProgress ->
            if (opens) {
                when (val made = makeAnother(draftId, onProgress)) {
                    is MadeAnother.Opened -> openCopy(made.project.projectId, made.project.type)
                    is MadeAnother.Failed -> showDuplicateOutcome(made.reason)
                }
            } else {
                showDuplicateOutcome(duplicateDraft(draftId, ::copySuffix, onProgress))
            }
        }
    }

    // The whole draft in one file, handed to the phone's share sheet (L-70).
    private fun sendAsFile(draftId: String) {
        val draft = summaries.firstOrNull { it.id == draftId } ?: return
        if (draft.needsNewerApp) return showToast(DraftsToast.CantOpen(newSerial()))
        copy(CopyJob.SEND, again = { sendAsFile(draftId) }) { onProgress ->
            val untitled = getString(if (draft.type == ProjectType.PHOTO) Res.string.drafts_untitled_photo else Res.string.drafts_untitled_video)
            when (val sent = sendDraft(draftId, untitled, getString(Res.string.drafts_send), onProgress)) {
                SendOutcome.Sent -> closeCopySheet()
                is SendOutcome.NotEnoughSpace -> showNotEnoughSpace(sent.neededBytes, sent.freeBytes)
                is SendOutcome.Failed -> {
                    closeCopySheet()
                    if (sent.error == AppError.ProjectUnreadable) showToast(DraftsToast.CantOpen(newSerial())) else showFileNotice(DraftFileNotice.NOT_SENT)
                }
            }
        }
    }

    private fun openFile(origin: MediaOrigin): Unit = copy(CopyJob.OPEN, again = { openFile(origin) }) { onProgress ->
        when (val opened = openDraftFile(origin, onProgress)) {
            is DraftFileOutcome.Opened -> openCopy(opened.draftId, opened.type)
            is DraftFileOutcome.NotEnoughSpace -> showNotEnoughSpace(opened.neededBytes, opened.freeBytes)
            DraftFileOutcome.NotADraft -> showFileNotice(DraftFileNotice.NOT_A_DRAFT)
            DraftFileOutcome.NeedsNewerApp -> showFileNotice(DraftFileNotice.NEEDS_NEWER_APP)
            DraftFileOutcome.Failed -> showFileNotice(DraftFileNotice.NOT_OPENED)
        }
    }

    private fun showFileNotice(notice: DraftFileNotice) {
        closeCopySheet()
        showToast(DraftsToast.DraftFile(notice, newSerial()))
    }

    // One copy at a time, with its sheet; [again] starts it over once there is room.
    private fun copy(job: CopyJob, again: () -> Unit, work: suspend (onProgress: (Float) -> Unit) -> Unit) {
        if (copyJob?.isActive == true) return
        copyAgain = again
        copyFraction.value = 0f
        val sheetAlreadyUp = state.value.copySheet != null
        copyJob = viewModelScope.launch {
            // A quick duplicate (links, small files) finishes before the sheet would show (spec → States).
            val sheetTimer = launch {
                if (!sheetAlreadyUp) delay(SHEET_DELAY)
                updateState { it.copy(copySheet = CopySheetUi.Copying(job, CopyProgress(copyFraction.asStateFlow()))) }
            }
            try {
                work { fraction -> copyFraction.value = fraction }
            } finally {
                sheetTimer.cancel()
            }
        }
    }

    private fun openCopy(draftId: String, type: ProjectType) {
        copyAgain = null
        clearReturnWatch()
        updateState { it.copy(copySheet = null, openDraftId = draftId, openDraftType = type) }
    }

    private suspend fun copySuffix(name: String, number: Int): String =
        if (number == 1) getString(Res.string.drafts_copy_name, name) else getString(Res.string.drafts_copy_name_n, name, number)

    private fun showDuplicateOutcome(outcome: DuplicateOutcome) {
        when (outcome) {
            is DuplicateOutcome.Duplicated -> {
                closeCopySheet()
                showToast(DraftsToast.Duplicated(newSerial()))
            }
            is DuplicateOutcome.NotEnoughSpace -> showNotEnoughSpace(outcome.neededBytes, outcome.freeBytes)
            is DuplicateOutcome.Failed -> {
                closeCopySheet()
                showToast(
                    if (outcome.error == AppError.ProjectUnreadable) DraftsToast.CantOpen(newSerial()) else DraftsToast.DuplicateFailed(newSerial()),
                )
            }
        }
    }

    // Cancel deletes the partial copy (the use case cleans up on cancellation).
    private fun cancelCopy() {
        copyJob?.cancel()
        copyJob = null
        closeCopySheet()
    }

    private fun showNotEnoughSpace(neededBytes: Long, freeBytes: Long) = updateState { it.copy(copySheet = CopySheetUi.NotEnoughSpace(neededBytes, freeBytes)) }

    private fun closeCopySheet() {
        copyAgain = null
        updateState { it.copy(copySheet = null) }
    }

    private fun closeSpaceSheet() {
        if (state.value.copySheet is CopySheetUi.NotEnoughSpace) closeCopySheet()
    }

    // Back from the storage screen: try the whole copy again; it checks the space first.
    private fun retryCopyAfterSpace() {
        if (state.value.copySheet is CopySheetUi.NotEnoughSpace) copyAgain?.invoke()
    }

    private fun delete(draftId: String, undoWindowMillis: Long) {
        val rows = summaries
        val index = rows.indexOfFirst { it.id == draftId }
        if (index < 0) return
        // Focus goes to the next row, or the previous one at the end (spec → Accessibility).
        val nextFocus = rows.getOrNull(index + 1)?.id ?: rows.getOrNull(index - 1)?.id
        viewModelScope.launch {
            when (val deleted = deleteDraft(draftId, undoWindowMillis.milliseconds)) {
                is Outcome.Success -> if (nextFocus != null) requestFocus(nextFocus, scrollToTop = false)
                // The row stays. NotFound means it was already gone, which needs no message.
                is Outcome.Failure -> if (deleted.error != AppError.NotFound) showToast(DraftsToast.DeleteFailed(newSerial()))
            }
        }
    }

    private fun undo(draftId: String) {
        viewModelScope.launch {
            if (deleteDraft.undo(draftId) is Outcome.Success) requestFocus(draftId, scrollToTop = false)
        }
    }

    // The toast follows the delete that can still be undone; when its window ends it goes.
    private fun showUndoable(undoable: UndoableDelete?) {
        undoableDelete = undoable
        if (undoable != null) return showToast(DraftsToast.Deleted(undoable.draftId, newSerial()))
        updateState { if (it.toast is DraftsToast.Deleted) it.copy(toast = null) else it }
    }

    private fun editorCouldntOpen(serial: Long, isTemplate: Boolean) {
        if (serial == lastEditorFailure) return
        lastEditorFailure = serial
        showToast(if (isTemplate) DraftsToast.TemplateCantOpen(newSerial()) else DraftsToast.CantOpen(newSerial()))
    }

    // Another toast may have replaced the Undo while the delete can still be undone: when it goes, the Undo returns.
    private fun toastTimedOut(serial: Long) {
        if (state.value.toast?.serial != serial) return
        val undoAgain = undoableDelete?.let { DraftsToast.Deleted(it.draftId, newSerial()) }
        updateState { if (it.toast?.serial == serial) it.copy(toast = undoAgain) else it }
    }

    // Toasts never stack: a new one replaces the one shown.
    private fun showToast(toast: DraftsToast) = updateState { it.copy(toast = toast) }

    private fun requestFocus(draftId: String, scrollToTop: Boolean) =
        updateState { it.copy(focus = FocusRequestUi(draftId, scrollToTop, newSerial())) }

    private fun newSerial(): Long = ++nextSerial

    private data class OpenedDraft(val draftId: String, val updatedAtEpochUs: Long, val focused: Boolean = false)

    private companion object {
        val SHEET_DELAY = 300.milliseconds
        val RETURN_WATCH = 2_000.milliseconds
    }
}
