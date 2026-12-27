package app.memix.core.domain.project

import app.memix.core.domain.video.ExportSettings
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.Track
import app.memix.core.model.project.TrackKind

/*
 * Meme sound edits (spec docs/ux/specs/P1-06-clip-edits-and-audio.md → Meme sounds, Volume panel). Like every edit in
 * TimelineEdits.kt, each returns a new Project, or this one unchanged when it can't apply. Sounds keep their own
 * times: nothing here moves the main video track, and main-track edits never move sounds (owner, 8 Oct 2026).
 */

/** The loudest a sound or clip can be set: 200% of its own level (spec P1-06 → Volume panel). */
const val MAX_VOLUME = 2f

/** A playhead this close to the end of the video counts as at the end: one frame at the export's frame rate. */
internal const val END_TOLERANCE_US = 1_000_000L / ExportSettings.DEFAULT_FRAME_RATE

/**
 * Where an item [lengthUs] long goes when it's placed at the playhead [atUs]: there, or, with the playhead at the end
 * of a video [videoLengthUs] long (within a frame), early enough to end at the end, never before 0:00. A sound dropped
 * at the very end would otherwise be silent (spec P1-06 → Meme sounds → Landing; Move here).
 */
fun startAtPlayhead(atUs: Long, lengthUs: Long, videoLengthUs: Long): Long =
    if (atUs >= videoLengthUs - END_TOLERANCE_US) (videoLengthUs - lengthUs).coerceAtLeast(0) else atUs.coerceAtLeast(0)

/**
 * A tail of a sound past the end of the video shorter than this is not worth a message (spec P3-05 → Where it lands). A
 * sound that runs past the end, even one longer than the whole video, starts at the playhead: the moment the user chose.
 */
const val OVERHANG_NOTICE_US = 500_000L

/** How much of a sound that starts at [startUs] and is [lengthUs] long is past the end of the video, which is never heard. */
fun unheardTailUs(startUs: Long, lengthUs: Long, videoLengthUs: Long): Long = (startUs + lengthUs - videoLengthUs).coerceAtLeast(0L)

/** A first loud moment later than this is a song's intro, not the rise before a hit: such a sound starts at the playhead (L-24). */
const val HIT_LATEST_US = 5_000_000L

/** Sounds longer than this are music: they start at the playhead, and nobody waits for them to be measured (L-24). */
const val HIT_SOUND_MAX_US = 30_000_000L

/**
 * Lands [sound] at the playhead [atUs] (see [startAtPlayhead]) as a new clip [clipId]: the whole file at 100%, on the
 * first meme-sound lane that's free for its whole length, else on a new lane [newTrackId] under the last one. Needs
 * the sound's measured length; without one, nothing changes.
 *
 * With [hitUs], where the sound hits in its file, that moment is what lands at the playhead: the sound starts that much earlier, and
 * what would start before 0:00 is trimmed off its front (spec docs/ux/specs/L-23-fast-memes.md → L-24). The end-of-video rule wins over it.
 */
fun Project.addSound(sound: MediaRef, clipId: String, atUs: Long, newTrackId: String, hitUs: Long = 0L): Project {
    val lengthUs = sound.durationUs?.takeIf { it > 0 } ?: return this
    val leadUs = hitUs.takeIf { it in 0 until lengthUs && atUs < videoLengthUs() - END_TOLERANCE_US } ?: 0L
    val startUs = startAtPlayhead(atUs, lengthUs, videoLengthUs()) - leadUs
    val clip = AudioClip(id = clipId, startUs = startUs.coerceAtLeast(0L), source = sound, trimInUs = (-startUs).coerceAtLeast(0L), trimOutUs = lengthUs)
    return withItemOnFreeLane(clip, TrackKind.MEME_SOUND, tracks().filter { it.kind == TrackKind.MEME_SOUND }, newTrackId)
}

/** Sets a sound's or a clip's own volume, from 0 (silent) to [MAX_VOLUME]; 1 is the level it was recorded at. On an item with keyframes use [setLookAt] instead. */
fun Project.setVolume(itemId: String, volume: Float): Project {
    val (track, item) = findItem(itemId) ?: return this
    val level = volume.coerceIn(0f, MAX_VOLUME)
    val changed = when (item) {
        is AudioClip -> item.copy(volume = level)
        is MediaClip -> item.copy(volume = level)
        is TextItem, is StickerItem, is EffectItem -> return this
    }
    return replaceTrack(track.copy(items = track.items.map { if (it.id == itemId) changed else it }))
}

/** The volume of a sound or clip, or null for items that have none (captions, stickers, effects). */
fun Project.volumeOf(itemId: String): Float? = when (val item = findItem(itemId)?.item) {
    is AudioClip -> item.volume
    is MediaClip -> item.volume
    is TextItem, is StickerItem, is EffectItem, null -> null
}

/**
 * [item] on the first of [candidates] (lanes of [kind], in the order to try) that's free for its whole length, else on
 * a new lane [newTrackId] right after the last lane of [kind] (or at the end, when there's none). [item] must not be on
 * any lane yet.
 */
internal fun Project.withItemOnFreeLane(item: TimelineItem, kind: TrackKind, candidates: List<Track>, newTrackId: String): Project {
    val endUs = item.startUs + item.durationUs
    val free = candidates.firstOrNull { it.isFree(item.startUs, endUs) }
    if (free != null) return replaceTrack(free.copy(items = free.items + item))
    val all = tracks()
    val insertAt = all.indexOfLast { it.kind == kind }.let { if (it < 0) all.size else it + 1 }
    return withTracks(all.toMutableList().apply { add(insertAt, Track(newTrackId, kind, listOf(item))) })
}
