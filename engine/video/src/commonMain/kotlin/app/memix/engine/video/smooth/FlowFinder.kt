package app.memix.engine.video.smooth

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Finds where every part of a picture went in the next one (L-59), so that pictures in between can be drawn: small squares are matched from a tiny version of the two pictures up to the full size
 * given ([width] x [height], gray), each starting from what the smaller version and the squares next to it found ("dense inverse search"). Plain arithmetic, so both phones draw the same.
 */
internal class FlowFinder(private val width: Int, private val height: Int) {
    /** One picture with its smaller versions, ready to be compared. */
    class Levels internal constructor(internal val sizes: List<Level>)

    internal class Level(val width: Int, val height: Int, val gray: FloatArray) {
        val slopeX = FloatArray(gray.size)
        val slopeY = FloatArray(gray.size)

        init {
            for (y in 0 until height) for (x in 0 until width) {
                val i = y * width + x
                slopeX[i] = (gray[if (x < width - 1) i + 1 else i] - gray[if (x > 0) i - 1 else i]) / 2
                slopeY[i] = (gray[if (y < height - 1) i + width else i] - gray[if (y > 0) i - width else i]) / 2
            }
        }

        fun half(): Level {
            val w = width / 2
            val h = height / 2
            val out = FloatArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                val i = 2 * y * width + 2 * x
                out[y * w + x] = (gray[i] + gray[i + 1] + gray[i + width] + gray[i + width + 1]) / 4
            }
            return Level(w, h, out)
        }
    }

    fun levelsOf(gray: FloatArray): Levels = Levels(buildList {
        add(Level(width, height, gray))
        while (min(last().width, last().height) >= 2 * SMALLEST) add(last().half())
    })

    /** Where each pixel of [from] is in [to], as x and y steps in pixels, one pair after the other. */
    fun flow(from: Levels, to: Levels): FloatArray {
        var known: FloatArray? = null
        for (i in from.sizes.indices.reversed()) {
            val a = from.sizes[i]
            val start = known?.let { doubled(it, from.sizes[i + 1], a) } ?: FloatArray(a.gray.size * 2)
            known = Match(a, to.sizes[i], start).run()
        }
        return checkNotNull(known)
    }

    private fun doubled(flow: FloatArray, small: Level, large: Level): FloatArray {
        val out = FloatArray(large.gray.size * 2)
        for (y in 0 until large.height) for (x in 0 until large.width) {
            val from = min(y / 2, small.height - 1) * small.width + min(x / 2, small.width - 1)
            val i = 2 * (y * large.width + x)
            out[i] = 2 * flow[2 * from]
            out[i + 1] = 2 * flow[2 * from + 1]
        }
        return out
    }

    // One size of the two pictures: squares of SIDE pixels, STEP apart.
    private class Match(private val a: Level, private val b: Level, private val start: FloatArray) {
        private val columns = 1 + (a.width - SIDE + STEP - 1) / STEP
        private val rows = 1 + (a.height - SIDE + STEP - 1) / STEP
        private val stepX = FloatArray(columns * rows)
        private val stepY = FloatArray(columns * rows)
        private var left = 0
        private var top = 0
        private var mean = 0f
        private var xx = 0f
        private var xy = 0f
        private var yy = 0f
        private var pullX = 0f
        private var pullY = 0f

        fun run(): FloatArray {
            for (row in 0 until rows) for (column in 0 until columns) {
                val i = row * columns + column
                take(column, row)
                val middle = 2 * ((top + SIDE / 2) * a.width + left + SIDE / 2)
                settle(i, start[middle], start[middle + 1], if (column > 0) i - 1 else -1, if (row > 0) i - columns else -1)
            }
            for (row in rows - 1 downTo 0) for (column in columns - 1 downTo 0) {
                val i = row * columns + column
                take(column, row)
                settle(i, stepX[i], stepY[i], if (column < columns - 1) i + 1 else -1, if (row < rows - 1) i + columns else -1)
            }
            return spread()
        }

        private fun take(column: Int, row: Int) {
            left = min(column * STEP, a.width - SIDE)
            top = min(row * STEP, a.height - SIDE)
            var sum = 0f
            xx = 0f
            xy = 0f
            yy = 0f
            for (y in top until top + SIDE) for (i in y * a.width + left until y * a.width + left + SIDE) {
                val gx = a.slopeX[i]
                val gy = a.slopeY[i]
                sum += a.gray[i]
                xx += gx * gx
                xy += gx * gy
                yy += gy * gy
            }
            mean = sum / PIXELS
            // Never quite flat, so a square on a line or a plain wall stays where it was put instead of running along it.
            xx += LEAST_DETAIL
            yy += LEAST_DETAIL
        }

        // The best of what is known, its neighbors' steps and none, then walked downhill to where the square fits.
        private fun settle(i: Int, x0: Float, y0: Float, beside: Int, above: Int) {
            var x = x0
            var y = y0
            var best = apart(x, y)
            fun offer(tx: Float, ty: Float) {
                if (tx == x && ty == y) return
                val d = apart(tx, ty)
                if (d < best) {
                    best = d
                    x = tx
                    y = ty
                }
            }
            if (beside >= 0) offer(stepX[beside], stepY[beside])
            if (above >= 0) offer(stepX[above], stepY[above])
            val fromX = x
            val fromY = y
            val area = xx * yy - xy * xy
            apart(x, y)
            var atX = x
            var atY = y
            repeat(WALKS) {
                val dx = (yy * pullX - xy * pullY) / area
                val dy = (xx * pullY - xy * pullX) / area
                atX -= dx
                atY -= dy
                if (abs(atX - fromX) > SIDE || abs(atY - fromY) > SIDE) return@repeat
                val d = apart(atX, atY)
                if (d >= best) {
                    stepX[i] = x
                    stepY[i] = y
                    return
                }
                best = d
                x = atX
                y = atY
                if (dx * dx + dy * dy < CLOSE_ENOUGH) {
                    stepX[i] = x
                    stepY[i] = y
                    return
                }
            }
            stepX[i] = x
            stepY[i] = y
        }

        // How badly the square fits with this step, without a difference in brightness; and which way it would fit better.
        private fun apart(x: Float, y: Float): Float {
            val px = (left + x).coerceIn(-SIDE + 1f, b.width - 2f)
            val py = (top + y).coerceIn(-SIDE + 1f, b.height - 2f)
            val ix = floorOf(px)
            val iy = floorOf(py)
            val fx = px - ix
            val fy = py - iy
            var n = 0
            var sum = 0f
            for (row in 0 until SIDE) {
                val r0 = (iy + row).coerceIn(0, b.height - 1) * b.width
                val r1 = (iy + row + 1).coerceIn(0, b.height - 1) * b.width
                for (column in 0 until SIDE) {
                    val c0 = (ix + column).coerceIn(0, b.width - 1)
                    val c1 = (ix + column + 1).coerceIn(0, b.width - 1)
                    val upper = b.gray[r0 + c0] + (b.gray[r0 + c1] - b.gray[r0 + c0]) * fx
                    val lower = b.gray[r1 + c0] + (b.gray[r1 + c1] - b.gray[r1 + c0]) * fx
                    val value = upper + (lower - upper) * fy
                    seen[n++] = value
                    sum += value
                }
            }
            val shift = sum / PIXELS - mean
            var apart = 0f
            pullX = 0f
            pullY = 0f
            n = 0
            for (row in top until top + SIDE) for (i in row * a.width + left until row * a.width + left + SIDE) {
                val d = seen[n++] - shift - a.gray[i]
                apart += d * d
                pullX += d * a.slopeX[i]
                pullY += d * a.slopeY[i]
            }
            return apart
        }

        private val seen = FloatArray(PIXELS)

        // Every pixel takes the steps of the squares over it, those under which it looks the same counting most.
        private fun spread(): FloatArray {
            val out = FloatArray(a.gray.size * 2)
            val weights = FloatArray(a.gray.size)
            for (row in 0 until rows) for (column in 0 until columns) {
                left = min(column * STEP, a.width - SIDE)
                top = min(row * STEP, a.height - SIDE)
                val x = stepX[row * columns + column]
                val y = stepY[row * columns + column]
                for (py in top until top + SIDE) for (px in left until left + SIDE) {
                    val i = py * a.width + px
                    val weight = 1 / max(1f, abs(b.at(px + x, py + y) - a.gray[i]))
                    weights[i] += weight
                    out[2 * i] += weight * x
                    out[2 * i + 1] += weight * y
                }
            }
            for (i in weights.indices) {
                out[2 * i] /= weights[i]
                out[2 * i + 1] /= weights[i]
            }
            return out
        }

        private fun Level.at(x: Float, y: Float): Float {
            val px = x.coerceIn(0f, width - 1.001f)
            val py = y.coerceIn(0f, height - 1.001f)
            val ix = px.toInt()
            val iy = py.toInt()
            val i = iy * width + ix
            val upper = gray[i] + (gray[i + 1] - gray[i]) * (px - ix)
            val lower = gray[i + width] + (gray[i + width + 1] - gray[i + width]) * (px - ix)
            return upper + (lower - upper) * (py - iy)
        }

        private fun floorOf(x: Float): Int = if (x >= 0) x.toInt() else -((-x).toInt()) - 1
    }

    private companion object {
        const val SIDE = 8
        const val PIXELS = SIDE * SIDE
        const val STEP = 3
        const val WALKS = 12
        const val SMALLEST = 12
        const val LEAST_DETAIL = 1f
        const val CLOSE_ENOUGH = 0.0004f
    }
}
