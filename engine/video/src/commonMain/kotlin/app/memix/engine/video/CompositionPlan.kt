package app.memix.engine.video

import app.memix.core.domain.project.interpolatedLook
import app.memix.core.model.project.AudioEffects
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipBlend
import app.memix.core.model.project.ClipFrameCatalog
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.VideoCutOut
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.ItemLook
import app.memix.core.domain.project.TextAnimationFrame
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MouthTrack
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Retime
import app.memix.core.model.project.SoundCleanUp
import app.memix.core.model.project.SpeedCatalog
import app.memix.core.model.project.SpeedPoint
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.engine.video.voice.VoiceChoice

/**
 * A project laid out the way both platform engines build it: one main video sequence, overlay layers drawn over it and audio-only
 * lanes, each running back to back from time 0, all in microseconds. Plain data with no Media3 or
 * AVFoundation types, so the Project-to-engine mapping is shared by Android and iOS and can be read
 * and checked on its own. Built by [CompositionPlanner].
 */
internal data class CompositionPlan(
    val canvasWidthPx: Int,
    val canvasHeightPx: Int,
    /** What shows around fitted clips (spec P1-11 → Rendering rules); gaps and missing clips stay black whatever it is. */
    val background: PlanBackground = PlanBackground.Color(BLACK_ARGB),
    /** Where the last main video clip ends. The export is this long; audio lanes never run past it. */
    val durationUs: Long,
    /** The main video track in timeline order; a [Gap] stands for empty time between clips. */
    val mainVideo: List<MainVideoSegment>,
    /**
     * The overlay layers (P4-01), bottom to top: a later layer draws over an earlier one, and every layer draws over the main
     * video. Each runs from 0 to [durationUs] (gaps pad it), so every layer is as long as the video.
     */
    val overlays: List<OverlayLayer> = emptyList(),
    /** Unmuted meme sound and audio tracks, plus extra lanes where clips on one track overlap. */
    val audioLanes: List<AudioLane>,
    /** The captions drawn over the video, in draw order (later ones on top), cut to [durationUs]. */
    val captions: List<CaptionClip> = emptyList(),
    /** The stickers drawn over the video, under the captions, in lane order (a later lane in front), cut to [durationUs] (P4-12a). */
    val stickers: List<StickerClip> = emptyList(),
    /**
     * The effect items drawn over the whole composed frame, captions and stickers included, in lane order (P4-06). The composition carries the effects
     * pass only when this isn't empty; the items it holds are read live per frame, so an edit of one needs no new composition.
     */
    val effects: List<EffectSpan> = emptyList(),
    /**
     * The partner sequence of the transitions (P4-08): the other picture of each cut, a video-only layer beneath the main video that shows only inside
     * the windows. Null when no cut has a transition this build draws.
     */
    val transitionLayer: TransitionLayer? = null,
    /** Overlay clips left out because the phone can't decode that many videos at once, or their size isn't known (see [OverlayAdmission]). */
    val skippedOverlayIds: List<String> = emptyList(),
    /** One log line per thing in the project this engine doesn't render yet, naming the ticket that adds it. */
    val notRendered: List<String>,
) {
    /** True when the effects pass is part of the composition (an empty list builds none, so a project with no effects costs nothing). */
    val hasEffects: Boolean get() = effects.isNotEmpty()

    /** True when overlays are drawn: the engine then composites several video sequences instead of playing the main one alone. */
    val hasOverlays: Boolean get() = overlays.isNotEmpty()

    /** True when a transition is drawn (P4-08): it needs the compositor too, for the partner sequence beneath the main video. */
    val hasTransitions: Boolean get() = transitionLayer != null

    /** True when the engine composites several video sequences: overlays or transitions. */
    val compositesSequences: Boolean get() = hasOverlays || hasTransitions

    /** True when the export needs an audio track: a main clip plays its own sound, or an audio lane exists. */
    val hasAudio: Boolean
        get() = audioLanes.isNotEmpty() || mainVideo.any { it is VisualClip && it.playsOwnAudio } || overlays.any { it.hasAudio }

    /** Every main clip and overlay the plan draws with a green screen, by item id. */
    val chromaKeys: Map<String, ChromaKey>
        get() = buildMap {
            mainVideo.filterIsInstance<VisualClip>().forEach { clip -> clip.chromaKey?.let { put(clip.itemId, it) } }
            overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().forEach { clip -> clip.chromaKey?.let { put(clip.itemId, it) } }
        }

    /** Every main clip and overlay the plan draws through a mask, by item id. */
    val masks: Map<String, ClipMask>
        get() = buildMap {
            mainVideo.filterIsInstance<VisualClip>().forEach { clip -> clip.mask?.let { put(clip.itemId, it) } }
            overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().forEach { clip -> clip.mask?.let { put(clip.itemId, it) } }
        }

    /** Every main clip and overlay the plan draws with a look (P4-07: filter or adjustments), by item id. */
    val looks: Map<String, ClipLook>
        get() = buildMap {
            mainVideo.filterIsInstance<VisualClip>().forEach { clip -> if (!clip.look.isNeutral) put(clip.itemId, clip.look) }
            overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().forEach { clip -> if (!clip.look.isNeutral) put(clip.itemId, clip.look) }
        }

    /** Every item the plan plays from a media file, with that file. */
    val mediaItems: List<Pair<String, MediaRef>>
        get() {
            val mainMedia = mainVideo.filterIsInstance<VisualClip>().map { it.itemId to it.source }
            val overlayMedia = overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().map { it.itemId to it.source }
            val laneMedia = audioLanes.flatMap { it.segments }.filterIsInstance<SoundClip>().map { it.itemId to it.source }
            val partnerMedia = transitionLayer?.segments.orEmpty().filterIsInstance<PartnerClip>().map { it.clip.itemId to it.clip.source }
            val stickerMedia = stickers.map { it.itemId to it.source }
            return mainMedia + overlayMedia + partnerMedia + laneMedia + stickerMedia
        }

    /** Where each sound of the audio lanes starts on the timeline, µs, in lane order. */
    val soundStartsUs: List<Long>
        get() = audioLanes.flatMap { lane ->
            var cursorUs = 0L
            lane.segments.mapNotNull { segment ->
                val startUs = cursorUs
                cursorUs += segment.durationUs
                startUs.takeIf { segment is SoundClip }
            }
        }

    /**
     * This plan with the items [itemIds] replaced by gaps of the same length: black and silent on the main video
     * sequence, silent in their lane. Lanes left with nothing but silence are dropped. The preview uses it to keep
     * playing when a clip's media file is missing; export refuses such a project instead.
     */
    fun withGapsFor(itemIds: Set<String>): CompositionPlan {
        if (itemIds.isEmpty()) return this
        fun MainVideoSegment.gapIfListed() = if (this is VisualClip && itemId in itemIds) Gap(durationUs) else this
        fun AudioSegment.gapIfListed() = if (this is SoundClip && itemId in itemIds) Gap(durationUs) else this
        fun OverlaySegment.gapIfListed() = if (this is OverlayClip && itemId in itemIds) Gap(durationUs) else this
        // A cut next to a clip that plays black has no transition: the window is drawn from the two pictures and one is missing.
        val windowsLost = mainVideo.filterIsInstance<VisualClip>().filter { it.itemId in itemIds }.flatMap { it.transitions }.toSet()
        return copy(
            // A sticker whose file is missing isn't drawn (spec P4-12 → States).
            stickers = stickers.filter { it.itemId !in itemIds },
            mainVideo = mainVideo.map { it.gapIfListed() }.map { segment -> if (segment is VisualClip && windowsLost.isNotEmpty()) segment.copy(transitions = segment.transitions - windowsLost) else segment },
            transitionLayer = transitionLayer?.withoutWindows(windowsLost),
            overlays = overlays
                .map { layer -> layer.copy(segments = layer.segments.map { it.gapIfListed() }) }
                .filter { layer -> layer.segments.any { it is OverlayClip } },
            audioLanes = audioLanes
                .map { lane -> lane.copy(segments = lane.segments.map { it.gapIfListed() }) }
                .filter { lane -> lane.segments.any { it is SoundClip } },
        )
    }
}

private fun TransitionLayer.withoutWindows(lost: Set<TransitionWindow>): TransitionLayer? {
    if (lost.isEmpty()) return this
    val segments = segments.map { segment ->
        when {
            segment is PartnerClip && segment.window in lost -> Gap(segment.durationUs)
            segment is PartnerHold && segment.window in lost -> Gap(segment.durationUs)
            else -> segment
        }
    }
    return if (segments.any { it !is Gap }) TransitionLayer(segments) else null
}

/** What fills the canvas around a fitted clip. */
internal sealed interface PlanBackground {
    /** One color, as 0xAARRGGBB. */
    data class Color(val argb: Long) : PlanBackground

    /** A copy of the clip itself, scaled to Fill and blurred (CanvasCatalog.BLUR_SIGMA_OF_SHORT_SIDE). */
    data object Blur : PlanBackground

    /**
     * The user's picture (P2-12), scaled to cover the whole frame, centered, the overflow cropped; it shows only in the
     * bars a Fit clip leaves. [source] is the app's copy; a missing file draws black, like a gap.
     */
    data class Image(val source: MediaRef) : PlanBackground

    /** The transparency pattern behind a cut-out clip shown alone (P4-13's Checkerboard view); never in an export. */
    data object Checkerboard : PlanBackground
}

internal const val BLACK_ARGB = 0xFF000000

/** One piece of the main video sequence. */
internal sealed interface MainVideoSegment {
    val durationUs: Long
}

/** One piece of an audio lane. */
internal sealed interface AudioSegment {
    val durationUs: Long
}

/** One piece of an overlay layer. */
internal sealed interface OverlaySegment {
    val durationUs: Long
}

/** Empty time: black frames on the main video sequence, silence in an audio lane, nothing drawn in an overlay layer. */
internal data class Gap(override val durationUs: Long) : MainVideoSegment, AudioSegment, OverlaySegment, PartnerSegment

/** A video or photo on the main track, shown at the canvas size. */
internal data class VisualClip(
    val itemId: String,
    val source: MediaRef,
    val trimInUs: Long,
    val trimOutUs: Long,
    val fit: FrameFit,
    /** The picture's size as shown, after the file's rotation and the clip's crop and turns (P4-16); null for media added before schema 2 (no background around it). */
    val pixelSize: PixelSize?,
    /**
     * False for photos, videos without a sound track, detached audio and a muted main track; also at volume 0, except
     * in a preview's plan, which keeps silent items so a raise is heard live.
     */
    val playsOwnAudio: Boolean,
    /** 1 is the original loudness; only used when [playsOwnAudio]. 1 when the clip has [keyframes]: they carry the level then. */
    val volume: Float,
    /** The clip's motion over time (P4-02), counted from its start: its position, size and turn (P4-16, over [transform]) and its volume. */
    val keyframes: List<Keyframe> = emptyList(),
    /** The crop, quarter turns and mirrors (P4-16): the first things done to the picture, before the key; [pixelSize] is the picture after them. */
    val geometry: ClipGeometry = ClipGeometry.NONE,
    /** The clip's framing (P4-16): its move, size and turn on top of its Fit or Fill, after the mask. Keyframes take over when they frame it. */
    val transform: Transform = Transform(),
    /**
     * Drawn with a framing pass over the whole-frame background even at its standard place: the transition partner of a framed clip (so the background doesn't
     * change at the cut), or the clip the stage may move live next (the preview's armed clip, P4-16).
     */
    val movable: Boolean = false,
    /** The green screen (P4-04): removed from the picture after the geometry, before it is scaled; the canvas background shows through it. Null is off. */
    val chromaKey: ChromaKey? = null,
    /** The shape mask (P4-03b): after the key and Fit or Fill, before the background goes behind the frame. Null is none. */
    val mask: ClipMask? = null,
    /** The filter and adjustments (P4-07): after the key, on the clip's own picture, before Fit or Fill. Neutral is none. */
    val look: ClipLook = ClipLook.NONE,
    /** The removed background (P4-13): its mask is read from the cache and multiplied into the clip's alpha first of all, on the file's own picture. Null is none. */
    val cutOut: ClipCutOut? = null,
    /** What is hidden in the clip's picture (L-46): drawn over it before anything but [eyes], on the file's own picture. Null is nothing. */
    val censors: ClipCensors? = null,
    /** The camera's shake taken out (L-58): after the censors and the removed background, before the crop and turns. Null is as filmed. */
    val steady: ClipByPicture? = null,
    /** The person looks at the camera (L-68): drawn first of all, before the censors, on the file's own picture. Null is as filmed. */
    val eyes: ClipByPicture? = null,
    /** How the clip's own sound is cleaned up (L-53), before its volume; null is as recorded. */
    val cleanUp: SoundCleanUp? = null,
    /** Which part of the clip's own sound plays (L-61), before its cleaning; null is all of it, or a clip whose sound doesn't play. */
    val voice: VoiceChoice? = null,
    /** The transitions this clip is drawn through (P4-08): the one at its end (as the outgoing picture) and the one at its start (as the incoming), in composition time. */
    val transitions: List<TransitionWindow> = emptyList(),
    /**
     * How fast the clip plays (P4-09a): 1 for a photo. [trimInUs] and [trimOutUs] stay in source time, so [durationUs] is the span divided by this. A clip with
     * [playsOwnAudio] plays its sound at the same speed with the pitch kept.
     */
    val speed: Float = 1f,
    /** The speed curve (P4-09b) over the picture from [trimInUs] to [trimOutUs] in playing order; wins over [speed]. Null is the constant speed. */
    val speedCurve: List<SpeedPoint>? = null,
    /**
     * Plays [trimInUs] to [trimOutUs] from the last frame to the first, the sound too (P4-10). The engine swaps such a clip for a prepared reversed copy
     * ([withPreparedClips]) before it builds the composition, so no builder ever plays one backward itself.
     */
    val reversed: Boolean = false,
    /** Where it plays slower than filmed, pictures are drawn between the file's own (L-59): it is swapped for a prepared copy like a [reversed] one. */
    val smoothSlow: Boolean = false,
    /** How the clip arrives, leaves and moves (L-43), on top of its [transform] or keyframes; null when it has no animation. */
    val motion: ClipMotion? = null,
    /**
     * An animated clip at its standard place over its own blurred copy: the two move as one picture over black. Drawn like other framed clips it would lose its
     * blur (see [isFramed]), and the bars would turn black the moment an animation is picked.
     */
    val movesWhole: Boolean = false,
) : MainVideoSegment {
    /** How the picture maps to the timeline (constant or curve), the same mapping the project's clip uses. */
    val retime: Retime by lazy { SpeedCatalog.retimeOf(speed, speedCurve, trimOutUs - trimInUs) }

    override val durationUs: Long get() = retime.timelineLengthUs

    /**
     * True when the clip is drawn with a framing pass over the whole-frame background: it is [movable], its fixed [transform] isn't standard, its keyframes
     * move, size or turn it, or it is animated.
     */
    val isFramed: Boolean
        get() = movable || motion != null || if (keyframes.isEmpty()) !ClipFrameCatalog.isStandard(transform) else keyframes.any { !ClipFrameCatalog.isStandard(it.look.transform) }

    /** The framing [relativeUs] after the clip starts: the keyframes' look, or [transform], and the animations over it. The one function the preview and the export both draw by. */
    fun framingAt(relativeUs: Long): Transform {
        val placed = interpolatedLook(keyframes, relativeUs)?.transform ?: transform
        return motion?.moved(placed, relativeUs) ?: placed
    }

    /** How solid the clip is over the background [relativeUs] after it starts (L-43): 1 unless an animation fades it. */
    fun fadeAt(relativeUs: Long): Float = motion?.alphaAt(relativeUs) ?: 1f

    /** The speed at the clip's first or last ([atEnd]) frame, which footage beside the clip plays at. */
    fun edgeSpeed(atEnd: Boolean): Float = SpeedCatalog.edgeSpeedOf(speed, speedCurve, atEnd)

    /** A photo: shown for [durationUs] instead of being trimmed. */
    val isStill: Boolean get() = source.kind == MediaKind.IMAGE
}

/**
 * A video or photo floating over the main video (P4-01). Only the part from [trimInUs] to [trimOutUs] plays, with its own sound at [volume] when [playsOwnAudio] (P4-01b). Where it
 * sits comes from [transform] and [opacity] through [OverlayRender].
 */
internal data class OverlayClip(
    val itemId: String,
    val source: MediaRef,
    val trimInUs: Long,
    val trimOutUs: Long,
    /** The picture's size as shown, after the crop and turns (P4-16); the scale-1 size of the overlay is this picture fitted inside the canvas. */
    val pixelSize: PixelSize,
    val transform: Transform,
    val opacity: Float,
    /** The crop, quarter turns and mirrors (P4-16): done first, before the key. */
    val geometry: ClipGeometry = ClipGeometry.NONE,
    /** True for an overlay video with its own sound that plays: not a photo, a silent file, detached sound or a muted layer; at 0% only in a preview's plan. */
    val playsOwnAudio: Boolean = false,
    /** 1 is the original loudness; only used when [playsOwnAudio]. 1 when the clip has [keyframes]. */
    val volume: Float = 1f,
    /** The overlay's motion over time (P4-02), counted from where this clip starts showing; they take over [transform] and [opacity] (and the volume). */
    val keyframes: List<Keyframe> = emptyList(),
    /** The green screen (P4-04): removed from the picture before it is scaled to its drawn size, so the layers beneath show through. Null is off. */
    val chromaKey: ChromaKey? = null,
    /** The shape mask (P4-03b): after the key, in the clip's own box, before the compositor moves, scales and turns it. Null is none. */
    val mask: ClipMask? = null,
    /** The filter and adjustments (P4-07): after the key and the scaling to the drawn size, before the mask. Neutral is none. */
    val look: ClipLook = ClipLook.NONE,
    /** The removed background (P4-13), as [VisualClip.cutOut]. */
    val cutOut: ClipCutOut? = null,
    /** As [VisualClip.censors]. */
    val censors: ClipCensors? = null,
    /** As [VisualClip.steady]. */
    val steady: ClipByPicture? = null,
    /** As [VisualClip.eyes]. */
    val eyes: ClipByPicture? = null,
    /** As [VisualClip.cleanUp]. */
    val cleanUp: SoundCleanUp? = null,
    /** As [VisualClip.voice]. */
    val voice: VoiceChoice? = null,
    /** How fast the clip plays (P4-09a), as [VisualClip.speed]; 1 for a photo. */
    val speed: Float = 1f,
    /** The speed curve (P4-09b), as [VisualClip.speedCurve]. */
    val speedCurve: List<SpeedPoint>? = null,
    /** Plays backward (P4-10), as [VisualClip.reversed]. */
    val reversed: Boolean = false,
    /** As [VisualClip.smoothSlow]. */
    val smoothSlow: Boolean = false,
    /** As [VisualClip.motion]. */
    val motion: ClipMotion? = null,
    /** How it mixes with what is beneath it (P4-03a). */
    val blend: ClipBlend = ClipBlend.NORMAL,
) : OverlaySegment {
    /** As [VisualClip.retime]. */
    val retime: Retime by lazy { SpeedCatalog.retimeOf(speed, speedCurve, trimOutUs - trimInUs) }

    override val durationUs: Long get() = retime.timelineLengthUs

    /** Whether [lookAt] changes over time, so the overlay is placed frame by frame. */
    val moves: Boolean get() = keyframes.isNotEmpty() || motion != null

    /** How the overlay looks [relativeUs] after it starts showing: the keyframes' look, or [transform] and [opacity], and the animations over it. */
    fun lookAt(relativeUs: Long): ItemLook {
        val placed = interpolatedLook(keyframes, relativeUs) ?: ItemLook(transform.centerX, transform.centerY, transform.scale, transform.rotationDegrees, opacity)
        return motion?.moved(placed, relativeUs) ?: placed
    }

    /** A photo: shown for [durationUs] instead of being trimmed. */
    val isStill: Boolean get() = source.kind == MediaKind.IMAGE
}

/** Overlay clips and gaps that follow each other from time 0 to the end of the video: one layer of the stack. */
internal data class OverlayLayer(
    val trackId: String,
    val segments: List<OverlaySegment>,
) {
    /** Whether one of its clips plays sound, so its sequence needs an audio track. */
    val hasAudio: Boolean get() = segments.any { it is OverlayClip && it.playsOwnAudio }
}

/** A sound on an audio lane: a meme sound, imported audio or a clip's detached audio. */
internal data class SoundClip(
    val itemId: String,
    val source: MediaRef,
    val trimInUs: Long,
    val trimOutUs: Long,
    /** 1 is the original loudness; 0 only in a preview's plan (export plans leave silent clips out). */
    val volume: Float,
    /** The Audio effects panel's settings (P3-09); preview and export build the same processors from them. */
    val effects: AudioEffects = AudioEffects(),
    /**
     * How long the whole clip lasts on the timeline, µs, before the end of the video cut it: Fade out counts back from
     * here, so a clip that runs past the end still fades at its own end. Equals [durationUs] when nothing was cut.
     */
    val clipLengthUs: Long = effects.timelineLengthOf(trimOutUs - trimInUs),
    /**
     * How long the echo and the voice ring on after the clip, µs: the effects' tail, shortened where the end of the video comes
     * first. The sound is built that long, so its lane is busy for [durationUs].
     */
    val tailUs: Long = 0,
    /** The volume over time (P4-02), counted from the clip's start; [volume] is 1 when there are any. */
    val keyframes: List<Keyframe> = emptyList(),
    /** How the sound is cleaned up (L-53), before its [effects]; null is as recorded. */
    val cleanUp: SoundCleanUp? = null,
    /** Which part of the sound plays (L-61), before its cleaning; null is all of it. */
    val voice: VoiceChoice? = null,
) : AudioSegment {
    // Timeline length: the part of the source that plays, at the effects' speed, plus the tail that rings after it.
    override val durationUs: Long get() = effects.timelineLengthOf(trimOutUs - trimInUs) + tailUs
}

/**
 * A caption over the video from [startUs] until [endUs] (composition time), drawn with the caption renderer by the
 * rules in spec P1-10 → Caption rendering.
 */
internal data class CaptionClip(
    val itemId: String,
    val startUs: Long,
    val endUs: Long,
    val text: String,
    val style: CaptionStyle,
    val transform: Transform,
    /** The caption's motion over time (P4-02), counted from [startUs]; it takes over [transform]. */
    val keyframes: List<Keyframe> = emptyList(),
    /** The caption's animations (P4-11) and where its loop starts; all null draws the caption still. */
    val animIn: TextAnim? = null,
    val animOut: TextAnim? = null,
    val animLoop: TextAnim? = null,
    val loopOffsetUs: Long = 0L,
    /** The whole caption's length on the timeline: the Out animation counts back from its end even where the video cuts the caption short. */
    val lengthUs: Long = endUs - startUs,
    /** How many user-perceived characters the words have (Typewriter and Erase reveal them one by one), counted once when the plan is built. */
    val clusterCount: Int = 0,
) {
    /** Whether any animation is set: the overlay then asks [animateInto] every frame. */
    val isAnimated: Boolean get() = animIn != null || animOut != null || animLoop != null

    /** Whether it shows at composition time [timeUs]. */
    fun isShownAt(timeUs: Long): Boolean = timeUs >= startUs && timeUs < endUs

    /** Fills [frame] with what the animations do at composition time [timeUs] (identity when there are none); allocates nothing. */
    fun animateInto(frame: TextAnimationFrame, timeUs: Long) {
        if (!isAnimated) return frame.setIdentity()
        frame.evaluate(animIn, animOut, animLoop, loopOffsetUs, lengthUs, clusterCount, itemId.hashCode(), timeUs - startUs)
    }

    /** Where, how big and how turned the caption is at composition time [timeUs]. */
    fun transformAt(timeUs: Long): Transform = interpolatedLook(keyframes, timeUs - startUs)?.transform ?: transform
}

/**
 * A sticker over the video from [startUs] until [endUs] (composition time), drawn by the sticker overlay (P4-12a). [trimInUs] is its loop phase at [startUs]; the size of
 * [source] as measured sizes its box on the canvas (the photo editor's sticker rule), and a picture whose size isn't known is a square.
 */
internal data class StickerClip(
    val itemId: String,
    val startUs: Long,
    val endUs: Long,
    val source: MediaRef,
    val transform: Transform,
    val opacity: Float,
    val trimInUs: Long,
    /** The sticker's motion over time (P4-02), counted from [startUs]; it takes over [transform] and [opacity]. */
    val keyframes: List<Keyframe> = emptyList(),
    /** The sound a mouth says (L-38); it takes over the loop. */
    val mouth: MouthTrack? = null,
    /** As [VisualClip.motion]. */
    val motion: ClipMotion? = null,
) {
    /** Whether it shows at composition time [timeUs]. */
    fun isShownAt(timeUs: Long): Boolean = timeUs >= startUs && timeUs < endUs

    /** The number of the picture that shows at [timeUs] when the loop would show [looping]: a mouth's follows its sound. */
    inline fun frameAt(timeUs: Long, looping: () -> Int): Int = mouth?.frameAt(timeUs, startUs, trimInUs) ?: looping()

    /** Where, how big, how turned and how solid the sticker is at composition time [timeUs]. */
    fun lookAt(timeUs: Long): ItemLook {
        val placed = interpolatedLook(keyframes, timeUs - startUs) ?: ItemLook(transform.centerX, transform.centerY, transform.scale, transform.rotationDegrees, opacity)
        return motion?.moved(placed, timeUs - startUs) ?: placed
    }
}

/** Sounds that play one after another, from one meme sound or audio track. */
internal data class AudioLane(
    val trackId: String,
    val kind: TrackKind,
    val segments: List<AudioSegment>,
)

/** A clip's removed background or body effect (L-54) as the engine draws it (P4-13). The cut lives in the original file's own time, so [sourcePath] and [span] are the original's (see [PlayedSpan]). */
internal data class ClipCutOut(
    val itemId: String,
    /** The file's own picture size (before any turn or crop), which the brush strokes' units are relative to; null when unknown (no strokes are drawn). */
    val pictureSize: PixelSize?,
    val settings: VideoCutOut,
    /** The original file, relative to the files directory: the cache's key. */
    val sourcePath: String,
    val span: PlayedSpan,
) {
    /** False while the background stays (a body effect alone): the canvas background is then bars around the clip, as for any clip. */
    val leavesHoles: Boolean get() = !settings.keepsBackground

    /** As [PlayedSpan.sourceTimeAt]. */
    fun sourceTimeAt(retime: Retime, offsetUs: Long): Long = span.sourceTimeAt(retime, offsetUs)
}
