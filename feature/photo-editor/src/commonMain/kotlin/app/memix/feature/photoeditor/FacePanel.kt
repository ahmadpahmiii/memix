package app.memix.feature.photoeditor

import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Chip
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.Tabs
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.domain.project.aroundFace
import app.memix.core.domain.project.changing
import app.memix.core.domain.project.funny
import app.memix.core.domain.project.with
import app.memix.core.domain.project.withFaces
import app.memix.core.domain.project.withOwnShape
import app.memix.core.domain.project.withoutRetouch
import app.memix.core.model.project.FaceEdit
import app.memix.core.model.project.FacePart
import app.memix.core.model.project.FunnyFace
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.toShown
import app.memix.core.ui.layers.LayerBox
import app.memix.core.ui.layers.LayerStageState
import app.memix.core.ui.look.CompareButton
import app.memix.core.ui.look.FilterThumbnails
import app.memix.core.ui.look.FilterTile
import app.memix.core.ui.look.PartTools
import app.memix.core.ui.look.ToolSlider
import app.memix.core.ui.look.percentText
import app.memix.core.ui.panels.bleedPastPanelPadding
import kotlin.math.max
import memix.core.ui.generated.resources.edit_photo_reset
import memix.core.ui.generated.resources.filters_intensity
import memix.core.ui.generated.resources.filters_none
import memix.core.ui.generated.resources.panel_done
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.edit_photo_hidden
import memix.feature.photo_editor.generated.resources.face_everyone
import memix.feature.photo_editor.generated.resources.face_looking
import memix.feature.photo_editor.generated.resources.face_none
import memix.feature.photo_editor.generated.resources.face_number
import memix.feature.photo_editor.generated.resources.face_part_eye_light
import memix.feature.photo_editor.generated.resources.face_part_eyes
import memix.feature.photo_editor.generated.resources.face_part_forehead
import memix.feature.photo_editor.generated.resources.face_part_head
import memix.feature.photo_editor.generated.resources.face_part_jaw
import memix.feature.photo_editor.generated.resources.face_part_length
import memix.feature.photo_editor.generated.resources.face_part_mouth
import memix.feature.photo_editor.generated.resources.face_part_nose
import memix.feature.photo_editor.generated.resources.face_part_smile
import memix.feature.photo_editor.generated.resources.face_part_smooth
import memix.feature.photo_editor.generated.resources.face_part_teeth
import memix.feature.photo_editor.generated.resources.face_part_width
import memix.feature.photo_editor.generated.resources.face_tab_funny
import memix.feature.photo_editor.generated.resources.face_tab_reshape
import memix.feature.photo_editor.generated.resources.face_tab_retouch
import memix.feature.photo_editor.generated.resources.face_teeth_hint
import memix.feature.photo_editor.generated.resources.funny_alien
import memix.feature.photo_editor.generated.resources.funny_baby
import memix.feature.photo_editor.generated.resources.funny_big_brain
import memix.feature.photo_editor.generated.resources.funny_big_eyes
import memix.feature.photo_editor.generated.resources.funny_big_head
import memix.feature.photo_editor.generated.resources.funny_big_jaw
import memix.feature.photo_editor.generated.resources.funny_big_mouth
import memix.feature.photo_editor.generated.resources.funny_big_nose
import memix.feature.photo_editor.generated.resources.funny_flat
import memix.feature.photo_editor.generated.resources.funny_long
import memix.feature.photo_editor.generated.resources.funny_sad
import memix.feature.photo_editor.generated.resources.funny_smile
import memix.feature.photo_editor.generated.resources.funny_tiny_face
import memix.feature.photo_editor.generated.resources.funny_tiny_head
import memix.feature.photo_editor.generated.resources.tool_face
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/**
 * The Face panel (spec docs/ux/specs/L-60-faces.md): ready-made funny faces, sliders for each part of a face, and retouch, on every face of the selected
 * photo or on one of them. The phone looks for the faces when the panel opens. A slider changes the photo live through [live] and saves one step on
 * release. Hold the compare button to see the photo without all of it; Reset acts on the open tab.
 */
@Composable
internal fun FacePanel(state: PhotoEditorUiState, live: PhotoLive, thumbnails: FilterThumbnails, maxHeight: Dp, onIntent: (PhotoEditorIntent) -> Unit, modifier: Modifier = Modifier, initialTab: FaceTab = FaceTab.FUNNY) {
    val layer = state.selectedLayer?.takeIf { it.kind == LayerKind.IMAGE }
    val visible = state.panel == PhotoPanel.FACE && layer != null
    var tab by remember { mutableStateOf(initialTab) }
    var comparing by remember { mutableStateOf(false) }
    fun endCompare() {
        if (!comparing) return
        comparing = false
        live.clearEdit()
    }
    val edit = layer?.let { live.editOverride()?.takeIf { live -> live.first == it.id && !comparing }?.second ?: it.edit } ?: ImageEdit.NONE
    val faces = if (visible) state.facesOf(layer, edit) else null
    val chosen = state.chosenFace?.takeIf { it < faces.orEmpty().size }
    fun save(changed: List<FaceEdit>, what: String) {
        endCompare()
        onIntent(PhotoEditorIntent.SetFaces(changed, what))
    }
    LaunchedEffect(visible, layer?.id) {
        endCompare()
        if (!visible) {
            tab = initialTab
            thumbnails.release()
        }
    }
    ToolPanel(
        visible,
        stringResource(Res.string.tool_face),
        stringResource(UiRes.string.panel_done),
        {
            endCompare()
            onIntent(PhotoEditorIntent.ClosePanel)
        },
        modifier,
        contentMaxHeight = maxHeight,
        headerActions = {
            if (!faces.isNullOrEmpty()) {
                CompareButton(comparing) { before ->
                    comparing = before
                    if (before && layer != null) live.setEdit(layer.id, edit.copy(faces = emptyList())) else live.clearEdit()
                }
                Button(stringResource(UiRes.string.edit_photo_reset), { save(faces.changing(chosen) { if (tab == FaceTab.RETOUCH) it.withoutRetouch() else it.withOwnShape() }, "reset") }, variant = ButtonVariant.Quiet)
            }
        },
        pinned = { if (!faces.isNullOrEmpty()) Tabs(FaceTab.entries.map { stringResource(it.label) }, tab.ordinal, { tab = FaceTab.entries[it] }) },
    ) {
        if (layer == null) return@ToolPanel
        if (layer.hidden) Text(stringResource(Res.string.edit_photo_hidden), MemixTheme.type.label, color = MemixColors.textSecondary)
        LookForFaces(state, layer, edit, thumbnails, onIntent)
        if (faces.isNullOrEmpty()) {
            Text(stringResource(if (faces == null) Res.string.face_looking else Res.string.face_none), MemixTheme.type.body, color = MemixColors.textSecondary)
            return@ToolPanel
        }
        val face = faces[chosen ?: 0]
        // While comparing, the live edit is the photo without its faces: a slider that is let go of then must not save that.
        val onMove = { change: (FaceEdit) -> FaceEdit ->
            comparing = false
            live.setEdit(layer.id, edit.withFaces(faces.changing(chosen, change)))
        }
        val onEnd = { what: String -> if (!comparing && live.releaseEdit() != null) save(faces, what) }
        when (tab) {
            FaceTab.FUNNY -> {
                LaunchedEffect(layer.path, edit.geometryOnly, face.shape) {
                    val path = layer.path
                    val size = layer.pictureSize
                    if (path != null && size != null) thumbnails.showFaces(path, size, edit.aroundFace(face.shape, size).copy(faces = listOf(FaceEdit(face.shape))))
                }
                FunnyTab(face, thumbnails, onPick = { funny -> save(faces.changing(chosen) { if (funny == null) it.withOwnShape() else it.with(funny) }, funny?.id ?: "none") }, onMove, onEnd)
            }
            FaceTab.RESHAPE -> {
                var part by remember { mutableStateOf(FacePart.EYES) }
                PartTools(SHAPE_PARTS, part, { part = it }, { it.label }, { it.range }, face::amountOf, { value -> onMove { it.with(part, value) } }, { onEnd(part.name.lowercase()) })
            }
            FaceTab.RETOUCH -> {
                for (part in FacePart.entries.filter { !it.movesPicture }) {
                    ToolSlider(stringResource(part.label), face.amountOf(part), part.range, { value -> onMove { it.with(part, value) } }, { onEnd(part.name.lowercase()) })
                }
                Text(stringResource(Res.string.face_teeth_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
            }
        }
        // Last, so the sliders stay in view: the lines on the photo are the first way to pick a face.
        if (faces.size > 1) FaceChips(faces.size, chosen, onIntent)
    }
}

/** Has the phone look for the faces in [layer]'s photo, once for a photo and turn: the Face and the Light panel. */
@Composable
internal fun LookForFaces(state: PhotoEditorUiState, layer: SceneLayerUi, edit: ImageEdit, thumbnails: FilterThumbnails, onIntent: (PhotoEditorIntent) -> Unit) = LaunchedEffect(layer.path, edit.quarterTurns) {
    val path = layer.path
    val size = layer.pictureSize
    val isKnown = state.foundFaces.let { it?.path == path && it?.quarterTurns == edit.quarterTurns }
    if (path != null && size != null && !isKnown) onIntent(PhotoEditorIntent.LookForFaces(path, edit.quarterTurns, thumbnails.wholePicture(path, size, edit.quarterTurns)))
}

internal enum class FaceTab(val label: StringResource) {
    FUNNY(Res.string.face_tab_funny),
    RESHAPE(Res.string.face_tab_reshape),
    RETOUCH(Res.string.face_tab_retouch),
}

// The way to pick a face without tapping the photo ([FacesStage]).
@Composable
private fun FaceChips(count: Int, chosen: Int?, onIntent: (PhotoEditorIntent) -> Unit) {
    Row(
        Modifier.fillMaxWidth().bleedPastPanelPadding().horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4).selectableGroup(),
        Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        Chip(stringResource(Res.string.face_everyone), chosen == null, { onIntent(PhotoEditorIntent.ChooseFace(null)) })
        repeat(count) { at -> Chip(stringResource(Res.string.face_number, at + 1), chosen == at, { onIntent(PhotoEditorIntent.ChooseFace(at)) }) }
    }
}

@Composable
private fun FunnyTab(face: FaceEdit, thumbnails: FilterThumbnails, onPick: (FunnyFace?) -> Unit, onMove: ((FaceEdit) -> FaceEdit) -> Unit, onEnd: (String) -> Unit) {
    val now = face.funny()
    // At 0 a face has no funny face any more; the slider stays while the finger is on it.
    var held by remember { mutableStateOf<FunnyFace?>(null) }
    val shown = held ?: now?.first
    val choices = listOf<FunnyFace?>(null) + FunnyFace.entries
    val listState = rememberLazyListState()
    LaunchedEffect(shown) { listState.animateScrollToItem(choices.indexOf(shown)) }
    LazyRow(
        Modifier.fillMaxWidth().bleedPastPanelPadding().selectableGroup(),
        state = listState,
        contentPadding = PaddingValues(horizontal = MemixSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        items(choices, key = { it?.id ?: "none" }) { choice ->
            // A face changed by hand is neither None nor one of these.
            val isSelected = if (choice == null) shown == null && face.withOwnShape() == face else shown == choice
            FilterTile(stringResource(choice?.label ?: UiRes.string.filters_none), thumbnails.faceTileOf(choice), isSelected, "${choices.indexOf(choice) + 1} / ${choices.size}") { onPick(choice) }
        }
    }
    if (shown == null) return
    val strength = now?.second ?: 0f
    Slider(
        label = stringResource(UiRes.string.filters_intensity),
        value = strength,
        onValueChange = { value ->
            held = shown
            onMove { it.with(shown, value) }
        },
        valueText = percentText(strength),
        defaultValue = 1f,
        step = INTENSITY_STEP,
        onValueChangeFinished = {
            held = null
            onEnd(shown.id)
        },
    )
}

/**
 * A line around each of [faces] on [layer]'s photo while the Face panel is open; a tap on a face picks it, a tap beside them or on the picked one picks
 * all. The lines are where the faces were in the photo, not where a big head reaches now. Hidden from accessibility: the panel has a chip for each.
 */
@Composable
internal fun BoxScope.FacesStage(layer: SceneLayerUi, faces: List<FaceEdit>, chosen: Int?, canvasWidthPx: Int, stage: LayerStageState, onIntent: (PhotoEditorIntent) -> Unit) {
    val currentLayer by rememberUpdatedState(layer)
    val currentFaces by rememberUpdatedState(faces)
    val currentChosen by rememberUpdatedState(chosen)
    val currentOnIntent by rememberUpdatedState(onIntent)
    fun linesOnStage(): List<List<Offset>> {
        val shownLayer = currentLayer
        val box = LayerBox.of(shownLayer.boxWidthPx, shownLayer.boxHeightPx, shownLayer.transform, stage.frame, canvasWidthPx)
        val edit = shownLayer.edit ?: ImageEdit.NONE
        val width = max(1, (2 * box.halfWidth).toInt())
        val height = max(1, (2 * box.halfHeight).toInt())
        return currentFaces.map { face -> edit.toShown(face.shape.outline, width, height).toList().chunked(2).map { (x, y) -> box.fromLocal(Offset(x - box.halfWidth, y - box.halfHeight)) } }
    }
    Box(
        Modifier
            .matchParentSize()
            .clearAndSetSemantics { }
            .pointerInput(layer.id) {
                detectTapGestures { tap ->
                    val at = linesOnStage().indexOfFirst { line -> tap.x in line.minOf { it.x }..line.maxOf { it.x } && tap.y in line.minOf { it.y }..line.maxOf { it.y } }
                    currentOnIntent(PhotoEditorIntent.ChooseFace(at.takeIf { it >= 0 && it != currentChosen }))
                }
            }
            .drawBehind {
                val selection = MemixStroke.strokeSelection.toPx()
                val hairline = MemixStroke.strokeHairline.toPx()
                linesOnStage().forEachIndexed { at, line ->
                    val path = Path().apply {
                        line.forEachIndexed { point, to -> if (point == 0) moveTo(to.x, to.y) else lineTo(to.x, to.y) }
                        close()
                    }
                    // Two tones, so the line shows on a white photo too; a face that isn't picked has a thin one.
                    val width = if (chosen == null || chosen == at) selection else hairline
                    drawPath(path, MemixColors.onPrimary, style = Stroke(width + 2 * hairline))
                    drawPath(path, MemixColors.selection, style = Stroke(width))
                }
            },
    )
}

private val SHAPE_PARTS = FacePart.entries.filter { it.movesPicture }

private const val INTENSITY_STEP = 0.1f

private val FacePart.label: StringResource
    get() = when (this) {
        FacePart.HEAD -> Res.string.face_part_head
        FacePart.WIDTH -> Res.string.face_part_width
        FacePart.LENGTH -> Res.string.face_part_length
        FacePart.FOREHEAD -> Res.string.face_part_forehead
        FacePart.JAW -> Res.string.face_part_jaw
        FacePart.EYES -> Res.string.face_part_eyes
        FacePart.NOSE -> Res.string.face_part_nose
        FacePart.MOUTH -> Res.string.face_part_mouth
        FacePart.SMILE -> Res.string.face_part_smile
        FacePart.SMOOTH -> Res.string.face_part_smooth
        FacePart.EYE_LIGHT -> Res.string.face_part_eye_light
        FacePart.TEETH -> Res.string.face_part_teeth
    }

private val FunnyFace.label: StringResource
    get() = when (this) {
        FunnyFace.BIG_EYES -> Res.string.funny_big_eyes
        FunnyFace.BIG_HEAD -> Res.string.funny_big_head
        FunnyFace.TINY_HEAD -> Res.string.funny_tiny_head
        FunnyFace.BIG_MOUTH -> Res.string.funny_big_mouth
        FunnyFace.BIG_NOSE -> Res.string.funny_big_nose
        FunnyFace.LONG -> Res.string.funny_long
        FunnyFace.FLAT -> Res.string.funny_flat
        FunnyFace.BIG_BRAIN -> Res.string.funny_big_brain
        FunnyFace.BIG_JAW -> Res.string.funny_big_jaw
        FunnyFace.ALIEN -> Res.string.funny_alien
        FunnyFace.BABY -> Res.string.funny_baby
        FunnyFace.TINY_FACE -> Res.string.funny_tiny_face
        FunnyFace.SMILE -> Res.string.funny_smile
        FunnyFace.SAD -> Res.string.funny_sad
    }
