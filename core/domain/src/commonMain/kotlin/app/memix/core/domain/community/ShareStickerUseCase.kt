package app.memix.core.domain.community

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.sticker.StickerFileFacts
import app.memix.core.domain.sticker.StickerFormat
import app.memix.core.domain.stickerpack.StickerEncoding
import app.memix.core.domain.stickerpack.StickerPackEncoder

/** The version of the sharing statement the person agrees to (docs/ux/specs/L-29-stickers-that-move.md, L-33). New words, new number, here and on the server. */
const val STICKER_TERMS_VERSION = 1

/** The biggest file the server takes (supabase/functions/submit-sticker). */
const val MAX_COMMUNITY_STICKER_BYTES = 3_000_000

/** One sticker on its way to the owner's inbox: only its pictures. It holds nothing about the person or the phone. */
class StickerToShare(val bytes: ByteArray, val format: StickerFormat)

sealed interface MadeSticker {
    class Made(val sticker: StickerToShare) : MadeSticker

    data object TooBig : MadeSticker

    data object Failed : MadeSticker
}

/** Where people send stickers for others. Implemented in :core:data. Nothing is queued: one that can't be sent is sent again by the person. */
interface CommunityStickers {
    suspend fun send(sticker: StickerToShare, title: String, language: String): CommunityShareResult
}

/** Offers one of the user's own stickers to everyone (L-33). The owner looks at it before anyone else can see it. */
class ShareStickerUseCase(private val files: MediaFiles, private val encoder: StickerPackEncoder, private val community: CommunityStickers, private val analytics: Analytics) {
    /** The My stickers file at [path] as it would be sent: a still one is drawn anew (512 px), a moving one loses everything but its pictures. */
    suspend fun make(path: String): MadeSticker {
        val bytes = files.read(path) ?: return MadeSticker.Failed
        val facts = StickerFileFacts.read(bytes) ?: return MadeSticker.Failed
        if (!facts.isAnimated) {
            val still = encoder.encodeSticker(path) as? StickerEncoding.Encoded ?: return MadeSticker.Failed
            return MadeSticker.Made(StickerToShare(still.webp, StickerFormat.WEBP))
        }
        val pictures = StickerFileFacts.picturesOnly(bytes) ?: return MadeSticker.Failed
        return if (pictures.size > MAX_COMMUNITY_STICKER_BYTES) MadeSticker.TooBig else MadeSticker.Made(StickerToShare(pictures, facts.format))
    }

    suspend operator fun invoke(sticker: StickerToShare, title: String, language: String): CommunityShareResult {
        val result = community.send(sticker, limitCommunityTitle(title.trim()).trim(), language)
        if (result == CommunityShareResult.SENT) analytics.log(AnalyticsEvent.StickerSubmitted(sticker.format.code))
        return result
    }
}
