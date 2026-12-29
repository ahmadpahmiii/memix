package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.OriginalSound
import app.memix.core.domain.project.cleanUpOf
import app.memix.core.domain.project.originalSoundOf
import app.memix.core.domain.project.partsOfRecording
import app.memix.core.domain.project.setCleanUp
import app.memix.core.domain.project.soundFileOf
import app.memix.core.domain.video.ReadWaveformUseCase
import app.memix.core.model.project.AudioEffectsCatalog
import app.memix.core.model.project.Project
import app.memix.core.model.project.SoundCleanUp
import app.memix.feature.videoeditor.timeline.nameOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Clean up sound (L-53, spec docs/ux/specs/L-53-clean-up-sound.md): on an added sound, a voiceover or a video's own sound. The file is listened to once when the panel opens, and what was
 * heard is saved with the first change. Playback keeps going, so each release is heard at once; each release is one step.
 */
internal class CleanUpControl(private val host: EditorHost, private val listen: ReadWaveformUseCase) {
    private var listening: Job? = null

    fun open() {
        val itemId = host.uiState.selectedItemId ?: return
        val project = host.currentProject() ?: return
        when (project.originalSoundOf(itemId)) {
            OriginalSound.NONE -> return host.showToast(ToastMessage.Explain(Explanation.NO_SOUND))
            OriginalSound.DETACHED -> return host.showToast(ToastMessage.Explain(Explanation.DETACHED))
            OriginalSound.PLAYS, null -> Unit
        }
        val source = project.soundFileOf(itemId) ?: return
        host.updateUiState { it.copy(cleanUp = panelOf(itemId, project, null)) }
        if (host.uiState.cleanUp?.setting != null) return
        listening?.cancel()
        listening = host.scope.launch {
            val heard = listen(source)
            val profile = (heard as? Outcome.Success)?.value?.profile
            if (host.uiState.cleanUp?.itemId != itemId) return@launch
            if (profile == null) {
                close()
                val isMissing = (heard as? Outcome.Failure)?.error == AppError.NotFound
                return@launch host.showToast(ToastMessage.Explain(if (isMissing) Explanation.AUDIO_EFFECTS_MISSING else Explanation.CLEAN_UP_UNHEARD))
            }
            host.updateUiState { it.copy(cleanUp = it.cleanUp?.copy(setting = SoundCleanUp(profile = profile))) }
        }
    }

    /** Done, back or Escape: the sound stays selected and focus goes back to its Clean up tool. */
    fun close() {
        listening?.cancel()
        host.updateUiState { it.copy(cleanUp = null) }
        host.returnFocusTo(FocusTarget.CLEAN_UP_TOOL)
    }

    /** The panel follows the project through edits and undo, and closes with its sound. What was heard in the file stays known when an undo takes the first change back. */
    fun syncedWith(panel: CleanUpUi?, project: Project): CleanUpUi? = panel?.takeIf { project.soundFileOf(it.itemId) != null }?.let { panelOf(it.itemId, project, it.setting) }

    fun change(part: CleanUpPart, value: Float) = host.updateUiState { state ->
        val panel = state.cleanUp ?: return@updateUiState state
        val setting = panel.setting ?: return@updateUiState state
        val level = AudioEffectsCatalog.cleanLevel(value)
        state.copy(cleanUp = panel.copy(setting = if (part == CleanUpPart.NOISE) setting.copy(lessNoise = level) else setting.copy(evenLoudness = level)))
    }

    /** The slider's last change is already on the panel, whichever way it came (drag, tap, key, TalkBack). */
    fun release(part: CleanUpPart) {
        val panel = host.uiState.cleanUp ?: return
        val setting = panel.setting ?: return
        if (commit(setOf(panel.itemId), setting, part.eventValue)) host.announce(VideoEdit.CLEAN_UP, host.uiState.timeline.nameOf(panel.itemId))
    }

    /** The other parts this recording was cut into get the same setting: the noise in them is the same. */
    fun useOnEveryPart() {
        val panel = host.uiState.cleanUp ?: return
        val setting = panel.setting ?: return
        val parts = host.currentProject()?.partsOfRecording(panel.itemId) ?: return
        if (commit(parts, setting, "every")) host.showToast(ToastMessage.Explain(Explanation.CLEAN_UP_EVERY))
    }

    private fun commit(itemIds: Set<String>, setting: SoundCleanUp, value: String): Boolean =
        host.commit(VideoEdit.CLEAN_UP, pausesPlayback = false, value = value) { it.setCleanUp(itemIds, setting) }

    // [known]: the setting on the panel now, for what was heard in the file when the project holds none.
    private fun panelOf(itemId: String, project: Project, known: SoundCleanUp?): CleanUpUi {
        val saved = project.cleanUpOf(itemId)
        val others = project.partsOfRecording(itemId).any { project.cleanUpOf(it) != saved }
        return CleanUpUi(itemId, saved ?: known?.copy(lessNoise = 0f, evenLoudness = 0f), othersDiffer = others)
    }
}
