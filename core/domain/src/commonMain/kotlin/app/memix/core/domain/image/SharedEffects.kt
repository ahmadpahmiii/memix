package app.memix.core.domain.image

import app.memix.core.domain.image.EffectPixels.bilinear
import app.memix.core.domain.image.EffectPixels.forRows
import app.memix.core.domain.image.EffectPixels.mix
import app.memix.core.domain.image.EffectPixels.pack
import app.memix.core.domain.image.EffectPixels.smoothstep
import app.memix.core.model.project.EffectSpot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The effects of L-47 that need a drawing of their own (spec docs/ux/specs/L-47-more-looks.md). Each is one pass, written once for both phones in
 * `engine/video/kernels/shared_effect_<name>.cikernel`: iOS gives that text to Core Image, Android compiles the same text as a GL shader. All of them take the
 * frame's size and the eight numbers [numbers] fills, `a` and `b` in the text. [apply] is the CPU twin, line by line, for the sheet's tiles and the reference renders.
 * Sizes are shares of the shorter side; at strength 0 the picture is untouched.
 */
object SharedEffects {
    /** `a.xyzw`, then `b.xyzw`. */
    const val NUMBERS = 8

    // Which text draws an effect; two ids can share one with other numbers.
    private val DRAWN_BY = mapOf(
        "swirl" to "swirl", "bulge" to "bulge", "pinch" to "bulge", "ripple" to "ripple", "kaleidoscope" to "kaleidoscope", "four_up" to "grid", "nine_up" to "grid",
        "cinema_bars" to "cinema_bars", "thermal" to "thermal", "night_vision" to "night_vision", "comic" to "comic", "sketch" to "edges", "neon_edges" to "edges",
        "speed_lines" to "speed_lines", "double_vision" to "double_vision",
    )

    private const val SWIRL_TURN = 4.2f
    private const val BULGE = 0.68f
    private const val PINCH = 1.7f

    /** How far Swirl, Bulge and Pinch reach without a picked spot, and with one: a share of the shorter side, and of the square's side. */
    private const val WARP_RADIUS = 0.5f
    private const val WARP_SPOT_RADIUS = 0.75f
    private const val RIPPLE_HEIGHT = 0.02f
    private const val RIPPLE_LENGTH = 0.17f
    private const val RIPPLE_HZ = 1.2f
    private const val KALEIDOSCOPE_TURN = 0.35f
    private const val KALEIDOSCOPE_REACH = 0.85f
    private const val CINEMA_BAR = 0.12f
    private const val NIGHT_ROW = 0.0035f
    private const val COMIC_DOT = 0.016f
    private const val COMIC_DOT_MIN_PX = 5f
    private const val EDGE_APART = 0.0018f
    private const val LINES = 96f
    private const val LINE_SETS_PER_SECOND = 8f
    private const val LINE_SETS = 16f
    private const val LINES_STRENGTH = 0.92f
    private const val LINES_CLEAR = 0.42f
    private const val LINES_SPOT_CLEAR = 0.85f
    private const val DOUBLE_APART = 0.035f
    private const val DOUBLE_HZ = 0.45f
    private const val TAU = (2.0 * PI).toFloat()

    /** The name of the text that draws [effectId] (`shared_effect_<name>`), or null for an effect that isn't one of these. */
    fun drawnBy(effectId: String): String? = DRAWN_BY[effectId]

    /**
     * Fills [out] ([NUMBERS] floats) with what the text of [effectId] needs at [strength], [tau] seconds into the item, on a [width] x [height] frame, with the item's
     * picked [spot]; false for an effect that isn't one of these.
     */
    fun numbers(effectId: String, strength: Float, tau: Float, width: Int, height: Int, spot: EffectSpot?, out: FloatArray): Boolean {
        if (effectId !in DRAWN_BY) return false
        out.fill(0f)
        val short = min(width, height).toFloat()
        val halfDiagonal = 0.5f * sqrt(width.toFloat() * width + height.toFloat() * height)
        when (effectId) {
            "swirl", "bulge", "pinch", "ripple", "speed_lines" -> {
                out[0] = (spot?.centerX ?: 0.5f) * width
                out[1] = (spot?.centerY ?: 0.5f) * height
                out[2] = (if (spot == null) WARP_RADIUS else spot.size * WARP_SPOT_RADIUS) * short
            }
        }
        when (effectId) {
            "swirl" -> out[3] = SWIRL_TURN * strength
            "bulge" -> out[3] = BULGE * strength
            "pinch" -> out[3] = -PINCH * strength
            "ripple" -> {
                out[2] = RIPPLE_HEIGHT * short * strength
                out[3] = RIPPLE_LENGTH * short
                out[4] = TAU * wrapped(RIPPLE_HZ * tau)
            }
            "speed_lines" -> {
                out[2] = short * (if (spot == null) LINES_CLEAR else spot.size * LINES_SPOT_CLEAR)
                out[3] = LINES_STRENGTH * strength
                out[4] = floor(tau * LINE_SETS_PER_SECOND) % LINE_SETS
                out[5] = LINES
                out[6] = halfDiagonal
            }
            "kaleidoscope" -> {
                out[0] = TAU * wrapped(KALEIDOSCOPE_TURN * tau / TAU)
                out[1] = if (height >= width) -TAU / 4f else 0f
                out[2] = KALEIDOSCOPE_REACH
                out[3] = strength
            }
            "four_up" -> out[0] = 1f + strength
            "nine_up" -> out[0] = 1f + 2f * strength
            "cinema_bars" -> out[0] = CINEMA_BAR * height * strength
            "thermal" -> out[0] = strength
            "night_vision" -> {
                out[0] = strength
                out[1] = max(NIGHT_ROW * short, 1f)
            }
            "comic" -> {
                out[0] = strength
                out[1] = max(COMIC_DOT * short, COMIC_DOT_MIN_PX)
            }
            "sketch", "neon_edges" -> {
                out[0] = strength
                out[1] = max(EDGE_APART * short, 1f)
                out[2] = if (effectId == "neon_edges") 1f else 0f
            }
            "double_vision" -> {
                val swing = TAU * wrapped(DOUBLE_HZ * tau)
                out[0] = DOUBLE_APART * short * strength * (0.75f + 0.25f * sin(swing))
                out[1] = DOUBLE_APART * short * strength * 0.4f * cos(swing)
            }
        }
        return true
    }

    private fun wrapped(turns: Float): Float = turns - floor(turns)

    /** Draws [effectId] with the numbers [n] on [pixels] ([width] x [height] ARGB), in place. */
    internal suspend fun apply(effectId: String, n: FloatArray, pixels: IntArray, width: Int, height: Int) {
        val source = pixels.copyOf()
        val text = DRAWN_BY[effectId]
        forRows(height) { rows ->
            val look = Look(source, width, height, n)
            for (y in rows) for (x in 0 until width) {
                look.draw(text, x + 0.5f, y + 0.5f)
                val i = y * width + x
                pixels[i] = pack(source[i], look.r, look.g, look.b)
            }
        }
    }

    // One frame being read: `pick` leaves the picture's color in rgb, and draw leaves the pixel's in r, g, b.
    private class Look(private val source: IntArray, private val width: Int, private val height: Int, private val n: FloatArray) {
        private val rgb = FloatArray(3)
        var r = 0f
            private set
        var g = 0f
            private set
        var b = 0f
            private set

        fun draw(text: String?, x: Float, y: Float) = when (text) {
            "swirl" -> swirl(x, y)
            "bulge" -> bulge(x, y)
            "ripple" -> ripple(x, y)
            "kaleidoscope" -> kaleidoscope(x, y)
            "grid" -> grid(x, y)
            "cinema_bars" -> cinemaBars(x, y)
            "thermal" -> thermal(x, y)
            "night_vision" -> nightVision(x, y)
            "comic" -> comic(x, y)
            "edges" -> edges(x, y)
            "speed_lines" -> speedLines(x, y)
            "double_vision" -> doubleVision(x, y)
            else -> show(x, y)
        }

        private fun pick(x: Float, y: Float) = bilinear(source, width, height, x, y, rgb)

        private fun show(x: Float, y: Float) {
            pick(x, y)
            set(rgb[0], rgb[1], rgb[2])
        }

        private fun set(red: Float, green: Float, blue: Float) {
            r = red
            g = green
            b = blue
        }

        private fun lumaAt(x: Float, y: Float): Float {
            pick(x, y)
            return LUMA_R * rgb[0] + LUMA_G * rgb[1] + LUMA_B * rgb[2]
        }

        private fun swirl(x: Float, y: Float) {
            val dx = x - n[0]
            val dy = y - n[1]
            val t = (1f - sqrt(dx * dx + dy * dy) / n[2]).coerceIn(0f, 1f)
            val turn = n[3] * t * t
            show(n[0] + dx * cos(turn) + dy * sin(turn), n[1] + dy * cos(turn) - dx * sin(turn))
        }

        private fun bulge(x: Float, y: Float) {
            val dx = x - n[0]
            val dy = y - n[1]
            val t = (1f - sqrt(dx * dx + dy * dy) / n[2]).coerceIn(0f, 1f)
            val nearer = 1f - n[3] * t * t
            show(n[0] + dx * nearer, n[1] + dy * nearer)
        }

        private fun ripple(x: Float, y: Float) {
            val dx = x - n[0]
            val dy = y - n[1]
            val distance = max(sqrt(dx * dx + dy * dy), 1f)
            val wave = n[2] * smoothstep(0f, n[3], distance) * sin(TAU * distance / n[3] - n[4])
            show(x + dx / distance * wave, y + dy / distance * wave)
        }

        private fun kaleidoscope(x: Float, y: Float) {
            val middleX = width * 0.5f + OFF_MIDDLE
            val middleY = height * 0.5f + OFF_MIDDLE
            val dx = x - middleX
            val dy = y - middleY
            val distance = sqrt(dx * dx + dy * dy) * n[2]
            val angle = atan2(dy, dx) + n[0]
            val wedge = TAU / 6f
            val folded = abs(angle - 2f * wedge * floor(angle / (2f * wedge)) - wedge) - 0.5f * wedge + n[1]
            show(middleX + distance * cos(folded), middleY + distance * sin(folded))
            val red = r
            val green = g
            val blue = b
            pick(x, y)
            set(mix(rgb[0], red, n[3]), mix(rgb[1], green, n[3]), mix(rgb[2], blue, n[3]))
        }

        private fun grid(x: Float, y: Float) {
            var red = 0f
            var green = 0f
            var blue = 0f
            for (j in 0..1) for (i in 0..1) {
                pick(wrapped((x - 0.25f + 0.5f * i) / width * n[0]) * width, wrapped((y - 0.25f + 0.5f * j) / height * n[0]) * height)
                red += rgb[0]
                green += rgb[1]
                blue += rgb[2]
            }
            set(red / 4f, green / 4f, blue / 4f)
        }

        private fun cinemaBars(x: Float, y: Float) {
            val open = (y - n[0] + 0.5f).coerceIn(0f, 1f) * (height - n[0] - y + 0.5f).coerceIn(0f, 1f)
            pick(x, y)
            set(rgb[0] * open, rgb[1] * open, rgb[2] * open)
        }

        private fun thermal(x: Float, y: Float) {
            val t = lumaAt(x, y).coerceIn(0f, 1f) * (HEAT.size / 3 - 1)
            val step = min(t.toInt(), HEAT.size / 3 - 2)
            val share = t - step
            fun heat(c: Int) = mix(rgb[c], mix(HEAT[step * 3 + c], HEAT[step * 3 + 3 + c], share), n[0])
            set(heat(0), heat(1), heat(2))
        }

        private fun nightVision(x: Float, y: Float) {
            val light = lumaAt(x, y).coerceIn(0f, 1f).pow(0.7f)
            val row = 1f - 0.22f * (if (wrapped(y / n[1] * 0.5f) >= 0.5f) 1f else 0f)
            val dx = x - width * 0.5f
            val dy = y - height * 0.5f
            val halfDiagonal = 0.5f * sqrt(width.toFloat() * width + height.toFloat() * height)
            val shown = row * (1f - 0.85f * smoothstep(0.55f, 1.05f, sqrt(dx * dx + dy * dy) / halfDiagonal))
            val burnt = light * light * light
            set(
                mix(rgb[0], (0.12f * light + 0.5f * burnt) * shown, n[0]),
                mix(rgb[1], (light + 0.2f * burnt) * shown, n[0]),
                mix(rgb[2], (0.3f * light + 0.4f * burnt) * shown, n[0]),
            )
        }

        private fun comic(x: Float, y: Float) {
            val turnedX = (x + y) * HALF_ROOT / n[1]
            val turnedY = (y - x) * HALF_ROOT / n[1]
            val cellX = floor(turnedX) + 0.5f
            val cellY = floor(turnedY) + 0.5f
            val light = lumaAt((cellX - cellY) * HALF_ROOT * n[1], (cellX + cellY) * HALF_ROOT * n[1]).coerceIn(0f, 1f)
            val reach = 0.62f * sqrt(1f - light)
            val soft = 0.7f / n[1]
            val away = sqrt((turnedX - cellX) * (turnedX - cellX) + (turnedY - cellY) * (turnedY - cellY))
            val ink = 1f - smoothstep(reach - soft, reach + soft, away)
            pick(x, y)
            fun printed(c: Float): Float {
                val even = (floor(c * 4f + 0.5f) / 4f * 1.12f + 0.04f).coerceIn(0f, 1f)
                return mix(c, mix(even, even * 0.32f, ink), n[0])
            }
            set(printed(rgb[0]), printed(rgb[1]), printed(rgb[2]))
        }

        private fun edges(x: Float, y: Float) {
            val apart = n[1]
            val nw = lumaAt(x - apart, y - apart)
            val north = lumaAt(x, y - apart)
            val ne = lumaAt(x + apart, y - apart)
            val west = lumaAt(x - apart, y)
            val east = lumaAt(x + apart, y)
            val sw = lumaAt(x - apart, y + apart)
            val south = lumaAt(x, y + apart)
            val se = lumaAt(x + apart, y + apart)
            val across = ne + 2f * east + se - nw - 2f * west - sw
            val down = sw + 2f * south + se - nw - 2f * north - ne
            val line = (sqrt(across * across + down * down) * 1.6f - 0.12f).coerceIn(0f, 1f)
            val light = lumaAt(x, y)
            val shade = (1f - 0.9f * line) * (0.72f + 0.28f * smoothstep(0.05f, 0.6f, light))
            val most = max(max(rgb[0], rgb[1]), max(rgb[2], 0.08f))
            fun drawn(c: Float, paper: Float) = mix(c, mix(paper * shade, c * 0.14f + c / most * line * 1.15f, n[2]), n[0]).coerceIn(0f, 1f)
            set(drawn(rgb[0], 0.96f), drawn(rgb[1], 0.95f), drawn(rgb[2], 0.92f))
        }

        private fun speedLines(x: Float, y: Float) {
            val dx = x - n[0] + OFF_MIDDLE
            val dy = y - n[1] + OFF_MIDDLE
            val distance = sqrt(dx * dx + dy * dy)
            val turn = (atan2(dy, dx) / TAU + 0.5f) * n[5]
            val k = floor(turn)
            val wide = wrapped(k * 0.6180340f + n[4] * 0.7548777f)
            val far = wrapped(k * 0.7320508f + n[4] * 0.3819660f)
            val ends = n[2] * (0.85f + 0.9f * far)
            pick(x, y)
            if (wide < 0.35f || distance < ends) return set(rgb[0], rgb[1], rgb[2])
            val thick = 0.42f * wide * smoothstep(ends, ends + 0.7f * n[6], distance)
            val soft = 0.11936621f * n[5] / max(distance, 1f)
            val line = (1f - smoothstep(thick - soft, thick + soft, abs(turn - k - 0.5f))) * n[3]
            set(mix(rgb[0], 1f, line), mix(rgb[1], 1f, line), mix(rgb[2], 1f, line))
        }

        private fun doubleVision(x: Float, y: Float) {
            show(x + n[0], y + n[1])
            pick(x - n[0], y - n[1])
            set(0.5f * (r + rgb[0]), 0.5f * (g + rgb[1]), 0.5f * (b + rgb[2]))
        }
    }

    private const val LUMA_R = 0.2126f
    private const val LUMA_G = 0.7152f
    private const val LUMA_B = 0.0722f
    private const val HALF_ROOT = 0.70710678f

    // A hundredth of a pixel off the middle: an angle has no value exactly there.
    private const val OFF_MIDDLE = 0.01f

    // Heat camera: dark blue, purple, red, orange, pale yellow.
    private val HEAT = floatArrayOf(0.03f, 0.02f, 0.25f, 0.45f, 0.02f, 0.6f, 0.92f, 0.12f, 0.25f, 1f, 0.62f, 0.05f, 1f, 1f, 0.8f)
}
