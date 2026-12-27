package app.memix.core.domain.sticker

import app.memix.core.domain.Analytics
import app.memix.core.domain.community.ShareStickerUseCase
import app.memix.core.domain.sound.ReportStickerUseCase

/** The sticker use cases of the Stickers sheet both editors share (P4-12a, P4-12b), handed over together so their constructors stay readable. */
class StickerSheetUseCases(
    val listMine: ListMyStickersUseCase,
    val listPacks: ListCatalogStickerPacksUseCase,
    val catalogFile: CatalogStickerFileUseCase,
    val place: PlaceStickerUseCase,
    val placeCatalog: PlaceCatalogStickerUseCase,
    val importFile: ImportStickerFileUseCase,
    val shelves: BrowseStickerShelvesUseCase,
    val share: ShareStickerUseCase,
    val report: ReportStickerUseCase,
    val delete: DeleteStickerUseCase,
    val analytics: Analytics,
)
