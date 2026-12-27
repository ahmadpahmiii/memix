package app.memix.feature.stickers

import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.EditorTool
import app.memix.core.domain.sticker.CatalogStickerFile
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
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the Stickers sheet needs from the editor it is open in. */
interface StickerSheetHost {
    val scope: CoroutineScope

    val editor: ProjectType

    /** The sheet as the editor's state holds it; null while it is closed. */
    var sheet: StickerSheetUi?

    /** Add from your files: opens the system picker, whose answer comes back as [StickerSheetAction.FilePicked]. */
    fun openFilePicker()

    /** Puts [media] in the project as one step and closes the sheet with [StickerSheetController.close]; [source] and [packId] are for the usage numbers. */
    fun land(media: MediaRef, source: String, packId: String?)

    /** The user closed the sheet without picking anything. */
    fun dismissed() = Unit
}

/**
 * The Stickers sheet of both editors (spec docs/ux/specs/P4-12-stickers-in-video.md): the lists (My stickers, the packs), the tiles' pictures, landing a sticker, Add from
 * your files and Delete with Undo. A sticker's file is copied into the project's folder before the one step that puts it in the project, so a failure leaves the sheet open
 * and writes nothing.
 */
class StickerSheetController(private val host: StickerSheetHost, private val projectId: String, private val use: StickerSheetUseCases) {
    private var mine: List<MySticker> = emptyList()
    private var packs: List<CatalogStickerPack> = emptyList()

    // Where the pack stickers shown so far are on the phone, by tile key.
    private val files = HashMap<String, String>()

    // The tab last used in this visit (spec → Entry and exit).
    private var lastTabId: String? = null
    private var working: Job? = null
    private var nextDeleteSerial = 0

    // A tile waiting out its Undo window.
    private var pendingDelete: StickerTileUi? = null
    private var deleteTimeout: Job? = null

    /** Opens the sheet; [afterLoad] runs once its lists are in. */
    fun open(afterLoad: suspend () -> Unit = {}) {
        if (host.sheet != null) return
        host.sheet = StickerSheetUi()
        host.scope.launch {
            load()
            afterLoad()
        }
    }

    /** Closes the sheet; a delete still waiting for its Undo becomes final. */
    fun close() {
        if (host.sheet == null) return
        finishPendingDelete()
        working?.cancel()
        working = null
        host.sheet = null
    }

    fun onAction(action: StickerSheetAction) {
        when (action) {
            is StickerSheetAction.SelectTab -> selectTab(action.tabId)
            is StickerSheetAction.TileShown -> loadPicture(action.tile)
            is StickerSheetAction.Pick -> pick(action.tile)
            StickerSheetAction.Import -> if (host.sheet?.importState == StickerImportState.IDLE) host.openFilePicker()
            is StickerSheetAction.FilePicked -> filePicked(action.origin)
            StickerSheetAction.PickerUnavailable -> showToast(StickerSheetToast.Unreadable)
            is StickerSheetAction.Delete -> delete(action.tile)
            StickerSheetAction.UndoDelete -> undoDelete()
            StickerSheetAction.Dismiss -> {
                close()
                host.dismissed()
            }
        }
    }

    /** The app went to the background: a delete inside its Undo window becomes final, because the process may be gone before the end of it. */
    fun settleDelete() {
        if (pendingDelete == null) return
        finishPendingDelete()
        host.sheet = host.sheet?.copy(toast = null)
    }

    fun showToast(toast: StickerSheetToast) {
        host.sheet = host.sheet?.copy(toast = toast, placingKey = null)
    }

    private fun selectTab(tabId: String) {
        val sheet = host.sheet ?: return
        if (sheet.selectedTabId == tabId) return
        lastTabId = tabId
        finishPendingDelete()
        show(sheet.copy(selectedTabId = tabId, toast = null))
    }

    private suspend fun load() {
        mine = use.listMine()
        packs = use.listPacks()
        val sheet = host.sheet ?: return
        val tabs = (listOf(StickerTabUi(MY_STICKERS_TAB, null)) + packs.map { StickerTabUi(it.id, it.title) }).toImmutableList()
        val wanted = lastTabId?.takeIf { id -> tabs.any { it.id == id } } ?: if (mine.isNotEmpty() || packs.isEmpty()) MY_STICKERS_TAB else packs.first().id
        show(sheet.copy(tabs = tabs, selectedTabId = wanted, loaded = true))
    }

    // The sheet with the tiles and the credit line of its selected tab.
    private fun show(sheet: StickerSheetUi) {
        val pack = packs.firstOrNull { it.id == sheet.selectedTabId }
        val tiles = pack?.stickers?.map { sticker -> tileOf("${pack.id}/${sticker.id}", sticker.animated) } ?: mine.map { StickerTileUi(it.path, it.path, it.animated) }
        host.sheet = sheet.copy(tiles = tiles.toImmutableList(), credit = pack?.credit)
    }

    private fun tileOf(key: String, animated: Boolean) = StickerTileUi(key, files[key], animated, plays = animated)

    // A tile came into view: its picture is put on the phone (spec → Catalog tiles and the phone). One that can't be had stays a plain tile, and a tap on it says why.
    private fun loadPicture(tile: StickerTileUi) {
        if (tile.path != null || tile.key in files) return
        host.scope.launch {
            val file = use.catalogFile(tile.key.substringBefore('/'), tile.key.substringAfter('/')) as? CatalogStickerFile.Ready ?: return@launch
            files[tile.key] = file.path
            val sheet = host.sheet ?: return@launch
            host.sheet = sheet.copy(tiles = sheet.tiles.map { if (it.key == tile.key) it.copy(path = file.path) else it }.toImmutableList())
        }
    }

    private fun pick(tile: StickerTileUi) {
        val sheet = host.sheet ?: return
        if (sheet.placingKey != null) return
        host.sheet = sheet.copy(placingKey = tile.key, toast = null)
        working = host.scope.launch { if (sheet.isMine) placeMine(tile) else placeFromPack(tile) }
    }

    private suspend fun placeMine(tile: StickerTileUi) {
        val path = tile.path ?: return showToast(StickerSheetToast.FileMissing)
        when (val placed = use.place(projectId, path)) {
            is StickerPlacement.Placed -> land(placed.media, source = "mine")
            StickerPlacement.Missing -> showToast(StickerSheetToast.FileMissing)
            StickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
        }
    }

    private suspend fun placeFromPack(tile: StickerTileUi) {
        val packId = tile.key.substringBefore('/')
        when (val placed = use.placeCatalog(projectId, packId, tile.key.substringAfter('/'))) {
            is CatalogStickerPlacement.Placed -> land(placed.media, source = "pack", packId)
            CatalogStickerPlacement.Offline -> showToast(StickerSheetToast.Offline)
            CatalogStickerPlacement.Failed -> showToast(StickerSheetToast.AddFailed)
        }
    }

    // The system picker ended: nothing picked leaves the sheet as it was; a file is read, kept in My stickers and landed at once (spec → Add from your files).
    private fun filePicked(origin: MediaOrigin?) {
        if (origin == null || host.sheet == null) return
        working = host.scope.launch { importAndLand(origin) }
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
                is StickerPlacement.Placed -> land(placed.media, source = "file")
                StickerPlacement.Missing, StickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
            }
        }
    }

    // The host closes the sheet while this runs inside [working]: it must not be cancelled halfway.
    private fun land(media: MediaRef, source: String, packId: String? = null) {
        working = null
        host.land(media, source, packId)
    }

    private fun toastOf(failure: StickerImportFailure): StickerSheetToast = when (failure) {
        StickerImportFailure.UNSUPPORTED -> StickerSheetToast.Unsupported
        StickerImportFailure.TOO_BIG -> StickerSheetToast.TooBig
        StickerImportFailure.TOO_LONG -> StickerSheetToast.TooLong
        StickerImportFailure.UNREADABLE -> StickerSheetToast.Unreadable
        StickerImportFailure.STORAGE -> StickerSheetToast.AddFailed
    }

    private fun setImportState(state: StickerImportState) {
        host.sheet = host.sheet?.copy(importState = state)
    }

    private fun delete(tile: StickerTileUi) {
        val sheet = host.sheet ?: return
        if (tile !in sheet.tiles) return
        finishPendingDelete()
        pendingDelete = tile
        mine = mine.filterNot { it.path == tile.path }
        host.sheet = sheet.copy(tiles = sheet.tiles.filter { other -> other.key != tile.key }.toImmutableList(), toast = StickerSheetToast.Deleted(nextDeleteSerial++))
        deleteTimeout = host.scope.launch {
            delay(UNDO_WINDOW_MS)
            settleDelete()
        }
    }

    private fun undoDelete() {
        if (pendingDelete == null) return
        deleteTimeout?.cancel()
        pendingDelete = null
        // The file was never deleted, so the list read again has the tile back in its place.
        host.scope.launch {
            mine = use.listMine()
            host.sheet?.let { show(it.copy(toast = null)) }
        }
    }

    // The tile's file goes when its Undo window ends or the sheet closes; placed copies have their own file.
    private fun finishPendingDelete() {
        val tile = pendingDelete ?: return
        pendingDelete = null
        // Last, because the timeout itself may be what called this.
        val timeout = deleteTimeout
        deleteTimeout = null
        tile.path?.let { path ->
            host.scope.launch {
                use.delete(path)
                use.analytics.log(AnalyticsEvent.ToolUse(host.editor, EditorTool.DELETE_STICKER))
            }
        }
        timeout?.cancel()
    }

    private companion object {
        const val UNDO_WINDOW_MS = 8_000L
        const val WORKING_LOOK_DELAY_MS = 300L
    }
}
