package app.memix.engine.photo.gif


/**
 * Writes an animated GIF89a: one global palette, every frame the same delay, looping forever. Written from the GIF89a specification and the widely documented
 * NETSCAPE2.0 loop extension (no GPL or FFmpeg code, no library). Frames go in one at a time, so the caller can draw, encode and cancel frame by frame without
 * holding them all. The first frame is whole; later ones carry only the rectangle that changed, with the rest transparent, and are left in place (disposal 1).
 * There is no comment, XMP or other metadata block, so nothing about the phone or the sources travels in the file.
 *
 * Usage: [begin], [addFrame] for each frame, [finish]. Not thread-safe.
 */
internal class GifEncoder(
    private val width: Int,
    private val height: Int,
    private val palette: GifPalette,
    private val delayCentiseconds: Int,
    private val out: GifOutput,
) {
    private val quantizer = GifFrameQuantizer(width, height, palette)
    private val lzw = GifLzwEncoder()
    private var begun = false
    private var finished = false

    init {
        require(width in 1..MAX_SIDE && height in 1..MAX_SIDE) { "A GIF is 1 to $MAX_SIDE pixels on a side, not $width x $height" }
        require(delayCentiseconds in 0..MAX_DELAY) { "A GIF frame delay is 0 to $MAX_DELAY centiseconds, not $delayCentiseconds" }
    }

    /** Writes the header, the screen size, the palette and the loop block. */
    fun begin() {
        check(!begun) { "The GIF has begun already" }
        begun = true
        val header = ByteBuilder()
        header.text("GIF89a")
        header.u16(width)
        header.u16(height)
        // Global color table present, 8 bits of color resolution, table of 2^8 entries.
        header.byte(0xF7)
        header.byte(0)
        header.byte(0)
        for (index in 0 until PALETTE_SIZE) {
            val color = palette.colors.getOrElse(index) { 0 }
            header.byte(color shr 16)
            header.byte(color shr 8)
            header.byte(color)
        }
        // NETSCAPE2.0 application extension: loop count 0 = forever.
        header.bytes(NETSCAPE_LOOP)
        write(header)
    }

    /** Adds the frame [argb] (`width * height` pixels, alpha ignored): [quantize] then [write]. */
    fun addFrame(argb: IntArray) = write(quantize(argb))

    /**
     * The CPU-heavy half of a frame: reduces [argb] to the palette and keeps what changed. Frames must be quantized in order, one at a time; a caller may run this on a
     * compute thread and [write] on an I/O thread.
     */
    fun quantize(argb: IntArray): QuantizedFrame {
        check(begun && !finished) { "Frames go between begin and finish" }
        return quantizer.quantize(argb)
    }

    /** Writes a frame made by [quantize]. */
    fun write(frame: QuantizedFrame) {
        check(begun && !finished) { "Frames go between begin and finish" }
        val block = ByteBuilder()
        // Graphic control extension: disposal 1 (leave in place), transparent color flag when some pixels are as in the frame before.
        block.byte(0x21)
        block.byte(0xF9)
        block.byte(4)
        block.byte((DISPOSE_IN_PLACE shl 2) or if (frame.hasTransparency) 1 else 0)
        block.u16(delayCentiseconds)
        block.byte(TRANSPARENT_INDEX)
        block.byte(0)
        // Image descriptor: no local table, not interlaced.
        block.byte(0x2C)
        block.u16(frame.left)
        block.u16(frame.top)
        block.u16(frame.width)
        block.u16(frame.height)
        block.byte(0)
        write(block)
        lzw.encode(frame.indices, frame.width * frame.height, LZW_MIN_CODE_SIZE, out)
    }

    /** Writes the trailer. */
    fun finish() {
        check(begun && !finished) { "The GIF is not open" }
        finished = true
        out.write(byteArrayOf(0x3B), 0, 1)
    }

    private fun write(builder: ByteBuilder) = out.write(builder.toArray(), 0, builder.size)

    private class ByteBuilder {
        private var data = ByteArray(1024)
        var size = 0
            private set

        fun byte(value: Int) {
            if (size == data.size) data = data.copyOf(size * 2)
            data[size++] = value.toByte()
        }

        fun u16(value: Int) {
            byte(value and 0xFF)
            byte(value shr 8)
        }

        fun text(value: String) = value.forEach { byte(it.code) }

        fun bytes(values: ByteArray) = values.forEach { byte(it.toInt()) }

        fun toArray(): ByteArray = data.copyOf(size)
    }

    companion object {
        /** The largest width or height a GIF can say. */
        const val MAX_SIDE = 65_535

        private const val MAX_DELAY = 65_535
        private const val DISPOSE_IN_PLACE = 1
        private const val LZW_MIN_CODE_SIZE = 8
        private val NETSCAPE_LOOP = byteArrayOf(0x21, 0xFF.toByte(), 11, 'N'.code.toByte(), 'E'.code.toByte(), 'T'.code.toByte(), 'S'.code.toByte(), 'C'.code.toByte(), 'A'.code.toByte(), 'P'.code.toByte(), 'E'.code.toByte(), '2'.code.toByte(), '.'.code.toByte(), '0'.code.toByte(), 3, 1, 0, 0, 0)
    }
}
