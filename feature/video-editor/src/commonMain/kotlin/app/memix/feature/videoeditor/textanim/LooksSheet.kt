package app.memix.feature.videoeditor.textanim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Sheet
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.TextLook
import app.memix.core.model.project.TextLookCatalog
import app.memix.core.model.project.Transform
import app.memix.core.ui.scene.SceneCaptions
import app.memix.feature.videoeditor.TextLookFrame
import app.memix.feature.videoeditor.LooksSheetUi
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.textLookNameOf
import kotlin.math.max
import kotlin.math.min
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.a11y_look_tile
import memix.feature.video_editor.generated.resources.a11y_look_tile_plain
import memix.feature.video_editor.generated.resources.a11y_look_tile_selected
import memix.feature.video_editor.generated.resources.looks_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Looks sheet (spec docs/ux/specs/P4-11-text-animations-and-looks.md → The Looks sheet): ten tiles of the user's own frame with their own words in each look, three to a
 * row. A tile tap applies the whole look in one step and closes the sheet; the tile is the whole touch target, and the current look wears the white ring. Put it at the root
 * of the editor screen with the other sheets. The tiles are drawn by [captions], the renderer that draws the stage, so a tile shows what the caption will look like.
 */
@Composable
internal fun LooksSheet(sheet: LooksSheetUi?, captions: SceneCaptions, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<LooksSheetUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseLooksSheet) }, title = stringResource(Res.string.looks_title)) {
        if (shown != null) LooksGrid(shown, captions, onIntent)
    }
}

@Composable
private fun LooksGrid(sheet: LooksSheetUi, captions: SceneCaptions, onIntent: (VideoEditorIntent) -> Unit) {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val badge = painterResource(MemixIcons.Animate)
    val looks = TextLookCatalog.all
    LazyVerticalGrid(
        GridCells.Adaptive(MemixSize.gridTileMin),
        Modifier.fillMaxWidth().heightIn(max = windowHeight * MemixSize.sheetMaxHeightFraction),
        // The sheet already pads its content by `space-4` on each side, which is what makes three tiles fit at 360 dp.
        contentPadding = PaddingValues(bottom = MemixSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        items(looks, key = { it.id }, contentType = { TILE }) { look ->
            LookTile(look, looks.indexOf(look) + 1, looks.size, sheet, captions, badge) { onIntent(VideoEditorIntent.LookPicked(look.id)) }
        }
    }
}

// A square picture (`surface-raised` until the frame has arrived) with the words in this look, the name under it. The whole tile is the target; the current look gets the
// white ring and says "selected"; a look with an animation wears the badge, which is decoration (the spoken name says "with animation").
@Composable
private fun LookTile(look: TextLook, position: Int, count: Int, sheet: LooksSheetUi, captions: SceneCaptions, badge: Painter, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val name = textLookNameOf(look.id)?.let { stringResource(it) }.orEmpty()
    val ringed = sheet.currentLookId == look.id
    val caption = MemixTheme.type.caption
    // Auto hyphens and heading line breaks keep a long Spanish or Portuguese name from splitting mid-word at 200% font.
    val nameStyle = remember(caption) { caption.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Heading) }
    val spoken = when {
        ringed -> stringResource(Res.string.a11y_look_tile_selected, name, position, count)
        look.hasAnimation -> stringResource(Res.string.a11y_look_tile, name, position, count)
        else -> stringResource(Res.string.a11y_look_tile_plain, name, position, count)
    }
    Column(
        Modifier
            .clip(MemixShapes.radiusMd)
            .background(if (pressed) MemixColors.hairline else MemixColors.surface)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken; role = Role.Button; selected = ringed },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MemixShapes.radiusMd)
                .background(MemixColors.surfaceRaised)
                .then(if (ringed) Modifier.border(MemixStroke.strokeSelection, MemixColors.selection, MemixShapes.radiusMd) else Modifier),
        ) {
            sheet.frame?.let { LookPicture(look, sheet.sample, it, captions, Modifier.fillMaxWidth().aspectRatio(1f)) }
            if (look.hasAnimation) AnimationBadge(badge, Modifier.align(Alignment.TopEnd).padding(MemixSpacing.space1))
        }
        Text(
            name,
            nameStyle,
            Modifier.padding(top = MemixSpacing.space1).clearAndSetSemantics { },
            maxLines = MAX_NAME_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// The user's frame, cropped to the square, with the words drawn by the stage's own renderer on a square canvas the shape of the tile: the block is fitted to 80% of the tile.
@Composable
private fun LookPicture(look: TextLook, sample: String, frame: TextLookFrame, captions: SceneCaptions, modifier: Modifier) {
    Canvas(modifier) {
        drawFrame(frame)
        val unit = size.width / WORDS_CANVAS_PX
        withTransform({
            scale(unit, unit, pivot = Offset.Zero)
            clipRect(0f, 0f, WORDS_CANVAS_PX.toFloat(), WORDS_CANVAS_PX.toFloat())
        }) {
            val block = captions.measure(sample, look.style, WORDS_CANVAS_PX, WORDS_CANVAS_PX, CaptionLook.Text)
            val fit = if (block.width > 0f) min(1f, WORDS_SHARE * WORDS_CANVAS_PX / block.width) else 1f
            captions.draw(this, sample, look.style, Transform(centerX = 0.5f, centerY = 0.5f, scale = fit, rotationDegrees = 0f), 1f, WORDS_CANVAS_PX, WORDS_CANVAS_PX)
        }
    }
}

private fun DrawScope.drawFrame(frame: TextLookFrame) {
    val image = frame.picture.image
    // Center crop to a square: the shorter side shows whole.
    val side = min(image.width, image.height)
    val srcOffset = IntOffset((image.width - side) / 2, (image.height - side) / 2)
    drawImage(image, srcOffset, IntSize(side, side), dstSize = IntSize(max(1, size.width.toInt()), max(1, size.height.toInt())))
}

// `badge-size` `scrim` chip with the `animate` glyph in `text` (spec → The Looks sheet).
@Composable
private fun AnimationBadge(icon: Painter, modifier: Modifier) {
    Box(modifier.size(MemixSize.badge).clip(MemixShapes.radiusSm).background(MemixColors.scrim), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(MemixSize.iconSmall)) {
            with(icon) { draw(Size(size.width, size.height), colorFilter = ColorFilter.tint(MemixColors.text)) }
        }
    }
}

private const val TILE = "look-tile"

// Two lines at 100% font; the grid scrolls and names take up to three at 200% (spec → The Looks sheet).
private const val MAX_NAME_LINES = 3

// The words are laid out on a 1080 px square, the size of the video canvas's shorter side, so a look's type is as big in the tile as it is on the stage.
private const val WORDS_CANVAS_PX = 1080
private const val WORDS_SHARE = 0.8f
