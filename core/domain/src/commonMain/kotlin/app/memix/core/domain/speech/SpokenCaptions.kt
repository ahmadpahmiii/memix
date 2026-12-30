package app.memix.core.domain.speech

import app.memix.core.model.project.SpeechCatalog
import app.memix.core.model.project.WordTapCatalog

/** A word and when it is said, in the file or on the timeline; [untilUs] is the end of the piece it was heard in, where a pause follows. */
data class SpokenWord(val text: String, val startUs: Long, val untilUs: Long)

/**
 * The words [heard] in [piece] with a time each. Where the phone tells no times, or times that can't be (not rising, or past the piece), they are spread over the piece by their length: a long word
 * takes longer to say.
 */
fun wordsOf(piece: SoundPiece, heard: Heard): List<SpokenWord> {
    val lengthUs = piece.untilUs - piece.fromUs
    val times = heard.startsUs
    val isTold = times.size == heard.words.size && times.all { it in 0L..lengthUs } && times.zipWithNext().all { (a, b) -> a <= b } && (times.size < 2 || times.last() > times.first())
    var said = 0
    val letters = heard.words.sumOf { it.length + 1 }.coerceAtLeast(1)
    return heard.words.mapIndexed { index, word ->
        val atUs = if (isTold) times[index] else lengthUs * said / letters
        said += word.length + 1
        SpokenWord(word, piece.fromUs + atUs, piece.untilUs)
    }
}

/**
 * [words] as captions, each from its own start: word by word, or [inLines] a few at a time, never over a breath or the end of a sentence. A sentence's own full stops and commas are left out, as on
 * most captions. Past [SpeechCatalog.MAX_CAPTIONS] the rest is left out.
 */
fun captionsOf(words: List<SpokenWord>, inLines: Boolean, joiner: String): List<SpokenWord> {
    val captions = mutableListOf<SpokenWord>()
    var endsHere = true
    var lastStartUs = 0L
    for (word in words.sortedBy { it.startUs }) {
        val shown = word.text.trim().trimEnd(*STOPS)
        if (shown.isEmpty()) continue
        val line = captions.lastOrNull()
        val fits = line != null && inLines && !endsHere && word.untilUs == line.untilUs &&
            line.text.length + joiner.length + shown.length <= SpeechCatalog.LINE_CHARACTERS &&
            word.startUs - line.startUs <= SpeechCatalog.LINE_US && word.startUs - lastStartUs <= SpeechCatalog.BREATH_US
        when {
            line != null && fits -> captions[captions.lastIndex] = line.copy(text = line.text + joiner + shown)
            // Two words nobody could see apart (two people at once, or a time that repeats) share their moment.
            line != null && word.startUs - line.startUs < WordTapCatalog.FASTEST_US -> captions[captions.lastIndex] = line.copy(text = line.text + joiner + shown)
            else -> captions += word.copy(text = shown)
        }
        lastStartUs = word.startUs
        endsHere = word.text.trim().lastOrNull() in SENTENCE_ENDS
    }
    return captions.take(SpeechCatalog.MAX_CAPTIONS)
}

private val STOPS = charArrayOf('.', ',', ';', ':', '。', '、', '，', '।')
private val SENTENCE_ENDS = setOf('.', '!', '?', '。', '！', '？', '।')
