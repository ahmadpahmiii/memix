package app.memix.core.domain.project

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.EditorTool
import app.memix.core.domain.ProjectSource
import app.memix.core.model.project.Project
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * One editor's working copy of a project, shared by the video and photo editors. It applies edits, keeps
 * [ProjectHistory.MAX_UNDO_STEPS] steps of undo and redo in memory, and saves every change by itself:
 * 500 ms after the last one, and at once on [saveNow] and [close].
 *
 * Start one with [StartEditSessionUseCase]. The editor's ViewModel copies [state] into its own UiState and
 * registers the session with `addCloseable`, so closing the editor saves the newest change. Call [commit],
 * [undo] and [redo] from the main thread; they only swap references, and saving happens off it.
 *
 * If the process dies, only the changes of the last 500 ms (and a write still in progress) are lost; the
 * saved draft is never half-written. The undo history isn't saved.
 *
 * A project that only exists in memory ([newSource] set: a blank photo canvas) isn't saved until a committed step leaves
 * something in it, and that step logs `project_create` with [newSource] (spec P2-01 → Blank canvas).
 */
class ProjectEditSession internal constructor(
    initial: Project,
    saveProject: SaveProjectUseCase,
    deleteProject: DeleteProjectUseCase,
    private val analytics: Analytics,
    saveScope: CoroutineScope,
    private var newSource: ProjectSource? = null,
) : AutoCloseable {
    private val mutableState = MutableStateFlow(ProjectEditState(ProjectHistory(initial), saveFailure = null))
    val state: StateFlow<ProjectEditState> = mutableState.asStateFlow()

    private val autoSaver = ProjectAutoSaver(
        saveProject, deleteProject, saveScope,
        waitsForFirstContent = newSource != null,
        onSaveFailureChanged = ::showSaveFailure,
    )

    /**
     * Applies one user action as one undo step. [edit] gets the current project and returns the edited copy,
     * built with new lists, never by changing the one it got. A result equal to the current project adds no
     * step. If [edit] throws, nothing changes.
     *
     * [tool] names the step: the editor turns it into words for "Undo: Split" through [ProjectEditState.undoTool]
     * and [ProjectEditState.redoTool]. A recorded step logs `tool_use` for [tool] once, unless [tool] has no event
     * value (its own event counts it); an edit that changes nothing logs nothing (PRD analytics, PM 8 Oct 2026).
     * Returns whether a step was recorded. [font] goes with `tool_use` for the caption tools that name one
     * (`add_text`, `text_font`), [value] for the canvas tools (`canvas_ratio`, `canvas_fit`, `canvas_background`) and `add_sticker` (`mine`, `pack`, `file`), [packId] for a pack sticker, [filter] for `filter`. [loggedAs] are the events logged for the one step (default: [tool] alone); [tool] names the step in the undo history.
     *
     * A drag, trim or pinch is one step: keep its in-between positions in UI state and commit once, when the
     * finger lifts (mobile-performance skill), so 60 frames of dragging are one undo, not 60.
     */
    fun commit(tool: EditorTool, font: String? = null, value: String? = null, filter: String? = null, packId: String? = null, loggedAs: List<EditorTool> = listOf(tool), edit: (Project) -> Project): Boolean {
        lastRefusal = null
        lastTransitionSettling = TransitionSettling.NOTHING
        val recorded = changeHistory { history ->
            val before = history.current
            // A length or order change can leave a transition too long for its clips: it is shortened in the same step (spec P4-08 → What fits).
            val edited = edit(before)
            val (after, settling) = edited.settleTransitions()
            lastTransitionSettling = settling
            // A fourth overlapping effect or a fourth Flash within a second is never a step, whoever made the edit (spec P4-06 → Stacking, Photosensitivity).
            // Judged on the edit itself, before the settling: shortening a transition to fit never makes the rule refuse the trim that caused it.
            val refusal = effectRefusal(before, edited)
            lastRefusal = refusal
            history.record(tool, if (refusal == null) after else before)
        }
        if (recorded) {
            logProjectCreateOnFirstContent()
            // One step can log several events (a crop screen's Done: one per part it changed).
            loggedAs.forEach { logToolUse(it, font, value, filter, packId) }
        }
        return recorded
    }

    /**
     * Folds [edit] into the step that made [expected] (the project the caller got from its last [commit] or [amendLastStep]), so a run of small edits stays one undo step.
     * Returns false and changes nothing when the project is no longer [expected] (something else was edited, undone or redone since): the caller then starts a new step
     * with [commit]. An edit the effect rules refuse changes nothing either. Logs nothing; the caller logs the run once, when it ends.
     */
    fun amendLastStep(expected: Project, edit: (Project) -> Project): Boolean {
        if (mutableState.value.project !== expected) return false
        return changeHistory { history ->
            val edited = edit(history.current)
            if (effectRefusal(history.current, edited) == null) history.amend(edited) else history
        }
    }

    /** Logs `tool_use` once for a run of [amendLastStep] edits that has ended: [count] is the edits in it, [value] its kind (spec P4-14 → Analytics). */
    fun logRun(tool: EditorTool, value: String?, count: Int) {
        if (tool.eventValue == null) return
        analytics.log(AnalyticsEvent.ToolUse(editor = mutableState.value.project.type, tool = tool, value = value, count = count))
    }

    /** What the last [commit] had to do to the transitions to make them fit (the editor's toast), when it recorded a step. */
    var lastTransitionSettling: TransitionSettling = TransitionSettling.NOTHING
        private set

    /** Why the last [commit] was refused by the effect rules, or null; the editor says so. */
    var lastRefusal: EffectRefusal? = null
        private set

    /** Goes back one step. Does nothing when [ProjectEditState.canUndo] is false. */
    fun undo() {
        if (changeHistory(ProjectHistory::undo)) logToolUse(EditorTool.UNDO)
    }

    /** Goes forward one undone step. Does nothing when [ProjectEditState.canRedo] is false. */
    fun redo() {
        if (changeHistory(ProjectHistory::redo)) logToolUse(EditorTool.REDO)
    }

    /**
     * Saves the newest change now instead of 500 ms after it. Call it when the app goes to the background
     * (ON_STOP): the system can end a background app without warning. Join the job to wait for the write.
     */
    fun saveNow(): Job = autoSaver.saveNow()

    /**
     * Saves the newest change, then stops saving; the write finishes even after the editor is gone. A project with
     * nothing left in it ([isEmptyDraft]: a video with no clip, a photo with no layer) is deleted instead of saved, so
     * leaving it doesn't keep an empty draft. Nothing is written after this.
     */
    override fun close() {
        val project = mutableState.value.project
        if (project.isEmptyDraft()) autoSaver.closeDeletingDraft(project.id) else autoSaver.close()
    }

    /** Returns whether the history changed. */
    private fun changeHistory(change: (ProjectHistory) -> ProjectHistory): Boolean {
        val history = mutableState.value.history
        val changed = change(history)
        if (changed === history) return false
        // Edits only come from the main thread. Saving changes saveFailure from another thread, so the
        // update keeps whatever it set.
        mutableState.update { it.withHistory(changed) }
        autoSaver.onProjectChanged(changed.current)
        return true
    }

    // A project made in memory counts as created when it first has something in it, as one saved from the gallery does.
    private fun logProjectCreateOnFirstContent() {
        val source = newSource ?: return
        val project = mutableState.value.project
        if (project.isEmptyDraft()) return
        newSource = null
        analytics.log(AnalyticsEvent.ProjectCreate(editor = project.type, source = source))
    }

    // PRD tool_use: every tool, undo and redo included, counts only when it changes the project (PM, 8 Oct 2026).
    // A step without an event value is counted by its own event (a landed sound: sound_add).
    private fun logToolUse(tool: EditorTool, font: String? = null, value: String? = null, filter: String? = null, packId: String? = null) {
        if (tool.eventValue == null) return
        analytics.log(AnalyticsEvent.ToolUse(editor = mutableState.value.project.type, tool = tool, font = font, value = value, filter = filter.takeIf { tool == EditorTool.FILTER }, packId = packId))
    }

    private fun showSaveFailure(failure: AppError?) {
        mutableState.update { if (it.saveFailure == failure) it else it.withSaveFailure(failure) }
    }
}
