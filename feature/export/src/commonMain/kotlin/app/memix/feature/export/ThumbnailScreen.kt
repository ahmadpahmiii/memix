package app.memix.feature.export

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.focusRing
import app.memix.core.domain.photo.RenderedPhoto
import app.memix.core.domain.thumbnail.MAX_TITLE_CHARACTERS
import app.memix.core.domain.thumbnail.TitlePlace
import app.memix.core.domain.video.SavedTo
import app.memix.core.model.project.Canvas
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.TextLook
import app.memix.core.model.project.TextLookCatalog
import app.memix.core.model.project.Transform
import app.memix.core.model.text.takeGraphemes
import app.memix.core.ui.NameField
import app.memix.core.ui.scene.SceneBitmap
import app.memix.core.ui.scene.SceneCaptions
import app.memix.core.ui.scene.SceneImages
import app.memix.core.ui.scene.drawPhotoScene
import app.memix.core.ui.spokenTime
import app.memix.core.ui.text.textLookNameOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import memix.feature.export.generated.resources.Res
import memix.feature.export.generated.resources.export_fail_space
import memix.feature.export.generated.resources.export_open_settings
import memix.feature.export.generated.resources.export_saved_ios
import memix.feature.export.generated.resources.photo_export_saved
import memix.feature.export.generated.resources.thumbnail_a11y
import memix.feature.export.generated.resources.thumbnail_back
import memix.feature.export.generated.resources.thumbnail_bottom
import memix.feature.export.generated.resources.thumbnail_change
import memix.feature.export.generated.resources.thumbnail_fail
import memix.feature.export.generated.resources.thumbnail_fail_access
import memix.feature.export.generated.resources.thumbnail_fail_photo
import memix.feature.export.generated.resources.thumbnail_middle
import memix.feature.export.generated.resources.thumbnail_moment
import memix.feature.export.generated.resources.thumbnail_more
import memix.feature.export.generated.resources.thumbnail_own_photo
import memix.feature.export.generated.resources.thumbnail_place
import memix.feature.export.generated.resources.thumbnail_profile
import memix.feature.export.generated.resources.thumbnail_save
import memix.feature.export.generated.resources.thumbnail_tip
import memix.feature.export.generated.resources.thumbnail_title
import memix.feature.export.generated.resources.thumbnail_top
import memix.feature.export.generated.resources.thumbnail_words
import memix.feature.export.generated.resources.thumbnail_words_hint
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/**
 * The thumbnail of a finished video (L-42, spec docs/ux/specs/L-42-thumbnail.md): a moment of the video or a photo, a title, and a look for it, next to how it looks on a
 * profile. Once saved, the same screen says how to use it. [onPickPhoto] opens the gallery, [onOpenSettings] Memix's page in the phone's settings.
 */
@Composable
fun ThumbnailScreen(
    state: ThumbnailUiState,
    onIntent: (ThumbnailIntent) -> Unit,
    captions: SceneCaptions,
    onPickPhoto: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: (ThumbnailExit) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(state.exit) { state.exit?.let(onExit) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = state.exit == null) { onIntent(ThumbnailIntent.Back) }
    val titleFocus = remember { FocusRequester() }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    // The keyboard leaves room for the picture and the words only.
    val isTyping by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    BoxWithConstraints(modifier.fillMaxSize().background(MemixColors.canvas)) {
        val screenHeight = maxHeight
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(MemixSpacing.space4)) {
            PictureScreen(
                ScreenSizes(area = maxHeight, screen = screenHeight),
                floor = STAGE_FLOOR,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Title(stringResource(Res.string.thumbnail_title), titleFocus, Modifier.weight(1f))
                        IconButton(MemixIcons.Close, stringResource(Res.string.thumbnail_back), { onIntent(ThumbnailIntent.Back) })
                    }
                },
                picture = { Stage(state, captions) },
            ) {
                val saved = state.saved
                if (saved != null) Saved(saved, onIntent) else Choices(state, isTyping, captions, onPickPhoto, onOpenSettings, onIntent)
            }
        }
    }
}

// The thumbnail, and next to it the part a profile page shows at the size it has there: a third of the screen's width.
@Composable
private fun Stage(state: ThumbnailUiState, captions: SceneCaptions) {
    val canvas = state.canvas ?: return
    val images = remember { ThumbnailImages() }
    LaunchedEffect(state.picture) {
        val bytes = state.picture ?: return@LaunchedEffect
        val image = withContext(Dispatchers.Default) { decoded(bytes) } ?: return@LaunchedEffect
        images.shown = SceneBitmap(image, state.pictureSize ?: PixelSize(image.width, image.height))
    }
    val aspect = canvas.widthPx.toFloat() / canvas.heightPx
    val spoken = stringResource(Res.string.thumbnail_a11y)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val profileWidth = maxWidth / PROFILE_COLUMNS
        // Its label has room for two lines; where the stage is too low for all of it (large text, a phone on its side), the thumbnail stands alone.
        val labelHeight = with(LocalDensity.current) { MemixTheme.type.caption.lineHeight.toDp() } * 2
        val hasProfile = aspect <= 1f && maxHeight >= profileWidth / PROFILE_ASPECT + MemixSpacing.space2 + labelHeight
        val room = if (hasProfile) maxWidth - profileWidth - MemixSpacing.space4 else maxWidth
        val height = minOf(maxHeight, room / aspect)
        Row(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space4), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(height * aspect, height)
                    .clip(MemixShapes.radiusLg)
                    .background(MemixColors.stage)
                    .drawBehind { drawPhotoScene(canvas, state.layers, images, captions = captions) }
                    .semantics { contentDescription = spoken },
            )
            if (hasProfile) {
                Column(Modifier.width(profileWidth), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                    ProfileTile(canvas, aspect, state, images, captions)
                    Text(stringResource(Res.string.thumbnail_profile), MemixTheme.type.caption, color = MemixColors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ProfileTile(canvas: Canvas, aspect: Float, state: ThumbnailUiState, images: SceneImages, captions: SceneCaptions) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(PROFILE_ASPECT)
            .clip(MemixShapes.radiusSm)
            .background(MemixColors.stage)
            .drawBehind {
                val width = maxOf(size.width, size.height * aspect)
                val height = width / aspect
                inset(horizontal = (size.width - width) / 2, vertical = (size.height - height) / 2) { drawPhotoScene(canvas, state.layers, images, captions = captions) }
            },
    )
}

/** The one picture of the scene, whatever path it is asked by: it has no file yet. */
private class ThumbnailImages : SceneImages {
    var shown by mutableStateOf<SceneBitmap?>(null)

    override fun imageOf(path: String): SceneBitmap? = shown

    override fun appearanceOf(path: String): Float = 1f
}

private fun decoded(bytes: ByteArray): ImageBitmap? = try {
    bytes.decodeToImageBitmap()
} catch (e: Exception) {
    // Each phone's decoder has its own exceptions; without a picture the title stands on black.
    null
}

@Composable
private fun ColumnScope.Choices(
    state: ThumbnailUiState,
    isTyping: Boolean,
    captions: SceneCaptions,
    onPickPhoto: () -> Unit,
    onOpenSettings: () -> Unit,
    onIntent: (ThumbnailIntent) -> Unit,
) {
    if (!isTyping) {
        Row(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalAlignment = Alignment.CenterVertically) {
            MomentStrip(state, { onIntent(ThumbnailIntent.PickMoment(it)) }, Modifier.weight(1f))
            IconButton(MemixIcons.Photo, stringResource(Res.string.thumbnail_own_photo), onPickPhoto)
        }
    }
    val field = rememberTextFieldState(state.text)
    val fieldFocus = remember { FocusRequester() }
    val currentOnIntent by rememberUpdatedState(onIntent)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { currentOnIntent(ThumbnailIntent.Type(it)) } }
    NameField(
        field,
        stringResource(Res.string.thumbnail_words),
        fieldFocus,
        enabled = !state.isWorking,
        limit = { it.takeGraphemes(MAX_TITLE_CHARACTERS) },
        hint = stringResource(Res.string.thumbnail_words_hint),
    )
    if (isTyping) return
    if (state.text.isNotBlank()) {
        Looks(state.lookId, captions) { onIntent(ThumbnailIntent.PickLook(it)) }
        val places = listOf(Res.string.thumbnail_top, Res.string.thumbnail_middle, Res.string.thumbnail_bottom).map { Segment(stringResource(it)) }
        SegmentedChoice(places, state.place.ordinal, { onIntent(ThumbnailIntent.PickPlace(TitlePlace.entries[it])) }, stringResource(Res.string.thumbnail_place))
    }
    state.problem?.let { Problem(it, onOpenSettings) }
    Footer(
        first = { Button(stringResource(Res.string.thumbnail_more), { onIntent(ThumbnailIntent.MoreTools) }, it, busy = state.isWorking) },
        last = { Button(stringResource(Res.string.thumbnail_save), { onIntent(ThumbnailIntent.Save) }, it, ButtonVariant.Primary, busy = state.isWorking) },
    )
}

@Composable
private fun Problem(problem: ThumbnailProblem, onOpenSettings: () -> Unit) {
    val text = when (problem) {
        ThumbnailProblem.NO_SPACE -> Res.string.export_fail_space
        ThumbnailProblem.NO_ACCESS -> Res.string.thumbnail_fail_access
        ThumbnailProblem.PHOTO -> Res.string.thumbnail_fail_photo
        ThumbnailProblem.OTHER -> Res.string.thumbnail_fail
    }
    Text(stringResource(text), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MemixColors.textSecondary)
    if (problem == ThumbnailProblem.NO_ACCESS) Button(stringResource(Res.string.export_open_settings), onOpenSettings, Modifier.fillMaxWidth())
}

@Composable
private fun Saved(saved: RenderedPhoto, onIntent: (ThumbnailIntent) -> Unit) {
    val size = "${saved.pixelSize.widthPx} × ${saved.pixelSize.heightPx}"
    StatusPill(stringResource(if (saved.savedTo == SavedTo.PHOTOS) Res.string.export_saved_ios else Res.string.photo_export_saved, saved.format.label, size))
    Text(stringResource(Res.string.thumbnail_tip), MemixTheme.type.body)
    Footer(
        first = { Button(stringResource(Res.string.thumbnail_change), { onIntent(ThumbnailIntent.ChangeIt) }, it) },
        last = { Button(stringResource(Res.string.thumbnail_back), { onIntent(ThumbnailIntent.Back) }, it, ButtonVariant.Primary) },
    )
}

// Eight frames of the finished video; a tap or a drag picks the moment under the finger.
@Composable
private fun MomentStrip(state: ThumbnailUiState, onPick: (Long) -> Unit, modifier: Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val position by rememberUpdatedState(state.positionUs)
    val lengthUs = state.lengthUs
    val currentOnPick by rememberUpdatedState(onPick)
    fun pickAt(x: Float, width: Int) = currentOnPick((x / width.coerceAtLeast(1) * lengthUs).toLong())
    val label = stringResource(Res.string.thumbnail_moment)
    val time = spokenTime(state.positionUs)
    Row(
        modifier
            .height(MemixSize.touchTarget)
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .focusable(interactionSource = interactionSource)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> currentOnPick(position + STEP_US)
                    Key.DirectionLeft -> currentOnPick(position - STEP_US)
                    else -> return@onKeyEvent false
                }
                true
            }
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = time
                progressBarRangeInfo = ProgressBarRangeInfo(position.toFloat(), 0f..lengthUs.toFloat().coerceAtLeast(1f))
                setProgress { target ->
                    currentOnPick(if (target > position) position + STEP_US else position - STEP_US)
                    true
                }
            }
            .pointerInput(lengthUs) { detectTapGestures { pickAt(it.x, size.width) } }
            .pointerInput(lengthUs) { detectHorizontalDragGestures(onDragStart = { pickAt(it.x, size.width) }) { change, _ -> pickAt(change.position.x, size.width) } }
            .drawWithContent {
                drawContent()
                // Your own photo is no moment of the video.
                if (state.pictureSize != null || lengthUs <= 0L) return@drawWithContent
                val width = MemixSize.edgeHandleThickness.toPx()
                val left = (position.toFloat() / lengthUs * size.width - width / 2).coerceIn(0f, size.width - width)
                drawRoundRect(MemixColors.selection, Offset(left, 0f), Size(width, size.height), CornerRadius(width / 2))
            },
    ) {
        state.strip.forEach { bytes ->
            val image by produceState<ImageBitmap?>(null, bytes) { value = bytes?.let { withContext(Dispatchers.Default) { decoded(it) } } }
            Box(Modifier.weight(1f).fillMaxHeight()) { image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        }
    }
}

@Composable
private fun Looks(current: String, captions: SceneCaptions, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        TextLookCatalog.all.forEach { look -> LookTile(look, look.id == current, captions) { onPick(look.id) } }
    }
}

@Composable
private fun LookTile(look: TextLook, isCurrent: Boolean, captions: SceneCaptions, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val name = textLookNameOf(look.id)?.let { stringResource(it) }.orEmpty()
    Box(
        Modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .size(MemixSize.listThumbSize)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .then(if (isCurrent) Modifier.border(MemixStroke.strokeSelection, MemixColors.selection, MemixShapes.radiusMd) else Modifier)
            .clickable(interactionSource, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = name
                selected = isCurrent
            }
            .drawBehind {
                // Laid out on a canvas as wide as a video's shorter side, as the stage does.
                scale(size.width / LOOK_CANVAS_PX, pivot = Offset.Zero) { captions.draw(this, LOOK_SAMPLE, look.style, Transform(scale = LOOK_SCALE), 1f, LOOK_CANVAS_PX, LOOK_CANVAS_PX) }
            },
    )
}

private const val STAGE_FLOOR = 0.25f
private const val PROFILE_COLUMNS = 3
private const val PROFILE_ASPECT = 3f / 4f
private const val STEP_US = 100_000L
private const val LOOK_CANVAS_PX = 1080
private const val LOOK_SCALE = 5f

/** Letters, not a word: the same in every language. */
private const val LOOK_SAMPLE = "Aa"
