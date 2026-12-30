package app.memix.feature.photoeditor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import app.memix.core.domain.image.MakeHdUseCase
import app.memix.core.model.project.CutOutCatalog
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Stroke
import app.memix.core.ui.scene.drawRefineStroke
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.editor_redo
import memix.core.ui.generated.resources.editor_undo
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.cutout_apply
import memix.feature.photo_editor.generated.resources.cutout_cancel_a11y
import memix.feature.photo_editor.generated.resources.cutout_erase
import memix.feature.photo_editor.generated.resources.cutout_fit
import memix.feature.photo_editor.generated.resources.cutout_privacy
import memix.feature.photo_editor.generated.resources.erase_failed
import memix.feature.photo_editor.generated.resources.erase_hint
import memix.feature.photo_editor.generated.resources.erase_not_saved
import memix.feature.photo_editor.generated.resources.erase_object
import memix.feature.photo_editor.generated.resources.erase_paint_first
import memix.feature.photo_editor.generated.resources.erase_working
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The Erase object (L-16, spec docs/ux/specs/L-16-erase-object.md) or Make HD (L-69) screen over the editor: a mode like the cut-out screen, with its motion. Back, Close and Escape discard;
// Apply commits.
@Composable
internal fun PictureToolOverlay(state: PhotoEditorUiState, bitmaps: SceneBitmaps, makeHd: MakeHdUseCase, onIntent: (PhotoEditorIntent) -> Unit) {
    val reduceMotion = MemixTheme.reduceMotion
    // Kept for the slide-out, once the session is gone.
    val last = remember { arrayOfNulls<PictureToolUi>(1) }
    state.pictureTool?.let { last[0] = it }
    AnimatedVisibility(
        state.pictureTool != null,
        enter = if (reduceMotion) fadeIn(tween(MemixMotion.durationPress)) else slideInVertically(tween(MemixMotion.durationSheet)) { it },
        exit = if (reduceMotion) fadeOut(tween(MemixMotion.durationPress)) else slideOutVertically(tween(MemixMotion.durationSheet)) { it },
    ) {
        val session = last[0] ?: return@AnimatedVisibility
        if (session.tool == PhotoEdit.MAKE_HD) HdScreen(session, bitmaps, makeHd, onIntent) else EraserScreen(session, bitmaps, onIntent)
    }
}

@Composable
private fun EraserScreen(session: PictureToolUi, bitmaps: SceneBitmaps, onIntent: (PhotoEditorIntent) -> Unit) {
    val edits by produceState<EraserEdits?>(null, session.path) { value = bitmaps.eraserEdits(session.path) }
    EraserContent(session, edits, onApply = { made ->
        val png = bitmaps.encodePng(made.picture)
        onIntent(PhotoEditorIntent.PictureToolApply(png, PixelSize(made.picture.width, made.picture.height)))
    }, onIntent)
}

@Composable
internal fun EraserContent(session: PictureToolUi, edits: EraserEdits?, onApply: suspend (EraserEdits) -> Unit, onIntent: (PhotoEditorIntent) -> Unit) {
    val scope = rememberCoroutineScope()
    val view = remember { CutOutView() }
    var sizeIndex by remember { mutableIntStateOf(CutOutCatalog.DEFAULT_BRUSH_INDEX) }
    var isApplying by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<StringResource?>(null) }
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        delay(NOTICE_MILLIS)
        notice = null
    }
    LaunchedEffect(session.failures) { if (session.failures > 0) notice = Res.string.erase_not_saved }
    val isBusy = edits == null || edits.isBusy || isApplying
    Column(Modifier.fillMaxSize().background(MemixColors.canvas).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(MemixSpacing.space1), verticalAlignment = Alignment.CenterVertically) {
            IconButton(MemixIcons.Close, stringResource(Res.string.cutout_cancel_a11y), { onIntent(PhotoEditorIntent.PictureToolClosed) })
            Text(stringResource(Res.string.erase_object), MemixTheme.type.title, Modifier.weight(1f).padding(horizontal = MemixSpacing.space2).semantics { heading() })
            IconButton(MemixIcons.Undo, stringResource(UiRes.string.editor_undo), { scope.launch { edits?.undo() } }, enabled = !isBusy && edits.canUndo)
            IconButton(MemixIcons.Redo, stringResource(UiRes.string.editor_redo), { scope.launch { edits?.redo() } }, enabled = !isBusy && edits.canRedo)
        }
        Stage(edits, view, sizeIndex, isBusy, Modifier.weight(1f)) {
            val line = if (edits?.isBusy == true) Res.string.erase_working else notice
            if (line != null) Box(Modifier.fillMaxSize().padding(MemixSpacing.space3), contentAlignment = Alignment.TopCenter) { stringResource(line).let { Pill(it, announce = it) } }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = MemixSize.touchTarget * BOTTOM_AREA_MAX_ROWS).background(MemixColors.surface).verticalScroll(rememberScrollState()).padding(MemixSpacing.space4),
            verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        ) {
            Text(stringResource(Res.string.erase_hint), MemixTheme.type.body, color = MemixColors.textSecondary)
            BrushSizes(sizeIndex) { sizeIndex = it }
            // One main action at a time: what is painted has to go first, then the result can be applied.
            val canApply = edits != null && edits.strokes.isEmpty() && edits.hasErased
            Button(stringResource(if (canApply) Res.string.cutout_apply else Res.string.cutout_erase), {
                when {
                    edits == null || isBusy -> Unit
                    canApply -> scope.launch {
                        isApplying = true
                        onApply(edits)
                        isApplying = false
                    }
                    edits.strokes.isEmpty() -> notice = Res.string.erase_paint_first
                    else -> scope.launch { notice = if (edits.erase()) null else Res.string.erase_failed }
                }
            }, Modifier.fillMaxWidth(), variant = ButtonVariant.Primary)
            Text(stringResource(Res.string.cutout_privacy), MemixTheme.type.caption, color = MemixColors.textSecondary)
        }
    }
}

@Composable
private fun Stage(edits: EraserEdits?, view: CutOutView, sizeIndex: Int, isBusy: Boolean, modifier: Modifier, messages: @Composable () -> Unit) {
    val currentEdits by rememberUpdatedState(edits)
    val currentSize by rememberUpdatedState(sizeIndex)
    val picture = edits?.picture
    val width = picture?.width ?: 0
    val height = picture?.height ?: 0
    Box(
        modifier.fillMaxWidth().background(MemixColors.stage).clip(MemixShapes.radiusMd).onSizeChanged { view.stage = it }
            .paintsOn(view, !isBusy, width, height, isErasing = { true }, sizeIndex = { currentSize }) { currentEdits?.addPath(it.sizeIndex, it.xs, it.ys, it.count) },
    ) {
        if (picture != null) {
            Canvas(Modifier.fillMaxSize()) {
                check(view.version >= 0) // read here: the stroke grows in place, so the version says when to redraw
                drawPainted(picture, edits.strokes, view)
            }
        }
        messages()
        if (view.zoom > 1.001f) {
            Box(Modifier.fillMaxSize().padding(MemixSpacing.space3), contentAlignment = Alignment.BottomEnd) {
                Button(stringResource(Res.string.cutout_fit), { view.reset() }, variant = ButtonVariant.Quiet)
            }
        }
    }
}

// The picture with the paint over it: one see-through sheet, so strokes that cross don't get darker.
private fun DrawScope.drawPainted(picture: ImageBitmap, strokes: List<Stroke>, view: CutOutView) {
    val rect = view.pictureRect(picture.width, picture.height) ?: return
    val place = IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
    val size = IntSize(rect.width.roundToInt(), rect.height.roundToInt())
    drawImage(picture, srcSize = IntSize(picture.width, picture.height), dstOffset = place, dstSize = size, filterQuality = FilterQuality.Medium)
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(Offset.Zero, this.size), Paint().apply { alpha = PAINT_ALPHA })
        translate(rect.left, rect.top) { strokes.forEach { drawRefineStroke(it, size.width, size.height) } }
        view.live?.let { drawLive(it, rect, CutOutCatalog.BRUSH_SIZES[it.sizeIndex] * max(rect.width, rect.height), Color.Black, BlendMode.SrcOver) }
        drawRect(MemixColors.primary, blendMode = BlendMode.SrcIn)
        canvas.restore()
    }
}

private const val NOTICE_MILLIS = 3000L
private const val PAINT_ALPHA = 0.6f
private const val BOTTOM_AREA_MAX_ROWS = 7
