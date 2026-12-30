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
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.Menu
import app.memix.core.designsystem.component.MenuItem
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Tabs
import app.memix.core.designsystem.component.Toast
import app.memix.core.designsystem.component.ToastAction
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.sticker.StickerShelfKind
import app.memix.core.model.project.StickerAnimationCatalog
import app.memix.core.ui.SearchField
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneImageUse
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.edit_delete
import memix.feature.stickers.generated.resources.Res
import memix.feature.stickers.generated.resources.a11y_sticker_tile
import memix.feature.stickers.generated.resources.a11y_sticker_tile_animated
import memix.feature.stickers.generated.resources.a11y_stickers_report
import memix.feature.stickers.generated.resources.stickers_add_failed
import memix.feature.stickers.generated.resources.stickers_community_empty
import memix.feature.stickers.generated.resources.stickers_deleted
import memix.feature.stickers.generated.resources.stickers_deleted_a11y
import memix.feature.stickers.generated.resources.stickers_empty_body_video
import memix.feature.stickers.generated.resources.stickers_empty_title
import memix.feature.stickers.generated.resources.stickers_file_missing
import memix.feature.stickers.generated.resources.stickers_gifs_note
import memix.feature.stickers.generated.resources.stickers_gifs_report_thanks
import memix.feature.stickers.generated.resources.stickers_gifs_search_hint
import memix.feature.stickers.generated.resources.stickers_hidden
import memix.feature.stickers.generated.resources.stickers_hide
import memix.feature.stickers.generated.resources.stickers_import_hint
import memix.feature.stickers.generated.resources.stickers_import_row
import memix.feature.stickers.generated.resources.stickers_import_too_big
import memix.feature.stickers.generated.resources.stickers_import_too_long
import memix.feature.stickers.generated.resources.stickers_import_unreadable
import memix.feature.stickers.generated.resources.stickers_import_unsupported
import memix.feature.stickers.generated.resources.stickers_import_working
import memix.feature.stickers.generated.resources.stickers_offline
import memix.feature.stickers.generated.resources.stickers_pack_credit
import memix.feature.stickers.generated.resources.stickers_report
import memix.feature.stickers.generated.resources.stickers_report_broken
import memix.feature.stickers.generated.resources.stickers_report_failed
import memix.feature.stickers.generated.resources.stickers_report_hint
import memix.feature.stickers.generated.resources.stickers_report_offensive
import memix.feature.stickers.generated.resources.stickers_report_offline
import memix.feature.stickers.generated.resources.stickers_report_other
import memix.feature.stickers.generated.resources.stickers_report_prompt
import memix.feature.stickers.generated.resources.stickers_report_rights
import memix.feature.stickers.generated.resources.stickers_report_thanks
import memix.feature.stickers.generated.resources.stickers_retry
import memix.feature.stickers.generated.resources.stickers_search_clear_a11y
import memix.feature.stickers.generated.resources.stickers_search_hint
import memix.feature.stickers.generated.resources.stickers_search_none
import memix.feature.stickers.generated.resources.stickers_searching
import memix.feature.stickers.generated.resources.stickers_share
import memix.feature.stickers.generated.resources.stickers_share_back_a11y
import memix.feature.stickers.generated.resources.stickers_share_row
import memix.feature.stickers.generated.resources.stickers_share_row_hint
import memix.feature.stickers.generated.resources.stickers_share_sent
import memix.feature.stickers.generated.resources.stickers_share_title
import memix.feature.stickers.generated.resources.stickers_shelf_failed
import memix.feature.stickers.generated.resources.stickers_shelf_offline
import memix.feature.stickers.generated.resources.stickers_tab_community
import memix.feature.stickers.generated.resources.stickers_tab_gifs
import memix.feature.stickers.generated.resources.stickers_tab_mine
import memix.feature.stickers.generated.resources.stickers_title
import memix.feature.stickers.generated.resources.stickers_undo
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Stickers sheet (spec docs/ux/specs/P4-12-stickers-in-video.md → The Stickers sheet; P2-14 is its base): My stickers with the Add from your files row, and one tab for
 * each pack, whose moving stickers move (L-29), and for each online shelf (L-33, L-34). A tap on a tile lands it; a long press offers Share and Delete with Undo in My stickers, and
 * the report of an online one, with Hide for one of the community (L-71). The share form takes the place of the lists. Lives at the root of the editor screen, so its Menu and toast are placed in window coordinates. [imageSource] decodes the tiles off the main thread; pictures are held only while the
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
    val shown = sheet ?: last[0]
    val share = shown?.share
    var pressed by remember { mutableStateOf<PressedTile?>(null) }
    var showsMenu by remember { mutableStateOf(false) }
    Box(modifier.fillMaxSize()) {
        Sheet(
            visible = sheet != null,
            onDismiss = { onAction(StickerSheetAction.Dismiss) },
            title = stringResource(if (share != null) Res.string.stickers_share_title else Res.string.stickers_title),
            onBack = { onAction(if (share != null) StickerSheetAction.CloseShare else StickerSheetAction.Dismiss) },
            titleLeading = if (share != null) ({ IconButton(MemixIcons.ArrowBack, stringResource(Res.string.stickers_share_back_a11y), { onAction(StickerSheetAction.CloseShare) }) }) else null,
        ) {
            when {
                share != null -> StickerSharePane(share, onAction) { StickerPicture(share.tile.path, remember { HashMap() }, imageSource, moves = share.tile.animated && !MemixTheme.reduceMotion, Modifier.size(MemixSize.gridTileMin)) }
                shown != null -> StickerSheetContent(shown, onAction, imageSource, aboveGrid, emptyMine, onMenu = { tile, at ->
                    pressed = PressedTile(tile, at)
                    showsMenu = true
                })
            }
        }
        pressed?.let { TileMenu(it, showsMenu && sheet != null, shown, onAction, onDismiss = { showsMenu = false }) }
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(MemixSpacing.space4), contentAlignment = Alignment.TopCenter) {
            FadingToast(sheet?.toast) { toast -> SheetToast(toast, onAction) }
        }
    }
}

// Not a data class: each long press opens its menu from the start.
private class PressedTile(val tile: StickerTileUi, val at: IntOffset)

// Long press on a tile: what can be done with one of the user's own, or hiding one of the community (L-71) and the report of an online one, whose reasons take the menu's place.
@Composable
private fun TileMenu(pressed: PressedTile, expanded: Boolean, sheet: StickerSheetUi?, onAction: (StickerSheetAction) -> Unit, onDismiss: () -> Unit) {
    var asksReason by remember(pressed) { mutableStateOf(false) }
    val deleteLabel = stringResource(UiRes.string.edit_delete)
    val shareLabel = stringResource(Res.string.stickers_share)
    val hideLabel = stringResource(Res.string.stickers_hide)
    val reportLabel = stringResource(Res.string.stickers_report)
    val prompt = stringResource(Res.string.stickers_report_prompt)
    val reasons = SoundReportReason.entries.map { it to stringResource(it.label) }
    val isMine = sheet?.isMine != false
    val canHide = sheet?.shelf?.kind == StickerShelfKind.COMMUNITY
    val tile = pressed.tile
    Menu(
        expanded,
        pressPoint = pressed.at,
        title = when {
            isMine -> deleteLabel
            canHide -> hideLabel
            else -> reportLabel
        },
        items = {
            when {
                isMine -> listOfNotNull(
                    MenuItem(shareLabel, { onAction(StickerSheetAction.OpenShare(tile)) }).takeIf { sheet?.canShare == true && tile.path != null },
                    MenuItem(deleteLabel, { onAction(StickerSheetAction.Delete(tile)) }),
                )
                asksReason -> listOf(MenuItem(prompt, {}, enabled = false)) + reasons.map { (reason, label) -> MenuItem(label, { onAction(StickerSheetAction.Report(tile, reason)) }) }
                else -> listOfNotNull(
                    MenuItem(hideLabel, { onAction(StickerSheetAction.Hide(tile.key, hide = true)) }).takeIf { canHide },
                    MenuItem(reportLabel, { asksReason = true }, closesMenu = false),
                )
            }
        },
        onDismiss = onDismiss,
    )
}

private val SoundReportReason.label: StringResource
    get() = when (this) {
        SoundReportReason.RIGHTS -> Res.string.stickers_report_rights
        SoundReportReason.OFFENSIVE -> Res.string.stickers_report_offensive
        SoundReportReason.BROKEN -> Res.string.stickers_report_broken
        SoundReportReason.OTHER -> Res.string.stickers_report_other
    }

@Composable
private fun SheetToast(toast: StickerSheetToast, onAction: (StickerSheetAction) -> Unit) {
    val width = Modifier.fillMaxWidth()
    when (toast) {
        is StickerSheetToast.Deleted -> {
            val spoken = stringResource(Res.string.stickers_deleted_a11y)
            Toast(stringResource(Res.string.stickers_deleted), action = ToastAction(stringResource(Res.string.stickers_undo)) { onAction(StickerSheetAction.UndoDelete) }, modifier = width.semantics { contentDescription = spoken })
        }
        is StickerSheetToast.Hidden ->
            Toast(stringResource(Res.string.stickers_hidden), width, action = ToastAction(stringResource(Res.string.stickers_undo)) { onAction(StickerSheetAction.Hide(toast.tileKey, hide = false)) })
        StickerSheetToast.Offline -> Toast(stringResource(Res.string.stickers_offline), width)
        StickerSheetToast.AddFailed -> Toast(stringResource(Res.string.stickers_add_failed), width)
        StickerSheetToast.Unsupported -> Toast(stringResource(Res.string.stickers_import_unsupported), width)
        StickerSheetToast.TooBig -> Toast(stringResource(Res.string.stickers_import_too_big, StickerAnimationCatalog.MAX_FILE_MB, StickerAnimationCatalog.MAX_ANIMATED_LONG_SIDE_PX), width)
        StickerSheetToast.TooLong -> Toast(stringResource(Res.string.stickers_import_too_long, StickerAnimationCatalog.MAX_LOOP_SECONDS), width)
        StickerSheetToast.Unreadable -> Toast(stringResource(Res.string.stickers_import_unreadable), width)
        StickerSheetToast.FileMissing -> Toast(stringResource(Res.string.stickers_file_missing), width)
        StickerSheetToast.Shared -> Toast(stringResource(Res.string.stickers_share_sent), width)
        is StickerSheetToast.Reported -> Toast(stringResource(if (toast.byService) Res.string.stickers_gifs_report_thanks else Res.string.stickers_report_thanks), width)
        StickerSheetToast.ReportOffline -> Toast(stringResource(Res.string.stickers_report_offline), width)
        StickerSheetToast.ReportFailed -> Toast(stringResource(Res.string.stickers_report_failed), width)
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
            val language = appLanguageCode()
            val titles = sheet.tabs.map { tab ->
                when (tab.shelf) {
                    StickerShelfKind.GIFS -> stringResource(Res.string.stickers_tab_gifs)
                    StickerShelfKind.COMMUNITY -> stringResource(Res.string.stickers_tab_community)
                    null -> tab.title?.inLanguage(language) ?: stringResource(Res.string.stickers_tab_mine)
                }
            }
            Tabs(titles, selected, onSelect = { onAction(StickerSheetAction.SelectTab(sheet.tabs[it].id)) })
        }
        val shelf = sheet.shelf
        if (shelf != null) {
            val hint = if (shelf.kind == StickerShelfKind.GIFS) Res.string.stickers_gifs_search_hint else Res.string.stickers_search_hint
            SearchField(shelf.query, stringResource(hint), stringResource(Res.string.stickers_search_clear_a11y), { onAction(StickerSheetAction.Search(it)) }, sidePadding = 0.dp)
        }
        if (sheet.isMine) {
            FileRow(MemixIcons.Folder, stringResource(Res.string.stickers_import_row), stringResource(Res.string.stickers_import_hint, StickerAnimationCatalog.MAX_FILE_MB), sheet.importState) { onAction(StickerSheetAction.Import) }
        } else if (shelf?.kind == StickerShelfKind.COMMUNITY) {
            FileRow(MemixIcons.Share, stringResource(Res.string.stickers_share_row), stringResource(Res.string.stickers_share_row_hint), sheet.importState) { onAction(StickerSheetAction.ShareFromFiles) }
            if (sheet.tiles.isNotEmpty()) Text(stringResource(Res.string.stickers_report_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
        } else if (shelf?.kind == StickerShelfKind.GIFS) {
            Text(stringResource(Res.string.stickers_gifs_note), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        if (sheet.isMine && sheet.loaded && sheet.tiles.isNotEmpty()) aboveGrid?.invoke()
        sheet.credit?.let { Text(stringResource(Res.string.stickers_pack_credit, it), MemixTheme.type.label, color = MemixColors.textSecondary) }
        when {
            !sheet.loaded -> Unit
            shelf != null && (sheet.tiles.isEmpty() || shelf.status == StickerShelfStatus.OFFLINE || shelf.status == StickerShelfStatus.FAILED) -> ShelfMessage(shelf) { onAction(StickerSheetAction.Retry) }
            sheet.tiles.isEmpty() && sheet.isMine -> emptyMine?.invoke() ?: EmptyMine()
            else -> TileGrid(sheet, onAction, pictures, imageSource, onMenu)
        }
    }
}

// What an online tab says in place of its grid.
@Composable
private fun ShelfMessage(shelf: StickerShelfUi, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = MemixSpacing.space4).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val message = when (shelf.status) {
            StickerShelfStatus.LOADING -> stringResource(Res.string.stickers_searching)
            StickerShelfStatus.OFFLINE -> stringResource(Res.string.stickers_shelf_offline)
            StickerShelfStatus.FAILED -> stringResource(Res.string.stickers_shelf_failed)
            StickerShelfStatus.READY -> when {
                shelf.query.isNotBlank() -> stringResource(Res.string.stickers_search_none, shelf.query.trim())
                shelf.kind == StickerShelfKind.COMMUNITY -> stringResource(Res.string.stickers_community_empty)
                else -> stringResource(Res.string.stickers_shelf_failed)
            }
        }
        Text(message, MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        if (shelf.status == StickerShelfStatus.OFFLINE || shelf.status == StickerShelfStatus.FAILED) Button(stringResource(Res.string.stickers_retry), onRetry)
    }
}

// The 56 dp `surface-raised` row that opens the system picker, a line under its title; the whole row is the target.
@Composable
private fun FileRow(icon: DrawableResource, title: String, idleHint: String, state: StickerImportState, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hint = if (state == StickerImportState.WORKING_LONG) stringResource(Res.string.stickers_import_working) else idleHint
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
        Icon(icon, null, MemixColors.text, Modifier.padding(start = MemixSpacing.space4))
        Column(Modifier.weight(1f).padding(vertical = MemixSpacing.space2, horizontal = MemixSpacing.space1)) {
            Text(title, MemixTheme.type.bodyStrong)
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
        itemsIndexed(sheet.tiles, key = { _, tile -> tile.key }, contentType = { _, _ -> "sticker" }) { index, tile ->
            if (tile.path == null) LaunchedEffect(tile.key) { onAction(StickerSheetAction.TileShown(tile)) }
            if (sheet.shelf != null && index == sheet.tiles.lastIndex) LaunchedEffect(index) { onAction(StickerSheetAction.MoreShown) }
            StickerTile(tile, index + 1, sheet.tiles.size, pictures, imageSource, moves && tile.plays, copying = sheet.placingKey == tile.key, tileActions(sheet, tile, onAction), onAction, onMenu)
        }
    }
}

// What a long press offers, for a screen reader.
@Composable
private fun tileActions(sheet: StickerSheetUi, tile: StickerTileUi, onAction: (StickerSheetAction) -> Unit): List<CustomAccessibilityAction> = when {
    sheet.isMine -> buildList {
        if (sheet.canShare && tile.path != null) add(CustomAccessibilityAction(stringResource(Res.string.stickers_share)) { onAction(StickerSheetAction.OpenShare(tile)); true })
        add(CustomAccessibilityAction(stringResource(UiRes.string.edit_delete)) { onAction(StickerSheetAction.Delete(tile)); true })
    }
    sheet.shelf != null -> buildList {
        if (sheet.shelf.kind == StickerShelfKind.COMMUNITY) add(CustomAccessibilityAction(stringResource(Res.string.stickers_hide)) { onAction(StickerSheetAction.Hide(tile.key, hide = true)); true })
        SoundReportReason.entries.forEach { reason ->
            add(CustomAccessibilityAction(stringResource(Res.string.a11y_stickers_report, stringResource(reason.label))) { onAction(StickerSheetAction.Report(tile, reason)); true })
        }
    }
    else -> emptyList()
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
    longPressActions: List<CustomAccessibilityAction>,
    onAction: (StickerSheetAction) -> Unit,
    onMenu: (StickerTileUi, IntOffset) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val place = stringResource(if (tile.animated) Res.string.a11y_sticker_tile_animated else Res.string.a11y_sticker_tile, position, count)
    val name = tile.title?.let { "$it. $place" } ?: place
    val hasMenu = longPressActions.isNotEmpty()
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MemixShapes.radiusMd)
            .background(if (pressed || copying) MemixColors.hairline else MemixColors.surfaceRaised)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(tile, hasMenu) {
                detectTapGestures(
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        interactionSource.emit(press)
                        tryAwaitRelease()
                        interactionSource.emit(PressInteraction.Release(press))
                    },
                    onTap = { onAction(StickerSheetAction.Pick(tile)) },
                    onLongPress = { offset ->
                        if (!hasMenu) return@detectTapGestures
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMenu(tile, IntOffset((origin.x + offset.x).toInt(), (origin.y + offset.y).toInt()))
                    },
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = name
                onClick { onAction(StickerSheetAction.Pick(tile)); true }
                customActions = longPressActions
            },
        contentAlignment = Alignment.Center,
    ) {
        StickerPicture(tile.path, pictures, imageSource, moves, Modifier.fillMaxSize().padding(MemixSpacing.space2))
        if (tile.animated && !tile.plays) PlayChip(Modifier.align(Alignment.TopEnd).padding(MemixSpacing.space1))
    }
}

/** The picture of the sticker at [path] on another sheet's tile (meme moments, L-31); it moves unless the user turned animations off. */
@Composable
fun StickerTilePicture(path: String, imageSource: SceneImageSource, modifier: Modifier) =
    StickerPicture(path, remember { HashMap() }, imageSource, moves = !MemixTheme.reduceMotion, modifier)

/** The tile's picture, moving with [moves]; the photo icon when its file can't be read, nothing while there is none yet. [pictures] keeps the still ones. */
@Composable
private fun StickerPicture(path: String?, pictures: HashMap<String, ImageBitmap?>, imageSource: SceneImageSource, moves: Boolean, modifier: Modifier) {
    if (path == null) return
    val picture by produceState<Pair<Boolean, ImageBitmap?>>(pictures.containsKey(path) to pictures[path], path) {
        if (!pictures.containsKey(path)) pictures[path] = imageSource.decode(path, TILE_PICTURE_PX, SceneImageUse.SCREEN)?.image
        value = true to pictures[path]
    }
    val (decoded, still) = picture
    val image = (if (moves) movingPicture(path, imageSource) else null) ?: still
    when {
        image != null -> Image(BitmapPainter(image), null, modifier, contentScale = ContentScale.Fit)
        decoded -> Icon(MemixIcons.Photo, null, MemixColors.textMuted)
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
