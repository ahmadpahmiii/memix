package app.memix.core.model.project

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * What to do with each picture of a shaky video so it plays steady (L-58): it goes from the camera's measured way ([path]) to the smooth way the video is shown from. The picture is enlarged by one
 * [zoom], as little as hides the edges; where the shake is larger than [SteadyLevel.mostZoom] can hide, less of it is taken out, the quick part first.
 */
class SteadyMoves internal constructor(private val path: ShakePath, level: SteadyLevel) {
    private val timesUs = path.timesUs
    private val count = timesUs.size

    // From each steady picture to the file's: x, y, angle, growth, a row each.
    private val fix = Array(4) { FloatArray(count) }
    private val halfWidth = min(1f, path.aspect) / 2
    private val halfHeight = min(1f, 1 / path.aspect) / 2

    /** How much larger the whole video is drawn; 1 is not at all. */
    val zoom: Float

    init {
        val way = wayOf()
        // The way smoothed over the whole time, and over shorter and shorter ones: where the longest needs more zoom than allowed, a shorter one still takes the quick shake out.
        val fixes = List(STEPS) { fixOf(way, smoothed(way, level.smoothSeconds * SHORTER.pow(it))) }
        val needed = FloatArray(count) { zoomNeeded(fixes[0], it) }.also { it.sort() }
        zoom = needed.getOrElse(((count - 1) * MOST_PICTURES).toInt()) { 1f }.coerceIn(1f, level.mostZoom)
        val steps = eased(FloatArray(count) { i -> -(fixes.indices.firstOrNull { zoomNeeded(fixes[it], i) <= zoom } ?: fixes.lastIndex).toFloat() })
        for (i in 0 until count) {
            val step = -steps[i]
            val whole = min(step.toInt(), STEPS - 2)
            for (row in 0..3) fix[row][i] = fixes[whole][row][i] + (fixes[whole + 1][row][i] - fixes[whole][row][i]) * (step - whole)
        }
        val shares = eased(FloatArray(count) { shareThatFits(it) })
        for (i in 0 until count) for (row in fix) row[i] *= shares[i]
    }

    /**
     * Where the points of the steady picture are in the file's picture shown at [timeUs] of the file: [into] gets a, b, x and y, and the point (u, v) is at (a u - b v + x, b u + a v + y). Both
     * count from the middle, in shares of the longer side. With [isInBetween] the picture was drawn between two of the file's (L-59), and so are its numbers.
     */
    fun at(timeUs: Long, into: FloatArray, isInBetween: Boolean = false) {
        if (count == 0) {
            into[0] = 1f
            into.fill(0f, 1, SIZE)
            return
        }
        val next = firstAfter(timeUs + CLOCK_US)
        val i = max(0, next - 1)
        // A picture shows until the next one: its own numbers count, not those on the way to the next.
        val j = if (path.hasEveryPicture && !isInBetween) i else min(count - 1, next)
        val share = if (j > i) ((timeUs - timesUs[i]).toFloat() / (timesUs[j] - timesUs[i])).coerceIn(0f, 1f) else 0f
        fun mixed(row: FloatArray) = row[i] + (row[j] - row[i]) * share
        val angle = mixed(fix[2])
        val size = exp(mixed(fix[3])) / zoom
        into[0] = size * cos(angle)
        into[1] = size * sin(angle)
        into[2] = mixed(fix[0])
        into[3] = mixed(fix[1])
    }

    /** When the last picture before [timeUs] of the file ends, as long as the one before it. */
    fun endOfPicturesBefore(timeUs: Long): Long {
        val last = firstAfter(timeUs - 1) - 1
        return if (last < 1) timeUs else 2 * timesUs[last] - timesUs[last - 1]
    }

    // The camera's own way: every move put after the one before.
    private fun wayOf(): Array<FloatArray> {
        val way = Array(4) { FloatArray(count) }
        var x = 0f
        var y = 0f
        var angle = 0f
        var growth = 0f
        for (i in 0 until count) {
            val move = path.moveOf(i)
            val size = exp(growth)
            x += size * (cos(angle) * move.x - sin(angle) * move.y)
            y += size * (sin(angle) * move.x + cos(angle) * move.y)
            angle += move.angle
            growth += move.growth
            way[0][i] = x
            way[1][i] = y
            way[2][i] = angle
            way[3][i] = growth
        }
        return way
    }

    // A straight line fitted through the pictures around each one, near ones counting most: it follows a pan, also at the ends, and evens out the rest.
    private fun smoothed(way: Array<FloatArray>, seconds: Float): Array<FloatArray> {
        val out = Array(4) { FloatArray(count) }
        val sums = FloatArray(4)
        val slopes = FloatArray(4)
        var from = 0
        var to = 0
        for (i in 0 until count) {
            while (secondsBetween(from, i) > REACH * seconds) from++
            while (to < count - 1 && secondsBetween(i, to + 1) <= REACH * seconds) to++
            var weights = 0f
            var times = 0f
            var squares = 0f
            sums.fill(0f)
            slopes.fill(0f)
            for (k in from..to) {
                val t = secondsBetween(i, k) / seconds
                val weight = exp(-t * t / 2) * weightOf(k)
                weights += weight
                times += weight * t
                squares += weight * t * t
                for (row in 0..3) {
                    // From the picture's own value, so a long pan keeps its digits.
                    val value = way[row][k] - way[row][i]
                    sums[row] += weight * value
                    slopes[row] += weight * t * value
                }
            }
            val both = weights * squares - times * times
            for (row in 0..3) out[row][i] = way[row][i] + if (both > TOO_FEW) (squares * sums[row] - times * slopes[row]) / both else 0f
        }
        return out
    }

    private fun secondsBetween(from: Int, to: Int): Float = (timesUs[to] - timesUs[from]) / MICROS_PER_SECOND

    // How long picture [k] is shown, so pictures that come close together don't count more.
    private fun weightOf(k: Int): Float = min(LONGEST_PICTURE, secondsBetween(max(0, k - 1), min(count - 1, k + 1)))

    // From picture [i] of the smooth way back to the same picture of the camera's own.
    private fun fixOf(way: Array<FloatArray>, smooth: Array<FloatArray>): Array<FloatArray> {
        val fix = Array(4) { FloatArray(count) }
        for (i in 0 until count) {
            val shrink = exp(-way[3][i])
            val turn = -way[2][i]
            val dx = smooth[0][i] - way[0][i]
            val dy = smooth[1][i] - way[1][i]
            fix[0][i] = shrink * (cos(turn) * dx - sin(turn) * dy)
            fix[1][i] = shrink * (sin(turn) * dx + cos(turn) * dy)
            fix[2][i] = smooth[2][i] + turn
            fix[3][i] = smooth[3][i] - way[3][i]
        }
        return fix
    }

    // The zoom at which all four corners of the steady picture lie inside the file's, with [share] of the fix done.
    private fun zoomNeeded(fix: Array<FloatArray>, i: Int, share: Float = 1f): Float {
        val size = exp(fix[3][i] * share)
        val a = size * abs(cos(fix[2][i] * share))
        val b = size * abs(sin(fix[2][i] * share))
        val roomX = max(NO_ROOM, halfWidth - abs(fix[0][i]) * share)
        val roomY = max(NO_ROOM, halfHeight - abs(fix[1][i]) * share)
        return max((a * halfWidth + b * halfHeight) / roomX, (b * halfWidth + a * halfHeight) / roomY)
    }

    private fun shareThatFits(i: Int): Float {
        if (zoomNeeded(fix, i) <= zoom) return 1f
        var fits = 0f
        var tooMuch = 1f
        repeat(HALVINGS) {
            val middle = (fits + tooMuch) / 2
            if (zoomNeeded(fix, i, middle) <= zoom) fits = middle else tooMuch = middle
        }
        return fits
    }

    // The least share within half a second either way, then the average of that over the same time: never more than fits, and it comes and goes slowly.
    private fun eased(shares: FloatArray): FloatArray {
        val least = around(shares) { from, to -> (from..to).minOf { shares[it] } }
        return around(shares) { from, to ->
            var sum = 0f
            for (k in from..to) sum += least[k]
            sum / (to - from + 1)
        }
    }

    private inline fun around(shares: FloatArray, value: (Int, Int) -> Float): FloatArray {
        var from = 0
        var to = 0
        return FloatArray(shares.size) { i ->
            while (secondsBetween(from, i) > EASE_SECONDS) from++
            while (to < count - 1 && secondsBetween(i, to + 1) <= EASE_SECONDS) to++
            value(from, to)
        }
    }

    // The first picture later than [timeUs]; [count] when there is none.
    private fun firstAfter(timeUs: Long): Int {
        var low = 0
        var high = count
        while (low < high) {
            val middle = (low + high) / 2
            if (timesUs[middle] <= timeUs) low = middle + 1 else high = middle
        }
        return low
    }

    companion object {
        /** How many numbers [at] fills. */
        const val SIZE = 4

        /** How far the smoothing looks, in its own time. */
        private const val REACH = 2.5f
        private const val STEPS = 6
        private const val SHORTER = 0.6f

        /** The zoom fits this share of the pictures; one knock doesn't enlarge the whole video. */
        private const val MOST_PICTURES = 0.98f
        private const val EASE_SECONDS = 0.5f
        private const val LONGEST_PICTURE = 0.2f
        /** A picture's time comes back a little early from the rounding of two clocks, and the picture before it would be the wrong one. */
        private const val CLOCK_US = 150L
        private const val TOO_FEW = 1e-6f
        private const val NO_ROOM = 1e-3f
        private const val HALVINGS = 12
        private const val MICROS_PER_SECOND = 1_000_000f
    }
}
