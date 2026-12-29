package app.memix.feature.videoeditor.spot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.Chip
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.ClipCensor
import app.memix.core.model.project.Transform
import app.memix.core.ui.panels.PositionRows
import app.memix.feature.videoeditor.CensorPick
import app.memix.feature.videoeditor.CensorUi
import app.memix.feature.videoeditor.SpotUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.censor_bar
import memix.core.ui.generated.resources.censor_blur
import memix.core.ui.generated.resources.censor_mode
import memix.core.ui.generated.resources.censor_pixelate
import memix.core.ui.generated.resources.import_cancel
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.position_size_value
import memix.core.ui.generated.resources.tool_censor
import memix.core.ui.generated.resources.tool_delete
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.censor_hint
import memix.feature.video_editor.generated.resources.censor_hint_still
import memix.feature.video_editor.generated.resources.censor_new
import memix.feature.video_editor.generated.resources.censor_number
import memix.feature.video_editor.generated.resources.censor_still
import memix.feature.video_editor.generated.resources.reframe_hint
import memix.feature.video_editor.generated.resources.reframe_make
import memix.feature.video_editor.generated.resources.spot_face_found
import memix.feature.video_editor.generated.resources.spot_following
import memix.feature.video_editor.generated.resources.spot_hint
import memix.feature.video_editor.generated.resources.spot_hint_follow
import memix.feature.video_editor.generated.resources.spot_next_face
import memix.feature.video_editor.generated.resources.spot_whole
import memix.feature.video_editor.generated.resources.tool_follow
import memix.feature.video_editor.generated.resources.tool_reframe
import memix.feature.video_editor.generated.resources.tool_spot
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/**
 * The Pick a spot panel (L-30, spec docs/ux/specs/L-30-pick-a-spot.md): what the square is for, the faces Memix found, and size and move steps for who can't drag it. Its button is Done
 * for an effect and Follow for a sticker or caption, which then shows how far the following is and turns into Cancel. Back leaves the item as it was.
 */
@Composable
internal fun SpotPanel(panel: SpotUi?, censors: List<CensorUi>, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    // The last panel stays on screen while it slides away.
    val held = remember { arrayOfNulls<SpotUi>(1) }
    if (panel != null) held[0] = panel
    val shown = panel ?: held[0]
    val censor = shown?.censor
    val follows = shown?.follows == true || censor?.isStill == false
    val isFollowing = shown?.progress != null
    val doneLabel = when {
        isFollowing -> stringResource(UiRes.string.import_cancel)
        shown?.reframes == true -> stringResource(Res.string.reframe_make)
        follows -> stringResource(Res.string.tool_follow)
        else -> stringResource(UiRes.string.panel_done)
    }
    ToolPanel(
        visible = panel != null,
        title = stringResource(if (shown?.reframes == true) Res.string.tool_reframe else if (censor != null) UiRes.string.tool_censor else if (follows) Res.string.tool_follow else Res.string.tool_spot),
        doneLabel = doneLabel,
        onDone = { onIntent(if (isFollowing) VideoEditorIntent.CloseSpot else VideoEditorIntent.SpotDone) },
        modifier = modifier,
    ) {
        // Inside the panel's own back handler, which takes back for Done: a square nobody asked for must not land.
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = panel != null, onBackCompleted = { onIntent(VideoEditorIntent.CloseSpot) })
        if (shown != null) Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) { SpotContent(shown, censors, onIntent) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotContent(panel: SpotUi, censors: List<CensorUi>, onIntent: (VideoEditorIntent) -> Unit) {
    val progress = panel.progress
    if (progress != null) {
        Text(stringResource(Res.string.spot_following), MemixTheme.type.body, color = MemixColors.textSecondary)
        ProgressBar(progress, stringResource(UiRes.string.position_size_value, (progress * PERCENT).roundToInt()))
        return
    }
    val censor = panel.censor
    val hint = when {
        panel.isOnHead -> Res.string.spot_face_found
        panel.reframes -> Res.string.reframe_hint
        censor != null -> if (censor.isStill) Res.string.censor_hint_still else Res.string.censor_hint
        panel.follows -> Res.string.spot_hint_follow
        else -> Res.string.spot_hint
    }
    Text(stringResource(hint), MemixTheme.type.body, color = MemixColors.textSecondary)
    if (censor != null) CensorChoices(censor, censors, onIntent)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        // One face is where the square already is, or where a user who moved it away can bring it back to.
        if (panel.heads.size > 1 || (panel.heads.isNotEmpty() && !panel.isOnHead)) Button(stringResource(Res.string.spot_next_face), { onIntent(VideoEditorIntent.SpotNextFace) })
        if (censor?.isStill == false) Button(stringResource(Res.string.censor_still), { onIntent(VideoEditorIntent.KeepCensorStill) })
        if (censor?.chosenId != null) Button(stringResource(UiRes.string.tool_delete), { onIntent(VideoEditorIntent.DeleteCensor) })
        if (panel.follows || panel.reframes || censor != null) {
            Button(stringResource(UiRes.string.import_cancel), { onIntent(VideoEditorIntent.CloseSpot) })
        } else {
            Button(stringResource(Res.string.spot_whole), { onIntent(VideoEditorIntent.SpotWholePicture) })
        }
    }
    PositionRows(
        Transform(panel.spot.centerX, panel.spot.centerY, panel.spot.size),
        onStep = { step, repeats -> onIntent(VideoEditorIntent.SpotStepped(step, repeats, isHeld = false)) },
        onHeld = { step, repeats -> onIntent(VideoEditorIntent.SpotStepped(step, repeats, isHeld = true)) },
        turns = false,
    )
}

/** Which square, once the clip has one, and how it hides (L-46). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CensorChoices(pick: CensorPick, censors: List<CensorUi>, onIntent: (VideoEditorIntent) -> Unit) {
    if (censors.isNotEmpty()) {
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            censors.forEachIndexed { index, censor ->
                Chip(stringResource(Res.string.censor_number, index + 1), selected = censor.id == pick.chosenId, onClick = { onIntent(VideoEditorIntent.ChooseCensor(censor.id)) })
            }
            if (censors.size < ClipCensor.MAX_PER_CLIP) Chip(stringResource(Res.string.censor_new), selected = pick.chosenId == null, onClick = { onIntent(VideoEditorIntent.ChooseCensor(null)) })
        }
    }
    val modes = CensorMode.entries.map { mode ->
        stringResource(
            when (mode) {
                CensorMode.BLUR -> UiRes.string.censor_blur
                CensorMode.PIXELATE -> UiRes.string.censor_pixelate
                CensorMode.BAR -> UiRes.string.censor_bar
            },
        )
    }
    SegmentedChoice(modes.map { Segment(it) }, pick.mode.ordinal, { onIntent(VideoEditorIntent.SetCensorMode(CensorMode.entries[it])) }, stringResource(UiRes.string.censor_mode))
}

private const val PERCENT = 100f
