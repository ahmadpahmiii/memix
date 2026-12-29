package app.memix.core.domain.project

import app.memix.core.domain.Outcome
import app.memix.core.domain.video.AudioPeaks
import app.memix.core.domain.video.BEAT_STEP_US
import app.memix.core.domain.video.VideoEngine
import app.memix.core.domain.video.findBeats
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MemeShortcutCatalog
import app.memix.core.model.project.Project
import app.memix.core.model.project.SpeedSound
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.TrackKind
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The beats found in one sound, [beatsUs], which plays from [startUs] to [endUs] of the project. */
class FoundBeats(val startUs: Long, val endUs: Long, val beatsUs: List<Long>)

/**
 * Listens to the project's sounds and finds their beat (L-45): every song and other added audio, the longest first; a meme sound or the videos' own sound only when none of those has a
 * beat. Empty when nothing keeps time, null when there is no sound at all. Where two songs play at once, the longer one sets the beat. Heavy: call it off the main thread.
 */
class FindBeatsUseCase(private val videoEngine: VideoEngine) {
    suspend operator fun invoke(project: Project): List<FoundBeats>? {
        val (added, others) = project.soundItems().partition { (kind, _) -> kind == TrackKind.AUDIO }
        if (added.isEmpty() && others.isEmpty()) return null
        return beatsOf(project, added.map { it.second }).ifEmpty { beatsOf(project, others.map { it.second }) }
    }

    private suspend fun beatsOf(project: Project, sounds: List<TimelineItem>): List<FoundBeats> {
        val found = ArrayList<FoundBeats>()
        for (sound in sounds.sortedByDescending { it.durationUs }) {
            val endUs = min(sound.startUs + sound.durationUs, project.videoLengthUs())
            if (found.any { it.startUs <= sound.startUs && endUs <= it.endUs }) continue
            val peaks = (project.soundFileOf(sound.id)?.let { videoEngine.waveform(it) } as? Outcome.Success)?.value ?: continue
            val beats = sound.beatTimes(peaks).filter { beat -> beat < endUs && found.none { beat in it.startUs..it.endUs } }
            if (beats.isNotEmpty()) found += FoundBeats(sound.startUs, endUs, beats)
        }
        return found
    }
}

// Also a sound turned all the way down: a song to cut to, which the app it is posted in will add.
private fun Project.soundItems(): List<Pair<TrackKind, TimelineItem>> = tracks().flatMap { track -> track.items.map { track.kind to it } }.filter { (_, item) ->
    item is AudioClip || item is MediaClip && item.soundMode != SpeedSound.MUTE && originalSoundOf(item.id) == OriginalSound.PLAYS
}

private fun TimelineItem.beatTimes(peaks: AudioPeaks): List<Long> {
    val sourceAt = soundTimes() ?: return emptyList()
    val strikes = FloatArray((durationUs / BEAT_STEP_US).toInt()) { step ->
        val from = sourceAt(step * BEAT_STEP_US)
        val to = sourceAt((step + 1) * BEAT_STEP_US)
        peaks.strikeBetween(min(from, to), max(from, to))
    }
    return findBeats(strikes).orEmpty().map { startUs + it * BEAT_STEP_US + BEAT_STEP_US / 2 }
}

private fun IntArray?.orEmpty(): IntArray = this ?: IntArray(0)

/** Marks the [found] beats. They take the place of the markers during those sounds; markers elsewhere stay. More than fit: every second beat, until they do. */
fun Project.markBeats(found: List<FoundBeats>): Project {
    val kept = beatMarkersUs.filter { marker -> found.none { marker in it.startUs..it.endUs } }
    var beats = found.flatMap { it.beatsUs }.filter { beat -> kept.none { abs(it - beat) < MemeShortcutCatalog.BEAT_MARKER_MIN_GAP_US } }
    while (kept.size + beats.size > MemeShortcutCatalog.BEAT_MARKERS_MAX) {
        if (beats.size < 2) return this
        beats = beats.everySecond(from = 0)
    }
    return copy(beatMarkersUs = (kept + beats).sorted())
}

/** Every second marker goes; the one nearest to [aroundUs] stays, so the person picks which half. */
fun Project.thinBeatMarkers(aroundUs: Long): Project {
    if (beatMarkersUs.size < 2) return this
    val nearest = beatMarkersUs.indices.minBy { abs(beatMarkersUs[it] - aroundUs) }
    return copy(beatMarkersUs = beatMarkersUs.everySecond(from = nearest % 2))
}

private fun List<Long>.everySecond(from: Int): List<Long> = filterIndexed { index, _ -> index % 2 == from }
