package app.memix.core.domain.sticker

import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import kotlin.concurrent.Volatile

/** A catalog pack of stickers (spec docs/ux/specs/P4-12-stickers-in-video.md → A pack tab): [title] is the catalog's, in the app's language; [credit] a name when the license needs one (CC BY). */
data class CatalogStickerPack(val id: String, val title: String, val credit: String?, val stickers: List<CatalogSticker>)

/**
 * One sticker of a [CatalogStickerPack]; [animated] drives the tile's badge and the spoken name. [cachedPath] is where its file is on the phone now (the tile draws from
 * it), or null when it isn't there yet.
 */
data class CatalogSticker(val id: String, val format: StickerFormat, val animated: Boolean, val cachedPath: String? = null)

/** Where a pack sticker's file is on the phone, or why it isn't. */
sealed interface CatalogStickerFile {
    /** Ready at [path], relative to the files directory. */
    data class Ready(val path: String) : CatalogStickerFile

    /** Not on the phone, and the phone is offline. */
    data object Offline : CatalogStickerFile

    /** The download failed. */
    data object Failed : CatalogStickerFile
}

/**
 * The catalog's sticker packs (P4-12a reads them; P4-15 supplies the real ones from the Supabase catalog). Features reach it through [ListCatalogStickerPacksUseCase] and
 * [PlaceCatalogStickerUseCase] only. Until P4-15 the release build binds [NoCatalogStickers], so the sheet has no tab row; the debug build installs two fixture packs.
 */
interface CatalogStickerSource {
    /** The packs in the catalog's order; null when they couldn't be read and none are cached (the pack tab says so and offers Try again). Empty: there are none. */
    suspend fun packs(): List<CatalogStickerPack>?

    /** The file of [sticker], downloaded when it isn't on the phone yet (small; the caller waits). */
    suspend fun fileOf(pack: CatalogStickerPack, sticker: CatalogSticker): CatalogStickerFile

    /** Where a placed sticker says it came from. */
    fun originOf(pack: CatalogStickerPack, sticker: CatalogSticker): MediaOrigin = MediaOrigin.CatalogItem("pack-sticker/${pack.id}/${sticker.id}")
}

/** No catalog packs: the sheet shows My stickers alone. */
object NoCatalogStickers : CatalogStickerSource {
    override suspend fun packs(): List<CatalogStickerPack> = emptyList()

    override suspend fun fileOf(pack: CatalogStickerPack, sticker: CatalogSticker): CatalogStickerFile = CatalogStickerFile.Failed
}

/** The source the app uses: [NoCatalogStickers] until something with packs is installed (the debug fixtures now, the catalog repository with P4-15). */
class CatalogStickerSources : CatalogStickerSource {
    @Volatile
    private var current: CatalogStickerSource = NoCatalogStickers

    fun install(source: CatalogStickerSource) {
        current = source
    }

    override suspend fun packs(): List<CatalogStickerPack>? = current.packs()

    override suspend fun fileOf(pack: CatalogStickerPack, sticker: CatalogSticker): CatalogStickerFile = current.fileOf(pack, sticker)

    override fun originOf(pack: CatalogStickerPack, sticker: CatalogSticker): MediaOrigin = current.originOf(pack, sticker)
}

/** The packs for the Stickers sheet's tabs. */
class ListCatalogStickerPacksUseCase(private val source: CatalogStickerSource) {
    suspend operator fun invoke(): List<CatalogStickerPack>? = source.packs()
}

/** Lands a pack sticker: its file (downloaded if needed) is copied into the project like a My stickers file (spec → Landing a sticker). */
class PlaceCatalogStickerUseCase(private val source: CatalogStickerSource, private val place: PlaceStickerUseCase) {
    suspend operator fun invoke(projectId: String, pack: CatalogStickerPack, sticker: CatalogSticker): CatalogStickerPlacement =
        when (val file = source.fileOf(pack, sticker)) {
            CatalogStickerFile.Offline -> CatalogStickerPlacement.Offline
            CatalogStickerFile.Failed -> CatalogStickerPlacement.Failed
            is CatalogStickerFile.Ready -> when (val placed = place.place(projectId, file.path, source.originOf(pack, sticker))) {
                is StickerPlacement.Placed -> CatalogStickerPlacement.Placed(placed.media)
                StickerPlacement.Missing -> CatalogStickerPlacement.Failed
                StickerPlacement.NoSpace -> CatalogStickerPlacement.NoSpace
            }
        }
}

/** How landing a pack sticker ended. */
sealed interface CatalogStickerPlacement {
    data class Placed(val media: MediaRef) : CatalogStickerPlacement

    data object Offline : CatalogStickerPlacement

    data object Failed : CatalogStickerPlacement

    data object NoSpace : CatalogStickerPlacement
}
