package app.memix.engine.video

import app.memix.core.model.project.SoundProfile
import app.memix.engine.video.audio.Fourier
import app.memix.engine.video.audio.SoundFrames
import app.memix.engine.video.audio.decibels
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Listens to a whole sound file for cleaning it up later (L-53): the noise that never stops, pitch by pitch, and how loud the file is while something is heard. The noise at a pitch is how
 * loud it is there in its quietest moments, between the words. Pure, like [PeakAccumulator], which feeds it.
 */
internal class SoundMeter(sampleRate: Int) {
    private val frames = SoundFrames(sampleRate)
    private val fourier = Fourier(frames.size)
    private val left = FloatArray(frames.size)
    private val right = FloatArray(frames.size)
    private val re = FloatArray(frames.size)
    private val im = FloatArray(frames.size)
    private var filled = 0

    private val smooth = FloatArray(SoundProfile.BANDS)
    private val power = FloatArray(SoundProfile.BANDS)
    private val share = FloatArray(SoundProfile.BANDS)
    private var heard = 0

    // How often each band was how loud, a decibel at a time: a long file takes no more room than a short one.
    private val moments = Array(SoundProfile.BANDS) { IntArray(LEVELS) }
    private val loudness = IntArray(LEVELS)

    /** The next frame of the sound, -1 to 1: its first two channels, or a mono one twice. */
    fun add(leftSample: Float, rightSample: Float) {
        left[filled] = leftSample
        right[filled] = rightSample
        if (++filled < frames.size) return
        listen()
        left.copyInto(left, 0, frames.hop)
        right.copyInto(right, 0, frames.hop)
        filled = frames.size - frames.hop
    }

    private fun listen() {
        for (i in 0 until frames.size) {
            re[i] = left[i] * frames.fade[i]
            im[i] = right[i] * frames.fade[i]
        }
        fourier.forward(re, im)
        power.fill(0f)
        share.fill(0f)
        var loud = 0f
        for (pitch in 1 until frames.pitches - 1) {
            // Both channels in one transform: a pitch and its mirror hold the two together.
            val mirror = frames.size - pitch
            val density = (re[pitch] * re[pitch] + im[pitch] * im[pitch] + re[mirror] * re[mirror] + im[mirror] * im[mirror]) / 4 * frames.density
            loud += density * frames.hzPerPitch * frames.hearing[pitch]
            val band = min(frames.bands[pitch].toInt(), SoundProfile.BANDS - 2)
            val upper = frames.bands[pitch] - band
            power[band] += density * (1 - upper)
            share[band] += 1 - upper
            power[band + 1] += density * upper
            share[band + 1] += upper
        }
        // A cut to nothing isn't a quiet moment of the room.
        if (decibels(loud) < NOTHING_DB) return
        heard++
        loudness[levelOf(loud)]++
        for (band in 0 until SoundProfile.BANDS) {
            val now = if (share[band] > 0f) power[band] / share[band] else 0f
            smooth[band] += (now - smooth[band]) * (if (heard == 1) 1f else SMOOTHING)
            if (heard > SETTLING) moments[band][levelOf(smooth[band])]++
        }
    }

    /** What was heard; null for a file too short or too silent to tell. */
    fun finish(): SoundProfile? {
        if (heard < MIN_HEARD) return null
        val noise = moments.map { counts -> (percentile(counts, QUIET_MOMENTS) + QUIET_TO_USUAL_DB).roundToInt() }
        // As loudness is measured for broadcasting: the average of all that isn't far below that average.
        val rough = averageDb(from = 0)
        return SoundProfile(noise, averageDb(from = (rough - PAUSE_DB - SoundProfile.QUIETEST_DB).toInt().coerceIn(0, LEVELS - 1)).roundToInt())
    }

    private fun averageDb(from: Int): Float {
        var sum = 0.0
        var count = 0L
        for (level in from until LEVELS) {
            sum += loudness[level] * 10.0.pow((level + SoundProfile.QUIETEST_DB) / 10.0)
            count += loudness[level]
        }
        return if (count == 0L) SoundProfile.QUIETEST_DB.toFloat() else decibels((sum / count).toFloat())
    }

    private fun percentile(counts: IntArray, share: Float): Int {
        var left = (counts.sum() * share).toInt()
        for (level in counts.indices) {
            left -= counts[level]
            if (left < 0) return level + SoundProfile.QUIETEST_DB
        }
        return SoundProfile.QUIETEST_DB
    }

    private fun levelOf(power: Float): Int = (decibels(power) - SoundProfile.QUIETEST_DB).roundToInt().coerceIn(0, LEVELS - 1)

    private companion object {
        const val LEVELS = 160
        const val NOTHING_DB = -85f

        /** About a tenth of a second to each reading: single stretches of noise jump too much to compare. */
        const val SMOOTHING = 0.12f
        const val SETTLING = 10
        const val MIN_HEARD = 40

        /** How much of the time counts as between the words. */
        const val QUIET_MOMENTS = 0.05f

        /** The quietest readings of a steady noise lie this much below its average. */
        const val QUIET_TO_USUAL_DB = 1.5f
        const val PAUSE_DB = 10f
    }
}
