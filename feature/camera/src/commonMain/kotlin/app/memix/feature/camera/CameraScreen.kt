package app.memix.feature.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.PlayDisc
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.designsystem.focusRing
import app.memix.core.domain.camera.CameraEvent
import app.memix.core.domain.camera.CameraFailure
import app.memix.core.domain.video.ResultPlayer
import app.memix.core.ui.soundPositionText
import memix.feature.camera.generated.resources.Res
import memix.feature.camera.generated.resources.camera_again
import memix.feature.camera.generated.resources.camera_close
import memix.feature.camera.generated.resources.camera_countdown_a11y
import memix.feature.camera.generated.resources.camera_ends_early
import memix.feature.camera.generated.resources.camera_leave_body
import memix.feature.camera.generated.resources.camera_leave_drop
import memix.feature.camera.generated.resources.camera_leave_keep
import memix.feature.camera.generated.resources.camera_leave_title
import memix.feature.camera.generated.resources.camera_light_off
import memix.feature.camera.generated.resources.camera_light_on
import memix.feature.camera.generated.resources.camera_no_access_body
import memix.feature.camera.generated.resources.camera_no_access_title
import memix.feature.camera.generated.resources.camera_no_sound
import memix.feature.camera.generated.resources.camera_open_settings
import memix.feature.camera.generated.resources.camera_pause_a11y
import memix.feature.camera.generated.resources.camera_play_a11y
import memix.feature.camera.generated.resources.camera_problem_busy
import memix.feature.camera.generated.resources.camera_problem_failed
import memix.feature.camera.generated.resources.camera_problem_none
import memix.feature.camera.generated.resources.camera_problem_storage
import memix.feature.camera.generated.resources.camera_record
import memix.feature.camera.generated.resources.camera_recording_a11y
import memix.feature.camera.generated.resources.camera_stop
import memix.feature.camera.generated.resources.camera_stop_countdown
import memix.feature.camera.generated.resources.camera_switch
import memix.feature.camera.generated.resources.camera_timer_none
import memix.feature.camera.generated.resources.camera_timer_seconds
import memix.feature.camera.generated.resources.camera_timer_short
import memix.feature.camera.generated.resources.camera_use
import memix.feature.camera.generated.resources.camera_words
import org.jetbrains.compose.resources.stringResource

/** The phone's own dialogs and settings, which the composition root hands over. */
@Stable
class CameraPermissions(
    val read: () -> CameraAccess,
    /** Asks for the camera, then the microphone; answers once both dialogs are gone, or at once when there is nothing left to ask. */
    val ask: (onAnswered: () -> Unit) -> Unit,
    val openSettings: () -> Unit,
)

/**
 * The camera inside Memix with a teleprompter (L-64, spec docs/ux/specs/L-64-camera.md). [camera] is the phone's camera and [clipSurface] a player's picture,
 * both from the engine. [onUse] gets the clip the user wants.
 */
@Composable
fun CameraScreen(
    state: CameraUiState,
    permissions: CameraPermissions,
    onIntent: (CameraIntent) -> Unit,
    onUse: (location: String) -> Unit,
    onClose: () -> Unit,
    camera: @Composable (state: CameraUiState, onEvent: (CameraEvent) -> Unit, modifier: Modifier) -> Unit,
    clipSurface: @Composable (player: ResultPlayer, modifier: Modifier) -> Unit,
) {
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.isClosing) { if (state.isClosing) currentOnClose() }
    AskOnce(state.access, permissions, onIntent)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onIntent(CameraIntent.AppStopped) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = state.stage != CameraStage.Ready && !state.asksToLeave) { onIntent(CameraIntent.Back) }
    val isCovered = state.isWordsSheetOpen || state.asksToLeave
    Box(Modifier.fillMaxSize().background(MemixColors.stage)) {
        Box(Modifier.fillMaxSize().coveredByModal(isCovered)) {
            val access = state.access
            when {
                access == null -> Unit
                !access.camera -> NoAccess(onIntent, permissions.openSettings)
                else -> {
                    Picture(state, onIntent, camera, clipSurface)
                    Controls(state, onIntent, onUse, permissions.openSettings)
                }
            }
        }
        WordsSheet(state.isWordsSheetOpen, state.teleprompter, onIntent)
        LeaveSheet(state.asksToLeave, onIntent)
    }
}

// The dialogs come up once, as the screen opens; afterwards a change in the phone's settings is read when the user comes back.
@Composable
private fun AskOnce(access: CameraAccess?, permissions: CameraPermissions, onIntent: (CameraIntent) -> Unit) {
    val asked by rememberUpdatedState(access != null)
    LaunchedEffect(permissions) { if (!asked) permissions.ask { onIntent(CameraIntent.AccessRead(permissions.read())) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (asked) onIntent(CameraIntent.AccessRead(permissions.read())) }
}

// The camera's picture is as tall as a vertical video, so what is on the screen is what gets recorded; the clip is watched in the same place.
@Composable
private fun BoxScope.Picture(
    state: CameraUiState,
    onIntent: (CameraIntent) -> Unit,
    camera: @Composable (CameraUiState, (CameraEvent) -> Unit, Modifier) -> Unit,
    clipSurface: @Composable (ResultPlayer, Modifier) -> Unit,
) {
    val shape = Modifier.align(Alignment.TopCenter).aspectRatio(VERTICAL)
    when (val stage = state.stage) {
        is CameraStage.Review -> Clip(stage.player, clipSurface, { onIntent(CameraIntent.TogglePlayback) }, shape)
        else -> camera(state, { onIntent(CameraIntent.FromCamera(it)) }, shape)
    }
}

@Composable
private fun Clip(player: ResultPlayer, surface: @Composable (ResultPlayer, Modifier) -> Unit, onToggle: () -> Unit, modifier: Modifier) {
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val label = stringResource(if (isPlaying) Res.string.camera_pause_a11y else Res.string.camera_play_a11y)
    Box(
        modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onToggle).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        surface(player, Modifier.fillMaxSize())
        AnimatedVisibility(!isPlaying, enter = fadeIn(tween(MemixMotion.durationPress)), exit = fadeOut(tween(MemixMotion.durationPress))) { PlayDisc() }
    }
}

@Composable
private fun Controls(state: CameraUiState, onIntent: (CameraIntent) -> Unit, onUse: (String) -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(MemixSpacing.space3),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val stage = state.stage
        // While it records, the words take the place of the buttons: the nearer to the lens, the less the eyes wander.
        if (stage == CameraStage.Ready || stage is CameraStage.Review) TopBar(state, onIntent)
        if (stage !is CameraStage.Review && state.teleprompter.words.isNotBlank()) {
            TeleprompterView(state.teleprompter, isRecording = stage is CameraStage.Recording && stage.seconds != null)
        }
        Middle(stage)
        Notice(state, onOpenSettings)
        if (stage is CameraStage.Review) ReviewButtons(stage, onIntent, onUse) else RecordRow(state, onIntent)
    }
}

@Composable
private fun TopBar(state: CameraUiState, onIntent: (CameraIntent) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        OverPicture { IconButton(MemixIcons.Close, stringResource(Res.string.camera_close), { onIntent(CameraIntent.Back) }) }
        Spacer(Modifier.weight(1f))
        if (state.stage != CameraStage.Ready) return@Row
        if (state.hasLight) {
            val name = stringResource(if (state.lightOn) Res.string.camera_light_off else Res.string.camera_light_on)
            OverPicture { IconButton(MemixIcons.Light, name, { onIntent(CameraIntent.ToggleLight) }, tint = if (state.lightOn) MemixColors.primary else MemixColors.text) }
        }
        TimerButton(state.timer) { onIntent(CameraIntent.NextTimer) }
    }
}

// The seconds stand beside the stopwatch, so the state is there to read and not only a color.
@Composable
private fun TimerButton(timer: CameraTimer, onClick: () -> Unit) {
    val spoken = if (timer == CameraTimer.OFF) stringResource(Res.string.camera_timer_none) else stringResource(Res.string.camera_timer_seconds, timer.seconds)
    val interactions = remember { MutableInteractionSource() }
    Row(
        Modifier
            .focusRing(interactions, MemixShapes.radiusFull)
            .defaultMinSize(MemixSize.touchTarget, MemixSize.touchTarget)
            .clip(MemixShapes.radiusFull)
            .background(MemixColors.scrim)
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = MemixSpacing.space3),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space1, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MemixIcons.Timer, contentDescription = null, tint = if (timer == CameraTimer.OFF) MemixColors.text else MemixColors.primary)
        if (timer != CameraTimer.OFF) Text(stringResource(Res.string.camera_timer_short, timer.seconds), MemixTheme.type.label, color = MemixColors.primary)
    }
}

// Whatever the camera shows behind it, an icon on this keeps its contrast.
@Composable
private fun OverPicture(content: @Composable () -> Unit) {
    Box(Modifier.clip(MemixShapes.radiusFull).background(MemixColors.scrim)) { content() }
}

@Composable
private fun ColumnScope.Middle(stage: CameraStage) {
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (stage !is CameraStage.CountingDown) return@Box
        val announcement = stringResource(Res.string.camera_countdown_a11y, stage.from)
        Text(
            stage.secondsLeft.toString(),
            MemixTheme.type.displayXl,
            Modifier
                .clip(MemixShapes.radiusLg)
                .background(MemixColors.scrim)
                .padding(horizontal = MemixSpacing.space6, vertical = MemixSpacing.space3)
                .clearAndSetSemantics { liveRegion = LiveRegionMode.Polite; contentDescription = announcement },
            maxLines = 1,
        )
    }
}

@Composable
private fun Notice(state: CameraUiState, onOpenSettings: () -> Unit) {
    val stage = state.stage
    val problem = state.problem
    val isMute = state.access?.microphone == false && stage == CameraStage.Ready
    val text = when {
        stage is CameraStage.Review && stage.endsEarly -> stringResource(Res.string.camera_ends_early)
        stage != CameraStage.Ready -> return
        problem != null -> stringResource(problem.message())
        isMute -> stringResource(Res.string.camera_no_sound)
        else -> return
    }
    Column(
        Modifier.clip(MemixShapes.radiusMd).background(MemixColors.scrim).padding(MemixSpacing.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, MemixTheme.type.label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, textAlign = TextAlign.Center)
        if (isMute && problem == null) Button(stringResource(Res.string.camera_open_settings), onOpenSettings, variant = ButtonVariant.Quiet)
    }
}

private fun CameraFailure.message() = when (this) {
    CameraFailure.NO_CAMERA -> Res.string.camera_problem_none
    CameraFailure.BUSY -> Res.string.camera_problem_busy
    CameraFailure.STORAGE_FULL -> Res.string.camera_problem_storage
    CameraFailure.FILMING -> Res.string.camera_problem_failed
}

@Composable
private fun RecordRow(state: CameraUiState, onIntent: (CameraIntent) -> Unit) {
    val stage = state.stage
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (stage == CameraStage.Ready) WordsButton { onIntent(CameraIntent.OpenWords) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2), horizontalAlignment = Alignment.CenterHorizontally) {
            if (stage is CameraStage.Recording) RunningTime(stage.seconds ?: 0)
            RecordButton(stage) { onIntent(CameraIntent.Record) }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (stage == CameraStage.Ready && state.canSwitch) OverPicture { IconButton(MemixIcons.Replace, stringResource(Res.string.camera_switch), { onIntent(CameraIntent.SwitchCamera) }) }
        }
    }
}

// Named on the screen: few people know the icon of a teleprompter.
@Composable
private fun WordsButton(onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    Column(
        Modifier
            .focusRing(interactions, MemixShapes.radiusMd)
            .defaultMinSize(MemixSize.touchTarget, MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.scrim)
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .padding(MemixSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(MemixIcons.Teleprompter, contentDescription = null, tint = MemixColors.text)
        Text(stringResource(Res.string.camera_words), MemixTheme.type.label, textAlign = TextAlign.Center)
    }
}

@Composable
private fun RunningTime(seconds: Int) {
    val spoken = stringResource(Res.string.camera_recording_a11y)
    Row(
        Modifier
            .clip(MemixShapes.radiusFull)
            .background(MemixColors.scrim)
            .padding(horizontal = MemixSpacing.space3, vertical = MemixSpacing.space1)
            // Said once as it starts; the running seconds are for the eyes.
            .clearAndSetSemantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(MemixSpacing.space2).background(MemixColors.danger, MemixShapes.radiusFull))
        Text(soundPositionText(seconds * MICROS_PER_SECOND), MemixTheme.type.timecode)
    }
}

@Composable
private fun RecordButton(stage: CameraStage, onClick: () -> Unit) {
    val name = stringResource(
        when (stage) {
            is CameraStage.CountingDown -> Res.string.camera_stop_countdown
            is CameraStage.Recording, CameraStage.Finishing -> Res.string.camera_stop
            else -> Res.string.camera_record
        },
    )
    val interactions = remember { MutableInteractionSource() }
    Box(
        Modifier
            .focusRing(interactions, MemixShapes.radiusFull)
            .size(MemixSize.recordButtonSize)
            .clip(MemixShapes.radiusFull)
            .background(MemixColors.selection)
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        val isRunning = stage != CameraStage.Ready
        Box(
            Modifier
                .size(if (isRunning) MemixSpacing.space6 else MemixSize.recordDiscSize)
                .background(MemixColors.danger, if (isRunning) MemixShapes.radiusSm else MemixShapes.radiusFull),
        )
    }
}

@Composable
private fun ReviewButtons(review: CameraStage.Review, onIntent: (CameraIntent) -> Unit, onUse: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Button(stringResource(Res.string.camera_again), { onIntent(CameraIntent.RecordAgain) }, Modifier.fillMaxWidth())
        Button(stringResource(Res.string.camera_use), { onUse(review.location) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
    }
}

@Composable
private fun NoAccess(onIntent: (CameraIntent) -> Unit, onOpenSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(MemixSpacing.space3)) {
        IconButton(MemixIcons.Close, stringResource(Res.string.camera_close), { onIntent(CameraIntent.Back) })
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(MemixSpacing.space3),
            verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4, Alignment.CenterVertically),
        ) {
            Icon(MemixIcons.Camera, contentDescription = null, tint = MemixColors.textSecondary, size = MemixSize.iconLarge)
            Text(stringResource(Res.string.camera_no_access_title), MemixTheme.type.titleL, Modifier.semantics { heading() })
            Text(stringResource(Res.string.camera_no_access_body), MemixTheme.type.body, color = MemixColors.textSecondary)
            Button(stringResource(Res.string.camera_open_settings), onOpenSettings, Modifier.fillMaxWidth(), ButtonVariant.Primary)
        }
    }
}

@Composable
private fun LeaveSheet(visible: Boolean, onIntent: (CameraIntent) -> Unit) {
    Sheet(visible, { onIntent(CameraIntent.KeepClip) }, stringResource(Res.string.camera_leave_title)) {
        Text(stringResource(Res.string.camera_leave_body), MemixTheme.type.body, color = MemixColors.textSecondary)
        Button(stringResource(Res.string.camera_leave_drop), { onIntent(CameraIntent.ThrowAway) }, Modifier.fillMaxWidth(), ButtonVariant.Danger)
        Button(stringResource(Res.string.camera_leave_keep), { onIntent(CameraIntent.KeepClip) }, Modifier.fillMaxWidth())
    }
}

private const val VERTICAL = 9f / 16f
private const val MICROS_PER_SECOND = 1_000_000L
