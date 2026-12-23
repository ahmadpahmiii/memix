package app.memix.feature.videoeditor.stickers

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.memix.core.ui.layers.CanvasFrameRect
import app.memix.core.ui.layers.LayerSelectionFrame
import app.memix.core.ui.layers.LayerStageState
import app.memix.core.ui.layers.LayerTurnHandle
import app.memix.core.ui.layers.boxIn
import app.memix.feature.videoeditor.CanvasUi
import app.memix.feature.videoeditor.EditorPreview
import app.memix.feature.videoeditor.OverlayPanel
import app.memix.feature.videoeditor.StickerStandInUi
import app.memix.feature.videoeditor.StickerUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.layers_opacity
import memix.core.ui.generated.resources.tool_delete
import memix.core.ui.generated.resources.tool_position
import memix.core.ui.generated.resources.tool_replace
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.a11y_state_animated
import memix.feature.video_editor.generated.resources.a11y_sticker_node
import memix.feature.video_editor.generated.resources.tool_split
import org.jetbrains.compose.resources.stringResource

/**
 * What the editor draws over the preview for stickers (spec P4-12 → The stage): the stand-in of a sticker a finger or a held arrow moves (its first frame, drawn where the
 * fingers put it while the preview leaves it out, and until the preview shows the commit), the two-tone frame and the scale-and-rotate handle of the selected sticker,
 * and one screen-reader node per sticker shown at the playhead. The snap guides and the value bubble are the caption layer's (one gesture draws them once). With
 * [interactive] false (the Canvas panel is open, or a caption is typed) the frame and handle are hidden and the nodes are only heard.
 */
@Composable
internal fun BoxScope.StickerLayer(
    state: LayerStageState,
    canvas: CanvasUi,
    visible: List<StickerUi>,
    all: List<StickerUi>,
    selectedItemId: String?,
    standIn: StickerStandInUi?,
    pictures: StickerPictures,
    preview: EditorPreview?,
    selectedFocus: FocusRequester,
    interactive: Boolean,
    playheadUs: () -> Long,
    onIntent: (VideoEditorIntent) -> Unit,
) {
    val frame = state.frame
    if (frame.isEmpty) return
    PrefetchPictures(pictures, preview, all, canvas, frame, stageLongSidePx = max(state.stageWidth, state.stageHeight).roundToInt())
    StandIn(state, pictures, all, standIn, canvas)
    if (interactive) {
        val selected = visible.lastOrNull { it.itemId == selectedItemId }
        // While a committed change waits for the preview, the frame follows the stand-in's place; a keyed sticker's follows the keyframes,
        // read while drawing and placing so a playing frame never recomposes the stage.
        val framed: (() -> StickerUi)? = selected?.let { sticker ->
            {
                val timed = sticker.atTime(playheadUs())
                standIn?.takeIf { it.itemId == sticker.itemId }?.let { timed.copy(transform = it.transform) } ?: timed
            }
        }
        if (framed != null) LayerSelectionFrame(state, framed, canvas.widthPx)
        if (framed != null) LayerTurnHandle(state, framed, canvas.widthPx)
    }
    StickerNodes(state, visible, selectedItemId, canvas, selectedFocus, interactive, playheadUs, onIntent)
}

// The picture of each sticker shown, asked for once the playhead rests (a moving playhead asks for nothing): a touch finds it ready.
@OptIn(FlowPreview::class)
@Composable
private fun PrefetchPictures(pictures: StickerPictures, preview: EditorPreview?, all: List<StickerUi>, canvas: CanvasUi, frame: CanvasFrameRect, stageLongSidePx: Int) {
    if (preview == null) return
    LaunchedEffect(pictures, preview, all, frame, stageLongSidePx) {
        pictures.keepOnly(all.mapNotNull { it.media.cachedCopyPath }.toSet())
        preview.positionUs.debounce(PLAYHEAD_REST_MS).collect { atUs ->
            all.filter { it.isShownAt(atUs) }.forEach { sticker ->
                val path = sticker.media.cachedCopyPath ?: return@forEach
                // Decoded at the size it is drawn at (box x scale on the stage), never more than the stage's long side.
                val drawnPx = max(sticker.boxWidthPx, sticker.boxHeightPx) * sticker.transform.scale * frame.width / canvas.widthPx.coerceAtLeast(1)
                pictures.want(path, drawnPx.roundToInt().coerceIn(MIN_PICTURE_SIDE_PX, stageLongSidePx.coerceAtLeast(MIN_PICTURE_SIDE_PX)))
            }
        }
    }
}

// The sticker under a finger or a held arrow, or a commit the preview hasn't shown: its first frame at the live transform, clipped to the canvas frame. Read in draw, so a gesture frame redraws only this.
@Composable
private fun BoxScope.StandIn(state: LayerStageState, pictures: StickerPictures, all: List<StickerUi>, standIn: StickerStandInUi?, canvas: CanvasUi) {
    // Looked up once per list, not per frame.
    val byId = remember(all) { all.associateBy { it.itemId } }
    Spacer(
        Modifier.matchParentSize().drawBehind {
            val gesture = state.gesture?.takeIf { byId.containsKey(it.layerId) }
            val itemId = gesture?.layerId ?: standIn?.itemId ?: return@drawBehind
            val sticker = byId[itemId] ?: return@drawBehind
            val transform = gesture?.transform ?: standIn?.takeIf { it.itemId == itemId }?.transform ?: return@drawBehind
            val image = sticker.media.cachedCopyPath?.let(pictures::imageOf) ?: return@drawBehind
            val frame = state.frame
            val box = sticker.boxIn(frame, canvas.widthPx, transform)
            val width = (box.halfWidth * 2).roundToInt().coerceAtLeast(1)
            val height = (box.halfHeight * 2).roundToInt().coerceAtLeast(1)
            clipRect(frame.left, frame.top, frame.left + frame.width, frame.top + frame.height) {
                withTransform({
                    translate(box.center.x, box.center.y)
                    rotate(box.rotationDegrees, Offset.Zero)
                }) {
                    drawImage(image, dstOffset = IntOffset(-width / 2, -height / 2), dstSize = IntSize(width, height), alpha = standIn?.takeIf { it.itemId == itemId }?.opacity ?: sticker.opacity)
                }
            }
        },
    )
}

/**
 * One node per sticker shown, front to back (spec P4-12 → Accessibility): "Sticker", with "Animated, loops" for a moving one, selected when it is; double-tap selects it;
 * actions Position, Opacity, Delete, Split and Replace. No touch handling: the stage's gestures do that.
 */
@Composable
private fun BoxScope.StickerNodes(
    state: LayerStageState,
    visible: List<StickerUi>,
    selectedItemId: String?,
    canvas: CanvasUi,
    selectedFocus: FocusRequester,
    interactive: Boolean,
    playheadUs: () -> Long,
    onIntent: (VideoEditorIntent) -> Unit,
) {
    val positionLabel = stringResource(UiRes.string.tool_position)
    val opacityLabel = stringResource(UiRes.string.layers_opacity)
    val deleteLabel = stringResource(UiRes.string.tool_delete)
    val splitLabel = stringResource(Res.string.tool_split)
    val replaceLabel = stringResource(UiRes.string.tool_replace)
    val plain = stringResource(Res.string.a11y_sticker_node)
    val animated = stringResource(Res.string.a11y_state_animated)
    for (sticker in visible.asReversed()) {
        val label = if (sticker.animated) "$plain. $animated" else plain
        val isSelected = sticker.itemId == selectedItemId
        Box(
            Modifier
                // Placed and sized from the keyframes' look under the playhead, in layout, so a keyed sticker's node follows it.
                .offset { nodeBounds(sticker.atTime(playheadUs()), state.frame, canvas.widthPx).let { IntOffset(it.left.roundToInt(), it.top.roundToInt()) } }
                .layout { measurable, _ ->
                    val bounds = nodeBounds(sticker.atTime(playheadUs()), state.frame, canvas.widthPx)
                    val placeable = measurable.measure(Constraints.fixed(bounds.width.roundToInt().coerceAtLeast(1), bounds.height.roundToInt().coerceAtLeast(1)))
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .then(if (isSelected) Modifier.focusRequester(selectedFocus) else Modifier)
                .clearAndSetSemantics {
                    contentDescription = label
                    selected = isSelected
                    if (!interactive) return@clearAndSetSemantics
                    onClick { onIntent(VideoEditorIntent.SelectItem(sticker.itemId)); true }
                    customActions = listOf(
                        CustomAccessibilityAction(positionLabel) { openPanel(sticker.itemId, OverlayPanel.POSITION, onIntent) },
                        CustomAccessibilityAction(opacityLabel) { openPanel(sticker.itemId, OverlayPanel.OPACITY, onIntent) },
                        CustomAccessibilityAction(deleteLabel) { selectThen(sticker.itemId, VideoEditorIntent.DeleteSelected, onIntent) },
                        CustomAccessibilityAction(splitLabel) { selectThen(sticker.itemId, VideoEditorIntent.SplitSelected, onIntent) },
                        CustomAccessibilityAction(replaceLabel) { selectThen(sticker.itemId, VideoEditorIntent.ReplaceSelected, onIntent) },
                    )
                },
        )
    }
}

// The bounds of the turned box, for a screen-reader node.
private fun nodeBounds(sticker: StickerUi, frame: CanvasFrameRect, canvasWidthPx: Int): androidx.compose.ui.geometry.Rect {
    val box = sticker.boxIn(frame, canvasWidthPx)
    val corners = listOf(box.corner(-1, -1, 0f), box.corner(1, -1, 0f), box.corner(1, 1, 0f), box.corner(-1, 1, 0f))
    val left = corners.minOf { it.x }
    val top = corners.minOf { it.y }
    return androidx.compose.ui.geometry.Rect(left, top, max(corners.maxOf { it.x }, left + 1f), max(corners.maxOf { it.y }, top + 1f))
}

private fun openPanel(itemId: String, panel: OverlayPanel, onIntent: (VideoEditorIntent) -> Unit): Boolean =
    selectThen(itemId, VideoEditorIntent.OpenOverlayPanel(panel), onIntent)

private fun selectThen(itemId: String, then: VideoEditorIntent, onIntent: (VideoEditorIntent) -> Unit): Boolean {
    onIntent(VideoEditorIntent.SelectItem(itemId))
    onIntent(then)
    return true
}

/** A moving playhead asks for no pictures; this long after it rests, the shown stickers' pictures are asked for. */
private const val PLAYHEAD_REST_MS = 150L

/** The smallest long side a stand-in picture is read at. */
private const val MIN_PICTURE_SIDE_PX = 64
