package app.memix.feature.videoeditor.clipframe

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.Transform
import app.memix.core.ui.panels.PositionRows
import app.memix.feature.videoeditor.ClipPositionUi
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.keyframes.KeyframeNote
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.edit_photo_reset
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.position_title
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.position_reset_a11y
import org.jetbrains.compose.resources.stringResource

/**
 * The Position panel of the selected main clip (spec P4-16 → Position panel for a main clip): the overlays' Size, Rotation, Move and Center rows, plus Reset between
 * the title and Done, which puts the clip back at the standard place in one step. [transformAt] is the clip's framing at the sampled playhead (a keyed clip's follows its keyframes).
 */
@Composable
internal fun ClipPositionPanel(panel: ClipPositionUi?, transformAt: (playheadUs: Long) -> Transform?, playhead: State<Long>, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val resetSpoken = stringResource(Res.string.position_reset_a11y)
    ToolPanel(
        visible = panel != null && transformAt(0L) != null,
        title = stringResource(UiRes.string.position_title),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseClipPosition) },
        modifier = modifier,
        // Quiet beside the title: the panel's main action is Done; Reset wraps under the title when they don't fit (spec P2-04 pattern).
        headerActions = {
            Button(
                stringResource(UiRes.string.edit_photo_reset),
                { onIntent(VideoEditorIntent.ClipPositionReset) },
                Modifier.semantics { contentDescription = resetSpoken },
                variant = ButtonVariant.Quiet,
            )
        },
    ) {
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
}
