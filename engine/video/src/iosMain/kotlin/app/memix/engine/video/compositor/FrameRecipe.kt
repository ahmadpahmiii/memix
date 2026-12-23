package app.memix.engine.video.compositor

import app.memix.engine.video.OverlayClip
import app.memix.engine.video.OverlayPlacement
import app.memix.engine.video.VisualClip

/** What the main sequence (or, for a transition, the partner layer) shows during one [FrameSegment]. */
internal sealed interface MainFill {
    /** The clip drawn here, or null when nothing is. */
    val drawnClip: VisualClip?
        get() = when (this) {
            Empty -> null
            is Video -> clip
            is Still -> clip
        }

    /** A gap, or a clip that can't be played (missing file, reversed copy not made yet): black. */
    data object Empty : MainFill

    /**
     * A video clip, read from the main composition track [trackId]; [turn] is the linear part of the file's preferred transform (top-left space). [startUs] is where
     * the clip starts in the composition: its keyframes count from there.
     */
    class Video(val clip: VisualClip, val trackId: Int, val turn: Affine, val startUs: Long) : MainFill

    /** A photo: no track to read, the compositor draws the decoded picture. [startUs] is where the clip starts in the composition. */
    class Still(val clip: VisualClip, val startUs: Long) : MainFill
}

/** An overlay clip showing during a segment: a video read from the track [trackId], or a photo ([trackId] null). */
internal class OverlayDraw(
    val clip: OverlayClip,
    /** Where the clip starts in the composition, µs: keyframes count from here. */
    val startUs: Long,
    val trackId: Int?,
    val turn: Affine,
    /** The drawing at the clip's fixed look; a keyframed clip is placed again each frame ([OverlayPlacement.withLook]). */
    val placement: OverlayPlacement,
)

/**
 * One stretch of the composition in which the same pictures are on screen: the main fill and the overlays that show. AVFoundation decodes only the tracks of the
 * instruction being played, so a segment boundary is where a decoder starts or stops. Captions, stickers, the mark and the live edits are read per frame and
 * don't split segments.
 */
internal class FrameSegment(
    val startUs: Long,
    val endUs: Long,
    val main: MainFill,
    val overlays: List<OverlayDraw>,
    /** The other picture of a transition's window (P4-08), drawn beneath the main one; [MainFill.Empty] outside the windows. */
    val partner: MainFill = MainFill.Empty,
) {
    /** The composition tracks the segment reads, for the instruction's `requiredSourceTrackIDs`. */
    val requiredTrackIds: List<Int> = buildList {
        (main as? MainFill.Video)?.let { add(it.trackId) }
        (partner as? MainFill.Video)?.let { add(it.trackId) }
        overlays.forEach { draw -> draw.trackId?.let { add(it) } }
    }.distinct()
}
