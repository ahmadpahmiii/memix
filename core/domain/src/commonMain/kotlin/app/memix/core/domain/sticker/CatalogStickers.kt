package app.memix.core.domain.sticker

import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef

/** A pack of stickers that comes with the app (L-29), one tab of the Stickers sheet; [credit] is a name when the license needs one (CC BY). */
data class CatalogStickerPack(val id: String, val title: LocalizedText, val credit: String?, val stickers: List<CatalogSticker>)

/** One sticker of a [CatalogStickerPack]; [animated] drives the tile's movement and the spoken name. */
data class CatalogSticker(val id: String, val animated: Boolean)

/** Where a pack sticker's file is on the phone, or why it isn't. */
sealed interface CatalogStickerFile {
    /** Ready at [path], relative to the files directory. */
    data class Ready(val path: String) : CatalogStickerFile

    /** Not on the phone, and the phone is offline. */
    data object Offline : CatalogStickerFile

    /** It can't be had: a failed download, or a full phone. */
    data object Failed : CatalogStickerFile
}

/** The sticker packs of the Stickers sheet. Features reach it through [ListCatalogStickerPacksUseCase], [CatalogStickerFileUseCase] and [PlaceCatalogStickerUseCase] only. */
interface CatalogStickerSource {
    /** The packs in the order of their tabs. */
    suspend fun packs(): List<CatalogStickerPack>

    /** The file of [stickerId], put on the phone when it isn't there yet (small; the caller waits). */
    suspend fun fileOf(packId: String, stickerId: String): CatalogStickerFile
}

/** The packs for the Stickers sheet's tabs. */
class ListCatalogStickerPacksUseCase(private val source: CatalogStickerSource) {
    suspend operator fun invoke(): List<CatalogStickerPack> = source.packs()
}

/** The picture of a pack sticker for its tile. */
class CatalogStickerFileUseCase(private val source: CatalogStickerSource) {
    suspend operator fun invoke(packId: String, stickerId: String): CatalogStickerFile = source.fileOf(packId, stickerId)
}

/** Lands a pack sticker: its file is copied into the project like a My stickers file (spec → Landing a sticker). */
class PlaceCatalogStickerUseCase(private val source: CatalogStickerSource, private val place: PlaceStickerUseCase) {
    suspend operator fun invoke(projectId: String, packId: String, stickerId: String): CatalogStickerPlacement =
        place.placeFile(projectId, source.fileOf(packId, stickerId), MediaOrigin.CatalogItem("pack-sticker/$packId/$stickerId"))
}

/** Copies a sticker's [file] into the project, or says why there is none. */
internal suspend fun PlaceStickerUseCase.placeFile(projectId: String, file: CatalogStickerFile, origin: MediaOrigin): CatalogStickerPlacement = when (file) {
    CatalogStickerFile.Offline -> CatalogStickerPlacement.Offline
    CatalogStickerFile.Failed -> CatalogStickerPlacement.Failed
    is CatalogStickerFile.Ready -> when (val placed = place(projectId, file.path, origin)) {
        is StickerPlacement.Placed -> CatalogStickerPlacement.Placed(placed.media)
        StickerPlacement.Missing, StickerPlacement.NoSpace -> CatalogStickerPlacement.Failed
    }
}

/** How landing a pack sticker ended. */
sealed interface CatalogStickerPlacement {
    data class Placed(val media: MediaRef) : CatalogStickerPlacement

    data object Offline : CatalogStickerPlacement

    data object Failed : CatalogStickerPlacement
}
