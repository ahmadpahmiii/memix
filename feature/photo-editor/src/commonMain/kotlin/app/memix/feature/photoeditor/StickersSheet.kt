package app.memix.feature.photoeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.model.stickerpack.StickerPackLimits
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneImageUse
import app.memix.core.ui.stickers.StickerSheet
import app.memix.core.ui.stickers.StickerSheetActions
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.packs_row_count
import memix.feature.photo_editor.generated.resources.packs_row_make
import memix.feature.photo_editor.generated.resources.packs_row_need
import memix.feature.photo_editor.generated.resources.packs_row_title
import memix.feature.photo_editor.generated.resources.stickers_empty_action
import memix.feature.photo_editor.generated.resources.stickers_empty_body
import memix.feature.photo_editor.generated.resources.stickers_empty_title
import memix.feature.photo_editor.generated.resources.tool_add_photo
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Stickers sheet over the photo editor (spec docs/ux/specs/P4-12-stickers-in-video.md, built on P2-14's): the one sheet of `:core:ui` the video editor uses, with its taps
 * turned into this editor's intents, its tiles drawn by the scene's decoder, and the two things only the photo editor has: the WhatsApp packs row (P2-09) and the empty
 * state's one action (P2-14).
 */
@Composable
internal fun StickersSheet(state: PhotoEditorUiState, imageSource: SceneImageSource, onIntent: (PhotoEditorIntent) -> Unit) {
    val actions = remember(onIntent) {
        StickerSheetActions(
            onSelectTab = { onIntent(PhotoEditorIntent.StickerTabSelected(it)) },
            onPick = { onIntent(PhotoEditorIntent.StickerTilePicked(it)) },
            onImport = { onIntent(PhotoEditorIntent.StickerImportTapped) },
            onDelete = { onIntent(PhotoEditorIntent.StickerTileDeleted(it)) },
            onUndoDelete = { onIntent(PhotoEditorIntent.StickerDeleteUndone) },
            onRetry = { onIntent(PhotoEditorIntent.StickerPackRetry) },
            onDismiss = { onIntent(PhotoEditorIntent.CloseStickers) },
        )
    }
    val thumbnail: suspend (String) -> ImageBitmap? = remember(imageSource) { { path -> imageSource.decode(path, TILE_PICTURE_PX, SceneImageUse.SCREEN)?.image } }
    val hasImage = state.layers.any { it.kind == LayerKind.IMAGE }
    val packCount = state.stickerPacksRow
    val stickerCount = state.stickerSheet?.tiles?.size ?: 0
    StickerSheet(
        state.stickerSheet,
        actions,
        thumbnail,
        // Shown whenever the store has a sticker; it opens the packs screen, or the builder when no pack exists (spec P2-09).
        aboveGrid = packCount?.let { count -> { PacksRow(stickerCount, count) { onIntent(PhotoEditorIntent.OpenStickerPacks) } } },
        emptyMine = { EmptyState(hasImage, onIntent) },
    )
}

// "WhatsApp packs": a 56 dp `surface-raised` row above the grid, the whole row one target; its second line says what comes next.
@Composable
private fun PacksRow(stickerCount: Int, packCount: Int, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val missing = (StickerPackLimits.MIN_STICKERS - stickerCount).coerceAtLeast(0)
    val detail = when {
        packCount > 0 -> pluralStringResource(Res.plurals.packs_row_count, packCount, packCount)
        missing > 0 -> pluralStringResource(Res.plurals.packs_row_need, missing, missing)
        else -> stringResource(Res.string.packs_row_make)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = PACKS_ROW_HEIGHT)
            .clip(MemixShapes.radiusMd)
            .background(if (pressed) MemixColors.hairline else MemixColors.surfaceRaised)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MemixIcons.Sticker, null, MemixColors.text, Modifier.padding(start = MemixSpacing.space4))
        Column(Modifier.weight(1f).padding(vertical = MemixSpacing.space2)) {
            Text(stringResource(Res.string.packs_row_title), MemixTheme.type.bodyStrong)
            Text(detail, MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        Icon(MemixIcons.ChevronRight, null, MemixColors.textSecondary, Modifier.padding(end = MemixSpacing.space3))
    }
}

// The tool exists before the first cut-out, so the empty list is the way to make one: Remove background (the blue one) when there is a photo,
// Add photo (no blue) when there is not (spec → Empty state).
@Composable
private fun EmptyState(hasImage: Boolean, onIntent: (PhotoEditorIntent) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(MemixIcons.Sticker, null, MemixColors.textSecondary, size = EMPTY_ICON_SIZE)
        Text(stringResource(Res.string.stickers_empty_title), MemixTheme.type.title, textAlign = TextAlign.Center)
        Text(stringResource(Res.string.stickers_empty_body), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        if (hasImage) {
            Button(stringResource(Res.string.stickers_empty_action), { onIntent(PhotoEditorIntent.StickersEmptyAction) }, variant = ButtonVariant.Primary)
        } else {
            Button(stringResource(Res.string.tool_add_photo), { onIntent(PhotoEditorIntent.StickersEmptyAction) }, variant = ButtonVariant.Secondary)
        }
    }
}

/** A tile's first frame is read at about this long side, a little over the tile on a dense screen. */
private const val TILE_PICTURE_PX = 128
private val EMPTY_ICON_SIZE = MemixSpacing.space8
private val PACKS_ROW_HEIGHT = MemixSize.navRowHeight
