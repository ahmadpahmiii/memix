package app.memix.core.model.project

import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/**
 * The color tools that change a pixel by its color alone (L-19 to L-21), so all of them together are one color table in both editors
 * (`ColorGradeMath` in :core:domain says what each number does). Every value at its default changes nothing.
 */
@Serializable
data class ColorGrade(
    /** The four tone tools and [tint] (green to magenta) and [vibrance] run from -1 to 1. */
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val tint: Float = 0f,
    val vibrance: Float = 0f,
    /** Faded film, 0 to 1. */
    val fade: Float = 0f,
    /** Color mix: one shift per [ColorBand], in its order; empty is none. */
    val mix: List<BandShift> = emptyList(),
    val curves: ToneCurves = ToneCurves(),
    val wheels: ColorWheels = ColorWheels(),
) {
    fun shiftOf(band: ColorBand): BandShift = mix.getOrNull(band.ordinal) ?: BandShift()

    /** This grade with [band] shifted by [shift]; a mix with nothing left in it is empty again, so it equals an untouched one. */
    fun withShift(band: ColorBand, shift: BandShift): ColorGrade {
        val shifts = ColorBand.entries.map { if (it == band) shift else shiftOf(it) }
        return copy(mix = if (shifts.all { it == BandShift() }) emptyList() else shifts)
    }
}

/** The eight colors of Color mix and the hue, in degrees, each is centered on. The order is saved with every draft: never change it. */
enum class ColorBand(val hueDegrees: Float) {
    RED(0f),
    ORANGE(30f),
    YELLOW(60f),
    GREEN(120f),
    AQUA(180f),
    BLUE(240f),
    PURPLE(275f),
    PINK(320f),
}

/** What Color mix does to one color, -1 to 1 each; hue 1 is half way round the wheel. */
@Serializable
data class BandShift(val hue: Float = 0f, val saturation: Float = 0f, val lightness: Float = 0f)

/**
 * The curves: heights 0 to 1 at the [CURVE_POINTS] fixed places 0, 1/4, 1/2, 3/4 and 1 from dark to bright; empty is the straight line.
 * [all] runs on every channel first, then each channel's own.
 */
@Serializable
data class ToneCurves(
    val all: List<Float> = emptyList(),
    val red: List<Float> = emptyList(),
    val green: List<Float> = emptyList(),
    val blue: List<Float> = emptyList(),
) {
    fun of(channel: CurveChannel): List<Float> = when (channel) {
        CurveChannel.ALL -> all
        CurveChannel.RED -> red
        CurveChannel.GREEN -> green
        CurveChannel.BLUE -> blue
    }.takeIf { it.size == CURVE_POINTS } ?: STRAIGHT

    fun with(channel: CurveChannel, heights: List<Float>): ToneCurves {
        val kept = heights.takeUnless { it == STRAIGHT }.orEmpty()
        return when (channel) {
            CurveChannel.ALL -> copy(all = kept)
            CurveChannel.RED -> copy(red = kept)
            CurveChannel.GREEN -> copy(green = kept)
            CurveChannel.BLUE -> copy(blue = kept)
        }
    }

    companion object {
        const val CURVE_POINTS = 5
        val STRAIGHT: List<Float> = List(CURVE_POINTS) { it / (CURVE_POINTS - 1f) }
    }
}

enum class CurveChannel { ALL, RED, GREEN, BLUE }

/** The color wheels: a push toward a color, and a lift, for the dark, middle and bright parts. */
@Serializable
data class ColorWheels(val shadows: WheelShift = WheelShift(), val midtones: WheelShift = WheelShift(), val highlights: WheelShift = WheelShift()) {
    fun of(zone: ToneZone): WheelShift = when (zone) {
        ToneZone.SHADOWS -> shadows
        ToneZone.MIDTONES -> midtones
        ToneZone.HIGHLIGHTS -> highlights
    }

    fun with(zone: ToneZone, shift: WheelShift): ColorWheels = when (zone) {
        ToneZone.SHADOWS -> copy(shadows = shift)
        ToneZone.MIDTONES -> copy(midtones = shift)
        ToneZone.HIGHLIGHTS -> copy(highlights = shift)
    }
}

enum class ToneZone { SHADOWS, MIDTONES, HIGHLIGHTS }

/** The handle's place on one wheel, inside the unit circle with [y] up: red is to the right, green and blue a third of a turn on each. [level] is -1 to 1. */
@Serializable
data class WheelShift(val x: Float = 0f, val y: Float = 0f, val level: Float = 0f)

/** A smooth line through evenly spaced [heights] that never overshoots them (monotone cubic, Fritsch and Carlson), read at [steps] even places. */
fun smoothCurve(heights: List<Float>, steps: Int): FloatArray {
    val gaps = heights.size - 1
    val slopes = FloatArray(gaps) { (heights[it + 1] - heights[it]) * gaps }
    val tangents = FloatArray(heights.size) { i ->
        when {
            i == 0 -> slopes[0]
            i == gaps -> slopes[gaps - 1]
            slopes[i - 1] * slopes[i] <= 0f -> 0f
            else -> (slopes[i - 1] + slopes[i]) / 2f
        }
    }
    for (i in 0 until gaps) {
        if (slopes[i] == 0f) {
            tangents[i] = 0f
            tangents[i + 1] = 0f
            continue
        }
        val a = tangents[i] / slopes[i]
        val b = tangents[i + 1] / slopes[i]
        val size = sqrt(a * a + b * b)
        if (size > 3f) {
            tangents[i] = 3f * a / size * slopes[i]
            tangents[i + 1] = 3f * b / size * slopes[i]
        }
    }
    return FloatArray(steps) { step ->
        val x = step / (steps - 1f) * gaps
        val i = min(x.toInt(), gaps - 1)
        val t = x - i
        val t2 = t * t
        val t3 = t2 * t
        ((2 * t3 - 3 * t2 + 1) * heights[i] + (t3 - 2 * t2 + t) * tangents[i] / gaps + (3 * t2 - 2 * t3) * heights[i + 1] + (t3 - t2) * tangents[i + 1] / gaps).coerceIn(0f, 1f)
    }
}
