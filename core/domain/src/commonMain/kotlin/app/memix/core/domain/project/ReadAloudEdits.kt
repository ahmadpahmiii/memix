package app.memix.core.domain.project

import app.memix.core.domain.speech.CaptionReading
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.AudioEffects
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TrackKind
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/*
 * Read aloud (L-57, spec docs/ux/specs/L-57-read-aloud.md). A reading is an ordinary sound; its id says which caption it begins with ("read~<caption>~<new id>"), so reading again replaces it.
 * Nothing extra is saved.
 */

/**
 * The captions of the video in stretches that are read in one breath, from the first to the last and from top to bottom where two start together. With a translation (L-63) as [itemId] only the
 * translations, else everything but them: nobody wants to hear both languages at once. Captions without a letter or a number are left out.
 */
fun Project.readableStretches(itemId: String): List<List<TextItem>> {
    val isTranslation = captions().firstOrNull { it.id == itemId }?.isTranslation() ?: return emptyList()
    return stretchesOf(captions().filter { it.isTranslation() == isTranslation })
        .filter { stretch -> stretch.any { caption -> caption.text.any { it.isLetterOrDigit() } } }
        .sortedWith(compareBy({ it.first().startUs }, { it.first().transform.centerY }))
}

/** What [addReadings] made: [sounds] in the order they play; [isCut]: the video ends before everything is read. */
class ReadingLanding(val project: Project, val sounds: List<AudioClip>, val isCut: Boolean)

/**
 * Puts each of [readings] where its captions start, all on one lane and never two at once: one that starts while another is still read waits for it. Where the time until the next caption is short they
 * are read faster, up to [FASTEST]. A photo at the end lasts until everything is read, a video doesn't: what is over is cut. A caption that stands alone shows for as long as it is read, where nothing
 * comes after it.
 */
fun Project.addReadings(readings: List<CaptionReading>, newId: () -> String): ReadingLanding {
    val before = readings.flatMap { reading -> reading.captions.map { "$READING_ID${it.id}$BREAK" } }
    val cleared = sounds().filter { sound -> before.any { sound.id.startsWith(it) } }.fold(this) { project, sound -> project.deleteItem(sound.id) }
    val clips = cleared.placed(readings, newId)
    val first = clips.firstOrNull() ?: return ReadingLanding(this, emptyList(), isCut = readings.isNotEmpty())
    val last = clips.last()
    val lanes = cleared.tracks().filter { it.kind == TrackKind.AUDIO && it.isFree(first.startUs, last.startUs + last.durationUs) }
    val begun = cleared.withItemOnFreeLane(first, TrackKind.AUDIO, lanes, newId())
    val (lane, _) = begun.findItem(first.id) ?: return ReadingLanding(this, emptyList(), isCut = false)
    val spoken = begun.replaceTrack(lane.copy(items = lane.items + clips.drop(1))).endPhotoWith(last.id, atLeastUs = videoLengthUs())
    val shown = readings.zip(clips).fold(spoken) { project, (reading, clip) -> project.showingUntil(reading.captions, clip.startUs + clip.durationUs) }
    return ReadingLanding(shown, clips, isCut = clips.size < readings.size || last.trimOutUs < (readings.last().media.durationUs ?: 0))
}

private fun Project.placed(readings: List<CaptionReading>, newId: () -> String): List<AudioClip> {
    val endUs = if (mainVideoClips().maxByOrNull { it.startUs }?.source?.kind == MediaKind.IMAGE) Long.MAX_VALUE else videoLengthUs()
    // Captions that start together share the time until the next one.
    val together = readings.groupBy { it.captions.first().startUs }.toList()
    val clips = mutableListOf<AudioClip>()
    var fromUs = 0L
    for ((index, group) in together.withIndex()) {
        val (startUs, parts) = group
        fromUs = max(fromUs, startUs)
        val speed = speedToFit(parts.sumOf { it.media.durationUs ?: 0 }, (together.getOrNull(index + 1)?.first ?: endUs) - fromUs)
        for (part in parts) {
            val lengthUs = part.media.durationUs ?: 0
            val roomUs = if (endUs == Long.MAX_VALUE) lengthUs else min(lengthUs, ((endUs - fromUs) * speed.toDouble()).toLong())
            val clip = AudioClip("$READING_ID${part.captions.first().id}$BREAK${newId()}", fromUs, part.media, trimInUs = 0, trimOutUs = roomUs, effects = AudioEffects(speed = speed))
            if (clip.durationUs < MIN_ITEM_DURATION_US) return clips
            clips += clip
            fromUs += clip.durationUs
        }
    }
    return clips
}

// In the steps of the Tone tab, so its slider shows what is set.
private fun speedToFit(lengthUs: Long, roomUs: Long): Float = when {
    lengthUs <= roomUs -> 1f
    roomUs <= 0 -> FASTEST
    else -> min(FASTEST, (ceil(lengthUs * STEPS / roomUs) / STEPS).toFloat())
}

private fun Project.showingUntil(captions: List<TextItem>, untilUs: Long): Project {
    val caption = captions.singleOrNull()?.takeIf { it.sentenceId() == null && it.startUs + it.durationUs < untilUs } ?: return this
    return trimItem(caption.id, TrimEdge.END, min(untilUs, videoLengthUs()))
}

private fun Project.sounds(): List<AudioClip> = tracks().filter { it.kind == TrackKind.AUDIO }.flatMap { it.items }.filterIsInstance<AudioClip>()

/** Faster than this a voice is hard to follow. */
private const val FASTEST = 1.5f
private const val STEPS = 10.0
private const val READING_ID = "read~"
private const val BREAK = "~"
