package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.eyes.ReadEyesUseCase
import app.memix.core.domain.project.eyeContactClip
import app.memix.core.domain.project.eyesFor
import app.memix.core.domain.project.movedEyeContact
import app.memix.core.domain.project.partlyEyeContactClips
import app.memix.core.domain.project.removeEyeContact
import app.memix.core.domain.project.withEyeContact
import app.memix.core.domain.steady.FilmStretch
import app.memix.core.model.project.EyeContact
import app.memix.core.model.project.Project
import app.memix.feature.videoeditor.timeline.nameOf
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Eye contact (L-68, spec docs/ux/specs/L-68-eye-contact.md): the eyes of the person in a video clip look into the camera. Turning it on goes through the clip once to find the eyes, with its
 * progress on the panel; after that two sliders move the look on by a few degrees. Each change is one step.
 */
internal class EyeContactControl(private val host: EditorHost, private val readEyes: ReadEyesUseCase) {
    private var finding: Job? = null

    // The clips known to look at the camera in part only, so each is told about once; null until the draft shows.
    private var partly: Set<String>? = null

    fun open() {
        val itemId = host.uiState.selectedItemId ?: return
        val project = host.currentProject() ?: return
        val clip = project.eyeContactClip(itemId) ?: return
        host.updateUiState { it.copy(eyeContact = EyeContactUi(itemId, clip.eyeContact)) }
        // Trimmed longer than what was gone through: the rest is, without asking again.
        if (itemId in project.partlyEyeContactClips()) turn(true)
    }

    /** On shows at once and is taken back when nobody's eyes are found. */
    fun turn(isOn: Boolean) {
        val itemId = host.uiState.eyeContact?.itemId ?: return
        val project = host.currentProject() ?: return
        val clip = project.eyeContactClip(itemId) ?: return
        if (isOn && clip.sourceSpanUs > FilmStretch.MAX_SOURCE_US) return host.showToast(ToastMessage.Explain(Explanation.EYES_LONG))
        finding?.cancel()
        if (!isOn) {
            host.updateUiState { it.copy(eyeContact = EyeContactUi(itemId, null)) }
            if (commit("off") { it.removeEyeContact(itemId) }) host.announce(VideoEdit.EYE_CONTACT, host.uiState.timeline.nameOf(itemId))
            return
        }
        val known = project.eyesFor(clip)
        if (known == null) host.preview?.pause()
        val contact = (clip.eyeContact ?: EyeContact("")).copy(eyesId = known?.first ?: host.newId())
        host.updateUiState { it.copy(eyeContact = EyeContactUi(itemId, contact, progress = if (known == null) 0f else null)) }
        finding = host.scope.launch {
            val path = known?.second ?: when (val found = readEyes(clip, ::showProgress)) {
                is Outcome.Success -> found.value
                is Outcome.Failure -> return@launch cantTurn(found.error)
            }
            readEyes.prepare(path)
            host.updateUiState { it.copy(eyeContact = it.eyeContact?.copy(progress = null)) }
            if (commit("on") { it.withEyeContact(itemId, contact, path) }) host.announce(VideoEdit.EYE_CONTACT, host.uiState.timeline.nameOf(itemId))
        }
    }

    private fun showProgress(progress: Float) = host.updateUiState { state -> state.copy(eyeContact = state.eyeContact?.let { if (it.progress == null) it else it.copy(progress = progress) }) }

    private fun cantTurn(error: AppError) {
        showSaved()
        host.showToast(ToastMessage.Explain(if (error == AppError.NotFound) Explanation.EYES_NONE else Explanation.EYES_FAILED))
    }

    /** A slider moves: only its number changes, the picture follows when it is let go ([release]). */
    fun move(side: EyeSide, value: Float) = host.updateUiState { state ->
        val panel = state.eyeContact ?: return@updateUiState state
        val step = value.roundToInt()
        state.copy(eyeContact = panel.copy(contact = if (side == EyeSide.SIDEWAYS) panel.contact?.copy(sideways = step) else panel.contact?.copy(up = step)))
    }

    fun release(side: EyeSide) {
        val panel = host.uiState.eyeContact ?: return
        val contact = panel.contact ?: return
        commit(side.analyticsValue) { it.movedEyeContact(panel.itemId, contact.sideways, contact.up) }
    }

    /** Done, back or Escape; while the eyes are looked for it stops that first and leaves the clip as it was. */
    fun close() {
        val panel = host.uiState.eyeContact ?: return
        if (panel.progress != null) {
            finding?.cancel()
            return showSaved()
        }
        host.updateUiState { it.copy(eyeContact = null) }
        host.returnFocusTo(FocusTarget.EYE_CONTACT_TOOL)
    }

    private fun showSaved() = host.updateUiState { state -> state.copy(eyeContact = state.eyeContact?.let { EyeContactUi(it.itemId, host.currentProject()?.eyeContactClip(it.itemId)?.eyeContact) }) }

    /** The panel follows the project through edits and undo, and closes with its clip. */
    fun syncedWith(panel: EyeContactUi?, project: Project): EyeContactUi? {
        if (panel == null) return null
        val clip = project.eyeContactClip(panel.itemId)
        if (clip == null) finding?.cancel()
        return when {
            clip == null -> null
            panel.progress != null -> panel
            else -> panel.copy(contact = clip.eyeContact)
        }
    }

    /** Says once that a clip was trimmed longer than the part in which the eyes were found. */
    fun onProject(project: Project) {
        val now = project.partlyEyeContactClips()
        val before = partly
        partly = now
        if (before != null && (now - before).isNotEmpty()) host.showToast(ToastMessage.Explain(Explanation.EYES_PART))
    }

    private fun commit(value: String, change: (Project) -> Project): Boolean = host.commit(VideoEdit.EYE_CONTACT, pausesPlayback = false, value = value, change = change)
}
