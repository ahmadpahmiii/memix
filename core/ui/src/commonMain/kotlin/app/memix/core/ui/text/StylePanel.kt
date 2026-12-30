package app.memix.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import app.memix.core.designsystem.captionFontFamily
import app.memix.core.designsystem.component.FontTile
import app.memix.core.designsystem.component.Swatch
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.CaptionAlign
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionShadow
import app.memix.core.model.project.CaptionStyle
import app.memix.core.ui.panels.ChoiceRow
import app.memix.core.ui.panels.PaletteColorNames
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.font_action
import memix.core.ui.generated.resources.font_bubbly
import memix.core.ui.generated.resources.font_chunky
import memix.core.ui.generated.resources.font_classic
import memix.core.ui.generated.resources.font_comic
import memix.core.ui.generated.resources.font_gothic
import memix.core.ui.generated.resources.font_handwritten
import memix.core.ui.generated.resources.font_horror
import memix.core.ui.generated.resources.font_marker
import memix.core.ui.generated.resources.font_modern
import memix.core.ui.generated.resources.font_pixel
import memix.core.ui.generated.resources.font_script
import memix.core.ui.generated.resources.font_serif
import memix.core.ui.generated.resources.font_typewriter
import memix.core.ui.generated.resources.outline_none
import memix.core.ui.generated.resources.panel_done
import memix.core.ui.generated.resources.style_color
import memix.core.ui.generated.resources.style_font
import memix.core.ui.generated.resources.style_outline
import memix.core.ui.generated.resources.style_title
import org.jetbrains.compose.resources.stringResource

/** What the Style panel tells its editor: each tap, and each release of a slider, applies at once and is one undo step. */
interface StyleActions {
    fun onFont(fontId: String)
    fun onColor(argb: Long)

    /** The outline color, or null for "No outline". */
    fun onOutline(argb: Long?)

    /** The shadow turned on in a color or step, or null for "No shadow" (P2-11). */
    fun onShadow(shadow: CaptionShadow?)

    /** The box turned on in a color or corner step, or null for "No box" (P2-11). */
    fun onBox(box: CaptionBox?)

    /** The side the shorter lines line up on (L-44). */
    fun onAlign(align: CaptionAlign)

    /** [slider] is at [value] under the finger: shown, not recorded (L-44). */
    fun onSlide(slider: TextSlider, value: Float)

    /** [slider] was let go at [value]: one undo step, or nothing when it is where it started. */
    fun onSlideEnd(slider: TextSlider, value: Float)
    fun onClose()
}

/**
 * The selected caption's Style panel (spec P1-10 → Style panel, P2-03, P2-11): Font (a tile each), Color and Outline (ten swatches
 * each, Outline also "No outline"), then Shadow and Box (the same swatches with a "none" first, and a step row while on), and last the alignment, the two spacings and the curve (L-44). [style] and [text] are the caption's now; the panel shows while [visible] and [style] is known.
 * [contentMaxHeight] caps the panel where the editor wants it shorter (the photo editor's 40%); the rest scrolls. A speech bubble's
 * panel (P2-02) hides the Outline and Box rows ([showOutline], [showBox]: its body is the box) and adds its own rows before and after ([rowsBefore], [rowsAfter]: Shape, Fill).
 */
@Composable
fun StylePanel(
    visible: Boolean,
    style: CaptionStyle?,
    text: String,
    actions: StyleActions,
    modifier: Modifier = Modifier,
    contentMaxHeight: Dp? = null,
    showOutline: Boolean = true,
    showBox: Boolean = true,
    rowsBefore: @Composable () -> Unit = {},
    rowsAfter: @Composable () -> Unit = {},
) {
    ToolPanel(
        visible && style != null,
        stringResource(Res.string.style_title),
        stringResource(Res.string.panel_done),
        actions::onClose,
        modifier,
        contentMaxHeight = contentMaxHeight,
    ) {
        if (style != null) {
            rowsBefore()
            StyleRows(style, text, actions, showOutline, showBox)
            rowsAfter()
        }
    }
}

@Composable
private fun StyleRows(style: CaptionStyle, text: String, actions: StyleActions, showOutline: Boolean, showBox: Boolean) {
    // An unknown font id (a newer build's draft) selects no tile until the user picks one (spec → States).
    ChoiceRow(stringResource(Res.string.style_font)) {
        CaptionCatalog.fonts.forEachIndexed { index, font ->
            FontTile(stringResource(FONT_NAMES[index]), captionFontFamily(font.id), selected = style.fontId == font.id, onClick = { actions.onFont(font.id) })
        }
    }
    ChoiceRow(stringResource(Res.string.style_color)) {
        CaptionCatalog.palette.forEachIndexed { index, color ->
            Swatch(Color(color.argb.toInt()), stringResource(PaletteColorNames[index]), selected = style.color == color, onClick = { actions.onColor(color.argb) })
        }
    }
    if (showOutline) {
        ChoiceRow(stringResource(Res.string.style_outline)) {
            Swatch(null, stringResource(Res.string.outline_none), selected = style.outlineColor == null, onClick = { actions.onOutline(null) })
            CaptionCatalog.palette.forEachIndexed { index, color ->
                Swatch(Color(color.argb.toInt()), stringResource(PaletteColorNames[index]), selected = style.outlineColor == color, onClick = { actions.onOutline(color.argb) })
            }
        }
    }
    ShadowRows(style.shadow, actions::onShadow)
    if (showBox) BoxRows(style.box, actions::onBox)
    TextShapeRows(style, text, actions)
}

private val FONT_NAMES = listOf(
    Res.string.font_classic, Res.string.font_modern, Res.string.font_bubbly, Res.string.font_handwritten, Res.string.font_serif,
    Res.string.font_comic, Res.string.font_action, Res.string.font_chunky, Res.string.font_marker, Res.string.font_script,
    Res.string.font_typewriter, Res.string.font_pixel, Res.string.font_horror, Res.string.font_gothic,
)
