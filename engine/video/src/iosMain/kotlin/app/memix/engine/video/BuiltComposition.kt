package app.memix.engine.video

import app.memix.core.model.project.MediaRef
import app.memix.engine.video.audio.LiveAudio
import platform.AVFoundation.AVAudioMix
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVMutableCompositionTrack
import platform.AVFoundation.AVVideoComposition

/** What [AvCompositionBuilder] made from one [CompositionPlan]. */
internal class BuiltComposition(
    val composition: AVMutableComposition,
    /** What draws the picture; null plays the composition's tracks as they are. Made by the [VideoCompositionFactory] the builder was given. */
    val videoComposition: AVVideoComposition?,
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

/** An overlay clip placed in the composition on its layer's track. Placed, but not drawn: compositing is P7-04a1. */
internal class PlacedOverlay(
    val layer: OverlayLayer,
    val track: AVMutableCompositionTrack,
    val clip: OverlayClip,
    val startUs: Long,
    val sourceTrack: AVAssetTrack,
)

/** A photo on the main track. It has no video track to read, so its time stays empty (black) until the compositor of P7-04a1 draws the picture. */
internal class PlacedStill(val startUs: Long, val durationUs: Long, val clip: VisualClip) {
    val source: MediaRef get() = clip.source
}

/** What a [VideoCompositionFactory] reads: the tracks of the composition and where every clip sits on them. */
internal class ComposedVideo(
    val plan: CompositionPlan,
    val composition: AVMutableComposition,
    val mainTrack: AVMutableCompositionTrack,
    val main: List<PlacedMain>,
    val stills: List<PlacedStill>,
    val overlays: List<PlacedOverlay>,
    /** The composition's own length after everything is placed, µs; the last instruction of a video composition must reach it. */
    val lengthUs: Long,
)

/**
 * The seam of P7-04a1: turns the placed tracks into the `AVVideoComposition` that draws the picture. The default is [FitFillFraming] (each main clip
 * fitted or filled, upright, no overlays); the Metal / Core Image compositor replaces it with a custom `AVVideoCompositing` that also draws overlays,
 * photos, captions, masks, keys, looks and effects. Called on the building thread.
 */
internal fun interface VideoCompositionFactory {
    fun create(video: ComposedVideo): AVVideoComposition?
}
