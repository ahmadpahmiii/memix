package app.memix.core.domain.steady

import app.memix.core.domain.Outcome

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
