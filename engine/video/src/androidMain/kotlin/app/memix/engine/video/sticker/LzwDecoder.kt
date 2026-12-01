package app.memix.engine.video.sticker

/**
 * The GIF flavor of LZW: codes grow from `minCodeSize + 1` bits as the table fills, a clear code resets the table and an end code stops. Written from the GIF89a
 * specification's description of the algorithm (no third-party code copied). One instance keeps its tables and its output buffer between frames, so decoding a frame
 * allocates nothing; the image's data sub-blocks are read in place from [offsets] (start, length pairs; the code stream runs across them). Not thread-safe.
 */
internal class LzwDecoder {
    private val prefix = ShortArray(MAX_CODES)
    private val suffix = ByteArray(MAX_CODES)
    // A string is at most one character per table entry (plus the one a repeated code adds); twice the table is a bound a damaged stream cannot pass.
    private val stack = ByteArray(MAX_CODES * 2)
    private var output = ByteArray(0)

    /**
     * Decodes the sub-blocks [fromBlock] until [toBlock] of [offsets] (pairs at 2n, 2n+1) in [data] into pixel indices, [pixelCount] of them (what the stream doesn't
     * fill stays 0). The result is this decoder's own buffer, at least [pixelCount] long, valid until the next call.
     */
    fun decode(data: ByteArray, offsets: IntArray, fromBlock: Int, toBlock: Int, minCodeSize: Int, pixelCount: Int): ByteArray {
        if (output.size < pixelCount) output = ByteArray(pixelCount) else output.fill(0, 0, pixelCount)
        if (minCodeSize !in 1..11 || pixelCount <= 0) return output
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = clearCode + 2
        var previous = -1
        var firstByte = 0
        var bitBuffer = 0
        var bitCount = 0
        var written = 0
        for (code in 0 until clearCode) suffix[code] = code.toByte()
        for (block in fromBlock until toBlock) {
            val start = offsets[block * 2]
            for (position in start until start + offsets[block * 2 + 1]) {
                bitBuffer = bitBuffer or ((data[position].toInt() and 0xFF) shl bitCount)
                bitCount += 8
                while (bitCount >= codeSize) {
                    val code = bitBuffer and ((1 shl codeSize) - 1)
                    bitBuffer = bitBuffer ushr codeSize
                    bitCount -= codeSize
                    if (code == clearCode) {
                        codeSize = minCodeSize + 1
                        nextCode = clearCode + 2
                        previous = -1
                        continue
                    }
                    if (code == endCode) return output
                    if (previous == -1) {
                        if (code >= nextCode) return output
                        if (written < pixelCount) output[written++] = suffix[code]
                        previous = code
                        firstByte = code
                        continue
                    }
                    // A code beyond the next free one names nothing yet: the stream is damaged, and following it could loop through entries that point at each other.
                    if (code > nextCode) return output
                    var current = code
                    var depth = 0
                    if (code == nextCode) {
                        // The code being defined right now: the previous string plus its own first byte.
                        stack[depth++] = firstByte.toByte()
                        current = previous
                    }
                    while (current >= clearCode) {
                        stack[depth++] = suffix[current]
                        current = prefix[current].toInt()
                    }
                    firstByte = suffix[current].toInt() and 0xFF
                    stack[depth++] = firstByte.toByte()
                    if (nextCode < MAX_CODES) {
                        prefix[nextCode] = previous.toShort()
                        suffix[nextCode] = firstByte.toByte()
                        nextCode++
                        if (nextCode == (1 shl codeSize) && codeSize < 12) codeSize++
                    }
                    while (depth > 0 && written < pixelCount) output[written++] = stack[--depth]
                    previous = code
                }
            }
        }
        return output
    }

    private companion object {
        const val MAX_CODES = 4096
    }
}
