package app.memix.feature.export

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.Outcome
import app.memix.core.domain.ads.PrepareInterstitialUseCase
import app.memix.core.domain.ads.ShowInterstitialAfterExportUseCase
import app.memix.core.domain.community.ObserveTemplateSharingUseCase
import app.memix.core.domain.hub.HubOpenUseCase
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.share.ListShareOptionsUseCase
import app.memix.core.domain.share.SaveToGalleryUseCase
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.ShareToTargetUseCase
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.ShowQualityTipUseCase
import app.memix.core.domain.template.MadeAnother
import app.memix.core.domain.template.MakeAnotherUseCase
import app.memix.core.domain.template.OpenedTemplate
import app.memix.core.domain.video.EXPORT_HEADROOM_BYTES
import app.memix.core.domain.video.ExportCapabilities
import app.memix.core.domain.video.ExportChoice
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.ExportJob
import app.memix.core.domain.video.ExportJobState
import app.memix.core.domain.video.ExportNotificationPermissionUseCase
import app.memix.core.domain.video.ExportResolution
import app.memix.core.domain.video.ExportVideoUseCase
import app.memix.core.domain.video.GetExportCapabilitiesUseCase
import app.memix.core.domain.video.OpenResultPlayerUseCase
import app.memix.core.domain.video.ResultPlayer
import app.memix.core.domain.video.SavedTo
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.domain.video.estimateExport
import app.memix.core.domain.video.exportSpaceNeededBytes
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The Exporting and Exported screen (spec docs/ux/specs/P1-12-export.md → Exporting screen, Exported screen, failure
 * states): follows the one running export ([ExportVideoUseCase]), shows the draft's first frame while it runs, and
 * after it the result with its share row, or the failure with what can be tried. Leaving goes back to the editor, Home or
 * Home with Create open; the screen never changes the draft.
 */
class ExportViewModel(
    private val export: ExportVideoUseCase,
    private val capabilities: GetExportCapabilitiesUseCase,
    private val notificationPermission: ExportNotificationPermissionUseCase,
    listShareOptions: ListShareOptionsUseCase,
    shareToTarget: ShareToTargetUseCase,
    showQualityTip: ShowQualityTipUseCase,
    private val saveToGallery: SaveToGalleryUseCase,
    private val startThumbnails: StartThumbnailsUseCase,
    private val openResultPlayer: OpenResultPlayerUseCase,
    private val showInterstitial: ShowInterstitialAfterExportUseCase,
    private val prepareInterstitial: PrepareInterstitialUseCase,
    private val makeAnother: MakeAnotherUseCase,
    private val templateSharing: ObserveTemplateSharingUseCase,
    private val hubOpen: HubOpenUseCase,
) : MemixViewModel<ExportUiState, ExportIntent>(ExportUiState(keepsRunningWhenLeft = export.keepsRunningWhenLeft)) {
    private var askedPermission = false
    private var copying: Job? = null
    private var frameLoadedFor: String? = null
    private var resultPlayer: ResultPlayer? = null
    private var resultLocation: String? = null
    private val shareRow = ShareRowController(viewModelScope, listShareOptions, shareToTarget, showQualityTip) { change -> updateState { it.copy(share = change(it.share)) } }

    init {
        addCloseable(AutoCloseable { resultPlayer?.close() })
        viewModelScope.launch { export.state.collect(::show) }
    }

    override fun onIntent(intent: ExportIntent) {
        when (intent) {
            ExportIntent.Cancel -> export.cancel()
            ExportIntent.Back -> back()
            ExportIntent.KeepExporting -> updateState { it.copy(stopSheetOpen = false) }
            ExportIntent.Stop -> {
                updateState { it.copy(stopSheetOpen = false) }
                export.cancel()
            }
            ExportIntent.BackToEditor -> leave(ExportExit.Editor)
            ExportIntent.Done -> leave(ExportExit.Home)
            ExportIntent.MakeAnother -> leaveForAnother()
            is ExportIntent.ShareTo -> shareResult(intent.target, intent.chooserTitle)
            ExportIntent.CloseQualityTip -> shareRow.closeQualityTip()
            ExportIntent.RefreshShareTargets -> refreshAfterResume()
            ExportIntent.ToggleResultPlayback -> resultPlayer?.togglePlayback()
            ExportIntent.LeftScreen -> resultPlayer?.pause()
            ExportIntent.TryAgain -> retry(lower = false)
            ExportIntent.TryLower -> retry(lower = true)
            ExportIntent.NotificationPermissionAsked -> updateState { it.copy(askNotificationPermission = false) }
        }
    }

    private fun show(jobState: ExportJobState) {
        when (jobState) {
            // Nothing to show (the app came back with no export): back to where it was.
            ExportJobState.Idle -> if (state.value.exit == null) updateState { it.copy(exit = ExportExit.Editor) }
            is ExportJobState.Running -> showRunning(jobState)
            is ExportJobState.Done -> showResult(jobState)
            is ExportJobState.Failed -> showFailure(jobState.job, jobState.error)
            // The editor says "Export stopped." and clears the state.
            is ExportJobState.Cancelled -> updateState { it.copy(exit = ExportExit.Editor, stopSheetOpen = false) }
        }
    }

    private fun showRunning(running: ExportJobState.Running) {
        loadFrame(running.job.project)
        updateState { it.copy(phase = ExportPhase.Exporting(running.percent, running.secondsLeft)) }
        if (!askedPermission) {
            askedPermission = true
            // Asked once ever, after the export has started; it never waits for the answer (owner, 21 Oct 2026).
            viewModelScope.launch { if (notificationPermission.shouldAskNow()) updateState { it.copy(askNotificationPermission = true) } }
        }
    }

    // The single place between Exporting and Exported (spec P1-12 -> Interactions): the interstitial, when its rules allow, comes up
    // here and the result appears when it is closed. With no ad due or ready the answer is immediate and nothing is waited for.
    private fun showResult(done: ExportJobState.Done) {
        loadFrame(done.job.project)
        // Asked now so the row is complete when the result appears (an ad may come first).
        shareRow.refresh(SharedFile(done.video.location, VIDEO_MIME))
        viewModelScope.launch {
            // The result always appears, whatever the ad layer does.
            try {
                showInterstitial(afterRewardedExport = !done.job.watermark)
            } finally {
                revealResult(done)
            }
            // The result is up, so this is no editor and no export: the next ad can load now.
            prepareInterstitial()
        }
    }

    private fun revealResult(done: ExportJobState.Done) {
        showResultPlayer(done.video.location)
        viewModelScope.launch {
            // As with a photo (L-73): while the hub is open the meme goes there, one way to share with everyone, not two.
            val postsToHub = hubOpen().first()
            if (postsToHub || templateSharing(done.job.project).first()) updateState { it.copy(shareableProjectId = done.job.project.id, postsToHub = postsToHub) }
        }
        updateState {
            it.copy(
                phase = ExportPhase.Exported(done.video.location, done.video.durationUs, done.job.choice.resolution.label, done.video.savedTo),
                stopSheetOpen = false,
            )
        }
    }

    // One player per saved file, opened paused so its first frame sits behind the play disc.
    private fun showResultPlayer(location: String) {
        if (resultLocation == location) return
        resultPlayer?.close()
        val player = openResultPlayer(location)
        resultPlayer = player
        resultLocation = location
        updateState { it.copy(resultPlayer = player) }
    }

    private fun showFailure(job: ExportJob, error: ExportError) {
        loadFrame(job.project)
        updateState { it.copy(phase = ExportPhase.Failed(error, lowerResolution = null, spaceNeededBytes = EXPORT_HEADROOM_BYTES), stopSheetOpen = false) }
        if (error != ExportError.ENCODER && error != ExportError.STORAGE_FULL) return
        viewModelScope.launch {
            val canvas = PixelSize(job.project.canvas.widthPx, job.project.canvas.heightPx)
            val known = capabilities(canvas)
            // "Export at 720p": the next lower resolution the check allows for this canvas (spec → Failed: encoder).
            val lower = if (error == ExportError.ENCODER) lowerChoiceOf(known, job.choice) else null
            val needed = if (error == ExportError.STORAGE_FULL) spaceNeededBytes(known, job) else null
            updateState { state ->
                val failed = state.phase as? ExportPhase.Failed ?: return@updateState state
                state.copy(
                    phase = failed.copy(lowerResolution = lower?.resolution?.label, spaceNeededBytes = needed ?: failed.spaceNeededBytes),
                    retryChoice = lower,
                )
            }
        }
    }

    // What the failed choice needs free in total, for the storage screen (spec → Free space: the total, never what's missing).
    private fun spaceNeededBytes(known: ExportCapabilities, job: ExportJob): Long {
        val option = known.optionFor(job.choice) ?: return EXPORT_HEADROOM_BYTES
        val estimate = estimateExport(option, job.choice.resolution, job.project.videoLengthUs(), secondsPerMegapixelSecond = null)
        return exportSpaceNeededBytes(estimate, known.writesStraightToGallery)
    }

    private fun back() {
        if (state.value.exit != null) return
        when (state.value.phase) {
            // A back gesture can be accidental, and a long export is worth one question (spec → Back while exporting).
            // Once the job is Done only the ad (if due) is left: the file is saved, so there is nothing to stop.
            is ExportPhase.Exporting -> if (export.state.value !is ExportJobState.Done) updateState { it.copy(stopSheetOpen = true) }
            is ExportPhase.Exported, is ExportPhase.Failed -> leave(ExportExit.Editor)
        }
    }

    private fun leaveForAnother() {
        val job = (export.state.value as? ExportJobState.Done)?.job ?: return
        if (copying?.isActive == true || state.value.exit != null) return
        copying = viewModelScope.launch { leave(ExportExit.Another((makeAnother(job.project.id) as? MadeAnother.Opened)?.project)) }
    }

    private fun leave(exit: ExportExit) {
        // Left another way while the copy was being made: the copy goes.
        if (exit !is ExportExit.Another) copying?.cancel()
        export.dismiss()
        // The phase stays, so the screen doesn't change its look while it slides away.
        updateState { it.copy(exit = exit) }
    }

    // Back in front: the share row asks the phone again. A file that is not in Photos yet (access was refused, or the save failed) is saved now, which is how coming back from
    // Settings with access on turns the denied message into the normal pill (spec P7 adaptations, 2.1).
    private fun refreshAfterResume() {
        val exported = state.value.phase as? ExportPhase.Exported ?: return
        val file = SharedFile(exported.location, VIDEO_MIME)
        if (exported.savedTo == SavedTo.GALLERY || exported.savedTo == SavedTo.PHOTOS) return shareRow.refresh(file, afterResume = true)
        viewModelScope.launch {
            if (saveToGallery(file)) {
                updateState { current ->
                    val phase = current.phase as? ExportPhase.Exported
                    if (phase == null) current else current.copy(phase = phase.copy(savedTo = SavedTo.PHOTOS))
                }
            }
            shareRow.refresh(file, afterResume = true)
        }
    }

    private fun shareResult(target: ShareTarget, chooserTitle: String) {
        val file = savedFile() ?: return
        shareRow.open(target, file, chooserTitle)
    }

    private fun savedFile(): SharedFile? = (state.value.phase as? ExportPhase.Exported)?.let { SharedFile(it.location, VIDEO_MIME) }

    private fun retry(lower: Boolean) {
        val failed = export.state.value as? ExportJobState.Failed ?: return
        val choice = if (lower) state.value.retryChoice ?: return else failed.job.choice
        export.dismiss()
        export.start(failed.job.project, choice)
    }

    // The draft's first frame (spec → Exporting screen: "as the Drafts thumbnail"): the first main clip's first frame
    // from the timeline's thumbnail reader, placed as the clip sits on the canvas (P1-14 can reuse it).
    private fun loadFrame(project: Project) {
        if (frameLoadedFor == project.id) return
        frameLoadedFor = project.id
        val clip = project.video?.tracks.orEmpty().firstOrNull { it.kind == TrackKind.MAIN_VIDEO }?.items
            ?.filterIsInstance<MediaClip>()?.minByOrNull { it.startUs }
        val background = (project.canvas.background as? CanvasBackground.Solid)?.color?.argb
        val frame = ExportFrameUi(project.canvas.widthPx.toFloat() / project.canvas.heightPx, background, clipAspectOf(clip, project), picture = null)
        updateState { it.copy(frame = frame) }
        if (clip == null) return
        viewModelScope.launch {
            val reader = startThumbnails()
            val picture = try {
                (reader.thumbnail(clip.source, clip.trimInUs, FRAME_PICTURE_PX) as? Outcome.Success)?.value?.jpegBytes
            } finally {
                reader.close()
            }
            if (picture != null) updateState { it.copy(frame = it.frame?.copy(picture = picture)) }
        }
    }

    // The clip's shape on the canvas: its own when it's fitted, the canvas's when it fills (or its size is unknown).
    private fun clipAspectOf(clip: MediaClip?, project: Project): Float {
        val canvasAspect = project.canvas.widthPx.toFloat() / project.canvas.heightPx
        val size = clip?.source?.pixelSize ?: return canvasAspect
        return if (clip.fit == FrameFit.FILL) canvasAspect else size.widthPx.toFloat() / size.heightPx
    }

    private companion object {
        /** The square tile's side: sharp at the frame's size on the Exporting screen. */
        const val FRAME_PICTURE_PX = 720

        /** What the engine writes into the gallery. */
        const val VIDEO_MIME = "video/mp4"
    }
}

/** The next lower resolution than [failed]'s that works for this canvas, at its frame rate or the nearest below; null at 480p. */
internal fun lowerChoiceOf(capabilities: ExportCapabilities, failed: ExportChoice): ExportChoice? {
    val lower = ExportResolution.entries.filter { it < failed.resolution }.lastOrNull() ?: return null
    return capabilities.nearestAtOrBelow(ExportChoice(lower, failed.frameRate))?.takeIf { it.resolution < failed.resolution }
}

/** What the screen shows (spec P1-12 → States). */
@Immutable
data class ExportUiState(
    val phase: ExportPhase = ExportPhase.Exporting(percent = 0, secondsLeft = null),
    /** The draft's frame, shown on every phase; null until the export has been read. */
    val frame: ExportFrameUi? = null,
    /** "Stop exporting?" after back during an export. */
    val stopSheetOpen: Boolean = false,
    /** Ask for the notification permission now (once ever); the screen sends NotificationPermissionAsked. */
    val askNotificationPermission: Boolean = false,
    /** False on iOS: leaving Memix pauses the export, and the screen says so instead of "you can leave". */
    val keepsRunningWhenLeft: Boolean = true,
    /** The lower setting "Export at 720p" retries with. */
    val retryChoice: ExportChoice? = null,
    /** Plays the saved file on the Exported screen; null until the export is done. */
    val resultPlayer: ResultPlayer? = null,
    /** The share row of the Exported screen (P5-05). */
    val share: ShareRowUi = ShareRowUi(),
    /** The meme "Share as a template" (L-27) opens with; null hides it. */
    val shareableProjectId: String? = null,
    /** It is posted to the meme hub (L-75), not shared as a template. */
    val postsToHub: Boolean = false,
    /** Where the app goes now; the screen sends it to its caller once. Null while the screen stays. */
    val exit: ExportExit? = null,
)

sealed interface ExportPhase {
    /** [percent] 0–100; [secondsLeft] once known. */
    data class Exporting(val percent: Int, val secondsLeft: Long?) : ExportPhase

    /** The file at [location], [durationUs] long, at [resolutionLabel] ("1080p"); [savedTo] says whether it reached the gallery (iOS: Photos may be refused). */
    data class Exported(val location: String, val durationUs: Long, val resolutionLabel: String, val savedTo: SavedTo = SavedTo.GALLERY) : ExportPhase

    /**
     * Ended with [error]; [lowerResolution] ("720p") is offered after an encoder failure when the check allows one;
     * [spaceNeededBytes] is the total the failed export needs free, which Free up space asks the storage screen for.
     */
    data class Failed(val error: ExportError, val lowerResolution: String?, val spaceNeededBytes: Long) : ExportPhase
}

/** Where the screen goes when it's left. */
sealed interface ExportExit {
    /** × or back after the export, Back to editor, or a Cancel. */
    data object Editor : ExportExit

    /** Done. */
    data object Home : ExportExit

    /** Another like this (L-26): the editor with the copy in [project]; null when no copy could be made (a full phone), which opens Home with the Create sheet. */
    data class Another(val project: OpenedTemplate?) : ExportExit
}

/**
 * The meme's frame: the canvas's [aspectRatio], its background color ([backgroundArgb], null for blur, shown black)
 * and the first clip's first [picture] (a square JPEG, cropped to [pictureAspectRatio] as the clip sits on the canvas).
 */
@Immutable
data class ExportFrameUi(val aspectRatio: Float, val backgroundArgb: Long?, val pictureAspectRatio: Float, val picture: ByteArray?) {
    override fun equals(other: Any?): Boolean = other is ExportFrameUi && aspectRatio == other.aspectRatio &&
        backgroundArgb == other.backgroundArgb && pictureAspectRatio == other.pictureAspectRatio && picture === other.picture

    override fun hashCode(): Int = ((aspectRatio.hashCode() * HASH + backgroundArgb.hashCode()) * HASH + pictureAspectRatio.hashCode()) * HASH +
        (picture?.size ?: 0)

    private companion object {
        const val HASH = 31
    }
}

sealed interface ExportIntent {
    /** Cancel while exporting. */
    data object Cancel : ExportIntent

    /** System back or Escape. */
    data object Back : ExportIntent

    data object KeepExporting : ExportIntent

    /** Stop in "Stop exporting?". */
    data object Stop : ExportIntent

    /** × on the result, or Back to editor on a failure. */
    data object BackToEditor : ExportIntent

    data object Done : ExportIntent

    data object MakeAnother : ExportIntent

    /** A tile of the share row: opens [target] with the file; More opens the share sheet titled [chooserTitle]. */
    data class ShareTo(val target: ShareTarget, val chooserTitle: String) : ExportIntent

    /** The high-quality tip (L-18) was closed without opening the app. */
    data object CloseQualityTip : ExportIntent

    /** The Exported screen resumed: ask the phone again which share targets are installed. */
    data object RefreshShareTargets : ExportIntent

    data object TryAgain : ExportIntent

    /** "Export at 720p" after an encoder failure. */
    data object TryLower : ExportIntent

    data object NotificationPermissionAsked : ExportIntent

    /** Tap on the result: play once, or pause. */
    data object ToggleResultPlayback : ExportIntent

    /** The app left the screen: the result stops playing. */
    data object LeftScreen : ExportIntent
}
