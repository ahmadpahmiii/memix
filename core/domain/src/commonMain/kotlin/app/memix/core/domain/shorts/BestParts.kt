package app.memix.core.domain.shorts

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.OriginalSound
import app.memix.core.domain.project.originalSoundOf
import app.memix.core.domain.project.soundFileOf
import app.memix.core.domain.project.soundTimes
import app.memix.core.domain.project.tracks
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.Project
import app.memix.core.model.project.SpeedCatalog
import app.memix.core.model.project.TimelineItem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** How long the parts are that [bestParts] looks for; they end at a pause, so a little shorter or longer. */
enum class PartLength(val aboutUs: Long, val eventValue: String) {
    SHORT(15_000_000L, "15s"),
    MEDIUM(30_000_000L, "30s"),
    LONG(60_000_000L, "60s");

    /** Whether a video this long has at least two of them. */
    fun fits(videoLengthUs: Long): Boolean = aboutUs * 2 <= videoLengthUs
}

/** A part of the video that stands on its own, in timeline time. */
data class BestPart(val startUs: Long, val endUs: Long) {
    val lengthUs: Long get() = endUs - startUs
}

/** The shortest video worth looking for parts in: two of the shortest ones. */
const val SHORTEST_LONG_VIDEO_US = 30_000_000L

/** How many parts are offered at most. */
const val MAX_PARTS = 6

/**
 * Listens to what people say and do in a video (L-65): the sound of its clips and overlays, sound taken off a clip, and voiceovers, never a song or a meme sound. Gives the loudest moment of
 * each step for [bestParts], or null when none of it has a sound. Heavy: call it off the main thread.
 */
class ListenForPartsUseCase(private val videoEngine: VideoEngine) {
    suspend operator fun invoke(project: Project): FloatArray? {
        val levels = FloatArray((project.videoLengthUs() / PART_STEP_US).toInt())
        var isHeard = false
        for (item in project.tracks().flatMap { it.items }.filter { project.isOfPeople(it) }) {
            val peaks = (project.soundFileOf(item.id)?.let { videoEngine.waveform(it) } as? Outcome.Success)?.value ?: continue
            val sourceAt = item.soundTimes() ?: continue
            isHeard = true
            val first = (item.startUs / PART_STEP_US).toInt()
            for (step in first until min(levels.size, first + (item.durationUs / PART_STEP_US).toInt())) {
                val offsetUs = (step - first) * PART_STEP_US
                val from = sourceAt(offsetUs)
                val until = sourceAt(offsetUs + PART_STEP_US)
                levels[step] = max(levels[step], peaks.peakBetween(min(from, until), max(from, until)))
            }
        }
        return levels.takeIf { isHeard }
    }

    private fun Project.isOfPeople(item: TimelineItem): Boolean = when (item) {
        is MediaClip -> originalSoundOf(item.id) == OriginalSound.PLAYS && !SpeedCatalog.silences(item)
        is AudioClip -> item.source.origin == MediaOrigin.Recording || item.source.kind == MediaKind.VIDEO
        else -> false
    }
}

/**
 * The parts of a video worth a short clip of their own, in the order they come in; none overlap. [levels] is the loudest moment of each [PART_STEP_US]. Every part starts and ends at a pause,
 * so nobody is cut off in a sentence, and is scored by what a viewer stays for: a lively moment, above all near the end (a laugh after the joke), a quick start, and little silence.
 */
fun bestParts(levels: FloatArray, length: PartLength): List<BestPart> {
    val heard = heardIn(levels) ?: return emptyList()
    val about = (length.aboutUs / PART_STEP_US).toInt()
    val allowed = (about * SHORTEST_SHARE).toInt()..(about * LONGEST_SHARE).toInt()
    val tried = heard.starts.flatMap { from -> heard.ends.filter { it - from in allowed }.map { until -> from..until to heard.score(from, until, about) } }
    val picked = mutableListOf<IntRange>()
    for ((part, _) in tried.sortedByDescending { it.second }) {
        if (picked.none { part.first < it.last && it.first < part.last }) picked += part
        if (picked.size == MAX_PARTS) break
    }
    return picked.sortedBy { it.first }.map { part ->
        // A breath before and after, as long as it is quiet there.
        val from = max(part.first - ROOM_BEFORE, 0)
        val until = min(part.last + ROOM_AFTER, levels.size)
        BestPart(from * PART_STEP_US, until * PART_STEP_US)
    }.withoutOverlap()
}

private fun List<BestPart>.withoutOverlap(): List<BestPart> = mapIndexed { index, part ->
    val nextUs = getOrNull(index + 1)?.startUs ?: Long.MAX_VALUE
    if (part.endUs > nextUs) part.copy(endUs = nextUs) else part
}

// What was heard: how lively each step is (0: as always or less, 1: the liveliest), where it is silent, and where a part may start and end.
private class Heard(val lively: FloatArray, val sounds: BooleanArray, val starts: List<Int>, val ends: List<Int>) {
    private val moments = FloatArray(lively.size) { step -> lively.average(max(0, step - MOMENT / 2), min(lively.size, step + MOMENT / 2)) }

    fun score(from: Int, until: Int, about: Int): Float {
        val landingFrom = until - (until - from) / 3
        val moment = (from until until).maxOf { moments[it] }
        val landing = (landingFrom until until).maxOf { moments[it] }
        val talking = (from until until).count { sounds[it] }.toFloat() / (until - from)
        val restAfter = (until until min(sounds.size, until + REST)).count { !sounds[it] }.toFloat() / REST
        val offLength = abs(until - from - about).toFloat() / about
        return moment + LANDING * landing + ALL * lively.average(from, until) + HOOK * lively.average(from, from + MOMENT) + TALKING * talking + ENDS * restAfter - OFF_LENGTH * offLength
    }
}

private fun FloatArray.average(from: Int, until: Int): Float {
    var sum = 0f
    for (step in from until until) sum += this[step]
    return sum / max(1, until - from)
}

private fun heardIn(levels: FloatArray): Heard? {
    if (levels.isEmpty()) return null
    val sorted = levels.sortedArray()
    val quiet = sorted[sorted.size / 10]
    val loud = sorted[(sorted.size - 1) * 19 / 20]
    if (loud < SILENCE) return null
    val line = max(quiet + SOUND_ABOVE * (loud - quiet), SILENCE)
    val sounds = BooleanArray(levels.size) { levels[it] > line }
    val normal = sorted[sorted.size - 1 - sounds.count { it } / 2]
    val top = max(sorted[(sorted.size - 1) * 98 / 100], normal + LEAST_RISE)
    val lively = FloatArray(levels.size) { ((levels[it] - normal) / (top - normal)).coerceIn(0f, 1f) }

    val starts = mutableListOf<Int>()
    val ends = mutableListOf<Int>()
    for ((from, until) in stretchesOfSound(sounds)) {
        starts += from
        // Nobody pauses for a long time (music, a crowd): the quietest moment will do.
        var at = from
        while (until - at > LONGEST_STRETCH) {
            val cut = (at + LONGEST_STRETCH / 2 until at + LONGEST_STRETCH).minBy { levels[it] }
            ends += cut
            starts += cut
            at = cut
        }
        ends += until
    }
    return Heard(lively, sounds, starts, ends)
}

// Where it isn't silent, short pauses within a sentence left out: from and until of each.
private fun stretchesOfSound(sounds: BooleanArray): List<Pair<Int, Int>> {
    val stretches = mutableListOf<Pair<Int, Int>>()
    var first = -1
    var last = -1
    for (step in sounds.indices) {
        if (!sounds[step]) continue
        if (first >= 0 && step - last > PAUSE) {
            stretches += first to last + 1
            first = step
        }
        if (first < 0) first = step
        last = step
    }
    if (first >= 0) stretches += first to last + 1
    return stretches
}

/** How long each of the levels is that [bestParts] goes by. */
const val PART_STEP_US = 100_000L

private const val SHORTEST_SHARE = 0.6f
private const val LONGEST_SHARE = 1.25f
private const val SILENCE = 0.02f
private const val SOUND_ABOVE = 0.15f
private const val LEAST_RISE = 0.05f

// In steps of a tenth of a second.
private const val PAUSE = 4
private const val LONGEST_STRETCH = 80
private const val MOMENT = 20
private const val REST = 10
private const val ROOM_BEFORE = 1
private const val ROOM_AFTER = 3

// What counts how much, next to the liveliest moment itself.
private const val LANDING = 0.7f
private const val ALL = 0.5f
private const val HOOK = 0.4f
private const val TALKING = 0.6f
private const val ENDS = 0.3f
private const val OFF_LENGTH = 0.3f
