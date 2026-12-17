package app.memix.engine.video

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMutableCompositionTrack
import platform.CoreMedia.CMTimeRangeMake
import platform.Foundation.NSError
import kotlinx.cinterop.ObjCObjectVar

/** A piece of a clip's picture and how long it lasts on the timeline: speed is the ratio of the two. Offsets and lengths in µs. */
internal data class SpeedPiece(val sourceOffsetUs: Long, val sourceLengthUs: Long, val timelineLengthUs: Long)

/**
 * Appends source ranges to one [AVMutableCompositionTrack] in timeline order, which is the only order the engine builds in. It tracks where the track ends so
 * a gap is a real empty range (never an insert past the end, whose result AVFoundation leaves to chance), and it applies speed with `scaleTimeRange`.
 */
@OptIn(ExperimentalForeignApi::class)
internal class AvTrackWriter(val track: AVMutableCompositionTrack) {
    /** Where the content of the track ends on the timeline, µs. */
    var endUs: Long = 0L
        private set

    /** Pads the track with empty time up to [timeUs]; does nothing when it already reaches that far. */
    fun padTo(timeUs: Long) {
        if (timeUs <= endUs) return
        track.insertEmptyTimeRange(CMTimeRangeMake(microsToCMTime(endUs), microsToCMTime(timeUs - endUs)))
        endUs = timeUs
    }

    /**
     * Puts [sourceLengthUs] of [from], starting [sourceStartUs] into the file, at [atUs] on the timeline, then plays each of [pieces] (offsets counted from the
     * start of that range) in its own timeline length. Returns false, leaving the track as it was, when AVFoundation refuses the range.
     */
    fun append(from: AVAssetTrack, sourceStartUs: Long, sourceLengthUs: Long, atUs: Long, pieces: List<SpeedPiece>): Boolean {
        padTo(atUs)
        val inserted = insert(from, sourceStartUs, sourceLengthUs, atUs)
        if (!inserted) return false
        // From the last piece to the first: scaling one moves everything after it, never anything before.
        for (piece in pieces.asReversed()) {
            if (piece.sourceLengthUs == piece.timelineLengthUs || piece.sourceLengthUs <= 0 || piece.timelineLengthUs <= 0) continue
            track.scaleTimeRange(
                CMTimeRangeMake(microsToCMTime(atUs + piece.sourceOffsetUs), microsToCMTime(piece.sourceLengthUs)),
                microsToCMTime(piece.timelineLengthUs),
            )
        }
        endUs = atUs + pieces.sumOf { it.timelineLengthUs }
        return true
    }

    private fun insert(from: AVAssetTrack, sourceStartUs: Long, sourceLengthUs: Long, atUs: Long): Boolean = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        track.insertTimeRange(
            CMTimeRangeMake(microsToCMTime(sourceStartUs), microsToCMTime(sourceLengthUs)),
            from,
            microsToCMTime(atUs),
            error.ptr,
        )
    }
}
