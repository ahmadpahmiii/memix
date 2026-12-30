package app.memix.feature.videoeditor

import app.memix.core.domain.EditorTool
import app.memix.core.domain.project.AutoCut
import app.memix.core.domain.project.CutSong
import app.memix.core.domain.project.FindBeatsUseCase
import app.memix.core.domain.project.autoCut
import app.memix.core.domain.project.hasOriginalAudio
import app.memix.core.domain.project.hasSong
import app.memix.core.domain.project.mainClipIds
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.model.project.Project
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Auto cut (L-52, spec docs/ux/specs/L-52-auto-cut.md): the main clips cut to the beat of a song in one step, right away. Its panel then changes that same step, always from the clips as they
 * were before it, so trying another pace costs nothing. What is missing is asked for first: clips with the picker, a song with the sounds sheet.
 */
internal class AutoCutControl(
    private val host: EditorHost,
    private val findBeats: FindBeatsUseCase,
    private val background: CoroutineDispatcher,
    private val sounds: EditorSoundTools,
    private val pickClips: () -> Unit,
) {
    // One Auto cut: what it goes by and the project before and after it.
    private class Run(val song: CutSong, val before: Project, val newTrackId: String, val after: Project?)

    private var run: Run? = null
    private var listening: Job? = null
    private var playing: Job? = null
    private var isCutting = false

    /** The tool: with too few clips it asks for them, and [open] follows once they have landed. */
    fun start() {
        val project = host.currentProject() ?: return
        if (project.mainClipIds().size < MIN_CLIPS) pickClips() else open()
    }

    fun open() {
        val project = host.currentProject() ?: return
        if (project.mainClipIds().size < MIN_CLIPS) return host.showToast(ToastMessage.Explain(Explanation.AUTO_CUT_TOO_FEW))
        host.preview?.pause()
        if (project.hasSong()) return listen(soundId = null)
        sounds.openSheet(FocusTarget.AUTO_CUT_TOOL) { soundId -> if (soundId != null) listen(soundId) else host.returnFocusTo(FocusTarget.AUTO_CUT_TOOL) }
    }

    private fun listen(soundId: String?) {
        host.select(null)
        run = null
        host.updateUiState { it.copy(autoCut = AutoCutUi()) }
        listening?.cancel()
        listening = host.scope.launch {
            val project = host.currentProject() ?: return@launch
            val song = withContext(background) { findBeats.songIn(project, soundId) } ?: return@launch close()
            // Something else was opened or tapped meanwhile.
            if (host.uiState.autoCut == null) return@launch
            run = Run(song, before = host.currentProject() ?: return@launch, newTrackId = host.newId(), after = null)
            cut(AutoCut())
        }
    }

    /** Another choice in the panel: the clips are cut again from what they were. */
    fun choose(how: AutoCut) {
        if (host.uiState.autoCut?.made != how) cut(how)
    }

    private fun cut(how: AutoCut) {
        val now = run ?: return
        val value = "${how.pace.eventValue}_${how.transitionId ?: "none"}"
        playing?.cancel()
        host.preview?.pause()
        isCutting = true
        val amended = now.after != null && host.amendLastStep(now.after) { now.before.autoCut(how, now.song, now.newTrackId) }
        if (amended) host.logRun(EditorTool.AUTO_CUT, value, count = 1) else host.commit(VideoEdit.AUTO_CUT, value = value) { it.autoCut(how, now.song, now.newTrackId) }
        isCutting = false
        val after = host.currentProject() ?: return
        run = Run(now.song, now.before, now.newTrackId, after.takeIf { it != now.before })
        val made = AutoCutUi(how, after.mainClipIds().size, after.videoLengthUs(), onBeat = now.song.beatsUs.isNotEmpty(), hasOwnSound = after.hasOriginalAudio(), isListening = false)
        host.updateUiState { it.copy(autoCut = made) }
        val session = host.preview ?: return
        playing = host.scope.launch { if (session.playOnce(0L, made.lengthUs)) session.seekTo(0L) }
    }

    /** Done or Back: the cut stays. While it still listens there is nothing to keep. */
    fun close() {
        listening?.cancel()
        run = null
        host.updateUiState { it.copy(autoCut = null) }
        host.returnFocusTo(FocusTarget.AUTO_CUT_TOOL)
    }

    /** [panel] after an edit, an undo or a redo made [project]: it closes once the video is no longer the one it cut. */
    fun syncedWith(panel: AutoCutUi?, project: Project): AutoCutUi? = panel?.takeIf { isCutting || it.isListening || project.video == run?.after?.video }

    private companion object {
        const val MIN_CLIPS = 2
    }
}
