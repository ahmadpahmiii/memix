package app.memix.feature.photoeditor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.domain.image.MakeHdUseCase
import app.memix.core.model.project.PixelSize
import app.memix.core.ui.look.CompareButton
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.cutout_apply
import memix.feature.photo_editor.generated.resources.cutout_cancel_a11y
import memix.feature.photo_editor.generated.resources.cutout_privacy
import memix.feature.photo_editor.generated.resources.erase_not_saved
import memix.feature.photo_editor.generated.resources.hd_compare
import memix.feature.photo_editor.generated.resources.hd_done
import memix.feature.photo_editor.generated.resources.hd_working
import memix.feature.photo_editor.generated.resources.make_hd
import org.jetbrains.compose.resources.stringResource

/** The Make HD screen (L-69, spec docs/ux/specs/L-69-make-hd.md): it starts at once, then shows the big picture, with the old one while Compare is held. */
@Composable
internal fun HdScreen(session: PictureToolUi, bitmaps: SceneBitmaps, makeHd: MakeHdUseCase, onIntent: (PhotoEditorIntent) -> Unit) {
    var progress by remember(session.path) { mutableFloatStateOf(0f) }
    var old by remember(session.path) { mutableStateOf<ImageBitmap?>(null) }
    val made by produceState<ImageBitmap?>(null, session.path) {
        old = bitmaps.cutOutSource(session.path, MakeHdUseCase.MOST_LONG_SIDE_PX)?.image
        value = old?.let { picture -> bitmaps.hdPicture(picture, makeHd) { progress = it } }
        if (value == null) onIntent(PhotoEditorIntent.MakeHdFailed)
    }
    HdContent(session, old, made, { progress }, onApply = { picture ->
        onIntent(PhotoEditorIntent.PictureToolApply(bitmaps.encodePng(picture), PixelSize(picture.width, picture.height)))
    }, onIntent)
}

@Composable
internal fun HdContent(session: PictureToolUi, old: ImageBitmap?, made: ImageBitmap?, progress: () -> Float, onApply: suspend (ImageBitmap) -> Unit, onIntent: (PhotoEditorIntent) -> Unit) {
    val scope = rememberCoroutineScope()
    var comparing by remember { mutableStateOf(false) }
    var isApplying by remember { mutableStateOf(false) }
    var showsNotSaved by remember { mutableStateOf(false) }
    LaunchedEffect(session.failures) {
        showsNotSaved = session.failures > 0
        delay(NOTICE_MILLIS)
        showsNotSaved = false
    }
    Column(Modifier.fillMaxSize().background(MemixColors.canvas).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(MemixSpacing.space1), verticalAlignment = Alignment.CenterVertically) {
            IconButton(MemixIcons.Close, stringResource(Res.string.cutout_cancel_a11y), { onIntent(PhotoEditorIntent.PictureToolClosed) })
            Text(stringResource(Res.string.make_hd), MemixTheme.type.title, Modifier.weight(1f).padding(horizontal = MemixSpacing.space2).semantics { heading() })
        }
        Stage(old, if (comparing) old else made ?: old, Modifier.weight(1f)) {
            if (showsNotSaved) stringResource(Res.string.erase_not_saved).let { Pill(it, announce = it) }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = MemixSize.touchTarget * BOTTOM_AREA_MAX_ROWS).background(MemixColors.surface).verticalScroll(rememberScrollState()).padding(MemixSpacing.space4),
            verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        ) {
            if (old == null || made == null) {
                val working = stringResource(Res.string.hd_working)
                Text(working, MemixTheme.type.body)
                ProgressBar(progress(), working)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.hd_done, old.width, old.height, made.width, made.height), MemixTheme.type.body, Modifier.weight(1f))
                    CompareButton(comparing, stringResource(Res.string.hd_compare)) { comparing = it }
                }
                Button(stringResource(Res.string.cutout_apply), {
                    if (!isApplying) scope.launch {
                        isApplying = true
                        onApply(made)
                        isApplying = false
                    }
                }, Modifier.fillMaxWidth(), variant = ButtonVariant.Primary)
            }
            Text(stringResource(Res.string.cutout_privacy), MemixTheme.type.caption, color = MemixColors.textSecondary)
        }
    }
}

// The picture, which two fingers pinch and any finger moves; the old and the new one lie in the same place.
@Composable
private fun Stage(old: ImageBitmap?, shown: ImageBitmap?, modifier: Modifier, message: @Composable () -> Unit) {
    val view = remember { CutOutView() }
    val currentOld by rememberUpdatedState(old)
    Box(
        modifier.fillMaxWidth().background(MemixColors.stage).clip(MemixShapes.radiusMd).onSizeChanged { view.stage = it }
            .pointerInput(Unit) { detectTransformGestures { centroid, pan, zoom, _ -> currentOld?.let { view.transform(zoom, pan, centroid, it.width, it.height) } } },
    ) {
        if (shown != null && old != null) {
            Canvas(Modifier.fillMaxSize()) {
                val rect = view.pictureRect(old.width, old.height) ?: return@Canvas
                drawImage(
                    shown,
                    srcSize = IntSize(shown.width, shown.height),
                    dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                    dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
        Box(Modifier.fillMaxSize().padding(MemixSpacing.space3), contentAlignment = Alignment.TopCenter) { message() }
    }
}

private const val NOTICE_MILLIS = 3000L
private const val BOTTOM_AREA_MAX_ROWS = 7
