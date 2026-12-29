package app.memix.engine.video.audio

import app.memix.core.model.project.SoundProfile
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sin

/**
 * The short stretches a sound is taken apart into for cleaning it up (L-53): how long they are, how they fade in and out, and which pitches are in them. [SoundMeter] listens by them and
 * [SoundCleaner] works by them, so the noise the one measured is the noise the other takes away, at any sample rate.
 */
internal class SoundFrames(sampleRate: Int, lengthS: Float = LENGTH_S) {
    /** Usually about 20 ms: long enough to tell a voice from a hum, short enough not to smear a word. */
    val size: Int = generateSequence(MIN_SIZE) { it * 2 }.first { it * 3 / 2 >= sampleRate * lengthS }

    /** Each stretch starts half a stretch after the last one. */
    val hop: Int = size / 2

    /** Pitches from 0 Hz to half the sample rate. */
    val pitches: Int = size / 2 + 1

    // Its square and that of the next stretch add up to 1, so a stretch taken apart and put together again is the same sound.
    val fade = FloatArray(size) { sin(PI * (it + 0.5) / size).toFloat() }

    /** Turns the power of one pitch into power per hertz, below full scale. */
    val density: Float = 2f / (sampleRate * fade.sumOf { (it * it).toDouble() }).toFloat()

    /** Power per hertz into power. */
    val hzPerPitch: Float = sampleRate.toFloat() / size

    val bands = FloatArray(pitches) { min(SoundProfile.bandOf(it * hzPerPitch), SoundProfile.BANDS - 1f) }

    /** How much of each pitch counts as loud: rumble doesn't, and an ear is keener above 1.5 kHz. */
    val hearing = FloatArray(pitches) {
        val hz = it * hzPerPitch
        when {
            hz < RUMBLE_HZ -> 0f
            hz < KEEN_HZ -> 1f
            else -> KEENER
        }
    }

    private companion object {
        const val MIN_SIZE = 128
        const val LENGTH_S = 0.02f
        const val RUMBLE_HZ = 100f
        const val KEEN_HZ = 1_500f
        const val KEENER = 2.5f
    }
}

internal fun decibels(power: Float): Float = 10f * log10(power + 1e-15f)
