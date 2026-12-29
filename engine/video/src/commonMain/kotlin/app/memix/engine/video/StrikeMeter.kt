package app.memix.engine.video

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * How hard something is struck in each 1/[perSecond] s of a sound, for finding its beat (L-45): the sound is split into four bands (kick, body, snare, cymbals), each band's level is
 * followed (up at once, down slowly), and a strike is how much the levels jump, weighed as an ear does. Pure, like [PeakAccumulator], which feeds it.
 */
internal class StrikeMeter(private val sampleRate: Int, private val perSecond: Int) {
    private val edges = FloatArray(EDGES_HZ.size) { 1f - exp(-2 * PI * EDGES_HZ[it] / sampleRate).toFloat() }
    private val once = FloatArray(EDGES_HZ.size)
    private val twice = FloatArray(EDGES_HZ.size)
    private val release = exp(-1 / (RELEASE_S * sampleRate)).toFloat()
    private val held = FloatArray(BANDS)
    private var levels = FloatArray(BANDS * INITIAL_STEPS)
    private var steps = 0
    private var frames = 0L

    /** The next frame, all its channels mixed into one [sample], -1 to 1. */
    fun add(sample: Float) {
        val step = (frames * perSecond / sampleRate).toInt()
        if ((step + 1) * BANDS > levels.size) levels = levels.copyOf(levels.size * 2)
        var below = 0f
        for (band in 0 until BANDS) {
            val upTo = if (band < EDGES_HZ.size) upToEdge(band, sample) else sample
            held[band] = max(abs(upTo - below), held[band] * release)
            below = upTo
            val at = step * BANDS + band
            if (held[band] > levels[at]) levels[at] = held[band]
        }
        steps = step + 1
        frames++
    }

    // Two soft filters in a row, so a kick stays out of the snare's band.
    private fun upToEdge(edge: Int, sample: Float): Float {
        once[edge] += edges[edge] * (sample - once[edge])
        twice[edge] += edges[edge] * (once[edge] - twice[edge])
        return twice[edge]
    }

    /** The strikes, one byte each, 0 to 255. */
    fun finish(): ByteArray {
        val loudest = FloatArray(BANDS) { band -> (0 until steps).maxOfOrNull { levels[it * BANDS + band] } ?: 0f }
        val floor = loudest.max() * QUIET_BAND
        fun heard(step: Int, band: Int): Float = ln(1f + CONTRAST * levels[step * BANDS + band] / max(loudest[band], floor))
        return ByteArray(steps) { step ->
            if (step == 0 || floor <= 0f) return@ByteArray 0
            var jump = 0f
            for (band in 0 until BANDS) jump += WEIGHTS[band] * max(0f, heard(step, band) - heard(step - 1, band))
            (jump * SCALE).toInt().coerceAtMost(MAX_LEVEL).toByte()
        }
    }

    private companion object {
        val EDGES_HZ = doubleArrayOf(150.0, 600.0, 3_000.0)
        const val BANDS = 4
        val WEIGHTS = floatArrayOf(1.5f, 1f, 1f, 0.8f)
        const val RELEASE_S = 0.06
        const val CONTRAST = 30f

        // A band with next to nothing in it (no bass in a voice) doesn't count its own hiss as hits.
        const val QUIET_BAND = 0.02f
        const val SCALE = 40f
        const val MAX_LEVEL = 255
        const val INITIAL_STEPS = 9_000
    }
}
