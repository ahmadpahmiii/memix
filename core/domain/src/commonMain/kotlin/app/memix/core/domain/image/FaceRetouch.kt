package app.memix.core.domain.image

import app.memix.core.domain.image.EffectPixels.mix
import app.memix.core.domain.image.EffectPixels.smoothstep
import app.memix.core.domain.image.ImagePipeline.LUMA_B
import app.memix.core.domain.image.ImagePipeline.LUMA_G
import app.memix.core.domain.image.ImagePipeline.LUMA_R
import app.memix.core.model.project.FaceEdit
import app.memix.core.model.project.FacePart
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The color part of the Face tool (L-60): smoother skin, brighter eyes, whiter teeth. Skin is smoothed with a guided filter, which evens out what
 * differs a little (spots, pores, shine) and leaves what differs a lot (lashes, lips, hair, the edge of the face); eyes, brows and lips are also left
 * out by their lines, and what isn't the color of the skin by its color.
 */
internal object FaceRetouch {
    suspend fun apply(face: FaceEdit, on: FaceLines, pixels: IntArray, width: Int, height: Int) {
        val smooth = face.amountOf(FacePart.SMOOTH)
        if (smooth > 0f) smoothSkin(smooth, on, pixels, width, height)
        val light = face.amountOf(FacePart.EYE_LIGHT)
        if (light > 0f) for (eye in on.eyeLines) recolor(eye, on.halfWidth * EYE_EDGE, pixels, width, height) { rgb, share -> lightEye(rgb, light * share) }
        val teeth = face.amountOf(FacePart.TEETH)
        if (teeth > 0f && on.mouthLine.size >= 6) recolor(on.mouthLine, on.halfWidth * MOUTH_EDGE, pixels, width, height) { rgb, share -> whitenTeeth(rgb, teeth * share) }
    }

    // The white and the iris get light, the pupil and the lashes stay dark; the red of a tired eye goes.
    private fun lightEye(rgb: FloatArray, by: Float) {
        val luma = lumaOf(rgb)
        for (c in 0..2) {
            val plain = mix(rgb[c], luma, 0.35f * by * smoothstep(0.35f, 0.7f, luma))
            rgb[c] = 1f - (1f - plain).pow(1f + 0.9f * by)
        }
    }

    // Teeth are bright and never as red as gums, tongue and lips; yellow goes and a little light comes.
    private fun whitenTeeth(rgb: FloatArray, by: Float) {
        val luma = lumaOf(rgb)
        val tooth = by * smoothstep(0.2f, 0.09f, rgb[0] - rgb[1]) * smoothstep(0.22f, 0.45f, luma)
        for (c in 0..2) rgb[c] = 1f - (1f - mix(rgb[c], luma, 0.75f * tooth)).pow(1f + 0.55f * tooth)
    }

    /** Runs [change] on the color of each pixel inside [line] with how much of it counts, fading out over [edge] pixels. */
    private inline fun recolor(line: FloatArray, edge: Float, pixels: IntArray, width: Int, height: Int, change: (FloatArray, Float) -> Unit) {
        val area = Area.around(line, edge, width, height) ?: return
        val rgb = FloatArray(3)
        for (y in area.top until area.bottom) for (x in area.left until area.right) {
            val share = shareInside(line, x + 0.5f, y + 0.5f, edge)
            if (share <= 0f) continue
            val color = pixels[y * width + x]
            read(color, rgb)
            change(rgb, share)
            pixels[y * width + x] = EffectPixels.pack(color, rgb[0], rgb[1], rgb[2])
        }
    }

    private suspend fun smoothSkin(amount: Float, on: FaceLines, pixels: IntArray, width: Int, height: Int) {
        val soft = on.halfWidth * SKIN_EDGE
        val area = Area.around(on.outline, soft, width, height) ?: return
        val small = SmallFace(area, max(1, ceil(area.width / SMALL_WIDTH_PX).toInt()), pixels, width)
        val skin = small.skinOf(on)
        val filter = small.guidedFilter(max(1, (on.halfWidth * 2 * RADIUS / small.step + 0.5f).toInt()))
        EffectPixels.forRows(area.bottom - area.top) { rows ->
            val rgb = FloatArray(3)
            val line = FloatArray(6)
            for (row in rows) for (x in area.left until area.right) {
                val y = area.top + row
                val color = pixels[y * width + x]
                if (color ushr 24 == 0) continue
                val sx = (x - area.left + 0.5f) / small.step - 0.5f
                val sy = (row + 0.5f) / small.step - 0.5f
                read(color, rgb)
                val share = amount * MOST_SMOOTH * small.between(skin.places, sx, sy) * skin.likeness(rgb)
                if (share < 1f / 512f) continue
                val luma = lumaOf(rgb)
                for (part in 0 until 6) line[part] = small.between(filter[part], sx, sy)
                for (c in 0..2) rgb[c] = mix(rgb[c], line[c] * luma + line[c + 3], share)
                pixels[y * width + x] = EffectPixels.pack(color, rgb[0], rgb[1], rgb[2])
            }
        }
    }

    /** The colors a face's skin has, from the skin itself, and where on the face skin can be. */
    private class Skin(val places: FloatArray, private val luma: Float, private val red: Float, private val blue: Float, private val lumaSpread: Float, private val spread: Float) {
        /** 1 for a color like the skin's, 0 for hair, glasses and what hangs in front of the face. */
        fun likeness(rgb: FloatArray): Float {
            val light = lumaOf(rgb)
            // Redder is mostly a spot, which is what has to go; the lips are left out by their line.
            val redder = (rgb[0] - light - red).let { if (it > 0f) it * SPOT else it }
            val far = sqrt(redder * redder + (rgb[2] - light - blue).let { if (redder > 0f) it * it * SPOT * SPOT else it * it }) / spread
            return smoothstep(3.2f, 1.8f, far) * smoothstep(3.4f, 2f, (luma - light) / lumaSpread)
        }
    }

    // The face at about SMALL_WIDTH_PX across: a guided filter's lines are as good from a small picture, and the time doesn't grow with the photo.
    private class SmallFace(private val area: Area, val step: Int, pixels: IntArray, pictureWidth: Int) {
        val width = (area.width + step - 1) / step
        val height = (area.height + step - 1) / step
        private val rgb = Array(3) { FloatArray(width * height) }

        init {
            for (y in 0 until height) for (x in 0 until width) {
                var red = 0
                var green = 0
                var blue = 0
                var count = 0
                for (fromY in area.top + y * step until min(area.top + (y + 1) * step, area.bottom)) for (fromX in area.left + x * step until min(area.left + (x + 1) * step, area.right)) {
                    val color = pixels[fromY * pictureWidth + fromX]
                    red += (color shr 16) and 0xFF
                    green += (color shr 8) and 0xFF
                    blue += color and 0xFF
                    count++
                }
                val at = y * width + x
                rgb[0][at] = red / (255f * count)
                rgb[1][at] = green / (255f * count)
                rgb[2][at] = blue / (255f * count)
            }
        }

        fun skinOf(on: FaceLines): Skin {
            val face = on.halfWidth
            val places = FloatArray(width * height)
            for (y in 0 until height) for (x in 0 until width) {
                val px = area.left + (x + 0.5f) * step
                val py = area.top + (y + 0.5f) * step
                var share = shareInside(on.outline, px, py, face * SKIN_EDGE)
                if (share == 0f) continue
                for (eye in on.eyeLines) share *= 1f - shareInside(eye, px, py, face * AROUND_EYE, grow = face * AROUND_EYE)
                for (brow in on.browLines) share *= 1f - shareInside(brow, px, py, face * AROUND_BROW, grow = face * AROUND_BROW)
                places[y * width + x] = share * (1f - shareInside(on.lipLine, px, py, face * AROUND_LIPS, grow = face * AROUND_LIPS))
            }
            // Twice: the second time without what the first time showed to be far from most of the skin.
            var skin = colorsOf(places) { 1f }
            repeat(2) { skin = colorsOf(places, skin::likeness) }
            return skin
        }

        private fun colorsOf(places: FloatArray, likeness: (FloatArray) -> Float): Skin {
            val color = FloatArray(3)
            var weight = 1e-3f
            val sums = FloatArray(6)
            for (at in places.indices) {
                if (places[at] <= 0.5f) continue
                for (c in 0..2) color[c] = rgb[c][at]
                val share = places[at] * likeness(color)
                val luma = lumaOf(color)
                val red = color[0] - luma
                val blue = color[2] - luma
                weight += share
                sums[0] += luma * share
                sums[1] += red * share
                sums[2] += blue * share
                sums[3] += luma * luma * share
                sums[4] += red * red * share
                sums[5] += blue * blue * share
            }
            fun spread(sum: Int, square: Int) = max(0f, sums[square] / weight - (sums[sum] / weight).let { it * it })
            return Skin(places, sums[0] / weight, sums[1] / weight, sums[2] / weight, max(LEAST_LUMA_SPREAD, sqrt(spread(0, 3))), max(LEAST_SPREAD, sqrt(spread(1, 4) + spread(2, 5))))
        }

        /**
         * The guided filter (He, Sun and Tang) with the picture's own light as its guide: each color is a line over the light around a place, slope and
         * start. Gives the three slopes, then the three starts.
         */
        fun guidedFilter(radius: Int): Array<FloatArray> {
            val size = width * height
            val luma = FloatArray(size) { LUMA_R * rgb[0][it] + LUMA_G * rgb[1][it] + LUMA_B * rgb[2][it] }
            fun mean(of: (Int) -> Float) = boxMean(FloatArray(size, of), radius)
            val lumaMean = mean { luma[it] }
            val square = mean { luma[it] * luma[it] }
            val lines = Array(6) { FloatArray(0) }
            for (c in 0..2) {
                val color = rgb[c]
                val colorMean = mean { color[it] }
                val both = mean { luma[it] * color[it] }
                val slope = FloatArray(size) { (both[it] - lumaMean[it] * colorMean[it]) / (max(0f, square[it] - lumaMean[it] * lumaMean[it]) + EVEN_OUT) }
                lines[c] = boxMean(slope, radius)
                lines[c + 3] = mean { colorMean[it] - slope[it] * lumaMean[it] }
            }
            return lines
        }

        // The mean of the values up to [radius] away on both sides, rows then columns; a window at the edge has only what is there.
        private fun boxMean(values: FloatArray, radius: Int): FloatArray {
            fun along(from: FloatArray, count: Int, length: Int, start: (Int) -> Int, step: Int): FloatArray {
                val out = FloatArray(from.size)
                for (line in 0 until count) {
                    val first = start(line)
                    var sum = 0f
                    for (at in 0 until min(radius, length)) sum += from[first + at * step]
                    for (at in 0 until length) {
                        if (at + radius < length) sum += from[first + (at + radius) * step]
                        if (at - radius > 0) sum -= from[first + (at - radius - 1) * step]
                        out[first + at * step] = sum / (min(at + radius, length - 1) - max(at - radius, 0) + 1)
                    }
                }
                return out
            }
            return along(along(values, height, width, { it * width }, 1), width, height, { it }, width)
        }

        fun between(values: FloatArray, x: Float, y: Float): Float {
            val fx = x.coerceIn(0f, width - 1f)
            val fy = y.coerceIn(0f, height - 1f)
            val x0 = fx.toInt()
            val y0 = fy.toInt()
            val x1 = min(x0 + 1, width - 1)
            val below = min(y0 + 1, height - 1) * width
            val above = y0 * width
            return mix(mix(values[above + x0], values[above + x1], fx - x0), mix(values[below + x0], values[below + x1], fx - x0), fy - y0)
        }
    }

    /** A rectangle of the picture, in its pixels. */
    private class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top

        companion object {
            /** The part of the picture [line] and [room] pixels around it are in; null when they are outside it. */
            fun around(line: FloatArray, room: Float, width: Int, height: Int): Area? {
                var least = Float.MAX_VALUE
                var most = -Float.MAX_VALUE
                var top = Float.MAX_VALUE
                var bottom = -Float.MAX_VALUE
                for (at in line.indices step 2) {
                    least = min(least, line[at])
                    most = max(most, line[at])
                    top = min(top, line[at + 1])
                    bottom = max(bottom, line[at + 1])
                }
                val area = Area((least - room).toInt().coerceIn(0, width), (top - room).toInt().coerceIn(0, height), ceil(most + room).toInt().coerceIn(0, width), ceil(bottom + room).toInt().coerceIn(0, height))
                return area.takeIf { it.width > 0 && it.height > 0 }
            }
        }
    }

    // How much of the point (x, y) is inside the closed [line], made [grow] pixels bigger: from 1 to 0 over [edge] pixels to each side of it.
    private fun shareInside(line: FloatArray, x: Float, y: Float, edge: Float, grow: Float = 0f): Float {
        var isInside = false
        var nearest = Float.MAX_VALUE
        var fromX = line[line.size - 2]
        var fromY = line[line.size - 1]
        for (at in line.indices step 2) {
            val toX = line[at]
            val toY = line[at + 1]
            if ((toY > y) != (fromY > y) && x < (fromX - toX) * (y - toY) / (fromY - toY) + toX) isInside = !isInside
            val dx = toX - fromX
            val dy = toY - fromY
            val along = (((x - fromX) * dx + (y - fromY) * dy) / max(dx * dx + dy * dy, 1e-6f)).coerceIn(0f, 1f)
            val offX = x - fromX - along * dx
            val offY = y - fromY - along * dy
            nearest = min(nearest, offX * offX + offY * offY)
            fromX = toX
            fromY = toY
        }
        val depth = grow + if (isInside) sqrt(nearest) else -sqrt(nearest)
        return smoothstep(-edge, edge, depth)
    }

    private fun read(color: Int, rgb: FloatArray) {
        rgb[0] = EffectPixels.red(color)
        rgb[1] = EffectPixels.green(color)
        rgb[2] = EffectPixels.blue(color)
    }

    private fun lumaOf(rgb: FloatArray): Float = LUMA_R * rgb[0] + LUMA_G * rgb[1] + LUMA_B * rgb[2]

    private const val SMALL_WIDTH_PX = 360f

    /** Of the face's width: how far skin is evened out. */
    private const val RADIUS = 0.05f

    /** Light that differs by less than about the root of this is evened out. */
    private const val EVEN_OUT = 0.015f

    /** Even at the end of the slider some of the skin's own grain stays. */
    private const val MOST_SMOOTH = 0.9f
    private const val LEAST_LUMA_SPREAD = 0.08f
    private const val LEAST_SPREAD = 0.035f

    /** How much a redder color counts as another color. */
    private const val SPOT = 0.35f

    // Shares of half the face's width.
    private const val SKIN_EDGE = 0.1f
    private const val EYE_EDGE = 0.02f
    private const val MOUTH_EDGE = 0.02f
    private const val AROUND_EYE = 0.05f
    private const val AROUND_BROW = 0.05f
    private const val AROUND_LIPS = 0.03f
}
