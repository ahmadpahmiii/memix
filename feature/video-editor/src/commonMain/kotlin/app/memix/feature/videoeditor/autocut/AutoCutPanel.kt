package app.memix.feature.videoeditor.autocut

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.component.OptionTile
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Toggle
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.domain.project.AutoCut
import app.memix.core.domain.project.CutPace
import app.memix.core.ui.panels.ChoiceRow
import app.memix.feature.videoeditor.AutoCutUi
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.transitions.secondsText
import app.memix.feature.videoeditor.transitions.transitionNameOf
import memix.core.ui.generated.resources.panel_done
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.anim_speed_fast
import memix.feature.video_editor.generated.resources.anim_speed_normal
import memix.feature.video_editor.generated.resources.anim_speed_slow
import memix.feature.video_editor.generated.resources.auto_cut_between
import memix.feature.video_editor.generated.resources.auto_cut_even
import memix.feature.video_editor.generated.resources.auto_cut_made
import memix.feature.video_editor.generated.resources.auto_cut_own_sound
import memix.feature.video_editor.generated.resources.auto_cut_pace
import memix.feature.video_editor.generated.resources.beat_finding
import memix.feature.video_editor.generated.resources.tool_auto_cut
import memix.feature.video_editor.generated.resources.transition_dur_value
import memix.feature.video_editor.generated.resources.transition_none
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/** The Auto cut panel (L-52, spec docs/ux/specs/L-52-auto-cut.md): what was cut, and the pace, what is between the clips and their own sound. Every choice cuts again at once. */
@Composable
internal fun AutoCutPanel(panel: AutoCutUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    // The last panel stays on screen while it slides away.
    val held = remember { arrayOfNulls<AutoCutUi>(1) }
    if (panel != null) held[0] = panel
    val shown = panel ?: held[0]
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.tool_auto_cut),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseAutoCut) },
        modifier = modifier,
    ) {
        when {
            shown == null -> Unit
            shown.isListening -> Text(stringResource(Res.string.beat_finding), MemixTheme.type.body, color = MemixColors.textSecondary)
            else -> Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) { Choices(shown) { onIntent(VideoEditorIntent.ChooseAutoCut(it)) } }
        }
    }
}

@Composable
private fun Choices(panel: AutoCutUi, onChoose: (AutoCut) -> Unit) {
    val made = panel.made
    val length = stringResource(Res.string.transition_dur_value, secondsText(panel.lengthUs))
    Text(stringResource(if (panel.onBeat) Res.string.auto_cut_made else Res.string.auto_cut_even, panel.clips, length), MemixTheme.type.body, color = MemixColors.textSecondary)
    val pace = stringResource(Res.string.auto_cut_pace)
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(pace, MemixTheme.type.label, color = MemixColors.textSecondary)
        val paces = listOf(stringResource(Res.string.anim_speed_slow), stringResource(Res.string.anim_speed_normal), stringResource(Res.string.anim_speed_fast))
        SegmentedChoice(paces.map { Segment(it) }, made.pace.ordinal, { onChoose(made.copy(pace = CutPace.entries[it])) }, pace, Modifier.fillMaxWidth())
    }
    ChoiceRow(stringResource(Res.string.auto_cut_between)) {
        for (id in TRANSITIONS) {
            val name = if (id == null) stringResource(Res.string.transition_none) else transitionNameOf(id)?.let { stringResource(it) }.orEmpty()
            OptionTile(name, selected = id == made.transitionId, onClick = { onChoose(made.copy(transitionId = id)) }, modifier = Modifier.height(MemixSize.touchTarget))
        }
    }
    if (panel.hasOwnSound) Toggle(stringResource(Res.string.auto_cut_own_sound), made.keepsOwnSound, { onChoose(made.copy(keepsOwnSound = it)) })
}

/** One of each kind that still reads well at the pace of a beat; every other one is a tap on the cut away. */
private val TRANSITIONS: List<String?> = listOf(null, "zoom_through", "whip_left", "push_up", "dissolve")
