package app.memix.feature.videoeditor

import app.memix.core.domain.EditorTool
import app.memix.core.domain.project.BeatMarkerRefusal
import app.memix.core.domain.project.addBeatMarker
import app.memix.core.domain.project.beatMarkerAfter
import app.memix.core.domain.project.beatMarkerAt
import app.memix.core.domain.project.beatMarkerBefore
import app.memix.core.domain.project.beatMarkerRefusal
import app.memix.core.domain.project.beatMarkerTimeOf
import app.memix.core.domain.project.clearBeatMarkers
import app.memix.core.domain.project.removeBeatMarker
import app.memix.core.model.project.MemeShortcutCatalog
import app.memix.core.model.project.Project
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Beat markers (spec P4-14 → Beat markers): the beat bar, Tap beat, Previous, Next, Remove and Clear all. A tap while the video plays joins a run that is one
 * undo step "Beat markers" ([EditorHost.amendLastStep]); the run ends when playback pauses, the bar closes, 3 s pass with no tap or anything else is edited. A tap
 * while paused is a step of its own. The marker time is the playhead at the moment the tap is handled, which is the touch-down: the pad sends its intent on press.
 */
internal class BeatControl(private val host: EditorHost) {
    private var hintShown = false

    // The project the run's last edit made, and how many markers the run holds; both reset when the run ends.
    private var runProject: Project? = null
    private var runCount = 0
    private var idleJob: Job? = null
    private var pauseWatch: Job? = null

    fun open() {
        if (host.currentProject() == null) return
        host.preview?.pause()
        host.updateUiState { it.copy(beatBarOpen = true) }
        if (!hintShown) {
            hintShown = true
            host.showToast(ToastMessage.Explain(Explanation.BEAT_HINT))
        }
        host.returnFocusTo(FocusTarget.BEATS_TOOL)
    }

    fun close() {
        endRun()
        host.updateUiState { it.copy(beatBarOpen = false, selectedBeatUs = null) }
        host.returnFocusTo(FocusTarget.BEATS_TOOL)
    }

    /** The pad went down (or Enter, or the playhead's action): a marker where the playhead is now. */
    fun tap() {
        val project = host.currentProject() ?: return
        val timeUs = beatMarkerTimeOf(host.currentPositionUs())
        when (project.beatMarkerRefusal(timeUs)) {
            BeatMarkerRefusal.FULL -> return host.showToast(ToastMessage.Explain(Explanation.BEAT_MAX))
            BeatMarkerRefusal.TOO_CLOSE, BeatMarkerRefusal.NOT_VIDEO -> return
            null -> Unit
        }
        host.updateUiState { it.copy(selectedBeatUs = timeUs) }
        if (host.preview?.playback?.value?.isPlaying == true) addToRun(timeUs) else addPaused(timeUs)
    }

    fun previous() = jumpTo(host.currentProject()?.beatMarkerBefore(host.currentPositionUs()), Explanation.BEAT_NONE_PREVIOUS)

    fun next() = jumpTo(host.currentProject()?.beatMarkerAfter(host.currentPositionUs()), Explanation.BEAT_NONE_NEXT)

    /** A tap on a triangle, or its Select action: the marker is selected and the playhead goes to it, with no undo step. */
    fun select(timeUs: Long) {
        host.preview?.pause()
        host.updateUiState { it.copy(selectedBeatUs = timeUs) }
        host.preview?.seekTo(timeUs)
    }

    /** Remove: the selected marker, else the one under the playhead. */
    fun remove() {
        endRun()
        val project = host.currentProject() ?: return
        val target = host.uiState.selectedBeatUs?.takeIf { it in project.beatMarkersUs } ?: project.beatMarkerAt(host.currentPositionUs())
            ?: return host.showToast(ToastMessage.Explain(Explanation.BEAT_REMOVE_NONE))
        if (host.commit(VideoEdit.BEAT_REMOVE, pausesPlayback = false) { it.removeBeatMarker(target) }) host.updateUiState { it.copy(selectedBeatUs = null) }
    }

    fun clearAll() {
        endRun()
        if (host.commit(VideoEdit.BEAT_CLEAR, pausesPlayback = false) { it.clearBeatMarkers() }) host.updateUiState { it.copy(selectedBeatUs = null) }
    }

    /** Anything else edited, or the editor closing: the run is over, so it is logged once. Called by the editor for every committed step that is not ours. */
    fun endRun() {
        idleJob?.cancel()
        pauseWatch?.cancel()
        idleJob = null
        pauseWatch = null
        if (runCount > 0) host.logRun(EditorTool.BEAT_MARKER, "tap", runCount)
        runProject = null
        runCount = 0
    }

    private fun addPaused(timeUs: Long) {
        endRun()
        if (host.commit(VideoEdit.BEAT_MARKERS, pausesPlayback = false, loggedAs = emptyList()) { it.addBeatMarker(timeUs) }) host.logRun(EditorTool.BEAT_MARKER, "paused", 1)
    }

    private fun addToRun(timeUs: Long) {
        val open = runProject
        if (open != null && host.amendLastStep(open) { it.addBeatMarker(timeUs) }) {
            runCount++
        } else {
            endRun()
            if (!host.commit(VideoEdit.BEAT_MARKERS, pausesPlayback = false, loggedAs = emptyList()) { it.addBeatMarker(timeUs) }) return
            runCount = 1
            watchPause()
        }
        runProject = host.currentProject()
        idleJob?.cancel()
        idleJob = host.scope.launch {
            delay(MemeShortcutCatalog.BEAT_SESSION_IDLE_MS)
            endRun()
        }
    }

    // Playback stopping ends the run, as the 3 s of quiet does.
    private fun watchPause() {
        val preview = host.preview ?: return
        pauseWatch = host.scope.launch {
            preview.playback.first { !it.isPlaying }
            endRun()
        }
    }

    private fun jumpTo(timeUs: Long?, none: Explanation) {
        if (timeUs == null) return host.showToast(ToastMessage.Explain(none))
        select(timeUs)
    }
}
