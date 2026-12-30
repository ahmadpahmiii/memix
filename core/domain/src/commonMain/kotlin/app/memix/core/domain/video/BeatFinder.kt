package app.memix.core.domain.video

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds the beat of a stretch of music (L-45). [strikes] says how hard something is struck in each [BEAT_STEP_US] of it ([AudioPeaks.strikeBetween]); the answer is the step of
 * every beat, in order, or null when nothing keeps time. First the length that repeats best, from 60 to 200 beats a minute; then the row of beats that lands on the hardest
 * strikes while staying near that length, so it follows a song that speeds up a little (after Ellis, "Beat Tracking by Dynamic Programming", 2007). Slow for a long song: call it
 * off the main thread.
 */
fun findBeats(strikes: FloatArray): IntArray? {
    if (strikes.size < MIN_STEPS) return null
    val accents = accentsOf(strikes) ?: return null
    val period = periodOf(accents) ?: return null
    return rowOfBeats(accents, period).withoutSilentEnds(accents).takeIf { it.size >= MIN_BEATS }
}

/** One step of [findBeats]. */
const val BEAT_STEP_US = 10_000L

// What stands out from the second around it, evened out to one strength: a loud chorus and a quiet verse count the same.
private fun accentsOf(strikes: FloatArray): FloatArray? {
    val sums = FloatArray(strikes.size + 1)
    for (i in strikes.indices) sums[i + 1] = sums[i] + strikes[i]
    val accents = FloatArray(strikes.size) { i ->
        val from = max(0, i - AROUND)
        val to = min(strikes.size, i + AROUND + 1)
        max(0f, strikes[i] - (sums[to] - sums[from]) / (to - from))
    }
    val strength = sqrt(accents.sumOf { (it * it).toDouble() } / accents.size).toFloat()
    if (strength < SILENCE) return null
    for (i in accents.indices) accents[i] = min(accents[i] / strength, STRONGEST)
    return accents
}

/** The length of a beat in steps, with a fraction; null when no length repeats. */
private fun periodOf(accents: FloatArray): Float? {
    val echoes = Echoes(accents)
    var best = 0f
    var bestScore = 0f
    // A quarter of a step at a time: eight beats of a rounded length would miss the eighth beat.
    for (quarters in SHORTEST * 4..LONGEST * 4) {
        val period = quarters / 4f
        val octaves = log2(period / USUAL) / PREFERENCE
        // One bar and two bars tell a beat from three quarters of one, which repeats for a moment too.
        val score = (echoes.near(period) + 0.5f * echoes.near(period * 2) + echoes.near(period * 4) + echoes.near(period * 8)) * exp(-0.5f * octaves * octaves)
        if (score > bestScore) {
            bestScore = score
            best = period
        }
    }
    if (bestScore == 0f) return null
    val steadiness = max(echoes.near(best), max(echoes.near(best * 2), echoes.near(best * 4)))
    return if (steadiness < STEADY) null else echoes.sharpen(best)
}

/** How much a sound repeats itself after a number of steps, 0 (not at all) to 1 (exactly). */
private class Echoes(accents: FloatArray) {
    private val levels: FloatArray
    private val whole: Float
    private val known = FloatArray(LONGEST * 8 + 2) { Float.NaN }

    init {
        // Two hits a hundredth of a second apart still count as the same moment.
        val soft = FloatArray(accents.size) { i -> accents[i] + 0.5f * (accents.getOrElse(i - 1) { 0f } + accents.getOrElse(i + 1) { 0f }) }
        val average = soft.average().toFloat()
        levels = FloatArray(soft.size) { soft[it] - average }
        whole = sum(0)
    }

    private fun sum(steps: Int): Float {
        var sum = 0f
        for (i in steps until levels.size) sum += levels[i] * levels[i - steps]
        return sum / (levels.size - steps)
    }

    // The last quarter of the sound is too little to compare with.
    fun after(steps: Int): Float {
        if (steps > levels.size * 3 / 4) return 0f
        if (known[steps].isNaN()) known[steps] = sum(steps) / whole
        return known[steps]
    }

    fun near(steps: Float): Float {
        val middle = steps.roundToInt()
        return max(after(middle), max(after(middle - 1), after(middle + 1)))
    }

    /** [period] read off two, four and eight beats, where a tenth of a step shows. */
    fun sharpen(period: Float): Float {
        var sharp = period
        for (beats in intArrayOf(2, 4, 8)) {
            val middle = (sharp * beats).roundToInt()
            val reach = beats / 2
            if (middle + reach + 1 > min(levels.size / 2, known.lastIndex)) break
            val peak = (middle - reach..middle + reach).maxBy(::after)
            val before = after(peak - 1)
            val next = after(peak + 1)
            val bend = before - 2 * after(peak) + next
            sharp = (peak + if (bend < 0f) (0.5f * (before - next) / bend).coerceIn(-0.5f, 0.5f) else 0f) / beats
        }
        return sharp
    }
}

private fun rowOfBeats(accents: FloatArray, period: Float): IntArray {
    val nearest = (period / 2).roundToInt()
    val farthest = (period * 2).roundToInt()
    // What a gap of that many steps costs: nothing for exactly one beat.
    val costs = FloatArray(farthest + 1) { gap ->
        val off = ln(max(gap, 1) / period)
        STEADINESS * off * off
    }
    val scores = FloatArray(accents.size)
    val previous = IntArray(accents.size) { NONE }
    for (i in accents.indices) {
        var best = 0f
        for (gap in nearest..min(farthest, i)) {
            val score = scores[i - gap] - costs[gap]
            if (score > best) {
                best = score
                previous[i] = i - gap
            }
        }
        scores[i] = accents[i] + best
    }
    var beat = (max(0, accents.size - farthest) until accents.size).maxBy { scores[it] }
    val beats = ArrayList<Int>()
    while (beat != NONE) {
        beats += beat
        beat = previous[beat]
    }
    return beats.asReversed().toIntArray()
}

// The row goes on through a silent start or end; beats nobody hears are left out.
private fun IntArray.withoutSilentEnds(accents: FloatArray): IntArray {
    val hits = map { beat -> (max(0, beat - 1)..min(accents.lastIndex, beat + 1)).maxOf { accents[it] } }
    val heard = hits.average() * HEARD
    val first = hits.indexOfFirst { it >= heard }
    return if (first < 0) IntArray(0) else copyOfRange(first, hits.indexOfLast { it >= heard } + 1)
}

private const val NONE = -1

/** Three seconds of music at least, and four beats in it. */
private const val MIN_STEPS = 300
private const val MIN_BEATS = 4

/** Half a second to each side. */
private const val AROUND = 50
private const val SILENCE = 0.002f

/** One huge bang counts no more than this many usual hits. */
private const val STRONGEST = 4f

/** 200, 60 and 120 beats a minute, in steps. */
private const val SHORTEST = 30
private const val LONGEST = 100
private const val USUAL = 50f

/** How far from the usual tempo a song may be before that counts against it, in octaves. */
private const val PREFERENCE = 0.9f

/** Below this nothing keeps time: noise, talk and loose hits stay under it, songs with drums are well over. */
private const val STEADY = 0.12f

/** How stiffly the beats keep their distance. */
private const val STEADINESS = 100f

/** A beat at either end this much weaker than the usual one is silence. */
private const val HEARD = 0.3
