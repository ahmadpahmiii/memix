package app.memix.feature.stickers

import app.memix.core.domain.sticker.BrowseStickerShelvesUseCase
import app.memix.core.domain.sticker.ShelfPage
import app.memix.core.domain.sticker.ShelfSticker
import app.memix.core.domain.sticker.StickerShelfKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One online tab: what is typed, what was found and the next page. [onChange] runs after every change. What was found stays while a new search runs. */
internal class StickerShelfBrowser(private val scope: CoroutineScope, private val shelves: BrowseStickerShelvesUseCase, val kind: StickerShelfKind, private val onChange: () -> Unit) {
    var ui = StickerShelfUi(kind)
        private set
    var found: List<ShelfSticker> = emptyList()
        private set
    private var nextPage = 0
    private var hasMore = true
    private var job: Job? = null

    fun keyOf(sticker: ShelfSticker) = "${kind.code}/${sticker.id}"

    fun stickerOf(key: String): ShelfSticker? = found.firstOrNull { keyOf(it) == key }

    /** The tab is shown: gets the first page, once. */
    fun start() {
        if (nextPage > 0 || job != null) return
        ui = ui.copy(status = StickerShelfStatus.LOADING)
        load(page = 0)
    }

    fun search(query: String) {
        if (query == ui.query) return
        ui = ui.copy(query = query, status = StickerShelfStatus.LOADING)
        load(page = 0, afterMs = TYPING_PAUSE_MS)
        onChange()
    }

    /** The end of the list is near. A page that doesn't come is asked for again the next time. */
    fun more() {
        if (ui.status == StickerShelfStatus.READY && hasMore && job?.isActive != true) load(nextPage)
    }

    fun retry() {
        ui = ui.copy(status = StickerShelfStatus.LOADING)
        load(page = 0)
        onChange()
    }

    /** Reported: gone from this phone's list. */
    fun remove(sticker: ShelfSticker) {
        found = found.filterNot { it.id == sticker.id }
        onChange()
    }

    /** The sheet closed: nothing is fetched for it any more; a tab whose first page never came starts anew. */
    fun stop() {
        job?.cancel()
        if (nextPage == 0) job = null
    }

    private fun load(page: Int, afterMs: Long = 0) {
        job?.cancel()
        job = scope.launch {
            delay(afterMs)
            when (val result = shelves.page(kind, ui.query, page)) {
                is ShelfPage.Loaded -> {
                    // A sticker added meanwhile shifts the pages, and the same one can come twice.
                    found = if (page == 0) result.stickers else (found + result.stickers).distinctBy { it.id }
                    nextPage = page + 1
                    hasMore = result.hasMore
                    ui = ui.copy(status = StickerShelfStatus.READY)
                }
                ShelfPage.Offline -> if (page == 0) ui = ui.copy(status = StickerShelfStatus.OFFLINE)
                ShelfPage.Failed -> if (page == 0) ui = ui.copy(status = StickerShelfStatus.FAILED)
            }
            onChange()
        }
    }

    private companion object {
        const val TYPING_PAUSE_MS = 350L
    }
}
