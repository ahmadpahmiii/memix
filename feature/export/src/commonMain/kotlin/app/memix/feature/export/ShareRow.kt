package app.memix.feature.export

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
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
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import app.memix.core.domain.share.ShareTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import memix.feature.export.generated.resources.Res
import memix.feature.export.generated.resources.quality_tip_instagram
import memix.feature.export.generated.resources.quality_tip_open
import memix.feature.export.generated.resources.quality_tip_tiktok
import memix.feature.export.generated.resources.quality_tip_title
import memix.feature.export.generated.resources.share_failed
import memix.feature.export.generated.resources.share_gallery
import memix.feature.export.generated.resources.share_gallery_a11y
import memix.feature.export.generated.resources.share_gallery_failed
import memix.feature.export.generated.resources.share_heading
import memix.feature.export.generated.resources.share_instagram
import memix.feature.export.generated.resources.share_more
import memix.feature.export.generated.resources.share_photos
import memix.feature.export.generated.resources.share_photos_a11y
import memix.feature.export.generated.resources.share_photos_failed
import memix.feature.export.generated.resources.share_photos_save_failed
import memix.feature.export.generated.resources.share_more_a11y
import memix.feature.export.generated.resources.share_shorts
import memix.feature.export.generated.resources.share_shorts_a11y
import memix.feature.export.generated.resources.share_tiktok
import memix.feature.export.generated.resources.share_to_a11y
import memix.feature.export.generated.resources.share_whatsapp
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/**
 * "Share to" and the tiles of [row] (spec P5-05): a 3-column grid of neutral tiles, the phone's own icon over the target's name, in the
 * fixed order; only the targets the phone answered are drawn. Nothing is drawn until the first check has answered. [onShare] gets the
 * tapped target.
 */
@Composable
internal fun ShareRow(row: ShareRowUi, onShare: (ShareTarget) -> Unit, modifier: Modifier = Modifier) {
    if (row.tiles.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(
            stringResource(Res.string.share_heading),
            MemixTheme.type.label,
            Modifier.semantics { heading() },
            color = MemixColors.textSecondary,
        )
        // Only tiles missing from the first answer fade in (an app installed while the screen was away); the first display needs no fade.
        val firstTargets = remember { row.tiles.map { it.target }.toSet() }
        ShareGrid(Modifier.semantics { collectionInfo = CollectionInfo(rowCount = row.tiles.size, columnCount = 1) }) {
            // Keyed by target, so a tile that appears or leaves never hands its icon or fade to a neighbour.
            row.tiles.forEachIndexed { index, tile ->
                key(tile.target) { ShareTile(tile, index, fadesIn = tile.target !in firstTargets, onClick = { onShare(tile.target) }) }
            }
        }
    }
}

/** Says where [tip]'s own high-quality upload switch is, once ever, before that app opens (L-18). Null keeps it closed. */
@Composable
internal fun QualityTipSheet(tip: ShareTarget?, onOpen: (ShareTarget) -> Unit, onClose: () -> Unit) {
    // The last content stays while the sheet slides away.
    var shown by remember { mutableStateOf(tip) }
    if (tip != null) shown = tip
    Sheet(tip != null, onDismiss = onClose, title = stringResource(Res.string.quality_tip_title)) {
        val target = shown ?: return@Sheet
        val body = if (target == ShareTarget.TIKTOK) Res.string.quality_tip_tiktok else Res.string.quality_tip_instagram
        Text(stringResource(body), MemixTheme.type.body, color = MemixColors.textSecondary)
        Button(stringResource(Res.string.quality_tip_open, targetName(target)), { onOpen(target) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
    }
}

/** The message of the toast over the screen for [notice]. */
@Composable
internal fun shareNoticeText(notice: ShareNotice): String = when (notice) {
    is ShareNotice.AppFailed -> stringResource(Res.string.share_failed, targetName(notice.target))
    ShareNotice.GalleryFailed -> stringResource(Res.string.share_gallery_failed)
    ShareNotice.PhotosFailed -> stringResource(Res.string.share_photos_failed)
    ShareNotice.PhotosSaveFailed -> stringResource(Res.string.share_photos_save_failed)
}

@Composable
private fun targetName(target: ShareTarget): String = stringResource(
    when (target) {
        ShareTarget.TIKTOK -> Res.string.share_tiktok
        ShareTarget.INSTAGRAM -> Res.string.share_instagram
        ShareTarget.WHATSAPP -> Res.string.share_whatsapp
        ShareTarget.YOUTUBE_SHORTS -> Res.string.share_shorts
        ShareTarget.GALLERY -> Res.string.share_gallery
        ShareTarget.PHOTOS -> Res.string.share_photos
        ShareTarget.MORE -> Res.string.share_more
    },
)

@Composable
private fun targetDescription(target: ShareTarget): String = when (target) {
    ShareTarget.YOUTUBE_SHORTS -> stringResource(Res.string.share_shorts_a11y)
    ShareTarget.GALLERY -> stringResource(Res.string.share_gallery_a11y)
    ShareTarget.PHOTOS -> stringResource(Res.string.share_photos_a11y)
    ShareTarget.MORE -> stringResource(Res.string.share_more_a11y)
    ShareTarget.TIKTOK, ShareTarget.INSTAGRAM, ShareTarget.WHATSAPP -> stringResource(Res.string.share_to_a11y, targetName(target))
}

// One tile: pressed `hairline`, the icon centered in a 32 dp slot above the name. A tile fades in when it first appears (a target installed
// while the screen was away), and its description contains the visible name (WCAG SC 2.5.3).
@Composable
private fun ShareTile(tile: ShareTileUi, index: Int, fadesIn: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val fill = pressedColor(interactionSource, MemixColors.surfaceRaised, MemixColors.hairline)
    val appeared = remember { Animatable(if (fadesIn) 0f else 1f) }
    LaunchedEffect(Unit) { if (fadesIn) appeared.animateTo(1f, tween(MemixMotion.durationPress)) }
    val description = targetDescription(tile.target)
    Column(
        Modifier
            .graphicsLayer { alpha = appeared.value }
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minHeight = MemixSize.shareTileHeight)
            .clip(MemixShapes.radiusMd)
            .background(fill.value)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                collectionItemInfo = CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
            }
            .padding(MemixSpacing.space2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1, Alignment.CenterVertically),
    ) {
        TileIcon(tile)
        Text(targetName(tile.target), MemixTheme.type.label, textAlign = TextAlign.Center, modifier = Modifier.clearAndSetSemantics { })
    }
}

// The app's own icon at `app-icon-size`, clipped to `radius-sm`. While it decodes the slot stays empty, so no glyph flashes; Gallery and More, and an
// icon that can't be read, show a 24 dp glyph in the same slot.
@Composable
private fun TileIcon(tile: ShareTileUi) {
    val icon = rememberAppIcon(tile.iconPng)
    Box(Modifier.size(MemixSize.appIconSize), contentAlignment = Alignment.Center) {
        when (icon) {
            AppIcon.Decoding -> Unit
            is AppIcon.Ready -> Image(icon.bitmap, contentDescription = null, modifier = Modifier.size(MemixSize.appIconSize).clip(MemixShapes.radiusSm))
            AppIcon.None -> Icon(if (tile.target == ShareTarget.GALLERY || tile.target == ShareTarget.PHOTOS) MemixIcons.Photo else MemixIcons.Share, contentDescription = null, tint = MemixColors.textSecondary)
        }
    }
}

private sealed interface AppIcon {
    data object Decoding : AppIcon

    data class Ready(val bitmap: ImageBitmap) : AppIcon

    data object None : AppIcon
}

// Decoded off the main thread: a failed decode is the same as no icon.
@Composable
private fun rememberAppIcon(png: ByteArray?): AppIcon {
    val icon by produceState(if (png == null) AppIcon.None else AppIcon.Decoding, png) {
        value = if (png == null) {
            AppIcon.None
        } else {
            withContext(Dispatchers.Default) { runCatching { png.decodeToImageBitmap() }.getOrNull() }?.let { AppIcon.Ready(it) } ?: AppIcon.None
        }
    }
    return icon
}

/**
 * Lays the tiles out in 3 columns, `space-3` apart, filling from the start; in 2 columns when a name doesn't fit one line in a 3-column
 * tile (200% font, spec P5-05 → Layout). Tiles in a row take the height of the tallest, never less than their own minimum.
 */
@Composable
private fun ShareGrid(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val gap = MemixSpacing.space3
    Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val width = constraints.maxWidth
        val threeWide = (width - gapPx * (WIDE_COLUMNS - 1)) / WIDE_COLUMNS
        val columns = if (measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= threeWide }) WIDE_COLUMNS else NARROW_COLUMNS
        val tileWidth = (width - gapPx * (columns - 1)) / columns
        val rows = measurables.chunked(columns)
        val rowHeights = rows.map { row -> row.maxOf { it.minIntrinsicHeight(tileWidth) } }
        val height = rowHeights.sum() + gapPx * (rows.size - 1)
        val placeables = rows.mapIndexed { index, row ->
            row.map { it.measure(Constraints.fixed(tileWidth, rowHeights[index])) }
        }
        layout(width, height) {
            var top = 0
            placeables.forEachIndexed { index, row ->
                row.forEachIndexed { column, placeable -> placeable.place(column * (tileWidth + gapPx), top) }
                top += rowHeights[index] + gapPx
            }
        }
    }
}

private const val WIDE_COLUMNS = 3
private const val NARROW_COLUMNS = 2
