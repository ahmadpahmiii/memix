package app.memix.feature.export

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.ads.PrepareInterstitialUseCase
import app.memix.core.domain.ads.ShowInterstitialAfterExportUseCase
import app.memix.core.domain.community.ObserveTemplateSharingUseCase
import app.memix.core.domain.hub.HubOpenUseCase
import app.memix.core.domain.photo.ExportPhotoUseCase
import app.memix.core.domain.photo.PhotoExportState
import app.memix.core.domain.share.ListShareOptionsUseCase
import app.memix.core.domain.share.SaveToGalleryUseCase
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.ShareToTargetUseCase
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.ShowQualityTipUseCase
import app.memix.core.domain.template.MadeAnother
import app.memix.core.domain.template.MakeAnotherUseCase
import app.memix.core.domain.video.SavedTo
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.ui.MemixViewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The photo Exported screen (spec docs/ux/specs/P2-08-photo-export.md → Exported screen): shows the picture the export saved,
 * with its share row, Make another and Done. It follows the app-scope [ExportPhotoUseCase] and never changes the draft.
 */
class PhotoExportedViewModel(
    private val export: ExportPhotoUseCase,
    listShareOptions: ListShareOptionsUseCase,
    shareToTarget: ShareToTargetUseCase,
    showQualityTip: ShowQualityTipUseCase,
    private val showInterstitial: ShowInterstitialAfterExportUseCase,
    private val prepareInterstitial: PrepareInterstitialUseCase,
    private val saveToGallery: SaveToGalleryUseCase,
    private val makeAnother: MakeAnotherUseCase,
    private val templateSharing: ObserveTemplateSharingUseCase,
    private val hubOpen: HubOpenUseCase,
) : MemixViewModel<PhotoExportedUiState, PhotoExportedIntent>(PhotoExportedUiState()) {
    private val shareRow = ShareRowController(viewModelScope, listShareOptions, shareToTarget, showQualityTip) { change -> updateState { it.copy(share = change(it.share)) } }

    init {
        viewModelScope.launch { export.state.collect(::show) }
    }

    override fun onIntent(intent: PhotoExportedIntent) {
        when (intent) {
            PhotoExportedIntent.BackToEditor -> leave(ExportExit.Editor)
            PhotoExportedIntent.Back -> leave(ExportExit.Editor)
            PhotoExportedIntent.Done -> leave(ExportExit.Home)
            PhotoExportedIntent.MakeAnother -> leaveForAnother()
            is PhotoExportedIntent.ShareTo -> shareResult(intent.target, intent.chooserTitle)
            PhotoExportedIntent.CloseQualityTip -> shareRow.closeQualityTip()
            PhotoExportedIntent.RefreshShareTargets -> refreshAfterResume()
            PhotoExportedIntent.TryAgain -> trySavingAgain()
        }
    }

    private fun show(exportState: PhotoExportState) {
        when (exportState) {
            is PhotoExportState.Saved -> revealAfterInterstitial(exportState)
            // Nothing saved to show (the app came back with no export): back to where it was.
            PhotoExportState.Idle -> if (this.state.value.exit == null && this.state.value.picture == null) updateState { it.copy(exit = ExportExit.Editor) }
            is PhotoExportState.Running, is PhotoExportState.Copied, is PhotoExportState.Failed, is PhotoExportState.Cancelled -> Unit
        }
    }

    // The one place between the save and the Exported screen (P5-03): the screen holds back its picture while an interstitial that is
    // due comes up over it. A Copy never gets here (the person is about to switch to a chat app), though it counts as an export.
    private fun revealAfterInterstitial(saved: PhotoExportState.Saved) {
        val photo = saved.photo
        // The picture is known now, so the screen can decode it while an ad is up; it is shown (faded in) when the ad closes.
        updateState { it.copy(picture = SavedPictureUi(photo.location, photo.format, photo.pixelSize.widthPx, photo.pixelSize.heightPx), savedTo = photo.savedTo, revealed = false) }
        shareRow.moreOnly = !photo.savedTo.isInPhotosOrGallery()
        viewModelScope.launch {
            // While the hub is open a photo goes there, from where others can use it as a template too (L-73): one way to share with everyone, not two.
            val postsToHub = hubOpen().first()
            if (postsToHub || templateSharing(saved.job.project).first()) updateState { it.copy(shareableProjectId = saved.job.project.id, postsToHub = postsToHub) }
        }
        // Asked now so the row is complete when the picture appears.
        savedFile()?.let(shareRow::refresh)
        viewModelScope.launch {
            try {
                showInterstitial(afterRewardedExport = !saved.job.watermark)
            } finally {
                updateState { it.copy(revealed = true) }
            }
            prepareInterstitial()
        }
    }

    // Back in front: the share row asks the phone again. A picture that Photos refused is saved now when access is on (coming back from Settings turns the message into the
    // pill, spec P7-09-photo-exported-ios.md → Photos refused); a failed save waits for Try again, because Settings can't have fixed it.
    private fun refreshAfterResume() {
        val file = savedFile() ?: return
        if (state.value.savedTo != SavedTo.NOT_SAVED) return shareRow.refresh(file, afterResume = true)
        if (resaving?.isActive == true) return
        resaving = viewModelScope.launch {
            if (saveAgain(file)) {
                markSaved()
            } else if (!saveToGallery.isAccessRefused()) {
                // Access is on now but the save still fails (a nearly full phone): Settings can't help, so the screen leaves the "allow in Settings" dead end for Try again.
                updateState { it.copy(savedTo = SavedTo.SAVE_FAILED) }
            }
            shareRow.refresh(file, afterResume = true)
        }
    }

    private var resaving: Job? = null

    // A save that throws is a save that failed: the screen keeps its state and nothing crashes.
    private suspend fun saveAgain(file: SharedFile): Boolean = try {
        saveToGallery(file)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    // Saves the same kept file again, with no render (spec → Save failed). A second failure leaves the same state and the button works again.
    private fun trySavingAgain() {
        val file = savedFile() ?: return
        if (state.value.savedTo != SavedTo.SAVE_FAILED || state.value.saving) return
        updateState { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                if (saveAgain(file)) markSaved()
            } finally {
                updateState { it.copy(saving = false) }
            }
            shareRow.refresh(file)
        }
    }

    private fun markSaved() {
        shareRow.moreOnly = false
        updateState { it.copy(savedTo = SavedTo.PHOTOS) }
    }

    private fun SavedTo.isInPhotosOrGallery() = this == SavedTo.GALLERY || this == SavedTo.PHOTOS

    private fun leaveForAnother() {
        val job = (export.state.value as? PhotoExportState.Saved)?.job ?: return
        if (copying?.isActive == true || state.value.exit != null) return
        copying = viewModelScope.launch { leave(ExportExit.Another((makeAnother(job.project.id) as? MadeAnother.Opened)?.project)) }
    }

    private var copying: Job? = null

    private fun leave(exit: ExportExit) {
        if (state.value.exit != null) return
        // Left another way while the copy was being made: the copy goes.
        if (exit !is ExportExit.Another) copying?.cancel()
        export.dismiss()
        // The picture stays, so the screen doesn't change its look while it slides away.
        updateState { it.copy(exit = exit) }
    }

    private fun shareResult(target: ShareTarget, chooserTitle: String) {
        val file = savedFile() ?: return
        shareRow.open(target, file, chooserTitle)
    }

    private fun savedFile(): SharedFile? = state.value.picture?.let { SharedFile(it.location, it.format.mimeType) }
}

/** What the photo Exported screen shows. */
@Immutable
data class PhotoExportedUiState(
    val picture: SavedPictureUi? = null,
    /** Where the picture went (spec P7-09-photo-exported-ios.md): the pill when saved, the refused or failed message otherwise. Android: always the gallery. */
    val savedTo: SavedTo = SavedTo.GALLERY,
    /** Try again is saving the kept file: its button is busy. */
    val saving: Boolean = false,
    /** False while an interstitial is up over the screen: the picture is decoded but nothing is drawn, announced or focused until it closes. */
    val revealed: Boolean = false,
    /** The share row (P5-05). */
    val share: ShareRowUi = ShareRowUi(),
    /** The meme "Share as a template" (L-27) opens with; null hides it. */
    val shareableProjectId: String? = null,
    /** It is posted to the meme hub (L-73), not shared as a template. */
    val postsToHub: Boolean = false,
    /** Where the app goes now; the screen sends it to its caller once. Null while the screen stays. */
    val exit: ExportExit? = null,
)

/** The saved picture: where it is, its [format] and its size in pixels. */
@Immutable
data class SavedPictureUi(val location: String, val format: PhotoExportFormat, val widthPx: Int, val heightPx: Int) {
    val aspectRatio: Float get() = widthPx.toFloat() / heightPx
}

sealed interface PhotoExportedIntent {
    /** × on the screen. */
    data object BackToEditor : PhotoExportedIntent

    /** System back or Escape: the file is already saved, so back to the editor. */
    data object Back : PhotoExportedIntent

    data object Done : PhotoExportedIntent

    data object MakeAnother : PhotoExportedIntent

    /** A tile of the share row: opens [target] with the picture; More opens the share sheet titled [chooserTitle]. */
    data class ShareTo(val target: ShareTarget, val chooserTitle: String) : PhotoExportedIntent

    /** The high-quality tip (L-18) was closed without opening the app. */
    data object CloseQualityTip : PhotoExportedIntent

    /** Try again (iOS, the save to Photos failed): saves the kept file again. */
    data object TryAgain : PhotoExportedIntent

    /** The Exported screen resumed: ask the phone again which share targets are installed. */
    data object RefreshShareTargets : PhotoExportedIntent
}
