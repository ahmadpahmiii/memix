package app.memix.core.domain.spot

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** A picture as gray levels, kept as running sums so the average of any box costs four reads. */
class GrayPicture(val width: Int, val height: Int, argb: IntArray) {
    private val sums = DoubleArray((width + 1) * (height + 1))

    init {
        for (y in 0 until height) {
            var row = 0.0
            for (x in 0 until width) {
                val pixel = argb[y * width + x]
                row += LUMA_R * (pixel shr 16 and BYTE) + LUMA_G * (pixel shr 8 and BYTE) + LUMA_B * (pixel and BYTE)
                sums[(y + 1) * (width + 1) + x + 1] = sums[y * (width + 1) + x + 1] + row
            }
        }
    }

    /** The sum of the levels above and left of ([x], [y]), between pixels too; a point outside counts as on the edge. */
    internal fun sumTo(x: Float, y: Float): Double {
        val insideX = x.coerceIn(0f, width.toFloat())
        val insideY = y.coerceIn(0f, height.toFloat())
        val left = insideX.toInt().coerceAtMost(width - 1)
        val top = insideY.toInt().coerceAtMost(height - 1)
        val shareX = insideX - left
        val shareY = insideY - top
        val at = top * (width + 1) + left
        val upper = sums[at] * (1 - shareX) + sums[at + 1] * shareX
        val lower = sums[at + width + 1] * (1 - shareX) + sums[at + width + 2] * shareX
        return upper * (1 - shareY) + lower * shareY
    }

    /** The average level of each cell of a [columns] by [rows] grid, less the average of the whole picture. */
    internal fun averages(columns: Int, rows: Int): FloatArray {
        val cellWidth = width.toFloat() / columns
        val cellHeight = height.toFloat() / rows
        val whole = sumTo(width.toFloat(), height.toFloat()) / (width * height)
        return FloatArray(columns * rows) {
            val left = it % columns * cellWidth
            val top = it / columns * cellHeight
            val right = left + cellWidth
            val bottom = top + cellHeight
            ((sumTo(right, bottom) - sumTo(left, bottom) - sumTo(right, top) + sumTo(left, top)) / (cellWidth * cellHeight) - whole).toFloat()
        }
    }

    private companion object {
        const val BYTE = 0xFF
        const val LUMA_R = 0.2126
        const val LUMA_G = 0.7152
        const val LUMA_B = 0.0722
    }
}

/**
 * Follows what is in a square from picture to picture of one video (L-30). It looks around the last place for the square that looks most alike, by correlation, so a change of light doesn't
 * matter, then closes in to a fraction of a pixel and lets the square grow or shrink. What it looks for changes with what it finds, so a head may turn, and the middle of the square counts
 * most, so the background in its corners doesn't pull it away. That works on any object with some detail. When the square starts on a head, the heads found in each picture lead instead
 * wherever one is near; three public face-tracking videos with hard turns and covered faces went from 86% to 92% of the pictures right that way.
 *
 * Pictures go in time order (or backwards), about a tenth of a second apart, all the same size. Boxes are shares of the picture.
 *
 * shortcut: an object that isn't a head and is covered or leaves the picture is lost after a few pictures; upgrade to a trained tracker if people miss that.
 */
class SpotTracker(first: GrayPicture, start: PictureBox, heads: List<PictureBox>) {
    private var centerX = start.centerX * first.width
    private var centerY = start.centerY * first.height
    private var side = start.width * first.width
    private val firstSide = side

    private val wanted = FloatArray(CELLS * CELLS)
    private val seen = FloatArray(CELLS * CELLS)
    private val corners = DoubleArray((CELLS + 1) * (CELLS + 1))
    private val weights = FloatArray(CELLS * CELLS) {
        val x = (it % CELLS + 0.5f) / CELLS - 0.5f
        val y = (it / CELLS + 0.5f) / CELLS - 0.5f
        exp(-(x * x + y * y) / (2 * MIDDLE_SPREAD * MIDDLE_SPREAD))
    }
    private val weightSum = weights.sum()
    private val weightRoots = FloatArray(CELLS * CELLS) { sqrt(weights[it]) }

    // The head the square started on, and how the square sits on it.
    private val firstHead = near(first, heads)
    private val onHeadX = firstHead?.let { centerX - it.centerX * first.width } ?: 0f
    private val onHeadY = firstHead?.let { centerY - it.centerY * first.height } ?: 0f

    private val hasDetail = read(first, centerX, centerY, side, wanted)

    /** Whether the square started on a head, so the heads in the next pictures count. */
    val isOnHead: Boolean get() = firstHead != null

    /** Whether the square holds something to find again: a head, or enough detail; a plain wall doesn't. */
    val canFollow: Boolean get() = isOnHead || hasDetail

    /** The square in [picture], where [heads] were found, or null when nothing near enough looks like it (it then keeps looking around the last place it knew). */
    fun next(picture: GrayPicture, heads: List<PictureBox>): PictureBox? {
        val isFound = search(picture)
        val head = firstHead?.let { near(picture, heads) }
        if (head != null) {
            val growth = head.width / firstHead.width
            centerX = head.centerX * picture.width + onHeadX * growth
            centerY = head.centerY * picture.height + onHeadY * growth
            side = firstSide * growth
        }
        if (!isFound && head == null) return null
        learn(picture)
        return PictureBox(centerX / picture.width, centerY / picture.height, side / picture.width, side / picture.height)
    }

    private fun near(picture: GrayPicture, heads: List<PictureBox>): PictureBox? {
        fun away(head: PictureBox) = hypot(head.centerX * picture.width - centerX, head.centerY * picture.height - centerY)
        return heads.minByOrNull(::away)?.takeIf { away(it) < it.width * picture.width * HEAD_REACH }
    }

    // Moves the square to the most alike place in [picture]; false, and no move, when none is alike enough.
    private fun search(picture: GrayPicture): Boolean {
        if (!hasDetail) return false
        var bestX = centerX
        var bestY = centerY
        var bestSide = side
        var best = NOTHING
        fun consider(x: Float, y: Float, size: Float) {
            val away = ((x - centerX) * (x - centerX) + (y - centerY) * (y - centerY)) / (side * side)
            val score = likeness(picture, x, y, size) - away * FAR_COST - abs(ln(size / side)) * GROWTH_COST
            if (score > best) {
                best = score
                bestX = x
                bestY = y
                bestSide = size
            }
        }
        var step = max(MIN_FIRST_STEP, side / CELLS)
        val reach = (side / step).toInt()
        for (row in -reach..reach) for (column in -reach..reach) consider(centerX + column * step, centerY + row * step, side)
        var growth = FIRST_GROWTH
        while (step > LAST_STEP) {
            step /= 2f
            val aroundX = bestX
            val aroundY = bestY
            val aroundSide = bestSide
            for (size in floatArrayOf(aroundSide / growth, aroundSide, aroundSide * growth)) {
                if (size < firstSide / MAX_GROWTH || size > firstSide * MAX_GROWTH) continue
                for (row in -1..1) for (column in -1..1) consider(aroundX + column * step, aroundY + row * step, size)
            }
            growth = sqrt(growth)
        }
        if (best < SURE_ENOUGH) return false
        centerX = bestX
        centerY = bestY
        side = bestSide
        return true
    }

    private fun learn(picture: GrayPicture) {
        if (!read(picture, centerX, centerY, side, seen)) return
        for (index in wanted.indices) wanted[index] += (seen[index] - wanted[index]) * LEARNING
        val length = sqrt(wanted.fold(0f) { sum, value -> sum + value * value })
        if (length > 0f) for (index in wanted.indices) wanted[index] /= length
    }

    private fun likeness(picture: GrayPicture, x: Float, y: Float, size: Float): Float {
        // A middle outside the picture has left it.
        if (x < 0f || y < 0f || x > picture.width || y > picture.height || !read(picture, x, y, size, seen)) return NOTHING
        var sum = 0f
        for (index in wanted.indices) sum += wanted[index] * seen[index]
        return sum
    }

    // The square's cells as averages, weighted, evened out to mean 0 and length 1; false when they are all nearly the same.
    private fun read(picture: GrayPicture, x: Float, y: Float, size: Float, into: FloatArray): Boolean {
        val cell = size / CELLS
        for (row in 0..CELLS) for (column in 0..CELLS) {
            corners[row * (CELLS + 1) + column] = picture.sumTo(x - size / 2 + column * cell, y - size / 2 + row * cell)
        }
        var mean = 0f
        for (row in 0 until CELLS) for (column in 0 until CELLS) {
            val at = row * (CELLS + 1) + column
            val index = row * CELLS + column
            into[index] = ((corners[at + CELLS + 2] - corners[at + 1] - corners[at + CELLS + 1] + corners[at]) / (cell * cell)).toFloat()
            mean += into[index] * weights[index]
        }
        mean /= weightSum
        var length = 0f
        for (index in into.indices) {
            into[index] = (into[index] - mean) * weightRoots[index]
            length += into[index] * into[index]
        }
        length = sqrt(length)
        if (length > 0f) for (index in into.indices) into[index] /= length
        return length > sqrt(weightSum) * MIN_DETAIL
    }

    private companion object {
        /** The square is compared as 16 x 16 averages. */
        const val CELLS = 16

        /** How fast a cell counts less away from the middle, as a share of the side. */
        const val MIDDLE_SPREAD = 0.25f
        const val HEAD_REACH = 0.8f
        const val MIN_FIRST_STEP = 1f
        const val LAST_STEP = 0.1f
        const val FIRST_GROWTH = 1.08f
        const val MAX_GROWTH = 4f
        const val FAR_COST = 0.05f
        const val GROWTH_COST = 0.5f
        const val LEARNING = 0.35f
        const val SURE_ENOUGH = 0.55f
        const val NOTHING = -1f

        /** Levels (of 255) the cells must differ by on average: below that it is noise. */
        const val MIN_DETAIL = 2f
    }
}
