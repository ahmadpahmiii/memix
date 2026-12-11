package app.memix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.template.SlotMedia
import app.memix.feature.templates.TemplateIntent
import app.memix.feature.templates.TemplatePickRequest
import app.memix.platform.services.PickerMedia
import app.memix.platform.services.rememberMediaPickerLauncher

/**
 * The Template screen's system pickers (P4-05b): one item per slot, a picture, a video or either as the slot allows. Keeps the slot
 * the open picker is for, saved with the screen, so the result goes back to that slot ([TemplateIntent.MediaPicked]) even after
 * Android restarted the app behind the picker. Call it unconditionally in the screen's destination.
 */
@Composable
internal fun TemplatePickers(request: TemplatePickRequest?, onIntent: (TemplateIntent) -> Unit) {
    val currentOnIntent by rememberUpdatedState(onIntent)
    val openSlot = rememberSaveable { mutableStateOf<String?>(null) }
    val onPicked: (List<MediaOrigin>) -> Unit = { picked ->
        val slotId = openSlot.value
        openSlot.value = null
        if (slotId != null) currentOnIntent(TemplateIntent.MediaPicked(slotId, picked))
    }
    val anyPicker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.IMAGES_AND_VIDEOS, onPicked)
    val photoPicker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.IMAGES_ONLY, onPicked)
    val videoPicker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.VIDEOS_ONLY, onPicked)
    LaunchedEffect(request) {
        val wanted = request ?: return@LaunchedEffect
        openSlot.value = wanted.slotId
        val picker = when (wanted.accepts) {
            SlotMedia.ANY -> anyPicker
            SlotMedia.PHOTO -> photoPicker
            SlotMedia.VIDEO -> videoPicker
        }
        if (picker.launch()) {
            currentOnIntent(TemplateIntent.PickerOpened)
        } else {
            openSlot.value = null
            currentOnIntent(TemplateIntent.PickerUnavailable)
        }
    }
}
