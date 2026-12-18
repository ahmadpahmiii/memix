package app.memix.engine.video.audio

import kotlin.math.PI
import kotlin.math.cos

/**
 * Takes the clicks out of a speed curve's sound (P4-09b): the level dips to nothing around each join of the curve's pieces and rises again with a raised
 * cosine, because each piece of the curve is time-stretched on its own and the waves of two pieces don't meet. The numbers are those of the Android
 * engine's `JoinSmootherProcessor`; the joins are at the pieces' timeline starts ([joinTimesUs], µs from the clip's start) and a piece slower than
 * [SLOW_PIECE] ends with its glitch further from the join. Pure and allocation-free after construction.
 */
internal class JoinDips(joinTimesUs: LongArray, speedsBefore: FloatArray, sampleRate: Int) {
    private class Dip(val frame: Long, val holdBefore: Int, val rampBefore: Int, val holdAfter: Int, val rampAfter: Int) {
        val start: Long get() = frame - holdBefore - rampBefore
        val end: Long get() = frame + holdAfter + rampAfter

        fun gainAt(position: Long): Float {
            val distance = position - frame
            return when {
                distance >= -holdBefore && distance <= holdAfter -> 0f
                distance < 0 -> rise((-distance - holdBefore).toFloat() / rampBefore)
                else -> rise((distance - holdAfter).toFloat() / rampAfter)
            }
        }

        private fun rise(progress: Float): Float = 0.5f * (1f - cos(PI * progress).toFloat())
    }

    private val dips = Array(joinTimesUs.size) { index ->
        val slow = speedsBefore[index] < SLOW_PIECE
        Dip(
            frame = joinTimesUs[index] * sampleRate / MICROS_PER_SECOND,
            holdBefore = frames(if (slow) SLOW_HOLD_MS else HOLD_MS, sampleRate),
            rampBefore = frames(RAMP_MS, sampleRate),
            holdAfter = frames(HOLD_AFTER_MS, sampleRate),
            rampAfter = frames(RAMP_AFTER_MS, sampleRate),
        )
    }

    /** Multiplies [frameCount] interleaved frames of [samples] by the dips; [firstFrame] is the clip-relative frame of the first one. */
    fun apply(samples: FloatArray, frameCount: Int, channelCount: Int, firstFrame: Long) {
        val endFrame = firstFrame + frameCount
        for (index in dips.indices) {
            val dip = dips[index]
            if (dip.end <= firstFrame || dip.start >= endFrame) continue
            for (frame in maxOf(firstFrame, dip.start) until minOf(endFrame, dip.end)) {
                val gain = dip.gainAt(frame)
                val base = ((frame - firstFrame) * channelCount).toInt()
                for (channel in 0 until channelCount) samples[base + channel] *= gain
            }
        }
    }

    private fun frames(milliseconds: Int, sampleRate: Int): Int = sampleRate * milliseconds / MILLIS_PER_SECOND

    private companion object {
        const val SLOW_PIECE = 0.45f
        const val HOLD_MS = 4
        const val SLOW_HOLD_MS = 18
        const val RAMP_MS = 6
        const val HOLD_AFTER_MS = 1
        const val RAMP_AFTER_MS = 3
        const val MILLIS_PER_SECOND = 1000
        const val MICROS_PER_SECOND = 1_000_000L
    }
}
