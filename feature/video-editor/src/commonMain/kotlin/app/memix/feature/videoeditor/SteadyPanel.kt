package app.memix.feature.videoeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.SteadyLevel
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.import_cancel
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.position_size_value
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.steady_hint
import memix.feature.video_editor.generated.resources.steady_light
import memix.feature.video_editor.generated.resources.steady_measuring
import memix.feature.video_editor.generated.resources.steady_medium
import memix.feature.video_editor.generated.resources.steady_off
import memix.feature.video_editor.generated.resources.steady_strong
import memix.feature.video_editor.generated.resources.tool_steady
import org.jetbrains.compose.resources.stringResource

/**
 * The Steady panel of a video clip (L-58): Off or how steady. While the clip is measured it shows how far that is, and its button is Cancel. Shown while [panel] isn't null, over the timeline and
 * the tool bar ([modifier] sizes it to them).
 */
@Composable
internal fun SteadyPanel(panel: SteadyUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.tool_steady),
        doneLabel = stringResource(if (panel?.progress != null) UiRes.string.import_cancel else UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseSteady) },
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            val progress = panel?.progress
            if (progress == null) {
                Levels(panel?.level, onIntent)
            } else {
                Text(stringResource(Res.string.steady_measuring), MemixTheme.type.body, color = MemixColors.textSecondary)
                ProgressBar(progress, stringResource(UiRes.string.position_size_value, (progress * PERCENT).roundToInt()))
            }
        }
    }
}

@Composable
private fun Levels(chosen: SteadyLevel?, onIntent: (VideoEditorIntent) -> Unit) {
    val names = listOf(Res.string.steady_off, Res.string.steady_light, Res.string.steady_medium, Res.string.steady_strong)
    // Off first, then the levels in their own order.
    SegmentedChoice(
        segments = names.map { Segment(stringResource(it)) },
        selectedIndex = chosen?.let { it.ordinal + 1 } ?: 0,
        onSelect = { onIntent(VideoEditorIntent.ChooseSteady(SteadyLevel.entries.getOrNull(it - 1))) },
        groupName = stringResource(Res.string.tool_steady),
    )
    Text(stringResource(Res.string.steady_hint), MemixTheme.type.body, color = MemixColors.textSecondary)
}

private const val PERCENT = 100
