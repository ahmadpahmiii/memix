package app.memix.engine.video.sticker

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import app.memix.core.model.project.StickerAnimationCatalog

/**
 * An animated WebP decoded frame by frame, composed by the container's own blend and dispose rules (see [GifFrames] for why the decoder is ours). Each frame's image
 * is cut out of the container as a small still WebP file and decoded by the platform's still decoder, then drawn onto the working picture. The same forward-only rule as
 * [GifFrames]: an earlier frame than the one composed starts again from the first.
 */
internal class WebpFrames private constructor(
    private val data: ByteArray,
    override val widthPx: Int,
    override val heightPx: Int,
    private val frames: List<Frame>,
) : AnimatedFrames {
    override val frameCount: Int get() = frames.size

    private val bitmap: Bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val blendPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val copyPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
    private var composedIndex = -1
    private var closed = false

    // The still file made for each frame and the decoder's options, reused by every frame (sized for the biggest payload once).
    private val frameFile = ByteArray(RIFF_HEADER + VP8X_CHUNK + (frames.maxOf { it.payloadEnd - it.payloadStart }))
    private val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
    override fun frame(index: Int): Bitmap? {
        if (closed || index !in frames.indices) return null
        if (index < composedIndex) restart()
        while (composedIndex < index) if (!composeNext()) return null
        return bitmap
    }

    override fun close() {
        closed = true
        bitmap.recycle()
    }

    private fun restart() {
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        composedIndex = -1
    }

    private fun composeNext(): Boolean {
        // The last frame's disposal happens before this one is drawn.
        frames.getOrNull(composedIndex)?.takeIf { it.disposeToBackground }?.let { canvas.drawRect(it.x.toFloat(), it.y.toFloat(), (it.x + it.width).toFloat(), (it.y + it.height).toFloat(), clearPaint) }
        val frame = frames[composedIndex + 1]
        val picture = decode(frame) ?: return false
        // A picture that isn't the size the container declared is not drawn (a damaged or hostile file).
        if (picture.width != frame.width || picture.height != frame.height) {
            picture.recycle()
            return false
        }
        try {
            canvas.drawBitmap(picture, frame.x.toFloat(), frame.y.toFloat(), if (frame.blend) blendPaint else copyPaint)
        } finally {
            picture.recycle()
        }
        composedIndex++
        return true
    }

    private val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    // The frame's image chunks (an optional ALPH and the VP8 or VP8L data) wrapped in a VP8X file of their own.
    private fun decode(frame: Frame): Bitmap? {
        val payloadLength = frame.payloadEnd - frame.payloadStart
        val out = frameFile
        val length = RIFF_HEADER + VP8X_CHUNK + payloadLength
        var at = 0
        at = out.putText(at, "RIFF")
        at = out.putU32(at, (length - 8).toLong())
        at = out.putText(at, "WEBP")
        at = out.putText(at, "VP8X")
        at = out.putU32(at, VP8X_BODY.toLong())
        out[at++] = ALPHA_FLAG.toByte()
        at += 3
        at = out.putU24(at, frame.width - 1)
        at = out.putU24(at, frame.height - 1)
        data.copyInto(out, at, frame.payloadStart, frame.payloadEnd)
        return BitmapFactory.decodeByteArray(out, 0, length, options)
    }

    private class Frame(val x: Int, val y: Int, val width: Int, val height: Int, val blend: Boolean, val disposeToBackground: Boolean, val payloadStart: Int, val payloadEnd: Int)

    companion object {
        private const val RIFF_HEADER = 12
        private const val VP8X_BODY = 10
        private const val VP8X_CHUNK = 8 + VP8X_BODY
        private const val ALPHA_FLAG = 0x10
        private const val ANMF_HEADER = 16

        /** Reads the frame table of [data], or null when it isn't an animated WebP this decoder can play. */
        fun open(data: ByteArray): WebpFrames? {
            if (data.size < RIFF_HEADER) return null
            var at = RIFF_HEADER
            var width = 0
            var height = 0
            val frames = ArrayList<Frame>()
            while (at + 8 <= data.size) {
                val size = data.u32(at + 4)
                val body = at + 8
                if (size < 0 || body + size > data.size) return null
                if (data.isChunk(at, "VP8X") && size >= VP8X_BODY) {
                    width = data.u24(body + 4) + 1
                    height = data.u24(body + 7) + 1
                } else if (data.isChunk(at, "ANMF") && size >= ANMF_HEADER) {
                    if (frames.size >= StickerAnimationCatalog.MAX_FRAMES) return null
                    val flags = data.u8(body + 15)
                    val x = data.u24(body) * 2
                    val y = data.u24(body + 3) * 2
                    val frameWidth = data.u24(body + 6) + 1
                    val frameHeight = data.u24(body + 9) + 1
                    // The frame must lie inside the canvas (checked in Long; the canvas is read from VP8X, which comes first in a valid file).
                    if (width <= 0 || x.toLong() + frameWidth > width || y.toLong() + frameHeight > height) return null
                    frames += Frame(
                        x = x, y = y, width = frameWidth, height = frameHeight,
                        blend = flags and 0x02 == 0, disposeToBackground = flags and 0x01 != 0,
                        payloadStart = body + ANMF_HEADER, payloadEnd = (body + size).toInt(),
                    )
                }
                at = (body + size + (size and 1L)).toInt()
            }
            if (width <= 0 || height <= 0 || frames.isEmpty() || maxOf(width, height) > StickerAnimationCatalog.MAX_ANIMATED_LONG_SIDE_PX) return null
            return WebpFrames(data, width, height, frames)
        }

        private fun ByteArray.u24(at: Int): Int = u8(at) or (u8(at + 1) shl 8) or (u8(at + 2) shl 16)

        private fun ByteArray.u32(at: Int): Long = u24(at).toLong() or (u8(at + 3).toLong() shl 24)

        private fun ByteArray.isChunk(at: Int, name: String): Boolean = name.indices.all { this[at + it].toInt() == name[it].code }

        private fun ByteArray.putText(at: Int, text: String): Int {
            text.forEachIndexed { i, c -> this[at + i] = c.code.toByte() }
            return at + text.length
        }

        private fun ByteArray.putU24(at: Int, value: Int): Int {
            this[at] = value.toByte()
            this[at + 1] = (value shr 8).toByte()
            this[at + 2] = (value shr 16).toByte()
            return at + 3
        }

        private fun ByteArray.putU32(at: Int, value: Long): Int {
            putU24(at, value.toInt())
            this[at + 3] = (value shr 24).toByte()
            return at + 4
        }
    }
}
