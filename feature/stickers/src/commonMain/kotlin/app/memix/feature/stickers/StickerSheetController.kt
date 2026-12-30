package app.memix.feature.stickers

import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.EditorTool
import app.memix.core.domain.Outcome
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.sticker.CatalogStickerFile
import app.memix.core.domain.sticker.CatalogStickerPack
import app.memix.core.domain.sticker.CatalogStickerPlacement
import app.memix.core.domain.sticker.MySticker
import app.memix.core.domain.sticker.StickerImport
import app.memix.core.domain.sticker.StickerImportFailure
import app.memix.core.domain.sticker.StickerPlacement
import app.memix.core.domain.sticker.StickerSheetUseCases
import app.memix.core.domain.sticker.StickerShelfKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.ProjectType
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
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
 * your files, Delete with Undo, the online tabs ([StickerShelfBrowser]) and the share form ([StickerShareForm]). A sticker's file is copied into the project's folder
 * before the one step that puts it in the project, so a failure leaves the sheet open and writes nothing.
 */
class StickerSheetController(private val host: StickerSheetHost, private val projectId: String, private val use: StickerSheetUseCases) {
    private var mine: List<MySticker> = emptyList()
    private var packs: List<CatalogStickerPack> = emptyList()

    // Where the pack and online stickers shown so far are on the phone, by tile key, and the keys being fetched.
    private val files = HashMap<String, String>()
    private val fetching = HashSet<String>()

    private var openShelves: List<StickerShelfKind> = emptyList()
    private var hiddenIds: Set<String> = emptySet()
    private val browsers = HashMap<StickerShelfKind, StickerShelfBrowser>()
    private var shelfWatch: Job? = null
    private val shareForm = StickerShareForm(host, use.share)

    // The next picked file goes to the share form, not into the project.
    private var isPickingToShare = false

    // The tab last used in this visit (spec → Entry and exit).
    private var lastTabId: String? = null
    private var working: Job? = null
    private var nextDeleteSerial = 0

    // A tile waiting out its Undo window.
    private var pendingDelete: StickerTileUi? = null
    private var deleteTimeout: Job? = null

    // Ends any other message, so none stays over the tiles.
    private var toastTimeout: Job? = null

    /** Opens the sheet; [afterLoad] runs once its lists are in. */
    fun open(afterLoad: suspend () -> Unit = {}) {
        if (host.sheet != null) return
        host.sheet = StickerSheetUi()
        host.scope.launch {
            load()
            afterLoad()
        }
        // Remembered shelves are there with the first lists; a tab the server has just switched on or off comes or goes a moment later.
        shelfWatch = host.scope.launch {
            combine(use.shelves.observeOpen(), use.shelves.observeHidden(), ::Pair).collect { (open, hidden) ->
                openShelves = open
                hiddenIds = hidden
                host.sheet?.takeIf { it.loaded }?.let { showTabs(it) }
            }
        }
    }

    /** Closes the sheet; a delete still waiting for its Undo becomes final. */
    fun close() {
        if (host.sheet == null) return
        finishPendingDelete()
        working?.cancel()
        working = null
        shelfWatch?.cancel()
        shareForm.close()
        browsers.values.forEach { it.stop() }
        host.sheet = null
    }

    fun onAction(action: StickerSheetAction) {
        when (action) {
            is StickerSheetAction.SelectTab -> selectTab(action.tabId)
            is StickerSheetAction.TileShown -> loadPicture(action.tile)
            is StickerSheetAction.Pick -> pick(action.tile)
            StickerSheetAction.Import -> pickFile(toShare = false)
            is StickerSheetAction.FilePicked -> filePicked(action.origin)
            StickerSheetAction.PickerUnavailable -> showToast(StickerSheetToast.Unreadable)
            is StickerSheetAction.Delete -> delete(action.tile)
            StickerSheetAction.UndoDelete -> undoDelete()
            is StickerSheetAction.Search -> browser()?.search(action.query)
            StickerSheetAction.MoreShown -> browser()?.more()
            StickerSheetAction.Retry -> browser()?.retry()
            is StickerSheetAction.Hide -> hide(action.tileKey, action.hide)
            is StickerSheetAction.Report -> report(action.tile, action.reason)
            StickerSheetAction.ShareFromFiles -> pickFile(toShare = true)
            is StickerSheetAction.OpenShare -> {
                finishPendingDelete()
                shareForm.open(action.tile)
            }
            StickerSheetAction.CloseShare -> shareForm.close()
            is StickerSheetAction.ShareAgreed -> shareForm.agree(action.agreed)
            is StickerSheetAction.SendShare -> shareForm.send(action.name, action.language)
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
        toastTimeout?.cancel()
        toastTimeout = host.scope.launch {
            delay(UNDO_WINDOW_MS)
            if (host.sheet?.toast == toast) host.sheet = host.sheet?.copy(toast = null)
        }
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
        val first = lastTabId ?: if (mine.isNotEmpty() || packs.isEmpty()) MY_STICKERS_TAB else packs.first().id
        host.sheet?.let { showTabs(it.copy(selectedTabId = first, loaded = true)) }
    }

    private fun showTabs(sheet: StickerSheetUi) {
        val shelves = openShelves.map { StickerTabUi(it.code, null, it) }
        val tabs = (listOf(StickerTabUi(MY_STICKERS_TAB, null)) + shelves + packs.map { StickerTabUi(it.id, it.title) }).toImmutableList()
        val selected = sheet.selectedTabId.takeIf { id -> tabs.any { it.id == id } } ?: MY_STICKERS_TAB
        show(sheet.copy(tabs = tabs, selectedTabId = selected, canShare = StickerShelfKind.COMMUNITY in openShelves))
    }

    // The sheet with the tiles, the credit line and the search of its selected tab.
    private fun show(sheet: StickerSheetUi) {
        val pack = packs.firstOrNull { it.id == sheet.selectedTabId }
        val browser = sheet.tabs.firstOrNull { it.id == sheet.selectedTabId }?.shelf?.let(::browserOf)
        browser?.start()
        val tiles = when {
            pack != null -> pack.stickers.map { tileOf("${pack.id}/${it.id}", it.animated) }
            browser != null -> browser.found.filterNot { it.id in hiddenIds }.map { tileOf(browser.keyOf(it), it.animated).copy(title = it.title) }
            else -> mine.map { StickerTileUi(it.path, it.path, it.animated) }
        }
        host.sheet = sheet.copy(tiles = tiles.toImmutableList(), credit = pack?.credit, shelf = browser?.ui)
    }

    private fun tileOf(key: String, animated: Boolean) = StickerTileUi(key, files[key], animated, plays = animated)

    private fun browserOf(kind: StickerShelfKind) = browsers.getOrPut(kind) {
        StickerShelfBrowser(host.scope, use.shelves, kind) { host.sheet?.takeIf { it.selectedTabId == kind.code }?.let(::show) }
    }

    // The browser of the selected tab, or null when that isn't an online one.
    private fun browser(): StickerShelfBrowser? = host.sheet?.shelf?.let { browserOf(it.kind) }

    // A tile came into view: its picture is put on the phone (spec → Catalog tiles and the phone). One that can't be had stays a plain tile, and a tap on it says why.
    private fun loadPicture(tile: StickerTileUi) {
        if (tile.path != null || tile.key in files) return
        val online = browser()?.stickerOf(tile.key)
        if (!fetching.add(tile.key)) return
        host.scope.launch {
            val file = try {
                if (online != null) use.shelves.preview(online) else use.catalogFile(tile.key.substringBefore('/'), tile.key.substringAfter('/'))
            } finally {
                fetching -= tile.key
            }
            if (file !is CatalogStickerFile.Ready) return@launch
            files[tile.key] = file.path
            val sheet = host.sheet ?: return@launch
            host.sheet = sheet.copy(tiles = sheet.tiles.map { if (it.key == tile.key) it.copy(path = file.path) else it }.toImmutableList())
        }
    }

    private fun pick(tile: StickerTileUi) {
        val sheet = host.sheet ?: return
        if (sheet.placingKey != null) return
        host.sheet = sheet.copy(placingKey = tile.key, toast = null)
        working = host.scope.launch {
            when {
                sheet.isMine -> placeMine(tile)
                sheet.shelf != null -> placeFromShelf(tile)
                else -> placeFromPack(tile)
            }
        }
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
        landOrSay(use.placeCatalog(projectId, packId, tile.key.substringAfter('/')), source = "pack", packId)
    }

    private suspend fun placeFromShelf(tile: StickerTileUi) {
        val shelf = browser() ?: return
        val sticker = shelf.stickerOf(tile.key) ?: return showToast(StickerSheetToast.AddFailed)
        val query = shelf.ui.query
        val placed = use.shelves.place(projectId, shelf.kind, sticker)
        if (placed is CatalogStickerPlacement.Placed) host.scope.launch { use.shelves.used(shelf.kind, sticker, query) }
        landOrSay(placed, source = shelf.kind.code)
    }

    private fun landOrSay(placed: CatalogStickerPlacement, source: String, packId: String? = null) = when (placed) {
        is CatalogStickerPlacement.Placed -> land(placed.media, source, packId)
        CatalogStickerPlacement.Offline -> showToast(StickerSheetToast.Offline)
        CatalogStickerPlacement.Failed -> showToast(StickerSheetToast.AddFailed)
    }

    private fun hide(tileKey: String, hide: Boolean) {
        host.scope.launch {
            use.shelves.hide(tileKey.substringAfter('/'), hide)
            if (hide) showToast(StickerSheetToast.Hidden(tileKey)) else host.sheet = host.sheet?.copy(toast = null)
        }
    }

    private fun report(tile: StickerTileUi, reason: SoundReportReason) {
        val shelf = browser() ?: return
        val sticker = shelf.stickerOf(tile.key) ?: return
        host.scope.launch {
            when (val outcome = use.shelves.report(shelf.kind, sticker, reason)) {
                is Outcome.Success -> {
                    // KLIPY's rules: its results stay as it gave them.
                    val byService = shelf.kind == StickerShelfKind.GIFS
                    if (!byService) shelf.remove(sticker)
                    showToast(StickerSheetToast.Reported(byService))
                }
                is Outcome.Failure -> showToast(if (outcome.error is AppError.Offline) StickerSheetToast.ReportOffline else StickerSheetToast.ReportFailed)
            }
        }
    }

    private fun pickFile(toShare: Boolean) {
        if (host.sheet?.importState != StickerImportState.IDLE) return
        isPickingToShare = toShare
        host.openFilePicker()
    }

    // The system picker ended: nothing picked leaves the sheet as it was; a file is read, kept in My stickers and landed at once (spec → Add from your files), or opened in
    // the share form.
    private fun filePicked(origin: MediaOrigin?) {
        if (origin == null || host.sheet == null) return
        val toShare = isPickingToShare
        working = host.scope.launch { importFile(origin, toShare) }
    }

    private suspend fun importFile(origin: MediaOrigin, toShare: Boolean) {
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
            is StickerImport.Added -> if (toShare) shareImported(result.storePath) else when (val placed = use.place(projectId, result.storePath)) {
                is StickerPlacement.Placed -> land(placed.media, source = "file")
                StickerPlacement.Missing, StickerPlacement.NoSpace -> showToast(StickerSheetToast.AddFailed)
            }
        }
    }

    private suspend fun shareImported(path: String) {
        mine = use.listMine()
        val added = mine.firstOrNull { it.path == path } ?: return showToast(StickerSheetToast.AddFailed)
        shareForm.open(StickerTileUi(path, path, added.animated))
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
