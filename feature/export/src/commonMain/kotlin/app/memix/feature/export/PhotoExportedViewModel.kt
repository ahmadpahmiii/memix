package app.memix.feature.export

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.ads.PrepareInterstitialUseCase
import app.memix.core.domain.ads.ShowInterstitialAfterExportUseCase
import app.memix.core.domain.photo.ExportPhotoUseCase
import app.memix.core.domain.photo.PhotoExportState
import app.memix.core.domain.share.ListShareOptionsUseCase
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.ShareToTargetUseCase
import app.memix.core.domain.share.SharedFile
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.launch

/**
 * The photo Exported screen (spec docs/ux/specs/P2-08-photo-export.md → Exported screen): shows the picture the export saved,
 * with its share row, Make another and Done. It follows the app-scope [ExportPhotoUseCase] and never changes the draft.
 */
class PhotoExportedViewModel(
    private val export: ExportPhotoUseCase,
    listShareOptions: ListShareOptionsUseCase,
    shareToTarget: ShareToTargetUseCase,
    private val showInterstitial: ShowInterstitialAfterExportUseCase,
    private val prepareInterstitial: PrepareInterstitialUseCase,
) : MemixViewModel<PhotoExportedUiState, PhotoExportedIntent>(PhotoExportedUiState()) {
    private val shareRow = ShareRowController(viewModelScope, listShareOptions, shareToTarget) { change -> updateState { it.copy(share = change(it.share)) } }

    init {
        viewModelScope.launch { export.state.collect(::show) }
    }

    override fun onIntent(intent: PhotoExportedIntent) {
        when (intent) {
            PhotoExportedIntent.BackToEditor -> leave(ExportExit.EDITOR)
            PhotoExportedIntent.Back -> leave(ExportExit.EDITOR)
            PhotoExportedIntent.Done -> leave(ExportExit.HOME)
            PhotoExportedIntent.MakeAnother -> leave(ExportExit.MAKE_ANOTHER)
            is PhotoExportedIntent.ShareTo -> shareResult(intent.target, intent.chooserTitle)
            PhotoExportedIntent.RefreshShareTargets -> savedFile()?.let { shareRow.refresh(it, afterResume = true) }
        }
    }

    private fun show(exportState: PhotoExportState) {
        when (exportState) {
            is PhotoExportState.Saved -> revealAfterInterstitial(exportState)
            // Nothing saved to show (the app came back with no export): back to where it was.
            PhotoExportState.Idle -> if (this.state.value.exit == null && this.state.value.picture == null) updateState { it.copy(exit = ExportExit.EDITOR) }
            is PhotoExportState.Running, is PhotoExportState.Copied, is PhotoExportState.Failed, is PhotoExportState.Cancelled -> Unit
        }
    }

    // The one place between the save and the Exported screen (P5-03): the screen holds back its picture while an interstitial that is
    // due comes up over it. A Copy never gets here (the person is about to switch to a chat app), though it counts as an export.
    private fun revealAfterInterstitial(saved: PhotoExportState.Saved) {
        val photo = saved.photo
        // The picture is known now, so the screen can decode it while an ad is up; it is shown (faded in) when the ad closes.
        updateState { it.copy(picture = SavedPictureUi(photo.location, photo.format, photo.pixelSize.widthPx, photo.pixelSize.heightPx), revealed = false) }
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

    private fun leave(exit: ExportExit) {
        if (state.value.exit != null) return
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
    /** False while an interstitial is up over the screen: the picture is decoded but nothing is drawn, announced or focused until it closes. */
    val revealed: Boolean = false,
    /** The share row (P5-05). */
    val share: ShareRowUi = ShareRowUi(),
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

    /** The Exported screen resumed: ask the phone again which share targets are installed. */
    data object RefreshShareTargets : PhotoExportedIntent
}
