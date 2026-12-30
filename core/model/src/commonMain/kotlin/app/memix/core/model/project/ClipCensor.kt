package app.memix.core.model.project

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A square that hides something in a clip's picture and follows it (L-46). [path] is where the square is over time, in time order and never empty: straight between two places, and still
 * before the first and after the last, so what is hidden never shows for lack of a place. Its times and places are the file's own (before the clip's speed, direction, crop, turns and
 * framing), so no later edit of the clip moves the square off what it hides.
 */
@Serializable
data class ClipCensor(
    val id: String,
    val mode: CensorMode,
    val path: List<CensorPlace>,
) {
    /** The square at [sourceTimeUs] of the file. */
    fun spotAt(sourceTimeUs: Long): EffectSpot {
        val next = path.indexOfFirst { it.timeUs > sourceTimeUs }
        if (next < 0) return path.last().spot
        if (next == 0) return path.first().spot
        val from = path[next - 1]
        val to = path[next]
        val share = (sourceTimeUs - from.timeUs).toFloat() / (to.timeUs - from.timeUs)
        fun between(start: Float, end: Float) = start + (end - start) * share
        return EffectSpot(between(from.spot.centerX, to.spot.centerX), between(from.spot.centerY, to.spot.centerY), between(from.spot.size, to.spot.size))
    }

    companion object {
        const val MAX_PER_CLIP = 5
    }
}

/** Where a censor is at [timeUs] of the file: [spot]'s shares are of the file's upright picture, not of the canvas. */
@Serializable
@SerialName("censor_place")
data class CensorPlace(val timeUs: Long, val spot: EffectSpot)
