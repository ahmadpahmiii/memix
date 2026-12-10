package app.memix.core.ui.stickers

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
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
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.Menu
import app.memix.core.designsystem.component.MenuItem
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Tabs
import app.memix.core.designsystem.component.Toast
import app.memix.core.designsystem.component.ToastAction
import app.memix.core.model.project.StickerAnimationCatalog
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.a11y_sticker_tile
import memix.core.ui.generated.resources.a11y_sticker_tile_animated
import memix.core.ui.generated.resources.edit_delete
import memix.core.ui.generated.resources.stickers_add_failed
import memix.core.ui.generated.resources.stickers_deleted
import memix.core.ui.generated.resources.stickers_deleted_a11y
import memix.core.ui.generated.resources.stickers_empty_body_video
import memix.core.ui.generated.resources.stickers_empty_body_video_alone
import memix.core.ui.generated.resources.stickers_empty_title
import memix.core.ui.generated.resources.stickers_file_missing
import memix.core.ui.generated.resources.stickers_import_hint
import memix.core.ui.generated.resources.stickers_import_row
import memix.core.ui.generated.resources.stickers_import_too_big
import memix.core.ui.generated.resources.stickers_import_too_long
import memix.core.ui.generated.resources.stickers_import_unreadable
import memix.core.ui.generated.resources.stickers_import_unsupported
import memix.core.ui.generated.resources.stickers_import_working
import memix.core.ui.generated.resources.stickers_offline
import memix.core.ui.generated.resources.stickers_pack_credit
import memix.core.ui.generated.resources.stickers_pack_failed_body
import memix.core.ui.generated.resources.stickers_pack_failed_title
import memix.core.ui.generated.resources.stickers_retry
import memix.core.ui.generated.resources.stickers_tab_mine
import memix.core.ui.generated.resources.stickers_title
import memix.core.ui.generated.resources.stickers_undo
import org.jetbrains.compose.resources.stringResource

/**
 * The Stickers sheet (spec docs/ux/specs/P4-12-stickers-in-video.md → The Stickers sheet; P2-14 is its base): My stickers with the Add from your files row and, when the
 * catalog has packs, one tab for each pack. A tap on a tile lands it; a long press on My stickers' tile offers Delete with Undo. Lives at the root of the editor
 * screen, so its Menu and toast are placed in window coordinates. [thumbnail] decodes a tile's first frame (about 128 px) off the main thread; pictures are held only
 * while the sheet is open.
 */
@Composable
fun StickerSheet(
    sheet: StickerSheetUi?,
    actions: StickerSheetActions,
    thumbnail: suspend (path: String) -> ImageBitmap?,
    modifier: Modifier = Modifier,
    /** A row an editor adds under the import row while My stickers has stickers (the photo editor's WhatsApp packs row, P2-09); null for none. */
    aboveGrid: (@Composable () -> Unit)? = null,
    /** The editor's own empty My stickers, in place of the video editor's message (the photo editor's, with its one action, P2-14); null for the shared one. */
    emptyMine: (@Composable () -> Unit)? = null,
) {
    // Kept for the sheet's slide-out, once the state is gone.
    val last = remember { arrayOfNulls<StickerSheetUi>(1) }
    if (sheet != null) last[0] = sheet
    var menu by remember { mutableStateOf<Pair<StickerTileUi, IntOffset>?>(null) }
    Box(modifier.fillMaxSize()) {
        Sheet(visible = sheet != null, onDismiss = actions.onDismiss, title = stringResource(Res.string.stickers_title)) {
            val shown = sheet ?: last[0]
            if (shown != null) StickerSheetContent(shown, actions, thumbnail, aboveGrid, emptyMine, onMenu = { tile, at -> menu = tile to at })
        }
        val pressed = menu
        val deleteLabel = stringResource(Res.string.edit_delete)
        Menu(
            expanded = pressed != null && sheet != null,
            pressPoint = pressed?.second ?: IntOffset.Zero,
            title = deleteLabel,
            items = { listOf(MenuItem(deleteLabel, { pressed?.first?.let(actions.onDelete) })) },
            onDismiss = { menu = null },
        )
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(MemixSpacing.space4), contentAlignment = Alignment.TopCenter) {
            FadingToast(sheet?.toast) { toast -> SheetToast(toast, actions) }
        }
    }
}

@Composable
private fun SheetToast(toast: StickerSheetToast, actions: StickerSheetActions) {
    val width = Modifier.fillMaxWidth()
    when (toast) {
        is StickerSheetToast.Deleted -> {
            val spoken = stringResource(Res.string.stickers_deleted_a11y)
            Toast(stringResource(Res.string.stickers_deleted), action = ToastAction(stringResource(Res.string.stickers_undo), actions.onUndoDelete), modifier = width.semantics { contentDescription = spoken })
        }
        StickerSheetToast.Offline -> Toast(stringResource(Res.string.stickers_offline), width)
        StickerSheetToast.AddFailed -> Toast(stringResource(Res.string.stickers_add_failed), width)
        StickerSheetToast.Unsupported -> Toast(stringResource(Res.string.stickers_import_unsupported), width)
        StickerSheetToast.TooBig -> Toast(stringResource(Res.string.stickers_import_too_big, StickerAnimationCatalog.MAX_FILE_MB, StickerAnimationCatalog.MAX_ANIMATED_LONG_SIDE_PX), width)
        StickerSheetToast.TooLong -> Toast(stringResource(Res.string.stickers_import_too_long, StickerAnimationCatalog.MAX_LOOP_SECONDS), width)
        StickerSheetToast.Unreadable -> Toast(stringResource(Res.string.stickers_import_unreadable), width)
        StickerSheetToast.FileMissing -> Toast(stringResource(Res.string.stickers_file_missing), width)
    }
}

@Composable
private fun StickerSheetContent(
    sheet: StickerSheetUi,
    actions: StickerSheetActions,
    thumbnail: suspend (path: String) -> ImageBitmap?,
    aboveGrid: (@Composable () -> Unit)?,
    emptyMine: (@Composable () -> Unit)?,
    onMenu: (StickerTileUi, IntOffset) -> Unit,
) {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    // Thumbnails live as long as this content is composed, which is as long as the sheet is open.
    val pictures = remember { HashMap<String, ImageBitmap?>() }
    Column(Modifier.fillMaxWidth().heightIn(max = windowHeight * MemixSize.sheetMaxHeightFraction), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        if (sheet.tabs.size > 1) {
            val selected = sheet.tabs.indexOfFirst { it.id == sheet.selectedTabId }.coerceAtLeast(0)
            val mineTitle = stringResource(Res.string.stickers_tab_mine)
            Tabs(sheet.tabs.map { it.title ?: mineTitle }, selected, onSelect = { actions.onSelectTab(sheet.tabs[it].id) })
        }
        if (sheet.isMine) ImportRow(sheet.importState, actions.onImport)
        if (sheet.isMine && sheet.loaded && sheet.tiles.isNotEmpty()) aboveGrid?.invoke()
        sheet.credit?.let { Text(stringResource(Res.string.stickers_pack_credit, it), MemixTheme.type.label, color = MemixColors.textSecondary) }
        when {
            !sheet.loaded -> Unit
            sheet.packFailed -> PackFailed(actions.onRetry)
            sheet.packLoading -> Placeholders()
            sheet.tiles.isEmpty() && sheet.isMine -> emptyMine?.invoke() ?: EmptyMine(hasPacks = sheet.tabs.size > 1)
            else -> TileGrid(sheet, actions, pictures, thumbnail, onMenu)
        }
    }
}

// The 56 dp `surface-raised` row that opens the system picker: "Add from your files", the limits under it; the whole row is the target.
@Composable
private fun ImportRow(state: StickerImportState, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hint = if (state == StickerImportState.WORKING_LONG) stringResource(Res.string.stickers_import_working) else stringResource(Res.string.stickers_import_hint, StickerAnimationCatalog.MAX_FILE_MB)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MemixSize.navRowHeight)
            .clip(MemixShapes.radiusMd)
            .background(if (pressed || state != StickerImportState.IDLE) MemixColors.hairline else MemixColors.surfaceRaised)
            .clickable(interactionSource, indication = null, role = Role.Button, enabled = state == StickerImportState.IDLE, onClick = onClick)
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MemixIcons.Folder, null, MemixColors.text, Modifier.padding(start = MemixSpacing.space4))
        Column(Modifier.weight(1f).padding(vertical = MemixSpacing.space2, horizontal = MemixSpacing.space1)) {
            Text(stringResource(Res.string.stickers_import_row), MemixTheme.type.bodyStrong)
            Text(hint, MemixTheme.type.label, color = MemixColors.textSecondary)
        }
    }
}

@Composable
private fun TileGrid(
    sheet: StickerSheetUi,
    actions: StickerSheetActions,
    pictures: HashMap<String, ImageBitmap?>,
    thumbnail: suspend (path: String) -> ImageBitmap?,
    onMenu: (StickerTileUi, IntOffset) -> Unit,
) {
    LazyVerticalGrid(
        GridCells.Adaptive(MemixSize.gridTileMin),
        // The sheet already pads its content by `space-4` on each side, which is what makes three tiles fit at 360 dp.
        contentPadding = PaddingValues(bottom = MemixSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        items(sheet.tiles, key = { it.key }, contentType = { "sticker" }) { tile ->
            val position = sheet.tiles.indexOf(tile) + 1
            StickerTile(tile, position, sheet.tiles.size, pictures, thumbnail, copying = sheet.placingKey == tile.key, canDelete = sheet.isMine, onTap = { actions.onPick(tile) }, onDelete = { actions.onDelete(tile) }, onMenu = onMenu)
        }
    }
}

// A `surface-raised` square, the first frame fitted inside with `space-2` padding; an animated one wears the play chip at the top-right. A file that can't be read is
// the photo icon; a catalog sticker not on the phone is a plain tile with the retry icon (spec → States).
@Composable
private fun StickerTile(
    tile: StickerTileUi,
    position: Int,
    count: Int,
    pictures: HashMap<String, ImageBitmap?>,
    thumbnail: suspend (path: String) -> ImageBitmap?,
    copying: Boolean,
    canDelete: Boolean,
    onTap: () -> Unit,
    onDelete: () -> Unit,
    onMenu: (StickerTileUi, IntOffset) -> Unit,
) {
    val path = tile.path
    val alreadyDecoded = path != null && pictures.containsKey(path)
    val picture by produceState<Pair<Boolean, ImageBitmap?>>(alreadyDecoded to path?.let { pictures[it] }, path) {
        if (path == null) return@produceState
        if (!pictures.containsKey(path)) pictures[path] = thumbnail(path)
        value = true to pictures[path]
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val name = stringResource(if (tile.animated) Res.string.a11y_sticker_tile_animated else Res.string.a11y_sticker_tile, position, count)
    val deleteLabel = stringResource(Res.string.edit_delete)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MemixShapes.radiusMd)
            .background(if (pressed || copying) MemixColors.hairline else MemixColors.surfaceRaised)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(tile.key, canDelete) {
                detectTapGestures(
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        interactionSource.emit(press)
                        tryAwaitRelease()
                        interactionSource.emit(PressInteraction.Release(press))
                    },
                    onTap = { onTap() },
                    onLongPress = { offset ->
                        if (!canDelete) return@detectTapGestures
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMenu(tile, IntOffset((origin.x + offset.x).toInt(), (origin.y + offset.y).toInt()))
                    },
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = name
                onClick { onTap(); true }
                if (canDelete) customActions = listOf(CustomAccessibilityAction(deleteLabel) { onDelete(); true })
            },
        contentAlignment = Alignment.Center,
    ) {
        val (decoded, image) = picture
        when {
            image != null -> Image(BitmapPainter(image), null, Modifier.fillMaxSize().padding(MemixSpacing.space2), contentScale = ContentScale.Fit)
            path == null -> Icon(MemixIcons.RotateRight, null, MemixColors.textMuted)
            decoded -> Icon(MemixIcons.Photo, null, MemixColors.textMuted)
        }
        if (tile.animated) PlayChip(Modifier.align(Alignment.TopEnd).padding(MemixSpacing.space1))
    }
}

// `badge-size` chip, `scrim` with the play icon in `text` (7.6:1 or more over any picture); decorative, the tile's spoken name says "Animated".
@Composable
private fun PlayChip(modifier: Modifier) {
    Box(modifier.size(MemixSize.badge).clip(MemixShapes.radiusSm).background(MemixColors.scrim), contentAlignment = Alignment.Center) {
        Icon(MemixIcons.Play, null, MemixColors.text, size = MemixSize.iconSmall)
    }
}

// Six static squares while a pack's list is being read (spec → States: no spinner).
@Composable
private fun Placeholders() {
    LazyVerticalGrid(
        GridCells.Adaptive(MemixSize.gridTileMin),
        contentPadding = PaddingValues(bottom = MemixSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        items(PLACEHOLDER_COUNT) { Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MemixShapes.radiusMd).background(MemixColors.surfaceRaised)) }
    }
}

@Composable
private fun PackFailed(onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(Res.string.stickers_pack_failed_title), MemixTheme.type.title, textAlign = TextAlign.Center)
        Text(stringResource(Res.string.stickers_pack_failed_body), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        Button(stringResource(Res.string.stickers_retry), onRetry, variant = ButtonVariant.Secondary)
    }
}

// The video editor's empty My stickers: no blue action here (Add from your files is the row above, a Secondary one in the photo editor's variant).
@Composable
private fun EmptyMine(hasPacks: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(MemixIcons.Sticker, null, MemixColors.textSecondary, size = MemixSpacing.space8)
        Text(stringResource(Res.string.stickers_empty_title), MemixTheme.type.title, textAlign = TextAlign.Center)
        val body = if (hasPacks) Res.string.stickers_empty_body_video else Res.string.stickers_empty_body_video_alone
        Text(stringResource(body), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
    }
}

private const val PLACEHOLDER_COUNT = 6
