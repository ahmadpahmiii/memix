package app.memix.core.ui.stickers

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The id of the My stickers tab; a pack's tab is the pack's own id. */
const val MY_STICKERS_TAB = "mine"

/** One tab of the Stickers sheet: My stickers first (a null [title], which the sheet words itself), then a catalog pack ([title] is the catalog's, in the app's language). */
@Immutable
data class StickerTabUi(val id: String, val title: String?)

/**
 * One tile of the grid. [key] is stable (a store path, or pack id and sticker id) and names the tile in the callbacks; [path] is the file to draw, or null while a
 * catalog sticker isn't on the phone (a plain tile, spec P4-12 → States). [animated] puts the play chip on the tile and "Animated" in its spoken name.
 */
@Immutable
data class StickerTileUi(val key: String, val path: String?, val animated: Boolean)

/** What the import row says while a file is read (spec P4-12 → Add from your files → Wait). */
enum class StickerImportState {
    IDLE,

    /** Pressed look only. */
    WORKING,

    /** Pressed look and the line "Adding…", for a file over 5 MB. */
    WORKING_LONG,
}

/** The one toast the sheet shows at a time. */
@Immutable
sealed interface StickerSheetToast {
    /** A sticker left My stickers; Undo brings it back until [serial] is replaced or the sheet closes. */
    data class Deleted(val serial: Int) : StickerSheetToast

    data object Offline : StickerSheetToast

    data object AddFailed : StickerSheetToast

    data object Unsupported : StickerSheetToast

    data object TooBig : StickerSheetToast

    data object TooLong : StickerSheetToast

    data object Unreadable : StickerSheetToast

    /** A file in the grid that can't be read: "touch and hold to delete it". */
    data object FileMissing : StickerSheetToast
}

/**
 * What the Stickers sheet shows (spec docs/ux/specs/P4-12-stickers-in-video.md → The Stickers sheet). The tab row is shown only when [tabs] has more than one entry.
 * [loaded] false is the moment before the lists arrive (nothing is drawn, no spinner); [packLoading] shows six plain squares; [packFailed] the message with Try again.
 */
@Immutable
data class StickerSheetUi(
    val tabs: ImmutableList<StickerTabUi> = persistentListOf(),
    val selectedTabId: String = MY_STICKERS_TAB,
    val tiles: ImmutableList<StickerTileUi> = persistentListOf(),
    val loaded: Boolean = false,
    /** A pack's credit line ("By <name>"), or null. */
    val credit: String? = null,
    val packLoading: Boolean = false,
    val packFailed: Boolean = false,
    /** The tile being landed (pressed look until it is on the video). */
    val placingKey: String? = null,
    val importState: StickerImportState = StickerImportState.IDLE,
    val toast: StickerSheetToast? = null,
) {
    val isMine: Boolean get() = selectedTabId == MY_STICKERS_TAB
}

/** What a tap in the sheet asks for; the editor answers each. */
@Immutable
class StickerSheetActions(
    val onSelectTab: (tabId: String) -> Unit,
    val onPick: (StickerTileUi) -> Unit,
    val onImport: () -> Unit,
    val onDelete: (StickerTileUi) -> Unit,
    val onUndoDelete: () -> Unit,
    val onRetry: () -> Unit,
    val onDismiss: () -> Unit,
)
