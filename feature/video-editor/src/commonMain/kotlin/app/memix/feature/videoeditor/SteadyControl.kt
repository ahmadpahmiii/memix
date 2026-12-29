package app.memix.feature.videoeditor

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.partlySteadyClips
import app.memix.core.domain.project.removeSteady
import app.memix.core.domain.project.shakeFor
import app.memix.core.domain.project.steadyClip
import app.memix.core.domain.project.steadyVideo
import app.memix.core.domain.steady.FilmStretch
import app.memix.core.domain.steady.ReadShakeUseCase
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.ShakePath
import app.memix.core.model.project.SteadyLevel
import app.memix.feature.videoeditor.timeline.nameOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Steady video (L-58, spec docs/ux/specs/L-58-steady-video.md): takes the camera's shake out of a video clip, on the main track or on top. The first level picked goes through the clip once to
 * measure the shake, with its progress on the panel; another level after that is one tap. Each change is one step.
 */
internal class SteadyControl(private val host: EditorHost, private val readShake: ReadShakeUseCase) {
    private var measuring: Job? = null

    // The clips known to be steady in part only, so each is told about once; null until the draft shows.
    private var partly: Set<String>? = null

    fun open() {
        val itemId = host.uiState.selectedItemId ?: return
        val clip = host.currentProject()?.steadyClip(itemId) ?: return
        host.updateUiState { it.copy(steadyPanel = SteadyUi(itemId, clip.steady?.level)) }
        // Trimmed longer than what was measured: the rest is measured without asking again.
        if (host.currentProject()?.partlySteadyClips()?.contains(itemId) == true) clip.steady?.let { choose(it.level) }
    }

    /** Off is null. The level is selected at once and taken back when the clip can't be steadied. */
    fun choose(level: SteadyLevel?) {
        val itemId = host.uiState.steadyPanel?.itemId ?: return
        val project = host.currentProject() ?: return
        val clip = project.steadyClip(itemId) ?: return
        if (level != null && clip.sourceSpanUs > FilmStretch.MAX_SOURCE_US) return host.showToast(ToastMessage.Explain(Explanation.STEADY_LONG))
        measuring?.cancel()
        if (level == null) {
            host.updateUiState { it.copy(steadyPanel = SteadyUi(itemId, null)) }
            if (commit("off") { it.removeSteady(itemId) }) host.announce(VideoEdit.STEADY, host.uiState.timeline.nameOf(itemId))
            return
        }
        val known = project.shakeFor(clip)
        if (known == null) host.preview?.pause()
        host.updateUiState { it.copy(steadyPanel = SteadyUi(itemId, level, progress = if (known == null) 0f else null)) }
        measuring = host.scope.launch {
            val (shakeId, path) = known ?: measured(clip)?.let { host.newId() to it } ?: return@launch cantSteady()
            readShake.prepare(path, level)
            host.updateUiState { it.copy(steadyPanel = it.steadyPanel?.copy(progress = null)) }
            if (commit(level.name.lowercase()) { it.steadyVideo(itemId, level, shakeId, path) }) host.announce(VideoEdit.STEADY, host.uiState.timeline.nameOf(itemId))
        }
    }

    private suspend fun measured(clip: MediaClip): ShakePath? =
        (readShake(clip) { progress -> host.updateUiState { state -> state.copy(steadyPanel = state.steadyPanel?.let { if (it.progress == null) it else it.copy(progress = progress) }) } } as? Outcome.Success)?.value

    private fun cantSteady() {
        showSaved()
        host.showToast(ToastMessage.Explain(Explanation.STEADY_FAILED))
    }

    /** Done, back or Escape; while the clip is measured it stops that first and leaves the clip as it was. */
    fun close() {
        val panel = host.uiState.steadyPanel ?: return
        if (panel.progress != null) {
            measuring?.cancel()
            return showSaved()
        }
        host.updateUiState { it.copy(steadyPanel = null) }
        host.returnFocusTo(FocusTarget.STEADY_TOOL)
    }

    private fun showSaved() = host.updateUiState { state -> state.copy(steadyPanel = state.steadyPanel?.let { it.copy(level = host.currentProject()?.steadyClip(it.itemId)?.steady?.level, progress = null) }) }

    /** The panel follows the project through edits and undo, and closes with its clip. */
    fun syncedWith(panel: SteadyUi?, project: Project): SteadyUi? {
        if (panel == null) return null
        val clip = project.steadyClip(panel.itemId)
        if (clip == null) measuring?.cancel()
        return when {
            clip == null -> null
            panel.progress != null -> panel
            else -> panel.copy(level = clip.steady?.level)
        }
    }

    /** Says once that a clip was trimmed longer than the part that is steady. */
    fun onProject(project: Project) {
        val now = project.partlySteadyClips()
        val before = partly
        partly = now
        if (before != null && (now - before).isNotEmpty()) host.showToast(ToastMessage.Explain(Explanation.STEADY_PART))
    }

    private fun commit(value: String, change: (Project) -> Project): Boolean = host.commit(VideoEdit.STEADY, pausesPlayback = false, value = value, change = change)
}
