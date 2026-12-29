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
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.EyeContact
import app.memix.feature.videoeditor.cutout.signedStep
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.import_cancel
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.position_size_value
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.eyes_finding
import memix.feature.video_editor.generated.resources.eyes_hint
import memix.feature.video_editor.generated.resources.eyes_off
import memix.feature.video_editor.generated.resources.eyes_on
import memix.feature.video_editor.generated.resources.eyes_sideways
import memix.feature.video_editor.generated.resources.eyes_up
import memix.feature.video_editor.generated.resources.tool_eye_contact
import org.jetbrains.compose.resources.stringResource

/**
 * The Eye contact panel of a video clip (L-68): Off or On, and with On two sliders for a look that lands a little beside the camera. While the eyes are looked for it shows how far that is, and
 * its button is Cancel. Shown while [panel] isn't null, over the timeline and the tool bar ([modifier] sizes it to them).
 */
@Composable
internal fun EyeContactPanel(panel: EyeContactUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.tool_eye_contact),
        doneLabel = stringResource(if (panel?.progress != null) UiRes.string.import_cancel else UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseEyeContact) },
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            val progress = panel?.progress
            if (progress == null) {
                Choices(panel?.contact, onIntent)
            } else {
                Text(stringResource(Res.string.eyes_finding), MemixTheme.type.body, color = MemixColors.textSecondary)
                ProgressBar(progress, stringResource(UiRes.string.position_size_value, (progress * PERCENT).roundToInt()))
            }
        }
    }
}

@Composable
private fun Choices(contact: EyeContact?, onIntent: (VideoEditorIntent) -> Unit) {
    SegmentedChoice(
        segments = listOf(Segment(stringResource(Res.string.eyes_off)), Segment(stringResource(Res.string.eyes_on))),
        selectedIndex = if (contact == null) 0 else 1,
        onSelect = { onIntent(VideoEditorIntent.TurnEyeContact(it == 1)) },
        groupName = stringResource(Res.string.tool_eye_contact),
    )
    if (contact == null) {
        Text(stringResource(Res.string.eyes_hint), MemixTheme.type.body, color = MemixColors.textSecondary)
    } else {
        LookSlider(stringResource(Res.string.eyes_sideways), contact.sideways, EyeSide.SIDEWAYS, onIntent)
        LookSlider(stringResource(Res.string.eyes_up), contact.up, EyeSide.UP, onIntent)
    }
}

@Composable
private fun LookSlider(label: String, steps: Int, side: EyeSide, onIntent: (VideoEditorIntent) -> Unit) {
    Slider(
        label = label,
        value = steps.toFloat(),
        onValueChange = { onIntent(VideoEditorIntent.EyeContactMoved(side, it)) },
        valueText = signedStep(steps),
        valueRange = -EyeContact.MOST.toFloat()..EyeContact.MOST.toFloat(),
        defaultValue = 0f,
        step = 1f,
        origin = 0f,
        onValueChangeFinished = { onIntent(VideoEditorIntent.EyeContactReleased(side)) },
    )
}

private const val PERCENT = 100
