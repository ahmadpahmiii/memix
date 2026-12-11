package app.memix.feature.videoeditor.cutout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.ToolPanel
import app.memix.feature.videoeditor.CutOutCard
import app.memix.feature.videoeditor.CutOutPanelUi
import app.memix.feature.videoeditor.CutOutPhase
import app.memix.feature.videoeditor.CutOutView
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.panel_done
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.cutout_failed_body
import memix.feature.video_editor.generated.resources.cutout_failed_title
import memix.feature.video_editor.generated.resources.cutout_offline_body
import memix.feature.video_editor.generated.resources.cutout_offline_title
import memix.feature.video_editor.generated.resources.cutout_retry
import memix.feature.video_editor.generated.resources.cutout_video_cool
import memix.feature.video_editor.generated.resources.cutout_video_memory_body
import memix.feature.video_editor.generated.resources.cutout_video_memory_title
import memix.feature.video_editor.generated.resources.cutout_video_none_body
import memix.feature.video_editor.generated.resources.cutout_video_none_title
import memix.feature.video_editor.generated.resources.cutout_video_privacy
import memix.feature.video_editor.generated.resources.cutout_video_title
import memix.feature.video_editor.generated.resources.cutout_video_view
import memix.feature.video_editor.generated.resources.cutout_video_view_checkerboard
import memix.feature.video_editor.generated.resources.cutout_video_view_video
import memix.feature.video_editor.generated.resources.cutout_video_working_hint
import memix.feature.video_editor.generated.resources.cutout_video_working_panel
import memix.feature.video_editor.generated.resources.edit_remove_cutout
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Remove background panel of the selected video clip (spec P4-13 → The Remove background panel, the 13a part): a ToolPanel over the editor, so the stage
 * and transport stay live. While it works: the status with its percent and the hint that editing goes on. When ready: the View choice and the quiet "works on
 * people" line. After a cut that ended without a result: a calm card with the way out. Remove cut-out sits in the header once a cut exists; Done is Ghost.
 * Closing the panel never stops the work.
 */
@Composable
internal fun CutOutPanel(panel: CutOutPanelUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    // The last state stays drawn while the panel slides away.
    val phase = panel?.phase ?: CutOutPhase.Ready
    val view = panel?.view ?: CutOutView.CHECKERBOARD
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.cutout_video_title),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseCutOut) },
        modifier = modifier,
        headerActions = if (phase == CutOutPhase.Ready) {
            { Button(stringResource(Res.string.edit_remove_cutout), { onIntent(VideoEditorIntent.RemoveCutOut) }, variant = ButtonVariant.Quiet, singleLineLabel = true) }
        } else {
            null
        },
    ) {
        when (phase) {
            is CutOutPhase.Working -> WorkingStatus(percent = phase.percent)
            CutOutPhase.Cooling -> Status(stringResource(Res.string.cutout_video_cool))
            CutOutPhase.Ready -> ReadyContent(view, onIntent)
            is CutOutPhase.Failed -> FailureCard(phase.card, onIntent)
        }
    }
}

// The percent is a polite live region, announced by the editor's own spoken toasts every quarter, so the line itself is silent to a screen reader (as Reverse's).
@Composable
private fun WorkingStatus(percent: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        Status(stringResource(Res.string.cutout_video_working_panel, percent))
        Text(stringResource(Res.string.cutout_video_working_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

@Composable
private fun Status(text: String) {
    Text(text, MemixTheme.type.body, color = MemixColors.text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun ReadyContent(view: CutOutView, onIntent: (VideoEditorIntent) -> Unit) {
    val heading = stringResource(Res.string.cutout_video_view)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        // Checkerboard shows only this clip; In video shows the composition as it will export. A preview aid: no undo step, nothing saved.
        SegmentedChoice(
            segments = listOf(Segment(stringResource(Res.string.cutout_video_view_checkerboard)), Segment(stringResource(Res.string.cutout_video_view_video))),
            selectedIndex = if (view == CutOutView.CHECKERBOARD) 0 else 1,
            onSelect = { onIntent(VideoEditorIntent.CutOutViewSelected(if (it == 0) CutOutView.CHECKERBOARD else CutOutView.IN_VIDEO)) },
            groupName = heading,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(Res.string.cutout_video_privacy), MemixTheme.type.caption, color = MemixColors.textSecondary)
    }
}

@Composable
private fun FailureCard(card: CutOutCard, onIntent: (VideoEditorIntent) -> Unit) {
    val (title, body) = cardText(card)
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Text(stringResource(title), MemixTheme.type.title, color = MemixColors.text, modifier = Modifier.semantics { heading() })
        Text(stringResource(body), MemixTheme.type.body, color = MemixColors.textSecondary)
        // Every card has a way out. Try again is the one blue action of a failure that can pass; "nothing found" says what to do instead.
        if (card != CutOutCard.NOTHING_FOUND) Button(stringResource(Res.string.cutout_retry), { onIntent(VideoEditorIntent.CutOutRetry) }, variant = ButtonVariant.Primary)
    }
}

private fun cardText(card: CutOutCard): Pair<StringResource, StringResource> = when (card) {
    CutOutCard.NOTHING_FOUND -> Res.string.cutout_video_none_title to Res.string.cutout_video_none_body
    CutOutCard.UNAVAILABLE -> Res.string.cutout_failed_title to Res.string.cutout_failed_body
    CutOutCard.OFFLINE -> Res.string.cutout_offline_title to Res.string.cutout_offline_body
    CutOutCard.MEMORY -> Res.string.cutout_video_memory_title to Res.string.cutout_video_memory_body
}
