package app.memix.core.domain.video

import app.memix.core.model.project.SoundProfile
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * The shape of a sound file for the timeline's waveform (P3-09): its loudest sample in each 1/[peaksPerSecond] s of the whole
 * source file, scaled so the loudest of the file is 1 (every sound shows its own shape, like the P3-03 waveform). The engine
 * decodes them once per file and keeps them; the timeline asks for the stretch a clip plays ([peakBetween]).
 *
 * [levels] hold one byte per peak, 0 to 255, in source time order. [strikes] are as many: how hard something is struck in each, for finding the beat (L-45).
 * [profile] is the file's steady noise and its loudness, for cleaning it up (L-53); null when it is too short or too silent to tell.
 */
class AudioPeaks(val peaksPerSecond: Int, private val levels: ByteArray, private val strikes: ByteArray, val profile: SoundProfile?) {
    /** How many peaks the file has. */
    val count: Int get() = levels.size

    /** The raw bytes, for the engine to keep on disk; [fromBytes] reads them back. */
    fun bytes(): ByteArray {
        val heard = profile?.let { it.noiseDb + it.loudnessDb } ?: List(PROFILE_BYTES) { NOT_HEARD }
        return ByteArray(PROFILE_BYTES) { heard[it].toByte() } + levels + strikes
    }

    /**
     * The loudest peak from [startUs] to [endUs] of the source, 0 to 1; 0 outside the file. A range shorter than one peak
     * still reads the peak it falls in.
     */
    fun peakBetween(startUs: Long, endUs: Long): Float {
        if (levels.isEmpty() || endUs < startUs) return 0f
        val first = floor(startUs * peaksPerSecond / MICROS_PER_SECOND).toInt().coerceAtLeast(0)
        // A decode a few ms shorter than the clip's measured length leaves the last bars past the peaks: nothing there.
        if (first >= levels.size) return 0f
        val last = ceil(endUs * peaksPerSecond / MICROS_PER_SECOND).toInt().coerceIn(first + 1, levels.size)
        var loudest = 0
        for (index in first until last) loudest = maxOf(loudest, levels[index].toInt() and BYTE_MASK)
        return loudest / MAX_LEVEL
    }

    /** The hardest strike from [startUs] up to [endUs] of the source, 0 to 1 (see [findBeats]). Ranges that touch never read the same strike twice. */
    fun strikeBetween(startUs: Long, endUs: Long): Float {
        val first = floor(startUs * peaksPerSecond / MICROS_PER_SECOND).toInt()
        val last = max(first + 1, floor(endUs * peaksPerSecond / MICROS_PER_SECOND).toInt())
        return (first until last).maxOf { (strikes.getOrElse(it) { 0 }.toInt() and BYTE_MASK) / MAX_LEVEL }
    }

    /** Where the sound hits: its first moment at [HIT_LEVEL] of its own loudest, in source time; 0 for a silent file (L-24). */
    fun hitUs(): Long {
        val first = levels.indexOfFirst { (it.toInt() and BYTE_MASK) >= HIT_LEVEL * MAX_LEVEL }
        return if (first < 0) 0L else (first * MICROS_PER_SECOND / peaksPerSecond).toLong()
    }

    /** The peaks of a range, for checks by eye. */
    override fun toString(): String = "AudioPeaks($count at $peaksPerSecond/s)"

    companion object {
        /** About 100 a second (spec P3-09 → Waveforms on the timeline → Peaks). */
        const val DEFAULT_PEAKS_PER_SECOND = 100

        /** The peaks [bytes] holds from [offset] on, as [AudioPeaks.bytes] gave them. */
        fun fromBytes(peaksPerSecond: Int, bytes: ByteArray, offset: Int): AudioPeaks {
            // Decibels from -150 to 0, one byte each: -150 is kept as 106.
            val heard = List(PROFILE_BYTES) { bytes[offset + it].toInt().let { db -> if (db > 0) db - BYTES else db } }
            val profile = if (heard.last() == NOT_HEARD) null else SoundProfile(heard.dropLast(1), heard.last())
            val from = offset + PROFILE_BYTES
            val count = (bytes.size - from) / 2
            return AudioPeaks(peaksPerSecond, bytes.copyOfRange(from, from + count), bytes.copyOfRange(from + count, from + 2 * count), profile)
        }

        /** How many bytes come before the peaks in [bytes]. */
        const val PROFILE_BYTES = SoundProfile.BANDS + 1

        // Quieter than anything a sound can be.
        private const val NOT_HEARD = -200
        private const val BYTES = 256

        private const val HIT_LEVEL = 0.5f
        private const val MICROS_PER_SECOND = 1_000_000.0
        private const val BYTE_MASK = 0xFF
        private const val MAX_LEVEL = 255f
    }
}
