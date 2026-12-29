package app.memix.feature.photoeditor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Chip
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.Swatch
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.domain.project.LAMP_ROOM
import app.memix.core.domain.project.aroundFace
import app.memix.core.domain.project.lightOf
import app.memix.core.domain.project.shownPlaceOf
import app.memix.core.domain.project.withLampAt
import app.memix.core.domain.project.withLampColor
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.LightLook
import app.memix.core.model.project.PhotoLight
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.SizeLadder
import app.memix.core.model.project.Transform
import app.memix.core.ui.layers.LayerBox
import app.memix.core.ui.layers.LayerStageState
import app.memix.core.ui.look.CompareButton
import app.memix.core.ui.look.FilterThumbnails
import app.memix.core.ui.look.FilterTile
import app.memix.core.ui.look.percentText
import app.memix.core.ui.panels.ChoiceRow
import app.memix.core.ui.panels.PaletteColorNames
import app.memix.core.ui.panels.PositionRows
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.bleedPastPanelPadding
import app.memix.core.ui.panels.steppedBy
import memix.core.ui.generated.resources.filters_none
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.style_color
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.edit_photo_hidden
import memix.feature.photo_editor.generated.resources.face_looking
import memix.feature.photo_editor.generated.resources.light_dark
import memix.feature.photo_editor.generated.resources.light_hint
import memix.feature.photo_editor.generated.resources.light_neon
import memix.feature.photo_editor.generated.resources.light_no_face
import memix.feature.photo_editor.generated.resources.light_number
import memix.feature.photo_editor.generated.resources.light_police
import memix.feature.photo_editor.generated.resources.light_scary
import memix.feature.photo_editor.generated.resources.light_soft
import memix.feature.photo_editor.generated.resources.light_stage
import memix.feature.photo_editor.generated.resources.light_strength
import memix.feature.photo_editor.generated.resources.light_sunset
import memix.feature.photo_editor.generated.resources.light_window
import memix.feature.photo_editor.generated.resources.tool_light
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/**
 * The Light panel (L-66, spec docs/ux/specs/L-66-light.md): ready-made lights drawn on the photo itself, then how strong, how dark around it, which color and where. The phone looks for the
 * faces when the panel opens, so the light has something to fall on. A tile commits at once; a slider and a lamp move the picture live through [live] and commit one step on release.
 */
@Composable
internal fun LightPanel(state: PhotoEditorUiState, live: PhotoLive, thumbnails: FilterThumbnails, maxHeight: Dp, onIntent: (PhotoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val layer = state.selectedLayer?.takeIf { it.kind == LayerKind.IMAGE }
    val visible = state.panel == PhotoPanel.LIGHT && layer != null
    var comparing by remember { mutableStateOf(false) }
    fun endCompare() {
        if (!comparing) return
        comparing = false
        live.clearEdit()
    }
    val edit = layer?.let { live.editOverride()?.takeIf { live -> live.first == it.id && !comparing }?.second ?: it.edit } ?: ImageEdit.NONE
    fun save(light: PhotoLight?, what: String) {
        endCompare()
        onIntent(PhotoEditorIntent.SetLight(light, what))
    }
    LaunchedEffect(visible, layer?.id) {
        endCompare()
        if (!visible) thumbnails.release()
    }
    ToolPanel(
        visible,
        stringResource(Res.string.tool_light),
        stringResource(UiRes.string.panel_done),
        {
            endCompare()
            onIntent(PhotoEditorIntent.ClosePanel)
        },
        modifier,
        contentMaxHeight = maxHeight,
        headerActions = {
            if (edit.light != null) {
                CompareButton(comparing) { before ->
                    comparing = before
                    if (before && layer != null) live.setEdit(layer.id, edit.copy(light = null)) else live.clearEdit()
                }
            }
        },
    ) {
        val size = layer?.pictureSize
        val path = layer?.path
        if (size == null || path == null) return@ToolPanel
        if (layer.hidden) Text(stringResource(Res.string.edit_photo_hidden), MemixTheme.type.label, color = MemixColors.textSecondary)
        LookForFaces(state, layer, edit, thumbnails, onIntent)
        val faces = state.facesOf(layer, edit)?.map { it.shape }
        val light = edit.light
        if (faces == null) {
            Text(stringResource(Res.string.face_looking), MemixTheme.type.body, color = MemixColors.textSecondary)
        } else {
            val geometry = edit.geometryOnly
            LaunchedEffect(path, geometry, faces) {
                val around = faces.firstOrNull()?.let { geometry.aroundFace(it, size) } ?: geometry
                thumbnails.showLights(path, size, around, LightLook.entries.map { edit.lightOf(it, faces, size) })
            }
            LightTiles(light?.id, thumbnails) { look ->
                onIntent(PhotoEditorIntent.ChooseLamp(0))
                save(look?.let { edit.lightOf(it, faces, size) }, look?.id ?: "none")
            }
            if (faces.isEmpty()) Text(stringResource(Res.string.light_no_face), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        if (light == null) return@ToolPanel
        LightRows(
            light,
            edit,
            size,
            state.chosenLamp.coerceIn(light.lamps.indices),
            onLive = {
                // While comparing, the live edit is the photo without its light: a slider that is let go of then must not save that.
                comparing = false
                live.setEdit(layer.id, edit.copy(light = it))
            },
            onEnd = { what -> if (!comparing) live.releaseEdit()?.light?.let { save(it, what) } },
            onSave = ::save,
            onIntent,
        )
    }
}

@Composable
private fun LightTiles(chosen: String?, thumbnails: FilterThumbnails, onPick: (LightLook?) -> Unit) {
    val choices = listOf<LightLook?>(null) + LightLook.entries
    val listState = rememberLazyListState()
    LaunchedEffect(chosen) { listState.animateScrollToItem(choices.indexOfFirst { it?.id == chosen }.coerceAtLeast(0)) }
    LazyRow(
        Modifier.fillMaxWidth().bleedPastPanelPadding().selectableGroup(),
        state = listState,
        contentPadding = PaddingValues(horizontal = MemixSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        items(choices, key = { it?.id ?: "none" }) { choice ->
            FilterTile(stringResource(choice?.label ?: UiRes.string.filters_none), thumbnails.lightTileOf(choice), choice?.id == chosen, "${choices.indexOf(choice) + 1} / ${choices.size}") { onPick(choice) }
        }
    }
}

@Composable
private fun LightRows(
    light: PhotoLight,
    edit: ImageEdit,
    picture: PixelSize,
    lamp: Int,
    onLive: (PhotoLight) -> Unit,
    onEnd: (String) -> Unit,
    onSave: (PhotoLight, String) -> Unit,
    onIntent: (PhotoEditorIntent) -> Unit,
) {
    val look = LightLook.entries.firstOrNull { it.id == light.id }
    ShareSlider(Res.string.light_strength, light.strength, look?.strength, { onLive(light.copy(strength = it)) }, { onEnd("strength") })
    ShareSlider(Res.string.light_dark, light.dark, look?.dark, { onLive(light.copy(dark = it)) }, { onEnd("dark") })
    if (light.lamps.size > 1) {
        Row(Modifier.fillMaxWidth().bleedPastPanelPadding().horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4).selectableGroup(), Arrangement.spacedBy(MemixSpacing.space2)) {
            for (at in light.lamps.indices) Chip(stringResource(Res.string.light_number, at + 1), at == lamp, { onIntent(PhotoEditorIntent.ChooseLamp(at)) })
        }
    }
    ChoiceRow(stringResource(UiRes.string.style_color)) {
        CaptionCatalog.palette.forEachIndexed { at, color ->
            if (at != BLACK) Swatch(Color(color.argb.toInt()), stringResource(PaletteColorNames[at]), light.lamps[lamp].color == color, { onSave(light.withLampColor(lamp, color), "color") })
        }
    }
    Text(stringResource(Res.string.light_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
    // The way without dragging. A held arrow counts its steps from where it started.
    val place = edit.shownPlaceOf(light.lamps[lamp], picture)
    val now = Transform(place.u, place.v, light.reach)
    var heldFrom by remember(light.id, lamp) { mutableStateOf<Transform?>(null) }
    fun stepped(step: PositionStep, repeats: Int): PhotoLight? =
        (heldFrom ?: now).steppedBy(step, repeats, REACHES, LAMP_ROOM)?.let { light.copy(reach = it.scale).withLampAt(lamp, it.centerX, it.centerY, edit, picture) }
    PositionRows(
        now,
        onStep = { step, repeats ->
            val to = stepped(step, repeats)
            heldFrom = null
            if (to != null) onSave(to, if (step == PositionStep.SMALLER || step == PositionStep.BIGGER) "reach" else "move")
        },
        onHeld = { step, repeats ->
            val to = stepped(step, repeats)
            if (heldFrom == null) heldFrom = now
            if (to != null) onLive(to)
        },
        turns = false,
    )
}

@Composable
private fun ShareSlider(label: StringResource, value: Float, standard: Float?, onChange: (Float) -> Unit, onEnd: () -> Unit) =
    Slider(stringResource(label), value, onChange, valueText = percentText(value), defaultValue = standard ?: value, step = SHARE_STEP, onValueChangeFinished = onEnd)

/**
 * The lamps of [layer]'s photo while the Light panel is open: a dot in each lamp's color, the [chosen] one with a white ring. A tap on the photo puts the chosen lamp there, one finger anywhere
 * moves it, two fingers change how far the light reaches; a touch on the other lamp chooses that one first. A lamp beside the visible stage is drawn at its edge. It takes the stage's other
 * touches meanwhile. Drag-only, so hidden from accessibility: the panel has steps.
 */
@Composable
internal fun BoxScope.LampsStage(layer: SceneLayerUi, chosen: Int, canvasWidthPx: Int, stage: LayerStageState, live: PhotoLive, onIntent: (PhotoEditorIntent) -> Unit) {
    val currentLayer by rememberUpdatedState(layer)
    val currentChosen by rememberUpdatedState(chosen)
    val currentOnIntent by rememberUpdatedState(onIntent)
    fun box() = LayerBox.of(currentLayer.boxWidthPx, currentLayer.boxHeightPx, currentLayer.transform, stage.frame, canvasWidthPx)
    fun drawnPlaces(light: PhotoLight, edit: ImageEdit, picture: PixelSize, area: IntSize, inset: Float): List<Offset> = light.lamps.map { lamp ->
        val box = box()
        val at = edit.shownPlaceOf(lamp, picture).let { box.fromLocal(Offset((it.u - 0.5f) * 2 * box.halfWidth, (it.v - 0.5f) * 2 * box.halfHeight)) }
        Offset(at.x.coerceIn(inset, (area.width - inset).coerceAtLeast(inset)), at.y.coerceIn(inset, (area.height - inset).coerceAtLeast(inset)))
    }
    Box(
        Modifier
            .matchParentSize()
            .clearAndSetSemantics { }
            .pointerInput(layer.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val edit = currentLayer.edit ?: return@awaitEachGesture
                    val start = edit.light ?: return@awaitEachGesture
                    val picture = currentLayer.pictureSize ?: return@awaitEachGesture
                    val box = box()
                    if (box.halfWidth <= 0f || box.halfHeight <= 0f) return@awaitEachGesture
                    val places = drawnPlaces(start, edit, picture, size, MemixSize.canvasHandleSize.toPx())
                    val touched = places.indices.minBy { (places[it] - down.position).getDistance() }.takeIf { (places[it] - down.position).getDistance() <= MemixSize.touchTarget.toPx() / 2 }
                    val lamp = touched ?: currentChosen.coerceIn(start.lamps.indices)
                    if (lamp != currentChosen) currentOnIntent(PhotoEditorIntent.ChooseLamp(lamp))
                    var travelled = Offset.Zero
                    var zoom = 1f
                    var isDragged = false
                    var light = start
                    fun move(to: Offset) {
                        val at = box.toLocal(to)
                        light = start.copy(reach = (start.reach * zoom).coerceIn(NEAREST, 1f)).withLampAt(lamp, at.x / (2 * box.halfWidth) + 0.5f, at.y / (2 * box.halfHeight) + 0.5f, edit, picture)
                        live.setEdit(currentLayer.id, edit.copy(light = light))
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > 0) {
                            travelled += event.calculatePan()
                            zoom *= event.calculateZoom()
                        }
                        event.changes.forEach { it.consume() }
                        if (pressed == 0) break
                        isDragged = isDragged || pressed > 1 || travelled.getDistance() > viewConfiguration.touchSlop
                        if (isDragged) move(places[lamp] + travelled)
                    }
                    if (!isDragged && touched == null) move(down.position)
                    if (live.releaseEdit() != null && light != start) currentOnIntent(PhotoEditorIntent.SetLight(light, if (zoom == 1f) "move" else "reach"))
                }
            }
            .drawBehind {
                val edit = live.editOverride()?.takeIf { it.first == layer.id }?.second ?: layer.edit ?: return@drawBehind
                val light = edit.light ?: return@drawBehind
                val picture = layer.pictureSize ?: return@drawBehind
                val radius = MemixSize.canvasHandleSize.toPx() / 2
                val hairline = MemixStroke.strokeHairline.toPx()
                drawnPlaces(light, edit, picture, IntSize(size.width.toInt(), size.height.toInt()), 2 * radius).forEachIndexed { at, place ->
                    // Two tones, so it shows on a white photo too.
                    val ring = if (at == chosen) MemixStroke.strokeFocus.toPx() else hairline
                    drawCircle(MemixColors.onPrimary, radius + ring + hairline, place)
                    drawCircle(MemixColors.selection, radius + ring, place)
                    drawCircle(Color(light.lamps[at].color.argb.toInt()), radius, place)
                    drawCircle(MemixColors.onPrimary, radius, place, style = Stroke(hairline))
                }
            },
    )
}

private const val NEAREST = 0.1f
private val REACHES = SizeLadder((2..20).map { it * 0.05f })
private const val SHARE_STEP = 0.05f

/** Black in the palette: a lamp that gives no light. */
private const val BLACK = 1

private val LightLook.label: StringResource
    get() = when (this) {
        LightLook.SOFT -> Res.string.light_soft
        LightLook.WINDOW -> Res.string.light_window
        LightLook.SUNSET -> Res.string.light_sunset
        LightLook.SCARY -> Res.string.light_scary
        LightLook.STAGE -> Res.string.light_stage
        LightLook.NEON -> Res.string.light_neon
        LightLook.POLICE -> Res.string.light_police
    }
