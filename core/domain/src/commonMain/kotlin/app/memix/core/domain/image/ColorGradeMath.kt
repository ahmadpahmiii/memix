package app.memix.core.domain.image

import app.memix.core.model.project.BandShift
import app.memix.core.model.project.ColorBand
import app.memix.core.model.project.ColorGrade
import app.memix.core.model.project.CurveChannel
import app.memix.core.model.project.ToneCurves
import app.memix.core.model.project.WheelShift
import app.memix.core.model.project.smoothCurve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * What a [ColorGrade] does, as one [Lut] (L-19 to L-21): the photo path samples it, the video engines load it into the lookup they already
 * have for filters, so a grade looks the same everywhere and costs one lookup. It runs after warmth and before the filter. Fixed order:
 * tone (whites, blacks, highlights, shadows), tint, vibrance, color mix, curves, wheels, fade.
 */
object ColorGradeMath {
    /** The table of [grade], or null when it changes nothing. About 36,000 colors: call it when the grade changes, not per frame. */
    fun tableOf(grade: ColorGrade): Lut? {
        if (grade == ColorGrade()) return null
        val steps = Steps(grade)
        val last = (Lut.SIZE - 1).toFloat()
        val bytes = ByteArray(Lut.SIZE * Lut.SIZE * Lut.SIZE * 3)
        val rgb = FloatArray(3)
        var at = 0
        for (b in 0 until Lut.SIZE) for (g in 0 until Lut.SIZE) for (r in 0 until Lut.SIZE) {
            rgb[0] = r / last
            rgb[1] = g / last
            rgb[2] = b / last
            steps.apply(rgb)
            for (c in 0..2) bytes[at++] = (rgb[c] * BYTE_MAX + 0.5f).toInt().toByte()
        }
        return Lut(bytes)
    }

    private class Steps(private val grade: ColorGrade) {
        private val tone = toneCurve(grade)
        private val shifts = grade.mix.takeIf { it.size == ColorBand.entries.size }
        private val curves = if (grade.curves == ToneCurves()) null else {
            val all = smoothCurve(grade.curves.of(CurveChannel.ALL), STEPS)
            listOf(CurveChannel.RED, CurveChannel.GREEN, CurveChannel.BLUE).map { channel ->
                val own = smoothCurve(grade.curves.of(channel), STEPS)
                FloatArray(STEPS) { read(own, all[it]) }
            }
        }
        private val wheels = with(grade.wheels) { listOf(shadows, midtones, highlights) }.takeUnless { zones -> zones.all { it == WheelShift() } }?.map(::offsetOf)

        fun apply(rgb: FloatArray) {
            if (tone != null) lumaOf(rgb).let { y -> add(rgb, read(tone, y) - y) }
            if (grade.tint != 0f) {
                rgb[0] = clamp(rgb[0] * (1f + TINT_OTHERS * grade.tint))
                rgb[1] = clamp(rgb[1] * (1f - TINT_GREEN * grade.tint))
                rgb[2] = clamp(rgb[2] * (1f + TINT_OTHERS * grade.tint))
            }
            if (grade.vibrance != 0f) {
                // The duller the color, the more it moves, so colors that are strong already don't burn out.
                val dullness = 1f - (max(rgb[0], max(rgb[1], rgb[2])) - min(rgb[0], min(rgb[1], rgb[2])))
                val luma = lumaOf(rgb)
                for (c in 0..2) rgb[c] = clamp(luma + (rgb[c] - luma) * (1f + VIBRANCE * grade.vibrance * dullness))
            }
            if (shifts != null) mix(rgb, shifts)
            if (curves != null) for (c in 0..2) rgb[c] = read(curves[c], rgb[c])
            if (wheels != null) {
                val y = lumaOf(rgb)
                val inShadows = (1f - y) * (1f - y)
                val inHighlights = y * y
                for (c in 0..2) rgb[c] = clamp(rgb[c] + wheels[0][c] * inShadows + wheels[1][c] * (1f - inShadows - inHighlights) + wheels[2][c] * inHighlights)
            }
            if (grade.fade > 0f) for (c in 0..2) rgb[c] += (FADE_BLACK + rgb[c] * FADE_RANGE - rgb[c]) * grade.fade
        }
    }

    // Brightness in to brightness out, null when the four tone tools are at 0. Never falls as the input rises, so no slider mix turns bright parts darker than darker ones.
    private fun toneCurve(grade: ColorGrade): FloatArray? {
        if (grade.highlights == 0f && grade.shadows == 0f && grade.whites == 0f && grade.blacks == 0f) return null
        var highest = 0f
        return FloatArray(STEPS) { i ->
            val y = i / (STEPS - 1f)
            val moved = y + TONE_BUMP * (grade.shadows * bump(y / BUMP_WIDTH) + grade.highlights * bump((1f - y) / BUMP_WIDTH)) +
                TONE_END * (grade.whites * ease((y - END_FROM) / (1f - END_FROM)) + grade.blacks * ease((1f - y - END_FROM) / (1f - END_FROM)))
            highest = max(highest, clamp(moved))
            highest
        }
    }

    // 0 at both ends of 0 to 1 and 1 in the middle, smooth.
    private fun bump(t: Float): Float = if (t <= 0f || t >= 1f) 0f else sin(PI.toFloat() * t).let { it * it }

    private fun ease(t: Float): Float = clamp(t).let { it * it * (3f - 2f * it) }

    private fun mix(rgb: FloatArray, shifts: List<BandShift>) {
        val high = max(rgb[0], max(rgb[1], rgb[2]))
        val low = min(rgb[0], min(rgb[1], rgb[2]))
        val chroma = high - low
        if (chroma < GRAY) return
        val hue = 60f * when (high) {
            rgb[0] -> ((rgb[1] - rgb[2]) / chroma).let { if (it < 0f) it + 6f else it }
            rgb[1] -> (rgb[2] - rgb[0]) / chroma + 2f
            else -> (rgb[0] - rgb[1]) / chroma + 4f
        }
        // Between two bands a color takes a share of each.
        val bands = ColorBand.entries
        val from = bands.indexOfLast { hue >= it.hueDegrees }
        val to = (from + 1) % bands.size
        val end = if (to == 0) FULL_TURN else bands[to].hueDegrees
        val share = (hue - bands[from].hueDegrees) / (end - bands[from].hueDegrees)
        val a = shifts[from]
        val b = shifts[to]
        val lightness = (high + low) / 2f
        val saturation = chroma / (1f - abs(2f * lightness - 1f)).coerceAtLeast(GRAY)
        // Near-grays keep their hue: turning them would tint the grays between two points of the table.
        val turn = HUE_TURN * between(a.hue, b.hue, share) * clamp((chroma - TABLE_STEP) / (3f * TABLE_STEP))
        val newHue = wrap(if (hue + turn < 0f) hue + turn + FULL_TURN else hue + turn, FULL_TURN)
        val newSaturation = clamp(saturation * (1f + between(a.saturation, b.saturation, share)))
        // Scaled by the chroma, so grays keep their brightness.
        val newLightness = clamp(lightness + MIX_LIGHTNESS * between(a.lightness, b.lightness, share) * chroma)
        val reach = newSaturation * min(newLightness, 1f - newLightness)
        for (c in 0..2) {
            val k = wrap(HSL_OFFSETS[c] + newHue / 30f, 12f)
            rgb[c] = clamp(newLightness - reach * max(-1f, min(min(k - 3f, 9f - k), 1f)))
        }
    }

    // `%` on floats costs more than the rest of the table together (40 ms of 41 on a desktop).
    private fun wrap(v: Float, turn: Float): Float = if (v >= turn) v - turn else v

    // One wheel as what it adds to each channel: a push toward its color that leaves the brightness alone, plus its level.
    private fun offsetOf(shift: WheelShift): FloatArray {
        val push = FloatArray(3) { c -> WHEEL * (shift.x * cos(THIRD_TURN * c) + shift.y * sin(THIRD_TURN * c)) }
        val brightness = lumaOf(push)
        return FloatArray(3) { push[it] - brightness + WHEEL * shift.level }
    }

    private fun read(curve: FloatArray, x: Float): Float {
        val at = clamp(x) * (STEPS - 1)
        val i = min(at.toInt(), STEPS - 2)
        return between(curve[i], curve[i + 1], at - i)
    }

    private fun add(rgb: FloatArray, amount: Float) {
        for (c in 0..2) rgb[c] = clamp(rgb[c] + amount)
    }

    private fun between(a: Float, b: Float, share: Float): Float = a + (b - a) * share

    private fun lumaOf(rgb: FloatArray): Float = 0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]

    private fun clamp(v: Float): Float = if (v < 0f) 0f else if (v > 1f) 1f else v

    private const val BYTE_MAX = 255f
    private const val STEPS = 256

    /** How far Shadows and Highlights move the middle of their part, and how wide that part is. */
    private const val TONE_BUMP = 0.18f
    private const val BUMP_WIDTH = 0.65f

    /** How far Whites and Blacks move the very end, and where they start to work. */
    private const val TONE_END = 0.25f
    private const val END_FROM = 0.4f
    private const val TINT_GREEN = 0.12f
    private const val TINT_OTHERS = 0.05f
    private const val VIBRANCE = 0.8f
    private const val MIX_LIGHTNESS = 0.3f
    private const val WHEEL = 0.25f
    private const val FADE_BLACK = 0.14f
    private const val FADE_RANGE = 0.8f
    private const val GRAY = 0.001f

    /** How far Hue turns a color, in degrees: to its neighbour, so the colors between two bands never run through the whole rainbow. */
    private const val HUE_TURN = 60f
    private const val TABLE_STEP = 1f / (Lut.SIZE - 1)
    private const val FULL_TURN = 360f
    private const val THIRD_TURN = (2 * PI / 3).toFloat()
    private val HSL_OFFSETS = floatArrayOf(0f, 8f, 4f)
}
