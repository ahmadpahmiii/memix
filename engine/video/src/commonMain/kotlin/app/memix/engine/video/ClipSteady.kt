package app.memix.engine.video

import app.memix.core.domain.project.steadyMovesOf
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.Retime
import app.memix.core.model.project.SteadyMoves
import app.memix.core.model.project.TrackKind
import app.memix.engine.video.copies.PreparedPiece
import app.memix.engine.video.copies.SmoothSlow
import kotlin.math.ceil
import kotlin.math.floor

/**
 * A clip played without the camera's shake (L-58): the file's own upright picture, after the censors and the removed background and before the crop, is drawn moved, turned and a little enlarged,
 * by other numbers for every picture. Which picture of the file is on screen must be right to the picture: the numbers of the one next to it would put half the shake back.
 */
internal data class ClipSteady(
    private val moves: SteadyMoves,
    private val span: PlayedSpan,
    /** Set when the clip plays a prepared copy. */
    private val prepared: PreparedPiece? = null,
) {
    /** Fills [into] as [SteadyMoves.at] does, for the frame drawn [offsetUs] after the clip starts. */
    fun at(retime: Retime, offsetUs: Long, into: FloatArray) {
        val timeUs = span.sourceTimeAt(retime, offsetUs)
        when (prepared) {
            is PreparedPiece.Forward -> moves.at(timeUs, into, isInBetween = true)
            // Turned around, a picture shows from where the next one was filmed, one picture of the clip later in playing order.
            is PreparedPiece.Backward -> if (prepared.smooth) moves.at(span.sourceTimeAt(retime, offsetUs + SmoothSlow.PICTURE_US), into, isInBetween = true) else moves.at(filmedTimeIn(prepared, timeUs), into)
            else -> moves.at(timeUs, into)
        }
    }

    /** One picture, however long it is shown. */
    fun held(sourceTimeUs: Long) = ClipSteady(moves, PlayedSpan.heldAt(sourceTimeUs))

    // A copy shows picture i from where the file shows the next one, so the file's time there is the end of the picture, which lasts a thirtieth of a second or longer.
    private fun filmedTimeIn(copy: PreparedPiece.Backward, timeUs: Long): Long {
        // shortcut: of a file with 60 pictures a second the copy keeps every other one, and this may take the one next to it; write the kept times beside the copy if such a clip trembles.
        val gridFromUs = copy.gridFromUs ?: return timeUs + moves.endOfPicturesBefore(copy.copyEndUs) - copy.copyEndUs - COPY_FRAME_US
        // The copy's frames are thirtieths of a second counted from the start of its range; the frame on screen began at or before this time.
        val frames = ceil((copy.copyEndUs - gridFromUs) / GRID_US - NEARLY)
        val frame = floor((copy.copyEndUs - timeUs + CLOCK_US) / GRID_US)
        return gridFromUs + ((frames - 1 - frame) * GRID_US).toLong()
    }

    companion object {
        private const val CLOCK_US = 500L
        private const val COPY_FRAME_US = 31_000L
        private const val GRID_US = 1_000_000 / 30.0
        private const val NEARLY = 0.01

        /** How [clip] is steadied where it plays [span] of its file; null when it plays as filmed. */
        fun of(project: Project, clip: MediaClip, trimInUs: Long, trimOutUs: Long, reversed: Boolean): ClipSteady? {
            val moves = project.steadyMovesOf(clip) ?: return null
            return ClipSteady(moves, clip.freeze?.let { PlayedSpan.heldAt(it.sourceTimeUs) } ?: PlayedSpan(trimInUs, trimOutUs, reversed))
        }
    }
}

/** The overlays with their steadying (L-58), found by the clip they were cut from. */
internal fun List<OverlayLayer>.steadiedBy(project: Project): List<OverlayLayer> {
    val clips = project.video?.tracks.orEmpty().filter { it.kind == TrackKind.OVERLAY }.flatMap { it.items }.filterIsInstance<MediaClip>().filter { it.steady != null }.associateBy { it.id }
    if (clips.isEmpty()) return this
    return map { layer ->
        layer.copy(segments = layer.segments.map { if (it is OverlayClip) it.copy(steady = clips[it.itemId]?.let { clip -> ClipSteady.of(project, clip, it.trimInUs, it.trimOutUs, it.reversed) }) else it })
    }
}
