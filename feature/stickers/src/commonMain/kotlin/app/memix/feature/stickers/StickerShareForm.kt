package app.memix.feature.stickers

import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.community.MadeSticker
import app.memix.core.domain.community.ShareStickerUseCase
import app.memix.core.domain.community.StickerToShare
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The share form of the Stickers sheet (L-33): makes the file that would be sent, asks for a name and the sharing statement, and sends it. */
internal class StickerShareForm(private val host: StickerSheetHost, private val share: ShareStickerUseCase) {
    private var sticker: StickerToShare? = null
    private var job: Job? = null

    fun open(tile: StickerTileUi) {
        val path = tile.path ?: return
        host.sheet = host.sheet?.copy(share = StickerShareUi(tile), toast = null)
        job?.cancel()
        job = host.scope.launch {
            val made = share.make(path)
            sticker = (made as? MadeSticker.Made)?.sticker
            update {
                it.copy(
                    status = when (made) {
                        is MadeSticker.Made -> StickerShareStatus.READY
                        MadeSticker.TooBig -> StickerShareStatus.TOO_BIG
                        MadeSticker.Failed -> StickerShareStatus.UNREADABLE
                    },
                )
            }
        }
    }

    /** Back to the tab it was opened from. One on its way is stopped, though it may have arrived. */
    fun close() {
        job?.cancel()
        sticker = null
        host.sheet = host.sheet?.copy(share = null)
    }

    fun agree(agreed: Boolean) = update { it.copy(agreed = agreed, message = it.message.takeIf { message -> message != StickerShareMessage.NEEDS_CONSENT }) }

    fun send(name: String, language: String) {
        val form = host.sheet?.share ?: return
        if (form.sending) return
        if (name.isBlank()) return say(StickerShareMessage.NEEDS_NAME)
        if (!form.agreed) return say(StickerShareMessage.NEEDS_CONSENT)
        update { it.copy(sending = true, message = null) }
        val making = job
        job = host.scope.launch {
            making?.join() // a big file can still be read when everything is filled in
            val file = sticker ?: return@launch update { it.copy(sending = false) }
            when (share(file, name, language)) {
                CommunityShareResult.SENT -> {
                    sticker = null
                    host.sheet = host.sheet?.copy(share = null, toast = StickerSheetToast.Shared)
                }
                CommunityShareResult.OFFLINE -> say(StickerShareMessage.OFFLINE)
                CommunityShareResult.LIMIT -> say(StickerShareMessage.LIMIT)
                // A sticker needs no account (L-76), so the server never asks for one.
                CommunityShareResult.SIGN_IN, CommunityShareResult.FAILED -> say(StickerShareMessage.FAILED)
            }
        }
    }

    private fun say(message: StickerShareMessage) = update { it.copy(sending = false, message = message, messageCount = it.messageCount + 1) }

    private fun update(change: (StickerShareUi) -> StickerShareUi) {
        host.sheet = host.sheet?.let { sheet -> sheet.copy(share = sheet.share?.let(change)) }
    }
}
