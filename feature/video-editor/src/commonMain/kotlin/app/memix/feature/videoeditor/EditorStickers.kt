package app.memix.feature.videoeditor

import app.memix.core.domain.Analytics
import app.memix.core.domain.sticker.DeleteStickerUseCase
import app.memix.core.domain.sticker.ImportStickerFileUseCase
import app.memix.core.domain.sticker.ListCatalogStickerPacksUseCase
import app.memix.core.domain.sticker.ListMyStickersUseCase
import app.memix.core.domain.sticker.PlaceCatalogStickerUseCase
import app.memix.core.domain.sticker.PlaceStickerUseCase

/** The sticker use cases the video editor needs (P4-12a), handed over together so its constructor stays readable. */
class EditorStickers(
    val listMine: ListMyStickersUseCase,
    val listPacks: ListCatalogStickerPacksUseCase,
    val place: PlaceStickerUseCase,
    val placeCatalog: PlaceCatalogStickerUseCase,
    val importFile: ImportStickerFileUseCase,
    val delete: DeleteStickerUseCase,
    val analytics: Analytics,
)
