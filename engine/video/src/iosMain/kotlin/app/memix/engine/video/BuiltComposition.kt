package app.memix.engine.video

import app.memix.core.model.project.MediaRef
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreMedia.CMTime
import app.memix.engine.video.audio.LiveAudio
import platform.AVFoundation.AVAudioMix
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVMutableCompositionTrack
import platform.AVFoundation.AVVideoComposition

/** What [AvCompositionBuilder] made from one [CompositionPlan]. */
internal class BuiltComposition(
    val composition: AVMutableComposition,
    /** What draws the picture, made by the [VideoCompositionFactory] the builder was given; null plays the composition's tracks as they are. */
    val framing: VideoFraming?,
    /** The plan's length, µs. The player's position never goes past it. */
    val durationUs: Long,
    /** Items whose media file is missing or unreadable: they play as black and silence, and the session says so through `missingMedia`. */
    val missingItemIds: Set<String>,
    /** One line per thing in the project this build leaves out, naming the ticket that adds it (logged once per build). */
    val notRendered: List<String>,
    /** The audio mix with the taps that apply volume, fades and effects; null when the composition has no sound. */
    val audio: BuiltAudio? = null,
)

/** The `AVAudioMix` of a composition, set on the player item or the export's audio output, and the preview's slider hooks by item id (empty in an export). */
internal class BuiltAudio(val mix: AVAudioMix, val live: Map<String, LiveAudio>)

/** Where one piece of the main video sequence sits on the composition's main video track. */
internal class PlacedMain(
    val startUs: Long,
    val durationUs: Long,
    /** The clip drawn here, or null for a gap. */
    val clip: VisualClip?,
    /** The clip's video track in its source file; null for a gap, a photo, a missing file or a clip this build can't play. */
    val sourceTrack: AVAssetTrack?,
)

/** An overlay video clip placed in the composition on its layer's track; the compositor draws it from that track. */
internal class PlacedOverlay(
    val layer: OverlayLayer,
    val track: AVMutableCompositionTrack,
    val clip: OverlayClip,
    val startUs: Long,
    val sourceTrack: AVAssetTrack,
)

/** A photo overlay: no track to read, the compositor draws the decoded picture during [startUs] until the clip's end. */
internal class PlacedOverlayStill(val layer: OverlayLayer, val clip: OverlayClip, val startUs: Long)

/** A photo on the main track. It has no video track to read, so its time stays empty and the compositor draws the picture. */
internal class PlacedStill(val startUs: Long, val durationUs: Long, val clip: VisualClip) {
    val source: MediaRef get() = clip.source
}

/**
 * One piece of the transitions' partner layer (P4-08) in the composition: the other picture of a cut, drawn beneath the main video inside a window. A video piece
 * is read from the partner track ([sourceTrack] is its track in the source file); a photo, or a held frame made into a still, has no track and the compositor draws
 * [clip]'s picture. [clip] is the plan's own partner clip (a held frame's source already points at its JPEG).
 */
internal class PlacedPartner(
    val startUs: Long,
    val durationUs: Long,
    val clip: VisualClip,
    val sourceTrack: AVAssetTrack?,
)

/** What a [VideoCompositionFactory] reads: the tracks of the composition and where every clip sits on them. */
@OptIn(ExperimentalForeignApi::class)
internal class ComposedVideo(
    val plan: CompositionPlan,
    val composition: AVMutableComposition,
    val mainTrack: AVMutableCompositionTrack,
    val main: List<PlacedMain>,
    val stills: List<PlacedStill>,
    val overlays: List<PlacedOverlay>,
    val overlayStills: List<PlacedOverlayStill>,
    /** The track the partner layer's video pieces are on (null when there are none) and where every piece sits; empty without transitions. */
    val partnerTrack: AVMutableCompositionTrack?,
    val partner: List<PlacedPartner>,
    /** The composition's own length after everything is placed, µs; the last instruction of a video composition must reach it. */
    val lengthUs: Long,
    /** The same length as AVFoundation's time (its timescale, not ours): the last instruction ends exactly here. */
    val endTime: CValue<CMTime>,
)

/** What a [VideoCompositionFactory] made: the video composition and what to do when the composition is let go (the compositor empties its photo and sticker caches). */
internal class VideoFraming(val composition: AVVideoComposition, private val onClose: () -> Unit = {}) {
    fun close() = onClose()
}

/**
 * The seam of the compositor: turns the placed tracks into the video composition that draws the picture. The only factory is the custom
 * `AVVideoCompositing` of P7-04a1a (`CompositorFraming`), which draws photos, overlays, stickers, the background and the mark. Called on the building thread.
 */
internal fun interface VideoCompositionFactory {
    fun create(video: ComposedVideo): VideoFraming?
}
