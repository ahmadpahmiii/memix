package app.memix.engine.video

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.useContents
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.timeRange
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
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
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

    /** Why the last [append] was refused, from AVFoundation's own error; null before any refusal. */
    var lastError: String? = null
        private set

    /**
     * Puts [sourceLengthUs] of [from], starting [sourceStartUs] into the file, at [atUs] on the timeline, then plays each of [pieces] (offsets counted from the
     * start of that range) in its own timeline length. The clip lasts exactly [timelineLengthUs]: the last piece absorbs the rounding of the others, so
     * the next clip never starts inside this one. Anything already on the track from [atUs] on is removed first, for the same reason.
     * Returns false, leaving the track as it was, when AVFoundation refuses the range ([lastError] says why).
     */
    fun append(from: AVAssetTrack, sourceStartUs: Long, sourceLengthUs: Long, atUs: Long, timelineLengthUs: Long, pieces: List<SpeedPiece>): Boolean {
        if (atUs < endUs) {
            track.removeTimeRange(CMTimeRangeMake(microsToCMTime(atUs), microsToCMTime(endUs - atUs)))
            endUs = atUs
        }
        padTo(atUs)
        if (!insert(from, sourceStartUs, sourceLengthUs, atUs)) return false
        val fitted = pieces.withLastAbsorbing(timelineLengthUs)
        // From the last piece to the first: scaling one moves everything after it, never anything before.
        for (piece in fitted.asReversed()) {
            if (piece.sourceLengthUs == piece.timelineLengthUs || piece.sourceLengthUs <= 0 || piece.timelineLengthUs <= 0) continue
            track.scaleTimeRange(
                CMTimeRangeMake(microsToCMTime(atUs + piece.sourceOffsetUs), microsToCMTime(piece.sourceLengthUs)),
                microsToCMTime(piece.timelineLengthUs),
            )
        }
        endUs = atUs + fitted.sumOf { it.timelineLengthUs }
        return true
    }

    /**
     * Fills [lengthUs] of the timeline from [atUs] with real sound from [from] (the start of its file, repeated if the file is shorter), for the tail an echo or a
     * voice rings out in. An empty time range would give the audio tap no frames to process, so the filler is real samples; the tap silences them
     * ([LaneTapState]), so what is heard is only what the effects ring out of nothing. Returns false, leaving the track as it was, when AVFoundation refuses it.
     */
    fun appendFiller(from: AVAssetTrack, fileDurationUs: Long, atUs: Long, lengthUs: Long): Boolean {
        if (lengthUs <= 0) return true
        if (fileDurationUs <= 0) return false
        padTo(atUs)
        var placedUs = 0L
        while (placedUs < lengthUs) {
            val pieceUs = minOf(fileDurationUs, lengthUs - placedUs)
            if (!insert(from, 0L, pieceUs, atUs + placedUs)) {
                if (placedUs > 0) track.removeTimeRange(CMTimeRangeMake(microsToCMTime(atUs), microsToCMTime(placedUs)))
                return false
            }
            placedUs += pieceUs
        }
        endUs = atUs + lengthUs
        return true
    }

    private fun List<SpeedPiece>.withLastAbsorbing(totalUs: Long): List<SpeedPiece> {
        if (isEmpty()) return this
        val restUs = dropLast(1).sumOf { it.timelineLengthUs }
        return dropLast(1) + last().copy(timelineLengthUs = (totalUs - restUs).coerceAtLeast(1L))
    }

    private fun insert(from: AVAssetTrack, sourceStartUs: Long, sourceLengthUs: Long, atUs: Long): Boolean = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val inserted = track.insertTimeRange(
            CMTimeRangeMake(microsToCMTime(sourceStartUs), microsToCMTime(sourceLengthUs)),
            from,
            microsToCMTime(atUs),
            error.ptr,
        )
        if (!inserted) lastError = error.value?.localizedDescription ?: "unknown error"
        inserted
    }
}

/**
 * Whether the track has anything on it. The one predicate for "this track is read": the export's reader takes only such tracks, and the audio mix gets an input
 * only for such tracks, so the mix never names a track the reader output doesn't have.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun AVAssetTrack.hasContent(): Boolean = timeRange.useContents { duration.value > 0 }
