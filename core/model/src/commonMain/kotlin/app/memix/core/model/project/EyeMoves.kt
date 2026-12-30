package app.memix.core.model.project

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * What to do with the eyes in each picture so the person looks at the camera (L-68): [EyeLooks.move] with what the user added. [at] gives, for the left eye of the picture and then the right,
 * its corners (x and y each), its lids ([EyeShape.upper], [EyeShape.upperLean], [EyeShape.lower], [EyeShape.lowerLean]), the middle of its iris and how far that goes: right and up, 0 for not
 * at all. Corners are in shares of the picture's longer side from its middle, the rest in halves of the eye's width.
 */
data class EyeMoves(private val path: EyePath, private val sideways: Int, private val up: Int) : PictureNumbers() {
    override val timesUs get() = path.timesUs
    override val hasEveryPicture get() = path.hasEveryPicture
    override val size get() = SIZE

    override fun mixed(i: Int, j: Int, share: Float, into: FloatArray) {
        val looks = path.looks
        if (looks.strength[i] <= 0f || looks.strength[j] <= 0f) return none(into)
        fun mixed(row: FloatArray, each: Int = 1, place: Int = 0) = row[i * each + place] + (row[j * each + place] - row[i * each + place]) * share
        val strength = mixed(looks.strength)
        val right = strength * (mixed(looks.move, 2, 0) + sideways * STEP)
        val higher = strength * (mixed(looks.move, 2, 1) + up * STEP)
        for (eye in 0..1) {
            for (place in 0 until EyeShape.NUMBERS) into[eye * EACH + place] = mixed(looks.eyes, 2 * EyeShape.NUMBERS, eye * EyeShape.NUMBERS + place)
            into[eye * EACH + EACH - 2] = right
            into[eye * EACH + EACH - 1] = higher
        }
    }

    override fun none(into: FloatArray) = into.fill(0f, 0, SIZE)

    companion object {
        /** How many numbers there are for one eye. */
        const val EACH = EyeShape.NUMBERS + 2
        const val SIZE = 2 * EACH

        /** One step of the sliders turns the eyes by about 0.6 degrees. */
        private const val STEP = 0.6f / EyeLooks.DEGREES
    }
}

/**
 * Where a person looks in each picture, from the shape of their eyes, and how far the iris has to go to look at the camera.
 *
 * Someone who looks at the camera has the iris a little above the middle of the eye, and in the middle sideways while the face is straight. Turned, the farther eye looks narrower, and the iris
 * is off the middle by as much as that says. The numbers were measured on 794 openly licensed photos of people, nearly all of whom look at the camera
 * (docs/ux/specs/L-68-eye-contact.md). A person's own eyes differ from that by a few degrees, which the two sliders are for.
 */
class EyeLooks internal constructor(private val timesUs: LongArray, seen: List<EyePair?>) {
    private val count = timesUs.size

    /** The ten numbers of each eye, picture after picture, evened out a little against trembling. */
    internal val eyes = FloatArray(count * PAIR)

    /** How far the iris goes in each picture, right and up, in halves of the eye's width. */
    internal val move = FloatArray(count * 2)

    /** How much of that is done: 0 where there are no eyes, they are shut, look far away or the head is turned far. */
    internal val strength = FloatArray(count)

    init {
        val has = fillEyes(seen)
        val turn = FloatArray(count) { i -> (halfWidth(i, 0) - halfWidth(i, 1)) / max(NARROWEST, (halfWidth(i, 0) + halfWidth(i, 1)) / 2) }
        val open = FloatArray(count) { i -> (at(i, 0, UPPER) + at(i, 0, LOWER) + at(i, 1, UPPER) + at(i, 1, LOWER)) / 2 }
        val usual = open.filterIndexed { i, _ -> has[i] }.sorted().let { it.getOrElse(it.size / 2) { 1f } }.coerceAtLeast(NARROWEST)
        // While the eyes blink the iris can't be seen: the look goes on from before to after.
        val lookX = FloatArray(count) { i -> (at(i, 0, IRIS_X) + at(i, 1, IRIS_X)) / 2 }
        val lookY = FloatArray(count) { i -> (at(i, 0, IRIS_Y) + at(i, 1, IRIS_Y)) / 2 }
        val sees = BooleanArray(count) { has[it] && open[it] >= SHUT * usual }
        val known = bridged(sees, BLINK_US, lookX, lookY)
        val evenX = calm(lookX, known)
        val evenY = calm(lookY, known)
        val evenTurn = around(turn, has, TURN_US)
        for (i in 0 until count) {
            if (!has[i] || !known[i]) continue
            val right = AHEAD - TURN_SHARE * evenTurn[i] - evenX[i]
            val higher = (ABOVE - evenY[i]) * UP_GAIN
            move[2 * i] = right
            move[2 * i + 1] = higher
            strength[i] = MOST * (1 - ramp(hypot(right, higher) * DEGREES, FAR_LOOK, TOO_FAR)) * (1 - ramp(abs(evenTurn[i]), TURNED, TOO_TURNED)) *
                ramp(open[i] / usual, CLOSED, SHUT)
        }
        // Each eye keeps its own iris, moved to where the evened-out look is.
        for (i in 0 until count) if (known[i]) for (eye in 0..1) {
            val own = i * PAIR + eye * EyeShape.NUMBERS
            eyes[own + IRIS_X] = if (sees[i]) eyes[own + IRIS_X] else evenX[i]
            eyes[own + IRIS_Y] = if (sees[i]) eyes[own + IRIS_Y] else evenY[i]
        }
    }

    // Writes the eyes down, with a picture or two without any filled from those around it, and evens their lids out. Gives which pictures have eyes.
    private fun fillEyes(seen: List<EyePair?>): BooleanArray {
        val rows = List(PAIR) { FloatArray(count) }
        for ((i, pair) in seen.withIndex()) {
            if (pair == null) continue
            for ((place, value) in (pair.left.numbers() + pair.right.numbers()).withIndex()) rows[place][i] = value
        }
        val has = bridged(BooleanArray(count) { seen[it] != null }, GAP_US, *rows.toTypedArray())
        for ((place, row) in rows.withIndex()) {
            val even = if (place % EyeShape.NUMBERS in UPPER..LOWER_LEAN) softened(row, has) else row
            for (i in 0 until count) eyes[i * PAIR + place] = even[i]
        }
        return has
    }

    // Fills the rows where [has] is false for up to [longestUs], in a straight line between the pictures around it; gives which pictures now have a value.
    private fun bridged(has: BooleanArray, longestUs: Long, vararg rows: FloatArray): BooleanArray {
        val out = has.copyOf()
        var before = -1
        for (i in 0 until count) {
            if (!has[i]) continue
            if (before in 0 until i - 1 && timesUs[i] - timesUs[before] <= longestUs) {
                for (k in before + 1 until i) {
                    val share = (timesUs[k] - timesUs[before]).toFloat() / (timesUs[i] - timesUs[before])
                    for (row in rows) row[k] = row[before] + (row[i] - row[before]) * share
                    out[k] = true
                }
            }
            before = i
        }
        return out
    }

    // The middle one of three, which throws a single wrong picture out, then softened.
    private fun calm(row: FloatArray, has: BooleanArray): FloatArray =
        softened(FloatArray(count) { i -> beside(row, has, i) { before, now, after -> max(min(before, now), min(max(before, now), after)) } }, has)

    private fun softened(row: FloatArray, has: BooleanArray): FloatArray = FloatArray(count) { i -> beside(row, has, i) { before, now, after -> (before + 2 * now + after) / 4 } }

    private inline fun beside(row: FloatArray, has: BooleanArray, i: Int, of: (Float, Float, Float) -> Float): Float =
        if (i == 0 || i == count - 1 || !has[i - 1] || !has[i] || !has[i + 1]) row[i] else of(row[i - 1], row[i], row[i + 1])

    // The average of the pictures up to [reachUs] away on both sides.
    private fun around(row: FloatArray, has: BooleanArray, reachUs: Long): FloatArray = FloatArray(count) { i ->
        var sum = 0f
        var number = 0
        fun add(k: Int) {
            if (!has[k]) return
            sum += row[k]
            number++
        }
        var from = i
        while (from >= 0 && timesUs[i] - timesUs[from] <= reachUs) add(from--)
        var to = i + 1
        while (to < count && timesUs[to] - timesUs[i] <= reachUs) add(to++)
        if (number > 0) sum / number else 0f
    }

    private fun at(i: Int, eye: Int, place: Int) = eyes[i * PAIR + eye * EyeShape.NUMBERS + place]

    private fun halfWidth(i: Int, eye: Int) = hypot(at(i, eye, 2) - at(i, eye, 0), at(i, eye, 3) - at(i, eye, 1)) / 2

    private fun ramp(value: Float, from: Float, to: Float): Float = ((value - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    internal companion object {
        private const val PAIR = 2 * EyeShape.NUMBERS

        // The places of an eye's numbers.
        private const val UPPER = 4
        private const val LOWER = 6
        private const val LOWER_LEAN = 7
        private const val IRIS_X = 8
        private const val IRIS_Y = 9

        /** How many degrees an eye turns when its iris goes half the eye's width, near the middle: the iris is 1.1 cm from the point it turns about, half an eye's width is 1.35 cm. */
        const val DEGREES = 70f

        /** The iris of someone who looks at the camera, and how much of the difference between the eyes' widths it is off by. */
        private const val AHEAD = 0.011f
        private const val ABOVE = 0.144f
        private const val TURN_SHARE = 0.779f

        /** Up and down the face model sees only about four fifths of a move. */
        private const val UP_GAIN = 1.25f

        /** A little of the person's own movement stays, or the eyes look frozen. */
        private const val MOST = 0.9f

        // Degrees: a look farther away than this is one on purpose, and an iris drawn over so far no longer looks real.
        private const val FAR_LOOK = 15f
        private const val TOO_FAR = 25f

        // By the difference between the eyes' widths: heads turned by about 18 and 30 degrees, from where on the numbers above no longer hold.
        private const val TURNED = 0.25f
        private const val TOO_TURNED = 0.42f

        // How far the eyes are open, against how far they usually are.
        private const val CLOSED = 0.2f
        private const val SHUT = 0.45f

        private const val NARROWEST = 1e-3f
        private const val GAP_US = 150_000L
        private const val BLINK_US = 500_000L
        private const val TURN_US = 200_000L
    }
}
