package app.memix.core.domain.project

import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Project
import app.memix.core.model.project.TransitionCatalog
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

/*
 * Auto cut (L-52, spec docs/ux/specs/L-52-auto-cut.md): the main clips in the order they are in, each cut to a few beats of one song. The result is ordinary clips, transitions and a trimmed
 * sound; nothing extra is saved.
 */

/** About how long each clip plays ([clipUs]): the cut itself is on the beat nearest to it, so a song found at double or half its speed gives the same video. */
enum class CutPace(val eventValue: String, val clipUs: Long) { SLOW("slow", 3_000_000L), NORMAL("normal", 1_600_000L), FAST("fast", 800_000L) }

/** What the user chooses about an Auto cut; [transitionId] null: plain cuts. [keepsOwnSound]: the videos are heard under the song. */
data class AutoCut(val pace: CutPace = CutPace.NORMAL, val transitionId: String? = "zoom_through", val keepsOwnSound: Boolean = false)

/** The sound to cut to and its beats, counted from its start and up to the end of its file; none when nothing keeps time in it. */
class CutSong(val soundId: String, val beatsUs: List<Long>)

/** The main clips cut to the beat of [song] as [how] says. The song starts with the video and ends with it. A clip keeps its middle; one that is too short for its beats gets fewer of them. */
fun Project.autoCut(how: AutoCut, song: CutSong, newTrackId: String): Project {
    var cut = withSoundAtStart(song.soundId, newTrackId) ?: return this
    val beats = BeatGrid(song.beatsUs)
    var atUs = 0L
    for (clipId in mainClipIds()) {
        cut = cut.withClipLasting(clipId, beats.near(atUs + how.pace.clipUs, afterUs = atUs + SHORTEST_US) - atUs)
        val endUs = cut.mainEndOf(clipId)
        // The clip ended before its beat: back to the last one it reaches. Without one it plays whole, and the next clip finds the beat again.
        beats.lastUpTo(endUs + ROUNDING_US)?.takeIf { it >= atUs + SHORTEST_US }?.let { cut = cut.withClipLasting(clipId, it - atUs) }
        atUs = cut.mainEndOf(clipId)
    }
    for (clipId in mainClipIds().dropLast(1)) {
        cut = if (how.transitionId == null) cut.removeTransition(clipId) else cut.setTransition(clipId, how.transitionId).setTransitionDuration(clipId, TRANSITION_US)
    }
    return cut.setOriginalMuted(!how.keepsOwnSound).withSoundUntil(song.soundId, atUs)
}

// The beats, going on at the same speed before the first and after the last. Without beats every time is as good as another.
private class BeatGrid(private val beatsUs: List<Long>) {
    private val stepUs = beatsUs.zipWithNext { a, b -> b - a }.sorted().let { it.getOrNull(it.size / 2) }?.takeIf { it > 0 }

    fun near(timeUs: Long, afterUs: Long): Long {
        if (stepUs == null) return timeUs
        val nearest = when {
            timeUs < beatsUs.first() -> beatsUs.first() + round((timeUs - beatsUs.first()).toDouble() / stepUs).toLong() * stepUs
            timeUs > beatsUs.last() -> beatsUs.last() + round((timeUs - beatsUs.last()).toDouble() / stepUs).toLong() * stepUs
            else -> beatsUs.minBy { abs(it - timeUs) }
        }
        return if (nearest > afterUs) nearest else near(timeUs + stepUs, afterUs)
    }

    fun lastUpTo(timeUs: Long): Long? {
        if (stepUs == null) return null
        return when {
            timeUs < beatsUs.first() -> beatsUs.first() + floor((timeUs - beatsUs.first()).toDouble() / stepUs).toLong() * stepUs
            timeUs > beatsUs.last() -> beatsUs.last() + floor((timeUs - beatsUs.last()).toDouble() / stepUs).toLong() * stepUs
            else -> beatsUs.last { it <= timeUs }
        }
    }
}

private fun Project.mainEndOf(clipId: String): Long = mainClip(clipId)?.let { it.startUs + it.durationUs } ?: 0L

// Main clip [clipId] made [lengthUs] long, or as near as its file allows. Half comes off, or is added, at each end, so its middle stays; what one end hasn't got comes from the other.
private fun Project.withClipLasting(clipId: String, lengthUs: Long): Project {
    val clip = mainClip(clipId) ?: return this
    val clipEnd = clip.startUs + clip.durationUs
    if (clip.source.kind == MediaKind.IMAGE || clip.freeze != null) return trimItem(clipId, TrimEdge.END, clip.startUs + lengthUs)
    val started = trimItem(clipId, TrimEdge.START, clipEnd - clip.durationUs - (lengthUs - clip.durationUs) / 2)
    val ended = started.trimItem(clipId, TrimEdge.END, clip.startUs + lengthUs)
    val missingUs = lengthUs - (ended.mainEndOf(clipId) - clip.startUs)
    return if (missingUs <= ROUNDING_US) ended else ended.trimItem(clipId, TrimEdge.START, clip.startUs - missingUs)
}

// Sound [soundId] at 0:00, on its own lane when that is free there. Null when there is no such sound.
private fun Project.withSoundAtStart(soundId: String, newTrackId: String): Project? {
    val (track, item) = findItem(soundId) ?: return null
    if (item !is AudioClip) return null
    if (item.startUs == 0L) return this
    val without = replaceTrack(track.copy(items = track.items - item))
    val lanes = without.tracks().filter { it.kind == track.kind }.sortedByDescending { it.id == track.id }
    val moved = without.withItemOnFreeLane(item.withStart(0L), track.kind, lanes, newTrackId)
    return moved.withTracks(moved.tracks().filterNot { it.id == track.id && it.items.isEmpty() })
}

// The sound longer or shorter, so it stops at [endUs]; a song that goes on after that fades out first.
private fun Project.withSoundUntil(soundId: String, endUs: Long): Project {
    val trimmed = trimItem(soundId, TrimEdge.END, endUs)
    val sound = trimmed.findItem(soundId)?.item as? AudioClip ?: return trimmed
    val isCutOff = sound.source.durationUs?.let { sound.trimOutUs < it } == true
    return if (isCutOff && sound.effects.fadeOutUs == 0L) trimmed.setFadeOut(soundId, minOf(FADE_OUT_US, sound.durationUs / 4)) else trimmed
}

/** No piece is shorter than this. */
private const val SHORTEST_US = 300_000L

/** Clips that aren't at normal speed come out a few µs off. */
private const val ROUNDING_US = 1_000L

/** Quick enough for a fast pace: most of a clip is seen on its own. */
private const val TRANSITION_US = 3 * TransitionCatalog.DURATION_STEP_US
private const val FADE_OUT_US = 1_000_000L
