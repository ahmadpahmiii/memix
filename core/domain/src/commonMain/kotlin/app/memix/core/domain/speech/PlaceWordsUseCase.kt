package app.memix.core.domain.speech

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.soundTimes
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.WordTapCatalog
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The words the user has, each on its moment in timeline time, or why they don't land. */
sealed interface PlacedWords {
    data class Placed(val captions: List<SpokenWord>) : PlacedWords
    data class Misfit(val why: WordsMisfit) : PlacedWords
}

/** Where this video has a voice the user's words can be put on, best guess first: a sound that plays through at least half the video is the song. */
fun Project.placesToPutWords(): List<SpokenIn> {
    val places = placesToListen()
    val longestUs = spokenItems(SpokenIn.VOICE).maxOfOrNull { it.durationUs } ?: 0
    return if (longestUs * 2 >= videoLengthUs()) places.sortedBy { it != SpokenIn.VOICE } else places
}

/**
 * Words on the voice (L-67): finds when each of the user's own words is sung or said in one place of a project. Nothing is changed in the project, and nothing leaves the phone. What was heard is
 * kept as long as this is, so the same sound with other words takes a moment. Main-safe.
 */
class PlaceWordsUseCase(private val videoEngine: VideoEngine) {
    private data class Part(val source: MediaRef, val fromUs: Long, val untilUs: Long)

    private val heard = mutableMapOf<Part, VoiceLoudness>()

    /** [lines] as the user wrote them, word by word ([WordTapCatalog.linesOf]). [onProgress] gets 0 to 1. */
    suspend operator fun invoke(project: Project, where: SpokenIn, lines: List<List<String>>, inLines: Boolean, onProgress: (Float) -> Unit): Outcome<PlacedWords> {
        val endUs = project.videoLengthUs()
        val items = project.sungItems(where).filter { it.startUs < endUs }
        val parts = items.mapNotNull { it.part(endUs) }.distinct()
        val allUs = parts.sumOf { it.untilUs - it.fromUs }.coerceAtLeast(1)
        var doneUs = 0L
        for (part in parts) {
            val lengthUs = part.untilUs - part.fromUs
            if (part !in heard) when (val voice = videoEngine.voiceLoudness(part.source, part.fromUs, part.untilUs) { onProgress((doneUs + it * lengthUs) / allUs) }) {
                is Outcome.Success -> heard[part] = voice.value
                is Outcome.Failure -> return voice
            }
            doneUs += lengthUs
        }
        return withContext(Dispatchers.Default) { Outcome.Success(placed(items, endUs, lines, inLines)) }
    }

    private suspend fun placed(items: List<TimelineItem>, endUs: Long, lines: List<List<String>>, inLines: Boolean): PlacedWords {
        val fromUs = items.minOfOrNull { it.startUs } ?: return PlacedWords.Misfit(WordsMisfit.NO_VOICE)
        val shape = VoiceShape(onTimeline(items, fromUs, endUs))
        if (shape.share < LEAST_SHARE || shape.sung < LEAST_ROWS) return PlacedWords.Misfit(WordsMisfit.NO_VOICE)
        val beats = beatsOf(lines)
        if (beats.size * FASTEST_BEAT_ROWS > shape.sung) return PlacedWords.Misfit(WordsMisfit.TOO_MANY)
        val times = laidOver(beats, shape)
        fun timeOf(row: Int) = fromUs + (row * VoiceLoudness.ROW_US).roundToLong()
        var first = 0
        val words = lines.flatMap { line ->
            // The same end for a whole line keeps it apart from the next one, and lets it go when its last note does.
            val untilUs = timeOf(times.ends[first + line.lastIndex]) + STAYS_US
            line.mapIndexed { at, word -> SpokenWord(word, (timeOf(times.starts[first + at]) - EARLY_US).coerceAtLeast(0), untilUs) }.also { first += line.size }
        }
        return PlacedWords.Placed(captionsOf(words, inLines, " "))
    }

    // The voices of all items on one time line, whatever their files and speeds; where nothing plays it is silent.
    private fun onTimeline(items: List<TimelineItem>, fromUs: Long, endUs: Long): VoiceLoudness {
        val rows = ((items.maxOf { minOf(it.startUs + it.durationUs, endUs) } - fromUs) / VoiceLoudness.ROW_US).toInt() + 1
        val power = FloatArray(rows * VoiceLoudness.COLUMNS)
        for (item in items) {
            val part = item.part(endUs) ?: continue
            val voice = heard[part] ?: continue
            val sourceAt = item.soundTimes() ?: continue
            val first = ((item.startUs - fromUs) / VoiceLoudness.ROW_US).roundToInt()
            for (row in first..minOf(rows - 1, first + (item.durationUs / VoiceLoudness.ROW_US).toInt())) {
                val offsetUs = ((row - first) * VoiceLoudness.ROW_US).roundToLong().coerceAtMost(item.durationUs)
                val from = ((sourceAt(offsetUs) - part.fromUs) / VoiceLoudness.ROW_US).roundToInt().coerceIn(0, voice.rows - 1)
                for (column in 0 until VoiceLoudness.COLUMNS) power[row * VoiceLoudness.COLUMNS + column] += voice.of(from, column)
            }
        }
        return VoiceLoudness(power)
    }

    // Of a long song under a short video only what is heard.
    private fun TimelineItem.part(endUs: Long): Part? {
        val source = (this as? AudioClip)?.source ?: (this as? MediaClip)?.source ?: return null
        val sourceAt = soundTimes() ?: return null
        return Part(source, sourceAt(0), sourceAt(minOf(durationUs, endUs - startUs)))
    }

    // On the audio lanes the song is the longest sound; a meme sound over it is somebody else's voice. A recorded voice may have been recorded in several takes.
    private fun Project.sungItems(where: SpokenIn): List<TimelineItem> {
        val items = spokenItems(where)
        if (where != SpokenIn.VOICE) return items
        val sounds = items.filterIsInstance<AudioClip>()
        val longest = sounds.groupBy { it.source }.maxByOrNull { (_, clips) -> clips.sumOf { it.durationUs } }?.key ?: return items
        return sounds.filter { it.source == longest || (longest.origin == MediaOrigin.Recording && it.source.origin == MediaOrigin.Recording) }
    }

    private companion object {
        /** With less voice than this in the sound, it is only music. */
        const val LEAST_SHARE = 0.05

        /** Half a second of voice. */
        const val LEAST_ROWS = 21

        /** About 14 beats a second: nobody is faster. */
        const val FASTEST_BEAT_ROWS = 3

        /** A word is found a little late, and one that shows a little early reads as on time. */
        const val EARLY_US = 50_000L

        /** How long a line stays after its last note. */
        const val STAYS_US = 200_000L
    }
}
