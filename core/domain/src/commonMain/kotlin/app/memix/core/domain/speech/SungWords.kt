package app.memix.core.domain.speech

import kotlin.coroutines.coroutineContext
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.ensureActive

/*
 * The words of a song on its voice (L-67, spec docs/ux/specs/L-67-words-on-the-voice.md). The user has the words, so nothing has to be understood, in any language: only when each is sung has to be
 * found. Every word is taken apart into beats, and all beats are laid over the voice at once, in their order, where they fit best: on the voice and not on a rest, where the voice begins anew, and
 * with a hiss (s, z, ch) where the voice hisses. A long note may hold a beat, and a singer may breathe between two words.
 */

/** One beat of a word, about a syllable. [hissesFirst] and [hissesLast]: it begins or ends with an s, z or ch. */
internal data class Beat(val word: Int, val isWordStart: Boolean, val isWordEnd: Boolean, val isLineStart: Boolean, val isLineEnd: Boolean, val hissesFirst: Boolean, val hissesLast: Boolean)

/** Why words don't land: nobody is heard, or they are more than anyone can sing in that time. */
enum class WordsMisfit { NO_VOICE, TOO_MANY }

/** Where each word begins and the last one of its line ends, as places on [VoiceLoudness]'s rows. */
internal class SungTimes(val starts: IntArray, val ends: IntArray)

/** The beats of [lines], word after word. */
internal fun beatsOf(lines: List<List<String>>): List<Beat> {
    val isEnglish = lines.flatten().let { words -> words.count { it.lowercase().trim { sign -> !sign.isLetter() } in ENGLISH } * ENGLISH_SHARE >= words.size }
    var number = -1
    return lines.flatMap { line ->
        line.flatMapIndexed { at, word ->
            number++
            val hisses = hissesOf(word.lowercase(), isEnglish)
            hisses.mapIndexed { beat, (first, last) ->
                val isEnd = beat == hisses.lastIndex
                Beat(number, beat == 0, isEnd, at == 0 && beat == 0, at == line.lastIndex && isEnd, first, last)
            }
        }
    }
}

// Per beat of a word: does it begin with a hiss, does it end with one.
private fun hissesOf(word: String, isEnglish: Boolean): List<Pair<Boolean, Boolean>> {
    if (word.any { it in DEVANAGARI }) return devanagariBeats(word).map { beat -> (beat.first() in DEVANAGARI_HISSES) to beat.drop(1).any { it in DEVANAGARI_HISSES } }
    val letters = word.filter { it.isLetterOrDigit() }
    val parts = VOWEL_BEAT.findAll(letters).map { it.value }.toMutableList()
    if (parts.isEmpty()) {
        // No vowel this file knows: a number, a letter or two ("hmm"), or another writing system. A sign of Chinese, Japanese or Korean is a beat, elsewhere about every second letter.
        val beats = when {
            letters.firstOrNull()?.let { it.isDigit() || it >= FIRST_ONE_BEAT_SIGN } == true -> letters.length
            letters.any { it > LAST_LATIN } -> letters.length / 2
            else -> 1
        }
        return List(beats.coerceAtLeast(1)) { (it == 0 && HISS.containsMatchIn(letters.take(2))) to false }
    }
    var rest = letters.substring(parts.sumOf { it.length })
    // "Take" is one beat in English and two everywhere else.
    if (isEnglish && rest.isEmpty() && parts.size > 1 && parts.last().length == 2 && parts.last().last() == 'e') rest = parts.removeAt(parts.lastIndex)
    return parts.mapIndexed { at, part ->
        val vowelAt = part.indexOfFirst { it in VOWELS }
        // The vowel after it tells what a c sounds like.
        HISS.containsMatchIn(part.take(if (part.getOrNull(vowelAt - 1) == 'c') vowelAt + 1 else vowelAt)) to (at == parts.lastIndex && HISS.containsMatchIn(rest))
    }
}

// A consonant or a full vowel begins a beat, unless the sign before it takes its vowel away; a bare consonant at the end only closes the last beat.
private fun devanagariBeats(word: String): List<String> {
    val beats = mutableListOf<String>()
    for (sign in word.filter { it in DEVANAGARI }) {
        val begins = sign in DEVANAGARI_LETTERS && beats.lastOrNull()?.last() != VOWEL_KILLER
        if (begins || beats.isEmpty()) beats += sign.toString() else beats[beats.lastIndex] += sign
    }
    if (beats.size > 1 && beats.last().all { it in DEVANAGARI_LETTERS || it == NUKTA } && beats.last().first() !in FULL_VOWELS) beats.removeAt(beats.lastIndex).let { beats[beats.lastIndex] += it }
    return beats
}

/** What the voice does at each row: is anybody singing (from surely not to surely), is it a hiss (0 to 1), and does it begin anew (0 and up). */
internal class VoiceShape(voice: VoiceLoudness) {
    val singing = DoubleArray(voice.rows)
    val hissing = DoubleArray(voice.rows)
    val begins = DoubleArray(voice.rows)

    /** How much of the whole sound is voice, 0 to 1. */
    val share: Double

    init {
        val rows = voice.rows
        val loud = DoubleArray(rows) { row -> decibels((0 until VOICE_BANDS).sumOf { voice.of(row, it).toDouble() }) }
        val top = loud.quantile(0.95)
        val split = loud.split(top)
        val strongest = (0 until rows).maxOfOrNull { row -> (0 until ONSET_BANDS).maxOf { voice.of(row, it) } } ?: 0f
        fun level(row: Int, band: Int) = decibels(voice.of(row, band) + strongest * 1e-4)
        for (row in 0 until rows) {
            singing[row] = ((loud[row] - split) / 3).coerceIn(-3.0, 3.0)
            val high = (HISS_BANDS until VoiceLoudness.BANDS).sumOf { voice.of(row, it).toDouble() }
            val low = (0 until HISS_LOW_BANDS).sumOf { voice.of(row, it).toDouble() }
            if (loud[row] > split - 12) hissing[row] = 1 / (1 + exp((decibels(low) - decibels(high)) / 3))
            if (row >= 2) begins[row] = (0 until ONSET_BANDS).sumOf { max(0.0, level(row, it) - level(row - 2, it)) }
        }
        val strong = begins.quantile(0.95) + 1e-9
        for (row in 0 until rows) begins[row] = min(1.5, begins[row] / strong)
        val voiced = (0 until rows).filter { singing[it] > 0 }
        share = voiced.sumOf { row -> (0 until VoiceLoudness.BANDS).sumOf { voice.of(row, it).toDouble() } } / voiced.sumOf { voice.of(it, VoiceLoudness.ALL).toDouble() }.coerceAtLeast(1e-9)
    }

    /** How many rows have a voice. */
    val sung: Int get() = singing.count { it > 0 }

    private fun decibels(power: Double) = 10 * log10(power + 1e-9)

    // The line between the loud and the quiet part of this sound.
    private fun DoubleArray.split(top: Double): Double {
        val levels = map { it.coerceIn(top - 45, top) }
        var line = levels.average()
        repeat(20) {
            val (above, below) = levels.partition { it >= line }
            line = ((if (above.isEmpty()) line else above.average()) + (if (below.isEmpty()) line - 10 else below.average())) / 2
        }
        return line.coerceIn(top - 24, top - 9)
    }

    private fun DoubleArray.quantile(share: Double): Double = if (isEmpty()) 0.0 else sorted()[((size - 1) * share).toInt()]

    private companion object {
        const val VOICE_BANDS = 6
        const val ONSET_BANDS = 5
        const val HISS_BANDS = 5
        const val HISS_LOW_BANDS = 4
    }
}

/**
 * Lays [beats] over the voice. Every way to do it gets points (docs/TECHNICAL_DESIGN.md, Words on the voice) and the best one is found step by step: for each beat, the best that can be had when it
 * ends at each row. Takes about a second for a song of three minutes.
 */
internal suspend fun laidOver(beats: List<Beat>, shape: VoiceShape): SungTimes {
    val rows = shape.singing.size
    // The voice up to each row, so any stretch of it is one subtraction.
    val sung = shape.singing.summed(ON_VOICE)
    val hissed = shape.hissing.summed(1.0)
    val pace = max(3.0, shape.sung.toDouble() / beats.size)
    val longest = (6 * pace).toInt().coerceIn(60, LONGEST_ROWS)
    val lengths = Array(beats.size) { ByteArray(rows + 1) }
    val rests = arrayOfNulls<ShortArray>(beats.size)
    var ends = DoubleArray(rows + 1)
    for ((at, beat) in beats.withIndex()) {
        coroutineContext.ensureActive()
        val starts = DoubleArray(rows + 1)
        if (at == 0) {
            for (row in 0..rows) starts[row] = -sung[row]
        } else if (!beat.isWordStart) {
            ends.copyInto(starts)
        } else {
            // Straight after the word before, or after a rest from the best place to stop.
            val rest = ShortArray(rows + 1).also { rests[at] = it }
            val cost = if (beat.isLineStart) 0.0 else REST_IN_LINE
            var stop = 0
            for (row in 0..rows) {
                if (ends[row] + sung[row] >= ends[stop] + sung[stop]) stop = row
                val rested = ends[stop] + sung[stop] - sung[row] - cost
                starts[row] = max(ends[row], rested)
                if (rested > ends[row] && row - stop <= Short.MAX_VALUE) rest[row] = (row - stop).toShort()
            }
        }
        for (row in 0..rows) {
            val anew = max(shape.begins.getOrElse(row) { 0.0 }, 0.8 * shape.begins.getOrElse(row + 1) { 0.0 })
            val hiss = (hissed[min(row + HISS_ROWS, rows)] - hissed[row]) / HISS_ROWS
            starts[row] += ANEW * anew + (if (beat.hissesFirst) HISS_POINTS * (hiss - 0.3) else -0.7 * HISS_POINTS * hiss) - sung[row]
        }
        val usual = pace * (if (beat.isLineEnd) 1.7 else if (beat.isWordEnd) 1.15 else 0.85)
        val best = DoubleArray(rows + 1) { NEVER }
        val length = lengths[at]
        for (long in 1..min(longest, rows)) {
            val odd = ln(long / usual) / SPREAD
            val cost = ODD_LENGTH * 0.5 * odd * odd
            for (row in long..rows) {
                val points = starts[row - long] - cost
                if (points > best[row]) {
                    best[row] = points
                    length[row] = long.toByte()
                }
            }
        }
        for (row in 0..rows) {
            best[row] += sung[row]
            if (beat.hissesLast) best[row] += HISS_POINTS * ((hissed[row] - hissed[max(0, row - HISS_ROWS)]) / HISS_ROWS - 0.3)
        }
        ends = best
    }
    // Back from the best place for the last beat to end.
    var row = (0..rows).maxBy { ends[it] + sung[it] }
    val times = SungTimes(IntArray(beats.last().word + 1), IntArray(beats.last().word + 1))
    for (at in beats.indices.reversed()) {
        val beat = beats[at]
        if (beat.isWordEnd) times.ends[beat.word] = row
        row -= lengths[at][row].toInt() and 0xFF
        if (beat.isWordStart) times.starts[beat.word] = row
        rests[at]?.let { row -= it[row] }
    }
    return times
}

private fun DoubleArray.summed(points: Double): DoubleArray = DoubleArray(size + 1).also { sums -> for (at in indices) sums[at + 1] = sums[at] + this[at] * points }

// The points: found on made-up songs in the app's five languages, measured on others (the spec has the numbers).
private const val ON_VOICE = 0.25
private const val ANEW = 1.2
private const val HISS_POINTS = 5.0
private const val REST_IN_LINE = 3.0
private const val ODD_LENGTH = 0.6
private const val SPREAD = 0.7
private const val NEVER = -1e12

/** About 90 ms. */
private const val HISS_ROWS = 4

/** The longest note a beat is held, about 3 seconds; it has to fit in a byte. */
private const val LONGEST_ROWS = 130

private const val VOWELS = "aeiouyáàâãäåæéèêëíìîïóòôõöøœúùûüýÿ"
private val VOWEL_BEAT = Regex("[^$VOWELS]*[$VOWELS]+")
private val HISS = Regex("[szxjçšž]|c[ehiy]")
private const val LAST_LATIN = '\u024F'
private const val FIRST_ONE_BEAT_SIGN = '\u2E80'
private const val ENGLISH_SHARE = 12
private val ENGLISH = setOf("the", "you", "your", "and", "my", "of", "we", "with", "i'm", "it's")

private val DEVANAGARI = '\u0900'..'\u097F'
private val FULL_VOWELS = '\u0904'..'\u0914'
private val DEVANAGARI_LETTERS = ('\u0904'..'\u0939').toSet() + ('\u0958'..'\u0961')
private const val VOWEL_KILLER = '\u094D'
private const val NUKTA = '\u093C'
private const val DEVANAGARI_HISSES = "शषसचछजझ"
