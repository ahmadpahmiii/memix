package app.memix.feature.videoeditor.stickers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneImageUse
import app.memix.core.ui.stickers.StickerSheet
import app.memix.core.ui.stickers.StickerSheetActions
import app.memix.core.ui.stickers.StickerSheetUi
import app.memix.feature.videoeditor.VideoEditorIntent

/** The Stickers sheet over the editor (spec P4-12): the shared sheet of `:core:ui`, with its taps turned into the editor's intents and its tiles drawn by the scene's decoder. */
@Composable
internal fun StickersSheetHost(sheet: StickerSheetUi?, imageSource: SceneImageSource, onIntent: (VideoEditorIntent) -> Unit) {
    val actions = remember(onIntent) {
        StickerSheetActions(
            onSelectTab = { onIntent(VideoEditorIntent.StickerTabSelected(it)) },
            onPick = { onIntent(VideoEditorIntent.StickerTilePicked(it)) },
            onImport = { onIntent(VideoEditorIntent.StickerImportTapped) },
            onDelete = { onIntent(VideoEditorIntent.StickerTileDeleted(it)) },
            onUndoDelete = { onIntent(VideoEditorIntent.StickerDeleteUndone) },
            onRetry = { onIntent(VideoEditorIntent.StickerPackRetry) },
            onDismiss = { onIntent(VideoEditorIntent.CloseStickers) },
        )
    }
    val thumbnail: suspend (String) -> ImageBitmap? = remember(imageSource) { { path -> imageSource.decode(path, TILE_PICTURE_PX, SceneImageUse.SCREEN)?.image } }
    StickerSheet(sheet, actions, thumbnail)
}

/** A tile's first frame is read at about this long side, a little over the tile on a dense screen (spec P4-12 → Requests 3: about 128 px). */
private const val TILE_PICTURE_PX = 128
