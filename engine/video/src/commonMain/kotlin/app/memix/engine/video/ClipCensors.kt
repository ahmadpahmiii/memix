package app.memix.engine.video

import app.memix.core.model.project.CensorCatalog
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.ClipCensor
import app.memix.core.model.project.Retime
import kotlin.math.ceil
import kotlin.math.min

/**
 * The part of a clip's original file it plays, [trimInUs] to [trimOutUs], backward when [reversed]. Kept apart from the plan clip's own source and trim because a reversed clip is swapped for
 * a prepared copy of the file ([app.memix.engine.video.copies.withPreparedClips]) while its removed background and its censors live in the original file's time.
 */
internal data class PlayedSpan(val trimInUs: Long, val trimOutUs: Long, val reversed: Boolean) {
    /** The original file's time shown [offsetUs] after the clip starts, for a clip with [retime]; the same mapping as `MediaClip.sourceTimeAt`. */
    fun sourceTimeAt(retime: Retime, offsetUs: Long): Long = sourceTimeOf(retime.sourceOf(offsetUs.coerceAtLeast(0)))

    /** The original file's time once [span] of the part has played. */
    fun sourceTimeOf(span: Long): Long {
        val at = if (reversed) trimOutUs - span else trimInUs + span
        // A reversed clip's first frame is the range's end, which is one past its last frame: held inside the range.
        return at.coerceIn(trimInUs, maxOf(trimInUs, trimOutUs - 1))
    }

    companion object {
        /** The one frame at [sourceTimeUs], however long it is shown. */
        fun heldAt(sourceTimeUs: Long) = PlayedSpan(sourceTimeUs, sourceTimeUs + 1, reversed = false)
    }
}

/** A clip's censors as the engine draws them (L-46): on the file's own upright picture, before anything else is done to it. */
internal data class ClipCensors(val censors: List<ClipCensor>, val span: PlayedSpan) {
    /** Hands [draw] each censor's numbers for the frame [offsetUs] after the clip starts, for a picture of [widthPx] x [heightPx]. */
    inline fun forEachAt(retime: Retime, offsetUs: Long, widthPx: Int, heightPx: Int, draw: (CensorPatch) -> Unit) {
        val timeUs = span.sourceTimeAt(retime, offsetUs)
        for (censor in censors) CensorPatch.of(censor, timeUs, widthPx, heightPx)?.let(draw)
    }
}

/**
 * One censor on one frame, in pixels of the picture with rows counted from the top. What is under it is first averaged into a small picture of [cells] x [cells], each the mean of a square of
 * [cellPx], from ([originX], [originY]): that is where the detail is lost. Pixelate shows those cells as they are; Blur softens them ([blurSigmaCells]) and shows them enlarged smoothly.
 * The cells hang on the square, so they move with what they hide. The strengths are the photo editor's ([CensorCatalog]).
 */
internal class CensorPatch private constructor(
    val mode: CensorMode,
    /** The part of the picture that is covered, whole pixels, not empty. */
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val originX: Float,
    val originY: Float,
    val cellPx: Float,
    val cells: Int,
    /** The blur over the small picture, in its cells; 0 for Pixelate. */
    val blurSigmaCells: Float,
) {
    companion object {
        /** The most cells a side, and always a blur's: three per sigma over the square (about 2.8 sigma wide) and more than two sigma around it. */
        const val MAX_CELLS = 22

        /** The mean of a cell is taken from this many places each way. */
        const val TAPS = 8

        /** How far the blur reads each way, in cells: more than two and a half sigma. */
        const val BLUR_REACH_CELLS = 8
        private const val CELLS_PER_SIGMA = 3f

        /** Null when the square is outside the picture. */
        fun of(censor: ClipCensor, sourceTimeUs: Long, widthPx: Int, heightPx: Int): CensorPatch? {
            val spot = censor.spotAt(sourceTimeUs)
            val short = min(widthPx, heightPx)
            val side = spot.size * short
            val centerX = spot.centerX * widthPx
            val centerY = spot.centerY * heightPx
            val left = (centerX - side / 2).toInt().coerceAtLeast(0)
            val top = (centerY - side / 2).toInt().coerceAtLeast(0)
            val right = ceil(centerX + side / 2).toInt().coerceAtMost(widthPx)
            val bottom = ceil(centerY + side / 2).toInt().coerceAtMost(heightPx)
            if (left >= right || top >= bottom) return null
            val isPixelated = censor.mode == CensorMode.PIXELATE
            val sigma = CensorCatalog.sigmaS(spot.size, CensorCatalog.DEFAULT_STRENGTH) * short
            val cell = if (isPixelated) CensorCatalog.blockS(spot.size, CensorCatalog.DEFAULT_STRENGTH) * short else sigma / CELLS_PER_SIGMA
            // Two more pixels than the square, which is rounded outward to whole ones.
            val cells = if (isPixelated) ceil((side + 2) / cell).toInt().coerceIn(1, MAX_CELLS) else MAX_CELLS
            val half = cells * cell / 2
            return CensorPatch(censor.mode, left, top, right, bottom, centerX - half, centerY - half, cell, cells, if (isPixelated) 0f else CELLS_PER_SIGMA)
        }
    }
}
