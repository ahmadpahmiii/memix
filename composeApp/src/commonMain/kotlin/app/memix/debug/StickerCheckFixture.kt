package app.memix.debug

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The pictures of the P4-12a sticker checks, drawn in code so no binary goes into the repository (debug builds only): solid shapes on transparency, a numbered loop for the
 * sync check, a GIF writer and an animated-WebP muxer. Frames are ARGB pixel arrays of [SIZE] x [SIZE]; the platform side turns a frame into a PNG or a lossless WebP
 * ([encodeFixtureFrame]).
 */
internal object StickerCheckFixture {
    const val SIZE = 96

    private const val TRANSPARENT = 0
    private const val OPAQUE = 0xFF000000.toInt()

    enum class Shape { HEART, STAR, CIRCLE, DIAMOND, TRIANGLE, CROSS, CROWN, DROP }

    /** A solid [shape] in [rgb], turned by [degrees] and drawn at [scale] of the picture, on transparency. */
    fun shape(shape: Shape, rgb: Int, scale: Float = 0.9f, degrees: Float = 0f): IntArray {
        val pixels = IntArray(SIZE * SIZE)
        val radians = degrees * PI.toFloat() / 180f
        val cosine = cos(radians)
        val sine = sin(radians)
        for (row in 0 until SIZE) {
            for (column in 0 until SIZE) {
                val x0 = ((column + 0.5f) / SIZE * 2f - 1f) / scale
                val y0 = ((row + 0.5f) / SIZE * 2f - 1f) / scale
                val x = x0 * cosine + y0 * sine
                val y = -x0 * sine + y0 * cosine
                if (inside(shape, x, y)) pixels[row * SIZE + column] = OPAQUE or (rgb and 0xFFFFFF)
            }
        }
        return pixels
    }

    // x to the right and y downward, both from -1 to 1.
    private fun inside(shape: Shape, x: Float, y: Float): Boolean = when (shape) {
        Shape.CIRCLE -> hypot(x, y) <= 1f
        Shape.DIAMOND -> abs(x) + abs(y) <= 1f
        Shape.CROSS -> max(abs(x), abs(y)) <= 1f && (abs(x) <= 0.3f || abs(y) <= 0.3f)
        Shape.TRIANGLE -> y in -0.8f..0.9f && abs(x) <= (y + 0.8f) * 0.6f
        Shape.HEART -> {
            val hx = x * 1.3f
            val hy = -y * 1.3f + 0.1f
            val a = hx * hx + hy * hy - 1f
            a * a * a - hx * hx * hy * hy * hy <= 0f
        }
        Shape.STAR -> {
            val angle = atan2(x, -y)
            val wave = abs(((angle / (2 * PI.toFloat() / 5) % 1f + 1f) % 1f) - 0.5f) * 2f
            hypot(x, y) <= 0.45f + 0.55f * wave
        }
        Shape.CROWN -> (y in 0.1f..0.8f && abs(x) <= 0.9f) || (-0.8f..0.1f).contains(y) && listOf(-0.9f, 0f, 0.9f).any { abs(x - it) <= 0.3f * (y + 0.8f) / 0.9f }
        Shape.DROP -> hypot(x, y - 0.3f) <= 0.6f || (y in -0.9f..0.3f && abs(x) <= (y + 0.9f) * 0.5f)
    }

    /** The sync reference: [frame] (0 to 11) as two big digits on a color that changes every frame, so the frame shown at a time can be read off a screenshot. */
    fun loopFrame(frame: Int): IntArray {
        val background = OPAQUE or LOOP_COLORS[frame % LOOP_COLORS.size]
        val pixels = IntArray(SIZE * SIZE) { background }
        val digits = frame.toString().padStart(2, '0')
        val scale = DIGIT_SCALE
        val width = (DIGIT_WIDTH * 2 + 1) * scale
        val left = (SIZE - width) / 2
        val top = (SIZE - DIGIT_HEIGHT * scale) / 2
        digits.forEachIndexed { index, digit ->
            val rows = DIGITS[digit - '0']
            for (row in 0 until DIGIT_HEIGHT) for (column in 0 until DIGIT_WIDTH) {
                if (rows[row] and (1 shl (DIGIT_WIDTH - 1 - column)) == 0) continue
                val x0 = left + (index * (DIGIT_WIDTH + 1) + column) * scale
                for (dy in 0 until scale) for (dx in 0 until scale) pixels[(top + row * scale + dy) * SIZE + x0 + dx] = OPAQUE or 0xFFFFFF
            }
        }
        return pixels
    }

    /** A shape that spins, bounces or pulses over [frames] frames: frame [index] of the animation [kind]. */
    fun motionFrame(shape: Shape, rgb: Int, kind: Motion, index: Int, frames: Int): IntArray {
        val phase = index.toFloat() / frames
        return when (kind) {
            Motion.SPIN -> shape(shape, rgb, 0.9f, 360f * phase)
            Motion.PULSE -> shape(shape, rgb, 0.55f + 0.35f * (0.5f + 0.5f * sin(2 * PI.toFloat() * phase)))
            Motion.BOUNCE -> {
                val shifted = IntArray(SIZE * SIZE)
                val ball = shape(shape, rgb, 0.45f)
                val lift = (abs(sin(PI.toFloat() * phase)) * (SIZE * 0.4f)).toInt()
                for (row in 0 until SIZE) for (column in 0 until SIZE) {
                    val target = row - lift + SIZE / 4
                    if (target in 0 until SIZE) shifted[target * SIZE + column] = ball[row * SIZE + column]
                }
                shifted
            }
        }
    }

    enum class Motion { SPIN, BOUNCE, PULSE }

    /** A GIF of [frames] (ARGB, a zero alpha is transparent) with one delay in centiseconds for each, looping [loopCount] times (0 forever, null no loop block). */
    fun gif(frames: List<IntArray>, delaysCs: List<Int>, loopCount: Int?): ByteArray {
        val palette = frames.flatMap { it.asList() }.filter { it ushr 24 != 0 }.map { it and 0xFFFFFF }.distinct()
        check(palette.size < 255) { "a fixture frame uses too many colors for a GIF" }
        // Entry 0 is the transparent one.
        val colors = listOf(0) + palette
        val bits = max(2, (colors.size - 1).countLeadingZeroBits().let { 32 - it })
        val out = ByteList()
        out.text("GIF89a")
        out.u16(SIZE).u16(SIZE).u8(0x80 or (bits - 1)).u8(0).u8(0)
        for (index in 0 until (1 shl bits)) {
            val rgb = colors.getOrElse(index) { 0 }
            out.u8(rgb shr 16 and 0xFF).u8(rgb shr 8 and 0xFF).u8(rgb and 0xFF)
        }
        if (loopCount != null) out.u8(0x21).u8(0xFF).u8(11).text("NETSCAPE2.0").u8(3).u8(1).u16(loopCount).u8(0)
        val lookup = colors.withIndex().associate { it.value to it.index }
        frames.forEachIndexed { index, pixels ->
            // Dispose to background, with entry 0 transparent.
            out.u8(0x21).u8(0xF9).u8(4).u8((2 shl 2) or 1).u16(delaysCs[index]).u8(0).u8(0)
            out.u8(0x2C).u16(0).u16(0).u16(SIZE).u16(SIZE).u8(0)
            out.u8(bits)
            val indices = ByteArray(pixels.size) { i -> if (pixels[i] ushr 24 == 0) 0 else lookup.getValue(pixels[i] and 0xFFFFFF).toByte() }
            val compressed = lzw(indices, bits)
            var at = 0
            while (at < compressed.size) {
                val length = min(255, compressed.size - at)
                out.u8(length)
                out.bytes(compressed, at, length)
                at += length
            }
            out.u8(0)
        }
        out.u8(0x3B)
        return out.toByteArray()
    }

    // GIF LZW: codes of minCodeSize + 1 bits growing as the table fills, a clear code when it is full.
    private fun lzw(indices: ByteArray, minCodeSize: Int): ByteArray {
        val clear = 1 shl minCodeSize
        val end = clear + 1
        val out = ByteList()
        var bitBuffer = 0
        var bitCount = 0
        var codeSize = minCodeSize + 1
        fun write(code: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                out.u8(bitBuffer and 0xFF)
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }
        var table = HashMap<Int, Int>()
        var next = end + 1
        write(clear)
        var prefix = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val symbol = indices[i].toInt() and 0xFF
            val key = (prefix shl 8) or symbol
            val known = table[key]
            if (known != null) {
                prefix = known
                continue
            }
            write(prefix)
            if (next < 4096) {
                table[key] = next++
                if (next - 1 == (1 shl codeSize) && codeSize < 12) codeSize++
            } else {
                write(clear)
                table = HashMap()
                next = end + 1
                codeSize = minCodeSize + 1
            }
            prefix = symbol
        }
        write(prefix)
        write(end)
        if (bitCount > 0) out.u8(bitBuffer and 0xFF)
        return out.toByteArray()
    }

    /**
     * An animated WebP from [frameFiles], each a whole still WebP file (from [encodeFixtureFrame]), shown for [delaysMs]. Each frame's image chunks (without its own VP8X header)
     * go into an ANMF chunk: blended, disposed to background, at the top left.
     */
    fun animatedWebp(frameFiles: List<ByteArray>, delaysMs: List<Int>, loopCount: Int = 0): ByteArray {
        val body = ByteList()
        body.text("WEBP")
        body.text("VP8X").u32(10).u8(0x12).u8(0).u8(0).u8(0).u24(SIZE - 1).u24(SIZE - 1)
        body.text("ANIM").u32(6).u32(0).u16(loopCount)
        frameFiles.forEachIndexed { index, file ->
            val payload = imageChunksOf(file)
            body.text("ANMF").u32(16 + payload.size.toLong())
            body.u24(0).u24(0).u24(SIZE - 1).u24(SIZE - 1).u24(delaysMs[index]).u8(0x01)
            body.bytes(payload, 0, payload.size)
            if (payload.size % 2 == 1) body.u8(0)
        }
        val out = ByteList()
        out.text("RIFF").u32(body.size.toLong())
        out.bytes(body.toByteArray(), 0, body.size)
        return out.toByteArray()
    }

    // Every chunk after the RIFF header except VP8X: the ALPH, VP8 or VP8L data that is the picture.
    private fun imageChunksOf(file: ByteArray): ByteArray {
        val out = ByteList()
        var at = 12
        while (at + 8 <= file.size) {
            val size = (file[at + 4].toInt() and 0xFF) or ((file[at + 5].toInt() and 0xFF) shl 8) or ((file[at + 6].toInt() and 0xFF) shl 16) or ((file[at + 7].toInt() and 0xFF) shl 24)
            val length = 8 + size + (size and 1)
            val name = CharArray(4) { file[at + it].toInt().toChar() }.concatToString()
            if (name != "VP8X") out.bytes(file, at, min(length, file.size - at))
            at += length
        }
        return out.toByteArray()
    }

    private class ByteList {
        private var data = ByteArray(1 shl 12)
        var size = 0
            private set

        fun u8(value: Int): ByteList {
            if (size == data.size) data = data.copyOf(size * 2)
            data[size++] = value.toByte()
            return this
        }

        fun u16(value: Int) = u8(value and 0xFF).u8(value shr 8 and 0xFF)

        fun u24(value: Int) = u16(value and 0xFFFF).u8(value shr 16 and 0xFF)

        fun u32(value: Long) = u24((value and 0xFFFFFF).toInt()).u8((value shr 24 and 0xFF).toInt())

        fun text(text: String): ByteList = apply { text.forEach { u8(it.code) } }

        fun bytes(source: ByteArray, from: Int, length: Int): ByteList = apply { for (i in 0 until length) u8(source[from + i].toInt()) }

        fun toByteArray(): ByteArray = data.copyOf(size)
    }

    private val LOOP_COLORS = intArrayOf(0xD94C4C, 0xE78E40, 0xD8AE31, 0x3DAE79, 0x2BB3F3, 0xAA84EB, 0xD94C9A, 0x4C7BD9, 0x4CD9C4, 0x8C8C8C, 0x7AD94C, 0xD9D94C)

    private const val DIGIT_WIDTH = 3
    private const val DIGIT_HEIGHT = 5
    private const val DIGIT_SCALE = 8

    // A 3 x 5 font, one row per int, the left column in bit 2.
    private val DIGITS = arrayOf(
        intArrayOf(7, 5, 5, 5, 7), intArrayOf(2, 6, 2, 2, 7), intArrayOf(7, 1, 7, 4, 7), intArrayOf(7, 1, 7, 1, 7), intArrayOf(5, 5, 7, 1, 1),
        intArrayOf(7, 4, 7, 1, 7), intArrayOf(7, 4, 7, 5, 7), intArrayOf(7, 1, 1, 1, 1), intArrayOf(7, 5, 7, 5, 7), intArrayOf(7, 5, 7, 1, 7),
    )
}
