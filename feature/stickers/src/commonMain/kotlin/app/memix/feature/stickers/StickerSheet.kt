package app.memix.feature.stickers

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
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.Menu
import app.memix.core.designsystem.component.MenuItem
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Tabs
import app.memix.core.designsystem.component.Toast
import app.memix.core.designsystem.component.ToastAction
import app.memix.core.model.project.StickerAnimationCatalog
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneImageUse
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import memix.feature.stickers.generated.resources.Res
import memix.feature.stickers.generated.resources.a11y_sticker_tile
import memix.feature.stickers.generated.resources.a11y_sticker_tile_animated
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.edit_delete
import memix.feature.stickers.generated.resources.stickers_add_failed
import memix.feature.stickers.generated.resources.stickers_deleted
import memix.feature.stickers.generated.resources.stickers_deleted_a11y
import memix.feature.stickers.generated.resources.stickers_empty_body_video
import memix.feature.stickers.generated.resources.stickers_empty_title
import memix.feature.stickers.generated.resources.stickers_file_missing
import memix.feature.stickers.generated.resources.stickers_import_hint
import memix.feature.stickers.generated.resources.stickers_import_row
import memix.feature.stickers.generated.resources.stickers_import_too_big
import memix.feature.stickers.generated.resources.stickers_import_too_long
import memix.feature.stickers.generated.resources.stickers_import_unreadable
import memix.feature.stickers.generated.resources.stickers_import_unsupported
import memix.feature.stickers.generated.resources.stickers_import_working
import memix.feature.stickers.generated.resources.stickers_offline
import memix.feature.stickers.generated.resources.stickers_pack_credit
import memix.feature.stickers.generated.resources.stickers_tab_mine
import memix.feature.stickers.generated.resources.stickers_title
import memix.feature.stickers.generated.resources.stickers_undo
import org.jetbrains.compose.resources.stringResource

/**
 * The Stickers sheet (spec docs/ux/specs/P4-12-stickers-in-video.md → The Stickers sheet; P2-14 is its base): My stickers with the Add from your files row, and one tab for
 * each pack, whose moving stickers move (L-29). A tap on a tile lands it; a long press on My stickers' tile offers Delete with Undo. Lives at the root of the editor
 * screen, so its Menu and toast are placed in window coordinates. [imageSource] decodes the tiles off the main thread; pictures are held only while the
 * sheet is open.
 */
@Composable
fun StickerSheet(
    sheet: StickerSheetUi?,
    onAction: (StickerSheetAction) -> Unit,
    imageSource: SceneImageSource,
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
        Sheet(visible = sheet != null, onDismiss = { onAction(StickerSheetAction.Dismiss) }, title = stringResource(Res.string.stickers_title)) {
            val shown = sheet ?: last[0]
            if (shown != null) StickerSheetContent(shown, onAction, imageSource, aboveGrid, emptyMine, onMenu = { tile, at -> menu = tile to at })
        }
        val pressed = menu
        val deleteLabel = stringResource(UiRes.string.edit_delete)
        Menu(
            expanded = pressed != null && sheet != null,
            pressPoint = pressed?.second ?: IntOffset.Zero,
            title = deleteLabel,
            items = { listOf(MenuItem(deleteLabel, { pressed?.first?.let { onAction(StickerSheetAction.Delete(it)) } })) },
            onDismiss = { menu = null },
        )
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(MemixSpacing.space4), contentAlignment = Alignment.TopCenter) {
            FadingToast(sheet?.toast) { toast -> SheetToast(toast, onAction) }
        }
    }
}

@Composable
private fun SheetToast(toast: StickerSheetToast, onAction: (StickerSheetAction) -> Unit) {
    val width = Modifier.fillMaxWidth()
    when (toast) {
        is StickerSheetToast.Deleted -> {
            val spoken = stringResource(Res.string.stickers_deleted_a11y)
            Toast(stringResource(Res.string.stickers_deleted), action = ToastAction(stringResource(Res.string.stickers_undo)) { onAction(StickerSheetAction.UndoDelete) }, modifier = width.semantics { contentDescription = spoken })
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
    onAction: (StickerSheetAction) -> Unit,
    imageSource: SceneImageSource,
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
            val language = appLanguageCode()
            Tabs(sheet.tabs.map { it.title?.inLanguage(language) ?: mineTitle }, selected, onSelect = { onAction(StickerSheetAction.SelectTab(sheet.tabs[it].id)) })
        }
        if (sheet.isMine) ImportRow(sheet.importState) { onAction(StickerSheetAction.Import) }
        if (sheet.isMine && sheet.loaded && sheet.tiles.isNotEmpty()) aboveGrid?.invoke()
        sheet.credit?.let { Text(stringResource(Res.string.stickers_pack_credit, it), MemixTheme.type.label, color = MemixColors.textSecondary) }
        when {
            !sheet.loaded -> Unit
            sheet.tiles.isEmpty() && sheet.isMine -> emptyMine?.invoke() ?: EmptyMine()
            else -> TileGrid(sheet, onAction, pictures, imageSource, onMenu)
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
    onAction: (StickerSheetAction) -> Unit,
    pictures: HashMap<String, ImageBitmap?>,
    imageSource: SceneImageSource,
    onMenu: (StickerTileUi, IntOffset) -> Unit,
) {
    // A new tab starts at its top.
    val grid = remember(sheet.selectedTabId) { LazyGridState() }
    val isScrolling by remember(grid) { derivedStateOf { grid.isScrollInProgress } }
    val moves = !MemixTheme.reduceMotion && !isScrolling
    LazyVerticalGrid(
        GridCells.Adaptive(MemixSize.gridTileMin),
        state = grid,
        // The sheet already pads its content by `space-4` on each side, which is what makes three tiles fit at 360 dp.
        contentPadding = PaddingValues(bottom = MemixSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        items(sheet.tiles, key = { it.key }, contentType = { "sticker" }) { tile ->
            val position = sheet.tiles.indexOf(tile) + 1
            if (tile.path == null) LaunchedEffect(tile.key) { onAction(StickerSheetAction.TileShown(tile)) }
            StickerTile(tile, position, sheet.tiles.size, pictures, imageSource, moves && tile.plays, copying = sheet.placingKey == tile.key, canDelete = sheet.isMine, onAction, onMenu)
        }
    }
}

// A `surface-raised` square, the picture fitted inside with `space-2` padding. A pack's moving sticker moves; one of the user's own, which may be a big file, shows its first
// frame and wears the play chip at the top-right. A file that can't be read is the photo icon; a sticker not on the phone yet is a plain tile (spec → States).
@Composable
private fun StickerTile(
    tile: StickerTileUi,
    position: Int,
    count: Int,
    pictures: HashMap<String, ImageBitmap?>,
    imageSource: SceneImageSource,
    moves: Boolean,
    copying: Boolean,
    canDelete: Boolean,
    onAction: (StickerSheetAction) -> Unit,
    onMenu: (StickerTileUi, IntOffset) -> Unit,
) {
    val path = tile.path
    val alreadyDecoded = path != null && pictures.containsKey(path)
    val picture by produceState<Pair<Boolean, ImageBitmap?>>(alreadyDecoded to path?.let { pictures[it] }, path) {
        if (path == null) return@produceState
        if (!pictures.containsKey(path)) pictures[path] = imageSource.decode(path, TILE_PICTURE_PX, SceneImageUse.SCREEN)?.image
        value = true to pictures[path]
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val name = stringResource(if (tile.animated) Res.string.a11y_sticker_tile_animated else Res.string.a11y_sticker_tile, position, count)
    val deleteLabel = stringResource(UiRes.string.edit_delete)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MemixShapes.radiusMd)
            .background(if (pressed || copying) MemixColors.hairline else MemixColors.surfaceRaised)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(tile, canDelete) {
                detectTapGestures(
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        interactionSource.emit(press)
                        tryAwaitRelease()
                        interactionSource.emit(PressInteraction.Release(press))
                    },
                    onTap = { onAction(StickerSheetAction.Pick(tile)) },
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
                onClick { onAction(StickerSheetAction.Pick(tile)); true }
                if (canDelete) customActions = listOf(CustomAccessibilityAction(deleteLabel) { onAction(StickerSheetAction.Delete(tile)); true })
            },
        contentAlignment = Alignment.Center,
    ) {
        val (decoded, still) = picture
        val image = (if (moves && path != null) movingPicture(path, imageSource) else null) ?: still
        when {
            image != null -> Image(BitmapPainter(image), null, Modifier.fillMaxSize().padding(MemixSpacing.space2), contentScale = ContentScale.Fit)
            decoded -> Icon(MemixIcons.Photo, null, MemixColors.textMuted)
        }
        if (tile.animated && !tile.plays) PlayChip(Modifier.align(Alignment.TopEnd).padding(MemixSpacing.space1))
    }
}

/** The frame the moving sticker [path] shows now, or null before the first one. It holds one decoder while it is on the screen. */
@Composable
private fun movingPicture(path: String, imageSource: SceneImageSource): ImageBitmap? {
    var frame by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        val animation = imageSource.openAnimation(path) ?: return@LaunchedEffect
        try {
            val start = TimeSource.Monotonic.markNow()
            var shown = -1
            while (isActive) {
                val index = animation.timeline.frameAtLoopPosition(start.elapsedNow().inWholeMicroseconds)
                if (index != shown) animation.frame(index, TILE_PICTURE_PX)?.let { frame = it.image }
                shown = index
                delay(TILE_LOOK_MS)
            }
        } finally {
            animation.close()
        }
    }
    return frame
}

// `badge-size` chip, `scrim` with the play icon in `text` (7.6:1 or more over any picture); decorative, the tile's spoken name says "Animated".
@Composable
private fun PlayChip(modifier: Modifier) {
    Box(modifier.size(MemixSize.badge).clip(MemixShapes.radiusSm).background(MemixColors.scrim), contentAlignment = Alignment.Center) {
        Icon(MemixIcons.Play, null, MemixColors.text, size = MemixSize.iconSmall)
    }
}

// The video editor's empty My stickers: no blue action here (Add from your files is the row above, a Secondary one in the photo editor's variant).
@Composable
private fun EmptyMine() {
    Column(Modifier.fillMaxWidth().padding(vertical = MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(MemixIcons.Sticker, null, MemixColors.textSecondary, size = MemixSize.iconLarge)
        Text(stringResource(Res.string.stickers_empty_title), MemixTheme.type.title, textAlign = TextAlign.Center)
        Text(stringResource(Res.string.stickers_empty_body_video), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
    }
}

/** A tile's picture is read at about this long side, a little over the tile on a dense screen (spec P4-12 → Requests 3: about 128 px). */
private const val TILE_PICTURE_PX = 128

/** How often a moving tile looks at its clock: the bundled stickers change every 80 to 90 ms. */
private const val TILE_LOOK_MS = 40L
