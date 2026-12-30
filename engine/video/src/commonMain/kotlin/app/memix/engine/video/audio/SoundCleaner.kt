package app.memix.engine.video.audio

import app.memix.core.model.project.SoundCleanUp
import app.memix.core.model.project.SoundProfile
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Cleans up a voice (L-53): takes away the noise that was heard all through the file, and brings quiet and loud words closer together. Interleaved samples, all channels treated alike, the
 * same on every platform.
 *
 * The sound is taken apart into short stretches ([SoundFrames]) and each pitch in them is turned down as far as it is noise: what is much louder than the noise measured there stays, what
 * is about as loud as the noise goes. How sure that is follows from the stretch before as well (Ephraim and Malah's "decision-directed" estimate, 1984), without which the rest of the noise
 * would chirp. The loudness then moves slowly toward one level while someone speaks and waits in the pauses, so the room doesn't swell between two words.
 */
internal class SoundCleaner(cleanUp: SoundCleanUp, sampleRate: Int, channelCount: Int) : PitchGains(SoundFrames(sampleRate), channelCount) {
    private val noise = FloatArray(frames.pitches) { pitch ->
        val at = frames.bands[pitch]
        val band = min(at.toInt(), SoundProfile.BANDS - 2)
        val db = cleanUp.profile.noiseDb.let { it[band] + (it[band + 1] - it[band]) * (at - band) }
        10f.pow(db / 10f)
    }
    private val noiseLoudness = (0 until frames.pitches).sumOf { (noise[it] * frames.hearing[it] * frames.hzPerPitch).toDouble() }.toFloat()
    private val quietest = 10f.pow(-MOST_LESS_NOISE_DB * cleanUp.lessNoise / 20f)
    private val evenness = cleanUp.evenLoudness

    // The gain the whole file asks for: where the loudness starts, and starts again after a jump.
    private val usualGainDb = evenness * (LOUDNESS_DB - cleanUp.profile.loudnessDb).coerceIn(-MOST_DOWN_DB, MOST_UP_DB)
    private val softestWord = max(noiseLoudness, 10f.pow((cleanUp.profile.loudnessDb - SOFTEST_WORD_DB) / 10f))
    private val hopS = frames.hop.toFloat() / sampleRate
    private val rising = 1f - exp(-hopS / RISE_S)
    private val falling = 1f - exp(-hopS / FALL_S)
    private val listening = 1f - exp(-hopS / LISTEN_S)
    private val recovering = 1f - exp(-hopS / RECOVER_S)

    /** What was left of each pitch in the last stretch, compared with the noise. */
    private val kept = FloatArray(frames.pitches)
    private val overNoise = FloatArray(frames.pitches)
    private var gainDb = usualGainDb
    private var level = 0f
    private var headroom = 1f

    override fun reset(atFrame: Long) {
        super.reset(atFrame)
        kept.fill(0f)
        gainDb = usualGainDb
        level = 0f
        headroom = 1f
    }

    override fun weigh(centerFrame: Long): Float = loudnessGain(weighPitches())

    // How much of each pitch stays, into [gains]; returns how loud the stretch is without the noise.
    private fun weighPitches(): Float {
        var loud = 0f
        for (pitch in 0 until frames.pitches) {
            val density = powerOf(pitch) * frames.density
            loud += density * frames.hearing[pitch] * frames.hzPerPitch
            overNoise[pitch] = density / noise[pitch]
        }
        for (pitch in 0 until frames.pitches) {
            // Read with its neighbors: a single pitch of noise that jumps up for a moment would be left as a chirp.
            val around = (overNoise[max(pitch - 1, 0)] + overNoise[pitch] + overNoise[min(pitch + 1, frames.pitches - 1)]) / 3
            val voice = REMEMBERED * kept[pitch] + (1 - REMEMBERED) * max(0f, around - 1f)
            val gain = voice / (1f + voice)
            kept[pitch] = gain * gain * overNoise[pitch]
            gains[pitch] = max(gain, quietest)
        }
        return max(0f, loud - noiseLoudness)
    }

    private fun loudnessGain(loud: Float): Float {
        if (evenness <= 0f) return 1f
        level += (loud - level) * listening
        if (level > softestWord) {
            val wanted = evenness * (LOUDNESS_DB - decibels(level)).coerceIn(-MOST_DOWN_DB, MOST_UP_DB)
            gainDb += (wanted - gainDb) * (if (wanted > gainDb) rising else falling)
        }
        val gain = 10f.pow(gainDb / 20f)
        val peak = peak()
        // Down at once and slowly up again: the half stretch the two overlap in is the time the turn takes.
        headroom = min(if (peak * gain > CEILING) CEILING / (peak * gain) else 1f, headroom + (1f - headroom) * recovering)
        return gain * headroom
    }

    override fun finish(samples: FloatArray, count: Int) {
        if (evenness > 0f) for (i in 0 until count) samples[i] = samples[i].coerceIn(-CEILING, CEILING)
    }

    private companion object {
        /** What 100% takes off a pitch that is only noise. */
        const val MOST_LESS_NOISE_DB = 24f

        /** How much the last stretch counts when telling voice from noise. */
        const val REMEMBERED = 0.9f

        /** The loudness of the app's own meme sounds. */
        const val LOUDNESS_DB = -19f
        const val MOST_UP_DB = 20f
        const val MOST_DOWN_DB = 12f

        /** Quieter than the file by this, or than its noise, is a pause. */
        const val SOFTEST_WORD_DB = 28f
        const val LISTEN_S = 0.2f
        const val RISE_S = 0.6f
        const val FALL_S = 0.2f
        const val RECOVER_S = 0.1f
        const val CEILING = 0.89f
    }
}
