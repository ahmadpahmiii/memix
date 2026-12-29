package app.memix.feature.videoeditor.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.ClipBlend
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.OverlayCatalog
import app.memix.core.model.project.Transform
import app.memix.core.ui.panels.PositionRows
import app.memix.core.ui.scene.SceneImageSource
import app.memix.feature.videoeditor.OverlayPanel
import app.memix.feature.videoeditor.OverlayPanelUi
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.keyframes.KeyframeNote
import app.memix.feature.videoeditor.timeline.TimelineUi
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.layers_opacity
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.position_size_value
import memix.core.ui.generated.resources.position_title
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.layer_order_back
import memix.feature.video_editor.generated.resources.layer_order_forward
import memix.feature.video_editor.generated.resources.layer_order_hint
import memix.feature.video_editor.generated.resources.tool_blend
import memix.feature.video_editor.generated.resources.tool_layer_order
import memix.feature.video_editor.generated.resources.tool_layout
import memix.feature.video_editor.generated.resources.tool_talk
import org.jetbrains.compose.resources.stringResource

/**
 * The selected overlay's Opacity, Blend (P4-03a), Position, Layer order (spec P4-01b), Layout (L-36) and Talk (L-38) panels, each a ToolPanel over the timeline and tool bar,
 * shown when [panel] says so. [transform] is the overlay's place now, with a held arrow's or a commit's stand-in applied.
 */
@Composable
internal fun OverlayPanels(
    panel: OverlayPanelUi?,
    timeline: TimelineUi,
    imageSource: SceneImageSource,
    transformAt: (playheadUs: Long) -> Transform?,
    playhead: State<Long>,
    onIntent: (VideoEditorIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val done = stringResource(UiRes.string.panel_done)
    val close = { onIntent(VideoEditorIntent.CloseOverlayPanel) }
    val shown = panel?.panel
    ToolPanel(shown == OverlayPanel.OPACITY, stringResource(UiRes.string.layers_opacity), done, close, modifier) {
        // The slider's last value stays on screen while the panel slides away.
        val opacity = panel?.opacity ?: 1f
        if (panel?.keyed == true) KeyframeNote()
        Slider(
            label = stringResource(UiRes.string.layers_opacity),
            value = opacity,
            onValueChange = { onIntent(VideoEditorIntent.OverlayOpacityChanged(it)) },
            valueText = stringResource(UiRes.string.position_size_value, (opacity * PERCENT).roundToInt()),
            valueRange = if (panel?.keyed == true) KeyframeCatalog.OPACITY_RANGE else OverlayCatalog.OPACITY_RANGE,
            defaultValue = 1f,
            step = OPACITY_STEP,
            onValueChangeFinished = { onIntent(VideoEditorIntent.OverlayOpacityReleased) },
            snapValue = 1f,
            snapDistance = OPACITY_SNAP,
        )
    }
    ToolPanel(shown == OverlayPanel.BLEND, stringResource(Res.string.tool_blend), done, close, modifier) {
        BlendContent(panel?.blend ?: ClipBlend.NORMAL, onIntent)
    }
    ToolPanel(shown == OverlayPanel.POSITION && transformAt(0L) != null, stringResource(UiRes.string.position_title), done, close, modifier) {
        // Read here, so the sampled playhead recomposes only these rows.
        val transform = transformAt(playhead.value)
        if (transform != null) {
            if (panel?.keyed == true) KeyframeNote()
            PositionRows(
                transform,
                onStep = { step, repeats -> onIntent(VideoEditorIntent.PositionStepped(step, repeats)) },
                onHeld = { step, repeats -> onIntent(VideoEditorIntent.PositionStepHeld(step, repeats)) },
            )
        }
    }
    ToolPanel(shown == OverlayPanel.ORDER, stringResource(Res.string.tool_layer_order), done, close, modifier) {
        LayerOrderContent(onIntent)
    }
    ToolPanel(shown == OverlayPanel.LAYOUT, stringResource(Res.string.tool_layout), done, close, modifier) {
        ReactLayoutContent(panel?.layout, panel?.isWhole == true, onIntent)
    }
    ToolPanel(shown == OverlayPanel.TALK, stringResource(Res.string.tool_talk), done, close, modifier) {
        panel?.talk?.let { TalkContent(it, timeline, imageSource, onIntent) }
    }
}

// The two actions first, so a large font can't push them under the fold, then the hint (spec → Layer order panel).
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayerOrderContent(onIntent: (VideoEditorIntent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Button(stringResource(Res.string.layer_order_forward), { onIntent(VideoEditorIntent.OverlayOrder(forward = true)) })
        Button(stringResource(Res.string.layer_order_back), { onIntent(VideoEditorIntent.OverlayOrder(forward = false)) })
    }
    Spacer(Modifier.height(MemixSpacing.space4))
    Text(stringResource(Res.string.layer_order_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
}

private const val PERCENT = 100f

/** Keyboard and TalkBack steps: 10%, so 100% is reachable. */
private const val OPACITY_STEP = 0.1f

/** The slider snaps to 100% from within ±3%. */
private const val OPACITY_SNAP = 0.03f
