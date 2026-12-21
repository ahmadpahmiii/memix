package app.memix.engine.photo

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The quality rule of WhatsApp's sticker files (spec docs/ux/specs/P2-09-whatsapp-sticker-pack.md -> Rules), shared by both platforms' encoders: the highest quality whose
 * file is within the limit, by bisection (file size grows with quality), so about 6 encodes of a 512 square and none when the best quality already fits. A picture that is
 * over the limit even at [MIN_QUALITY] is reported as too detailed (null), never spoiled further.
 */
internal object StickerQualitySearch {
    // About 40 is where a cut-out starts to show blocks round its edge; under it a sticker is reported instead of spoiled.
    const val MIN_QUALITY = 40

    // Below 100, which is lossless on some encoders (Android's WEBP before API 30).
    const val MAX_QUALITY = 95

    /** The best encoding within [limitBytes]; [encode] makes the file at one quality. Checks for cancellation between encodes. */
    suspend fun best(limitBytes: Int, encode: (quality: Int) -> ByteArray): ByteArray? {
        encode(MAX_QUALITY).takeIf { it.size <= limitBytes }?.let { return it }
        var best = encode(MIN_QUALITY).takeIf { it.size <= limitBytes } ?: return null
        var low = MIN_QUALITY
        var high = MAX_QUALITY - 1
        while (low < high) {
            currentCoroutineContext().ensureActive()
            val middle = (low + high + 1) / 2
            val candidate = encode(middle)
            if (candidate.size <= limitBytes) {
                best = candidate
                low = middle
            } else {
                high = middle - 1
            }
        }
        return best
    }
}
