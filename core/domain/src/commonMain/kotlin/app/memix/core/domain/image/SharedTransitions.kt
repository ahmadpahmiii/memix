package app.memix.core.domain.image

import app.memix.core.domain.image.EffectPixels.mix
import app.memix.core.domain.image.EffectPixels.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The 12 transitions of L-47 (spec docs/ux/specs/L-47-more-looks.md), written once for both phones in `engine/video/kernels/shared_transition_<id>.cikernel`. Each text has
 * the same three parts, and this is their CPU twin, line by line ([TransitionMath] draws with it): [placeAt], where a layer's own picture is read; [lightAt], how much white is
 * laid over it where there is a picture; [weightAt], how much of the incoming picture shows. `q` is the eased progress. Pixels, rows from the top.
 */
internal object SharedTransitions {
    /** The ones that smear their picture: read at [SMEAR_TAPS] places along the way and averaged. */
    private val SMEARED = setOf("whip_left", "whip_up", "crash_zoom")
    const val SMEAR_TAPS = 16

    private const val TAU = (2.0 * PI).toFloat()
    private const val HALF_ROOT = 0.70710678f

    fun tapsOf(id: String): Int = if (id in SMEARED) SMEAR_TAPS else 1

    /** Leaves in [out] where the picture ([incoming] or outgoing) of transition [id] is read for the pixel ([x], [y]); [k] (-1 to 1) is the place along a smear. */
    fun placeAt(id: String, x: Float, y: Float, width: Int, height: Int, p: Float, q: Float, incoming: Boolean, k: Float, out: FloatArray) {
        out[0] = x
        out[1] = y
        val centerX = width * 0.5f
        val centerY = height * 0.5f
        val gone = min(2f * p, 1f)
        val left = max(2f - 2f * p, 0f)
        when (id) {
            "whip_left", "whip_up" -> {
                val way = 1.2f * (if (incoming) -left * left * left else gone * gone * gone) + 0.12f * k * (if (incoming) left * left else gone * gone)
                if (id == "whip_left") out[0] += width * way else out[1] += height * way
                mirror(width, height, out)
            }
            "crash_zoom" -> {
                val scale = if (incoming) 1f - 0.4f * left * left * left else 1f + 2.2f * gone * gone * gone
                val smear = 1f + 0.12f * k * (if (incoming) left * left else gone * gone)
                out[0] = centerX + (x - centerX) * smear / scale
                out[1] = centerY + (y - centerY) * smear / scale
                mirror(width, height, out)
            }
            "split" -> if (!incoming) out[0] -= (if (x >= centerX) 1f else -1f) * centerX * q
            "newspaper" -> if (incoming) {
                val turn = 2f * TAU * (1f - q)
                val grown = max(q, 0.001f)
                out[0] = centerX + ((x - centerX) * cos(turn) + (y - centerY) * sin(turn)) / grown
                out[1] = centerY + ((y - centerY) * cos(turn) - (x - centerX) * sin(turn)) / grown
            }
            "shake_cut" -> {
                val hard = 1f - abs(2f * p - 1f)
                val reach = 0.075f * min(width, height) * hard
                out[0] = centerX + (x - centerX) / (1f + 0.18f * hard) + reach * sin(6f * TAU * p)
                out[1] = centerY + (y - centerY) / (1f + 0.18f * hard) + reach * cos(8f * TAU * p)
            }
            "tv_off" -> {
                val shut = 1f - abs(2f * p - 1f)
                out[0] = centerX + (x - centerX) / mix(1f, 0.01f, smoothstep(0.7f, 1f, shut))
                out[1] = centerY + (y - centerY) / mix(1f, 0.006f, smoothstep(0f, 0.7f, shut))
            }
        }
    }

    fun lightAt(id: String, p: Float): Float = if (id == "tv_off") smoothstep(0.35f, 0.75f, 1f - abs(2f * p - 1f)) else 0f

    /** How much of the incoming picture shows at ([x], [y]); null for a transition that isn't one of these. */
    fun weightAt(id: String, x: Float, y: Float, width: Int, height: Int, p: Float, q: Float): Float? {
        val short = min(width, height).toFloat()
        val dx = x - width * 0.5f
        val dy = y - height * 0.5f
        return when (id) {
            "whip_left", "whip_up", "crash_zoom", "shake_cut", "tv_off" -> if (p >= 0.5f) 1f else 0f
            "split" -> if (abs(x / width - 0.5f) <= 0.5f * q) 1f else 0f
            "diagonal" -> {
                val edge = q * 1.06f - 0.03f
                1f - smoothstep(edge - 0.03f, edge + 0.03f, 0.5f * (x / width + y / height))
            }
            "heart" -> {
                val grown = max(1.4f * diagonal(width, height) * q, 0.01f)
                val hx = abs(dx / grown)
                val hy = 0.55f - dy / grown
                val tip = (hx + abs(hy - 0.5f) - 0.5f) * HALF_ROOT
                val round = sqrt((hx - 0.25f) * (hx - 0.25f) + (hy - 0.75f) * (hy - 0.75f)) - 0.35355339f
                inShape(min(tip, round) * grown, short, q)
            }
            "star" -> {
                val grown = max(1.5f * diagonal(width, height) * q, 0.01f)
                val sx = (dx + 0.01f) / grown
                val sy = (dy + 0.01f) / grown
                val fifth = TAU / 5f
                val around = atan2(sx, -sy) + fifth * q + fifth / 2f
                val folded = abs(around - fifth * floor(around / fifth) - fifth / 2f)
                val distance = sqrt(sx * sx + sy * sy)
                inShape(((distance * cos(folded) - 1f) * 0.35023f + distance * sin(folded) * 0.93666f) * grown, short, q)
            }
            "checker" -> {
                val cell = max(width, height) / 10f
                val column = floor(x / cell)
                val sum = column + floor(y / cell)
                val second = sum - 2f * floor(sum / 2f)
                if (x / cell - column <= (2f * q - second).coerceIn(0f, 1f)) 1f else 0f
            }
            "dots" -> {
                val cell = 0.12f * short
                val open = (2f * q - x / width).coerceIn(0f, 1f)
                val reach = 0.83f * open - 0.04f
                val fx = x / cell - floor(x / cell) - 0.5f
                val fy = y / cell - floor(y / cell) - 0.5f
                1f - smoothstep(reach - 0.04f, reach + 0.04f, sqrt(fx * fx + fy * fy))
            }
            "newspaper" -> {
                val at = FloatArray(2)
                placeAt(id, x, y, width, height, p, q, true, 0f, at)
                if (at[0] >= 0f && at[1] >= 0f && at[0] <= width && at[1] <= height) 1f else 0f
            }
            else -> null
        }
    }

    // A shape's edge, soft for a few pixels, and still nothing at all when the shape hasn't started.
    private fun inShape(away: Float, short: Float, q: Float): Float {
        val soft = 0.006f * short * (6f * q).coerceIn(0.02f, 1f)
        return 1f - smoothstep(-soft, soft, away)
    }

    private fun diagonal(width: Int, height: Int): Float = sqrt(width.toFloat() * width + height.toFloat() * height)

    private fun mirror(width: Int, height: Int, at: FloatArray) {
        at[0] = width * (1f - abs(folded(at[0] / width) - 1f))
        at[1] = height * (1f - abs(folded(at[1] / height) - 1f))
    }

    private fun folded(share: Float): Float = share - 2f * floor(share / 2f)
}
