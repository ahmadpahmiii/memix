package app.memix.engine.video.compositor

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The soft edge of a caption's shadow: a blur of the shadow's coverage (one byte per pixel) with the Gaussian's sigma, done as three box blurs of nearly the same
 * total width (the standard fast approximation, within a few percent of the Gaussian). Android's `BlurMaskFilter` is a Gaussian of sigma `0.57735 x radius + 0.5`
 * ([sigmaOfRadius], Skia's rule), so the same radius gives the same softness. Pure Kotlin on byte arrays; run once per caption look, never per frame.
 */
internal object ShadowBlur {
    /** Skia's conversion from a blur filter's radius to its Gaussian sigma; 0 for no blur. */
    fun sigmaOfRadius(radius: Float): Float = if (radius > 0f) SIGMA_PER_RADIUS * radius + SIGMA_BASE else 0f

    /** [coverage] ([width] x [height], one byte per pixel) blurred with [sigma] pixels; the picture outside counts as empty, so the shadow fades out at the edge. */
    fun blurred(coverage: ByteArray, width: Int, height: Int, sigma: Float): ByteArray {
        if (sigma <= 0f) return coverage
        val sizes = boxSizes(sigma)
        var current = IntArray(coverage.size) { coverage[it].toInt() and BYTE_MASK }
        var scratch = IntArray(coverage.size)
        for (boxWidth in sizes) {
            val radius = (boxWidth - 1) / 2
            boxAlongRows(current, scratch, width, height, radius)
            boxAlongColumns(scratch, current, width, height, radius)
        }
        return ByteArray(coverage.size) { current[it].coerceIn(0, BYTE_MASK).toByte() }
    }

    // The widths of three boxes whose blurs add up to a Gaussian of [sigma] (each odd): a few of the lower width, the rest one step wider.
    private fun boxSizes(sigma: Float): IntArray {
        val ideal = sqrt(12f * sigma * sigma / BOX_PASSES + 1f)
        var lower = floor(ideal).toInt()
        if (lower % 2 == 0) lower--
        lower = lower.coerceAtLeast(1)
        val upper = lower + 2
        val lowerCount = ((12f * sigma * sigma - BOX_PASSES * lower * lower - 4f * BOX_PASSES * lower - 3f * BOX_PASSES) / (-4f * lower - 4f)).roundToInt().coerceIn(0, BOX_PASSES)
        return IntArray(BOX_PASSES) { if (it < lowerCount) lower else upper }
    }

    private fun boxAlongRows(from: IntArray, to: IntArray, width: Int, height: Int, radius: Int) {
        val span = 2 * radius + 1
        for (y in 0 until height) {
            val row = y * width
            var sum = 0
            for (x in 0..minOf(radius, width - 1)) sum += from[row + x]
            for (x in 0 until width) {
                to[row + x] = (sum + span / 2) / span
                val leaving = x - radius
                val entering = x + radius + 1
                if (leaving >= 0) sum -= from[row + leaving]
                if (entering < width) sum += from[row + entering]
            }
        }
    }

    private fun boxAlongColumns(from: IntArray, to: IntArray, width: Int, height: Int, radius: Int) {
        val span = 2 * radius + 1
        for (x in 0 until width) {
            var sum = 0
            for (y in 0..minOf(radius, height - 1)) sum += from[y * width + x]
            for (y in 0 until height) {
                to[y * width + x] = (sum + span / 2) / span
                val leaving = y - radius
                val entering = y + radius + 1
                if (leaving >= 0) sum -= from[leaving * width + x]
                if (entering < height) sum += from[entering * width + x]
            }
        }
    }

    private const val SIGMA_PER_RADIUS = 0.57735f
    private const val SIGMA_BASE = 0.5f
    private const val BOX_PASSES = 3
    private const val BYTE_MASK = 0xFF
}
