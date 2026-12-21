package app.memix.engine.photo

import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * Lossy WebP with alpha, encoded by Skia (skiko, which Compose draws with and `IosImageToolRenderer` already encodes PNG with). ImageIO decodes WebP on iOS but its
 * encoder list has no WebP, so WhatsApp's sticker files can't come from it (decision in docs/TECHNICAL_DESIGN.md, iOS photo engine). Skia's encoder is the one Android's
 * `Bitmap.compress(WEBP_LOSSY)` uses, so a quality number gives about the same file on both.
 */
internal object SkiaWebp {
    /** The premultiplied BGRA [bytes] of a [widthPx] x [heightPx] picture as a lossy WebP at [quality] (1 to 99; 100 would be lossless), or null when Skia refuses. */
    fun encode(bytes: ByteArray, widthPx: Int, heightPx: Int, quality: Int): ByteArray? {
        val info = ImageInfo(widthPx, heightPx, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
        val image = Image.makeRaster(info, bytes, widthPx * BYTES_PER_PIXEL)
        try {
            return image.encodeToData(EncodedImageFormat.WEBP, quality)?.bytes
        } finally {
            image.close()
        }
    }
}
