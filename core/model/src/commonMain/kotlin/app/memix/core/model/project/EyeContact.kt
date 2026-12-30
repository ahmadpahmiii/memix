package app.memix.core.model.project

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** A clip whose person looks at the camera (L-68): which measured eyes ([Project.eyes]) it goes by, and how far the user moved the look on, in steps from -[MOST] to [MOST]; up counts up. */
@Serializable
data class EyeContact(val eyesId: String, val sideways: Int = 0, val up: Int = 0) {
    companion object {
        const val MOST = 10
    }
}

/**
 * One eye in a picture. Its corners, the left and the right one as the picture shows them, count from the picture's middle in shares of its longer side, y down. The rest is told in the eye's own
 * measure: from the middle between the corners, along them (right) and across them (up), in halves of the eye's width. The lids are [upper] and [lower] away from the line between the corners
 * in the middle of the eye, as `(1 - x²)(upper + upperLean x)`, and the iris has its middle at ([irisX], [irisY]).
 */
data class EyeShape(
    val leftX: Float, val leftY: Float, val rightX: Float, val rightY: Float,
    val upper: Float, val upperLean: Float, val lower: Float, val lowerLean: Float,
    val irisX: Float, val irisY: Float,
) {
    /** Half the eye's width, in shares of the picture's longer side. */
    val halfWidth: Float get() = hypot(rightX - leftX, rightY - leftY) / 2

    internal fun numbers() = floatArrayOf(leftX, leftY, rightX, rightY, upper, upperLean, lower, lowerLean, irisX, irisY)

    companion object {
        internal const val NUMBERS = 10

        /**
         * The eye with this [outline] (x and y of points once around it, any number of them) and the middle of its iris, in pixels of a picture [width] x [height], rows from the top. Null
         * when the outline isn't one. Phones draw the line with other points, so only what all of them have is kept.
         */
        fun of(outline: FloatArray, irisX: Float, irisY: Float, width: Int, height: Int): EyeShape? {
            val count = outline.size / 2
            var one = 0
            var other = 0
            var farthest = 0f
            for (i in 0 until count) for (j in i + 1 until count) {
                val far = hypot(outline[2 * i] - outline[2 * j], outline[2 * i + 1] - outline[2 * j + 1])
                if (far <= farthest) continue
                farthest = far
                one = i
                other = j
            }
            if (farthest <= 0f) return null
            // The two points farthest from each other are the corners.
            val (left, right) = if (outline[2 * one] <= outline[2 * other]) one to other else other to one
            val half = farthest / 2
            val middleX = (outline[2 * left] + outline[2 * right]) / 2
            val middleY = (outline[2 * left + 1] + outline[2 * right + 1]) / 2
            val alongX = (outline[2 * right] - middleX) / half
            val alongY = (outline[2 * right + 1] - middleY) / half
            fun acrossOf(x: Float, y: Float) = ((x - middleX) * alongX + (y - middleY) * alongY) / half
            fun upOf(x: Float, y: Float) = ((x - middleX) * alongY - (y - middleY) * alongX) / half
            // The points between the corners, one way around and the other.
            fun lidFrom(from: Int, to: Int): List<Pair<Float, Float>> = generateSequence((from + 1) % count) { (it + 1) % count }.takeWhile { it != to }
                .map { acrossOf(outline[2 * it], outline[2 * it + 1]) to upOf(outline[2 * it], outline[2 * it + 1]) }.toList()
            val lids = listOf(lidFrom(left, right), lidFrom(right, left))
            if (lids.any { it.isEmpty() }) return null
            val (under, over) = lids.sortedBy { lid -> lid.sumOf { it.second.toDouble() } / lid.size }
            val (upper, upperLean) = bowOf(over)
            val (lower, lowerLean) = bowOf(under)
            val longSide = maxOf(width, height).toFloat()
            fun shareX(x: Float) = (x - width / 2f) / longSide
            fun shareY(y: Float) = (y - height / 2f) / longSide
            return EyeShape(
                shareX(outline[2 * left]), shareY(outline[2 * left + 1]), shareX(outline[2 * right]), shareY(outline[2 * right + 1]),
                upper, upperLean, -lower, -lowerLean, acrossOf(irisX, irisY), upOf(irisX, irisY),
            )
        }

        // The a and b for which (1 - x²)(a + b x) runs closest to the [points].
        private fun bowOf(points: List<Pair<Float, Float>>): Pair<Float, Float> {
            var bows = 0f
            var leans = 0f
            var squares = 0f
            var heights = 0f
            var tilts = 0f
            for ((x, y) in points) {
                val bow = 1 - x * x
                bows += bow * bow
                leans += bow * bow * x
                squares += bow * bow * x * x
                heights += bow * y
                tilts += bow * y * x
            }
            val both = bows * squares - leans * leans
            if (abs(both) < TOO_FEW) return (if (bows > 0) heights / bows else 0f) to 0f
            return (heights * squares - tilts * leans) / both to (tilts * bows - heights * leans) / both
        }

        private const val TOO_FEW = 1e-3f
    }
}

/** Both eyes of one face, the one on the left of the picture first. */
data class EyePair(val left: EyeShape, val right: EyeShape) {
    companion object {
        /** Two eyes in any order. */
        fun of(one: EyeShape, other: EyeShape): EyePair = if (one.leftX + one.rightX <= other.leftX + other.rightX) EyePair(one, other) else EyePair(other, one)
    }
}

/**
 * The eyes of one person in a stretch of a video file (L-68), [fromUs] to [toUs] of the file. Kept once in the project for all clips cut from it, because it is 1.7 KB a second.
 */
@Serializable
data class EyePath(
    val fromUs: Long,
    val toUs: Long,
    /** Base64 of 21 16-bit numbers for each picture: the time since the one before and the ten of each eye, all zero where no eyes were seen; see [of]. */
    val pictures: String,
    /** As [ShakePath.hasEveryPicture]. */
    val hasEveryPicture: Boolean = true,
) {
    @Transient
    private val numbers: ShortArray = PictureText.decoded(pictures, NUMBERS)

    /** The time of each picture in the file, µs. */
    @Transient
    val timesUs: LongArray = PictureText.timesIn(numbers, fromUs, NUMBERS)

    /** Where the person looks in each picture and how that becomes a look at the camera; worked out once, which takes a moment for a long video. */
    val looks: EyeLooks get() = lazyLooks.value

    @Transient
    private val lazyLooks = lazy { EyeLooks(timesUs, List(timesUs.size, ::pairIn)) }

    private fun pairIn(i: Int): EyePair? {
        fun eyeAt(first: Int): EyeShape? {
            fun number(place: Int) = numbers[i * NUMBERS + first + place] / STEPS
            return EyeShape(number(0), number(1), number(2), number(3), number(4), number(5), number(6), number(7), number(8), number(9)).takeIf { it.halfWidth > 0f }
        }
        return EyePair(eyeAt(1) ?: return null, eyeAt(1 + EyeShape.NUMBERS) ?: return null)
    }

    companion object {
        private const val NUMBERS = 1 + 2 * EyeShape.NUMBERS
        private const val STEPS = 20_000f

        /** The pictures at [timesUs] with the [eyes] in each of them, null where there are none. */
        fun of(fromUs: Long, toUs: Long, timesUs: List<Long>, eyes: List<EyePair?>, hasEveryPicture: Boolean): EyePath {
            val numbers = ShortArray(timesUs.size * NUMBERS)
            PictureText.putTimes(timesUs, fromUs, numbers, NUMBERS)
            for ((i, pair) in eyes.withIndex()) {
                if (pair == null) continue
                for ((place, value) in (pair.left.numbers() + pair.right.numbers()).withIndex()) {
                    numbers[i * NUMBERS + 1 + place] = (value * STEPS).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            return EyePath(fromUs, toUs, PictureText.encoded(numbers), hasEveryPicture)
        }
    }
}
