package app.memix.core.domain.project

import app.memix.core.domain.speech.SpokenIn
import app.memix.core.domain.speech.SpokenWord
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
 * Times past the end of the video are left out. [untilUs]: the end of each word's sentence where that is known (auto captions, L-56), so it doesn't stay through the pause after it.
 */
fun Project.addWords(words: List<String>, startsUs: List<Long>, sentenceId: String, measure: CaptionBlockMeasure, newTrackId: String, untilUs: List<Long> = emptyList()): Project {
    val lengthUs = videoLengthUs()
    val starts = startsUs.take(words.size).filter { it in 0L..(lengthUs - WordTapCatalog.FASTEST_US) }
    if (starts.isEmpty()) return this
    val captions = starts.mapIndexed { index, startUs ->
        val nextUs = starts.getOrNull(index + 1) ?: lengthUs
        val quietUs = untilUs.getOrNull(index)?.coerceAtLeast(startUs + WordTapCatalog.SHORTEST_US) ?: if (index == starts.lastIndex) startUs + WordTapCatalog.LAST_US else nextUs
        val endUs = minOf(nextUs, quietUs, startUs + WordTapCatalog.LONGEST_US)
        wordCaption("$WORD_ID$sentenceId-$index", words[index], startUs, endUs - startUs, measure)
    }
    val fromUs = starts.first()
    val endUs = captions.last().run { startUs + durationUs }
    val cleared = wordCaptions().filter { it.startUs < endUs && it.startUs + it.durationUs > fromUs }.fold(this) { project, word -> project.deleteItem(word.id) }
    // The lane that has room for the whole sentence takes its first word; the others follow it there.
    val lanes = cleared.tracks().filter { it.kind == TrackKind.TEXT && it.isFree(fromUs, endUs) }
    val begun = cleared.withItemOnFreeLane(captions.first(), TrackKind.TEXT, lanes, newTrackId)
    val (lane, _) = begun.findItem(captions.first().id) ?: return this
    return begun.replaceTrack(lane.copy(items = lane.items + captions.drop(1)))
}

/** Puts the user's own words, found on the voice as [captions] (L-67), on the video in the way of [addWords]; the ones found before go away. [id] is new for every time. */
fun Project.addSungWords(captions: List<SpokenWord>, id: String, measure: CaptionBlockMeasure, newTrackId: String): Project =
    wordCaptions().filter { it.id.startsWith(WORD_ID + SUNG) }.fold(this) { project, word -> project.deleteItem(word.id) }
        .addWords(captions.map { it.text }, captions.map { it.startUs }, SUNG + id, measure, newTrackId, captions.map { it.untilUs })

/** Every word the user wrote and put on the video, by tapping or on the voice (L-67), in this visit or an earlier one. */
fun Project.tappedWords(): List<TextItem> = wordCaptions().filterNot { it.id.startsWith(WRITTEN_ID) }

/** Without any tapped word: taking them out one by one would be a tap for each. */
fun Project.withoutTappedWords(): Project = tappedWords().fold(this) { project, word -> project.deleteItem(word.id) }

/** The captions the phone wrote down (auto captions, L-56), those for [where] only or all of them. */
fun Project.writtenCaptions(where: SpokenIn? = null): List<TextItem> = (if (where == null) WRITTEN_ID else WRITTEN_ID + where.name).let { start -> wordCaptions().filter { it.id.startsWith(start) } }

fun Project.withoutWrittenCaptions(where: SpokenIn? = null): Project = writtenCaptions(where).fold(this) { project, caption -> project.deleteItem(caption.id) }

/** Puts [captions], written down from [where], on the video in the way of [addWords]; what was written for the same place before goes away. [id] is new for every time. */
fun Project.addWrittenCaptions(captions: List<SpokenWord>, where: SpokenIn, id: String, measure: CaptionBlockMeasure, newTrackId: String): Project =
    withoutWrittenCaptions(where).addWords(captions.map { it.text }, captions.map { it.startUs }, "$WRITTEN${where.name}_$id", measure, newTrackId, captions.map { it.untilUs })

private fun Project.wordCaptions(): List<TextItem> = captions().filter { it.id.startsWith(WORD_ID) }

internal fun Project.captions(): List<TextItem> = tracks().filter { it.kind == TrackKind.TEXT }.flatMap { it.items }.filterIsInstance<TextItem>()

/** The id that the words or lines of one sentence share, those of a translation (L-63) too; null for every other caption. */
internal fun TextItem.sentenceId(): String? = if (id.startsWith(WORD_ID) || isTranslation()) id.substringBeforeLast('-') else null

internal fun TextItem.isTranslation(): Boolean = id.startsWith(TRANSLATION_ID)

/** [item] with the other words of its sentence, or alone when it wasn't tapped, written down or translated. */
internal fun Project.sentenceOf(item: TextItem): List<TextItem> {
    val sentence = item.sentenceId() ?: return listOf(item)
    return captions().filter { it.sentenceId() == sentence }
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
internal const val TRANSLATION_ID = "trans-"

// A place's name has no "_" or "-", so the ids of one place never begin like another's.
private const val WRITTEN = "auto_"
private const val WRITTEN_ID = WORD_ID + WRITTEN
private const val SUNG = "sung_"
private const val CENTER = 0.5f
