package app.memix.engine.video.voice

import app.memix.core.model.project.KeptSound
import app.memix.engine.video.audio.PitchGains
import app.memix.engine.video.audio.SoundFrames
import kotlin.math.min
import kotlin.math.pow

/** What [VoiceFinder] wrote about a part of a sound, read from anywhere in it. */
internal interface VoiceRows {
    val rows: Int

    /** Reads row [row] into [into], [VoiceNet.PITCHES] bytes. */
    fun read(row: Int, into: ByteArray)
}

/**
 * Lets only the voice of a sound through, or only the rest (L-61), by what [VoiceFinder] found in it. [partTimeUs] says which moment of the found part a frame of the stream plays: the stream may
 * run faster, slower or backward, since only when and how high a sound is matters here. A frame outside the part goes by its nearest row.
 */
internal class VoiceFilter(
    private val keep: KeptSound,
    private val found: VoiceRows,
    private val sampleRate: Int,
    channelCount: Int,
    private val partTimeUs: (frame: Long) -> Long,
) : PitchGains(SoundFrames(sampleRate, LENGTH_S), channelCount) {
    private val before = ByteArray(VoiceNet.PITCHES)
    private val after = ByteArray(VoiceNet.PITCHES)
    private var beforeRow = -1
    private var afterRow = -1

    /** Where each pitch of this stream is among the found ones. */
    private val places = FloatArray(frames.pitches) { it * frames.hzPerPitch / HZ_PER_PITCH }

    override fun weigh(centerFrame: Long): Float {
        val place = (partTimeUs(centerFrame) * ROWS_PER_US).toFloat().coerceIn(0f, found.rows - 1f)
        val row = min(place.toInt(), found.rows - 1)
        val nextRow = min(row + 1, found.rows - 1)
        if (row != beforeRow) found.read(row, before)
        if (nextRow != afterRow) found.read(nextRow, after)
        beforeRow = row
        afterRow = nextRow
        val share = place - row
        // Above the pitches the network looks at goes the mean of the highest ones: the hiss of an "s" goes with its voice.
        val above = (VoiceNet.PITCHES - HIGHEST until VoiceNet.PITCHES).sumOf { voiceAt(it, share).toDouble() }.toFloat() / HIGHEST
        for (pitch in 0 until frames.pitches) {
            val at = places[pitch]
            val low = at.toInt()
            val voice = if (low >= VoiceNet.PITCHES - 1) above else voiceAt(low, share) + (voiceAt(low + 1, share) - voiceAt(low, share)) * (at - low)
            gains[pitch] = if (keep == KeptSound.VOICE) voice else 1f - voice
        }
        return 1f
    }

    private fun voiceAt(pitch: Int, share: Float): Float {
        val a = SURER[before[pitch].toInt() and 0xFF]
        return a + (SURER[after[pitch].toInt() and 0xFF] - a) * share
    }

    private companion object {
        /** Long stretches: a voice and a song differ in their fine pitches. 4096 samples at the usual rates. */
        const val LENGTH_S = 0.08f
        const val HIGHEST = 256
        const val HZ_PER_PITCH = SoundStretch.RATE.toFloat() / VoiceFinder.SIZE
        const val ROWS_PER_US = SoundStretch.RATE.toDouble() / VoiceFinder.ROW / 1_000_000

        /** What the network is unsure of goes down a little: measured to leave less of the song. */
        val SURER = FloatArray(256) { (it / 255f).pow(1.5f) }
    }
}
