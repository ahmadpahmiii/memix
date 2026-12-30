package app.memix.feature.photoeditor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.domain.project.insideCanvas
import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImageEffect
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.SizeLadder
import app.memix.core.model.project.Transform
import app.memix.core.ui.layers.LayerBox
import app.memix.core.ui.layers.LayerStageState
import app.memix.core.ui.look.EffectsStrip
import app.memix.core.ui.look.FilterThumbnails
import app.memix.core.ui.look.effectDescriptionOf
import app.memix.core.ui.look.percentText
import app.memix.core.ui.look.stillEffectTabs
import app.memix.core.ui.panels.PositionRows
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.steppedBy
import kotlin.math.min
import memix.core.ui.generated.resources.filters_intensity
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.tool_effects
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.edit_photo_hidden
import memix.feature.photo_editor.generated.resources.effect_spot_hint
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/**
 * The Effects panel (spec docs/ux/specs/L-62-effects-on-photos.md): the video editor's effects on the selected photo, one at a time, as tiles of the
 * photo itself. A tile commits at once; Intensity and the place move the picture live through [live] and commit one step on release. An effect with
 * a middle lands on the biggest face the phone finds and shows a ring on the photo ([EffectSpotStage]).
 */
@Composable
internal fun EffectsPanel(state: PhotoEditorUiState, live: PhotoLive, thumbnails: FilterThumbnails, maxHeight: Dp, onIntent: (PhotoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val layer = state.selectedLayer?.takeIf { it.kind == LayerKind.IMAGE }
    val visible = state.panel == PhotoPanel.EFFECTS && layer != null
    var tab by remember { mutableStateOf(stillEffectTabs.first()) }
    LaunchedEffect(visible) {
        if (visible) layer?.edit?.effect?.let { EffectCatalog.of(it.id) }?.let { tab = it.tab } else thumbnails.release()
    }
    ToolPanel(visible, stringResource(UiRes.string.tool_effects), stringResource(UiRes.string.panel_done), { onIntent(PhotoEditorIntent.ClosePanel) }, modifier, contentMaxHeight = maxHeight) {
        if (layer == null) return@ToolPanel
        val edit = live.editOverride()?.takeIf { it.first == layer.id }?.second ?: layer.edit ?: ImageEdit.NONE
        val effect = edit.effect
        if (layer.hidden) Text(stringResource(Res.string.edit_photo_hidden), MemixTheme.type.label, color = MemixColors.textSecondary)
        val geometry = edit.geometryOnly
        LaunchedEffect(layer.path, geometry, tab) {
            val path = layer.path
            val size = layer.pictureSize
            if (path != null && size != null) thumbnails.showEffects(path, size, geometry, EffectCatalog.forStills.filter { it.tab == tab }.map { it.id })
        }
        val picture = thumbnails.effectTileOf(null)
        LaunchedEffect(layer.id, picture) {
            if (picture != null) thumbnails.encodedPicture()?.let { onIntent(PhotoEditorIntent.LookForHead(layer.id, it, PixelSize(picture.width, picture.height))) }
        }
        EffectsStrip(effect?.id, tab, { tab = it }, thumbnails) { onIntent(PhotoEditorIntent.SetEffect(it)) }
        if (effect != null) EffectRows(effect, onLive = { live.setEdit(layer.id, edit.copy(effect = it)) }, released = { live.releaseEdit()?.effect }, onIntent)
    }
}

@Composable
private fun EffectRows(effect: ImageEffect, onLive: (ImageEffect) -> Unit, released: () -> ImageEffect?, onIntent: (PhotoEditorIntent) -> Unit) {
    Slider(
        label = stringResource(UiRes.string.filters_intensity),
        value = effect.intensity,
        onValueChange = { onLive(effect.copy(intensity = it)) },
        valueText = percentText(effect.intensity),
        defaultValue = EffectCatalog.of(effect.id)?.defaultIntensity ?: 1f,
        step = EffectCatalog.INTENSITY_STEP,
        onValueChangeFinished = { released()?.let { onIntent(PhotoEditorIntent.SetEffectIntensity(it.intensity)) } },
    )
    effectDescriptionOf(effect.id)?.let { Text(stringResource(it), MemixTheme.type.label, color = MemixColors.textSecondary) }
    val spot = effect.spot ?: return
    Text(stringResource(Res.string.effect_spot_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
    // The way without dragging. A held arrow counts its steps from where it started.
    var heldFrom by remember(effect.id) { mutableStateOf<EffectSpot?>(null) }
    fun stepped(step: PositionStep, repeats: Int): EffectSpot? {
        val from = heldFrom ?: spot
        return Transform(from.centerX, from.centerY, from.size).steppedBy(step, repeats, SPOT_SIZES)?.let { EffectSpot(it.centerX, it.centerY, it.scale).insideCanvas() }
    }
    PositionRows(
        Transform(spot.centerX, spot.centerY, spot.size),
        onStep = { step, repeats ->
            val to = stepped(step, repeats)
            heldFrom = null
            if (to != null) onIntent(PhotoEditorIntent.SetEffectSpot(to))
        },
        onHeld = { step, repeats ->
            val to = stepped(step, repeats)
            if (heldFrom == null) heldFrom = spot
            if (to != null) onLive(effect.copy(spot = to))
        },
        turns = false,
    )
}

private val SPOT_SIZES = SizeLadder((2..20).map { it * 0.05f })

/**
 * The ring of an effect with a middle, on [layer]'s photo while the Effects panel is open: a tap puts it there, one finger anywhere moves it, two size
 * it. It takes the stage's other touches meanwhile. Drag-only, so hidden from accessibility: the panel has steps.
 */
@Composable
internal fun BoxScope.EffectSpotStage(layer: SceneLayerUi, canvasWidthPx: Int, stage: LayerStageState, live: PhotoLive, onIntent: (PhotoEditorIntent) -> Unit) {
    val currentLayer by rememberUpdatedState(layer)
    val currentOnIntent by rememberUpdatedState(onIntent)
    val slopPx = LocalViewConfiguration.current.touchSlop
    fun box() = LayerBox.of(currentLayer.boxWidthPx, currentLayer.boxHeightPx, currentLayer.transform, stage.frame, canvasWidthPx)
    Box(
        Modifier
            .matchParentSize()
            .clearAndSetSemantics { }
            .pointerInput(layer.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val edit = currentLayer.edit ?: return@awaitEachGesture
                    val effect = edit.effect ?: return@awaitEachGesture
                    val start = effect.spot ?: return@awaitEachGesture
                    val box = box()
                    if (box.halfWidth <= 0f || box.halfHeight <= 0f) return@awaitEachGesture
                    var travelled = Offset.Zero
                    var zoom = 1f
                    var isDragged = false
                    var spot = start
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > 0) {
                            travelled += event.calculatePan()
                            zoom *= event.calculateZoom()
                        }
                        event.changes.forEach { it.consume() }
                        if (pressed == 0) break
                        isDragged = isDragged || pressed > 1 || travelled.getDistance() > slopPx
                        if (isDragged) {
                            val by = box.toLocal(box.center + travelled)
                            spot = EffectSpot(start.centerX + by.x / (2 * box.halfWidth), start.centerY + by.y / (2 * box.halfHeight), start.size * zoom).insideCanvas()
                            live.setEdit(currentLayer.id, edit.copy(effect = effect.copy(spot = spot)))
                        }
                    }
                    if (!isDragged) {
                        val at = box.toLocal(down.position)
                        spot = EffectSpot(at.x / (2 * box.halfWidth) + 0.5f, at.y / (2 * box.halfHeight) + 0.5f, start.size).insideCanvas()
                        live.setEdit(currentLayer.id, edit.copy(effect = effect.copy(spot = spot)))
                    }
                    live.releaseEdit()
                    currentOnIntent(PhotoEditorIntent.SetEffectSpot(spot))
                }
            }
            .drawBehind {
                val spot = (live.editOverride()?.takeIf { it.first == layer.id }?.second ?: layer.edit)?.effect?.spot ?: return@drawBehind
                val box = box()
                val at = box.fromLocal(Offset((spot.centerX - 0.5f) * 2 * box.halfWidth, (spot.centerY - 0.5f) * 2 * box.halfHeight))
                val radius = spot.size * min(box.halfWidth, box.halfHeight)
                // Two tones, so the ring shows on a white photo too.
                val selection = MemixStroke.strokeSelection.toPx()
                drawCircle(MemixColors.onPrimary, radius, at, style = Stroke(selection + 2 * MemixStroke.strokeHairline.toPx()))
                drawCircle(MemixColors.selection, radius, at, style = Stroke(selection))
            },
    )
}
