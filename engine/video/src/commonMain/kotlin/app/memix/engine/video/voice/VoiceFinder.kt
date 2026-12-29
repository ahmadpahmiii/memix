package app.memix.engine.video.voice

import app.memix.core.domain.speech.VoiceLoudness
import app.memix.engine.video.audio.Fourier
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds where the voice is in a part of a sound (L-61): [VoiceNet] over the whole part, piece after piece. The answer is a picture of [VoiceNet.PITCHES] pitches a row, one row every
 * [ROW] samples at [SoundStretch.RATE], each point a byte: 0 is no voice, 255 is only voice. [VoiceFilter] plays by it. About 2.6 MB a minute. Or it only tells how loud the voice is (L-67).
 */
internal class VoiceFinder(private val net: VoiceNet) {
    private val fourier = Fourier(SIZE)
    private val fade = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }
    private val loudness = FloatArray(2 * VoiceNet.FRAMES * VoiceNet.PITCHES)
    private val voice = ByteArray(VoiceNet.FRAMES * VoiceNet.PITCHES)

    /**
     * Goes through the part of a file from [startUs] to [endUs]. [read] gives the sound of a stretch of the file, [write] takes the next rows (its array is used again), [onProgress] gets 0 to 1.
     */
    suspend fun find(startUs: Long, endUs: Long, read: suspend (SoundStretch, fromUs: Long) -> Unit, write: (rows: ByteArray, from: Int, count: Int) -> Unit, onProgress: (Float) -> Unit) =
        eachPiece(startUs, endUs, read, onProgress) { _, count -> write(voice, HEARD_ROWS * VoiceNet.PITCHES, count * VoiceNet.PITCHES) }

    /** How loud the voice is, row by row, in the same part; [read] and [onProgress] as in [find]. */
    suspend fun loudness(startUs: Long, endUs: Long, read: suspend (SoundStretch, fromUs: Long) -> Unit, onProgress: (Float) -> Unit): VoiceLoudness {
        val power = FloatArray(rowsOf(endUs - startUs) * VoiceLoudness.COLUMNS)
        eachPiece(startUs, endUs, read, onProgress) { first, count -> for (row in 0 until count) addUp(HEARD_ROWS + row, power, (first + row) * VoiceLoudness.COLUMNS) }
        return VoiceLoudness(power)
    }

    private fun addUp(frame: Int, power: FloatArray, at: Int) {
        val left = frame * VoiceNet.PITCHES
        val right = (VoiceNet.FRAMES + frame) * VoiceNet.PITCHES
        for (pitch in 0 until VoiceNet.PITCHES) {
            val all = loudness[left + pitch] * loudness[left + pitch] + loudness[right + pitch] * loudness[right + pitch]
            val share = (voice[left + pitch].toInt() and 0xFF) / FULL
            power[at + VoiceLoudness.ALL] += all
            if (pitch >= PITCH_EDGES.first()) power[at + PITCH_EDGES.indexOfLast { it <= pitch }] += all * share * share
        }
    }

    // [take] gets where the next rows belong and how many there are; the piece lies in [loudness] and [voice], from [HEARD_ROWS] on.
    private suspend fun eachPiece(startUs: Long, endUs: Long, read: suspend (SoundStretch, fromUs: Long) -> Unit, onProgress: (Float) -> Unit, take: (first: Int, count: Int) -> Unit) {
        val rows = rowsOf(endUs - startUs)
        val samples = (VoiceNet.FRAMES - 1) * ROW + SIZE
        for (row in 0 until rows step NEW_ROWS) {
            // Each piece also hears a little before and after what it answers for: at its edges the network knows less.
            val fromUs = startUs + ((row - HEARD_ROWS) * ROW - SIZE / 2L) * MICROS_PER_SECOND / SoundStretch.RATE
            val stretch = SoundStretch(fromUs, fromUs + samples * MICROS_PER_SECOND / SoundStretch.RATE)
            read(stretch, fromUs.coerceAtLeast(0))
            takeApart(stretch.sides(samples))
            net.listen({ side, frame, pitch -> loudness[(side * VoiceNet.FRAMES + frame) * VoiceNet.PITCHES + pitch] }, voice)
            take(row, minOf(NEW_ROWS, rows - row))
            onProgress(minOf(1f, (row + NEW_ROWS).toFloat() / rows))
        }
    }

    // How loud each pitch is around each row. The two sides go through one transform, as the two halves of a complex number.
    private fun takeApart(sides: List<FloatArray>) {
        val re = FloatArray(SIZE)
        val im = FloatArray(SIZE)
        for (frame in 0 until VoiceNet.FRAMES) {
            for (i in 0 until SIZE) {
                re[i] = sides[0][frame * ROW + i] * fade[i]
                im[i] = sides[1][frame * ROW + i] * fade[i]
            }
            fourier.forward(re, im)
            for (pitch in 0 until VoiceNet.PITCHES) {
                val mirror = (SIZE - pitch) % SIZE
                loudness[frame * VoiceNet.PITCHES + pitch] = half(re[pitch] + re[mirror], im[pitch] - im[mirror])
                loudness[(VoiceNet.FRAMES + frame) * VoiceNet.PITCHES + pitch] = half(im[pitch] + im[mirror], re[mirror] - re[pitch])
            }
        }
    }

    private fun half(re: Float, im: Float): Float = 0.5f * sqrt(re * re + im * im)

    companion object {
        const val SIZE = 4096
        const val ROW = 1024
        private const val HEARD_ROWS = 64
        private const val NEW_ROWS = VoiceNet.FRAMES - 2 * HEARD_ROWS
        private const val MICROS_PER_SECOND = 1_000_000L
        private const val FULL = 255f

        // The last edge is the network's highest pitch, so no pitch lies above it.
        private val PITCH_EDGES = VoiceLoudness.EDGES_HZ.dropLast(1).map { (it.toDouble() * SIZE / SoundStretch.RATE).roundToInt() }

        /** One row at the start of the part, one at or after its end. */
        fun rowsOf(spanUs: Long): Int = (spanUs * SoundStretch.RATE / MICROS_PER_SECOND / ROW).toInt() + 2
    }
}
