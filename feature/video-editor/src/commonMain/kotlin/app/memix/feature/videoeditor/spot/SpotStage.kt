package app.memix.feature.videoeditor.spot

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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixStroke
import app.memix.core.domain.project.insideCanvas
import app.memix.core.model.project.EffectSpot
import app.memix.core.ui.layers.CanvasFrameRect
import app.memix.feature.videoeditor.SpotUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.jetbrains.compose.resources.painterResource

/**
 * The square on the stage while a spot is picked (L-30): a tap puts it there, one finger anywhere moves it, the corner handle or two fingers size it. The rest of the picture is dimmed, so
 * it is plain what is picked. The finger's square is held here and drawn in the draw phase; the editor hears it on release. Drag-only, so hidden from accessibility: the panel has steps.
 */
@Composable
internal fun BoxScope.SpotStage(panel: SpotUi, frame: CanvasFrameRect, onIntent: (VideoEditorIntent) -> Unit) {
    if (frame.isEmpty) return
    val live = remember(panel.itemId) { mutableStateOf<EffectSpot?>(null) }
    // The finger's square stays until the editor's own has arrived, so it never jumps back for a frame.
    LaunchedEffect(panel.spot) { live.value = null }
    val currentPanel by rememberUpdatedState(panel)
    val currentFrame by rememberUpdatedState(frame)
    val currentOnIntent by rememberUpdatedState(onIntent)
    val slopPx = LocalViewConfiguration.current.touchSlop
    val density = LocalDensity.current
    val touchRadiusPx = with(density) { (MemixSize.touchTarget / 2).toPx() }
    val handleRadiusPx = with(density) { MemixSize.canvasHandleSize.toPx() / 2f }
    val handle = painterResource(MemixIcons.ScaleRotate)
    Box(
        Modifier
            .matchParentSize()
            .clearAndSetSemantics { }
            .pointerInput(panel.itemId) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val stage = currentFrame
                    val start = currentPanel.spot
                    val sizes = (down.position - stage.handleOf(start, handleRadiusPx)).getDistance() <= touchRadiusPx
                    var travelled = Offset.Zero
                    var zoom = 1f
                    var isDragged = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > 0) {
                            travelled += event.calculatePan()
                            zoom *= event.calculateZoom()
                        }
                        event.changes.forEach { it.consume() }
                        if (pressed == 0) break
                        if (currentPanel.progress != null) continue
                        isDragged = isDragged || pressed > 1 || travelled.getDistance() > slopPx
                        if (isDragged) live.value = if (sizes && pressed == 1) stage.sized(start, down.position + travelled) else stage.moved(start, travelled, zoom)
                    }
                    // A tap on the handle isn't a place on the picture.
                    if (currentPanel.progress != null || (sizes && !isDragged)) return@awaitEachGesture
                    val dropped = if (isDragged) live.value else stage.centeredAt(start, down.position)
                    dropped?.let {
                        live.value = it
                        currentOnIntent(VideoEditorIntent.SpotMoved(it))
                    }
                }
            }
            .drawBehind { drawSpot(frame, live.value ?: panel.spot, handle, handleRadiusPx) },
    )
}

private val CanvasFrameRect.shortSide: Float get() = min(width, height)

private fun CanvasFrameRect.rectOf(spot: EffectSpot): Rect {
    val half = spot.size * shortSide / 2f
    return Rect(Offset(left + spot.centerX * width, top + spot.centerY * height), half)
}

/** The middle of the size handle: the square's lower right corner, kept whole inside the frame. */
private fun CanvasFrameRect.handleOf(spot: EffectSpot, radiusPx: Float): Offset {
    val corner = rectOf(spot).bottomRight
    return Offset(min(corner.x, left + width - radiusPx), min(corner.y, top + height - radiusPx))
}

private fun CanvasFrameRect.moved(from: EffectSpot, by: Offset, zoom: Float): EffectSpot =
    EffectSpot(from.centerX + by.x / width, from.centerY + by.y / height, from.size * zoom).insideCanvas()

private fun CanvasFrameRect.sized(from: EffectSpot, corner: Offset): EffectSpot {
    val center = rectOf(from).center
    return from.copy(size = max(abs(corner.x - center.x), abs(corner.y - center.y)) * 2f / shortSide).insideCanvas()
}

private fun CanvasFrameRect.centeredAt(from: EffectSpot, point: Offset): EffectSpot =
    from.copy(centerX = (point.x - left) / width, centerY = (point.y - top) / height).insideCanvas()

private fun DrawScope.drawSpot(frame: CanvasFrameRect, spot: EffectSpot, handle: Painter, handleRadiusPx: Float) {
    val whole = Rect(frame.left, frame.top, frame.left + frame.width, frame.top + frame.height)
    val square = frame.rectOf(spot)
    val seen = square.intersect(whole)
    drawRect(MemixColors.scrim, whole.topLeft, Size(whole.width, seen.top - whole.top))
    drawRect(MemixColors.scrim, Offset(whole.left, seen.bottom), Size(whole.width, whole.bottom - seen.bottom))
    drawRect(MemixColors.scrim, Offset(whole.left, seen.top), Size(seen.left - whole.left, seen.height))
    drawRect(MemixColors.scrim, Offset(seen.right, seen.top), Size(whole.right - seen.right, seen.height))
    // Two tones, so the frame shows on a white picture too (as a mask's).
    val selection = MemixStroke.strokeSelection.toPx()
    val hairline = MemixStroke.strokeHairline.toPx()
    drawRect(MemixColors.onPrimary, seen.topLeft, seen.size, style = Stroke(selection + 2 * hairline))
    drawRect(MemixColors.selection, seen.topLeft, seen.size, style = Stroke(selection))
    val at = frame.handleOf(spot, handleRadiusPx)
    drawCircle(MemixColors.onPrimary, handleRadiusPx, at)
    drawCircle(MemixColors.selection, handleRadiusPx - hairline, at)
    val icon = MemixSize.iconSmall.toPx()
    translate(at.x - icon / 2, at.y - icon / 2) {
        with(handle) { draw(Size(icon, icon), colorFilter = ColorFilter.tint(MemixColors.onPrimary)) }
    }
}
