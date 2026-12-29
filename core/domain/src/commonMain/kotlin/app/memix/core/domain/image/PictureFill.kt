package app.memix.core.domain.image

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Fills a hole in a picture with what is around it (L-16, spec docs/ux/specs/L-16-erase-object.md). The hole is filled small first, from the pieces of the picture that
 * fit it best, then at twice the size, and so on; each size starts from where the pieces of the one before came from. Pieces near the hole and at the same height
 * count as better, so a sky is filled with sky. Last, the steps where two pieces meet are smoothed away. Plain maths, the same on both phones: no model, no download.
 */
class PictureFill(private val isCancelled: () -> Boolean = { false }) {
    /** [pixels] (ARGB, [width] by [height]) with the pixels where [hole] is true made up from the others; null when too little is left around the hole, or when cancelled. */
    fun fill(pixels: IntArray, hole: BooleanArray, width: Int, height: Int): IntArray? {
        if (true !in hole) return pixels
        val scale = sqrt(width.toFloat() * height / MOST_PIXELS)
        if (scale <= 1f) return fillAtOnce(pixels, hole, width, height)
        // shortcut: a hole this big is filled at a smaller size and made bigger again, so it is a little softer than the photo; copy the found pieces at full size if that shows.
        val w = (width / scale).toInt()
        val h = (height / scale).toInt()
        fun near(x: Int, y: Int) = min((y * scale).toInt(), height - 1) * width + min((x * scale).toInt(), width - 1)
        val small = fillAtOnce(IntArray(w * h) { pixels[near(it % w, it / w)] }, BooleanArray(w * h) { hole[near(it % w, it / w)] }, w, h) ?: return null
        return IntArray(pixels.size) { if (hole[it]) between(small, w, h, (it % width + 0.5f) / scale - 0.5f, (it / width + 0.5f) / scale - 0.5f) else pixels[it] }
    }

    private fun fillAtOnce(pixels: IntArray, hole: BooleanArray, width: Int, height: Int): IntArray? {
        val sizes = arrayListOf(FillSize(planesOf(pixels), hole, width, height))
        while ((sizes.last().deepest > FillSize.REACH || !sizes.last().canSearchEverywhere) && min(sizes.last().width, sizes.last().height) >= 2 * SMALLEST) sizes += sizes.last().half()
        while (sizes.isNotEmpty() && sizes.last().sources.size < FEWEST_SOURCES) sizes.removeAt(sizes.lastIndex)
        if (sizes.isEmpty()) return null
        var smaller: FillSize? = null
        for (index in sizes.indices.reversed()) {
            val size = sizes[index]
            size.begin(smaller)
            repeat(if (smaller == null) FIRST_ROUNDS else max(FEWEST_ROUNDS, FIRST_ROUNDS shr (sizes.lastIndex - index + 1))) { round ->
                if (isCancelled()) return null
                if (round % FULL_SEARCH_EVERY == 0 && (smaller == null || round == 0 && size.canSearchEverywhere)) size.searchEverywhere() else size.searchNearby(forward = round % 2 == 0)
                size.paint()
            }
            smaller = size
        }
        sizes.first().smoothJoins()
        val planes = sizes.first().planes
        fun level(plane: Int, at: Int) = planes[plane][at].toInt().coerceIn(0, 255)
        return IntArray(pixels.size) { if (hole[it]) (if (planes.size > 3) level(3, it) else 255) shl 24 or (level(0, it) shl 16) or (level(1, it) shl 8) or level(2, it) else pixels[it] }
    }

    // Red, green and blue, and alpha only when something is see-through.
    private fun planesOf(pixels: IntArray): Array<FloatArray> {
        val shifts = if (pixels.all { it ushr 24 == 255 }) intArrayOf(16, 8, 0) else intArrayOf(16, 8, 0, 24)
        return Array(shifts.size) { plane -> FloatArray(pixels.size) { (pixels[it] ushr shifts[plane] and 255).toFloat() } }
    }

    private fun between(pixels: IntArray, width: Int, height: Int, x: Float, y: Float): Int {
        val left = x.toInt().coerceIn(0, width - 1)
        val top = y.toInt().coerceIn(0, height - 1)
        val right = min(left + 1, width - 1)
        val bottom = min(top + 1, height - 1)
        val dx = (x - left).coerceIn(0f, 1f)
        val dy = (y - top).coerceIn(0f, 1f)
        var mixed = 0
        for (shift in 0..24 step 8) {
            fun level(column: Int, row: Int) = (pixels[row * width + column] ushr shift and 255).toFloat()
            val upper = level(left, top) + (level(right, top) - level(left, top)) * dx
            val lower = level(left, bottom) + (level(right, bottom) - level(left, bottom)) * dx
            mixed = mixed or ((upper + (lower - upper) * dy + 0.5f).toInt() shl shift)
        }
        return mixed
    }

    private companion object {
        /** About what a hole a quarter of a photo wide needs around it; more would take a phone several seconds and hundreds of megabytes. */
        const val MOST_PIXELS = 1_000_000f

        /** Any smaller, and what is around the hole has too few pieces left: a flat wall beside it wins over the sand it lies on. */
        const val SMALLEST = 64
        const val FEWEST_SOURCES = 40
        const val FIRST_ROUNDS = 12
        const val FULL_SEARCH_EVERY = 4
        const val FEWEST_ROUNDS = 2
    }
}

/** One size of the picture in [PictureFill]: its color [planes], filled in place, and for each patch that touches the hole the known patch it is [from]. */
private class FillSize(val planes: Array<FloatArray>, private val hole: BooleanArray, val width: Int, val height: Int) {
    private val depth = stepsTo { !hole[it] }
    private val outside = stepsTo { hole[it] }

    /** How far the deepest pixel of the hole is from a known one. */
    val deepest = depth.max()

    /** Patches by their middle pixel: those known whole, to copy from, and those that touch the hole. */
    val sources: IntArray
    private val targets: IntArray
    private val isSource = BooleanArray(hole.size)
    private val from = IntArray(hole.size) { NOWHERE }
    private val misfit = FloatArray(hole.size)
    private var usualMisfit = 1f

    // The known pixels count most, and those deep in the hole least: they are guesses.
    private val trust = FloatArray(hole.size) { if (hole[it]) max(LEAST_TRUST, exp(-TRUST_LOSS * depth[it])) else 1f }
    private val unit = 1f / max(width, height)

    init {
        val touches = widened(widened(hole, 1), width)
        val middles = IntArray(max(0, width - 2 * REACH) * max(0, height - 2 * REACH)) { (it / (width - 2 * REACH) + REACH) * width + it % (width - 2 * REACH) + REACH }
        val known = middles.count { !touches[it] }
        sources = IntArray(known)
        targets = IntArray(middles.size - known)
        var source = 0
        var target = 0
        for (middle in middles) if (touches[middle]) targets[target++] = middle else sources[source++] = middle
        for (middle in sources) isSource[middle] = true
    }

    val canSearchEverywhere = sources.size.toLong() * targets.size <= MOST_TRIES

    // [shape] a patch's reach wider: along a row when [step] is 1, along a column when it is the width.
    private fun widened(shape: BooleanArray, step: Int) = BooleanArray(shape.size) { at ->
        val place = if (step == 1) at % width else at / width
        val last = if (step == 1) width - 1 else height - 1
        var isNear = false
        for (move in max(-REACH, -place)..min(REACH, last - place)) if (shape[at + move * step]) isNear = true
        isNear
    }

    // Steps up, down, left or right to the nearest pixel that [isThere]: counted once down the picture, and once back up.
    private inline fun stepsTo(isThere: (Int) -> Boolean): IntArray {
        val steps = IntArray(width * height) { if (isThere(it)) 0 else FAR }
        for (at in steps.indices) {
            if (at % width > 0) steps[at] = min(steps[at], steps[at - 1] + 1)
            if (at >= width) steps[at] = min(steps[at], steps[at - width] + 1)
        }
        for (at in steps.indices.reversed()) {
            if (at % width < width - 1) steps[at] = min(steps[at], steps[at + 1] + 1)
            if (at < steps.size - width) steps[at] = min(steps[at], steps[at + width] + 1)
        }
        return steps
    }

    /** The same picture at half the size: a pixel is known when all four it comes from are, and has the mean color of the known ones. */
    fun half(): FillSize {
        val w = width / 2
        val h = height / 2
        val holes = BooleanArray(w * h)
        val halved = Array(planes.size) { FloatArray(w * h) }
        for (at in holes.indices) {
            var known = 0
            for (corner in 0 until 4) {
                val pixel = (at / w * 2 + corner / 2) * width + at % w * 2 + corner % 2
                if (hole[pixel]) continue
                known++
                for (plane in planes.indices) halved[plane][at] += planes[plane][pixel]
            }
            holes[at] = known < 4
            if (known > 0) for (plane in halved) plane[at] /= known
        }
        return FillSize(halved, holes, w, h)
    }

    /** A first guess for the hole: the pieces the [smaller] size found, or for the smallest one the colors of the rim carried inward. */
    fun begin(smaller: FillSize?) {
        if (smaller == null) return carryRimInward()
        for (target in targets) {
            val x = target % width
            val y = target / width
            val same = smaller.nearest(x / 2, y / 2) { smaller.from[it] != NOWHERE }
            val source = if (same == NOWHERE) {
                NOWHERE
            } else {
                val found = smaller.from[same]
                nearest(2 * (found % smaller.width + x / 2 - same % smaller.width) + x % 2, 2 * (found / smaller.width + y / 2 - same / smaller.width) + y % 2) { isSource[it] }
            }
            from[target] = if (source == NOWHERE) sources[target % sources.size] else source
            misfit[target] = 1f
        }
        paint()
    }

    private inline fun nearest(x: Int, y: Int, isRight: (Int) -> Boolean): Int {
        for (ring in 0..REACH) for (row in y - ring..y + ring) for (column in x - ring..x + ring) {
            if (column in 0 until width && row in 0 until height && isRight(row * width + column)) return row * width + column
        }
        return NOWHERE
    }

    private fun carryRimInward() {
        val inward = hole.indices.filter { hole[it] }.sortedBy { depth[it] }
        for (pixel in inward) {
            var known = 0
            val sums = FloatArray(planes.size)
            for (move in 0 until 9) {
                val x = pixel % width + move % 3 - 1
                val y = pixel / width + move / 3 - 1
                if (x !in 0 until width || y !in 0 until height || depth[y * width + x] >= depth[pixel]) continue
                known++
                for (plane in planes.indices) sums[plane] += planes[plane][y * width + x]
            }
            if (known > 0) for (plane in planes.indices) planes[plane][pixel] = sums[plane] / known
        }
    }

    // How badly the patch around [source] fits the one around [target], [limit] when it is no better than that.
    private fun misfitOf(target: Int, source: Int, limit: Float): Float {
        val climb = (target / width - source / width) * unit
        val away = outside[source] * unit
        var sum = climb * climb * HEIGHT_MATTERS + away * away * NEARNESS_MATTERS
        for (row in -REACH..REACH) {
            for (plane in planes) {
                var one = target + row * width - REACH
                var other = source + row * width - REACH
                repeat(SIDE) {
                    val difference = plane[one] - plane[other]
                    sum += difference * difference * trust[one]
                    one++
                    other++
                }
            }
            if (sum >= limit) return limit
        }
        return sum
    }

    /** Every known patch is tried for every patch of the hole; every few of them when that is too many tries. */
    fun searchEverywhere() {
        val apart = (sources.size.toLong() * targets.size / MOST_TRIES).toInt() + 1
        for (target in targets) {
            var least = Float.MAX_VALUE
            for (index in target % apart until sources.size step apart) {
                val found = misfitOf(target, sources[index], least)
                if (found >= least) continue
                least = found
                from[target] = sources[index]
            }
            misfit[target] = least
        }
    }

    /** Each patch tries the ones right around its own, and the ones beside those its neighbours have. */
    fun searchNearby(forward: Boolean) {
        for (index in targets.indices) {
            val target = targets[if (forward) index else targets.lastIndex - index]
            var best = from[target]
            var least = misfitOf(target, best, Float.MAX_VALUE)
            val attempt = { source: Int ->
                if (source in isSource.indices && isSource[source]) {
                    val found = misfitOf(target, source, least)
                    if (found < least) {
                        least = found
                        best = source
                    }
                }
            }
            if (from[target - 1] != NOWHERE) attempt(from[target - 1] + 1)
            if (from[target + 1] != NOWHERE) attempt(from[target + 1] - 1)
            if (from[target - width] != NOWHERE) attempt(from[target - width] + width)
            if (from[target + width] != NOWHERE) attempt(from[target + width] - width)
            val middle = best
            for (row in -1..1) for (column in -1..1) attempt(middle + row * width + column)
            from[target] = best
            misfit[target] = least
        }
    }

    // How much a patch has to say about the pixels under it: well fitting, near the rim.
    private fun say(target: Int) = trust[target] * exp(-FIT_MATTERS * misfit[target] / usualMisfit) + 1e-6f

    /** Every pixel of the hole becomes the mean of what the patches over it say. */
    fun paint() {
        val sorted = FloatArray(targets.size) { misfit[targets[it]] }.also { it.sort() }
        usualMisfit = max(1f, sorted[sorted.size * 3 / 4])
        val sums = Array(planes.size) { FloatArray(hole.size) }
        val says = FloatArray(hole.size)
        for (target in targets) {
            val say = say(target)
            val move = from[target] - target
            for (row in -REACH..REACH) for (pixel in target + row * width - REACH..target + row * width + REACH) {
                if (!hole[pixel]) continue
                says[pixel] += say
                for (plane in planes.indices) sums[plane][pixel] += planes[plane][pixel + move] * say
            }
        }
        for (pixel in hole.indices) if (hole[pixel] && says[pixel] > 0f) for (plane in planes.indices) planes[plane][pixel] = sums[plane][pixel] / says[pixel]
    }

    /** Takes away the steps where pieces from different places meet: the pieces keep their detail, and their brightness follows the rim. */
    fun smoothJoins() {
        for (plane in planes) {
            val missing = missingSteps(plane)
            val change = changeFor(missing, hole, width, height)
            // Held small: a step in a sky is, and a big one means the paint cut through something whose color would run into the hole.
            for (pixel in hole.indices) if (hole[pixel]) plane[pixel] += MOST_CHANGE * tanh(change[pixel] / MOST_CHANGE)
        }
    }

    // For each pixel, how much the steps to its four neighbours differ from what the pieces say they should be.
    private fun missingSteps(plane: FloatArray): FloatArray {
        val missing = FloatArray(hole.size)
        for (step in intArrayOf(1, width)) {
            val said = FloatArray(hole.size)
            val says = FloatArray(hole.size)
            for (target in targets) {
                val say = say(target)
                val move = from[target] - target
                for (row in -REACH until REACH) for (pixel in target + row * width - REACH until target + row * width + REACH) {
                    said[pixel] += (plane[pixel + move + step] - plane[pixel + move]) * say
                    says[pixel] += say
                }
            }
            for (pixel in 0 until hole.size - step) {
                val next = pixel + step
                if (says[pixel] == 0f || !hole[pixel] && !hole[next] || step == 1 && next % width == 0) continue
                val difference = said[pixel] / says[pixel] - (plane[next] - plane[pixel])
                missing[pixel] += difference
                missing[next] -= difference
            }
        }
        return missing
    }

    // The smooth change that puts the [missing] steps back and is 0 outside the hole: found small first, then refined at each size.
    private fun changeFor(missing: FloatArray, inside: BooleanArray, w: Int, h: Int): FloatArray {
        val change = FloatArray(missing.size)
        if (min(w, h) > SMALLEST_JOIN) {
            val halfWidth = (w + 1) / 2
            val fewer = FloatArray(halfWidth * ((h + 1) / 2))
            val within = BooleanArray(fewer.size) { true }
            for (at in missing.indices) {
                val same = at / w / 2 * halfWidth + at % w / 2
                if (inside[at]) fewer[same] += missing[at] else within[same] = false
            }
            val coarse = changeFor(fewer, within, halfWidth, (h + 1) / 2)
            for (at in missing.indices) if (inside[at]) change[at] = coarse[at / w / 2 * halfWidth + at % w / 2]
        }
        repeat(JOIN_ROUNDS) { round ->
            for (y in 0 until h) for (x in (y + round) % 2 until w step 2) {
                val at = y * w + x
                if (!inside[at]) continue
                var sum = 0f
                var neighbours = 0
                if (x > 0) sum += change[at - 1].also { neighbours++ }
                if (x < w - 1) sum += change[at + 1].also { neighbours++ }
                if (y > 0) sum += change[at - w].also { neighbours++ }
                if (y < h - 1) sum += change[at + w].also { neighbours++ }
                change[at] = (sum - missing[at]) / neighbours
            }
        }
        return change
    }

    companion object {
        /** Patches are 7 by 7 pixels. */
        const val REACH = 3
        private const val SIDE = 2 * REACH + 1
        private const val NOWHERE = -1
        private const val FAR = 1 shl 20
        private const val MOST_TRIES = 3_000_000L

        // Measured on 60 random holes in 12 photos (docs/TECHNICAL_DESIGN.md → Erase object); the result hardly changes around these values.
        private const val HEIGHT_MATTERS = 60_000f
        private const val NEARNESS_MATTERS = 60_000f
        private const val TRUST_LOSS = 0.35f
        private const val LEAST_TRUST = 0.02f
        private const val FIT_MATTERS = 1.5f
        private const val MOST_CHANGE = 14f
        private const val JOIN_ROUNDS = 16
        private const val SMALLEST_JOIN = 24
    }
}
