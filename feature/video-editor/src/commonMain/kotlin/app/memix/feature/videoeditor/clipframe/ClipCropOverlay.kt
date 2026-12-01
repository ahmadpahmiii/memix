package app.memix.feature.videoeditor.clipframe

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixTheme
import app.memix.core.ui.crop.CropScreen
import app.memix.feature.videoeditor.ClipCropUi
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.crop_title
import org.jetbrains.compose.resources.stringResource

/**
 * The Crop screen of the selected clip (spec P4-16 → The Crop screen for a clip): the photo editor's own screen over the whole editor, with no Straighten, 200 ms slide
 * up (120 ms fade with reduce motion). It opens at once and its picture area is a still `surface-raised` until the clip's frame is read, so a tap never waits.
 * Done applies one step; Close, system back and Escape leave everything as it was.
 */
@Composable
internal fun ClipCropOverlay(crop: ClipCropUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = MemixTheme.reduceMotion
    // The last crop shown, so the slide-out still has a picture to draw.
    val shown = remember { ShownCrop() }
    if (crop != null) shown.value = crop
    AnimatedVisibility(
        visible = crop != null,
        modifier = modifier,
        enter = if (reduceMotion) fadeIn(tween(MemixMotion.durationPress)) else slideInVertically(tween(MemixMotion.durationSheet)) { it },
        exit = if (reduceMotion) fadeOut(tween(MemixMotion.durationPress)) else slideOutVertically(tween(MemixMotion.durationSheet)) { it },
    ) {
        val current = shown.value ?: return@AnimatedVisibility
        val title = stringResource(UiRes.string.crop_title)
        Box(
            Modifier
                .fillMaxSize()
                .semantics { paneTitle = title }
                // Escape does what Close does; system back is the editor's own (it closes this screen first).
                .onPreviewKeyEvent { event ->
                    val closes = event.key == Key.Escape
                    if (closes && event.type == KeyEventType.KeyUp) onIntent(VideoEditorIntent.CropClosed)
                    closes
                },
        ) {
            CropScreen(
                picture = current.picture,
                pictureSize = current.pictureSize,
                initial = current.initial,
                canvasAspect = current.canvasAspect,
                onDone = { onIntent(VideoEditorIntent.CropDone(it)) },
                onClose = { onIntent(VideoEditorIntent.CropClosed) },
                showStraighten = false,
            )
        }
    }
}

private class ShownCrop {
    var value: ClipCropUi? = null
}
