package app.memix.feature.photoeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.PhotoCatalog
import app.memix.core.ui.look.FilterThumbnails
import app.memix.core.ui.panels.BackgroundActions
import app.memix.core.ui.panels.BackgroundGroup
import app.memix.core.ui.panels.BackgroundUi
import app.memix.core.ui.panels.toUi
import app.memix.core.ui.scene.SceneThumbnails
import app.memix.core.ui.text.StyleActions
import app.memix.core.ui.text.StylePanel
import app.memix.core.ui.text.TextSlider
import app.memix.core.ui.panels.CanvasRatioRow
import app.memix.core.ui.panels.CustomRatioRows
import app.memix.core.ui.panels.PositionRows
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.canvas_title
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.position_size_value
import memix.core.ui.generated.resources.position_title
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.layers_locked_opacity
import memix.core.ui.generated.resources.layers_opacity
import memix.feature.photo_editor.generated.resources.photo_background_hidden
import memix.feature.photo_editor.generated.resources.canvas_background_format
import app.memix.core.model.project.CaptionAlign
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionShadow
import app.memix.core.domain.project.EditPhotoTab
import app.memix.core.model.project.DemotivationalFormat
import memix.feature.photo_editor.generated.resources.tool_unlock
import org.jetbrains.compose.resources.stringResource

/**
 * The Opacity, Position and Canvas panels (spec P2-01 → Opacity panel, Position panel, Canvas panel), each a ToolPanel as
 * tall as its content up to [maxHeight] (40% of the window), anchored by the caller at the bottom. Every choice applies at
 * once as one undo step; the slider's in-between values go to [live] and are committed on release.
 */
@Composable
internal fun PhotoPanels(state: PhotoEditorUiState, live: PhotoLive, thumbnails: SceneThumbnails, filterThumbnails: FilterThumbnails, maxHeight: Dp, onAddLook: () -> Unit, onIntent: (PhotoEditorIntent) -> Unit, modifier: Modifier = Modifier, editPhotoTab: EditPhotoTab = EditPhotoTab.FILTERS) {
    val done = stringResource(UiRes.string.panel_done)
    val close = { onIntent(PhotoEditorIntent.ClosePanel) }
    val layer = state.selectedLayer
    ToolPanel(state.panel == PhotoPanel.OPACITY && layer != null, stringResource(UiRes.string.layers_opacity), done, close, modifier, contentMaxHeight = maxHeight) {
        if (layer != null) OpacityRow(layer, live, onIntent)
    }
    ToolPanel(state.panel == PhotoPanel.POSITION && layer != null, stringResource(UiRes.string.position_title), done, close, modifier, contentMaxHeight = maxHeight) {
        if (layer != null) {
            val shown = state.held?.takeIf { it.layerId == layer.id }?.transform ?: layer.transform
            PositionRows(
                shown,
                onStep = { step, repeats -> onIntent(PhotoEditorIntent.PositionStepped(layer.id, step, repeats)) },
                onHeld = { step, repeats -> onIntent(PhotoEditorIntent.PositionStepHeld(layer.id, step, repeats)) },
                rowsBeforeCenter = {
                    if (layer.bubble != null) TailRows(layer.id, onIntent)
                    if (layer.censor != null) CensorSizeRows(layer, live, onIntent)
                },
            )
        }
    }
    val styledLayer = rememberUpdatedState(layer)
    val styleActions = remember(onIntent, live) {
        object : StyleActions {
            override fun onFont(fontId: String) = onIntent(PhotoEditorIntent.SetTextFont(fontId))
            override fun onColor(argb: Long) = onIntent(PhotoEditorIntent.SetTextColor(argb))
            override fun onOutline(argb: Long?) = onIntent(PhotoEditorIntent.SetTextOutline(argb))
            override fun onShadow(shadow: CaptionShadow?) = onIntent(PhotoEditorIntent.SetTextShadow(shadow))
            override fun onBox(box: CaptionBox?) = onIntent(PhotoEditorIntent.SetTextBox(box))
            override fun onAlign(align: CaptionAlign) = onIntent(PhotoEditorIntent.SetTextAlign(align))
            override fun onSlide(slider: TextSlider, value: Float) {
                val target = styledLayer.value?.takeIf { !it.locked } ?: return
                target.style?.let { live.setStyle(target.id, slider.setIn(it, value)) }
            }
            override fun onSlideEnd(slider: TextSlider, value: Float) = onIntent(PhotoEditorIntent.SetTextShape(slider, value))
            override fun onClose() = onIntent(PhotoEditorIntent.ClosePanel)
        }
    }
    // The shared Style panel (P1-10), as tall as its content up to 40% of the window (spec P2-03 → Style panel).
    val bubble = layer?.bubble
    StylePanel(
        state.panel == PhotoPanel.STYLE && layer != null,
        layer?.style,
        layer?.text.orEmpty(),
        styleActions,
        modifier,
        contentMaxHeight = maxHeight,
        // A bubble's panel: Shape first, no Outline and no Box, Shadow, Fill last (spec P2-02 → Bubbles, P2-11).
        showOutline = bubble == null,
        showBox = bubble == null,
        rowsBefore = { if (bubble != null) BubbleShapeRow(bubble.shape) { onIntent(PhotoEditorIntent.SetBubbleShape(it)) } },
        rowsAfter = { if (bubble != null) BubbleFillRow(bubble.fill) { onIntent(PhotoEditorIntent.SetBubbleFill(it)) } },
    )
    EditPhotoPanel(state, live, filterThumbnails, maxHeight, onAddLook, onIntent, modifier, editPhotoTab)
    EffectsPanel(state, live, filterThumbnails, maxHeight, onIntent, modifier)
    FacePanel(state, live, filterThumbnails, maxHeight, onIntent, modifier)
    LightPanel(state, live, filterThumbnails, maxHeight, onIntent, modifier)
    CensorPanel(state, live, maxHeight, onIntent, modifier)
    FormatsPanel(state, maxHeight, onIntent, modifier)
    LayoutPanel(state, maxHeight, onIntent, modifier)
    DividerPanel(state, maxHeight, onIntent, modifier)
    CellPositionPanel(state, maxHeight, onIntent, modifier)
    val canvas = state.canvas
    val canvasPanel = state.canvasPanel
    ToolPanel(state.panel == PhotoPanel.CANVAS && canvas != null && canvasPanel != null, stringResource(UiRes.string.canvas_title), done, close, modifier, contentMaxHeight = maxHeight) {
        if (canvas != null && canvasPanel != null) {
            CanvasRatioRow(canvas.ratio, canvasPanel.customTerms != null, onPick = { onIntent(PhotoEditorIntent.SetCanvasRatio(it)) })
            CustomRatioRows(
                canvasPanel.shownTerms,
                onHeld = { step, repeats -> onIntent(PhotoEditorIntent.CanvasStepHeld(step, repeats)) },
                onStepped = { step, repeats -> onIntent(PhotoEditorIntent.CanvasStepped(step, repeats)) },
            )
            BackgroundRow(canvas.background.toUi(state.backgroundMissing), state.backgroundShows, state.format is DemotivationalFormat, thumbnails, onIntent)
        }
    }
}

/**
 * The opacity slider, live while dragging (drawn through [live], read in the draw phase) and committed on release. On a
 * locked layer it is a message with an Unlock button instead (spec → Layers panel: locked layer selected).
 */
@Composable
internal fun OpacityRow(layer: SceneLayerUi, live: PhotoLive, onIntent: (PhotoEditorIntent) -> Unit) {
    if (layer.locked) {
        LockedOpacityMessage(onUnlock = { onIntent(PhotoEditorIntent.SetLocked(layer.id, locked = false)) })
        return
    }
    val value = live.opacityOf() ?: layer.opacity
    Slider(
        label = stringResource(UiRes.string.layers_opacity),
        value = value,
        onValueChange = { live.setOpacity(layer.id, it) },
        valueText = stringResource(UiRes.string.position_size_value, (value * PERCENT).toInt().coerceIn(0, PERCENT)),
        valueRange = PhotoCatalog.OPACITY_RANGE,
        defaultValue = 1f,
        step = PhotoCatalog.OPACITY_STEP,
        onValueChangeFinished = { onIntent(PhotoEditorIntent.OpacityCommitted(layer.id, live.opacityOf() ?: layer.opacity)) },
        snapValue = 1f,
        snapDistance = PhotoCatalog.OPACITY_SNAP_TOLERANCE,
    )
}

@Composable
private fun LockedOpacityMessage(onUnlock: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3), verticalAlignment = Alignment.CenterVertically) {
        Icon(MemixIcons.Lock, contentDescription = null, tint = MemixColors.text)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            Text(stringResource(Res.string.layers_locked_opacity), MemixTheme.type.body, color = MemixColors.textSecondary)
            Button(stringResource(Res.string.tool_unlock), onUnlock)
        }
    }
}

// Image first (no Blur in a photo), then the caption palette; the line under them explains why the background shows nothing
// when a photo covers the whole frame (spec P2-12 → Layout).
@Composable
private fun BackgroundRow(background: BackgroundUi, backgroundShows: Boolean, posterHidesIt: Boolean, thumbnails: SceneThumbnails, onIntent: (PhotoEditorIntent) -> Unit) {
    val hint = when {
        posterHidesIt -> stringResource(Res.string.canvas_background_format)
        backgroundShows -> null
        else -> stringResource(Res.string.photo_background_hidden)
    }
    val actions = remember(onIntent) {
        object : BackgroundActions {
            override fun onBlur() = Unit
            override fun onColor(argb: Long) = onIntent(PhotoEditorIntent.SetCanvasBackground(argb))
            override fun onPickImage() = onIntent(PhotoEditorIntent.PickBackgroundImage)
            override fun onRemoveImage() = onIntent(PhotoEditorIntent.RemoveBackgroundImage)
        }
    }
    BackgroundGroup(background, blurName = null, thumbnails, hint, actions)
}

private const val PERCENT = 100
