package app.memix.engine.video.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow

/**
 * Shifts the pitch of interleaved samples by whole [semitones] without changing their length, in place and with no allocation after construction,
 * so it can run inside an audio thread's callback. It is the iOS side's pitch stage (Android uses Sonic, which Media3 ships): AVFoundation can scale time but
 * has no pitch control, so the Audio effects' Pitch and the chipmunk and giant voices need a shifter of their own.
 *
 * Two read heads walk a delay line at the pitch ratio's speed instead of at 1, a half window apart, and a Hann window fades each head out as it reaches the
 * end of its window (where it jumps back), so the two always add up to one signal. That is the classic delay-line shifter: cheap, steady, a little
 * "warbly" on sustained tones, which suits a meme sound. The sound comes out [latencyFrames] late on average (the mean delay of the heads); the caller says so.
 * Not thread-safe; one instance per stream; [reset] after a seek.
 */
internal class PitchShifter(sampleRate: Int, private val channelCount: Int, semitones: Int) {
    private val ratio = 2.0.pow(semitones / SEMITONES_PER_OCTAVE)
    private val windowFrames = max(MIN_WINDOW_FRAMES, sampleRate * WINDOW_MS / MILLIS_PER_SECOND)
    private val lineFrames = windowFrames + GUARD_FRAMES
    private val line = FloatArray(lineFrames * channelCount)
    private val phaseStep = (1.0 - ratio) / windowFrames
    private var writeFrame = 0
    private var phase = 0.0

    /** How far behind the input the output runs on average, in frames. */
    val latencyFrames: Int get() = windowFrames / 2

    /** Shifts [frameCount] interleaved frames of [samples] in place. */
    fun process(samples: FloatArray, frameCount: Int) {
        for (frame in 0 until frameCount) {
            val base = frame * channelCount
            for (channel in 0 until channelCount) line[writeFrame * channelCount + channel] = samples[base + channel]
            val phaseB = if (phase >= HALF) phase - HALF else phase + HALF
            val gainA = (HALF - HALF * cos(2.0 * PI * phase)).toFloat()
            val gainB = 1f - gainA
            for (channel in 0 until channelCount) {
                samples[base + channel] = gainA * read(phase * windowFrames, channel) + gainB * read(phaseB * windowFrames, channel)
            }
            writeFrame = if (writeFrame + 1 == lineFrames) 0 else writeFrame + 1
            phase = wrap(phase + phaseStep)
        }
    }

    /** Forgets the sound heard so far (a seek). */
    fun reset() {
        line.fill(0f)
        writeFrame = 0
        phase = 0.0
    }

    // The sample [delayFrames] (fractional) behind the write position, by linear interpolation between the two frames around it.
    private fun read(delayFrames: Double, channel: Int): Float {
        val whole = floor(delayFrames).toInt()
        val fraction = (delayFrames - whole).toFloat()
        val near = line[indexOf(writeFrame - whole) * channelCount + channel]
        val far = line[indexOf(writeFrame - whole - 1) * channelCount + channel]
        return near + (far - near) * fraction
    }

    private fun indexOf(frame: Int): Int {
        var wrapped = frame % lineFrames
        if (wrapped < 0) wrapped += lineFrames
        return wrapped
    }

    private fun wrap(value: Double): Double = when {
        value >= 1.0 -> value - 1.0
        value < 0.0 -> value + 1.0
        else -> value
    }

    private companion object {
        const val SEMITONES_PER_OCTAVE = 12.0
        const val HALF = 0.5

        /** A window long enough to hold a low voice's period and short enough that the repeats it makes aren't heard as an echo. */
        const val WINDOW_MS = 40
        const val MILLIS_PER_SECOND = 1000
        const val MIN_WINDOW_FRAMES = 64
        const val GUARD_FRAMES = 4
    }
}
