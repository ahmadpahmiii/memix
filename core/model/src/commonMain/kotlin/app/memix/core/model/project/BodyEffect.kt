package app.memix.core.model.project

import kotlinx.serialization.Serializable

/**
 * What is drawn around a cut-out person (L-54, L-55, spec docs/ux/specs/L-54-body-effects.md): an [BodyEffectCatalog] [id], its [color] (ARGB; an effect without one ignores it)
 * and how strong it is, 0 to 1. It follows the person's shape, over what is behind them and never over the person.
 */
@Serializable
data class BodyEffect(val id: String = BodyEffectCatalog.OUTLINE, val color: Long = BodyEffectCatalog.WHITE, val strength: Float = BodyEffectCatalog.DEFAULT_STRENGTH)

/**
 * The numbers a [BodyEffect] is drawn with, the same on both phones and in photos. Lengths are shares of the picture's shorter side, measured outward from the person's edge.
 * A line runs from [lineFrom] to [lineTo]; light falls off until [reach], and [flame] (0 or 1) makes it flicker upward like fire. [lineWhite] and [hot] turn the line and the
 * light next to the person whiter. Copies of the person stand [copyStep] and twice that to each side, [copyNear] and [copyFar] opaque, [copyTint] (0 or 1) in the one color.
 * What is behind loses its color by [gray] and its light by [dark].
 */
class BodyShape(
    val lineFrom: Float = NO_LINE,
    val lineTo: Float = NO_LINE,
    val lineWhite: Float = 0f,
    val reach: Float = 1f,
    val glow: Float = 0f,
    val flame: Float = 0f,
    val hot: Float = 0f,
    val copyStep: Float = 0f,
    val copyNear: Float = 0f,
    val copyFar: Float = 0f,
    val copyTint: Float = 0f,
    val gray: Float = 0f,
    val dark: Float = 0f,
) {
    val hasCopies: Boolean get() = copyStep > 0f

    private companion object {
        /** Deep inside the person, where nothing of it shows. */
        const val NO_LINE = -2f
    }
}

object BodyEffectCatalog {
    const val OUTLINE = "outline"
    const val GLOW = "glow"
    const val NEON = "neon"
    const val AURA = "aura"
    const val COPIES = "copies"
    const val SHADOWS = "shadows"
    const val GRAY = "gray_behind"
    const val DARK = "dark_behind"

    /** In the order they are offered. */
    val all: List<String> = listOf(OUTLINE, GLOW, NEON, AURA, COPIES, SHADOWS, GRAY, DARK)

    /** A photo has nothing behind its cut-out, and moves nothing. */
    val inPhotos: List<String> = listOf(OUTLINE, GLOW, NEON, AURA)

    const val WHITE = 0xFFFFFFFFL
    const val DEFAULT_STRENGTH = 0.5f

    private const val PINK = 0xFFFF6BC1L
    private const val ORANGE = 0xFFFF9500L
    private const val PURPLE = 0xFFAF52DEL
    private const val LIGHT_BLUE = 0xFF64D2FFL

    /** Effect [id] before the user changes anything. */
    fun startOf(id: String): BodyEffect = when (id) {
        GLOW -> BodyEffect(id, LIGHT_BLUE)
        NEON -> BodyEffect(id, PINK)
        AURA -> BodyEffect(id, ORANGE)
        SHADOWS -> BodyEffect(id, PURPLE)
        GRAY -> BodyEffect(id, strength = 1f)
        else -> BodyEffect(id)
    }

    /** What a tap on effect [id] gives while [before] is on: a color or strength the user chose stays, an untouched one becomes [id]'s own. */
    fun picked(id: String, before: BodyEffect?): BodyEffect {
        val own = startOf(id)
        val untouched = before?.let { startOf(it.id) } ?: return own
        return BodyEffect(id, if (before.color == untouched.color) own.color else before.color, if (before.strength == untouched.strength) own.strength else before.strength)
    }

    fun hasColor(id: String): Boolean = id == OUTLINE || id == GLOW || id == NEON || id == AURA || id == SHADOWS

    /** Whether it changes what is behind the person, so it needs a background that is still there. */
    fun needsBackground(id: String): Boolean = id == GRAY || id == DARK

    /** How far below a point the light of a flame is looked up, as a share of its reach: that is what makes it climb. */
    const val FLAME_LIFT = 0.6f

    /** Half the soft edge of a line, about 1.6 pixels of a 1080 picture. */
    const val LINE_SOFTNESS = 0.0015f

    fun shapeOf(effect: BodyEffect): BodyShape {
        val s = effect.strength.coerceIn(0f, 1f)
        return when (effect.id) {
            OUTLINE -> BodyShape(lineFrom = -1f, lineTo = 0.004f + 0.021f * s)
            GLOW -> BodyShape(reach = 0.03f + 0.1f * s, glow = 0.95f, hot = 0.5f)
            NEON -> BodyShape(lineFrom = 0.004f + 0.012f * s, lineTo = 0.009f + 0.018f * s, lineWhite = 0.75f, reach = 0.03f + 0.08f * s, glow = 0.7f)
            AURA -> BodyShape(reach = 0.07f + 0.13f * s, glow = 1f, flame = 1f, hot = 0.7f)
            COPIES -> BodyShape(copyStep = 0.08f + 0.34f * s, copyNear = 0.85f, copyFar = 0.5f)
            SHADOWS -> BodyShape(copyStep = 0.03f + 0.17f * s, copyNear = 0.8f, copyFar = 0.4f, copyTint = 1f)
            GRAY -> BodyShape(gray = 0.4f + 0.6f * s)
            DARK -> BodyShape(dark = 0.35f + 0.55f * s)
            // An effect of a newer app version: the person, and nothing around them.
            else -> BodyShape()
        }
    }
}
