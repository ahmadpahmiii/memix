package app.memix.feature.videoeditor.cutout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.contentDescription
import app.memix.core.designsystem.component.OptionTile
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.Tabs
import app.memix.core.model.project.BodyEffectCatalog
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.VideoCutOut
import app.memix.core.ui.panels.BodyEffectRows
import app.memix.core.ui.panels.bleedPastPanelPadding
import app.memix.feature.videoeditor.CutOutEdge
import app.memix.feature.videoeditor.CutOutTab
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.body_effects
import memix.core.ui.generated.resources.canvas_image_remove
import memix.core.ui.generated.resources.import_cancel
import memix.core.ui.generated.resources.position_size_value
import memix.feature.video_editor.generated.resources.cutout_video_brush
import memix.feature.video_editor.generated.resources.cutout_video_brush_hint
import memix.feature.video_editor.generated.resources.cutout_video_brush_size
import memix.feature.video_editor.generated.resources.cutout_video_edge_size
import memix.feature.video_editor.generated.resources.cutout_video_edges
import memix.feature.video_editor.generated.resources.cutout_video_erase
import memix.feature.video_editor.generated.resources.cutout_video_restore
import memix.feature.video_editor.generated.resources.cutout_video_size_fine
import memix.feature.video_editor.generated.resources.cutout_video_size_heavy
import memix.feature.video_editor.generated.resources.cutout_video_size_medium
import memix.feature.video_editor.generated.resources.cutout_video_size_thick
import memix.feature.video_editor.generated.resources.cutout_video_size_thin
import memix.feature.video_editor.generated.resources.cutout_video_softness
import memix.feature.video_editor.generated.resources.cutout_video_steady
import memix.feature.video_editor.generated.resources.cutout_video_working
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
    // The last kind stays for the slide out, too.
    val isBody = remember { mutableStateOf(false) }.also { if (panel != null) it.value = panel.isBody }.value
    ToolPanel(
        visible = panel != null,
        title = stringResource(if (isBody) UiRes.string.body_effects else Res.string.cutout_video_title),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseCutOut) },
        modifier = modifier,
        headerActions = if (phase == CutOutPhase.Ready) {
            { Button(stringResource(if (isBody) UiRes.string.canvas_image_remove else Res.string.edit_remove_cutout), { onIntent(VideoEditorIntent.RemoveCutOut) }, variant = ButtonVariant.Quiet, singleLineLabel = true) }
        } else {
            null
        },
        // The tabs stay in view while the controls scroll (as Speed's), once there is a cut to adjust.
        pinned = if (phase == CutOutPhase.Ready && !isBody) {
            { CutOutTabs(panel?.tab ?: CutOutTab.EDGES, onIntent) }
        } else {
            null
        },
    ) {
        when (phase) {
            is CutOutPhase.Working -> WorkingStatus(percent = phase.percent, onIntent)
            CutOutPhase.Cooling -> WorkingStatus(percent = null, onIntent)
            CutOutPhase.Ready -> if (panel != null) if (isBody) BodyContent(panel.settings, onIntent) else ReadyContent(panel, onIntent)
            is CutOutPhase.Failed -> FailureCard(phase.card, onIntent)
        }
    }
}

// The percent is a polite live region, announced by the editor's own spoken toasts every quarter, so the line itself is silent to a screen reader (as Reverse's).
// A null [percent] is the paused state: the phone is hot and the bar keeps its place.
@Composable
private fun WorkingStatus(percent: Int?, onIntent: (VideoEditorIntent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        if (percent != null) Status(stringResource(Res.string.cutout_video_working_panel, percent)) else Status(stringResource(Res.string.cutout_video_cool))
        // Determinate: it follows the real percent, never an indeterminate loop (spec → Motion).
        ProgressBar(progress = (percent ?: 0) / PERCENT.toFloat(), stateDescription = percent?.let { stringResource(Res.string.cutout_video_working, it) }.orEmpty())
        Button(stringResource(UiRes.string.import_cancel), { onIntent(VideoEditorIntent.CutOutCancel) }, Modifier.fillMaxWidth(), variant = ButtonVariant.Secondary)
        Text(stringResource(Res.string.cutout_video_working_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

@Composable
private fun Status(text: String) {
    Text(text, MemixTheme.type.body, color = MemixColors.text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun CutOutTabs(selected: CutOutTab, onIntent: (VideoEditorIntent) -> Unit) {
    val edges = stringResource(Res.string.cutout_video_edges)
    val brush = stringResource(Res.string.cutout_video_brush)
    val labels = remember(edges, brush) { listOf(edges, brush) }
    Tabs(labels, selected.ordinal, { onIntent(VideoEditorIntent.CutOutTabSelected(CutOutTab.entries[it])) }, Modifier.fillMaxWidth().bleedPastPanelPadding(), contentPadding = MemixSpacing.space4)
}

// The background's effects only while the background is there.
@Composable
private fun BodyContent(settings: VideoCutOut, onIntent: (VideoEditorIntent) -> Unit) {
    val offered = remember(settings.keepsBackground) { BodyEffectCatalog.all.filter { settings.keepsBackground || !BodyEffectCatalog.needsBackground(it) } }
    BodyEffectRows(
        settings.body, offered,
        onPick = { onIntent(VideoEditorIntent.BodyPicked(it)) },
        onStrength = { onIntent(VideoEditorIntent.BodyStrengthMoved(it)) },
        onStrengthFinished = { onIntent(VideoEditorIntent.BodyStrengthReleased) },
    )
    Text(stringResource(Res.string.cutout_video_privacy), MemixTheme.type.caption, color = MemixColors.textSecondary)
}

@Composable
private fun ReadyContent(panel: CutOutPanelUi, onIntent: (VideoEditorIntent) -> Unit) {
    val heading = stringResource(Res.string.cutout_video_view)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        // Checkerboard shows only this clip; In video shows the composition as it will export. A preview aid: no undo step, nothing saved.
        SegmentedChoice(
            segments = listOf(Segment(stringResource(Res.string.cutout_video_view_checkerboard)), Segment(stringResource(Res.string.cutout_video_view_video))),
            selectedIndex = if (panel.view == CutOutView.CHECKERBOARD) 0 else 1,
            onSelect = { onIntent(VideoEditorIntent.CutOutViewSelected(if (it == 0) CutOutView.CHECKERBOARD else CutOutView.IN_VIDEO)) },
            groupName = heading,
            modifier = Modifier.fillMaxWidth(),
        )
        when (panel.tab) {
            CutOutTab.EDGES -> EdgesTab(panel.settings, onIntent)
            CutOutTab.BRUSH -> BrushTab(panel, onIntent)
        }
        Text(stringResource(Res.string.cutout_video_privacy), MemixTheme.type.caption, color = MemixColors.textSecondary)
    }
}

// Edge softness and Steady edges are percents on a 10% grid; Edge size is whole steps. Each release is one undo step (spec → Interactions).
@Composable
private fun EdgesTab(settings: VideoCutOut, onIntent: (VideoEditorIntent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        PercentSlider(stringResource(Res.string.cutout_video_softness), settings.softness, CutOutVideoCatalog.DEFAULT_SOFTNESS, CutOutEdge.SOFTNESS, onIntent, snapsToZero = true)
        Slider(
            label = stringResource(Res.string.cutout_video_edge_size),
            value = settings.edgeSize.toFloat(),
            onValueChange = { onIntent(VideoEditorIntent.CutOutEdgeMoved(CutOutEdge.EDGE_SIZE, it)) },
            valueText = signedStep(settings.edgeSize),
            valueRange = -CutOutVideoCatalog.EDGE_STEP_RANGE.toFloat()..CutOutVideoCatalog.EDGE_STEP_RANGE.toFloat(),
            defaultValue = 0f,
            step = 1f,
            origin = 0f,
            onValueChangeFinished = { onIntent(VideoEditorIntent.CutOutEdgeReleased(CutOutEdge.EDGE_SIZE)) },
        )
        PercentSlider(stringResource(Res.string.cutout_video_steady), settings.steady, CutOutVideoCatalog.DEFAULT_STEADY, CutOutEdge.STEADY, onIntent, snapsToZero = false)
    }
}

@Composable
private fun PercentSlider(label: String, value: Float, default: Float, edge: CutOutEdge, onIntent: (VideoEditorIntent) -> Unit, snapsToZero: Boolean) {
    Slider(
        label = label,
        value = value,
        onValueChange = { onIntent(VideoEditorIntent.CutOutEdgeMoved(edge, it)) },
        valueText = stringResource(UiRes.string.position_size_value, (value * PERCENT).roundToInt()),
        valueRange = 0f..1f,
        defaultValue = default,
        step = PERCENT_STEP,
        snapValue = if (snapsToZero) 0f else null,
        snapDistance = if (snapsToZero) SNAP_DISTANCE else 0f,
        onValueChangeFinished = { onIntent(VideoEditorIntent.CutOutEdgeReleased(edge)) },
    )
}

// "+2", "-3" with a true minus sign, "0" for none.
internal fun signedStep(steps: Int): String = when {
    steps > 0 -> "+$steps"
    steps < 0 -> "\u2212${-steps}"
    else -> "0"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrushTab(panel: CutOutPanelUi, onIntent: (VideoEditorIntent) -> Unit) {
    val sizeNames = listOf(
        stringResource(Res.string.cutout_video_size_thin),
        stringResource(Res.string.cutout_video_size_fine),
        stringResource(Res.string.cutout_video_size_medium),
        stringResource(Res.string.cutout_video_size_thick),
        stringResource(Res.string.cutout_video_size_heavy),
    )
    val sizeHeading = stringResource(Res.string.cutout_video_brush_size)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        SegmentedChoice(
            segments = listOf(Segment(stringResource(Res.string.cutout_video_erase)), Segment(stringResource(Res.string.cutout_video_restore))),
            selectedIndex = if (panel.erasing) 0 else 1,
            onSelect = { onIntent(VideoEditorIntent.CutOutBrushMode(it == 0)) },
            groupName = stringResource(Res.string.cutout_video_brush),
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = sizeHeading },
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
            verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        ) {
            sizeNames.forEachIndexed { index, name -> OptionTile(name, panel.brushSizeIndex == index, { onIntent(VideoEditorIntent.CutOutBrushSize(index)) }) }
        }
        Text(stringResource(Res.string.cutout_video_brush_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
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

private const val PERCENT = 100
private const val PERCENT_STEP = 0.1f
private const val SNAP_DISTANCE = 0.03f
