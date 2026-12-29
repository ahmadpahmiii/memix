package app.memix.engine.video

/**
 * Collects a stretch of decoded sound as the recognizers want it (L-56): one channel, 16-bit, [RATE] samples a second. Each sample is the average of what it covers, which also takes out what is
 * too high for this rate.
 */
internal class SpeechSamples(private val fromUs: Long, private val untilUs: Long) {
    private val size = ((untilUs - fromUs) * RATE / MICROS_PER_SECOND).toInt()
    private val sums = FloatArray(size)
    private val counts = IntArray(size)
    private var rate = 0
    private var channels = 1

    fun format(rate: Int, channels: Int) {
        this.rate = rate
        this.channels = channels.coerceAtLeast(1)
    }

    /** Takes the first [count] of the interleaved [samples], the first at [atUs]; false once the stretch is over. */
    fun add(samples: ShortArray, count: Int, atUs: Long): Boolean {
        if (rate <= 0) return false
        val first = (atUs - fromUs).toDouble() * RATE / MICROS_PER_SECOND
        val step = RATE.toDouble() / rate
        for (frame in 0 until count / channels) {
            val place = first + frame * step
            if (place < 0) continue
            val index = place.toInt()
            if (index >= size) return false
            var sum = 0f
            for (channel in 0 until channels) sum += samples[frame * channels + channel]
            sums[index] += sum / channels
            counts[index]++
        }
        return true
    }

    /** The samples, then [silence] of them: a recognizer needs to hear that the last word is over. Where a low-rate file left gaps, the sample before them goes on. */
    fun pcm(silence: Int): ShortArray {
        val pcm = ShortArray(size + silence)
        var last: Short = 0
        for (index in 0 until size) {
            if (counts[index] > 0) last = (sums[index] / counts[index]).toInt().toShort()
            pcm[index] = last
        }
        return pcm
    }

    companion object {
        const val RATE = 16_000
        private const val MICROS_PER_SECOND = 1_000_000L
    }
}
