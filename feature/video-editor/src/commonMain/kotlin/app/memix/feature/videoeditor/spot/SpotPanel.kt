package app.memix.feature.videoeditor.spot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.Transform
import app.memix.core.ui.panels.PositionRows
import app.memix.feature.videoeditor.SpotUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.import_cancel
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.position_size_value
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.spot_face_found
import memix.feature.video_editor.generated.resources.spot_following
import memix.feature.video_editor.generated.resources.spot_hint
import memix.feature.video_editor.generated.resources.spot_hint_follow
import memix.feature.video_editor.generated.resources.spot_next_face
import memix.feature.video_editor.generated.resources.spot_whole
import memix.feature.video_editor.generated.resources.tool_follow
import memix.feature.video_editor.generated.resources.tool_spot
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/**
 * The Pick a spot panel (L-30, spec docs/ux/specs/L-30-pick-a-spot.md): what the square is for, the faces Memix found, and size and move steps for who can't drag it. Its button is Done
 * for an effect and Follow for a sticker or caption, which then shows how far the following is and turns into Cancel. Back leaves the item as it was.
 */
@Composable
internal fun SpotPanel(panel: SpotUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    // The last panel stays on screen while it slides away.
    val held = remember { arrayOfNulls<SpotUi>(1) }
    if (panel != null) held[0] = panel
    val shown = panel ?: held[0]
    val follows = shown?.follows == true
    val isFollowing = shown?.progress != null
    val doneLabel = when {
        isFollowing -> stringResource(UiRes.string.import_cancel)
        follows -> stringResource(Res.string.tool_follow)
        else -> stringResource(UiRes.string.panel_done)
    }
    ToolPanel(
        visible = panel != null,
        title = stringResource(if (follows) Res.string.tool_follow else Res.string.tool_spot),
        doneLabel = doneLabel,
        onDone = { onIntent(if (isFollowing) VideoEditorIntent.CloseSpot else VideoEditorIntent.SpotDone) },
        modifier = modifier,
    ) {
        // Inside the panel's own back handler, which takes back for Done: a square nobody asked for must not land.
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = panel != null, onBackCompleted = { onIntent(VideoEditorIntent.CloseSpot) })
        if (shown != null) Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) { SpotContent(shown, onIntent) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotContent(panel: SpotUi, onIntent: (VideoEditorIntent) -> Unit) {
    val progress = panel.progress
    if (progress != null) {
        Text(stringResource(Res.string.spot_following), MemixTheme.type.body, color = MemixColors.textSecondary)
        ProgressBar(progress, stringResource(UiRes.string.position_size_value, (progress * PERCENT).roundToInt()))
        return
    }
    val hint = if (panel.isOnHead) Res.string.spot_face_found else if (panel.follows) Res.string.spot_hint_follow else Res.string.spot_hint
    Text(stringResource(hint), MemixTheme.type.body, color = MemixColors.textSecondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        // One face is where the square already is, or where a user who moved it away can bring it back to.
        if (panel.heads.size > 1 || (panel.heads.isNotEmpty() && !panel.isOnHead)) Button(stringResource(Res.string.spot_next_face), { onIntent(VideoEditorIntent.SpotNextFace) })
        if (panel.follows) {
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

private const val PERCENT = 100f
