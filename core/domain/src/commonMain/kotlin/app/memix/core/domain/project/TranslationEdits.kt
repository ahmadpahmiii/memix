package app.memix.core.domain.project

import app.memix.core.domain.translate.CaptionTranslation
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Captions in a second language (L-63, spec docs/ux/specs/L-63-second-language.md). A translation is an ordinary caption; its id says that it is one ("trans-<run>_<what it belongs to>-<place>"),
 * so translating again replaces it, and the look and the place of one line are those of all lines under the same sentence. Nothing extra is saved.
 */

/** Every caption that is a translation of another. */
fun Project.translatedCaptions(): List<TextItem> = captions().filter { it.isTranslation() }

fun Project.withoutTranslations(): Project = translatedCaptions().fold(this) { project, caption -> project.deleteItem(caption.id) }

/**
 * The captions that can be translated, in stretches that are translated together: a word or a short line alone says too little. Words and lines of one sentence (tapped or written down) go together
 * until a pause, the end of a sentence or [STRETCH_CHARACTERS]; every other caption stands alone. Numbers and signs alone stay as they are.
 */
fun Project.captionStretches(): List<List<TextItem>> =
    stretchesOf(captions().filterNot { it.isTranslation() }).filter { stretch -> stretch.any { caption -> caption.text.any { it.isLetter() } } }.sortedBy { it.first().startUs }

/** [captions] in the stretches of [captionStretches], in no order. */
internal fun stretchesOf(captions: List<TextItem>): List<List<TextItem>> {
    val stretches = mutableListOf<List<TextItem>>()
    val sentences = captions.filterNot { it.text.isBlank() }.sortedBy { it.startUs }.groupBy { it.sentenceId() ?: it.id }
    for (sentence in sentences.values) {
        var stretch = listOf(sentence.first())
        for (caption in sentence.drop(1)) {
            val last = stretch.last()
            val goesOn = caption.startUs - (last.startUs + last.durationUs) < PAUSE_US && last.text.last() !in SENTENCE_ENDS && stretch.sumOf { it.text.length + 1 } + caption.text.length <= STRETCH_CHARACTERS
            if (!goesOn) stretches += stretch
            stretch = if (goesOn) stretch + caption else listOf(caption)
        }
        stretches += stretch
    }
    return stretches
}

/** What [addTranslations] made: the captions [itemIds] in the other language. */
class TranslationLanding(val project: Project, val itemIds: List<String>)

/**
 * Puts [translations] on the video: [isUnder] each caption, smaller, or in its place. A long one is cut into lines that take turns while its captions show; [joiner] is what the language has
 * between its words. Translations from before go away.
 */
fun Project.addTranslations(translations: List<CaptionTranslation>, isUnder: Boolean, joiner: String, measure: CaptionBlockMeasure, newId: () -> String): TranslationLanding {
    val run = newId()
    val landed = mutableListOf<String>()
    var edited = withoutTranslations()
    translations.groupBy { translation -> translation.captions.first().let { it.sentenceId() ?: it.id } }.values.forEachIndexed { index, parts ->
        val first = parts.first().captions.first()
        if (!isUnder && first.sentenceId() == null) {
            edited = edited.saying(first, parts.first().text, measure)
            landed += first.id
            return@forEachIndexed
        }
        val sentence = if (isUnder) "$TRANSLATION_ID${run}_$index" else checkNotNull(first.sentenceId())
        val lines = parts.flatMap { it.linesOf(joiner, isWhole = first.sentenceId() == null) }
        val place = if (isUnder) edited.placeUnder(parts.flatMap { it.captions }, lines, measure) else { line, at -> edited.placeInstead(first, line.text, at, measure) }
        if (!isUnder) edited = parts.flatMap { it.captions }.fold(edited) { project, caption -> project.deleteItem(caption.id) }
        for ((number, line) in lines.withIndex()) {
            val caption = first.copy(
                id = "$sentence-$number", startUs = line.startUs, durationUs = line.durationUs, text = line.text, transform = place(line, first.transform),
                // A caption that moves has its translation move along; the words of a sentence share one place.
                keyframes = if (first.sentenceId() == null) first.keyframes.map { it.at(place(line, it.look.transform)) } else emptyList(),
                style = if (isUnder) first.style.copy(curve = 0f) else first.style,
            )
            landed += caption.id
            edited = edited.withItemOnFreeLane(caption, TrackKind.TEXT, edited.tracks().filter { it.kind == TrackKind.TEXT }, newId())
        }
    }
    return TranslationLanding(edited, landed)
}

private class Line(val text: String, val startUs: Long, val durationUs: Long)

// The translation in turns of about LINE_CHARACTERS, each as long on screen as it is long to read.
private fun CaptionTranslation.linesOf(joiner: String, isWhole: Boolean): List<Line> {
    val fromUs = captions.first().startUs
    val lengthUs = captions.last().run { startUs + durationUs } - fromUs
    val perLine = if (joiner.isEmpty()) LINE_CHARACTERS / 2 else LINE_CHARACTERS
    val count = if (isWhole) 1 else min((text.length + perLine - 1) / perLine, (lengthUs / SHORTEST_LINE_US).toInt()).coerceAtLeast(1)
    val turns = text.cutInto(count, joiner)
    val all = turns.sumOf { it.length }.coerceAtLeast(1)
    var before = 0
    return turns.map { turn ->
        val startUs = fromUs + lengthUs * before / all
        before += turn.length
        Line(turn, startUs, fromUs + lengthUs * before / all - startUs)
    }
}

private fun String.cutInto(count: Int, joiner: String): List<String> {
    if (count == 1) return listOf(this)
    val lines = mutableListOf(StringBuilder())
    for (part in if (joiner.isEmpty()) letters() else split(' ')) {
        val line = lines.last()
        // A line ends where it comes closest to its share.
        if (lines.size < count && line.isNotEmpty() && line.length + part.length / 2 >= length / count) lines += StringBuilder(part) else line.append(if (line.isEmpty()) "" else joiner).append(part)
    }
    return lines.map { it.toString().trim() }.filter { it.isNotEmpty() }
}

// One letter with its marks, or a whole word in Latin letters, for writing without spaces.
private fun String.letters(): List<String> {
    val letters = mutableListOf<String>()
    for (char in this) {
        val before = letters.lastOrNull()?.last()
        val belongs = before != null && (char.isLowSurrogate() || char == JOINS || before == JOINS || char.category in MARKS || (char in LATIN && before in LATIN))
        if (belongs) letters[letters.lastIndex] = letters.last() + char else letters += char.toString()
    }
    return letters
}

// Right under the captions, turned as they are; above them where there is no room below. The place of a line for each place of its caption.
private fun Project.placeUnder(captions: List<TextItem>, lines: List<Line>, measure: CaptionBlockMeasure): (Line, Transform) -> Transform {
    val first = captions.first()
    val place = first.transform
    val scales = lines.associateWith { fittingScale(it.text, first, place.scale * UNDER_SCALE, measure) }
    val half = captions.maxOf { heightOf(it.text, first, measure) } * place.scale / 2 + GAP * min(canvas.widthPx, canvas.heightPx)
    val tallest = lines.maxOf { heightOf(it.text, first, measure) * scales.getValue(it) }
    val center = place.centerY * canvas.heightPx
    val isBelow = center + half + tallest <= canvas.heightPx || center - half - tallest < 0
    return { line, at ->
        val scale = scales.getValue(line)
        val zoom = at.scale / place.scale
        val away = (half + heightOf(line.text, first, measure) * scale / 2) * zoom * if (isBelow) 1 else -1
        val angle = at.rotationDegrees * PI / 180
        Transform(at.centerX - (sin(angle) * away / canvas.widthPx).toFloat(), at.centerY + (cos(angle) * away / canvas.heightPx).toFloat(), scale * zoom, at.rotationDegrees)
    }
}

// Where the caption was; moved in when the longer text would stick out at the top or the bottom.
private fun Project.placeInstead(caption: TextItem, text: String, at: Transform, measure: CaptionBlockMeasure): Transform {
    val scale = fittingScale(text, caption, at.scale, measure)
    val half = heightOf(text, caption, measure) * scale / canvas.heightPx / 2
    return at.copy(centerY = if (half < 0.5f) at.centerY.coerceIn(half, 1 - half) else 0.5f, scale = scale)
}

// Not wider than the video: another language may need more letters.
private fun Project.fittingScale(text: String, like: TextItem, scale: Float, measure: CaptionBlockMeasure): Float {
    val width = measure.measure(text, like.style, canvas.widthPx, canvas.heightPx, CaptionLook.Text).widthPx
    return min(scale, canvas.widthPx * WIDEST / width.coerceAtLeast(1f)).coerceAtLeast(CaptionCatalog.MIN_SCALE)
}

private fun Project.heightOf(text: String, like: TextItem, measure: CaptionBlockMeasure): Float = measure.measure(text, like.style, canvas.widthPx, canvas.heightPx, CaptionLook.Text).heightPx

private fun Project.saying(caption: TextItem, text: String, measure: CaptionBlockMeasure): Project {
    val said = caption.copy(
        text = text, transform = placeInstead(caption, text, caption.transform, measure),
        keyframes = caption.keyframes.map { it.at(placeInstead(caption, text, it.look.transform, measure)) },
    )
    return withTracks(tracks().map { track -> if (track.kind == TrackKind.TEXT) track.copy(items = track.items.map { if (it.id == caption.id) said else it }) else track })
}

private fun Keyframe.at(place: Transform): Keyframe = copy(look = look.copy(centerX = place.centerX, centerY = place.centerY, scale = place.scale, rotationDegrees = place.rotationDegrees))

private const val STRETCH_CHARACTERS = 90
private const val PAUSE_US = 300_000L
private val SENTENCE_ENDS = setOf('!', '?', '！', '？')

/** Two rows of a translation at its usual size. */
private const val LINE_CHARACTERS = 42
private const val SHORTEST_LINE_US = 800_000L
private const val UNDER_SCALE = 0.65f
private const val GAP = 0.01f
private const val WIDEST = 0.9f
private const val JOINS = '\u200D'
private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)
private val LATIN = '!'..'~'
