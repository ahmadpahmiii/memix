package app.memix.core.domain.project

import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.model.project.WordTapCatalog
import kotlin.math.min

/*
 * Tap the words (L-41, spec docs/ux/specs/L-41-tap-the-words.md): a sentence as one caption per word, all on one lane. The captions' ids say that they belong together
 * ("word-<sentence>-<place>"), so the look and the place of one word are those of its whole sentence, and tapping the same moments again replaces it. Nothing extra is saved.
 */

/**
 * Puts [words] on the video, each from its time in [startsUs] (rising, one per word) until the next. Words tapped before at the same moments make room; every other caption stays.
 * Times past the end of the video are left out.
 */
fun Project.addWords(words: List<String>, startsUs: List<Long>, sentenceId: String, measure: CaptionBlockMeasure, newTrackId: String): Project {
    val lengthUs = videoLengthUs()
    val starts = startsUs.take(words.size).filter { it in 0L..(lengthUs - WordTapCatalog.FASTEST_US) }
    if (starts.isEmpty()) return this
    val captions = starts.mapIndexed { index, startUs ->
        val endUs = if (index == starts.lastIndex) min(lengthUs, startUs + WordTapCatalog.LAST_US) else min(starts[index + 1], startUs + WordTapCatalog.LONGEST_US)
        wordCaption("$WORD_ID$sentenceId-$index", words[index], startUs, endUs - startUs, measure)
    }
    val fromUs = starts.first()
    val untilUs = captions.last().run { startUs + durationUs }
    val cleared = tappedWords().filter { it.startUs < untilUs && it.startUs + it.durationUs > fromUs }.fold(this) { project, word -> project.deleteItem(word.id) }
    // The lane that has room for the whole sentence takes its first word; the others follow it there.
    val lanes = cleared.tracks().filter { it.kind == TrackKind.TEXT && it.isFree(fromUs, untilUs) }
    val begun = cleared.withItemOnFreeLane(captions.first(), TrackKind.TEXT, lanes, newTrackId)
    val (lane, _) = begun.findItem(captions.first().id) ?: return this
    return begun.replaceTrack(lane.copy(items = lane.items + captions.drop(1)))
}

/** Every word put on the video by tapping, in this visit or an earlier one. */
fun Project.tappedWords(): List<TextItem> = tracks().filter { it.kind == TrackKind.TEXT }.flatMap { it.items }.filterIsInstance<TextItem>().filter { it.id.startsWith(WORD_ID) }

/** Without any tapped word: taking them out one by one would be a tap for each. */
fun Project.withoutTappedWords(): Project = tappedWords().fold(this) { project, word -> project.deleteItem(word.id) }

/** [item] with the other words of its sentence, or alone when it wasn't tapped. */
internal fun Project.sentenceOf(item: TextItem): List<TextItem> {
    if (!item.id.startsWith(WORD_ID)) return listOf(item)
    val sentence = item.id.substringBeforeLast('-')
    return tappedWords().filter { it.id.substringBeforeLast('-') == sentence }
}

private fun Project.wordCaption(id: String, word: String, startUs: Long, durationUs: Long, measure: CaptionBlockMeasure): TextItem {
    val style = CaptionCatalog.defaultStyle
    val width = measure.measure(word, style, canvas.widthPx, canvas.heightPx, CaptionLook.Text).widthPx
    val scale = min(WordTapCatalog.SCALE, canvas.widthPx * WordTapCatalog.MAX_WIDTH / width.coerceAtLeast(1f)).coerceAtLeast(CaptionCatalog.MIN_SCALE)
    // Fast words have no time to pop in.
    val popIn = TextAnim(TextAnimationCatalog.IN_POP, WordTapCatalog.POP_IN_US).takeIf { durationUs >= 2 * WordTapCatalog.POP_IN_US }
    return TextItem(id, startUs, durationUs, word, style, Transform(CENTER, WordTapCatalog.CENTER_Y, scale), animIn = popIn)
}

private const val WORD_ID = "word-"
private const val CENTER = 0.5f
