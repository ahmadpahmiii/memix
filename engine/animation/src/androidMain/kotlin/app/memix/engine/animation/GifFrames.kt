package app.memix.engine.animation

import android.graphics.Bitmap
import app.memix.core.model.project.StickerAnimationCatalog

/**
 * A GIF decoded frame by frame, each frame composed over the ones before it by the file's own disposal rules, so [frame] answers with the whole picture as the viewer
 * would see it at that frame. Android's decoders play an animation by wall clock and can't seek, so this one is ours: the frame shown is a pure function of the index the
 * caller asks for (spec docs/ux/specs/P4-12-stickers-in-video.md → Animated stickers play in sync with the timeline).
 *
 * Frames depend on the ones before them, so the decoder moves forward one frame at a time and a request for an earlier frame starts again from the first (a loop restart,
 * the common case, costs one decode; a scrub back over a long animation costs a replay). Holds one working picture at the file's own size and one bitmap; not thread-safe:
 * the overlay's GL thread is the only caller.
 */
internal class GifFrames private constructor(
    private val data: ByteArray,
    override val widthPx: Int,
    override val heightPx: Int,
    private val frames: List<Frame>,
    private val globalPalette: IntArray?,
    // Start and length of every data sub-block of the file, flat; a frame owns the blocks [Frame.firstBlock, Frame.endBlock).
    private val blocks: IntArray,
) : AnimatedFrames {
    override val frameCount: Int get() = frames.size

    // The composed picture as non-premultiplied ARGB, and the picture before the last frame that asked to be restored.
    private val canvas = IntArray(widthPx * heightPx)
    private var saved: IntArray? = null
    private val lzw = LzwDecoder()
    private var composedIndex = -1
    private val bitmap: Bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    private var closed = false

    /** The picture at frame [index]; the bitmap is reused by the next call, so draw it before asking again. Null when the frame can't be decoded. */
    override fun frame(index: Int): Bitmap? {
        if (closed || index !in frames.indices) return null
        if (index < composedIndex) restart()
        while (composedIndex < index) composeNext()
        bitmap.setPixels(canvas, 0, widthPx, 0, 0, widthPx, heightPx)
        return bitmap
    }

    override fun close() {
        closed = true
        bitmap.recycle()
    }

    private fun restart() {
        canvas.fill(0)
        composedIndex = -1
    }

    private fun composeNext() {
        // The last frame's disposal happens before this one is drawn.
        frames.getOrNull(composedIndex)?.let(::dispose)
        composedIndex++
        val frame = frames[composedIndex]
        // One buffer for the whole animation, reused by every frame that asks to be restored.
        if (frame.disposal == DISPOSE_PREVIOUS) canvas.copyInto(saved ?: IntArray(canvas.size).also { saved = it })
        draw(frame)
    }

    private fun dispose(frame: Frame) {
        when (frame.disposal) {
            DISPOSE_BACKGROUND -> clearRect(frame)
            DISPOSE_PREVIOUS -> saved?.copyInto(canvas)
        }
    }

    private fun clearRect(frame: Frame) {
        // The frame was checked to lie inside the screen when the file was read; the clamps keep a wrong one from throwing.
        for (row in frame.top.coerceAtLeast(0) until minOf(frame.top + frame.height, heightPx)) {
            val start = row * widthPx + frame.left.coerceAtLeast(0)
            val end = minOf(start + frame.width, row * widthPx + widthPx)
            if (start < end) canvas.fill(0, start, end)
        }
    }

    private fun draw(frame: Frame) {
        val palette = frame.localPalette ?: globalPalette ?: return
        val indices = lzw.decode(data, blocks, frame.firstBlock, frame.endBlock, frame.minCodeSize, frame.width * frame.height)
        for (row in 0 until frame.height) {
            val y = frame.top + rowOnScreen(row, frame)
            if (y >= heightPx) continue
            for (column in 0 until frame.width) {
                val x = frame.left + column
                if (x >= widthPx) break
                val index = indices[row * frame.width + column].toInt() and 0xFF
                if (index == frame.transparentIndex || index >= palette.size) continue
                canvas[y * widthPx + x] = palette[index]
            }
        }
    }

    // An interlaced frame stores its rows in four passes: every 8th from 0, every 8th from 4, every 4th from 2, every 2nd from 1.
    private fun rowOnScreen(storedRow: Int, frame: Frame): Int {
        if (!frame.interlaced) return storedRow
        val passes = intArrayOf(0, 4, 2, 1)
        val steps = intArrayOf(8, 8, 4, 2)
        var remaining = storedRow
        for (pass in passes.indices) {
            val rowsInPass = (frame.height - passes[pass] + steps[pass] - 1) / steps[pass]
            if (remaining < rowsInPass) return passes[pass] + remaining * steps[pass]
            remaining -= rowsInPass
        }
        return storedRow
    }

    /** One image of the file: where it sits, how it is stored and what to do with it afterward. */
    private class Frame(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
        val interlaced: Boolean,
        val localPalette: IntArray?,
        val minCodeSize: Int,
        val firstBlock: Int,
        val endBlock: Int,
        val transparentIndex: Int,
        val disposal: Int,
    )

    companion object {
        private const val DISPOSE_BACKGROUND = 2
        private const val DISPOSE_PREVIOUS = 3

        /**
         * Reads the frame table of [data], or null when it isn't a GIF this decoder can play. A picture whose long side is over [maxLongSidePx] is refused: stickers keep the
         * animation limit, the GIFs the app made itself (the Exported screen, P4-12b) a higher one.
         */
        fun open(data: ByteArray, maxLongSidePx: Int = StickerAnimationCatalog.MAX_ANIMATED_LONG_SIDE_PX): GifFrames? {
            if (data.size < SCREEN_END) return null
            val width = data.u16(6)
            val height = data.u16(8)
            // The screen is the picture's size: refuse one over the animation limit before anything is allocated from it.
            if (width <= 0 || height <= 0 || maxOf(width, height) > maxLongSidePx) return null
            val screenFlags = data.u8(10)
            var at = SCREEN_END
            val globalPalette = if (screenFlags and 0x80 != 0) readPalette(data, at, 1 shl ((screenFlags and 0x07) + 1)).also { at += it.size * 3 } else null
            val frames = ArrayList<Frame>()
            val blocks = IntList()
            var transparent = -1
            var disposal = 0
            while (at < data.size) {
                when (data.u8(at)) {
                    0x3B -> return if (frames.isEmpty()) null else GifFrames(data, width, height, frames, globalPalette, blocks.toArray())
                    0x21 -> {
                        if (data.u8(at + 1) == 0xF9 && at + 7 < data.size) {
                            val packed = data.u8(at + 3)
                            disposal = (packed shr 2) and 0x07
                            transparent = if (packed and 1 != 0) data.u8(at + 6) else -1
                        }
                        at = skipSubBlocks(data, at + 2) ?: return null
                    }
                    0x2C -> {
                        if (at + 10 > data.size || frames.size >= StickerAnimationCatalog.MAX_FRAMES) return null
                        val frameFlags = data.u8(at + 9)
                        var cursor = at + 10
                        val local = if (frameFlags and 0x80 != 0) readPalette(data, cursor, 1 shl ((frameFlags and 0x07) + 1)).also { cursor += it.size * 3 } else null
                        val minCodeSize = data.u8(cursor)
                        val firstBlock = blocks.size / 2
                        cursor++
                        while (cursor < data.size && data.u8(cursor) != 0) {
                            val length = data.u8(cursor)
                            if (cursor + 1 + length > data.size) return null
                            blocks.add(cursor + 1)
                            blocks.add(length)
                            cursor += 1 + length
                        }
                        if (cursor >= data.size) return null
                        val left = data.u16(at + 1)
                        val top = data.u16(at + 3)
                        val frameWidth = data.u16(at + 5)
                        val frameHeight = data.u16(at + 7)
                        // Sizes are checked as Long and against the screen, so a frame can't be larger than the picture or lie outside it (spec of GIF89a: it must not).
                        if (frameWidth <= 0 || frameHeight <= 0 || left.toLong() + frameWidth > width || top.toLong() + frameHeight > height) return null
                        frames += Frame(left, top, frameWidth, frameHeight, frameFlags and 0x40 != 0, local, minCodeSize, firstBlock, blocks.size / 2, transparent, disposal)
                        // A graphic control block applies to one image only.
                        transparent = -1
                        disposal = 0
                        at = cursor + 1
                    }
                    else -> return null
                }
            }
            return null
        }

        // Entries as opaque ARGB.
        private fun readPalette(data: ByteArray, at: Int, entries: Int): IntArray {
            val available = minOf(entries, (data.size - at) / 3).coerceAtLeast(0)
            return IntArray(available) { i -> (0xFF shl 24) or (data.u8(at + i * 3) shl 16) or (data.u8(at + i * 3 + 1) shl 8) or data.u8(at + i * 3 + 2) }
        }

        private fun skipSubBlocks(data: ByteArray, from: Int): Int? {
            var at = from
            while (at < data.size) {
                val length = data.u8(at)
                at += 1 + length
                if (length == 0) return at
            }
            return null
        }

        private const val SCREEN_END = 13

        // A growable int array, so the data blocks of every frame are one flat IntArray, not a list of ranges for each frame.
        private class IntList {
            private var data = IntArray(256)
            var size = 0
                private set

            fun add(value: Int) {
                if (size == data.size) data = data.copyOf(size * 2)
                data[size++] = value
            }

            fun toArray(): IntArray = data.copyOf(size)
        }
    }
}

/** The frames of an animated picture, drawn whole (see [GifFrames]). */
internal interface AnimatedFrames {
    val widthPx: Int
    val heightPx: Int
    val frameCount: Int

    /** The picture at [index]; reused by the next call. */
    fun frame(index: Int): Bitmap?

    fun close()
}

internal fun ByteArray.u8(at: Int): Int = this[at].toInt() and 0xFF

internal fun ByteArray.u16(at: Int): Int = u8(at) or (u8(at + 1) shl 8)
