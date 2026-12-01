package app.memix.engine.video.sticker

/**
 * The GIF flavor of LZW: codes grow from `minCodeSize + 1` bits as the table fills, a clear code resets the table and an end code stops. Reads the image's sub-blocks
 * in place (the code stream runs across them).
 */
internal object LzwDecoder {
    private const val MAX_CODES = 4096

    fun decode(data: ByteArray, ranges: List<IntRange>, minCodeSize: Int, pixelCount: Int): ByteArray {
        val output = ByteArray(pixelCount)
        if (minCodeSize !in 1..11) return output
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1
        val prefix = ShortArray(MAX_CODES)
        val suffix = ByteArray(MAX_CODES)
        val stack = ByteArray(MAX_CODES + 1)
        var codeSize = minCodeSize + 1
        var nextCode = clearCode + 2
        var previous = -1
        var firstByte = 0
        var bitBuffer = 0
        var bitCount = 0
        var written = 0
        for (code in 0 until clearCode) suffix[code] = code.toByte()
        for (range in ranges) {
            for (position in range) {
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
                    var current = code
                    var depth = 0
                    if (code >= nextCode) {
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
}
