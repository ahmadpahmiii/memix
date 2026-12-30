package app.memix.core.model.project

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How meme text looks, shared by the video editor's [TextItem] and the photo editor's [TextLayer]. */
@Serializable
data class CaptionStyle(
    /** One of the bundled font ids, for example "anton". */
    val fontId: String,
    val color: ArgbColor,
    /** Null when the text has no outline. */
    val outlineColor: ArgbColor?,
    /** Null when the text casts no shadow (P2-11; drafts saved before it have none). */
    val shadow: CaptionShadow? = null,
    /** Null when the text has no background box (P2-11; drafts saved before it have none). */
    val box: CaptionBox? = null,
    /** The side the shorter lines line up on (L-44). */
    val align: CaptionAlign = CaptionAlign.CENTER,
    /** Extra room between letters, em (L-44); see [letterSpacingFor]. */
    val letterSpacing: Float = 0f,
    /** Extra room between lines, em (L-44). */
    val lineSpacing: Float = 0f,
    /** How far the words bend, -1 to 1 (L-44): above 0 like a rainbow, below 0 like a smile, 0 is straight. */
    val curve: Float = 0f,
) {
    /**
     * The room between the letters of [text], em. 0 when a script in it joins its letters: room would break Devanagari's headline bar and Arabic's joins.
     */
    fun letterSpacingFor(text: String): Float = if (letterSpacing == 0f || text.joinsLetters()) 0f else letterSpacing
}

/** Whether [this] has letters that are written joined: Arabic and its neighbours, and the scripts of India. */
fun String.joinsLetters(): Boolean = any { it.code in JOINED_SCRIPTS || it.code in VEDIC || it.code in DEVANAGARI_EXTENDED || it.code in ARABIC_FORMS }

private val JOINED_SCRIPTS = 0x0600..0x0DFF
private val VEDIC = 0x1CD0..0x1CFF
private val DEVANAGARI_EXTENDED = 0xA8E0..0xA8FF
private val ARABIC_FORMS = 0xFB50..0xFEFC

/** Which side the lines of a caption line up on (L-44). Serial names are saved in drafts and never renamed. */
@Serializable
enum class CaptionAlign {
    @SerialName("left") LEFT,
    @SerialName("center") CENTER,
    @SerialName("right") RIGHT,
}

/** A soft copy of the text behind it, in [color] (a caption-palette color) and [softness] (spec P2-11 → How a shadow and a box draw). */
@Serializable
data class CaptionShadow(val color: ArgbColor, val softness: ShadowSoftness = ShadowSoftness.SOFT)

/** A colored rectangle around the whole laid-out block, in [color] (a caption-palette color) with [corners] (spec P2-11). */
@Serializable
data class CaptionBox(val color: ArgbColor, val corners: BoxCorners = BoxCorners.ROUNDED)

/** The three shadow edges, and a light around the letters (L-44); the blur of each is in [CaptionCatalog.shadowBlurEm]. Serial names are saved in drafts and never renamed. */
@Serializable
enum class ShadowSoftness {
    @SerialName("sharp") SHARP,
    @SerialName("soft") SOFT,
    @SerialName("blurry") BLURRY,
    @SerialName("glow") GLOW,
}

/** The three box corner steps; the radius of each is in [CaptionCatalog.boxCornerEm]. Serial names are saved in drafts and never renamed. */
@Serializable
enum class BoxCorners {
    @SerialName("square") SQUARE,
    @SerialName("rounded") ROUNDED,
    @SerialName("pill") PILL,
}
