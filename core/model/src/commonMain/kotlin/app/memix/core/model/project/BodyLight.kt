package app.memix.core.model.project

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The line, light and flames of a [BodyEffect] around a photo's cut-out (L-55, spec docs/ux/specs/L-54-body-effects.md): the CPU twin of `engine/video/kernels/shared_body_light.cikernel`,
 * which draws them in videos on both phones. Pure Kotlin on ARGB int arrays, like [CutOutAlpha], so the editor and the export make the same pixels. A photo stands still, so its flames do too.
 */
object BodyLight {
    /** The distance to the person is measured on a picture at most this big; it changes slowly, so the pixels between are filled in. */
    private const val FIELD_LONG_SIDE_PX = 512

    /** Draws [effect] into the see-through parts of [pixels] (a cut-out picture, straight alpha), in place. [checkActive] runs once per row. */
    fun drawBehind(pixels: IntArray, width: Int, height: Int, effect: BodyEffect, checkActive: () -> Unit = {}) {
        val shape = BodyEffectCatalog.shapeOf(effect)
        val field = Outside.of(pixels, width, height)
        val farthest = max(shape.lineTo + BodyEffectCatalog.LINE_SOFTNESS, if (shape.glow > 0f) shape.reach else 0f)
        val lift = shape.reach * BodyEffectCatalog.FLAME_LIFT * shape.flame
        val shorter = min(width, height).toFloat()
        val light = FloatArray(4)
        for (y in 0 until height) {
            checkActive()
            for (x in 0 until width) {
                val index = y * width + x
                val alpha = (pixels[index] ushr 24) / LEVELS
                if (alpha >= 1f) continue
                val d = field.at((x + 0.5f) / width, (y + 0.5f) / height)
                val below = if (lift > 0f) field.at((x + 0.5f) / width, (y + 0.5f + lift * shorter) / height) else d
                if (min(d, below) > farthest) continue
                lightAround(shape, effect.color, d, below, (x + 0.5f) / shorter, (height - y - 0.5f) / shorter, light)
                pixels[index] = over(pixels[index], alpha, light)
            }
        }
    }

    // The kernel's lightAround at second 0, into [out] as premultiplied red, green, blue and cover.
    private fun lightAround(shape: BodyShape, color: Long, d: Float, below: Float, px: Float, py: Float, out: FloatArray) {
        var reach = shape.reach
        var near = d
        if (shape.flame > 0f) {
            val n = 0.6f * cloudAt(px * 11f, py * 5f) + 0.4f * cloudAt(px * 24f + 7f, py * 11f)
            reach *= 0.12f + 0.88f * smoothstep(0.2f, 0.8f, n)
            near = min(d, below)
        }
        val t = 1f - (near / reach).coerceIn(0f, 1f)
        val lit = shape.glow * if (shape.flame > 0f) smoothstep(0f, 0.55f, t) else t * t
        val soft = BodyEffectCatalog.LINE_SOFTNESS
        val band = smoothstep(shape.lineFrom - soft, shape.lineFrom + soft, d) * (1f - smoothstep(shape.lineTo - soft, shape.lineTo + soft, d))
        val hot = shape.hot * t * t * t * t
        for (channel in 0..2) {
            val tint = ((color shr (16 - 8 * channel)).toInt() and BYTE_MASK) / LEVELS
            out[channel] = (tint + (1f - tint) * shape.lineWhite) * band + (tint + (1f - tint) * hot) * lit * (1f - band)
        }
        out[3] = band + lit * (1f - band)
    }

    // [pixel] (straight alpha [alpha]) over the premultiplied [light], as straight alpha again.
    private fun over(pixel: Int, alpha: Float, light: FloatArray): Int {
        val cover = alpha + (1f - alpha) * light[3]
        if (cover <= 0f) return pixel
        var result = (cover * LEVELS).roundToInt() shl 24
        for (channel in 0..2) {
            val shift = 16 - 8 * channel
            val mixed = ((pixel shr shift) and BYTE_MASK) * alpha + (1f - alpha) * light[channel] * LEVELS
            result = result or ((mixed / cover).roundToInt().coerceIn(0, BYTE_MASK) shl shift)
        }
        return result
    }

    private fun grainAt(x: Float, y: Float): Float {
        var a = fract(x * 0.1031f)
        var b = fract(y * 0.1031f)
        var c = a
        val add = a * (b + 33.33f) + b * (c + 33.33f) + c * (a + 33.33f)
        a += add
        b += add
        c += add
        return fract((a + b) * c)
    }

    private fun cloudAt(x: Float, y: Float): Float {
        val ix = floor(x)
        val iy = floor(y)
        val fx = (x - ix).let { it * it * (3f - 2f * it) }
        val fy = (y - iy).let { it * it * (3f - 2f * it) }
        val lower = grainAt(ix, iy) * (1f - fx) + grainAt(ix + 1f, iy) * fx
        val upper = grainAt(ix, iy + 1f) * (1f - fx) + grainAt(ix + 1f, iy + 1f) * fx
        return lower * (1f - fy) + upper * fy
    }

    private fun fract(x: Float): Float = x - floor(x)

    private fun smoothstep(from: Float, to: Float, x: Float): Float = ((x - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** How far outside the person's edge a place is, in shares of the picture's shorter side (negative inside). */
    private class Outside(private val distances: FloatArray, private val width: Int, private val height: Int) {
        /** At ([u], [v]), shares of the picture from its top left, filled in between the measured points. */
        fun at(u: Float, v: Float): Float {
            val x = (u * width - 0.5f).coerceIn(0f, width - 1f)
            val y = (v * height - 0.5f).coerceIn(0f, height - 1f)
            val left = x.toInt()
            val top = y.toInt()
            val right = min(left + 1, width - 1)
            val bottom = min(top + 1, height - 1)
            val fx = x - left
            val fy = y - top
            val upper = distances[top * width + left] * (1f - fx) + distances[top * width + right] * fx
            val lower = distances[bottom * width + left] * (1f - fx) + distances[bottom * width + right] * fx
            return (upper * (1f - fy) + lower * fy) * CutOutField.texelShareOf(width, height)
        }

        companion object {
            fun of(pixels: IntArray, width: Int, height: Int): Outside {
                val step = max(1f, max(width, height).toFloat() / FIELD_LONG_SIDE_PX)
                val across = max(1, (width / step).roundToInt())
                val down = max(1, (height / step).roundToInt())
                val alpha = ByteArray(across * down) { index -> meanAlpha(pixels, width, height, index % across, index / across, across, down).toByte() }
                val distances = FloatArray(across * down)
                CutOutField.measure(alpha, across, down, distances)
                for (index in distances.indices) if (CutOutField.isInside(alpha[index])) distances[index] = -distances[index]
                return Outside(distances, across, down)
            }

            // The mean alpha of the pixels under one field point.
            private fun meanAlpha(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, across: Int, down: Int): Int {
                val left = x * width / across
                val right = max(left + 1, (x + 1) * width / across)
                val top = y * height / down
                val bottom = max(top + 1, (y + 1) * height / down)
                var sum = 0
                for (row in top until bottom) for (column in left until right) sum += pixels[row * width + column] ushr 24
                return sum / ((right - left) * (bottom - top))
            }
        }
    }

    private const val BYTE_MASK = 0xFF
    private const val LEVELS = 255f
}
