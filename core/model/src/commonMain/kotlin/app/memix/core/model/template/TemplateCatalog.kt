package app.memix.core.model.template

import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.BoxCorners
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.PhotoFormatCatalog

/**
 * The fixed content of the Template screen's slot fill (spec P4-05 → The slot area; design/tokens.json → templates). Template names, slot
 * labels and sample words are catalog content, never here.
 */
object TemplateCatalog {
    /** The preset's `photoFormat` ids (a panels layout id such as `cols-2` is also allowed). */
    const val PHOTO_FORMAT_CLASSIC = "classic"
    const val PHOTO_FORMAT_CAPTION_BAR = "caption_bar"
    const val PHOTO_FORMAT_DEMOTIVATIONAL = "demotivational"
    const val PHOTO_FORMAT_BUBBLES = "bubbles"

    /** The longest caption a slot takes: the template's boxes are fixed, so the words are held to what they fit. */
    const val CAPTION_MAX_CHARACTERS = 100

    /** From this many characters the field shows its counter ("93/100"). */
    const val CAPTION_COUNTER_FROM = 80

    /** The caption style ids a preset may name (`CaptionSlotSpec.styleId`); an id this build lacks reads as [CLASSIC_STYLE]. */
    const val CLASSIC_STYLE = "classic"
    const val PLAIN_STYLE = "plain"
    const val BOX_STYLE = "box"
    const val BAR_STYLE = "bar"
    const val TITLE_STYLE = "title"
    const val SUBTITLE_STYLE = "subtitle"

    /** The editor's caption look a slot's [styleId] names; the editor's default (Classic: white with a black outline) for null or an unknown id. */
    fun captionStyleOf(styleId: String?): CaptionStyle = when (styleId) {
        PLAIN_STYLE -> CaptionStyle(CaptionCatalog.classic.id, CaptionCatalog.palette[0], outlineColor = null)
        BOX_STYLE -> CaptionStyle(CaptionCatalog.classic.id, ArgbColor(BLACK), outlineColor = null, box = CaptionBox(ArgbColor(WHITE), BoxCorners.ROUNDED))
        BAR_STYLE -> PhotoFormatCatalog.BAR_SLOT_STYLE
        TITLE_STYLE -> PhotoFormatCatalog.TITLE_SLOT_STYLE
        SUBTITLE_STYLE -> PhotoFormatCatalog.SUBTITLE_SLOT_STYLE
        else -> CaptionCatalog.defaultStyle
    }

    /** Whether the keyboard asks for capitals: the slot's font is Classic, the meme font (spec → Caption fields; P1-10). */
    fun asksForCapitals(styleId: String?): Boolean = captionStyleOf(styleId).fontId == CaptionCatalog.classic.id

    private const val WHITE = 0xFFFFFFFF
    private const val BLACK = 0xFF000000
}
