package app.memix.engine.video.voice

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Collects a stretch of decoded sound, [fromUs] to [untilUs] of its file, as [VoiceNet] wants it: a left and a right side at [RATE] samples a second, whatever the file has. What the file doesn't
 * have there (before its start, after its end) is silence.
 */
internal class SoundStretch(private val fromUs: Long, val untilUs: Long) {
    private var rate = 0
    private var channels = 1
    private var sides = emptyList<FloatArray>()
    private var next = NOWHERE

    fun format(rate: Int, channels: Int) {
        if (rate <= 0) return
        this.channels = channels.coerceAtLeast(1)
        if (this.rate == rate) return
        this.rate = rate
        val size = ((untilUs - fromUs) * rate / MICROS_PER_SECOND).toInt() + 1 + 2 * MARGIN
        sides = List(2) { FloatArray(size) }
        next = NOWHERE
    }

    /** Takes the first [count] of the interleaved [samples], the first at [atUs]; false once the stretch is over. */
    fun add(samples: ShortArray, count: Int, atUs: Long): Boolean {
        val size = sides.firstOrNull()?.size ?: return false
        val place = (atUs - fromUs) * rate / MICROS_PER_SECOND + MARGIN
        // The times of a file are rounded: what is about where the last piece ended goes on from there, without a click.
        if (next == NOWHERE || place - next !in -SLACK..SLACK) next = place
        val frames = count / channels
        for (frame in 0 until frames) {
            val at = next + frame
            if (at < 0) continue
            if (at >= size) return false
            val first = frame * channels
            for (side in 0 until 2) sides[side][at.toInt()] = if (channels <= 2) samples[first + min(side, channels - 1)] / FULL else (0 until channels).sumOf { samples[first + it].toInt() } / (FULL * channels)
        }
        next += frames
        return true
    }

    /** The left and the right side, [count] samples each. */
    fun sides(count: Int): List<FloatArray> = when {
        sides.isEmpty() -> List(2) { FloatArray(count) }
        rate == RATE -> sides.map { side -> FloatArray(count) { side.getOrElse(it + MARGIN) { 0f } } }
        else -> Resampler(rate).let { resampler -> sides.map { resampler.resample(it, count) } }
    }

    /** Reads a sound between its samples: each new one is a weighted mean of those around it (a windowed sinc). */
    private class Resampler(rate: Int) {
        private val step = rate.toDouble() / RATE
        private val reach = ceil(NEIGHBORS * max(1.0, step)).toInt().coerceAtMost(MARGIN - 1)
        private val weights = FloatArray(2 * reach * STEPS + 1) { at ->
            val away = at.toDouble() / STEPS - reach
            val cut = min(1.0, 1 / step) * KEPT
            val wave = if (away == 0.0) cut else sin(PI * cut * away) / (PI * away)
            (wave * (0.5 + 0.5 * cos(PI * away / reach))).toFloat()
        }

        fun resample(from: FloatArray, count: Int) = FloatArray(count) { at ->
            val place = at * step + MARGIN
            val first = place.toInt() - reach + 1
            val weight = ((first - place + reach) * STEPS + 0.5).toInt()
            var sum = 0f
            for (i in 0 until 2 * reach) if (first + i in from.indices) sum += from[first + i] * weights[weight + i * STEPS]
            sum
        }
    }

    companion object {
        const val RATE = 44_100
        private const val MICROS_PER_SECOND = 1_000_000L
        private const val FULL = 32_768f
        private const val NOWHERE = Long.MIN_VALUE / 2

        /** Samples kept on both sides, for the means at the edges. */
        private const val MARGIN = 128
        private const val NEIGHBORS = 12
        private const val STEPS = 256
        private const val KEPT = 0.92

        /** Half a millisecond or so. */
        private const val SLACK = 24L
    }
}
