package app.memix.engine.video.copies

import app.memix.core.domain.video.CopyKind
import app.memix.core.model.project.KeptSound
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.SpeedCatalog
import app.memix.core.model.project.SpeedPoint
import app.memix.engine.video.ClipCensors
import app.memix.engine.video.CompositionPlan
import app.memix.engine.video.Gap
import app.memix.engine.video.MainVideoSegment
import app.memix.engine.video.OverlayClip
import app.memix.engine.video.OverlaySegment
import app.memix.engine.video.PlayedSpan
import app.memix.engine.video.SoundClip
import app.memix.engine.video.VisualClip
import app.memix.engine.video.voice.VoiceChoice
import kotlin.math.roundToInt

/**
 * One prepared copy of a part of a source file, for a clip that can't be played from the file itself: the part from [startUs] to [endUs] of [source], played from the end to the start when
 * [reversed] (P4-10), with pictures drawn between the file's own when [smooth] is set (L-59). A copy serves every clip whose part lies inside it, one with a speed curve only its own.
 * With [sound] it is no copy of the picture but what the phone needs to play only that part of the sound (L-61).
 */
internal data class CopyKey(val source: MediaRef, val startUs: Long, val endUs: Long, val reversed: Boolean, val smooth: SmoothSlow? = null, val sound: KeptSound? = null) {
    val spanUs: Long get() = endUs - startUs

    val kind: CopyKind get() = if (sound != null) CopyKind.VOICE else if (smooth != null) CopyKind.SMOOTH else CopyKind.REVERSE

    /** How many µs of pictures at the usual rate have to be written for it: what the copy's size and the time it takes go by. */
    val workUs: Long get() = if (smooth == null) spanUs else SpeedCatalog.retimeOf(smooth.speed, smooth.curve, spanUs).timelineLengthUs

    /** What the copy's file name says besides the source and the part: empty for one that is only reversed. */
    val tag: String get() = if (smooth == null) "" else (if (reversed) "b" else "f") + smooth.tag

    /**
     * Where each picture of the all-intra file goes in the copy, µs: [startsUs] are their times in that file, ascending. A smooth copy's pictures come at the usual rate there, each standing for
     * one the clip plays, so one the encoder left out leaves its place empty ([nudgeUs]: see [SmoothSlow.startsUs]).
     */
    fun newStartsUs(startsUs: LongArray, nudgeUs: Long): LongArray {
        if (smooth == null) return ReverseMath.reversedStartsUs(startsUs, ReverseMath.spanOf(startsUs, SmoothSlow.PICTURE_US))
        val places = smooth.startsUs(spanUs, nudgeUs)
        return LongArray(startsUs.size) { frame ->
            val picture = ((startsUs[frame] + SmoothSlow.PICTURE_US / 2) / SmoothSlow.PICTURE_US).toInt().coerceIn(places.indices)
            places[if (reversed) places.lastIndex - picture else picture]
        }
    }

    /** Whether the copy made for this key can play what [other] needs. */
    fun serves(other: CopyKey): Boolean =
        source == other.source && reversed == other.reversed && smooth == other.smooth && sound == other.sound &&
            if (smooth?.curve != null) startUs == other.startUs && endUs == other.endUs else startUs <= other.startUs && endUs >= other.endUs
}

/** How a smoothly slowed clip plays (L-59): [speed], or [curve] over its part in playing order. The copy holds one picture for each it shows, so every step is the same length. */
internal data class SmoothSlow(val speed: Float, val curve: List<SpeedPoint>?) {
    /** The shortest time between two of the copy's pictures, µs of the file. */
    val finestGapUs: Long get() = (SpeedCatalog.slowestSpeedOf(speed, curve) * PICTURE_US).toLong()

    val tag: String get() = curve?.joinToString("-") { "${(it.positionFraction * 10_000).roundToInt()}.${(it.speed * 1_000).roundToInt()}" } ?: "${(speed * 1_000).roundToInt()}"

    /**
     * When each picture shows, in µs of the file counted in playing order from the clip's start: one for every picture the clip plays. [nudgeUs] moves all but the first a hair off the clip's
     * steps, so that a player that keeps time a little differently doesn't show one of them twice or not at all.
     */
    fun startsUs(spanUs: Long, nudgeUs: Long): LongArray {
        val retime = SpeedCatalog.retimeOf(speed, curve, spanUs)
        val count = (retime.timelineLengthUs * PICTURES_PER_SECOND / MICROS_PER_SECOND).toInt().coerceAtLeast(1)
        return LongArray(count) { i -> if (i == 0) 0L else retime.sourceOf(i * MICROS_PER_SECOND / PICTURES_PER_SECOND) + nudgeUs }
    }

    /** Which moments of the file those pictures show, µs from the part's start, ascending: the same moments, or for a part that plays backward the ones at their ends. */
    fun filmedUs(startsUs: LongArray, spanUs: Long, reversed: Boolean): LongArray =
        if (reversed) LongArray(startsUs.size) { i -> if (i == 0) 0L else spanUs - startsUs[startsUs.size - i] } else startsUs

    companion object {
        // shortcut: a clip exported at 60 pictures a second still gets 30 of its own; make it 60 when 60 fps exports are common.
        const val PICTURES_PER_SECOND = 30L
        const val PICTURE_US = 1_000_000L / PICTURES_PER_SECOND
        private const val MICROS_PER_SECOND = 1_000_000L
    }
}

/** What such a clip plays while the plan is built. */
internal sealed interface PreparedPiece {
    /**
     * A reversed copy, [copy] naming it: it holds [CopyKey.source]'s part ending at [copyEndUs] (the part's end) played from the end to the start, so
     * source time t is at `copyEndUs - t` in the copy. Its frames are the file's own; with [gridFromUs] they are thirtieths of a second of the file counted from there; when [smooth], they are
     * drawn for the clip's speed.
     */
    data class Backward(val copy: MediaRef, val copyEndUs: Long, val gridFromUs: Long? = null, val smooth: Boolean = false) : PreparedPiece

    /** A smooth copy that plays forward: source time t is at `t - copyStartUs` in [copy]. */
    data class Forward(val copy: MediaRef, val copyStartUs: Long) : PreparedPiece

    /** The reversed copy isn't ready: the clip holds [picture], its first frame, as a silent still. */
    data class Still(val picture: MediaRef) : PreparedPiece

    /** What plays only a part of the sound (L-61): the file at [path], made for [range]. On Android it says where the voice is, on iOS it is the sound itself. */
    data class Sound(val path: String, val range: CopyKey) : PreparedPiece
}

private fun VisualClip.copyKey(): CopyKey? = if (reversed || smoothSlow) CopyKey(source, trimInUs, trimOutUs, reversed, if (smoothSlow) SmoothSlow(speed, speedCurve) else null) else null

private fun OverlayClip.copyKey(): CopyKey? = if (reversed || smoothSlow) CopyKey(source, trimInUs, trimOutUs, reversed, if (smoothSlow) SmoothSlow(speed, speedCurve) else null) else null

private fun VoiceChoice.copyKey() = CopyKey(source, span.trimInUs, span.trimOutUs, span.reversed, sound = kept)

/** Every item of the plan that needs a copy, with the copies it needs: (item id, key). */
internal fun CompositionPlan.preparedItems(): List<Pair<String, CopyKey>> =
    mainVideo.filterIsInstance<VisualClip>().flatMap { clip -> listOfNotNull(clip.copyKey(), clip.voice?.copyKey()).map { clip.itemId to it } } +
        overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().flatMap { clip -> listOfNotNull(clip.copyKey(), clip.voice?.copyKey()).map { clip.itemId to it } } +
        audioLanes.flatMap { it.segments }.filterIsInstance<SoundClip>().mapNotNull { sound -> sound.voice?.let { sound.itemId to it.copyKey() } }

/** The copies the plan's clips need. */
internal fun CompositionPlan.copyKeys(): Set<CopyKey> = preparedItems().map { it.second }.toSet()

/**
 * This plan with every clip that needs a copy swapped for what [pieceOf] gives for it, so the builders only ever play a file forward: a clip with a copy
 * plays it over the same part and keeps everything else (speed, volume, framing); one with a [PreparedPiece.Still] becomes a silent photo of the
 * same length. With no piece a reversed clip becomes a gap (not even a first frame could be read), one that is only smooth plays the file itself, and one that keeps
 * only its voice (or only the rest) plays all of its sound.
 */
internal fun CompositionPlan.withPreparedClips(pieceOf: (CopyKey) -> PreparedPiece?): CompositionPlan {
    if (copyKeys().isEmpty()) return this
    // The still is the clip's first frame, so what hides something stays where it is on that frame.
    fun ClipCensors.held() = copy(span = PlayedSpan.heldAt(span.trimOutUs - 1))
    fun VoiceChoice.swapped() = copy(prepared = pieceOf(copyKey()) as? PreparedPiece.Sound)
    fun MainVideoSegment.swapped(): MainVideoSegment {
        val key = (this as? VisualClip)?.copyKey() ?: return this
        return when (val piece = pieceOf(key)) {
            is PreparedPiece.Backward -> copy(source = piece.copy, trimInUs = piece.copyEndUs - trimOutUs, trimOutUs = piece.copyEndUs - trimInUs, reversed = false, smoothSlow = false, steady = steady?.copy(prepared = piece), eyes = eyes?.copy(prepared = piece))
            is PreparedPiece.Forward -> copy(source = piece.copy, trimInUs = trimInUs - piece.copyStartUs, trimOutUs = trimOutUs - piece.copyStartUs, smoothSlow = false, steady = steady?.copy(prepared = piece), eyes = eyes?.copy(prepared = piece))
            is PreparedPiece.Still -> copy(source = piece.picture, trimInUs = 0, trimOutUs = durationUs, speed = 1f, speedCurve = null, playsOwnAudio = false, reversed = false, smoothSlow = false, censors = censors?.held(), steady = steady?.held(trimOutUs - 1), eyes = eyes?.held(trimOutUs - 1))
            is PreparedPiece.Sound, null -> if (reversed) Gap(durationUs) else copy(smoothSlow = false)
        }
    }
    fun OverlaySegment.swapped(): OverlaySegment {
        val key = (this as? OverlayClip)?.copyKey() ?: return this
        return when (val piece = pieceOf(key)) {
            is PreparedPiece.Backward -> copy(source = piece.copy, trimInUs = piece.copyEndUs - trimOutUs, trimOutUs = piece.copyEndUs - trimInUs, reversed = false, smoothSlow = false, steady = steady?.copy(prepared = piece), eyes = eyes?.copy(prepared = piece))
            is PreparedPiece.Forward -> copy(source = piece.copy, trimInUs = trimInUs - piece.copyStartUs, trimOutUs = trimOutUs - piece.copyStartUs, smoothSlow = false, steady = steady?.copy(prepared = piece), eyes = eyes?.copy(prepared = piece))
            is PreparedPiece.Still -> copy(source = piece.picture, trimInUs = 0, trimOutUs = durationUs, speed = 1f, speedCurve = null, playsOwnAudio = false, reversed = false, smoothSlow = false, censors = censors?.held(), steady = steady?.held(trimOutUs - 1), eyes = eyes?.held(trimOutUs - 1))
            is PreparedPiece.Sound, null -> if (reversed) Gap(durationUs) else copy(smoothSlow = false)
        }
    }
    return copy(
        mainVideo = mainVideo.map { segment -> segment.swapped().let { if (it is VisualClip) it.copy(voice = it.voice?.swapped()) else it } },
        overlays = overlays.map { layer -> layer.copy(segments = layer.segments.map { segment -> segment.swapped().let { if (it is OverlayClip) it.copy(voice = it.voice?.swapped()) else it } }) },
        audioLanes = audioLanes.map { lane -> lane.copy(segments = lane.segments.map { if (it is SoundClip) it.copy(voice = it.voice?.swapped()) else it }) },
    )
}
