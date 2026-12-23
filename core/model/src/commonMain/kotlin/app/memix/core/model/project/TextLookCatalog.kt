package app.memix.core.model.project

/**
 * A text look (P4-11): a ready-made caption style, with an optional animation for each slot. Applying one replaces all of them and never touches the words, place,
 * size, turn, timing or keyframes. A Typewriter has length 0 here: it gets 0.04 s a character from the caption's own words ([TextAnimationCatalog.resolved]).
 */
data class TextLook(
    val id: String,
    val style: CaptionStyle,
    val animIn: TextAnim? = null,
    val animOut: TextAnim? = null,
    val animLoop: TextAnim? = null,
) {
    /** Whether the look moves: its tile carries the animation badge. */
    val hasAnimation: Boolean get() = animIn != null || animOut != null || animLoop != null
}

/**
 * The ten looks of spec docs/ux/specs/P4-11-text-animations-and-looks.md → The ten looks. Ids are saved nowhere (the current look is found by comparing
 * fields) but are analytics values and string keys, so they are never renamed. Colors are the [CaptionCatalog.palette].
 */
object TextLookCatalog {
    private val white = CaptionCatalog.palette[0]
    private val black = CaptionCatalog.palette[1]
    private val yellow = CaptionCatalog.palette[2]
    private val red = CaptionCatalog.palette[4]
    private val lightBlue = CaptionCatalog.palette[8]

    private fun fade(durationUs: Long = TextAnimationCatalog.DEFAULT_DURATION_US, out: Boolean = false) = TextAnim(if (out) "out_fade" else "in_fade", durationUs)
    private val soft = CaptionShadow(black, ShadowSoftness.SOFT)

    val all: List<TextLook> = listOf(
        TextLook("classic", CaptionStyle("anton", white, black)),
        TextLook("shout", CaptionStyle("anton", yellow, black, shadow = soft), animIn = TextAnim("in_pop", 500_000), animOut = fade(out = true)),
        TextLook("caption_bar", CaptionStyle("poppins", white, null, box = CaptionBox(black, BoxCorners.ROUNDED)), animIn = fade(), animOut = fade(out = true)),
        TextLook("highlight", CaptionStyle("poppins", black, null, box = CaptionBox(yellow, BoxCorners.SQUARE)), animIn = TextAnim("in_slide_up", 500_000), animOut = fade(out = true)),
        TextLook("neon", CaptionStyle("baloo2", white, null, shadow = CaptionShadow(lightBlue, ShadowSoftness.BLURRY)), animIn = fade(), animOut = fade(out = true), animLoop = TextAnim("loop_pulse", TextAnimationCatalog.CYCLE_SLOW_US)),
        TextLook("typed_note", CaptionStyle("kalam", white, null, box = CaptionBox(black, BoxCorners.SQUARE)), animIn = TextAnim(TextAnimationCatalog.IN_TYPEWRITER, 0), animOut = fade(out = true)),
        TextLook("drama", CaptionStyle("rozha", red, black, shadow = soft), animIn = fade(1_000_000), animOut = fade(1_000_000, out = true)),
        TextLook("cartoon", CaptionStyle("baloo2", white, black), animIn = TextAnim("in_drop", 500_000), animOut = TextAnim("out_shrink", 500_000), animLoop = TextAnim("loop_bounce", TextAnimationCatalog.CYCLE_NORMAL_US)),
        TextLook("movie_title", CaptionStyle("rozha", white, null, shadow = soft), animIn = fade(1_500_000), animOut = fade(1_000_000, out = true)),
        TextLook("alert", CaptionStyle("anton", red, white), animIn = TextAnim("in_pop", 500_000), animOut = fade(out = true), animLoop = TextAnim(TextAnimationCatalog.LOOP_BLINK, TextAnimationCatalog.CYCLE_SLOW_US)),
    )

    fun byId(id: String): TextLook? = all.firstOrNull { it.id == id }
}
