package app.memix.feature.videoeditor.clipframe

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import app.memix.core.ui.layers.GestureTarget
import app.memix.core.ui.layers.LayerSelectionFrame
import app.memix.core.ui.layers.LayerStageState
import app.memix.core.ui.layers.LayerTurnHandle
import app.memix.feature.videoeditor.CanvasUi
import app.memix.feature.videoeditor.MainClipUi

/**
 * What the editor draws over the preview for the selected main clip (spec P4-16 → The selected main clip on the preview): the two-tone frame around its drawn box and the
 * scale-and-rotate handle, the same as an overlay's. Its snap guides and value bubble are the caption layer's (one gesture draws them once). [selected] is null when no main
 * clip is selected or the playhead is outside it; with [interactive] false (a panel or typing covers the stage) nothing is drawn. A keyed clip's follows its keyframes, read while
 * drawing and placing, so a playing frame never recomposes the stage.
 */
@Composable
internal fun BoxScope.MainClipLayer(state: LayerStageState, canvas: CanvasUi, selected: MainClipUi?, interactive: Boolean, playheadUs: () -> Long) {
    if (!interactive || selected == null || state.frame.isEmpty) return
    val framed: () -> GestureTarget = { selected.atTime(playheadUs()) }
    LayerSelectionFrame(state, framed, canvas.widthPx)
    LayerTurnHandle(state, framed, canvas.widthPx)
}
