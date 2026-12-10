package app.memix.engine.photo.gif

/** Where the encoder's bytes go; the platform adapts this to a file or a stream. */
internal fun interface GifOutput {
    fun write(bytes: ByteArray, offset: Int, length: Int)
}

/**
 * The GIF flavor of LZW, written from the GIF89a specification's description (no third-party code copied): codes start at `minCodeSize + 1` bits and grow as the
 * string table fills, a clear code starts the table again when it holds 4096 strings, an end code closes the stream, and the bytes go out in sub-blocks of at most 255
 * behind a length byte. One instance keeps its tables between frames. Not thread-safe.
 */
internal class GifLzwEncoder {
    // Open-addressed hash of (prefix code, next byte) to the code of that string; keys are never negative, so -1 is empty.
    private val keys = IntArray(HASH_SIZE)
    private val codes = IntArray(HASH_SIZE)
    private val block = ByteArray(BLOCK_SIZE + 1)
    private var blockLength = 0
    private var bitBuffer = 0
    private var bitCount = 0

    /** Writes [indices] (all below `1 shl minCodeSize`) as one image's data: the code-size byte, the sub-blocks and the terminating zero block. */
    fun encode(indices: ByteArray, count: Int, minCodeSize: Int, out: GifOutput) {
        require(minCodeSize in MIN_CODE_SIZE..MAX_MIN_CODE_SIZE) { "Minimum code size $minCodeSize is outside $MIN_CODE_SIZE..$MAX_MIN_CODE_SIZE" }
        out.write(byteArrayOf(minCodeSize.toByte()), 0, 1)
        blockLength = 0
        bitBuffer = 0
        bitCount = 0
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = endCode + 1
        keys.fill(-1)
        emit(clearCode, codeSize, out)
        if (count > 0) {
            var prefix = indices[0].toInt() and 0xFF
            for (position in 1 until count) {
                val next = indices[position].toInt() and 0xFF
                val key = (prefix shl 8) or next
                var slot = hashOf(key)
                while (keys[slot] != -1 && keys[slot] != key) slot = (slot + 1) and (HASH_SIZE - 1)
                if (keys[slot] == key) {
                    prefix = codes[slot]
                    continue
                }
                emit(prefix, codeSize, out)
                if (nextCode < MAX_CODES) {
                    keys[slot] = key
                    codes[slot] = nextCode
                    // The decoder adds its entry one code later than we do, so the width grows when the code just added needs it.
                    if (nextCode == (1 shl codeSize) && codeSize < MAX_CODE_SIZE) codeSize++
                    nextCode++
                } else {
                    emit(clearCode, codeSize, out)
                    keys.fill(-1)
                    nextCode = endCode + 1
                    codeSize = minCodeSize + 1
                }
                prefix = next
            }
            emit(prefix, codeSize, out)
        }
        emit(endCode, codeSize, out)
        flushBits(out)
        flushBlock(out)
        out.write(ZERO_BLOCK, 0, 1)
    }

    private fun hashOf(key: Int): Int = (key * HASH_MULTIPLIER) ushr (32 - HASH_BITS)

    private fun emit(code: Int, width: Int, out: GifOutput) {
        bitBuffer = bitBuffer or (code shl bitCount)
        bitCount += width
        while (bitCount >= 8) {
            put((bitBuffer and 0xFF).toByte(), out)
            bitBuffer = bitBuffer ushr 8
            bitCount -= 8
        }
    }

    private fun flushBits(out: GifOutput) {
        if (bitCount > 0) put((bitBuffer and 0xFF).toByte(), out)
        bitBuffer = 0
        bitCount = 0
    }

    private fun put(byte: Byte, out: GifOutput) {
        block[++blockLength] = byte
        if (blockLength == BLOCK_SIZE) flushBlock(out)
    }

    private fun flushBlock(out: GifOutput) {
        if (blockLength == 0) return
        block[0] = blockLength.toByte()
        out.write(block, 0, blockLength + 1)
        blockLength = 0
    }

    private companion object {
        const val MIN_CODE_SIZE = 2
        const val MAX_MIN_CODE_SIZE = 8
        const val MAX_CODE_SIZE = 12
        const val MAX_CODES = 1 shl MAX_CODE_SIZE
        const val BLOCK_SIZE = 255
        const val HASH_BITS = 13
        const val HASH_SIZE = 1 shl HASH_BITS
        const val HASH_MULTIPLIER = -1640531535
        val ZERO_BLOCK = byteArrayOf(0)
    }
}
