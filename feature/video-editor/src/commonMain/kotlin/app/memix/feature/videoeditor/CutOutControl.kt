package app.memix.feature.videoeditor

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.project.BrushUnits
import app.memix.core.domain.project.CutOutPathAdd
import app.memix.core.domain.project.CutOutRefusal
import app.memix.core.domain.project.addClipCutOutPath
import app.memix.core.domain.project.cutOutBrushUnits
import app.memix.core.domain.project.setClipCutOutEdges
import app.memix.core.domain.project.cutOutClip
import app.memix.core.domain.project.cutOutClips
import app.memix.core.domain.project.cutOutRefusal
import app.memix.core.domain.project.mainClipIds
import app.memix.core.domain.project.mainMediaClip
import app.memix.core.domain.project.removeBodyEffect
import app.memix.core.domain.project.removeClipCutOut
import app.memix.core.domain.project.restoreClipBackground
import app.memix.core.domain.project.setBodyEffect
import app.memix.core.domain.project.startClipCutOut
import app.memix.core.domain.segmentation.VideoCutOutFailure
import app.memix.core.domain.segmentation.VideoCutOutProgress
import app.memix.core.domain.segmentation.VideoCutOutRequest
import app.memix.core.domain.segmentation.VideoCutOutUseCase
import app.memix.core.model.project.BodyEffect
import app.memix.core.model.project.BodyEffectCatalog
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.VideoCutOut
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The video background removal use cases and the analytics the editor needs (P4-13), handed over together. */
class EditorCutOut(val cutOut: VideoCutOutUseCase, val analytics: Analytics)

/**
 * The Remove background tool (spec docs/ux/specs/P4-13-video-background-removal.md): one tap commits the step "Remove background" and starts the cut of the
 * clip's trimmed source range in the background; the editor stays free. The cut is cached per source frame outside the project, so this class decides when work is
 * needed: the tap, a trim outward, a cache the system cleared. It shows the percent (panel, stage banner, spoken every quarter), judges the end (done, nothing
 * found, a failure that undoes the step), and tells the editor whether Export must wait ([blocksExport]).
 *
 * Body effects (L-54) need the same cut, so they are here, too: the same panel state, work and failures, for a clip that may keep its background.
 *
 * One cut runs per clip; undo, remove and delete of the clip stop it (the project no longer asks for it) and the frames already cut stay in the cache.
 */
internal class CutOutControl(private val host: EditorHost, private val use: EditorCutOut) : AutoCloseable {
    private class Run(val request: VideoCutOutRequest, val job: Job, val startedAt: TimeSource.Monotonic.ValueTimeMark, var fraction: Float = 0f, var cooling: Boolean = false)

    private val running = mutableMapOf<String, Run>()

    // The range each clip's cache is known to cover completely; Export needs every cut-out clip to be here with its current range.
    private val cut = mutableMapOf<String, VideoCutOutRequest>()

    private val mainHintShown = mutableSetOf<String>()
    private var edgeDragging = false

    // The slider value the preview draws live, kept after the release until the project holds a different one (an undo): the rebuild the commit causes would otherwise flash the old look.
    private var liveEdges: Pair<String, VideoCutOut>? = null
    private var statusTimer: Job? = null
    private var statusShown = false
    private var lastSpokenQuarter = 0

    /** The Remove BG tool of the selected clip: the step, the work, the panel. */
    fun open() {
        begin(host.uiState.selectedItemId ?: return, forBody = false)
    }

    /** The Body effects tool of the selected clip: the same, with something around the person instead. */
    fun openBody() {
        begin(host.uiState.selectedItemId ?: return, forBody = true)
    }

    /**
     * The Remove BG tool of the main bar (nothing selected): it selects the video clip under the playhead (the last one at the very end; a photo there picks
     * the nearest video clip to the left, else to the right) and opens (spec → Entry and exit). Nothing happens with no video clip.
     */
    fun openFromMainBar() {
        val project = host.currentProject() ?: return
        val clip = videoClipNearPlayhead(project) ?: return
        host.select(clip.id)
        begin(clip.id, forBody = false)
    }

    /** Done, back or Escape: the clip stays selected, work goes on, focus returns to the tool. */
    fun closePanel() {
        val panel = host.uiState.cutOutPanel ?: return
        host.preview?.showOnlyClip(null)
        host.updateUiState { it.copy(cutOutPanel = null) }
        host.returnFocusTo(panel.tool)
    }

    /** Remove cut-out: one step, the clip has its background again, the panel closes. On the Body effects panel it is the effect that goes. */
    fun removeCutOut() {
        val panel = host.uiState.cutOutPanel ?: return
        val removed = if (panel.isBody) {
            host.commit(VideoEdit.BODY_EFFECT_OFF, pausesPlayback = false) { it.removeBodyEffect(panel.itemId) }
        } else {
            host.commit(VideoEdit.CLIP_CUTOUT_OFF, pausesPlayback = false) { it.restoreClipBackground(panel.itemId) }
        }
        if (removed) {
            closePanel()
            host.currentProject()?.let(::onProject)
        }
    }

    /** The View choice: Checkerboard shows this clip alone, In video the whole composition. Never a step, never saved. */
    fun selectView(view: CutOutView) {
        val panel = host.uiState.cutOutPanel ?: return
        if (panel.view == view) return
        host.updateUiState { it.copy(cutOutPanel = panel.copy(view = view)) }
        host.preview?.showOnlyClip(if (view == CutOutView.CHECKERBOARD && panel.phase == CutOutPhase.Ready) panel.itemId else null)
    }

    /** Try again on a failure card: the step again, the work again. */
    fun retry() {
        val panel = host.uiState.cutOutPanel ?: return
        begin(panel.itemId, panel.isBody)
    }

    /** Cancel on the working panel: the cut stops within a second and the clip is as before. Frames already cut stay in the cache. */
    fun cancel() {
        val panel = host.uiState.cutOutPanel ?: return
        val run = running[panel.itemId]
        if (run != null) log(run.startedAt, panel.itemId, run.request, success = false, reason = REASON_CANCELLED)
        stop(panel.itemId)
        host.preview?.showOnlyClip(null)
        host.commit(if (panel.isBody) VideoEdit.BODY_EFFECT_OFF else VideoEdit.CLIP_CUTOUT_OFF, pausesPlayback = false, loggedAs = emptyList()) { it.removeClipCutOut(panel.itemId) }
        host.updateUiState { it.copy(cutOutPanel = null) }
        host.returnFocusTo(panel.tool)
    }

    fun selectTab(tab: CutOutTab) {
        val panel = host.uiState.cutOutPanel ?: return
        if (panel.tab != tab) host.updateUiState { it.copy(cutOutPanel = panel.copy(tab = tab)) }
    }

    /** An Edges slider moves: the panel and the stage follow at once, the project waits for the release. */
    fun moveEdge(edge: CutOutEdge, value: Float) {
        val panel = host.uiState.cutOutPanel ?: return
        moveTo(
            panel,
            when (edge) {
                CutOutEdge.SOFTNESS -> panel.settings.copy(softness = value)
                CutOutEdge.EDGE_SIZE -> panel.settings.copy(edgeSize = value.roundToInt())
                CutOutEdge.STEADY -> panel.settings.copy(steady = value)
            },
        )
    }

    private fun moveTo(panel: CutOutPanelUi, moved: VideoCutOut) {
        val settings = CutOutVideoCatalog.clean(moved)
        if (settings == panel.settings) return
        edgeDragging = true
        liveEdges = panel.itemId to settings
        host.preview?.previewCutOut(panel.itemId, settings)
        host.updateUiState { it.copy(cutOutPanel = panel.copy(settings = settings)) }
    }

    /** The thumb is up: one step "Cut-out edges"; the live value is dropped once the project holds it. */
    fun releaseEdge(edge: CutOutEdge) {
        val panel = host.uiState.cutOutPanel ?: return
        val s = panel.settings
        host.commit(VideoEdit.CLIP_CUTOUT_EDGES, pausesPlayback = false, value = edge.analyticsValue) { it.setClipCutOutEdges(panel.itemId, s.softness, s.edgeSize, s.steady) }
        edgeDragging = false
    }

    /** A tile or a color of the Body effects panel: one step. */
    fun pickBody(effect: BodyEffect) {
        val panel = host.uiState.cutOutPanel ?: return
        host.commit(VideoEdit.BODY_EFFECT, pausesPlayback = false, value = effect.id) { it.setBodyEffect(panel.itemId, effect) }
    }

    /** Its Strength slider moves: the stage follows at once, the project waits for [releaseBodyStrength]. */
    fun moveBodyStrength(value: Float) {
        val panel = host.uiState.cutOutPanel ?: return
        val body = panel.settings.body ?: return
        moveTo(panel, panel.settings.copy(body = body.copy(strength = value)))
    }

    fun releaseBodyStrength() {
        host.uiState.cutOutPanel?.settings?.body?.let(::pickBody)
        edgeDragging = false
    }

    fun setBrushMode(erasing: Boolean) {
        val panel = host.uiState.cutOutPanel ?: return
        host.updateUiState { it.copy(cutOutPanel = panel.copy(erasing = erasing)) }
    }

    fun setBrushSize(index: Int) {
        val panel = host.uiState.cutOutPanel ?: return
        host.updateUiState { it.copy(cutOutPanel = panel.copy(brushSizeIndex = index)) }
    }

    /** A finished brush path becomes one step "Cut-out brush"; at the point cap a toast says so (the last stroke is cut off or dropped). */
    fun addPath(xs: FloatArray, ys: FloatArray, count: Int) {
        val panel = host.uiState.cutOutPanel ?: return
        var outcome = CutOutPathAdd.NOTHING
        host.commit(VideoEdit.CLIP_CUTOUT_BRUSH, pausesPlayback = false) { project ->
            val result = project.addClipCutOutPath(panel.itemId, panel.erasing, panel.brushSizeIndex, xs, ys, count)
            outcome = result.outcome
            result.project
        }
        // A path that adds nothing says "full" only when the cut-out is still there and the path had points (not after a removal mid-stroke or an empty touch).
        val stillCut = host.currentProject()?.cutOutClip(panel.itemId)?.cutOut != null
        if (outcome == CutOutPathAdd.CUT_OFF || (outcome == CutOutPathAdd.NOTHING && count > 0 && stillCut)) host.showToast(ToastMessage.Explain(Explanation.CUTOUT_BRUSH_FULL))
    }

    /**
     * The project changed (an edit, undo or redo, or it just opened): stops cuts the project no longer asks for, and starts the ones it does and the cache doesn't
     * have, which is the cache-lost rule too (spec → Working, cancelling, resuming).
     */
    fun onProject(project: Project) {
        val wanted = project.cutOutClips().associateBy { it.id }
        liveEdges?.let { (itemId, live) ->
            if (wanted[itemId]?.cutOut != live) {
                host.preview?.previewCutOut(itemId, null)
                liveEdges = null
            }
        }
        for (itemId in running.keys.toList()) {
            val request = wanted[itemId]?.let(use.cutOut::requestFor)
            if (request == null || request != running.getValue(itemId).request) stop(itemId)
        }
        cut.keys.retainAll { it in wanted }
        for (clip in wanted.values) {
            val request = use.cutOut.requestFor(clip) ?: continue
            if (cut[clip.id] == request || running[clip.id]?.request == request) continue
            // A clip started by the tap shows its own panel; this is the cache-lost case, which says so once.
            val redo = host.uiState.cutOutPanel?.itemId != clip.id && clip.id !in running
            launchCut(clip.id, request, announceRedo = redo)
        }
        syncPanel(project)
    }

    /** True while any clip's cut is running or its cache doesn't cover the clip's range: the Export button explains instead of opening (spec → Export while working). */
    fun blocksExport(): Boolean {
        val project = host.currentProject() ?: return false
        return project.cutOutClips().any { clip ->
            val request = use.cutOut.requestFor(clip) ?: return@any false
            cut[clip.id] != request
        }
    }

    /**
     * The Export tap's guard: true when Export must wait. Besides the work in progress ([blocksExport]) it asks the cache itself, so a cache the system cleared
     * since the cut finished starts the redo (with its toast) now instead of exporting the whole picture.
     */
    suspend fun mustWaitBeforeExport(): Boolean {
        if (blocksExport()) return true
        val project = host.currentProject() ?: return false
        var lost = false
        for (clip in project.cutOutClips()) {
            val request = use.cutOut.requestFor(clip) ?: continue
            if (use.cutOut.coverage(request).isComplete) continue
            cut.remove(clip.id)
            launchCut(clip.id, request, announceRedo = true)
            lost = true
        }
        return lost
    }

    /** The panel's clip lost its cut-out (an undo, Remove cut-out) or is gone: the panel closes, the view returns to the composition. */
    fun syncedWith(panel: CutOutPanelUi?, project: Project): CutOutPanelUi? {
        val shown = panel ?: return null
        val clip = project.cutOutClip(shown.itemId)
        // A failure card stays after its step is undone; every other state needs the cut-out.
        if (clip == null || (!shown.isAbout(clip.cutOut) && shown.phase !is CutOutPhase.Failed)) {
            host.preview?.showOnlyClip(null)
            return null
        }
        val settings = clip.cutOut
        // The sliders' own values win while a thumb is down (the project still holds the old ones until the release).
        return if (settings != null && settings != shown.settings && !edgeDragging) shown.copy(settings = settings) else shown
    }

    // Handed to the brush layer once, so it reads points under the finger itself and the editor doesn't recompose at pointer rate.
    private val brushUnits: (Float, Float) -> BrushUnits? = { fx, fy ->
        val panel = host.uiState.cutOutPanel
        val project = host.currentProject()
        if (panel == null || project == null) null
        else project.cutOutBrushUnits(panel.itemId, host.currentPositionUs(), panel.view == CutOutView.CHECKERBOARD && panel.phase == CutOutPhase.Ready, fx, fy)
    }

    override fun close() {
        statusTimer?.cancel()
        running.values.forEach { it.job.cancel() }
        running.clear()
    }

    private val CutOutPanelUi.tool: FocusTarget get() = if (isBody) FocusTarget.BODY_TOOL else FocusTarget.CUTOUT_TOOL

    // Whether [cutOut] still holds what this panel is open for.
    private fun CutOutPanelUi.isAbout(cutOut: VideoCutOut?): Boolean = if (isBody) cutOut?.body != null else cutOut?.keepsBackground == false

    // The tap: the step "Remove background" or "Body effect" (the setting exists at once, so Undo, Cancel and Export see it), then the work and the panel. The panel opens first, so
    // the project change the step makes is taken as this tap's own cut and not as a cache that was lost.
    private fun begin(itemId: String, forBody: Boolean) {
        val project = host.currentProject() ?: return
        val clip = project.cutOutClip(itemId) ?: return
        if (project.cutOutRefusal(itemId) == CutOutRefusal.TOO_LONG) return host.showToast(ToastMessage.Explain(Explanation.CUTOUT_LONG))
        val request = use.cutOut.requestFor(clip) ?: return
        showAtPlayhead(clip)
        val panel = CutOutPanelUi(itemId, phaseOf(itemId, request), forBody, settings = clip.cutOut ?: VideoCutOut(), unitsAt = brushUnits)
        host.updateUiState { it.copy(cutOutPanel = panel) }
        val started = when {
            panel.isAbout(clip.cutOut) -> true
            forBody -> host.commit(VideoEdit.BODY_EFFECT, pausesPlayback = false, value = BodyEffectCatalog.OUTLINE) { it.setBodyEffect(itemId, BodyEffect()) }
            else -> host.commit(VideoEdit.CLIP_CUTOUT, pausesPlayback = false) { it.startClipCutOut(itemId) }
        }
        if (!started) return host.updateUiState { it.copy(cutOutPanel = null) }
        if (cut[itemId] != request && running[itemId]?.request != request) launchCut(itemId, request, announceRedo = false)
        if (cut[itemId] == request) showViewFor(itemId)
    }

    private fun phaseOf(itemId: String, request: VideoCutOutRequest): CutOutPhase {
        if (cut[itemId] == request) return CutOutPhase.Ready
        val run = running[itemId] ?: return CutOutPhase.Working(0)
        return if (run.cooling) CutOutPhase.Cooling else CutOutPhase.Working(percentOf(run.fraction))
    }

    private fun launchCut(itemId: String, request: VideoCutOutRequest, announceRedo: Boolean) {
        stop(itemId)
        val startedAt = TimeSource.Monotonic.markNow()
        // Started lazily, after it is in [running]: a cut that answers at once (a finished cache) must find its own entry.
        // The cache is cut back to its size limit before the work grows it; this clip's folder and every other cut-out clip's of the open project stay (spec → Space).
        val keep = host.currentProject()?.cutOutClips().orEmpty().mapNotNull { use.cutOut.requestFor(it)?.sourcePath }.toSet() + request.sourcePath
        val job = host.scope.launch(start = CoroutineStart.LAZY) {
            use.cutOut.trimCache(keep)
            // The "redoing" toast says so only when work is really needed: an intact cache finishes at once and needs no words.
            if (announceRedo && !use.cutOut.coverage(request).isComplete) host.showToast(ToastMessage.CutOutRedo)
            var redrawnAt = 0f
            use.cutOut.run(request).collect { progress ->
                val run = running[itemId] ?: return@collect
                when (progress) {
                    is VideoCutOutProgress.Working -> {
                        run.fraction = progress.fraction
                        run.cooling = false
                        if (progress.fraction - redrawnAt >= REDRAW_EVERY) {
                            redrawnAt = progress.fraction
                            host.preview?.redrawFrame()
                        }
                        showWorking(itemId)
                    }
                    VideoCutOutProgress.CoolingDown -> {
                        run.cooling = true
                        showWorking(itemId)
                    }
                    VideoCutOutProgress.Done -> finish(itemId, request, startedAt)
                    VideoCutOutProgress.NothingFound -> fail(itemId, request, startedAt, CutOutCard.NOTHING_FOUND, REASON_NO_PERSON)
                    is VideoCutOutProgress.Failed -> failWith(itemId, request, startedAt, progress.failure)
                }
            }
        }
        running[itemId] = Run(request, job, startedAt)
        job.start()
        scheduleStatus()
    }

    private fun stop(itemId: String) {
        running.remove(itemId)?.job?.cancel()
        publishChips()
        if (running.isEmpty()) endStatus()
    }

    private fun finish(itemId: String, request: VideoCutOutRequest, startedAt: TimeSource.Monotonic.ValueTimeMark) {
        running.remove(itemId)
        publishChips()
        cut[itemId] = request
        log(startedAt, itemId, request, success = true, reason = null)
        host.preview?.redrawFrame()
        host.updateUiState { state -> state.copy(cutOutPanel = state.cutOutPanel?.takeIf { it.itemId == itemId }?.copy(phase = CutOutPhase.Ready) ?: state.cutOutPanel) }
        showViewFor(itemId)
        if (running.isEmpty()) endStatus(announceReady = true)
        val clip = host.currentProject()?.cutOutClip(itemId)
        val isMain = clip?.cutOut?.keepsBackground == false && host.currentProject()?.mainMediaClip(itemId) != null
        if (isMain && mainHintShown.add(itemId)) host.showToast(ToastMessage.CutOutMainHint)
    }

    // Checkerboard is the panel's default view: with the cut ready, the preview shows this clip alone.
    private fun showViewFor(itemId: String) {
        val panel = host.uiState.cutOutPanel?.takeIf { it.itemId == itemId } ?: return
        if (panel.view == CutOutView.CHECKERBOARD) host.preview?.showOnlyClip(itemId)
    }

    private fun failWith(itemId: String, request: VideoCutOutRequest, startedAt: TimeSource.Monotonic.ValueTimeMark, failure: VideoCutOutFailure) {
        when (failure) {
            VideoCutOutFailure.OFFLINE -> fail(itemId, request, startedAt, CutOutCard.OFFLINE, REASON_OFFLINE)
            VideoCutOutFailure.MEMORY -> fail(itemId, request, startedAt, CutOutCard.MEMORY, REASON_MEMORY)
            VideoCutOutFailure.STORAGE -> fail(itemId, request, startedAt, card = null, reason = REASON_STORAGE, explain = Explanation.CUTOUT_SPACE)
            VideoCutOutFailure.THERMAL -> fail(itemId, request, startedAt, CutOutCard.UNAVAILABLE, REASON_THERMAL)
            VideoCutOutFailure.UNAVAILABLE, VideoCutOutFailure.UNREADABLE -> fail(itemId, request, startedAt, CutOutCard.UNAVAILABLE, REASON_UNAVAILABLE)
        }
    }

    // Every failure undoes the step, so the clip is never left half cut (spec → States); the card (or toast) says what to do next.
    private fun fail(
        itemId: String,
        request: VideoCutOutRequest,
        startedAt: TimeSource.Monotonic.ValueTimeMark,
        card: CutOutCard?,
        reason: String,
        explain: Explanation? = null,
    ) {
        running.remove(itemId)
        publishChips()
        log(startedAt, itemId, request, success = false, reason = reason)
        host.preview?.showOnlyClip(null)
        host.commit(if (keepsBackground(itemId)) VideoEdit.BODY_EFFECT else VideoEdit.CLIP_CUTOUT, pausesPlayback = false, loggedAs = emptyList()) { it.removeClipCutOut(itemId) }
        explain?.let { host.showToast(ToastMessage.Explain(it)) }
        val panel = host.uiState.cutOutPanel?.takeIf { it.itemId == itemId }
        if (card != null && panel != null) host.updateUiState { it.copy(cutOutPanel = panel.copy(phase = CutOutPhase.Failed(card))) }
        else if (panel != null) host.updateUiState { it.copy(cutOutPanel = null) }
        if (running.isEmpty()) endStatus()
    }

    private fun keepsBackground(itemId: String): Boolean = host.currentProject()?.cutOutClip(itemId)?.cutOut?.keepsBackground == true

    // Only a background that goes is background removal; a body effect alone has its own event.
    private fun log(startedAt: TimeSource.Monotonic.ValueTimeMark, itemId: String, request: VideoCutOutRequest, success: Boolean, reason: String?) {
        if (keepsBackground(itemId)) return
        val seconds = ((request.toUs - request.fromUs) / MICROS_PER_SECOND).toInt()
        use.analytics.log(AnalyticsEvent.BgRemove(ProjectType.VIDEO, success, startedAt.elapsedNow().inWholeMilliseconds, reason, seconds))
    }

    // The panel follows the work: its status line and percent. A failure card or a Ready panel is left as it is.
    private fun showWorking(itemId: String) {
        val run = running[itemId] ?: return
        host.updateUiState { state ->
            val panel = state.cutOutPanel?.takeIf { it.itemId == itemId && it.phase !is CutOutPhase.Failed }
            state.copy(cutOutPanel = panel?.copy(phase = if (run.cooling) CutOutPhase.Cooling else CutOutPhase.Working(percentOf(run.fraction))) ?: state.cutOutPanel)
        }
        publishChips()
        publishStatus()
    }

    // The stage banner shows after a second of work and only while the panel is closed (spec → Status in the stage's one slot); a screen reader hears it every 25%.
    private fun scheduleStatus() {
        if (statusTimer?.isActive == true || statusShown) return
        statusTimer = host.scope.launch {
            delay(CutOutVideoCatalog.STATUS_AFTER_MS.milliseconds)
            statusShown = true
            publishStatus()
        }
    }

    private fun publishStatus() {
        if (!statusShown) return
        val percent = running.values.minOfOrNull { percentOf(it.fraction) }
        host.updateUiState { it.copy(cutOutPercent = percent) }
        if (percent != null) speakEveryQuarter(percent)
    }

    // The clip chips show their own percent the moment the work starts, not after the banner's second (spec amendments: the percent on the chip).
    private fun publishChips() {
        val chips = running.mapValues { percentOf(it.value.fraction) }.toImmutableMap()
        host.updateUiState { if (it.cutOutPercents == chips) it else it.copy(cutOutPercents = chips) }
    }

    private fun speakEveryQuarter(percent: Int) {
        val quarter = percent / QUARTER
        if (quarter <= lastSpokenQuarter) return
        lastSpokenQuarter = quarter
        host.showToast(ToastMessage.CutOutProgress(quarter * QUARTER), spokenOnly = true)
    }

    private fun endStatus(announceReady: Boolean = false) {
        statusTimer?.cancel()
        statusTimer = null
        lastSpokenQuarter = 0
        if (!statusShown) return
        statusShown = false
        host.updateUiState { it.copy(cutOutPercent = null) }
        if (announceReady) host.showToast(ToastMessage.CutOutReady, spokenOnly = true)
    }

    // A panel left open on a clip whose cut-out is gone closes (an undo); the project sync decides.
    private fun syncPanel(project: Project) {
        val panel = host.uiState.cutOutPanel ?: return
        if (panel.phase is CutOutPhase.Failed) return
        if (!panel.isAbout(project.cutOutClip(panel.itemId)?.cutOut)) {
            host.preview?.showOnlyClip(null)
            host.updateUiState { it.copy(cutOutPanel = null) }
        }
    }

    // Opening with the playhead outside the clip moves it to the clip's start, so the cut can be seen (the Opacity panel's rule).
    private fun showAtPlayhead(clip: MediaClip) {
        val atUs = host.currentPositionUs()
        if (atUs >= clip.startUs && atUs < clip.startUs + clip.durationUs) return
        host.preview?.seekTo(clip.startUs)
    }

    private fun percentOf(fraction: Float): Int = (fraction * PERCENT).toInt().coerceIn(0, PERCENT)

    private fun videoClipNearPlayhead(project: Project): MediaClip? {
        val clips = project.mainClipIds().mapNotNull(project::mainMediaClip)
        val atUs = host.currentPositionUs()
        val underIndex = clips.indexOfFirst { atUs >= it.startUs && atUs < it.startUs + it.durationUs }.takeIf { it >= 0 } ?: clips.lastIndex
        if (underIndex < 0) return null
        fun MediaClip.isVideo() = source.kind == MediaKind.VIDEO
        return clips.getOrNull(underIndex)?.takeIf { it.isVideo() }
            ?: clips.take(underIndex).lastOrNull { it.isVideo() }
            ?: clips.drop(underIndex + 1).firstOrNull { it.isVideo() }
    }

    private companion object {
        const val PERCENT = 100
        const val QUARTER = 25
        const val MICROS_PER_SECOND = 1_000_000L

        /** The paused frame is drawn again each time the cut grows by this share, so the person appears as frames finish. */
        const val REDRAW_EVERY = 0.1f
        const val REASON_CANCELLED = "cancelled"
        const val REASON_NO_PERSON = "no_person"
        const val REASON_UNAVAILABLE = "unavailable"
        const val REASON_OFFLINE = "offline"
        const val REASON_MEMORY = "memory"
        const val REASON_STORAGE = "storage"
        const val REASON_THERMAL = "thermal"
    }
}
