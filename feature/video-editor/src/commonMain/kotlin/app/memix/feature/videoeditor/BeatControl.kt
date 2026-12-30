package app.memix.feature.videoeditor

import app.memix.core.domain.EditorTool
import app.memix.core.domain.project.BeatMarkerRefusal
import app.memix.core.domain.project.FindBeatsUseCase
import app.memix.core.domain.project.FoundBeats
import app.memix.core.domain.project.addBeatMarker
import app.memix.core.domain.project.beatMarkerAfter
import app.memix.core.domain.project.beatMarkerAt
import app.memix.core.domain.project.beatMarkerBefore
import app.memix.core.domain.project.beatMarkerRefusal
import app.memix.core.domain.project.beatMarkerTimeOf
import app.memix.core.domain.project.clearBeatMarkers
import app.memix.core.domain.project.markBeats
import app.memix.core.domain.project.removeBeatMarker
import app.memix.core.domain.project.thinBeatMarkers
import app.memix.core.model.project.MemeShortcutCatalog
import app.memix.core.model.project.Project
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Beat markers (spec P4-14 → Beat markers): the beat bar, Tap beat, Previous, Next, Remove and Clear all. A tap while the video plays joins a run that is one
 * undo step "Beat markers" ([EditorHost.amendLastStep]). The run ends, and its `beat_marker` event is logged with the count, when playback pauses, the bar closes, 3 s
 * pass with no tap, anything else is committed, undone or redone, or the editor closes (the ViewModel calls [endRun] in each case). A tap
 * while paused is a step of its own. The marker time is the player's own position read when the tap is handled (a fresh read of the playing player, not the slower published position), which is the
 * touch-down: the pad sends its intent on press. [MemeShortcutCatalog.BEAT_TAP_OFFSET_US] stays 0: the latency of the screen and the touch is not measured yet (QA does it).
 */
internal class BeatControl(private val host: EditorHost, private val findBeats: FindBeatsUseCase, private val background: CoroutineDispatcher) {
    private var hintShown = false

    // The project the run's last edit made, and how many markers the run holds; both reset when the run ends.
    private var runProject: Project? = null
    private var runCount = 0
    private var runFirstUs = 0L
    private var idleJob: Job? = null
    private var pauseWatch: Job? = null
    private var finding: Job? = null

    fun open() {
        if (host.currentProject() == null) return
        host.preview?.pause()
        host.updateUiState { it.copy(beatBarOpen = true) }
        if (!hintShown) {
            hintShown = true
            host.showToast(ToastMessage.Explain(Explanation.BEAT_HINT))
        }
    }

    fun close() {
        endRun()
        finding?.cancel()
        host.updateUiState { it.copy(beatBarOpen = false, selectedBeatUs = null) }
        host.returnFocusTo(FocusTarget.BEATS_TOOL)
    }

    /** The pad went down (or Enter, or the playhead's action): a marker where the playhead is now. */
    fun tap() {
        val project = host.currentProject() ?: return
        val playing = host.preview?.playback?.value?.isPlaying == true
        // While playing, the player's own clock: the published position lags it by a frame or two.
        val positionUs = if (playing) host.preview?.sampleClock()?.positionUs ?: host.currentPositionUs() else host.currentPositionUs()
        val timeUs = beatMarkerTimeOf(positionUs)
        when (project.beatMarkerRefusal(timeUs)) {
            BeatMarkerRefusal.FULL -> return host.showToast(ToastMessage.Explain(Explanation.BEAT_MAX))
            BeatMarkerRefusal.TOO_CLOSE, BeatMarkerRefusal.NOT_VIDEO -> return
            null -> Unit
        }
        val added = if (playing) addToRun(timeUs) else addPaused(timeUs)
        if (added) host.updateUiState { it.copy(selectedBeatUs = timeUs) }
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

    /** Find beat (L-45): listens to the music and marks every beat in one step. The video keeps playing. */
    fun find() {
        if (finding?.isActive == true) return
        endRun()
        finding = host.scope.launch {
            host.updateUiState { it.copy(findsBeat = true) }
            try {
                val found = findInSounds() ?: return@launch host.showToast(ToastMessage.Explain(Explanation.BEAT_NO_SOUND))
                if (found.isEmpty()) {
                    host.logRun(EditorTool.BEAT_FIND, "none", 0)
                    return@launch host.showToast(ToastMessage.Explain(Explanation.BEAT_NOT_FOUND))
                }
                val changed = host.commit(VideoEdit.BEAT_FIND, pausesPlayback = false, loggedAs = emptyList()) { it.markBeats(found) }
                val count = host.currentProject()?.beatMarkersUs.orEmpty().count { marker -> found.any { marker in it.startUs..it.endUs } }
                if (changed) host.logRun(EditorTool.BEAT_FIND, "found", count)
                host.showToast(if (count == 0) ToastMessage.Explain(Explanation.BEAT_MAX) else ToastMessage.BeatsAdded(count))
            } finally {
                host.updateUiState { it.copy(findsBeat = false) }
            }
        }
    }

    // Listens again when a sound was moved or cut meanwhile: the beats would land beside it.
    private suspend fun findInSounds(): List<FoundBeats>? {
        while (true) {
            val project = host.currentProject() ?: return null
            val found = withContext(background) { findBeats(project) }
            if (host.currentProject()?.video?.tracks == project.video?.tracks) return found
        }
    }

    /** Fewer: every second marker goes; the selected one, else the one nearest the playhead, stays. */
    fun fewer() {
        endRun()
        val project = host.currentProject() ?: return
        if (project.beatMarkersUs.size < 2) return host.showToast(ToastMessage.Explain(Explanation.BEAT_FEWER_NONE))
        val aroundUs = host.uiState.selectedBeatUs ?: host.currentPositionUs()
        host.commit(VideoEdit.BEAT_FEWER, pausesPlayback = false) { it.thinBeatMarkers(aroundUs) }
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
        if (runCount > 0) {
            host.logRun(EditorTool.BEAT_MARKER, "tap", runCount)
            // Spoken only: the triangles on the ruler already show it (spec P4-14 → Accessibility).
            host.showToast(if (runCount == 1) ToastMessage.BeatAdded(runFirstUs) else ToastMessage.BeatsAdded(runCount), spokenOnly = true)
        }
        runProject = null
        runCount = 0
    }

    private fun addPaused(timeUs: Long): Boolean {
        endRun()
        if (!host.commit(VideoEdit.BEAT_MARKERS, pausesPlayback = false, loggedAs = emptyList()) { it.addBeatMarker(timeUs) }) return false
        host.logRun(EditorTool.BEAT_MARKER, "paused", 1)
        host.showToast(ToastMessage.BeatAdded(timeUs), spokenOnly = true)
        return true
    }

    private fun addToRun(timeUs: Long): Boolean {
        val open = runProject
        if (open != null && host.amendLastStep(open) { it.addBeatMarker(timeUs) }) {
            runCount++
        } else {
            endRun()
            if (!host.commit(VideoEdit.BEAT_MARKERS, pausesPlayback = false, loggedAs = emptyList()) { it.addBeatMarker(timeUs) }) return false
            runCount = 1
            runFirstUs = timeUs
            watchPause()
        }
        runProject = host.currentProject()
        idleJob?.cancel()
        idleJob = host.scope.launch {
            delay(MemeShortcutCatalog.BEAT_SESSION_IDLE_MS)
            endRun()
        }
        return true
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
