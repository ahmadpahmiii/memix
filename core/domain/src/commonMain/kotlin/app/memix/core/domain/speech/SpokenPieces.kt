package app.memix.core.domain.speech

import app.memix.core.domain.video.AudioPeaks
import kotlin.math.max
import kotlin.math.min

/**
 * The pieces of the file between [fromUs] and [untilUs] where something is heard, in order: the silence is left out, so there is less to read and every piece starts with a voice. A pause ends a
 * piece; where nobody pauses (music under the voice) it ends at the quietest moment before it gets too long.
 */
fun AudioPeaks.piecesWithSound(fromUs: Long, untilUs: Long): List<SoundPiece> {
    val steps = ((untilUs - fromUs) / STEP_US).toInt()
    if (steps < 1) return emptyList()
    val levels = FloatArray(steps) { peakBetween(fromUs + it * STEP_US, fromUs + (it + 1) * STEP_US) }
    val sorted = levels.sortedArray()
    val quiet = sorted[steps / 10]
    val loud = sorted[steps - 1 - steps / 20]
    if (loud < SILENCE) return emptyList()
    val line = max(quiet + VOICE_ABOVE * (loud - quiet), SILENCE)

    val pieces = mutableListOf<IntRange>()
    var first = -1
    var last = -1
    for (step in 0 until steps) {
        if (levels[step] <= line) continue
        if (first >= 0 && step - last > PAUSE_STEPS) {
            pieces += first..last
            first = step
        }
        if (first < 0) first = step
        last = step
    }
    // A steady sound is never above its own line, and is all one piece.
    pieces += if (first < 0) 0 until steps else first..last

    return pieces.flatMap { it.cutAtQuiet(levels) }.map { piece ->
        SoundPiece(max(fromUs, fromUs + piece.first * STEP_US - ROOM_US), min(untilUs, fromUs + (piece.last + 1) * STEP_US + ROOM_US))
    }.filter { it.untilUs - it.fromUs >= SHORTEST_US }
}

private fun IntRange.cutAtQuiet(levels: FloatArray): List<IntRange> {
    val pieces = mutableListOf<IntRange>()
    var from = first
    while (last - from >= LONGEST_STEPS) {
        val cut = (from + LONGEST_STEPS / 2 until from + LONGEST_STEPS).minBy { levels[it - 1] + levels[it] + levels[it + 1] }
        pieces += from until cut
        from = cut
    }
    pieces += from..last
    return pieces
}

private const val STEP_US = 50_000L
private const val PAUSE_STEPS = 10
private const val LONGEST_STEPS = 300
private const val SILENCE = 0.02f
private const val VOICE_ABOVE = 0.1f

// Soft sounds at the start and the end of a word are under the line.
private const val ROOM_US = 200_000L
private const val SHORTEST_US = 450_000L
