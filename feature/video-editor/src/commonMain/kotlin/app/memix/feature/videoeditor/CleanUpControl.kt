package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.OriginalSound
import app.memix.core.domain.project.cleanUpOf
import app.memix.core.domain.project.keepsPartOfSound
import app.memix.core.domain.project.keptSoundOf
import app.memix.core.domain.project.originalSoundOf
import app.memix.core.domain.project.partsOfRecording
import app.memix.core.domain.project.setCleanUp
import app.memix.core.domain.project.setKeptSound
import app.memix.core.domain.project.soundFileOf
import app.memix.core.domain.video.CopyKind
import app.memix.core.domain.video.PreviewPlayback
import app.memix.core.domain.video.ReadWaveformUseCase
import app.memix.core.model.project.AudioEffectsCatalog
import app.memix.core.model.project.KeptSound
import app.memix.core.model.project.Project
import app.memix.core.model.project.SoundCleanUp
import app.memix.feature.videoeditor.timeline.nameOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Clean up sound (L-53, spec docs/ux/specs/L-53-clean-up-sound.md): on an added sound, a voiceover or a video's own sound. The file is listened to once when the panel opens, and what was
 * heard is saved with the first change. Playback keeps going, so each release is heard at once; each release is one step. Only its voice or only the music (L-61) is heard once the engine
 * has found the voice; until then all of the sound plays ([CopyWait] shows that wait).
 */
internal class CleanUpControl(private val host: EditorHost, private val listen: ReadWaveformUseCase) {
    private var listening: Job? = null
    private val wait = CopyWait(host, CopyKind.VOICE, isWanted = { it.keepsPartOfSound() }) { failure ->
        val off = host.commit(VideoEdit.CLEAN_UP, pausesPlayback = false, loggedAs = emptyList()) { it.setKeptSound(setOf(failure.itemId), null) }
        if (off) host.showToast(ToastMessage.Explain(if (failure.noSpace) Explanation.VOICE_NO_SPACE else Explanation.VOICE_FAILED))
    }

    fun onPlayback(playback: PreviewPlayback) = wait.onPlayback(playback)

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
        if (host.commit(VideoEdit.CLEAN_UP, pausesPlayback = false, value = part.eventValue) { it.setCleanUp(setOf(panel.itemId), setting) }) host.announce(VideoEdit.CLEAN_UP, host.uiState.timeline.nameOf(panel.itemId))
    }

    /** Everything, only the voice or only the music: one step. */
    fun keep(kept: KeptSound?) {
        val panel = host.uiState.cleanUp ?: return
        val value = when (kept) {
            KeptSound.VOICE -> "voice"
            KeptSound.MUSIC -> "music"
            null -> "everything"
        }
        host.commit(VideoEdit.CLEAN_UP, pausesPlayback = false, value = value) { it.setKeptSound(setOf(panel.itemId), kept) }
    }

    /** The other parts this recording was cut into get the same setting: the noise in them is the same. */
    fun useOnEveryPart() {
        val panel = host.uiState.cleanUp ?: return
        val setting = panel.setting ?: return
        val parts = host.currentProject()?.partsOfRecording(panel.itemId) ?: return
        val isDone = host.commit(VideoEdit.CLEAN_UP, pausesPlayback = false, value = "every") { it.setCleanUp(parts, setting).setKeptSound(parts, panel.kept) }
        if (isDone) host.showToast(ToastMessage.Explain(Explanation.CLEAN_UP_EVERY))
    }

    // [known]: the setting on the panel now, for what was heard in the file when the project holds none.
    private fun panelOf(itemId: String, project: Project, known: SoundCleanUp?): CleanUpUi {
        val saved = project.cleanUpOf(itemId)
        val kept = project.keptSoundOf(itemId)
        val others = project.partsOfRecording(itemId).any { project.cleanUpOf(it) != saved || project.keptSoundOf(it) != kept }
        return CleanUpUi(itemId, saved ?: known?.copy(lessNoise = 0f, evenLoudness = 0f), kept, othersDiffer = others)
    }
}
