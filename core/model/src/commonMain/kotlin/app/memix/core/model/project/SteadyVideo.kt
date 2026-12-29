package app.memix.core.model.project

import kotlin.io.encoding.Base64
import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** A clip played without the camera's shake (L-58): how much is taken out, and which measured shake ([Project.shakes]) it goes by. */
@Serializable
data class SteadyVideo(val level: SteadyLevel, val shakeId: String) {
    companion object {
        /** The longest trimmed clip that is steadied: more would take minutes to go through and make the draft heavy. */
        const val MAX_SOURCE_US = 180_000_000L

        /** How much more of the file is looked at on each side, so a small trim later needs no second look and the ends are as steady as the middle. */
        const val MARGIN_US = 2_000_000L
    }
}

/** How long the camera's way is evened out over, and the most the picture may be enlarged to hide the edges that then show. */
@Serializable
enum class SteadyLevel(val smoothSeconds: Float, val mostZoom: Float) {
    @SerialName("light") LIGHT(0.3f, 1.08f),
    @SerialName("medium") MEDIUM(0.7f, 1.2f),
    @SerialName("strong") STRONG(1.5f, 1.4f),
}

/**
 * A move, turn and size change about the middle of a picture: the point `p` from the middle goes to `(x, y) + e^growth * turned(p)`. Lengths are shares of the picture's longer side, [angle] is
 * in radians, clockwise on the screen.
 */
data class CameraMove(val x: Float, val y: Float, val angle: Float, val growth: Float) {
    companion object {
        val NONE = CameraMove(0f, 0f, 0f, 0f)
    }
}

/**
 * The camera's shake in one stretch of a video file (L-58), [fromUs] to [toUs] of the file. Kept once in the project for all clips cut from it, because it is 400 bytes a second.
 */
@Serializable
data class ShakePath(
    val fromUs: Long,
    val toUs: Long,
    /** The upright picture's width divided by its height. */
    val aspect: Float,
    /** Base64 of five 16-bit numbers for each picture: the time since the one before and how the camera moved since then, see [of]. */
    val pictures: String,
    /** False when only some of the pictures were looked at (a slow-motion file): those between are worked out. */
    val hasEveryPicture: Boolean = true,
) {
    @Transient
    private val numbers: ShortArray = decoded(pictures)

    /** The time of each picture in the file, µs. */
    @Transient
    val timesUs: LongArray = LongArray(numbers.size / NUMBERS).also { times ->
        var at = fromUs
        for (i in times.indices) {
            at += (numbers[i * NUMBERS].toInt() and UNSIGNED) * TIME_STEP_US
            times[i] = at
        }
    }

    /** How the camera moved from picture [i] - 1 to picture [i]. */
    fun moveOf(i: Int): CameraMove = CameraMove(number(i, 1), number(i, 2), number(i, 3), number(i, 4))

    /** What is done to each picture at [level]; worked out once, which takes a moment for a long video. */
    fun steadied(level: SteadyLevel): SteadyMoves = steadied[level.ordinal].value

    @Transient
    private val steadied = SteadyLevel.entries.map { lazy { SteadyMoves(this, it) } }

    private fun number(i: Int, place: Int): Float = numbers[i * NUMBERS + place] / MOVE_STEPS

    companion object {
        private const val NUMBERS = 5
        private const val TIME_STEP_US = 100L
        private const val UNSIGNED = 0xFFFF
        private const val MOVE_STEPS = 20_000f

        /** The pictures at [timesUs] with the camera's [moves] up to each of them. Rounding never adds up: each number is rounded from the sum so far. */
        fun of(fromUs: Long, toUs: Long, timesUs: List<Long>, moves: List<CameraMove>, aspect: Float, hasEveryPicture: Boolean): ShakePath {
            val bytes = ByteArray(timesUs.size * NUMBERS * 2)
            var writtenUs = fromUs
            val owed = FloatArray(NUMBERS - 1)
            for (i in timesUs.indices) {
                fun put(place: Int, value: Int) {
                    val at = (i * NUMBERS + place) * 2
                    bytes[at] = value.toByte()
                    bytes[at + 1] = (value shr Byte.SIZE_BITS).toByte()
                }
                val step = ((timesUs[i] - writtenUs + TIME_STEP_US / 2) / TIME_STEP_US).coerceIn(0, UNSIGNED.toLong())
                writtenUs += step * TIME_STEP_US
                put(0, step.toInt())
                val move = moves[i]
                for ((place, value) in floatArrayOf(move.x, move.y, move.angle, move.growth).withIndex()) {
                    val wanted = value * MOVE_STEPS + owed[place]
                    val written = wanted.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    owed[place] = wanted - written
                    put(place + 1, written)
                }
            }
            return ShakePath(fromUs, toUs, aspect, Base64.encode(bytes), hasEveryPicture)
        }

        // Numbers that can't be read back are none: the clip plays as it was filmed.
        private fun decoded(text: String): ShortArray {
            val bytes = try {
                Base64.decode(text)
            } catch (_: IllegalArgumentException) {
                ByteArray(0)
            }
            return ShortArray(bytes.size / (NUMBERS * 2) * NUMBERS) { ((bytes[it * 2].toInt() and 0xFF) or (bytes[it * 2 + 1].toInt() shl Byte.SIZE_BITS)).toShort() }
        }
    }
}
