package app.memix.feature.export

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.focusable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.DisplayText
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.PlayDisc
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.Toast
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.ResultPlayer
import app.memix.core.domain.video.SavedTo
import app.memix.core.domain.video.lengthLabelOf
import app.memix.core.ui.shortDurationText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import memix.feature.export.generated.resources.Res
import memix.feature.export.generated.resources.export_back_to_editor
import memix.feature.export.generated.resources.export_cancel
import memix.feature.export.generated.resources.export_done
import memix.feature.export.generated.resources.export_done_title
import memix.feature.export.generated.resources.export_fail_encoder
import memix.feature.export.generated.resources.export_fail_media
import memix.feature.export.generated.resources.export_fail_other
import memix.feature.export.generated.resources.export_fail_space
import memix.feature.export.generated.resources.export_fail_system
import memix.feature.export.generated.resources.export_fail_system_ios
import memix.feature.export.generated.resources.export_leave_ok_ios
import memix.feature.export.generated.resources.export_open_settings
import memix.feature.export.generated.resources.export_photos_denied
import memix.feature.export.generated.resources.export_post_to_hub
import memix.feature.export.generated.resources.export_saved_ios
import memix.feature.export.generated.resources.export_fail_heading
import memix.feature.export.generated.resources.export_free_up_space
import memix.feature.export.generated.resources.export_keep
import memix.feature.export.generated.resources.export_leave_ok
import memix.feature.export.generated.resources.export_make_another
import memix.feature.export.generated.resources.export_percent
import memix.feature.export.generated.resources.export_pause_a11y
import memix.feature.export.generated.resources.export_percent_a11y
import memix.feature.export.generated.resources.export_play_a11y
import memix.feature.export.generated.resources.export_progress_title
import memix.feature.export.generated.resources.export_saved
import memix.feature.export.generated.resources.export_share_sheet_title
import memix.feature.export.generated.resources.export_share_template
import memix.feature.export.generated.resources.share_photos_save_failed
import memix.feature.export.generated.resources.export_stop
import memix.feature.export.generated.resources.export_stop_title
import memix.feature.export.generated.resources.export_thumbnail
import memix.feature.export.generated.resources.export_time_left
import memix.feature.export.generated.resources.export_try_again
import memix.feature.export.generated.resources.export_try_lower
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/**
 * The Exporting screen and, in its place when the file is saved, the Exported screen (spec P1-12). [resultSurface]
 * draws the saved file's player (the engine's, from the composition root); [requestNotificationPermission] shows the phone's
 * permission dialog and calls back when it's gone; [onFreeUpSpace] opens the storage screen asking for the total the export
 * needs free, null when the phone has none; [onMakeThumbnail] opens the thumbnail screen (L-42); [onOpenSettings] opens Memix's page in the phone's settings (iOS, when Photos access was refused); [onExit] leaves the screen.
 */
@Composable
fun ExportScreen(
    state: ExportUiState,
    onIntent: (ExportIntent) -> Unit,
    resultSurface: @Composable (player: ResultPlayer, modifier: Modifier) -> Unit,
    requestNotificationPermission: (onClosed: () -> Unit) -> Unit,
    onFreeUpSpace: ((neededBytes: Long) -> Unit)?,
    onOpenSettings: () -> Unit,
    onExit: (ExportExit) -> Unit,
    onShareAsTemplate: (projectId: String) -> Unit,
    onPostToHub: (projectId: String) -> Unit,
    onMakeThumbnail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val phase = state.phase
    LaunchedEffect(state.exit) { state.exit?.let(onExit) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = state.exit == null) {
        onIntent(ExportIntent.Back)
    }
    // One per screen state: the outgoing and the incoming title are both composed during the cross-fade.
    val exportingFocus = remember { FocusRequester() }
    val exportedFocus = remember { FocusRequester() }
    val failedFocus = remember { FocusRequester() }
    LaunchedEffect(state.askNotificationPermission) {
        if (!state.askNotificationPermission) return@LaunchedEffect
        requestNotificationPermission {
            onIntent(ExportIntent.NotificationPermissionAsked)
            // Back to the title after the dialog (spec → Accessibility).
            exportingFocus.requestFocus()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onIntent(ExportIntent.LeftScreen) }
    FinishedHaptic(phase)
    BoxWithConstraints(modifier.fillMaxSize().background(MemixColors.canvas)) {
        // The picture's floors are shares of the whole screen's height, not of what is left inside the insets.
        val screenHeight = maxHeight
        Column(
            Modifier
                .fillMaxSize()
                .coveredByModal(state.stopSheetOpen || state.share.qualityTip != null)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(MemixSpacing.space4),
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val sizes = ScreenSizes(area = maxHeight, screen = screenHeight)
                // Exporting → Exported cross-fades the content; the frame keeps its place (spec → Motion).
                AnimatedContent(
                    targetState = phase.screen(),
                    transitionSpec = { fadeIn(tween(MemixMotion.durationSheet)) togetherWith fadeOut(tween(MemixMotion.durationSheet)) },
                    modifier = Modifier.fillMaxSize(),
                    label = "export phase",
                ) { screen ->
                    when (screen) {
                        PhaseScreen.EXPORTING -> Exporting(state, sizes, exportingFocus, onIntent)
                        PhaseScreen.EXPORTED -> Exported(state, sizes, exportedFocus, resultSurface, onOpenSettings, onShareAsTemplate, onPostToHub, onMakeThumbnail, onIntent)
                        PhaseScreen.FAILED -> Failed(state, sizes, failedFocus, onIntent, onFreeUpSpace)
                    }
                }
            }
        }
        StopSheet(state.stopSheetOpen, onIntent)
        val chooserTitle = stringResource(Res.string.export_share_sheet_title)
        QualityTipSheet(state.share.qualityTip, onOpen = { onIntent(ExportIntent.ShareTo(it, chooserTitle)) }, onClose = { onIntent(ExportIntent.CloseQualityTip) })
        ShareToast(state.share.notice, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(MemixSpacing.space4))
    }
}

// The toast of a share that didn't open, at the top of the screen over the result (spec P5-05 → States).
@Composable
internal fun ShareToast(notice: ShareNotice?, modifier: Modifier = Modifier) {
    FadingToast(notice, modifier) { shown -> Toast(shareNoticeText(shown)) }
}

/** The room a screen has: [area] inside the insets and padding, and the whole [screen] height its picture floors are shares of. */
internal class ScreenSizes(val area: Dp, val screen: Dp)

/**
 * The shape of the Exporting, Exported and failure screens at every font size (spec P1-12 → Large font; review M1): the
 * [title], then the [picture] taking all the room that is left, then [rest]. The picture never gets less than [floor] of
 * the screen's height; when the three don't fit, the whole screen scrolls, so no button is ever cut off. At 100% font the
 * picture fills the middle exactly and nothing scrolls.
 */
@Composable
internal fun PictureScreen(
    sizes: ScreenSizes,
    floor: Float,
    title: @Composable () -> Unit,
    picture: @Composable () -> Unit,
    rest: @Composable ColumnScope.() -> Unit,
) {
    val gap = MemixSpacing.space4
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Layout(
            content = {
                title()
                Box(contentAlignment = Alignment.Center) { picture() }
                Column(verticalArrangement = Arrangement.spacedBy(gap)) { rest() }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { measurables, constraints ->
            val gapPx = gap.roundToPx()
            val width = constraints.maxWidth
            val fullWidth = Constraints(minWidth = width, maxWidth = width)
            val titlePlaceable = measurables[0].measure(fullWidth)
            val restPlaceable = measurables[2].measure(fullWidth)
            val left = sizes.area.roundToPx() - titlePlaceable.height - restPlaceable.height - gapPx * 2
            val pictureHeight = maxOf(left, (sizes.screen * floor).roundToPx())
            val picturePlaceable = measurables[1].measure(Constraints.fixed(width, pictureHeight))
            layout(width, titlePlaceable.height + pictureHeight + restPlaceable.height + gapPx * 2) {
                titlePlaceable.place(0, 0)
                picturePlaceable.place(0, titlePlaceable.height + gapPx)
                restPlaceable.place(0, titlePlaceable.height + pictureHeight + gapPx * 2)
            }
        }
    }
}

private enum class PhaseScreen { EXPORTING, EXPORTED, FAILED }

private fun ExportPhase.screen(): PhaseScreen = when (this) {
    is ExportPhase.Exporting -> PhaseScreen.EXPORTING
    is ExportPhase.Exported -> PhaseScreen.EXPORTED
    is ExportPhase.Failed -> PhaseScreen.FAILED
}

// One Confirm when the file lands, if the screen is showing (spec → Haptics).
@Composable
private fun FinishedHaptic(phase: ExportPhase) {
    val haptics = LocalHapticFeedback.current
    val finished = phase is ExportPhase.Exported
    LaunchedEffect(finished) { if (finished) haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
}

@Composable
private fun Exporting(state: ExportUiState, sizes: ScreenSizes, titleFocus: FocusRequester, onIntent: (ExportIntent) -> Unit) {
    val exporting = state.phase as? ExportPhase.Exporting ?: ExportPhase.Exporting(0, null)
    PictureScreen(
        sizes,
        floor = FRAME_FLOOR,
        title = { Title(stringResource(Res.string.export_progress_title), titleFocus) },
        picture = { MemeFrame(state.frame, Modifier.fillMaxSize()) },
    ) {
        Progress(exporting)
        val leaveHint = if (state.keepsRunningWhenLeft) Res.string.export_leave_ok else Res.string.export_leave_ok_ios
        Text(stringResource(leaveHint), MemixTheme.type.body, color = MemixColors.textSecondary)
        Button(stringResource(Res.string.export_cancel), { onIntent(ExportIntent.Cancel) }, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun Title(text: String, focus: FocusRequester, modifier: Modifier = Modifier) {
    // Screen readers start on the title (spec → Accessibility).
    LaunchedEffect(Unit) { focus.requestFocus() }
    DisplayText(text, modifier.focusRequester(focus).focusable().semantics { heading() })
}

// The bar with "42%" and "About 12 s left" under it, `space-2` apart as one group. The time shows after 2 s and only when
// it's over 10 s (P1-02's rule).
@Composable
private fun Progress(exporting: ExportPhase.Exporting) {
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        ProgressBar(exporting.percent / PERCENT, stringResource(Res.string.export_percent_a11y, exporting.percent))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            // The bar says the percent to screen readers.
            Text(stringResource(Res.string.export_percent, exporting.percent), MemixTheme.type.title, Modifier.clearAndSetSemantics { })
            val secondsLeft = exporting.secondsLeft?.takeIf { it > TIME_LEFT_FROM_SECONDS }
            if (secondsLeft != null) {
                Text(stringResource(Res.string.export_time_left, shortDurationText(secondsLeft)), MemixTheme.type.body, color = MemixColors.textSecondary)
            }
        }
        MilestoneAnnouncement(exporting.percent)
    }
}

// Screen readers hear milestones only (25, 50 and 75%), never every percent (spec → Accessibility): a hairline node whose
// spoken text changes only when a milestone is passed, as a polite live region (TalkBack ignores 0 dp live regions).
@Composable
private fun MilestoneAnnouncement(percent: Int) {
    val latest by rememberUpdatedState(percent)
    val announcement by produceState<Int?>(null) {
        // Start at the visible percentage on entry. A restored screen must not replay earlier milestones.
        var next = (percent / MILESTONE + 1) * MILESTONE
        snapshotFlow { latest }.collect { progress ->
            // Keep each crossed milestone long enough to be read, even when progress jumps several steps.
            while (next <= progress && next < PERCENT) {
                value = next
                next += MILESTONE
                delay(1_000)
                value = null
            }
        }
    }
    val text = announcement?.let { stringResource(Res.string.export_percent_a11y, it) }
    Box(
        Modifier.fillMaxWidth().height(MemixStroke.strokeHairline).clearAndSetSemantics {
            liveRegion = LiveRegionMode.Polite
            if (text != null) contentDescription = text
        },
    )
}

@Composable
private fun Exported(
    state: ExportUiState,
    sizes: ScreenSizes,
    titleFocus: FocusRequester,
    resultSurface: @Composable (ResultPlayer, Modifier) -> Unit,
    onOpenSettings: () -> Unit,
    onShareAsTemplate: (projectId: String) -> Unit,
    onPostToHub: (projectId: String) -> Unit,
    onMakeThumbnail: () -> Unit,
    onIntent: (ExportIntent) -> Unit,
) {
    val exported = state.phase as? ExportPhase.Exported ?: return
    PictureScreen(
        sizes,
        floor = RESULT_FLOOR,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(stringResource(Res.string.export_done_title), titleFocus, Modifier.weight(1f))
                IconButton(MemixIcons.Close, stringResource(Res.string.export_back_to_editor), { onIntent(ExportIntent.BackToEditor) })
            }
        },
        picture = {
            val aspect = state.frame?.aspectRatio ?: 1f
            val player = state.resultPlayer
            if (player != null) Result(player, resultSurface, { onIntent(ExportIntent.ToggleResultPlayback) }, Modifier.aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 1f))
        },
    ) {
        SavedStatus(exported, onOpenSettings)
        // Before the share row: the apps ask for the cover while you post.
        Button(stringResource(Res.string.export_thumbnail), onMakeThumbnail, Modifier.fillMaxWidth(), leadingIcon = MemixIcons.Photo)
        val chooserTitle = stringResource(Res.string.export_share_sheet_title)
        // Asked again each time the screen is back in front, so an app installed meanwhile gets its tile (spec P5-05).
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onIntent(ExportIntent.RefreshShareTargets) }
        ShareRow(state.share, { onIntent(ExportIntent.ShareTo(it, chooserTitle)) })
        if (state.postsToHub) ShareWithEveryone(Res.string.export_post_to_hub, state.shareableProjectId, onPostToHub) else ShareAsTemplate(state.shareableProjectId, onShareAsTemplate)
        Footer(
            first = { Button(stringResource(Res.string.export_make_another), { onIntent(ExportIntent.MakeAnother) }, it) },
            last = { Button(stringResource(Res.string.export_done), { onIntent(ExportIntent.Done) }, it, ButtonVariant.Primary) },
        )
    }
}

// Where the file went: the pill, or on iOS with Photos refused the reason and the way to fix it, or a failed save's message (spec P7 adaptations, 2.1). The file still plays and shares.
@Composable
private fun SavedStatus(exported: ExportPhase.Exported, onOpenSettings: () -> Unit) {
    val length = lengthLabelOf(exported.durationUs)
    when (exported.savedTo) {
        SavedTo.GALLERY -> StatusPill(stringResource(Res.string.export_saved, length, exported.resolutionLabel))
        SavedTo.PHOTOS -> StatusPill(stringResource(Res.string.export_saved_ios, length, exported.resolutionLabel))
        // Access is on but the save failed: nothing to fix in Settings, so no button; the file still plays and shares.
        SavedTo.SAVE_FAILED -> Text(
            stringResource(Res.string.share_photos_save_failed),
            MemixTheme.type.body,
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            color = MemixColors.textSecondary,
        )
        SavedTo.NOT_SAVED -> {
            Text(
                stringResource(Res.string.export_photos_denied),
                MemixTheme.type.body,
                Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                color = MemixColors.textSecondary,
            )
            Button(stringResource(Res.string.export_open_settings), onOpenSettings, Modifier.fillMaxWidth())
        }
    }
}

// The saved file in the canvas shape with the play disc on it. One tap target: play once, or pause. No autoplay.
@Composable
private fun Result(
    player: ResultPlayer,
    surface: @Composable (ResultPlayer, Modifier) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier,
) {
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val label = stringResource(if (isPlaying) Res.string.export_pause_a11y else Res.string.export_play_a11y)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusLg)
            .clip(MemixShapes.radiusLg)
            .background(MemixColors.stage)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        surface(player, Modifier.fillMaxSize())
        AnimatedVisibility(!isPlaying, enter = fadeIn(tween(MemixMotion.durationPress)), exit = fadeOut(tween(MemixMotion.durationPress))) {
            PlayDisc()
        }
    }
}

// "Saved to your gallery · 0:08 · 1080p": a success pill with the check icon, announced as it appears.
@Composable
internal fun StatusPill(text: String) {
    Row(
        Modifier
            .clip(MemixShapes.radiusFull)
            .background(MemixColors.success)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = MemixSpacing.space3, vertical = MemixSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MemixIcons.Check, contentDescription = null, tint = MemixColors.onTrack, size = MemixSize.iconSmall)
        Text(text, MemixTheme.type.label, color = MemixColors.onTrack)
    }
}

/**
 * Two buttons side by side at equal width, [first] then [last], `space-3` apart; stacked, [first] above [last], when
 * either label doesn't fit its half (200% font), so [last] stays last and lowest.
 */
@Composable
internal fun ShareAsTemplate(projectId: String?, onShare: (projectId: String) -> Unit) {
    ShareWithEveryone(Res.string.export_share_template, projectId, onShare)
}

@Composable
internal fun ShareWithEveryone(label: StringResource, projectId: String?, onShare: (projectId: String) -> Unit) {
    if (projectId != null) Button(stringResource(label), { onShare(projectId) }, Modifier.fillMaxWidth(), ButtonVariant.Ghost)
}

@Composable
internal fun Footer(first: @Composable (Modifier) -> Unit, last: @Composable (Modifier) -> Unit) {
    val gap = MemixSpacing.space3
    Layout(content = { first(Modifier); last(Modifier) }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gapPx) / 2
        val sideBySide = measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= half }
        val itemWidth = if (sideBySide) half else width
        val placeables = measurables.map { it.measure(Constraints.fixedWidth(itemWidth)) }
        val height = if (sideBySide) placeables.maxOf { it.height } else placeables.sumOf { it.height } + gapPx
        layout(width, height) {
            if (sideBySide) {
                placeables[0].place(0, 0)
                placeables[1].place(half + gapPx, 0)
            } else {
                placeables[0].place(0, 0)
                placeables[1].place(0, placeables[0].height + gapPx)
            }
        }
    }
}

@Composable
private fun Failed(
    state: ExportUiState,
    sizes: ScreenSizes,
    titleFocus: FocusRequester,
    onIntent: (ExportIntent) -> Unit,
    onFreeUpSpace: ((neededBytes: Long) -> Unit)?,
) {
    val failed = state.phase as? ExportPhase.Failed ?: return
    val back = Action(stringResource(Res.string.export_back_to_editor)) { onIntent(ExportIntent.BackToEditor) }
    val tryAgain = Action(stringResource(Res.string.export_try_again)) { onIntent(ExportIntent.TryAgain) }
    val freeUpSpace = onFreeUpSpace?.let { Action(stringResource(Res.string.export_free_up_space)) { it(failed.spaceNeededBytes) } }
    val (primary, secondary) = when (failed.error) {
        ExportError.STORAGE_FULL -> (freeUpSpace ?: tryAgain) to back
        ExportError.ENCODER -> {
            val lower = failed.lowerResolution?.let { Action(stringResource(Res.string.export_try_lower, it)) { onIntent(ExportIntent.TryLower) } }
            (lower ?: tryAgain) to back
        }
        ExportError.MISSING_MEDIA, ExportError.DECODER -> back to tryAgain
        ExportError.SYSTEM_STOPPED, ExportError.PROCESS_DEATH, ExportError.UNKNOWN -> tryAgain to back
    }
    PictureScreen(
        sizes,
        floor = FRAME_FLOOR,
        title = { Title(stringResource(Res.string.export_fail_heading), titleFocus) },
        picture = { MemeFrame(state.frame, Modifier.fillMaxSize()) },
    ) {
        Text(
            stringResource(failed.error.message(state.keepsRunningWhenLeft)),
            MemixTheme.type.body,
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            color = MemixColors.textSecondary,
        )
        Button(primary.label, primary.onClick, Modifier.fillMaxWidth(), ButtonVariant.Primary)
        Button(secondary.label, secondary.onClick, Modifier.fillMaxWidth())
    }
}

private class Action(val label: String, val onClick: () -> Unit)

private fun ExportError.message(keepsRunningWhenLeft: Boolean) = when (this) {
    ExportError.STORAGE_FULL -> Res.string.export_fail_space
    ExportError.ENCODER -> Res.string.export_fail_encoder
    ExportError.MISSING_MEDIA, ExportError.DECODER -> Res.string.export_fail_media
    ExportError.SYSTEM_STOPPED -> if (keepsRunningWhenLeft) Res.string.export_fail_system else Res.string.export_fail_system_ios
    ExportError.PROCESS_DEATH, ExportError.UNKNOWN -> Res.string.export_fail_other
}

/**
 * The meme's frame: the canvas shape on `stage` black, the largest that fits, with the background color and the first
 * clip's first frame placed as it sits on the canvas. Static.
 */
@Composable
private fun MemeFrame(frame: ExportFrameUi?, modifier: Modifier) {
    val picture = rememberDecoded(frame?.picture)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        if (frame == null) return@BoxWithConstraints
        Box(
            Modifier
                .aspectRatio(frame.aspectRatio, matchHeightConstraintsFirst = maxWidth / maxHeight > frame.aspectRatio)
                .background(frame.backgroundArgb?.let { Color(it.toInt()) } ?: MemixColors.stage)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            if (picture != null) {
                Image(
                    picture,
                    contentDescription = null,
                    modifier = Modifier.aspectRatio(frame.pictureAspectRatio, matchHeightConstraintsFirst = frame.pictureAspectRatio < frame.aspectRatio),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

// JPEG decoding off the main thread.
@Composable
private fun rememberDecoded(bytes: ByteArray?): ImageBitmap? {
    val decoded by produceState<ImageBitmap?>(null, bytes) {
        value = bytes?.let { withContext(Dispatchers.Default) { it.decodeToImageBitmap() } }
    }
    return decoded
}

@Composable
private fun StopSheet(open: Boolean, onIntent: (ExportIntent) -> Unit) {
    // Close, scrim and back keep exporting (spec → States).
    Sheet(open, onDismiss = { onIntent(ExportIntent.KeepExporting) }, title = stringResource(Res.string.export_stop_title)) {
        Button(stringResource(Res.string.export_keep), { onIntent(ExportIntent.KeepExporting) }, Modifier.fillMaxWidth())
        Button(stringResource(Res.string.export_stop), { onIntent(ExportIntent.Stop) }, Modifier.fillMaxWidth(), ButtonVariant.Danger)
    }
}

/** The least of the screen's height the frame keeps on Exporting and the failure state, and the result on Exported (spec P1-12 → Large font). */
private const val FRAME_FLOOR = 0.3f
internal const val RESULT_FLOOR = 0.4f
private const val PERCENT = 100f
private const val TIME_LEFT_FROM_SECONDS = 10L
private const val MILESTONE = 25
