package app.memix.feature.videoeditor

import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.EditorTool
import app.memix.core.domain.project.replaceStickerItem
import app.memix.core.domain.project.addStickerItem
import app.memix.core.domain.project.stickerItem
import app.memix.core.domain.sticker.CatalogStickerPack
import app.memix.core.domain.sticker.CatalogStickerPlacement
import app.memix.core.domain.sticker.MySticker
import app.memix.core.domain.sticker.StickerImport
import app.memix.core.domain.sticker.StickerImportFailure
import app.memix.core.domain.sticker.StickerPlacement
import app.memix.core.domain.sticker.StickerSheetUseCases
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.ProjectType
import app.memix.core.ui.stickers.MY_STICKERS_TAB
import app.memix.core.ui.stickers.StickerImportState
import app.memix.core.ui.stickers.StickerSheetToast
import app.memix.core.ui.stickers.StickerSheetUi
import app.memix.core.ui.stickers.StickerTabUi
import app.memix.core.ui.stickers.StickerTileUi
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Stickers sheet of the video editor (spec docs/ux/specs/P4-12-stickers-in-video.md): the lists (My stickers, the catalog's packs), landing a sticker at the playhead
 * (or replacing the selected one), Add from your files and Delete with Undo. A sticker's file is copied into the project's folder before the one undo step that puts it on the
 * timeline, so a failure leaves the sheet open and writes nothing.
 */
internal class StickerSheetControl(private val host: EditorHost, private val projectId: String, private val use: StickerSheetUseCases) {
    private var mine: List<MySticker> = emptyList()
    private var packs: List<CatalogStickerPack> = emptyList()

    // The tab last used in this visit (spec → Entry and exit).
    private var lastTabId: String? = null

    // Set when the sheet was opened by Replace: a tile then replaces this sticker instead of adding one.
    private var replacingItemId: String? = null
    private var working: Job? = null
    private var nextDeleteSerial = 0

    // A tile waiting out its Undo window.
    private var pendingDelete: PendingDelete? = null
    private var deleteTimeout: Job? = null

    private class PendingDelete(val tile: StickerTileUi)

    /** The Stickers tool (add) or Replace on a sticker's bar ([replacing] is that sticker): pauses and opens the sheet. */
    fun open(replacing: String?) {
        if (host.uiState.stickerSheet != null || host.currentProject() == null) return
        host.preview?.pause()
        replacingItemId = replacing
        host.updateUiState { it.copy(stickerSheet = StickerSheetUi()) }
        host.scope.launch { load() }
    }

    fun close() {
        if (host.uiState.stickerSheet == null) return
        finishPendingDelete()
        working?.cancel()
        working = null
        replacingItemId = null
        host.updateUiState { it.copy(stickerSheet = null) }
        host.returnFocusTo(FocusTarget.STICKERS_TOOL)
    }

    fun selectTab(tabId: String) {
        val sheet = host.uiState.stickerSheet ?: return
        if (sheet.selectedTabId == tabId) return
        lastTabId = tabId
        finishPendingDelete()
        show(sheet.copy(selectedTabId = tabId, toast = null))
    }

    fun pick(tile: StickerTileUi) {
        val sheet = host.uiState.stickerSheet ?: return
        if (sheet.placingKey != null) return
        host.updateUiState { it.copy(stickerSheet = sheet.copy(placingKey = tile.key, toast = null)) }
        working = host.scope.launch {
            if (sheet.isMine) placeMine(tile) else placeFromPack(sheet.selectedTabId, tile)
        }
    }

    fun importTapped() {
        val sheet = host.uiState.stickerSheet ?: return
        if (sheet.importState != StickerImportState.IDLE) return
        host.updateUiState { it.copy(stickerPickRequest = it.stickerPickRequest + 1) }
    }

    fun pickerUnavailable() = showToast(StickerSheetToast.Unreadable)

    /** The system picker ended: nothing picked leaves the sheet as it was; a file is read, kept in My stickers and landed at once (spec → Add from your files). */
    fun filePicked(origin: MediaOrigin?) {
        if (origin == null || host.uiState.stickerSheet == null) return
        working = host.scope.launch { importAndLand(origin) }
    }

    fun delete(tile: StickerTileUi) {
        val sheet = host.uiState.stickerSheet ?: return
        if (tile !in sheet.tiles) return
        finishPendingDelete()
        pendingDelete = PendingDelete(tile)
        mine = mine.filterNot { it.path == tile.path }
        val serial = nextDeleteSerial++
        host.updateUiState { it.copy(stickerSheet = sheet.copy(tiles = sheet.tiles.filter { other -> other.key != tile.key }.toImmutableList(), toast = StickerSheetToast.Deleted(serial))) }
        deleteTimeout = host.scope.launch {
            delay(UNDO_WINDOW_MS)
            finishPendingDelete()
        }
    }

    fun undoDelete() {
        val pending = pendingDelete ?: return
        deleteTimeout?.cancel()
        pendingDelete = null
        val sheet = host.uiState.stickerSheet ?: return
        // The file was never deleted, so the list read again has the tile back in its place.
        host.scope.launch {
            mine = use.listMine()
            show(sheet.copy(toast = null))
        }
    }

    fun retryPack() {
        host.scope.launch { load() }
    }

    // The tile's file goes when its Undo window ends or the sheet closes; the toast says placed copies are not affected, because they have their own file.
    private fun finishPendingDelete() {
        val pending = pendingDelete ?: return
        deleteTimeout?.cancel()
        pendingDelete = null
        val path = pending.tile.path ?: return
        host.scope.launch {
            use.delete(path)
            use.analytics.log(AnalyticsEvent.ToolUse(ProjectType.VIDEO, EditorTool.DELETE_STICKER))
        }
    }

    private suspend fun load() {
        mine = use.listMine()
        packs = use.listPacks().orEmpty()
        val sheet = host.uiState.stickerSheet ?: return
        val tabs = (listOf(StickerTabUi(MY_STICKERS_TAB, null)) + packs.map { StickerTabUi(it.id, it.title) }).toImmutableList()
        val wanted = lastTabId?.takeIf { id -> tabs.any { it.id == id } }
            ?: if (mine.isNotEmpty() || packs.isEmpty()) MY_STICKERS_TAB else packs.first().id
        show(sheet.copy(tabs = tabs, selectedTabId = wanted, loaded = true))
    }

    // The sheet showing tab [sheet].selectedTabId's tiles and credit line.
    private fun show(sheet: StickerSheetUi) {
        val pack = packs.firstOrNull { it.id == sheet.selectedTabId }
        val tiles = if (pack == null) {
            mine.map { StickerTileUi(it.path, it.path, it.animated) }
        } else {
            pack.stickers.map { sticker -> StickerTileUi("${pack.id}/${sticker.id}", sticker.cachedPath, sticker.animated) }
        }
        host.updateUiState { it.copy(stickerSheet = sheet.copy(tiles = tiles.toImmutableList(), credit = pack?.credit, packFailed = false, packLoading = false)) }
    }

    private suspend fun placeMine(tile: StickerTileUi) {
        val path = tile.path ?: return showToast(StickerSheetToast.FileMissing)
        when (val placed = use.place(projectId, path)) {
            is StickerPlacement.Placed -> land(placed.media, value = "mine", packId = null)
            StickerPlacement.Missing -> showToast(StickerSheetToast.FileMissing)
            StickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
        }
    }

    private suspend fun placeFromPack(packId: String, tile: StickerTileUi) {
        val pack = packs.firstOrNull { it.id == packId } ?: return showToast(StickerSheetToast.AddFailed)
        val sticker = pack.stickers.firstOrNull { "${pack.id}/${it.id}" == tile.key } ?: return showToast(StickerSheetToast.AddFailed)
        when (val placed = use.placeCatalog(projectId, pack, sticker)) {
            is CatalogStickerPlacement.Placed -> land(placed.media, value = "pack", packId = pack.id)
            CatalogStickerPlacement.Offline -> showToast(StickerSheetToast.Offline)
            CatalogStickerPlacement.Failed, CatalogStickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
        }
    }

    private suspend fun importAndLand(origin: MediaOrigin) {
        // Under 300 ms nothing shows; after that the row looks pressed, and for a big file it says "Adding…" (spec → Add from your files → Wait).
        val pressedLook = host.scope.launch {
            delay(WORKING_LOOK_DELAY_MS)
            setImportState(StickerImportState.WORKING)
        }
        val result = try {
            use.importFile(origin, onBigFile = { setImportState(StickerImportState.WORKING_LONG) })
        } finally {
            pressedLook.cancel()
            setImportState(StickerImportState.IDLE)
        }
        when (result) {
            is StickerImport.Failed -> showToast(toastOf(result.failure))
            is StickerImport.Added -> when (val placed = use.place(projectId, result.storePath)) {
                is StickerPlacement.Placed -> land(placed.media, value = "file", packId = null)
                StickerPlacement.Missing, StickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
            }
        }
    }

    private fun toastOf(failure: StickerImportFailure): StickerSheetToast = when (failure) {
        StickerImportFailure.UNSUPPORTED -> StickerSheetToast.Unsupported
        StickerImportFailure.TOO_BIG -> StickerSheetToast.TooBig
        StickerImportFailure.TOO_LONG -> StickerSheetToast.TooLong
        StickerImportFailure.UNREADABLE -> StickerSheetToast.Unreadable
        StickerImportFailure.STORAGE -> StickerSheetToast.AddFailed
    }

    // One undo step "Add sticker" (or "Replace sticker"): the sheet closes first, so a refusal's toast (a fifth moving sticker) shows on the stage (spec → Fifth animated).
    private fun land(media: MediaRef, value: String, packId: String?) {
        val replacing = replacingItemId
        val atUs = host.currentPositionUs()
        val itemId = replacing ?: host.newId()
        val newTrackId = host.newId()
        closeForLanding()
        val landed = if (replacing != null) {
            host.commit(VideoEdit.REPLACE_STICKER) { it.replaceStickerItem(replacing, media) }
        } else {
            host.commit(VideoEdit.ADD_STICKER, value = value, packId = packId) { it.addStickerItem(media, atUs, itemId, newTrackId) }
        }
        if (!landed) return host.returnFocusTo(FocusTarget.STICKERS_TOOL)
        val item = host.currentProject()?.stickerItem(itemId) ?: return
        val landing = host.newLanding(persistentSetOf(itemId))
        host.updateUiState { it.withSelection(itemId, host.currentProject()).copy(landed = landing) }
        host.showToast(ToastMessage.StickerAdded(item.startUs), spokenOnly = true)
        host.returnFocusTo(FocusTarget.SELECTED_STICKER)
    }

    private fun closeForLanding() {
        finishPendingDelete()
        working = null
        replacingItemId = null
        host.updateUiState { it.copy(stickerSheet = null) }
    }

    private fun setImportState(state: StickerImportState) {
        host.updateUiState { current -> current.stickerSheet?.let { current.copy(stickerSheet = it.copy(importState = state)) } ?: current }
    }

    private fun showToast(toast: StickerSheetToast) {
        host.updateUiState { current -> current.stickerSheet?.let { current.copy(stickerSheet = it.copy(toast = toast, placingKey = null)) } ?: current }
    }

    private companion object {
        const val UNDO_WINDOW_MS = 8_000L
        const val WORKING_LOOK_DELAY_MS = 300L
    }
}
