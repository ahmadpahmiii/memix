package app.memix.core.ui.text

import androidx.compose.runtime.Immutable
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.Transform
import org.jetbrains.compose.resources.StringResource

/**
 * Typing a caption (spec P1-10 → Typing, P2-03 → Typing): a new one ([itemId] null) or caption [itemId]'s words. The field starts
 * with [initialText]; [style] and [transform] are how it shows on the canvas while typed. A new [serial] is a new entry. Both
 * editors use it: the video editor's captions and the photo editor's text layers.
 */
@Immutable
data class TextEntryUi(
    val serial: Long,
    val itemId: String?,
    val initialText: String,
    val style: CaptionStyle,
    val transform: Transform,
    /** Set while Top & bottom is typed (P4-14): which of its two lines the field holds, and the top line once it is done. Null for every other entry. */
    val quick: QuickCaptionEntry? = null,
    /** The name of the place being filled ("Top text"), which the empty field shows; null: the ordinary hint. */
    val slotLabel: StringResource? = null,
    /** Another place waits after this one: the bar's button is Next (Skip while empty) instead of Done. */
    val hasNext: Boolean = quick?.step == QuickCaptionStep.TOP,
    /** The caption starters show while the field is empty: for a new text, and only the first of several (L-23). */
    val offersStarters: Boolean = itemId == null && quick?.step != QuickCaptionStep.BOTTOM,
)

/** The two typing steps of Top & bottom (spec P4-14 → Top and bottom text). */
enum class QuickCaptionStep { TOP, BOTTOM }

/** Where Top & bottom is: [step], and the words of the top line when the field now holds the bottom one ([topText] is empty after a Skip). */
@Immutable
data class QuickCaptionEntry(val step: QuickCaptionStep, val topText: String = "")
