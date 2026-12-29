package app.memix.core.domain.steady

import app.memix.core.model.project.CameraMove
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Reads the camera's shake from small gray pictures of a video, one after the other (L-58). It picks up to [COLUMNS] x [ROWS] spots with detail in the last picture, finds each of them again in the
 * new one, and takes the one move, turn and size change most of them agree on: people walking through the picture disagree and are left out. Plain arithmetic, so both phones measure the same.
 */
class ShakeMeter(private val width: Int, private val height: Int) {
    private val longSide = max(width, height).toFloat()
    private val columns = if (width >= height) COLUMNS else ROWS
    private val rows = if (width >= height) ROWS else COLUMNS
    private var last: List<Gray>? = null
    private val random = Random(SEED)

    // Where each spot was and is, from the middle, in pixels.
    private val most = COLUMNS * ROWS
    private val wasX = FloatArray(most)
    private val wasY = FloatArray(most)
    private val isX = FloatArray(most)
    private val isY = FloatArray(most)
    private val agrees = BooleanArray(most)

    // Which part of the picture each spot lies in, and how well each part went along with the camera lately: someone who walks in doesn't win over what was still before.
    private val part = IntArray(most)
    private val trust = FloatArray(most) { 1f }

    // One spot's patch with a rim of one pixel for its slopes.
    private val patch = FloatArray(RIMMED * RIMMED)
    private val slopeX = FloatArray(SIDE * SIDE)
    private val slopeY = FloatArray(SIDE * SIDE)
    private var xx = 0f
    private var xy = 0f
    private var yy = 0f
    private var mean = 0f
    private var apartX = 0f
    private var apartY = 0f
    private val fit = FloatArray(4)

    /**
     * How the camera moved since the last picture: the place in the last picture of each point of [levels] (gray, 0 to 255, [width] x [height]); null for the first picture, and when too little of
     * the last one is found again (a cut, a hand over the lens, a wall without detail).
     */
    fun next(levels: FloatArray): CameraMove? {
        val before = last
        val now = pyramid(Gray(width, height, levels.copyOf()))
        last = now
        if (before == null) return null
        val found = findAgain(before, now)
        return agreed(found)
    }

    private fun pyramid(first: Gray): List<Gray> = buildList {
        add(first)
        while (min(last().width, last().height) >= 2 * SMALLEST) add(last().half())
    }

    private fun findAgain(before: List<Gray>, now: List<Gray>): Int {
        val detail = Detail(before[0])
        var found = 0
        for (row in 0 until rows) for (column in 0 until columns) {
            val at = detail.best(column * width / columns, row * height / rows, (column + 1) * width / columns, (row + 1) * height / rows)
            if (at < 0) continue
            val x = (at % width).toFloat()
            val y = (at / width).toFloat()
            if (!track(before, now, x, y, found)) continue
            wasX[found] = x + 0.5f - width / 2f
            wasY[found] = y + 0.5f - height / 2f
            part[found] = row * columns + column
            found++
        }
        return found
    }

    // Lucas and Kanade, from the smallest picture up; leaves the new place in isX, isY at [index].
    private fun track(before: List<Gray>, now: List<Gray>, x: Float, y: Float, index: Int): Boolean {
        var moveX = 0f
        var moveY = 0f
        for (level in before.indices.reversed()) {
            val shrink = 1f / (1 shl level)
            // Pixel centres sit at .5 in every size.
            val atX = (x + 0.5f) * shrink - 0.5f
            val atY = (y + 0.5f) * shrink - 0.5f
            readPatch(before[level], atX, atY)
            val both = xx * yy - xy * xy
            if (level < before.lastIndex) {
                moveX *= 2
                moveY *= 2
            }
            if (both < 1f) {
                if (level == 0) return false
                continue
            }
            for (turn in 0 until MOST_STEPS) {
                compare(now[level], atX + moveX, atY + moveY)
                val stepX = (yy * apartX - xy * apartY) / both
                val stepY = (xx * apartY - xy * apartX) / both
                moveX += stepX
                moveY += stepY
                if (abs(stepX) < SMALL_STEP && abs(stepY) < SMALL_STEP) break
            }
        }
        val toX = x + 0.5f + moveX
        val toY = y + 0.5f + moveY
        if (toX < 0 || toY < 0 || toX > width || toY > height) return false
        isX[index] = toX - width / 2f
        isY[index] = toY - height / 2f
        return true
    }

    // The patch of [from] around ([atX], [atY]) with its slopes, and the sums of their products.
    private fun readPatch(from: Gray, atX: Float, atY: Float) {
        for (j in 0 until RIMMED) for (i in 0 until RIMMED) patch[j * RIMMED + i] = from.at(atX + i - HALF - 1, atY + j - HALF - 1)
        xx = 0f
        xy = 0f
        yy = 0f
        mean = 0f
        for (j in 0 until SIDE) for (i in 0 until SIDE) {
            val p = (j + 1) * RIMMED + i + 1
            val gx = (patch[p + 1] - patch[p - 1]) / 2
            val gy = (patch[p + RIMMED] - patch[p - RIMMED]) / 2
            slopeX[j * SIDE + i] = gx
            slopeY[j * SIDE + i] = gy
            xx += gx * gx
            xy += gx * gy
            yy += gy * gy
            mean += patch[p]
        }
        mean /= SIDE * SIDE
    }

    // How far the patch and what is around ([atX], [atY]) of [to] are apart, along the slopes. The light may have changed: only what differs from each one's own average counts.
    private fun compare(to: Gray, atX: Float, atY: Float) {
        var meanNow = 0f
        var slopesX = 0f
        var slopesY = 0f
        apartX = 0f
        apartY = 0f
        for (j in 0 until SIDE) for (i in 0 until SIDE) {
            val k = j * SIDE + i
            val seen = to.at(atX + i - HALF, atY + j - HALF)
            val apart = patch[(j + 1) * RIMMED + i + 1] - mean - seen
            meanNow += seen
            apartX += slopeX[k] * apart
            apartY += slopeY[k] * apart
            slopesX += slopeX[k]
            slopesY += slopeY[k]
        }
        meanNow /= SIDE * SIDE
        apartX += meanNow * slopesX
        apartY += meanNow * slopesY
    }

    // The move most of the first [count] spots agree on, by trying pairs of them; then the best fit of all that agree.
    private fun agreed(count: Int): CameraMove? {
        if (count < FEWEST) return null
        var most = 0f
        val best = FloatArray(4)
        repeat(TRIES) {
            val one = random.nextInt(count)
            val two = random.nextInt(count)
            val dx = isX[two] - isX[one]
            val dy = isY[two] - isY[one]
            val length = dx * dx + dy * dy
            if (length < longSide * longSide * NEAR * NEAR) return@repeat
            val ex = wasX[two] - wasX[one]
            val ey = wasY[two] - wasY[one]
            fit[0] = (dx * ex + dy * ey) / length
            fit[1] = (dx * ey - dy * ex) / length
            fit[2] = wasX[one] - fit[0] * isX[one] + fit[1] * isY[one]
            fit[3] = wasY[one] - fit[1] * isX[one] - fit[0] * isY[one]
            val agreeing = agreeing(count)
            if (agreeing > most) {
                most = agreeing
                fit.copyInto(best)
            }
        }
        best.copyInto(fit)
        repeat(2) {
            agreeing(count)
            fitAgreeing(count)
        }
        if ((0 until count).count { agrees[it] } < max(FEWEST, (count * AGREEING).toInt())) return null
        for (i in 0 until count) trust[part[i]] += ((if (agrees[i]) 1f else LEAST_TRUST) - trust[part[i]]) * TRUST_SPEED
        val size = hypot(fit[0], fit[1])
        if (size < 1 / MOST_GROWTH || size > MOST_GROWTH) return null
        return CameraMove(fit[2] / longSide, fit[3] / longSide, atan2(fit[1], fit[0]), ln(size))
    }

    // The trust of the spots that go along with [fit], within [TOLERANCE] pixels.
    private fun agreeing(count: Int): Float {
        var agreeing = 0f
        for (i in 0 until count) {
            val offX = fit[0] * isX[i] - fit[1] * isY[i] + fit[2] - wasX[i]
            val offY = fit[1] * isX[i] + fit[0] * isY[i] + fit[3] - wasY[i]
            agrees[i] = offX * offX + offY * offY < TOLERANCE * TOLERANCE
            if (agrees[i]) agreeing += trust[part[i]]
        }
        return agreeing
    }

    private fun fitAgreeing(count: Int) {
        var n = 0
        var midX = 0f
        var midY = 0f
        var oldX = 0f
        var oldY = 0f
        for (i in 0 until count) if (agrees[i]) {
            n++
            midX += isX[i]
            midY += isY[i]
            oldX += wasX[i]
            oldY += wasY[i]
        }
        if (n < 2) return
        midX /= n
        midY /= n
        oldX /= n
        oldY /= n
        var along = 0f
        var across = 0f
        var length = 0f
        for (i in 0 until count) if (agrees[i]) {
            val dx = isX[i] - midX
            val dy = isY[i] - midY
            val ex = wasX[i] - oldX
            val ey = wasY[i] - oldY
            along += dx * ex + dy * ey
            across += dx * ey - dy * ex
            length += dx * dx + dy * dy
        }
        if (length <= 0f) return
        fit[0] = along / length
        fit[1] = across / length
        fit[2] = oldX - fit[0] * midX + fit[1] * midY
        fit[3] = oldY - fit[1] * midX - fit[0] * midY
    }

    /** One gray picture; a place outside reads its nearest edge. */
    private class Gray(val width: Int, val height: Int, val levels: FloatArray) {
        fun at(x: Float, y: Float): Float {
            val insideX = x.coerceIn(0f, width - 1.001f)
            val insideY = y.coerceIn(0f, height - 1.001f)
            val left = insideX.toInt()
            val top = insideY.toInt()
            val shareX = insideX - left
            val shareY = insideY - top
            val i = top * width + left
            val upper = levels[i] + (levels[i + 1] - levels[i]) * shareX
            val lower = levels[i + width] + (levels[i + width + 1] - levels[i + width]) * shareX
            return upper + (lower - upper) * shareY
        }

        fun half(): Gray {
            val w = width / 2
            val h = height / 2
            // Averages of 2 x 2; an odd last column or row is left out.
            return Gray(w, h, FloatArray(w * h) {
                val i = (it / w) * 2 * width + (it % w) * 2
                (levels[i] + levels[i + 1] + levels[i + width] + levels[i + width + 1]) / 4
            })
        }
    }

    /** Where a picture has detail in both directions: corners, not edges along one line. */
    private class Detail(private val picture: Gray) {
        private val width = picture.width
        private val height = picture.height

        /** The place with the most detail between ([left], [top]) and ([right], [bottom]), as an index in the picture, or -1 when it is plain there. */
        fun best(left: Int, top: Int, right: Int, bottom: Int): Int {
            var most = LEAST_DETAIL
            var best = -1
            var y = max(top, RIM)
            while (y < min(bottom, height - RIM)) {
                var x = max(left, RIM)
                while (x < min(right, width - RIM)) {
                    val detail = detailAt(x, y)
                    if (detail > most) {
                        most = detail
                        best = y * width + x
                    }
                    x += SPACING
                }
                y += SPACING
            }
            return best
        }

        // The weaker of the two directions (Shi and Tomasi), over every second pixel around.
        private fun detailAt(x: Int, y: Int): Float {
            var xx = 0f
            var xy = 0f
            var yy = 0f
            for (j in -REACH..REACH step 2) for (i in -REACH..REACH step 2) {
                val p = (y + j) * width + x + i
                val gx = picture.levels[p + 1] - picture.levels[p - 1]
                val gy = picture.levels[p + width] - picture.levels[p - width]
                xx += gx * gx
                xy += gx * gy
                yy += gy * gy
            }
            return (xx + yy) / 2 - sqrt((xx - yy) * (xx - yy) / 4 + xy * xy)
        }

        private companion object {
            const val REACH = 4
            const val RIM = 6
            const val SPACING = 3
            const val LEAST_DETAIL = 150f
        }
    }

    companion object {
        /** The longer side of the pictures it reads. */
        const val LONG_SIDE_PX = 240
        private const val COLUMNS = 12
        private const val ROWS = 7
        private const val SIDE = 11
        private const val HALF = 5
        private const val RIMMED = SIDE + 2
        private const val SMALLEST = 15
        private const val MOST_STEPS = 8
        private const val SMALL_STEP = 0.01f
        private const val SEED = 58
        private const val TRIES = 80
        private const val FEWEST = 8
        private const val NEAR = 0.15f
        private const val TOLERANCE = 0.6f
        private const val AGREEING = 0.2f
        private const val LEAST_TRUST = 0.1f
        private const val TRUST_SPEED = 0.2f
        private const val MOST_GROWTH = 1.3f
    }
}
