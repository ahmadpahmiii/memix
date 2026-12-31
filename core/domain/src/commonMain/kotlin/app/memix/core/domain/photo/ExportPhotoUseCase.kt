package app.memix.core.domain.photo

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Logger
import app.memix.core.domain.ads.WatermarkReward
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.project.MemeStarts
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.ExportPreferences
import app.memix.core.domain.video.SavedTo
import app.memix.core.model.project.PhotoExportCatalog
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The one photo export at a time (spec docs/ux/specs/P2-08-photo-export.md): Save to gallery or Copy, in the app's scope so
 * it survives a rotation and the user leaving Memix, and ends as Saved, Copied, Failed or Cancelled with the analytics
 * events. Closing the sheet while it works calls [cancel]. Not a foreground service: a photo takes a second or two.
 *
 * Main thread only for every call; the rendering runs on the renderer's own threads. The project is the copy taken at
 * the tap, so the file matches what the user saw.
 */
class ExportPhotoUseCase(
    private val renderer: PhotoRenderer,
    private val clipboard: PictureClipboard,
    private val preferences: PhotoExportPreferences,
    private val exportPreferences: ExportPreferences,
    private val reward: WatermarkReward,
    private val analytics: Analytics,
    private val memeStarts: MemeStarts,
    private val logger: Logger,
    private val appScope: CoroutineScope,
    private val mainDispatcher: CoroutineDispatcher,
) {
    private val mutableState = MutableStateFlow<PhotoExportState>(PhotoExportState.Idle)

    /** The export now, or how the last one ended until [dismiss]. */
    val state: StateFlow<PhotoExportState> = mutableState.asStateFlow()

    private var running: Job? = null

    // Once the picture is written, a late cancel is too late: the file is in the gallery or on the clipboard's way, so the export
    // ends as Saved or Copied instead of showing Cancelled over a picture that exists.
    private var pictureWritten = false

    /** Whether a Save adds the picture to Photos (iOS), which the Export sheet's button says. */
    val savesToPhotos: Boolean get() = renderer.savesToPhotos

    /** Whether the phone shows its own confirmation after a copy (no toast from the app then). */
    val clipboardConfirmsItself: Boolean get() = clipboard.confirmsCopyItself

    /**
     * Starts [action] on [project] with [settings]. False when an export is already running. A rewarded-ad reward it can claim (P5-02) makes
     * this one Save or Copy go out without the mark and is spent when it succeeds; a failed or cancelled one gives the claim back.
     */
    fun start(project: Project, settings: PhotoExportSettings, action: PhotoExportAction): Boolean {
        if (state.value is PhotoExportState.Running) return false
        // A GIF has no Copy: clipboard GIFs are patchy across chat apps, so Share on the Exported screen is the route (spec P4-12 → Export: GIF).
        if (settings.format == PhotoExportFormat.GIF && action == PhotoExportAction.COPY) return false
        val job = PhotoExportJob(project, settings, action, watermark = !reward.claim())
        val quality = settings.quality.takeIf { settings.format == PhotoExportFormat.JPG }
        analytics.log(AnalyticsEvent.PhotoExportStart(settings.format, settings.shortSidePx, action, quality, job.gifLengthSeconds()))
        pictureWritten = false
        mutableState.value = PhotoExportState.Running(job)
        appScope.launch(mainDispatcher) { preferences.saveLastSettings(settings) }
        running = appScope.launch(mainDispatcher) { run(job) }
        return true
    }

    /** Close, the scrim or back while working: stops at once; the partial file is deleted by the renderer. */
    fun cancel() {
        val now = state.value as? PhotoExportState.Running ?: return
        if (pictureWritten) return
        running?.cancel()
        running = null
        // A GIF knows how far it got; a JPG or PNG takes a second and says 0.
        analytics.log(AnalyticsEvent.ExportCancel(ProjectType.PHOTO, progress = ((now.progress ?: 0f) * PERCENT).toInt()))
        if (!now.job.watermark) reward.release()
        mutableState.value = PhotoExportState.Cancelled(now.job)
    }

    /** The screen showed how the export ended: back to idle. */
    fun dismiss() {
        if (state.value !is PhotoExportState.Running) mutableState.value = PhotoExportState.Idle
    }

    private var oldCopiesDeleted = false

    /**
     * At start-up: deletes the clipboard copies and unfinished gallery items earlier runs left. Once per process, and never
     * while an export runs: the screen calls it from a composition that a rotation starts again, and that must not delete
     * the picture being written or the copy the clipboard points to.
     */
    suspend fun deleteOldCopies() {
        if (oldCopiesDeleted || state.value is PhotoExportState.Running) return
        oldCopiesDeleted = true
        renderer.deleteOldCopies()
    }

    private suspend fun run(job: PhotoExportJob) {
        val started = TimeSource.Monotonic.markNow()
        val destination = if (job.action == PhotoExportAction.SAVE) PhotoDestination.GALLERY else PhotoDestination.CLIPBOARD_FILE
        // A cancel throws out of here; cancel() has already said how it ended, and the renderer has deleted the partial file.
        val outcome = renderer.render(job.project, PhotoRenderRequest(job.settings, destination, job.watermark)) { progress ->
            // Only a GIF reports (a JPG or PNG takes a second): the bar is determinate, and never goes backward.
            // An atomic update, so a late tick can never overwrite Cancelled, Saved or Failed.
            mutableState.update { now -> if (now is PhotoExportState.Running && now.job === job && progress > (now.progress ?: 0f)) now.copy(progress = progress) else now }
        }
        pictureWritten = true
        running = null
        when (outcome) {
            is PhotoRenderOutcome.Failed -> fail(job, outcome.error)
            is PhotoRenderOutcome.Done -> finish(job, outcome.photo, started.elapsedNow().inWholeMilliseconds)
        }
    }

    private suspend fun finish(job: PhotoExportJob, photo: RenderedPhoto, tookMs: Long) {
        if (job.action == PhotoExportAction.COPY && !clipboard.copyPicture(photo.location, photo.format.mimeType)) {
            return fail(job, ExportError.UNKNOWN)
        }
        // The picture is out: a Copy that failed above keeps the reward, a Save or Copy that got here used it.
        if (!job.watermark) reward.spend()
        logEstimateAgainstActual(job, photo, tookMs)
        analytics.log(completeEventOf(job, photo, tookMs))
        // The picture is made but Photos failed to save it (access was on): `export_fail` with its own code. A refusal (access off) is the user's setting, not a failure.
        if (photo.savedTo == SavedTo.SAVE_FAILED) analytics.log(AnalyticsEvent.ExportFail(ProjectType.PHOTO, SAVE_FAILED_CODE))
        learnedRateOf(job, photo)?.let { preferences.saveMeasuredMbPerMegapixel(photo.format, job.settings.quality, it) }
        // Saves and copies count alike, photo and video together, toward P5-03's "1 interstitial per 3 exports"; no ad shows here.
        exportPreferences.countFinishedExport()
        mutableState.value = if (job.action == PhotoExportAction.SAVE) PhotoExportState.Saved(job, photo) else PhotoExportState.Copied(job, photo)
    }

    private fun completeEventOf(job: PhotoExportJob, photo: RenderedPhoto, tookMs: Long): AnalyticsEvent {
        val isGif = photo.format == PhotoExportFormat.GIF
        return AnalyticsEvent.ExportComplete(
            editor = ProjectType.PHOTO,
            timeMs = tookMs,
            sizeMb = photo.sizeBytes / BYTES_PER_MB,
            format = photo.format.eventValue,
            resolution = job.settings.shortSidePx.takeIf { isGif },
            lengthSeconds = job.gifLengthSeconds().takeIf { isGif },
            story = memeStarts.storyOf(job.project),
        )
    }

    // The megabytes per megapixel this file teaches: a GIF's per megapixel it coded, the others' per megapixel of output.
    private fun learnedRateOf(job: PhotoExportJob, photo: RenderedPhoto): Double? {
        if (photo.format != PhotoExportFormat.GIF) return measuredMbPerMegapixel(photo.sizeBytes, photo.pixelSize)
        val plan = job.project.gifPlan() ?: return null
        return measuredGifMbPerCodedMegapixel(photo.sizeBytes, plan, photo.pixelSize)
    }

    // So the table in design/tokens.json can be tuned (spec → Estimate).
    private suspend fun logEstimateAgainstActual(job: PhotoExportJob, photo: RenderedPhoto, tookMs: Long) {
        val measured = preferences.measuredMbPerMegapixel(photo.format, job.settings.quality)
        val plan = job.project.gifPlan()
        val estimate = if (photo.format == PhotoExportFormat.GIF && plan != null) estimateGifBytes(plan, photo.pixelSize, measured) else estimatePhotoBytes(photo.format, job.settings.quality, photo.pixelSize, measured)
        logger.debug(
            TAG,
            "${job.action.eventValue}: ${photo.format.label} q${job.settings.quality} ${photo.pixelSize.widthPx} x ${photo.pixelSize.heightPx}, " +
                "estimate $estimate bytes, actual ${photo.sizeBytes} bytes, $tookMs ms",
        )
    }

    private fun fail(job: PhotoExportJob, error: ExportError) {
        if (!job.watermark) reward.release()
        analytics.log(AnalyticsEvent.ExportFail(ProjectType.PHOTO, error.eventValue))
        mutableState.value = PhotoExportState.Failed(job, error)
    }

    private companion object {
        const val TAG = "MemixPhotoExport"

        /** `export_fail` `error_code` of a save to Photos that failed after a good render (iOS); not an [ExportError], which every screen maps to its own copy. */
        const val SAVE_FAILED_CODE = "save_failed"
        const val BYTES_PER_MB = 1_000_000.0
        const val PERCENT = 100
    }
}

/** What one export was asked to make: the draft as it was at the tap, with the settings and the action. [watermark] false: it holds the rewarded ad's reward (P5-02). */
data class PhotoExportJob(val project: Project, val settings: PhotoExportSettings, val action: PhotoExportAction, val watermark: Boolean = true) {
    /** The GIF's length in whole seconds for the analytics events; null for JPG and PNG. */
    fun gifLengthSeconds(): Long? = if (settings.format == PhotoExportFormat.GIF) project.gifPlan()?.let { (it.lengthUs + HALF_SECOND_US) / MICROS_PER_SECOND } else null

    private companion object {
        const val HALF_SECOND_US = 500_000L
        const val MICROS_PER_SECOND = 1_000_000L
    }
}

/** Where the photo export stands (spec P2-08 → States). */
sealed interface PhotoExportState {
    data object Idle : PhotoExportState

    /** [progress] 0 to 1 while a GIF is made (the bar is determinate); null for a JPG or PNG, which take a second. */
    data class Running(val job: PhotoExportJob, val progress: Float? = null) : PhotoExportState

    /** In the gallery: the Exported screen shows [photo]. */
    data class Saved(val job: PhotoExportJob, val photo: RenderedPhoto) : PhotoExportState

    /** On the clipboard. */
    data class Copied(val job: PhotoExportJob, val photo: RenderedPhoto) : PhotoExportState

    data class Failed(val job: PhotoExportJob, val error: ExportError) : PhotoExportState

    data class Cancelled(val job: PhotoExportJob) : PhotoExportState
}

/** The sheet's remembered settings, learned sizes and free space (spec P2-08 → Defaults, Estimate, Free space). Main-safe. */
class PhotoExportSheetFactsUseCase(
    private val preferences: PhotoExportPreferences,
    private val mediaFiles: MediaFiles,
) {
    /** The last settings, or JPG 90 at 1080 the first time; a remembered quality is pulled onto the slider's grid. */
    suspend fun lastSettings(): PhotoExportSettings {
        val last = preferences.lastSettings()
        val format = last?.format ?: PhotoExportCatalog.DEFAULT_FORMAT
        return PhotoExportSettings(
            format = format,
            quality = PhotoExportCatalog.snappedQuality(last?.quality ?: PhotoExportCatalog.DEFAULT_QUALITY),
            shortSidePx = last?.shortSidePx?.takeIf { it in PhotoExportCatalog.shortSidesFor(format) } ?: PhotoExportCatalog.defaultShortSideFor(format),
        )
    }

    suspend fun measuredMbPerMegapixel(settings: PhotoExportSettings): Double? = preferences.measuredMbPerMegapixel(settings.format, settings.quality)

    /** Bytes the app could still write. */
    suspend fun freeBytes(): Long = mediaFiles.allocatableBytes()
}
