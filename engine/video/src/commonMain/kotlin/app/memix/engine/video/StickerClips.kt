package app.memix.engine.video

import app.memix.core.domain.project.videoLengthUs
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.Track
import app.memix.core.model.project.TrackKind

/**
 * The stickers of [tracks] as the engines draw them, cut to the video's end [timelineEndUs]: sticker lanes from the first to the last, so a later lane is in front of an
 * earlier one (spec docs/ux/specs/P4-12-stickers-in-video.md → The sticker on the timeline); one that starts past the end isn't shown.
 */
internal fun stickerClipsOf(tracks: List<Track>, timelineEndUs: Long, canvas: PixelSize): List<StickerClip> =
    tracks.filter { it.kind == TrackKind.STICKER }.flatMap { track ->
        track.items.filterIsInstance<StickerItem>()
            .filter { it.startUs < timelineEndUs && it.durationUs > 0 }
            .sortedBy { it.startUs }
            .map { StickerClip(it.id, it.startUs.coerceAtLeast(0), minOf(it.startUs + it.durationUs, timelineEndUs), it.source, it.transform, it.opacity, it.trimInUs, it.keyframes.shiftedForHeadCut((-it.startUs).coerceAtLeast(0)), it.mouth,
                clipMotionOf(it.animation, it.id, it.durationUs, (-it.startUs).coerceAtLeast(0), canvas)) }
    }

/** The stickers of [project] for the preview's live list: an edit of a sticker swaps this list into the overlay without a new composition. */
internal fun stickerClipsOf(project: Project): List<StickerClip> = stickerClipsOf(project.video?.tracks.orEmpty(), project.videoLengthUs(), PixelSize(project.canvas.widthPx, project.canvas.heightPx))

// Keyframes count from where the item now starts: a cut head (an item that begins before 0, which the editor never makes) moves them back.
private fun List<Keyframe>.shiftedForHeadCut(headCutUs: Long): List<Keyframe> =
    if (headCutUs == 0L || isEmpty()) this else map { it.copy(timeUs = it.timeUs - headCutUs) }
