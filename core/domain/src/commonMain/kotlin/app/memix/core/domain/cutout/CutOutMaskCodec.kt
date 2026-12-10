package app.memix.core.domain.cutout

/**
 * The file format of a cached mask frame (P4-13): a six-byte header, then runs of equal bytes. A person cut is mostly 0 and 255 with a thin soft edge,
 * so run-length coding keeps a 256 x 144 frame at a few KB (a 60 s clip at 30 fps stays well under the cache's 40 MB budget) with no platform
 * compressor, so both engines read and write it the same way.
 *
 * ```
 * byte 0      'M'
 * byte 1      format version (1)
 * byte 2      flags: bit 0 = the frame holds a person
 * byte 3..4   width, little endian
 * byte 5..6   height, little endian
 * then        runs: one value byte and a run length, 1 to 3 bytes (7 bits each, low first; the high bit says another byte follows)
 * ```
 */
object CutOutMaskCodec {
    /** Bytes of the header; the person flag sits in the third. */
    const val HEADER_SIZE = 7
    private const val MAGIC = 'M'.code
    private const val VERSION = 1
    private const val FLAG_PERSON = 1
    private const val BYTE_MASK = 0xFF
    private const val SEVEN_BITS = 0x7F
    private const val CONTINUE = 0x80
    private const val SHIFT_PER_BYTE = 7
    private const val BITS_PER_BYTE = 8

    /** [mask] as file bytes; [holdsPerson] is stored so a coverage scan needn't decode the frame. */
    fun encode(mask: CutOutMask, holdsPerson: Boolean): ByteArray {
        val out = ByteSink(HEADER_SIZE + mask.alpha.size / ESTIMATE_RATIO)
        out.put(MAGIC)
        out.put(VERSION)
        out.put(if (holdsPerson) FLAG_PERSON else 0)
        out.put(mask.width and BYTE_MASK)
        out.put((mask.width shr BITS_PER_BYTE) and BYTE_MASK)
        out.put(mask.height and BYTE_MASK)
        out.put((mask.height shr BITS_PER_BYTE) and BYTE_MASK)
        var index = 0
        val alpha = mask.alpha
        while (index < alpha.size) {
            val value = alpha[index]
            var end = index + 1
            while (end < alpha.size && alpha[end] == value) end++
            out.put(value.toInt() and BYTE_MASK)
            var run = end - index
            while (run >= CONTINUE) {
                out.put((run and SEVEN_BITS) or CONTINUE)
                run = run shr SHIFT_PER_BYTE
            }
            out.put(run)
            index = end
        }
        return out.toByteArray()
    }

    /** The mask in [bytes], or null when the bytes aren't a complete frame in this format (a cut-short write after a crash, an older format). */
    fun decode(bytes: ByteArray): CutOutMask? {
        val (width, height) = sizeOf(bytes) ?: return null
        val total = width * height
        val alpha = ByteArray(total)
        var position = HEADER_SIZE
        var filled = 0
        while (filled < total) {
            if (position >= bytes.size) return null
            val value = bytes[position++]
            var run = 0
            var shift = 0
            while (true) {
                if (position >= bytes.size || shift > MAX_SHIFT) return null
                val part = bytes[position++].toInt() and BYTE_MASK
                run = run or ((part and SEVEN_BITS) shl shift)
                shift += SHIFT_PER_BYTE
                if (part and CONTINUE == 0) break
            }
            if (run <= 0 || filled + run > total) return null
            alpha.fill(value, filled, filled + run)
            filled += run
        }
        return CutOutMask(width, height, alpha)
    }

    /** Whether the frame in [header] (at least [HEADER_SIZE] bytes) holds a person; null when it isn't a mask header. */
    fun holdsPerson(header: ByteArray): Boolean? = if (isHeader(header)) header[FLAGS_INDEX].toInt() and FLAG_PERSON != 0 else null

    private fun sizeOf(bytes: ByteArray): Pair<Int, Int>? {
        if (!isHeader(bytes)) return null
        val width = (bytes[3].toInt() and BYTE_MASK) or ((bytes[4].toInt() and BYTE_MASK) shl BITS_PER_BYTE)
        val height = (bytes[5].toInt() and BYTE_MASK) or ((bytes[6].toInt() and BYTE_MASK) shl BITS_PER_BYTE)
        return if (width > 0 && height > 0) width to height else null
    }

    private fun isHeader(bytes: ByteArray): Boolean =
        bytes.size >= HEADER_SIZE && (bytes[0].toInt() and BYTE_MASK) == MAGIC && (bytes[1].toInt() and BYTE_MASK) == VERSION

    private const val FLAGS_INDEX = 2
    private const val MAX_SHIFT = 21
    private const val ESTIMATE_RATIO = 8

    /** A growing byte buffer; `ByteArrayOutputStream` is JVM only and this is common code. */
    private class ByteSink(initial: Int) {
        private var data = ByteArray(initial.coerceAtLeast(MIN_CAPACITY))
        private var size = 0

        fun put(value: Int) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = value.toByte()
        }

        fun toByteArray(): ByteArray = data.copyOf(size)

        private companion object {
            const val MIN_CAPACITY = 64
        }
    }
}
