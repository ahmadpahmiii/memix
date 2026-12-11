package app.memix.feature.videoeditor.cutout

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import app.memix.core.designsystem.MemixColors
import app.memix.core.model.project.CutOutCatalog
import app.memix.core.ui.layers.CanvasFrameRect
import app.memix.feature.videoeditor.CutOutPanelUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The stage while the Brush tab is open (spec P4-13 → Brush tab): one finger paints, a tap plays or pauses, a second finger ends the stroke without painting. It sits over the
 * clips and captions, so a touch can't move or select anything meanwhile. The path is kept in canvas pixels and drawn in the draw phase as it grows; the points it sends
 * are in brush units (fractions of the clip's picture), read through [CutOutPanelUi.unitsAt] at the moment of each touch so a clip that keeps playing is painted where
 * it was. Pinch zoom is not here: the preview is a SurfaceView, which Compose can't scale (TECHNICAL_DESIGN → P4-13b).
 */
@Composable
internal fun BrushLayer(frame: CanvasFrameRect, panel: CutOutPanelUi, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val slop = LocalViewConfiguration.current.touchSlop
    val stroke = remember { LiveStroke() }
    var version by remember { mutableIntStateOf(0) }
    val unitsAt = panel.unitsAt
    val brushShare = CutOutCatalog.BRUSH_SIZES[panel.brushSizeIndex.coerceIn(CutOutCatalog.BRUSH_SIZES.indices)]
    Box(
        modifier
            .fillMaxSize()
            .pointerInput(frame, unitsAt, slop) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    stroke.begin(down.position, frame, unitsAt)
                    var moved = false
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1) cancelled = true
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        if (!moved && hypot(change.position.x - down.position.x, change.position.y - down.position.y) > slop) moved = true
                        if (moved && !cancelled && stroke.add(change.position, frame, unitsAt)) version++
                    }
                    when {
                        cancelled -> Unit
                        !moved -> onIntent(VideoEditorIntent.PlayPause)
                        else -> stroke.finish()?.let(onIntent)
                    }
                    stroke.clear()
                    version++
                }
            }
            .drawWithContent {
                drawContent()
                version
                val path = stroke.pathOrNull() ?: return@drawWithContent
                val width = brushShare * stroke.pixelsPerUnit
                drawPath(path, MemixColors.selection.copy(alpha = LIVE_ALPHA), style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            },
    )
}

// The finger's path so far: canvas pixels for drawing, brush units for the step. Arrays are reused from stroke to stroke.
private class LiveStroke {
    private val px = FloatArray(MAX_POINTS * 2)
    private val units = FloatArray(MAX_POINTS * 2)
    private var count = 0
    private val path = Path()

    /** How many canvas pixels one brush unit (the picture's longer side) is across, measured when the stroke begins. */
    var pixelsPerUnit = 0f
        private set

    fun begin(at: Offset, frame: CanvasFrameRect, unitsAt: ((Float, Float) -> app.memix.core.domain.project.BrushUnits?)?) {
        count = 0
        val a = unitsAt?.invoke(0.5f, 0.5f)
        val b = unitsAt?.invoke(0.6f, 0.5f)
        // The two stage points are 0.1 of the frame apart across; a turned or rotated clip puts that step on both axes of the picture, so the whole distance counts.
        val unitsApart = if (a != null && b != null) hypot(b.x - a.x, b.y - a.y) else 0f
        pixelsPerUnit = if (unitsApart > EPSILON) 0.1f * frame.width / unitsApart else 0f
        add(at, frame, unitsAt)
    }

    /** True when the point was kept (a point the picture doesn't cover, or past the cap, is dropped). */
    fun add(at: Offset, frame: CanvasFrameRect, unitsAt: ((Float, Float) -> app.memix.core.domain.project.BrushUnits?)?): Boolean {
        if (count >= MAX_POINTS) return false
        val point = unitsAt?.invoke((at.x - frame.left) / frame.width, (at.y - frame.top) / frame.height) ?: return false
        px[count * 2] = at.x
        px[count * 2 + 1] = at.y
        units[count * 2] = point.x
        units[count * 2 + 1] = point.y
        count++
        return true
    }

    fun finish(): VideoEditorIntent.CutOutPath? {
        if (count == 0) return null
        val xs = FloatArray(count) { units[it * 2] }
        val ys = FloatArray(count) { units[it * 2 + 1] }
        return VideoEditorIntent.CutOutPath(xs, ys, count)
    }

    fun clear() {
        count = 0
    }

    // The midpoint curve through the touch points, as the stored stroke is simplified from.
    fun pathOrNull(): Path? {
        if (count == 0 || pixelsPerUnit <= 0f) return null
        path.rewind()
        path.moveTo(px[0], px[1])
        if (count == 1) path.lineTo(px[0] + 0.01f, px[1])
        for (i in 1 until count) {
            val midX = (px[(i - 1) * 2] + px[i * 2]) / 2
            val midY = (px[(i - 1) * 2 + 1] + px[i * 2 + 1]) / 2
            path.quadraticTo(px[(i - 1) * 2], px[(i - 1) * 2 + 1], midX, midY)
        }
        path.lineTo(px[(count - 1) * 2], px[(count - 1) * 2 + 1])
        return path
    }

    private companion object {
        const val MAX_POINTS = 2_000
        const val EPSILON = 1e-4f
    }
}

private const val LIVE_ALPHA = 0.5f
