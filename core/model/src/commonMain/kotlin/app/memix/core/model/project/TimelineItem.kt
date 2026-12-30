package app.memix.core.model.project

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Anything placed on a [Track]. Times are microseconds on the project timeline (CLAUDE.md rule 4). */
@Serializable
sealed interface TimelineItem {
    val id: String
    val startUs: Long
    val durationUs: Long
}

/**
 * A video or photo from the gallery on the main video or an overlay track.
 * For a photo, [trimInUs]..[trimOutUs] is simply how long it shows.
 *
 * On an overlay track (P4-01) the clip floats over the main video: [transform] and [opacity] place and fade it, [fit] and the
 * sound fields are not used (an overlay is silent until a later ticket gives it sound). On the main track the clip fills
 * the canvas by [fit], and [transform] is its framing on top of that (P4-16: move, size, turn; identity is the standard place).
 */
@Serializable
@SerialName("media_clip")
data class MediaClip(
    override val id: String,
    override val startUs: Long,
    val source: MediaRef,
    /** Where the clip starts inside the source file. */
    val trimInUs: Long,
    /** Where the clip ends inside the source file. */
    val trimOutUs: Long,
    /** 1 is the original loudness of the clip's own audio. */
    val volume: Float = 1f,
    /** True once the clip's audio was moved to its own clip on an audio track, so it no longer plays here. */
    val audioDetached: Boolean = false,
    val fit: FrameFit = FrameFit.FIT,
    /**
     * Where an overlay sits on the canvas (the same spec text and stickers use). Scale 1 is the picture fitted whole inside the
     * canvas ([OverlayCatalog.SCALE_RANGE]), so the shape of the picture is always kept.
     */
    val transform: Transform = Transform(),
    /** 1 draws an overlay fully, [OverlayCatalog.OPACITY_RANGE]'s start is the most see-through it gets. */
    val opacity: Float = 1f,
    /**
     * The clip's crop, quarter turns and mirrors (P4-16, the photo editor's [ImageEdit] reused; read through [geometry]) and its color look (P4-07,
     * [look]). Saved from schema 14, so P4-16 needed no bump; null is none.
     */
    val edit: ImageEdit? = null,
    /**
     * The clip's motion over time (P4-02); empty means [transform], [opacity] and [volume] hold for the whole clip. With keyframes
     * they take over and those three fields are not used (see [Keyframe]). A main clip has no opacity to key.
     */
    val keyframes: List<Keyframe> = emptyList(),
    /**
     * The clip's green screen (P4-04, schema 16): the color removed from the picture before anything else is drawn; null is off. Main
     * clips and overlays alike, video and photo. Split and Duplicate copy it, Replace keeps it.
     */
    val chromaKey: ChromaKey? = null,
    /**
     * The clip's shape mask (P4-03b, schema 17): only the part inside the shape shows (or outside, inverted); null is none. Applied after the
     * key and before framing, so it moves with the clip. Main clips and overlays alike. Split and Duplicate copy it, Replace keeps it.
     */
    val mask: ClipMask? = null,
    /**
     * How this main-track clip leads into the next one (P4-08, schema 20); null is a plain cut. It belongs to the clip before the cut, never moves
     * anything and never touches sound (see [Transition]). Only main-track clips carry one; the last clip's is always null.
     */
    val transitionOut: Transition? = null,
    /**
     * How fast the clip plays (P4-09a, schema 21): 0.1 to 100 (10 before schema 33), 1 is as filmed. Video only: a photo and a freeze frame ignore it ([SpeedCatalog.speedOf]).
     * The clip's length on the timeline is its trimmed span divided by it; the trim points stay in source time.
     */
    val speed: Float = 1f,
    /**
     * The speed over the clip as 2 to 8 points (P4-09b, saved from schema 21): where in the clip's own picture, in playing order, and how fast. When set it
     * wins over [speed]; [SpeedCatalog.retimeOf] is the one reader. Edits keep the points in step with the trim (split and trim re-base them).
     */
    val speedCurve: List<SpeedPoint>? = null,
    /** Whether the clip's own sound follows its speed or is off (P4-09a). Independent of [volume], [audioDetached] and the track's mute: the sound plays only if all allow it. */
    val soundMode: SpeedSound = SpeedSound.KEEP,
    /** Plays the trimmed span from its last frame to its first, the sound too (P4-10, schema 21). Video only; trims stay in source time, so the clip's start shows [trimOutUs]. */
    val reversed: Boolean = false,
    /** Set on a clip that holds one frame of its video (P4-10): a photo clip with a marker, see [FreezeSource]. */
    val freeze: FreezeSource? = null,
    /**
     * The clip's removed background (P4-13, schema 24): the settings only; the cut is cached per source frame outside the project. Null is none. Video clips on the
     * main track and overlays; Split and Duplicate copy it, Replace drops it (the cut belongs to the old file).
     */
    val cutOut: VideoCutOut? = null,
    /** How the clip arrives, leaves and moves (L-43, schema 29), on top of its place and keyframes, on the main track and as an overlay; null is none. Counted in timeline time. */
    val animation: TextAnimationSet? = null,
    /** What is hidden in the clip's picture (L-46, schema 31), first of all that is drawn; at most [ClipCensor.MAX_PER_CLIP]. Split and Duplicate copy them, Replace drops them. */
    val censors: List<ClipCensor> = emptyList(),
    /** How the clip's own sound is cleaned up (L-53, schema 35); null is as recorded. Split and Duplicate copy it, Detach audio moves it to the new sound, Replace drops it (it goes by the old file). */
    val cleanUp: SoundCleanUp? = null,
    /** How an overlay mixes with what is beneath it (P4-03a, schema 36). A main clip has nothing beneath and ignores it. Split and Duplicate copy it, Replace keeps it. */
    val blend: ClipBlend = ClipBlend.NORMAL,
    /** The clip played without the camera's shake (L-58, schema 38); null is as filmed. Split, Duplicate and a frozen frame copy it, Replace drops it (the shake is the old file's). */
    val steady: SteadyVideo? = null,
    /** Where the clip plays slower than filmed, pictures are drawn between the file's own so it moves evenly (L-59, schema 39). [SpeedCatalog.smoothsSlow] says whether that does anything. */
    val smoothSlow: Boolean = false,
    /** Which part of the clip's own sound plays, only the voice or only the rest (L-61, schema 41); null is all of it. Split and Duplicate copy it, Detach audio moves it to the new sound, Replace drops it. */
    val keptSound: KeptSound? = null,
    /** The person in the clip looks at the camera (L-68, schema 43); null is as filmed. Carried and dropped as [steady] is. */
    val eyeContact: EyeContact? = null,
) : TimelineItem {
    /** How much of the source plays, µs: the part between the trim points. */
    val sourceSpanUs: Long get() = trimOutUs - trimInUs

    /**
     * The source time shown [offsetUs] of timeline time after the clip starts: counted up from [trimInUs], or down from [trimOutUs] when [reversed]. The one
     * place that turns a place in the clip into a place in its file, so a reversed clip is handled the same everywhere (thumbnails, picks, a freeze frame).
     */
    fun sourceTimeAt(offsetUs: Long): Long {
        val span = retime.sourceOf(offsetUs)
        return if (reversed) trimOutUs - span else trimInUs + span
    }

    /** How the trimmed picture maps to the timeline (constant speed or curve), built once per clip value. Not saved. */
    val retime: Retime by lazy { SpeedCatalog.retimeOf(this) }

    // Derived, not saved, so it can never disagree with the trim points, the speed and the curve.
    override val durationUs: Long get() = retime.timelineLengthUs
}

/** How a clip whose shape differs from the canvas fills it. */
@Serializable
enum class FrameFit {
    /** The whole frame shows; the background fills the rest. */
    @SerialName("fit") FIT,

    /** The frame covers the canvas; the edges that don't fit are cropped. */
    @SerialName("fill") FILL,
}

/** A meme sound, imported audio, detached audio or voiceover. */
@Serializable
@SerialName("audio_clip")
data class AudioClip(
    override val id: String,
    override val startUs: Long,
    val source: MediaRef,
    val trimInUs: Long,
    val trimOutUs: Long,
    /** 1 is the sound's original loudness. */
    val volume: Float = 1f,
    /** The Audio effects panel's settings (P3-09); all off by default. The source file is never changed. */
    val effects: AudioEffects = AudioEffects(),
    /** The volume over time (P4-02); empty means [volume] holds. Only the volume of a keyframe's look is used. */
    val keyframes: List<Keyframe> = emptyList(),
    /** How the sound is cleaned up (L-53, schema 35), before its [effects]; null is as recorded. */
    val cleanUp: SoundCleanUp? = null,
    /** Which part of the sound plays, only the voice or only the rest (L-61, schema 41), before everything else; null is all of it. */
    val keptSound: KeptSound? = null,
) : TimelineItem {
    /** How much of the source plays, µs. */
    val sourceSpanUs: Long get() = trimOutUs - trimInUs

    // Derived, not saved: the part of the source that plays, at the effects' speed (P3-09: a speed change moves the end).
    override val durationUs: Long get() = effects.timelineLengthOf(sourceSpanUs)
}

@Serializable
@SerialName("text_item")
data class TextItem(
    override val id: String,
    override val startUs: Long,
    override val durationUs: Long,
    val text: String,
    val style: CaptionStyle,
    val transform: Transform = Transform(),
    /** The caption's place, size and turn over time (P4-02); empty means [transform] holds. */
    val keyframes: List<Keyframe> = emptyList(),
    /** How the caption arrives (P4-11, schema 22); null is none. An id this build can't draw is kept and draws nothing ([TextAnimationCatalog]). */
    val animIn: TextAnim? = null,
    /** How the caption leaves (P4-11); null is none. */
    val animOut: TextAnim? = null,
    /** A motion that repeats while the caption shows (P4-11); null is none. [TextAnim.durationUs] is one cycle. */
    val animLoop: TextAnim? = null,
    /**
     * Where in its cycle the loop is at the caption's first frame (P4-11): a split's right piece continues the loop in phase with the left
     * one by starting this far in. 0 for every caption that was never split.
     */
    val loopOffsetUs: Long = 0L,
) : TimelineItem {
    /** True when any of the three animations is set: the preview and the export then draw this caption per frame while it moves. */
    val hasAnimation: Boolean get() = animIn != null || animOut != null || animLoop != null
}

@Serializable
@SerialName("sticker_item")
data class StickerItem(
    override val id: String,
    override val startUs: Long,
    override val durationUs: Long,
    val source: MediaRef,
    val transform: Transform = Transform(),
    /** The sticker's look over time (P4-02); empty means [transform] holds. Rendered with the sticker lane (P4-12). */
    val keyframes: List<Keyframe> = emptyList(),
    /** How solid the sticker is (P4-12a, schema 23): [StickerAnimationCatalog.OPACITY_RANGE]; with keyframes their opacity takes over (see [Keyframe]). */
    val opacity: Float = 1f,
    /**
     * The loop phase at the item's first frame (P4-12a): the picture shown at timeline time t is the animation's frame at (t - [startUs]) + this, modulo the loop. Trimming
     * the start grows it by the cut-off part and a split's right piece continues from the left one, so a frame never changes its place on the timeline. 0 for a still
     * sticker and for a sticker as placed. With a [mouth] it is how far into the sound the item starts, and it doesn't loop.
     */
    val trimInUs: Long = 0L,
    /** The sound this mouth says (L-38): its picture follows the loudness instead of the loop. Null for every other sticker. */
    val mouth: MouthTrack? = null,
    /** How the sticker arrives, leaves and moves (L-43, schema 29), on top of its place and keyframes; null is none. */
    val animation: TextAnimationSet? = null,
) : TimelineItem {
    /** Whether the picture moves: the file has more than one frame. */
    val isAnimated: Boolean get() = source.animation != null
}

/**
 * A video effect applied to the whole composed frame, captions included, for as long as the item lasts (P4-06). [effectId] is one of the
 * [EffectCatalog] ids, saved forever; an id this build can't draw is kept and skipped. [intensity] is 0 (no effect) to 1.
 */
@Serializable
@SerialName("effect_item")
data class EffectItem(
    override val id: String,
    override val startUs: Long,
    override val durationUs: Long,
    val effectId: String,
    val intensity: Float,
    /** Where a Motion effect happens (L-30): it closes in on this square of the frame; null is the whole picture. The other effects ignore it. */
    val spot: EffectSpot? = null,
) : TimelineItem

/** A square on the canvas: its center as shares of the canvas's width and height, and its side as a share of the canvas's shorter side. It doesn't turn. */
@Serializable
data class EffectSpot(val centerX: Float = 0.5f, val centerY: Float = 0.5f, val size: Float = DEFAULT_SIZE) {
    companion object {
        /** About a head in a selfie. */
        const val DEFAULT_SIZE = 0.4f
        val SIZE_RANGE: ClosedFloatingPointRange<Float> = 0.1f..1f
    }
}
