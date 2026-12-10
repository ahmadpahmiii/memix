package app.memix.feature.photoeditor

import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.EditorTool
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the sheet's behavior needs from the photo editor: its state, and landing a placed sticker on the canvas. */
internal interface StickerSheetHost {
    val scope: CoroutineScope

    val uiState: PhotoEditorUiState

    fun updateUiState(transform: (PhotoEditorUiState) -> PhotoEditorUiState)

    /** Puts [media] on the canvas as one step "Add sticker" and closes the sheet (a refusal explains on the stage instead). */
    fun landSticker(media: MediaRef)
}

/**
 * The Stickers sheet of the photo editor (spec docs/ux/specs/P4-12-stickers-in-video.md, built on P2-14's): the lists (My stickers, the catalog's packs), landing a sticker,
 * Add from your files and Delete with Undo. It drives the one sheet `:core:ui` draws for both editors. A sticker's file is copied into the project's folder before the one step
 * that puts it on the canvas, so a failure leaves the sheet open and writes nothing.
 */
internal class StickerSheetControl(private val host: StickerSheetHost, private val projectId: String, private val use: StickerSheetUseCases) {
    private var mine: List<MySticker> = emptyList()
    private var packs: List<CatalogStickerPack> = emptyList()

    // The tab last used in this visit.
    private var lastTabId: String? = null
    private var working: Job? = null
    private var nextDeleteSerial = 0
    private var pendingDelete: StickerTileUi? = null
    private var deleteTimeout: Job? = null

    fun open(packRowCount: suspend () -> Int?) {
        if (host.uiState.stickerSheet != null) return
        host.updateUiState { it.copy(stickerSheet = StickerSheetUi(), panel = null, canvasPanel = null) }
        host.scope.launch {
            host.updateUiState { it.copy(stickerPacksRow = null) }
            load()
            val count = packRowCount()
            host.updateUiState { current -> current.copy(stickerPacksRow = count) }
        }
    }

    /** Closes the sheet; a delete still waiting for its Undo becomes final. */
    fun close() {
        if (host.uiState.stickerSheet == null) return
        finishPendingDelete()
        working?.cancel()
        working = null
        host.updateUiState { it.copy(stickerSheet = null) }
    }

    /** The app went to the background: a delete inside its Undo window becomes final, because the process may be gone before the end of it. */
    fun settleDelete() {
        if (pendingDelete == null) return
        finishPendingDelete()
        host.updateUiState { current -> current.stickerSheet?.let { current.copy(stickerSheet = it.copy(toast = null)) } ?: current }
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
        working = host.scope.launch { if (sheet.isMine) placeMine(tile) else placeFromPack(sheet.selectedTabId, tile) }
    }

    fun importTapped() {
        val sheet = host.uiState.stickerSheet ?: return
        if (sheet.importState != StickerImportState.IDLE) return
        host.updateUiState { it.copy(stickerPickRequest = it.stickerPickRequest + 1) }
    }

    fun pickerUnavailable() = showToast(StickerSheetToast.Unreadable)

    /** The system picker ended: nothing picked leaves the sheet as it was; a file is read, kept in My stickers and landed at once. */
    fun filePicked(origin: MediaOrigin?) {
        if (origin == null || host.uiState.stickerSheet == null) return
        working = host.scope.launch { importAndLand(origin) }
    }

    fun delete(tile: StickerTileUi) {
        val sheet = host.uiState.stickerSheet ?: return
        if (tile !in sheet.tiles) return
        finishPendingDelete()
        pendingDelete = tile
        mine = mine.filterNot { it.path == tile.path }
        val serial = nextDeleteSerial++
        host.updateUiState { it.copy(stickerSheet = sheet.copy(tiles = sheet.tiles.filter { other -> other.key != tile.key }.toImmutableList(), toast = StickerSheetToast.Deleted(serial))) }
        deleteTimeout = host.scope.launch {
            delay(UNDO_WINDOW_MS)
            finishPendingDelete()
            host.updateUiState { current -> current.stickerSheet?.let { current.copy(stickerSheet = it.copy(toast = null)) } ?: current }
        }
    }

    fun undoDelete() {
        if (pendingDelete == null) return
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

    // The tile's file goes when its Undo window ends or the sheet closes; placed copies have their own file.
    private fun finishPendingDelete() {
        val tile = pendingDelete ?: return
        deleteTimeout?.cancel()
        pendingDelete = null
        val path = tile.path ?: return
        host.scope.launch {
            use.delete(path)
            use.analytics.log(AnalyticsEvent.ToolUse(ProjectType.PHOTO, EditorTool.DELETE_STICKER))
        }
    }

    private suspend fun load() {
        mine = use.listMine()
        packs = use.listPacks().orEmpty()
        val sheet = host.uiState.stickerSheet ?: return
        val tabs = (listOf(StickerTabUi(MY_STICKERS_TAB, null)) + packs.map { StickerTabUi(it.id, it.title) }).toImmutableList()
        val wanted = lastTabId?.takeIf { id -> tabs.any { it.id == id } } ?: if (mine.isNotEmpty() || packs.isEmpty()) MY_STICKERS_TAB else packs.first().id
        show(sheet.copy(tabs = tabs, selectedTabId = wanted, loaded = true))
    }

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
            is StickerPlacement.Placed -> host.landSticker(placed.media)
            StickerPlacement.Missing -> showToast(StickerSheetToast.FileMissing)
            StickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
        }
    }

    private suspend fun placeFromPack(packId: String, tile: StickerTileUi) {
        val pack = packs.firstOrNull { it.id == packId } ?: return showToast(StickerSheetToast.AddFailed)
        val sticker = pack.stickers.firstOrNull { "${pack.id}/${it.id}" == tile.key } ?: return showToast(StickerSheetToast.AddFailed)
        when (val placed = use.placeCatalog(projectId, pack, sticker)) {
            is CatalogStickerPlacement.Placed -> host.landSticker(placed.media)
            CatalogStickerPlacement.Offline -> showToast(StickerSheetToast.Offline)
            CatalogStickerPlacement.Failed, CatalogStickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
        }
    }

    private suspend fun importAndLand(origin: MediaOrigin) {
        // Under 300 ms nothing shows; after that the row looks pressed, and for a big file it says "Adding…".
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
                is StickerPlacement.Placed -> host.landSticker(placed.media)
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
