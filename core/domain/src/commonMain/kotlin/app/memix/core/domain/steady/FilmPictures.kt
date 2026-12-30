package app.memix.core.domain.steady

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.model.project.MediaClip
import kotlin.math.max

/** One picture of a video file, upright, small and gray; only valid until the next one. */
interface FilmPicture {
    /** When the file shows it, counted as playback counts, µs. */
    val timeUs: Long
    val width: Int
    val height: Int

    /** [width] x [height] numbers from 0 to 255, rows from the top, each the average of what it covers. Worked out when asked for. */
    fun levels(): FloatArray
}

/** Plays through a video file as fast as the phone decodes and hands over its pictures (L-58); each platform reads them its own way. */
interface FilmPictures {
    /**
     * Calls [onPicture] for every picture from [fromUs] to [toUs] of the file at [path] (relative to the app's files), in order, the longer side about [longSidePx]. A cancel
     * stops it within a picture or two.
     */
    suspend fun read(path: String, fromUs: Long, toUs: Long, longSidePx: Int, onPicture: (FilmPicture) -> Unit): Outcome<Unit>
}

/** The part of a clip's file that was gone through: [fromUs] to [toUs] of the file, with the pictures at [timesUs]. */
class FilmStretch internal constructor(val fromUs: Long, val toUs: Long, val timesUs: List<Long>, val hasEveryPicture: Boolean) {
    companion object {
        /** The longest trimmed clip that is gone through: more would take minutes and make the draft heavy. */
        const val MAX_SOURCE_US = 180_000_000L

        /** How much more of the file is looked at on each side, so a small trim later needs no second look and the ends are as good as the middle. */
        const val MARGIN_US = 2_000_000L

        /** A slow-motion file, with more pictures a second than this, is looked at in part. */
        const val LEAST_GAP_US = 12_000L
    }
}

/** Hands over the pictures of the part of its file that [clip] plays, and a little on either side, in order. */
internal suspend fun FilmPictures.through(clip: MediaClip, longSidePx: Int, onProgress: (Float) -> Unit, onPicture: (FilmPicture) -> Unit): Outcome<FilmStretch> {
    val file = clip.source.cachedCopyPath ?: return Outcome.Failure(AppError.NotFound)
    val fromUs = (clip.trimInUs - FilmStretch.MARGIN_US).coerceAtLeast(0)
    // Not past the end of the file, or the progress would stop short of it.
    val toUs = (clip.trimOutUs + FilmStretch.MARGIN_US).coerceAtMost(max(clip.trimOutUs, clip.source.durationUs ?: Long.MAX_VALUE))
    val times = mutableListOf<Long>()
    var hasEveryPicture = true
    var percent = 0
    val read = read(file, fromUs, toUs, longSidePx) { picture ->
        if (times.isNotEmpty() && picture.timeUs - times.last() < FilmStretch.LEAST_GAP_US) {
            hasEveryPicture = false
            return@read
        }
        onPicture(picture)
        times += picture.timeUs
        val now = ((picture.timeUs - fromUs) * PERCENT / (toUs - fromUs)).toInt()
        if (now > percent) {
            percent = now
            onProgress(now / PERCENT.toFloat())
        }
    }
    if (read is Outcome.Failure) return read
    if (times.size < 2) return Outcome.Failure(AppError.Unexpected(IllegalStateException("The file has no moving picture there")))
    return Outcome.Success(FilmStretch(fromUs, toUs, times, hasEveryPicture))
}

private const val PERCENT = 100
