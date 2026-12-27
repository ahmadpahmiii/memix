package app.memix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import app.memix.feature.stickers.StickerSheetAction
import app.memix.feature.photoeditor.PhotoEditorIntent
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.platform.services.DocumentKind
import app.memix.platform.services.rememberDocumentPickerLauncher

/**
 * The video editor's file picker for Add from your files (P4-12a): opens the system document picker each time [request] changes to a new number, and tells the editor
 * what was picked (or that nothing was, or that no picker exists). Registered at the same place every time, so a result that comes after Android restarted the app behind
 * the picker still arrives.
 */
@Composable
internal fun StickerFilePicker(request: Int, onIntent: (VideoEditorIntent) -> Unit) {
    val currentOnIntent by rememberUpdatedState(onIntent)
    val picker = rememberDocumentPickerLauncher(DocumentKind.STICKER) { origin -> currentOnIntent(VideoEditorIntent.StickerSheet(StickerSheetAction.FilePicked(origin))) }
    LaunchedEffect(request) {
        if (request > 0 && !picker.launch()) currentOnIntent(VideoEditorIntent.StickerSheet(StickerSheetAction.PickerUnavailable))
    }
}

/** The photo editor's Add from your files (P4-12b): the same system picker as [StickerFilePicker], answering the photo editor. */
@Composable
internal fun PhotoStickerFilePicker(request: Int, onIntent: (PhotoEditorIntent) -> Unit) {
    val currentOnIntent by rememberUpdatedState(onIntent)
    val picker = rememberDocumentPickerLauncher(DocumentKind.STICKER) { origin -> currentOnIntent(PhotoEditorIntent.StickerSheet(StickerSheetAction.FilePicked(origin))) }
    LaunchedEffect(request) {
        if (request > 0 && !picker.launch()) currentOnIntent(PhotoEditorIntent.StickerSheet(StickerSheetAction.PickerUnavailable))
    }
}
