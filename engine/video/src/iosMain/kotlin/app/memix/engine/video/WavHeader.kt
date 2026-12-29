package app.memix.engine.video

internal const val WAV_HEADER_BYTES = 44

/** What stands before [dataBytes] of 16-bit samples in a WAV file. */
internal fun wavHeader(dataBytes: Int, rate: Int, channels: Int): ByteArray {
    val bytes = ByteArray(WAV_HEADER_BYTES)
    var at = 0
    fun text(value: String) = value.forEach { bytes[at++] = it.code.toByte() }
    fun number(value: Int, size: Int) = repeat(size) { bytes[at++] = (value shr (it * 8)).toByte() }
    val frameBytes = channels * 2
    text("RIFF"); number(WAV_HEADER_BYTES - 8 + dataBytes, 4); text("WAVE")
    text("fmt "); number(16, 4); number(1, 2); number(channels, 2)
    number(rate, 4); number(rate * frameBytes, 4); number(frameBytes, 2); number(16, 2)
    text("data"); number(dataBytes, 4)
    return bytes
}
