package app.memix.core.domain.sticker

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Outcome
import app.memix.core.domain.community.HiddenItems
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.sound.SoundReports
import app.memix.core.model.project.MediaOrigin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

/** A list of stickers on the internet, one tab of the Stickers sheet; [code] is `add_sticker.value`. */
enum class StickerShelfKind(val code: String) {
    /** The moving stickers of the GIF service KLIPY (L-34). */
    GIFS("gifs"),

    /** What users shared and the owner approved (L-33). */
    COMMUNITY("community"),
}

/** One sticker of a shelf, still on the internet: [previewUrl] is the small file for a tile, [fileUrl] the one that goes into a project. */
data class ShelfSticker(val id: String, val title: String, val animated: Boolean, val previewUrl: String, val fileUrl: String)

sealed interface ShelfPage {
    data class Loaded(val stickers: List<ShelfSticker>, val hasMore: Boolean) : ShelfPage

    data object Offline : ShelfPage

    data object Failed : ShelfPage
}

/** One searchable shelf. Implemented in :core:data. */
interface StickerShelf {
    val kind: StickerShelfKind

    /** Whether the owner switched the shelf on: what the phone remembers first, then the server's answer. */
    fun observeOpen(): Flow<Boolean>

    /** The stickers that match [query], best first; an empty one lists what is there. [page] counts from 0. */
    suspend fun page(query: String, page: Int): ShelfPage

    /** Tells whoever runs the shelf what is wrong with [sticker]. */
    suspend fun report(sticker: ShelfSticker, reason: SoundReportReason): Outcome<Unit>

    /** [sticker], found with [query], landed in a meme: some shelves count that. Best effort, it never fails. */
    suspend fun used(sticker: ShelfSticker, query: String) = Unit
}

/** The files of shelf stickers, kept on the phone only while the app runs. Implemented in :core:data. */
interface StickerDownloads {
    suspend fun fileOf(url: String): CatalogStickerFile
}

/** The shelves of the Stickers sheet, in the order of their tabs. */
class BrowseStickerShelvesUseCase(
    private val shelves: List<StickerShelf>,
    private val downloads: StickerDownloads,
    private val place: PlaceStickerUseCase,
    private val reports: SoundReports,
    private val hidden: HiddenItems,
    private val analytics: Analytics,
) {
    /** The shelves that are switched on. */
    fun observeOpen(): Flow<List<StickerShelfKind>> =
        if (shelves.isEmpty()) flowOf(emptyList()) else combine(shelves.map { it.observeOpen() }) { open -> shelves.filterIndexed { index, _ -> open[index] }.map { it.kind } }

    /** One page, without what this phone has reported. */
    suspend fun page(kind: StickerShelfKind, query: String, page: Int): ShelfPage {
        val found = shelfOf(kind).page(query.trim(), page)
        if (found !is ShelfPage.Loaded || kind != StickerShelfKind.COMMUNITY) return found
        val reported = reports.observeReportedIds().first()
        return found.copy(stickers = found.stickers.filterNot { it.id in reported })
    }

    /** The stickers this phone hides (L-71). Not taken out of [page], so Undo has the sticker back in its place. */
    fun observeHidden(): Flow<Set<String>> = hidden.observe()

    suspend fun hide(stickerId: String, hide: Boolean) = hidden.set(stickerId, hide)

    /** The small moving picture for the sticker's tile. */
    suspend fun preview(sticker: ShelfSticker): CatalogStickerFile = downloads.fileOf(sticker.previewUrl)

    /** Lands a shelf sticker: its file is fetched and copied into the project. */
    suspend fun place(projectId: String, kind: StickerShelfKind, sticker: ShelfSticker): CatalogStickerPlacement =
        place.placeFile(projectId, downloads.fileOf(sticker.fileUrl), MediaOrigin.CatalogItem("${kind.code}-sticker/${sticker.id}"))

    suspend fun used(kind: StickerShelfKind, sticker: ShelfSticker, query: String) = shelfOf(kind).used(sticker, query.trim())

    suspend fun report(kind: StickerShelfKind, sticker: ShelfSticker, reason: SoundReportReason): Outcome<Unit> {
        val outcome = shelfOf(kind).report(sticker, reason)
        if (outcome is Outcome.Success) analytics.log(AnalyticsEvent.StickerReported(kind, sticker.id, reason))
        return outcome
    }

    private fun shelfOf(kind: StickerShelfKind) = shelves.first { it.kind == kind }
}
