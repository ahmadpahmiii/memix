package app.memix.feature.export

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.designsystem.component.IconButton
import app.memix.core.ui.scene.AnimatedPicture
import app.memix.core.ui.scene.SavedPictureSource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.model.project.PhotoExportFormat
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.first
import memix.feature.export.generated.resources.a11y_gif_pause
import memix.feature.export.generated.resources.a11y_gif_play
import kotlin.math.max
import memix.feature.export.generated.resources.Res
import memix.feature.export.generated.resources.export_back_to_editor
import memix.feature.export.generated.resources.export_done
import memix.feature.export.generated.resources.export_done_title
import memix.feature.export.generated.resources.export_make_another
import memix.feature.export.generated.resources.export_post_to_hub
import memix.feature.export.generated.resources.export_share_sheet_title
import memix.feature.export.generated.resources.photo_export_result_a11y
import memix.feature.export.generated.resources.photo_export_saved
import memix.feature.export.generated.resources.export_open_settings
import memix.feature.export.generated.resources.export_photos_denied_photo
import memix.feature.export.generated.resources.export_photos_failed_photo
import memix.feature.export.generated.resources.export_saved_ios
import memix.feature.export.generated.resources.export_try_again
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import app.memix.core.domain.video.SavedTo
import org.jetbrains.compose.resources.stringResource

/**
 * The Exported screen for a photo (spec docs/ux/specs/P2-08-photo-export.md → Exported screen): P1-12's screen with the saved
 * picture in place of the player (no play disc, no press state: the picture is not a control), the pill "Saved to your gallery · JPG ·
 * 1080 × 1350" on Android and "Saved to Photos · JPG · 1080 × 1350" on iOS, Share, and Make another with Done. On iOS the Photos-refused and
 * save-failed states replace the pill (spec docs/ux/specs/P7-09-photo-exported-ios.md). [pictures] decodes the saved file at the size it is shown; [onExit] leaves.
 */
@Composable
fun PhotoExportedScreen(
    state: PhotoExportedUiState,
    onIntent: (PhotoExportedIntent) -> Unit,
    pictures: SavedPictureSource,
    onExit: (ExportExit) -> Unit,
    onShareAsTemplate: (projectId: String) -> Unit,
    onPostToHub: (projectId: String) -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(state.exit) { state.exit?.let(onExit) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = state.exit == null) {
        onIntent(PhotoExportedIntent.Back)
    }
    val titleFocus = remember { FocusRequester() }
    val haptics = LocalHapticFeedback.current
    // Where the picture went: only a picture in the gallery or Photos is "saved"; a refused or failed save has no success haptic until a retry or the Settings round trip works.
    val saved = state.picture != null && state.revealed && (state.savedTo == SavedTo.GALLERY || state.savedTo == SavedTo.PHOTOS)
    // One Confirm when the file is saved and the screen shows, so after an interstitial has closed (spec P1-12 → Haptics); after a recovery it fires once, when the pill first shows.
    LaunchedEffect(saved) { if (saved) haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
    BoxWithConstraints(modifier.fillMaxSize().background(MemixColors.canvas)) {
        val screenHeight = maxHeight
        BoxWithConstraints(
            Modifier.fillMaxSize().coveredByModal(state.share.qualityTip != null).windowInsetsPadding(WindowInsets.safeDrawing).padding(MemixSpacing.space4),
        ) {
            val picture = state.picture ?: return@BoxWithConstraints
            // Decoded as soon as the file is known, so it is ready when an interstitial closes; nothing below is composed (announced, focused) before that.
            val longSidePx = with(LocalDensity.current) { max(maxWidth.roundToPx(), maxHeight.roundToPx()) }
            val decoded: ImageBitmap? by produceState<ImageBitmap?>(null, picture.location, longSidePx) {
                value = pictures.decode(picture.location, longSidePx)
            }
            val fadeMs = if (MemixTheme.reduceMotion) MemixMotion.durationPress else MemixMotion.durationSheet
            AnimatedVisibility(state.revealed, enter = fadeIn(tween(fadeMs))) {
            PictureScreen(
                ScreenSizes(area = maxHeight, screen = screenHeight),
                floor = RESULT_FLOOR,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Title(stringResource(Res.string.export_done_title), titleFocus, Modifier.weight(1f))
                        IconButton(MemixIcons.Close, stringResource(Res.string.export_back_to_editor), { onIntent(PhotoExportedIntent.BackToEditor) })
                    }
                },
                picture = { SavedPicture(picture, pictures, decoded) },
            ) {
                SavedStatus(state, picture, onOpenSettings, onIntent)
                val chooserTitle = stringResource(Res.string.export_share_sheet_title)
                // Asked again each time the screen is back in front, so an app installed meanwhile gets its tile (spec P5-05).
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onIntent(PhotoExportedIntent.RefreshShareTargets) }
                ShareRow(state.share, { onIntent(PhotoExportedIntent.ShareTo(it, chooserTitle)) })
                if (state.postsToHub) ShareWithEveryone(Res.string.export_post_to_hub, state.shareableProjectId, onPostToHub) else ShareAsTemplate(state.shareableProjectId, onShareAsTemplate)
                Footer(
                    first = { Button(stringResource(Res.string.export_make_another), { onIntent(PhotoExportedIntent.MakeAnother) }, it) },
                    last = { Button(stringResource(Res.string.export_done), { onIntent(PhotoExportedIntent.Done) }, it, ButtonVariant.Primary) },
                )
            }
            }
        }
        val chooserTitle = stringResource(Res.string.export_share_sheet_title)
        QualityTipSheet(state.share.qualityTip, onOpen = { onIntent(PhotoExportedIntent.ShareTo(it, chooserTitle)) }, onClose = { onIntent(PhotoExportedIntent.CloseQualityTip) })
        ShareToast(state.share.notice, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(MemixSpacing.space4))
    }
}

// Where the picture went (spec P7-09-photo-exported-ios.md): the pill, or on iOS the reason Photos has nothing and the one way to fix it. The message and the pill swap in place
// with no motion, each a polite live region, so the swap after the Settings round trip is announced once. Settings is offered only when it can help (access refused).
@Composable
private fun SavedStatus(state: PhotoExportedUiState, picture: SavedPictureUi, onOpenSettings: () -> Unit, onIntent: (PhotoExportedIntent) -> Unit) {
    val size = "${picture.widthPx} × ${picture.heightPx}"
    when (state.savedTo) {
        SavedTo.GALLERY -> StatusPill(stringResource(Res.string.photo_export_saved, picture.format.label, size))
        SavedTo.PHOTOS -> StatusPill(stringResource(Res.string.export_saved_ios, picture.format.label, size))
        SavedTo.NOT_SAVED -> {
            StatusMessage(stringResource(Res.string.export_photos_denied_photo))
            Button(stringResource(Res.string.export_open_settings), onOpenSettings, Modifier.fillMaxWidth())
        }
        SavedTo.SAVE_FAILED -> {
            StatusMessage(stringResource(Res.string.export_photos_failed_photo))
            Button(stringResource(Res.string.export_try_again), { onIntent(PhotoExportedIntent.TryAgain) }, Modifier.fillMaxWidth(), busy = state.saving)
        }
    }
}

@Composable
private fun StatusMessage(text: String) {
    Text(text, MemixTheme.type.body, Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, color = MemixColors.textSecondary)
}

// The saved file in the canvas shape, decoded at the size it is shown. Not a control: no press state, a description only.
@Composable
private fun SavedPicture(picture: SavedPictureUi, pictures: SavedPictureSource, decoded: ImageBitmap?) {
    val description = stringResource(Res.string.photo_export_result_a11y)
    val aspect = picture.aspectRatio
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val longSidePx = with(LocalDensity.current) { max(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val shape = Modifier
            .aspectRatio(aspect, matchHeightConstraintsFirst = maxWidth / maxHeight > aspect)
            .clip(MemixShapes.radiusLg)
            .background(MemixColors.stage)
            .semantics { contentDescription = description }
        val image = decoded
        if (picture.format == PhotoExportFormat.GIF) {
            LoopingPicture(picture.location, pictures, longSidePx, image, shape)
        } else if (image != null) {
            Image(image, contentDescription = null, modifier = shape, contentScale = ContentScale.Fit)
        } else {
            // The frame holds its place while the picture is decoded, so nothing jumps when it arrives.
            Box(shape)
        }
    }
}

// The saved GIF playing in a loop at the size it is shown (spec P4-12 -> Exported screen, photo, GIF): the whole picture is the Pause / Play target (SC 2.2.2), and with the
// system's animations off it stays on the first frame until Play. Until the frames are open the still first frame holds the place.
@Composable
private fun LoopingPicture(location: String, pictures: SavedPictureSource, longSidePx: Int, firstFrame: ImageBitmap?, shape: Modifier) {
    val animation by produceState<AnimatedPicture?>(null, location) {
        val opened = pictures.openAnimation(location)
        value = opened
        awaitDispose { opened?.close() }
    }
    val animationsOff = MemixTheme.reduceMotion
    var playing by remember { mutableStateOf(!animationsOff) }
    // Read in the draw lambda below, so a new frame redraws the picture and recomposes nothing.
    val frame = remember(location) { mutableStateOf<ImageBitmap?>(null) }
    val isPlaying = rememberUpdatedState(playing)
    LaunchedEffect(animation, longSidePx) {
        val opened = animation ?: return@LaunchedEffect
        var elapsedBeforeUs = 0L
        var resumedAt: TimeMark? = null
        var shownIndex = -1
        while (true) {
            if (isPlaying.value && resumedAt == null) resumedAt = TimeSource.Monotonic.markNow()
            if (!isPlaying.value && resumedAt != null) {
                elapsedBeforeUs += resumedAt.elapsedNow().inWholeMicroseconds
                resumedAt = null
            }
            val index = opened.timeline.frameAtLoopPosition(elapsedBeforeUs + (resumedAt?.elapsedNow()?.inWholeMicroseconds ?: 0L))
            if (index != shownIndex) {
                opened.frame(index, longSidePx)?.let {
                    frame.value = it.image
                    shownIndex = index
                }
            }
            if (isPlaying.value) withFrameNanos { } else snapshotFlow { isPlaying.value }.first { it }
        }
    }
    val action = stringResource(if (playing) Res.string.a11y_gif_pause else Res.string.a11y_gif_play)
    val tap = shape
        .clickable(interactionSource = null, indication = null, onClickLabel = action, role = Role.Button) { playing = !playing }
        .drawBehind {
            val shown = frame.value ?: firstFrame ?: return@drawBehind
            drawImage(shown, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        }
    Box(tap)
}
