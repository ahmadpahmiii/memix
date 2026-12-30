package app.memix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import app.memix.core.domain.media.MAX_ITEMS_PER_PICK
import app.memix.core.domain.project.MediaPlace
import app.memix.core.model.project.CountdownCatalog
import app.memix.core.model.project.MediaOrigin
import app.memix.feature.videoeditor.MediaPickRequest
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.platform.services.PickerMedia
import app.memix.platform.services.rememberMediaPickerLauncher

/**
 * The video editor's system pickers (P1-16, P2-12, P4-01b): up to 35 items for Add media, one for Replace and for an overlay, one image for the canvas background. Opens the one
 * [request] asks for and keeps that request while the picker is open, saved with the screen, so the result goes back
 * to the editor with what it was for ([VideoEditorIntent.MediaPicked]) even after Android restarted the app behind the
 * picker. Call it unconditionally in the editor's destination: a result after a restart reaches only a picker
 * registered at the same place.
 */
@Composable
internal fun EditorMediaPickers(request: MediaPickRequest?, onIntent: (VideoEditorIntent) -> Unit) {
    val currentOnIntent by rememberUpdatedState(onIntent)
    val openRequest = rememberSaveable(stateSaver = MediaPickRequestSaver) { mutableStateOf<MediaPickRequest?>(null) }
    val onPicked: (List<MediaOrigin>) -> Unit = { picked ->
        val opened = openRequest.value
        openRequest.value = null
        if (opened != null) currentOnIntent(VideoEditorIntent.MediaPicked(opened, picked))
    }
    val addPicker = rememberMediaPickerLauncher(MAX_ITEMS_PER_PICK, PickerMedia.IMAGES_AND_VIDEOS, onPicked)
    val countdownPicker = rememberMediaPickerLauncher(CountdownCatalog.MAX_CLIPS, PickerMedia.IMAGES_AND_VIDEOS, onPicked)
    val replacePicker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.IMAGES_AND_VIDEOS, onPicked)
    // The canvas background is a picture: no videos (P2-12).
    val backgroundPicker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.IMAGES_ONLY, onPicked)
    LaunchedEffect(request) {
        val wanted = request ?: return@LaunchedEffect
        openRequest.value = wanted
        val picker = when (wanted) {
            is MediaPickRequest.Add, MediaPickRequest.AutoCut -> addPicker
            MediaPickRequest.Countdown -> countdownPicker
            is MediaPickRequest.Replace -> replacePicker
            MediaPickRequest.Background -> backgroundPicker
            is MediaPickRequest.Overlay, is MediaPickRequest.Reaction -> replacePicker
        }
        if (picker.launch()) {
            currentOnIntent(VideoEditorIntent.PickerOpened)
        } else {
            openRequest.value = null
            currentOnIntent(VideoEditorIntent.PickerUnavailable)
        }
    }
}

/** Saves a request as a short list of plain values: its kind, then the time or the clip id. */
private val MediaPickRequestSaver = Saver<MediaPickRequest?, List<Any>>(
    save = { request ->
        when (request) {
            null -> emptyList()
            MediaPickRequest.Background -> listOf(KIND_BACKGROUND)
            MediaPickRequest.Countdown -> listOf(KIND_COUNTDOWN)
            MediaPickRequest.AutoCut -> listOf(KIND_AUTO_CUT)
            is MediaPickRequest.Overlay -> listOf(KIND_OVERLAY, request.atUs)
            is MediaPickRequest.Reaction -> listOf(KIND_REACTION, request.atUs)
            is MediaPickRequest.Replace -> listOf(KIND_REPLACE, request.itemId)
            is MediaPickRequest.Add -> when (val place = request.place) {
                is MediaPlace.AfterClipAt -> listOf(KIND_AFTER_CLIP, place.atUs)
                MediaPlace.End -> listOf(KIND_END)
            }
        }
    },
    restore = { saved ->
        when (saved.firstOrNull()) {
            KIND_REPLACE -> MediaPickRequest.Replace(saved[1] as String)
            KIND_AFTER_CLIP -> MediaPickRequest.Add(MediaPlace.AfterClipAt(saved[1] as Long))
            KIND_END -> MediaPickRequest.Add(MediaPlace.End)
            KIND_BACKGROUND -> MediaPickRequest.Background
            KIND_COUNTDOWN -> MediaPickRequest.Countdown
            KIND_AUTO_CUT -> MediaPickRequest.AutoCut
            KIND_OVERLAY -> MediaPickRequest.Overlay(saved[1] as Long)
            KIND_REACTION -> MediaPickRequest.Reaction(saved[1] as Long)
            else -> null
        }
    },
)

private const val KIND_REPLACE = "replace"
private const val KIND_AFTER_CLIP = "after"
private const val KIND_END = "end"
private const val KIND_BACKGROUND = "background"
private const val KIND_COUNTDOWN = "countdown"
private const val KIND_AUTO_CUT = "auto_cut"
private const val KIND_OVERLAY = "overlay"
private const val KIND_REACTION = "reaction"
