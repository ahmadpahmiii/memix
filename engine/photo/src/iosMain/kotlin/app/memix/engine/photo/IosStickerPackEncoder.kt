package app.memix.engine.photo

import app.memix.core.domain.Logger
import app.memix.core.domain.stickerpack.StickerEncoding
import app.memix.core.domain.stickerpack.StickerPackEncoder
import app.memix.core.model.stickerpack.StickerPackLimits
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGImageRelease

/**
 * WhatsApp's sticker files on iOS (the twin of `AndroidStickerPackEncoder`; spec docs/ux/specs/P2-09-whatsapp-sticker-pack.md -> Rules, and WhatsApp's own iOS limits,
 * which are the same: 512 x 512 WebP of 100 KB or less, a 96 x 96 PNG tray icon of 50 KB or less). The picture is decoded with ImageIO at the size it will have (never
 * above its own size), drawn centred on a transparent square, and encoded as lossy WebP with alpha by Skia ([SkiaWebp], since ImageIO has no WebP encoder) at the best
 * quality that fits ([StickerQualitySearch], the same rule as Android). One sticker at a time, so peak memory is one picture and one 512 square.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosStickerPackEncoder(private val workDispatcher: CoroutineDispatcher, private val logger: Logger) : StickerPackEncoder {
    override suspend fun encodeSticker(sourcePath: String): StickerEncoding = withContext(workDispatcher) {
        val size = StickerPackLimits.STICKER_SIZE_PX
        val square = fittedSquare(sourcePath, size) ?: return@withContext StickerEncoding.Unreadable
        try {
            val webp = StickerQualitySearch.best(StickerPackLimits.STICKER_MAX_BYTES) { quality ->
                SkiaWebp.encode(square, size, size, quality) ?: throw IllegalStateException("WebP encoding failed")
            }
            if (webp == null) StickerEncoding.TooDetailed else StickerEncoding.Encoded(webp)
        } catch (e: IllegalStateException) {
            logger.error(TAG, "A sticker can't be encoded", e)
            StickerEncoding.Unreadable
        }
    }

    override suspend fun encodeTray(sourcePath: String): ByteArray? = withContext(workDispatcher) {
        val size = StickerPackLimits.TRAY_SIZE_PX
        val square = fittedSquare(sourcePath, size) ?: return@withContext null
        var png: ByteArray? = null
        autoreleasepool { png = withPremultipliedImage(square, size, size) { ImageIoEncoder.pngBytes(it) } }
        // A 96 x 96 picture is 37 KB raw, so this only guards the limit.
        png?.takeIf { it.size <= StickerPackLimits.TRAY_MAX_BYTES }
    }

    // The file's picture scaled so its long side is [sizePx], centred on a transparent [sizePx] square (premultiplied BGRA bytes).
    private fun fittedSquare(path: String, sizePx: Int): ByteArray? {
        var result: ByteArray? = null
        autoreleasepool {
            val url = ImageFiles.existingUrl(path) ?: return@autoreleasepool
            val source = ImageIoSource.open(url) ?: return@autoreleasepool
            try {
                val image = source.decode(0, sizePx) ?: return@autoreleasepool
                try {
                    result = fitInSquare(image, sizePx)
                } finally {
                    CGImageRelease(image)
                }
            } finally {
                source.close()
            }
        }
        return result
    }

    private companion object {
        const val TAG = "MemixStickerPacks"
    }
}
