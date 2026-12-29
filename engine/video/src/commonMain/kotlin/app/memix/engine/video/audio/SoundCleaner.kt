package app.memix.engine.video.audio

import app.memix.core.model.project.SoundCleanUp
import app.memix.core.model.project.SoundProfile
import kotlin.math.abs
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
 *
 * It holds [delayFrames] back, as [PeakLimiter] does. Not thread-safe; one instance per stream; allocates nothing after construction.
 */
internal class SoundCleaner(cleanUp: SoundCleanUp, sampleRate: Int, private val channelCount: Int) : HeldSound {
    private val frames = SoundFrames(sampleRate)
    private val fourier = Fourier(frames.size)
    private val pairs = (channelCount + 1) / 2
    override val delayFrames: Int = frames.size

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

    // The last stretch of sound in, by channel, and the one being put together again.
    private val incoming = FloatArray(frames.size * channelCount)
    private val outgoing = FloatArray(frames.size * channelCount)
    private val re = Array(pairs) { FloatArray(frames.size) }
    private val im = Array(pairs) { FloatArray(frames.size) }
    private val gains = FloatArray(frames.pitches)

    /** What was left of each pitch in the last stretch, compared with the noise. */
    private val kept = FloatArray(frames.pitches)
    private val overNoise = FloatArray(frames.pitches)
    private var position = 0
    private var framesIn = 0L
    private var framesOut = 0L
    private var gainDb = usualGainDb
    private var level = 0f
    private var headroom = 1f

    override fun process(samples: FloatArray, frameCount: Int): Int {
        var written = 0
        for (frame in 0 until frameCount) {
            val from = frame * channelCount
            // A frame goes in before one comes out: the output never passes the input.
            for (channel in 0 until channelCount) incoming[(frames.hop + position) * channelCount + channel] = samples[from + channel]
            if (framesIn >= delayFrames) {
                for (channel in 0 until channelCount) samples[written * channelCount + channel] = outgoing[position * channelCount + channel]
                written++
            }
            framesIn++
            if (++position == frames.hop) nextStretch()
        }
        framesOut += written
        return written
    }

    override fun drain(out: FloatArray): Int {
        val left = min(framesIn - framesOut, delayFrames.toLong()).toInt()
        val frame = FloatArray(channelCount)
        var written = 0
        // Silence pushes the last frames out; for a sound shorter than the delay it fills the line first.
        repeat(delayFrames) {
            frame.fill(0f)
            if (process(frame, 1) == 1 && written < left) frame.copyInto(out, written++ * channelCount)
        }
        return written
    }

    override fun reset() {
        incoming.fill(0f)
        outgoing.fill(0f)
        kept.fill(0f)
        position = 0
        framesIn = 0
        framesOut = 0
        gainDb = usualGainDb
        level = 0f
        headroom = 1f
    }

    private fun nextStretch() {
        val hopSamples = frames.hop * channelCount
        // What the last stretch left behind moves to the front; this stretch is added on top.
        outgoing.copyInto(outgoing, 0, hopSamples)
        outgoing.fill(0f, hopSamples)
        takeApart()
        val loud = weighPitches()
        putTogether(loudnessGain(loud))
        incoming.copyInto(incoming, 0, hopSamples)
        position = 0
    }

    private fun takeApart() {
        for (pair in 0 until pairs) {
            val left = pair * 2
            val hasRight = left + 1 < channelCount
            for (i in 0 until frames.size) {
                re[pair][i] = incoming[i * channelCount + left] * frames.fade[i]
                im[pair][i] = if (hasRight) incoming[i * channelCount + left + 1] * frames.fade[i] else 0f
            }
            fourier.forward(re[pair], im[pair])
        }
    }

    // How much of each pitch stays, into [gains]; returns how loud the stretch is without the noise.
    private fun weighPitches(): Float {
        var loud = 0f
        for (pitch in 0 until frames.pitches) {
            val mirror = (frames.size - pitch) % frames.size
            var power = 0f
            for (pair in 0 until pairs) {
                val r = re[pair]
                val m = im[pair]
                power += r[pitch] * r[pitch] + m[pitch] * m[pitch] + r[mirror] * r[mirror] + m[mirror] * m[mirror]
            }
            val density = power / (2 * channelCount) * frames.density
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
        var peak = 0f
        for (sample in incoming) peak = max(peak, abs(sample))
        // Down at once and slowly up again: the half stretch the two overlap in is the time the turn takes.
        headroom = min(if (peak * gain > CEILING) CEILING / (peak * gain) else 1f, headroom + (1f - headroom) * recovering)
        return gain * headroom
    }

    private fun putTogether(loudness: Float) {
        for (pair in 0 until pairs) {
            val r = re[pair]
            val m = im[pair]
            for (pitch in 0 until frames.pitches) {
                val mirror = (frames.size - pitch) % frames.size
                r[pitch] *= gains[pitch]
                m[pitch] *= gains[pitch]
                if (mirror == pitch) continue
                r[mirror] *= gains[pitch]
                m[mirror] *= gains[pitch]
            }
            fourier.backward(r, m)
            val left = pair * 2
            val hasRight = left + 1 < channelCount
            for (i in 0 until frames.size) {
                val scale = frames.fade[i] * loudness / frames.size
                outgoing[i * channelCount + left] += r[i] * scale
                if (hasRight) outgoing[i * channelCount + left + 1] += m[i] * scale
            }
        }
        if (evenness > 0f) for (i in 0 until frames.hop * channelCount) outgoing[i] = outgoing[i].coerceIn(-CEILING, CEILING)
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
