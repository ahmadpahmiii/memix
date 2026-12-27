package app.memix.feature.videoeditor

import app.memix.core.domain.project.addStickerItem
import app.memix.core.domain.project.replaceStickerItem
import app.memix.core.domain.project.stickerItem
import app.memix.core.domain.sticker.StickerSheetUseCases
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.ProjectType
import app.memix.feature.stickers.StickerSheetAction
import app.memix.feature.stickers.StickerSheetController
import app.memix.feature.stickers.StickerSheetHost
import app.memix.feature.stickers.StickerSheetUi
import kotlinx.collections.immutable.persistentSetOf

/** The shared Stickers sheet in the video editor (spec docs/ux/specs/P4-12-stickers-in-video.md): a sticker lands at the playhead, or replaces the selected one. */
internal class StickerSheetControl(private val host: EditorHost, projectId: String, use: StickerSheetUseCases) : StickerSheetHost {
    override val scope = host.scope
    override val editor = ProjectType.VIDEO
    override var sheet: StickerSheetUi?
        get() = host.uiState.stickerSheet
        set(value) = host.updateUiState { it.copy(stickerSheet = value) }

    private val controller = StickerSheetController(this, projectId, use)

    // Set when the sheet was opened by Replace: a tile then replaces this sticker instead of adding one.
    private var replacingItemId: String? = null

    /** The Stickers tool (add) or Replace on a sticker's bar ([replacing] is that sticker): pauses and opens the sheet. */
    fun open(replacing: String?) {
        if (sheet != null || host.currentProject() == null) return
        host.preview?.pause()
        replacingItemId = replacing
        controller.open()
    }

    fun onAction(action: StickerSheetAction) = controller.onAction(action)

    override fun openFilePicker() = host.updateUiState { it.copy(stickerPickRequest = it.stickerPickRequest + 1) }

    override fun dismissed() = host.returnFocusTo(FocusTarget.STICKERS_TOOL)

    // One undo step "Add sticker" (or "Replace sticker"): the sheet closes first, so a refusal's toast (a fifth moving sticker) shows on the stage (spec → Fifth animated).
    override fun land(media: MediaRef, source: String, packId: String?) {
        val replacing = replacingItemId
        val atUs = host.currentPositionUs()
        val itemId = replacing ?: host.newId()
        val newTrackId = host.newId()
        controller.close()
        val landed = if (replacing != null) {
            host.commit(VideoEdit.REPLACE_STICKER) { it.replaceStickerItem(replacing, media) }
        } else {
            host.commit(VideoEdit.ADD_STICKER, value = source, packId = packId) { it.addStickerItem(media, atUs, itemId, newTrackId) }
        }
        if (!landed) return host.returnFocusTo(FocusTarget.STICKERS_TOOL)
        val item = host.currentProject()?.stickerItem(itemId) ?: return
        val landing = host.newLanding(persistentSetOf(itemId))
        host.updateUiState { it.withSelection(itemId, host.currentProject()).copy(landed = landing) }
        host.showToast(ToastMessage.StickerAdded(item.startUs), spokenOnly = true)
        host.returnFocusTo(FocusTarget.SELECTED_STICKER)
    }
}
