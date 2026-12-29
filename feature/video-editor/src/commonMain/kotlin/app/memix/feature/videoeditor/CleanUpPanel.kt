package app.memix.feature.videoeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.SoundCleanUp
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.panel_done
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.beat_finding
import memix.feature.video_editor.generated.resources.clean_up_even
import memix.feature.video_editor.generated.resources.clean_up_even_hint
import memix.feature.video_editor.generated.resources.clean_up_every
import memix.feature.video_editor.generated.resources.clean_up_noise
import memix.feature.video_editor.generated.resources.clean_up_noise_hint
import memix.feature.video_editor.generated.resources.clean_up_title
import memix.feature.video_editor.generated.resources.volume_percent
import org.jetbrains.compose.resources.stringResource

/**
 * The Clean up panel of a sound or a video clip (L-53): how much of the steady noise goes, and how close together quiet and loud words come. "Listening…" until the file was heard once.
 * A recording that was cut into parts offers its setting to all of them. Shown while [panel] isn't null, over the timeline and the tool bar ([modifier] sizes it to them).
 */
@Composable
internal fun CleanUpPanel(panel: CleanUpUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.clean_up_title),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseCleanUp) },
        modifier = modifier,
    ) {
        val setting = panel?.setting
        if (setting == null) {
            Text(stringResource(Res.string.beat_finding), MemixTheme.type.body, color = MemixColors.textSecondary)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space6)) { Choices(setting, panel.othersDiffer, onIntent) }
        }
    }
}

@Composable
private fun Choices(setting: SoundCleanUp, othersDiffer: Boolean, onIntent: (VideoEditorIntent) -> Unit) {
    Amount(CleanUpPart.NOISE, stringResource(Res.string.clean_up_noise), stringResource(Res.string.clean_up_noise_hint), setting.lessNoise, onIntent)
    Amount(CleanUpPart.LOUDNESS, stringResource(Res.string.clean_up_even), stringResource(Res.string.clean_up_even_hint), setting.evenLoudness, onIntent)
    if (othersDiffer) Button(stringResource(Res.string.clean_up_every), { onIntent(VideoEditorIntent.CleanUpEveryPart) }, variant = ButtonVariant.Quiet)
}

@Composable
private fun Amount(part: CleanUpPart, label: String, hint: String, value: Float, onIntent: (VideoEditorIntent) -> Unit) {
    Column {
        Slider(
            label = label,
            value = value,
            onValueChange = { onIntent(VideoEditorIntent.CleanUpChanged(part, it)) },
            valueText = stringResource(Res.string.volume_percent, (value * PERCENT).roundToInt()),
            onValueChangeFinished = { onIntent(VideoEditorIntent.CleanUpReleased(part)) },
        )
        Text(hint, MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

private const val PERCENT = 100
