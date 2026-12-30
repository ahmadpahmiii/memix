package app.memix.feature.stickers

import androidx.compose.runtime.Immutable
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.sticker.StickerShelfKind
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.MediaOrigin
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The id of the My stickers tab; a pack's tab is the pack's own id. */
const val MY_STICKERS_TAB = "mine"

/** One tab of the Stickers sheet: My stickers first, then the online shelves (its [shelf]), then the packs. Only a pack has a [title]; the sheet words the others itself. */
@Immutable
data class StickerTabUi(val id: String, val title: LocalizedText?, val shelf: StickerShelfKind? = null)

/**
 * One tile of the grid. [key] is stable (a store path, or pack id and sticker id) and names the tile in the callbacks; [path] is the file to draw, or null while a pack
 * sticker isn't on the phone (a plain tile, spec P4-12 → States). [animated] puts "Animated" in its spoken name; with [plays] it moves on the tile, else it wears the play chip.
 * [title] is the name an online sticker has.
 */
@Immutable
data class StickerTileUi(val key: String, val path: String?, val animated: Boolean, val plays: Boolean = false, val title: String? = null)

/** What an online tab is doing. The tiles found before stay while it searches again. */
enum class StickerShelfStatus { LOADING, READY, OFFLINE, FAILED }

/** The search of an online tab (L-33, L-34). */
@Immutable
data class StickerShelfUi(val kind: StickerShelfKind, val query: String = "", val status: StickerShelfStatus = StickerShelfStatus.LOADING)

/** Why Send in the share form did nothing, or what went wrong while sending. */
enum class StickerShareMessage { NEEDS_NAME, NEEDS_CONSENT, OFFLINE, LIMIT, FAILED }

/** How far the file is that would be sent. */
enum class StickerShareStatus { MAKING, READY, TOO_BIG, UNREADABLE }

/** The share form that takes the sheet's place (L-33): [tile] is one of My stickers. [messageCount] tells a message shown again from the same one still there. */
@Immutable
data class StickerShareUi(
    val tile: StickerTileUi,
    val status: StickerShareStatus = StickerShareStatus.MAKING,
    val agreed: Boolean = false,
    val sending: Boolean = false,
    val message: StickerShareMessage? = null,
    val messageCount: Int = 0,
)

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

    /** A community sticker left this phone's lists (L-71); Undo brings it back. */
    data class Hidden(val tileKey: String) : StickerSheetToast

    /** A sticker went to the owner's inbox (L-33). */
    data object Shared : StickerSheetToast

    /** [byService]: KLIPY looks at it, not the owner (L-34). */
    data class Reported(val byService: Boolean) : StickerSheetToast

    data object ReportOffline : StickerSheetToast

    data object ReportFailed : StickerSheetToast
}

/**
 * What the Stickers sheet shows (spec docs/ux/specs/P4-12-stickers-in-video.md → The Stickers sheet). The tab row is shown only when [tabs] has more than one entry.
 * [loaded] false is the moment before the lists arrive (nothing is drawn, no spinner).
 */
@Immutable
data class StickerSheetUi(
    val tabs: ImmutableList<StickerTabUi> = persistentListOf(),
    val selectedTabId: String = MY_STICKERS_TAB,
    val tiles: ImmutableList<StickerTileUi> = persistentListOf(),
    val loaded: Boolean = false,
    /** A pack's credit line ("By <name>"), or null. */
    val credit: String? = null,
    /** The tile being landed (pressed look until it is on the video). */
    val placingKey: String? = null,
    val importState: StickerImportState = StickerImportState.IDLE,
    val toast: StickerSheetToast? = null,
    /** The search of the selected tab when it is an online one. */
    val shelf: StickerShelfUi? = null,
    /** The owner takes stickers from users now: My stickers and the Community tab offer it. */
    val canShare: Boolean = false,
    /** The share form, in place of everything else in the sheet. */
    val share: StickerShareUi? = null,
) {
    val isMine: Boolean get() = selectedTabId == MY_STICKERS_TAB
}

/** What the user does in the sheet; [StickerSheetController] answers each. */
@Immutable
sealed interface StickerSheetAction {
    data class SelectTab(val tabId: String) : StickerSheetAction

    /** A tile whose picture isn't on the phone yet came into view. */
    data class TileShown(val tile: StickerTileUi) : StickerSheetAction

    /** A tap on a tile: lands it in the project (or replaces the selected sticker with it). */
    data class Pick(val tile: StickerTileUi) : StickerSheetAction

    /** The Add from your files row. */
    data object Import : StickerSheetAction

    /** The system picker ended: the picked file, or null when nothing was picked. */
    data class FilePicked(val origin: MediaOrigin?) : StickerSheetAction

    /** The system picker couldn't open (no app to pick files). */
    data object PickerUnavailable : StickerSheetAction

    /** Delete from My stickers' long-press menu: the tile leaves at once; Undo brings it back for a few seconds. */
    data class Delete(val tile: StickerTileUi) : StickerSheetAction

    data object UndoDelete : StickerSheetAction

    /** Typed in the search field of an online tab. */
    data class Search(val query: String) : StickerSheetAction

    /** The end of an online tab's list is near. */
    data object MoreShown : StickerSheetAction

    /** Try again in an online tab. */
    data object Retry : StickerSheetAction

    /** "Hide this sticker" in the long-press menu of a community sticker, or with [hide] false its Undo (L-71). */
    data class Hide(val tileKey: String, val hide: Boolean) : StickerSheetAction

    /** A reason picked in the long-press menu of an online sticker. */
    data class Report(val tile: StickerTileUi, val reason: SoundReportReason) : StickerSheetAction

    /** "Share yours" in the Community tab: picks a file, keeps it in My stickers and opens the share form with it. */
    data object ShareFromFiles : StickerSheetAction

    /** "Share with everyone" in the long-press menu of one of My stickers. */
    data class OpenShare(val tile: StickerTileUi) : StickerSheetAction

    /** The form's back arrow, system back or Escape. */
    data object CloseShare : StickerSheetAction

    data class ShareAgreed(val agreed: Boolean) : StickerSheetAction

    /** Send, with the name as typed and the app's language. */
    data class SendShare(val name: String, val language: String) : StickerSheetAction

    /** Close, scrim, drag down, system back or Escape: nothing changes. */
    data object Dismiss : StickerSheetAction
}
