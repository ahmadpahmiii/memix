package app.memix.core.domain.cutout

import app.memix.core.model.project.CutOutVideoCatalog
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The refine of a video cut-out (P4-13b, spec docs/ux/specs/P4-13-video-background-removal.md → How it is cut). The model's mask is small (256 pixels on its long side);
 * what the screen needs is an edge as sharp as the picture. So the mask is turned into a **signed distance field** (how far each mask pixel is from the edge, in mask
 * pixels, positive inside) that the GPU samples bilinearly at the output's own resolution: the alpha ramp, Edge softness and Edge size are then measured in shares of the
 * output's shorter side, so a 540 p preview and a 2160 p export draw the same edge and only the export's pixels are finer.
 *
 * Pure Kotlin on byte arrays so the preview, the export and (in P7) iOS read one definition, and a JVM harness can check it. Nothing here allocates once its arrays exist.
 */
object CutOutField {
    private const val HALF = 128
    private const val BYTE_MASK = 0xFF
    private const val LEVELS = 255f
    private const val DIAGONAL = 1.4142135f
    private const val NOT_REACHED = Float.MAX_VALUE

    /**
     * Averages [frames] (the masks of the neighboring frames, the frame itself in the middle; null where a frame hasn't been cut) into [out], with triangular weights: the
     * middle frame counts [frames].size / 2 + 1, the outermost 1. A missing frame is left out and the others share its weight (Steady edges, spec → How it is cut).
     */
    fun average(frames: Array<ByteArray?>, out: ByteArray) {
        val radius = frames.size / 2
        val single = frames.singleOrNull()
        if (single != null) {
            single.copyInto(out)
            return
        }
        for (index in out.indices) {
            var sum = 0
            var weights = 0
            for (k in frames.indices) {
                val frame = frames[k] ?: continue
                val weight = radius + 1 - abs(k - radius)
                sum += weight * (frame[index].toInt() and BYTE_MASK)
                weights += weight
            }
            out[index] = if (weights == 0) 0 else ((sum + weights / 2) / weights).toByte()
        }
    }

    /**
     * Writes the signed distance field of [alpha] ([width] x [height], 255 where the person is) into [out], one byte per pixel: 128 is on the edge, 255 is
     * [CutOutVideoCatalog.FIELD_RANGE_TEXELS] or more inside, 0 as far outside. [scratch] holds one float per pixel.
     *
     * The edge sits where the soft mask crosses one half between two neighbors of different sides, found to a fraction of a pixel (so a soft model answer keeps its
     * sub-pixel position); the distance then spreads outward through each side with a two-pass 3 x 3 chamfer (error under 8%).
     */
    fun distanceField(alpha: ByteArray, width: Int, height: Int, out: ByteArray, scratch: FloatArray) {
        seedEdge(alpha, width, height, scratch)
        spread(alpha, width, height, scratch)
        encode(alpha, scratch, out)
    }

    /** The distance, in mask pixels (positive inside), an encoded field byte stands for. */
    fun distanceOf(encoded: Int): Float = (encoded / LEVELS * 2f - 1f) * CutOutVideoCatalog.FIELD_RANGE_TEXELS

    /** One mask pixel as a share of the frame's shorter side: the mask has the frame's proportions, so its shorter side is this many pixels across. */
    fun texelShareOf(maskWidth: Int, maskHeight: Int): Float = 1f / min(maskWidth, maskHeight)

    /**
     * The alpha (0 to 1) of a point [distanceTexels] inside the edge (negative outside): the CPU twin of the shader. [guideShiftShare] is the export's guided step
     * ([guidedShiftShare]); 0 in the preview.
     */
    fun alphaOf(distanceTexels: Float, texelShare: Float, softness: Float, edgeSize: Int, guideShiftShare: Float = 0f): Float {
        val half = CutOutVideoCatalog.halfRampShareOf(softness)
        val shifted = distanceTexels * texelShare + CutOutVideoCatalog.edgeShiftShareOf(edgeSize) + guideShiftShare
        val t = ((shifted + half) / (2f * half)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * The export's guided step (CPU twin of the shader): from the picture's color [inside] and [outside] the edge (a texel or so each side of it) and the color [here] of
     * the pixel, how far (a share of the shorter side, at most [CutOutVideoCatalog.GUIDE_SHIFT_SHARE]) the edge should move at this pixel ([maxShiftShare] from [CutOutVideoCatalog.guideShiftShareOf]): positive when the pixel is
     * more like the inside. Colors are red, green and blue, 0 to 1. Zero where the two sides look alike (a green shirt against a green wall) or the pixel is far from the edge.
     */
    fun guidedShiftShare(inside: FloatArray, outside: FloatArray, here: FloatArray, distanceTexels: Float, maxShiftShare: Float = CutOutVideoCatalog.GUIDE_SHIFT_SHARE): Float {
        var along = 0f
        var span = 0f
        for (channel in 0 until CHANNELS) {
            val spread = inside[channel] - outside[channel]
            along += (here[channel] - outside[channel]) * spread
            span += spread * spread
        }
        val trust = smoothstep(CutOutVideoCatalog.GUIDE_SPAN_FROM, CutOutVideoCatalog.GUIDE_SPAN_TO, span)
        val near = 1f - smoothstep(CutOutVideoCatalog.GUIDE_BAND_FROM_TEXELS, CutOutVideoCatalog.GUIDE_BAND_TO_TEXELS, abs(distanceTexels))
        val like = if (span <= 0f) HALF_LIKE else (along / span).coerceIn(0f, 1f)
        return (like * 2f - 1f) * trust * near * maxShiftShare
    }

    private fun smoothstep(from: Float, to: Float, x: Float): Float {
        val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // Distance from each pixel next to the other side to where the mask crosses one half, along the axis between them; every other pixel waits to be reached.
    private fun seedEdge(alpha: ByteArray, width: Int, height: Int, distance: FloatArray) {
        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val here = alpha[index].toInt() and BYTE_MASK
                var nearest = NOT_REACHED
                if (x > 0) nearest = min(nearest, crossing(here, alpha[index - 1].toInt() and BYTE_MASK))
                if (x < width - 1) nearest = min(nearest, crossing(here, alpha[index + 1].toInt() and BYTE_MASK))
                if (y > 0) nearest = min(nearest, crossing(here, alpha[index - width].toInt() and BYTE_MASK))
                if (y < height - 1) nearest = min(nearest, crossing(here, alpha[index + width].toInt() and BYTE_MASK))
                distance[index] = nearest
            }
        }
    }

    // Where between a pixel and its neighbor the mask is one half, as a share of the step between them; not reached when both are on the same side.
    private fun crossing(here: Int, neighbor: Int): Float {
        if ((here >= HALF) == (neighbor >= HALF)) return NOT_REACHED
        val gap = abs(here - neighbor)
        return if (gap == 0) 0.5f else abs(here - HALF + 0.5f) / gap
    }

    private fun spread(alpha: ByteArray, width: Int, height: Int, distance: FloatArray) {
        for (y in 0 until height) for (x in 0 until width) relax(alpha, width, height, distance, x, y, forward = true)
        for (y in height - 1 downTo 0) for (x in width - 1 downTo 0) relax(alpha, width, height, distance, x, y, forward = false)
    }

    // One pixel takes the nearest of its already-visited neighbors on the same side of the edge, plus the step to it.
    private fun relax(alpha: ByteArray, width: Int, height: Int, distance: FloatArray, x: Int, y: Int, forward: Boolean) {
        val index = y * width + x
        val inside = (alpha[index].toInt() and BYTE_MASK) >= HALF
        val step = if (forward) -1 else 1
        var best = distance[index]
        for (dy in 0..1) {
            val ny = y + dy * step
            if (ny !in 0 until height) continue
            for (dx in -1..1) {
                if (dy == 0 && dx != step) continue
                val nx = x + dx
                if (nx !in 0 until width) continue
                val neighbor = ny * width + nx
                if (((alpha[neighbor].toInt() and BYTE_MASK) >= HALF) != inside) continue
                val reach = distance[neighbor]
                if (reach == NOT_REACHED) continue
                best = min(best, reach + if (dx == 0 || dy == 0) 1f else DIAGONAL)
            }
        }
        distance[index] = best
    }

    private fun encode(alpha: ByteArray, distance: FloatArray, out: ByteArray) {
        val range = CutOutVideoCatalog.FIELD_RANGE_TEXELS
        for (index in out.indices) {
            val inside = (alpha[index].toInt() and BYTE_MASK) >= HALF
            val reach = min(distance[index], range)
            val signed = if (inside) reach else -reach
            out[index] = ((signed / range * 0.5f + 0.5f) * LEVELS + 0.5f).toInt().coerceIn(0, BYTE_MASK).toByte()
        }
    }

    private const val CHANNELS = 3
    private const val HALF_LIKE = 0.5f
}
