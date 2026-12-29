package app.memix.core.ui.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.Slider
import app.memix.core.model.project.CaptionAlign
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.joinsLetters
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.align_center
import memix.core.ui.generated.resources.align_left
import memix.core.ui.generated.resources.align_right
import memix.core.ui.generated.resources.position_size_value
import memix.core.ui.generated.resources.style_align
import memix.core.ui.generated.resources.style_curve
import memix.core.ui.generated.resources.style_letter_spacing
import memix.core.ui.generated.resources.style_line_spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Style panel's sliders (spec docs/ux/specs/L-44-more-for-words.md): each changes one number of the style, 0 being the plain look. */
enum class TextSlider(val range: ClosedFloatingPointRange<Float>, internal val label: StringResource) {
    LETTER_SPACING(CaptionCatalog.letterSpacingRange, Res.string.style_letter_spacing),
    LINE_SPACING(CaptionCatalog.lineSpacingRange, Res.string.style_line_spacing),
    CURVE(CaptionCatalog.curveRange, Res.string.style_curve),
    ;

    fun valueIn(style: CaptionStyle): Float = when (this) {
        LETTER_SPACING -> style.letterSpacing
        LINE_SPACING -> style.lineSpacing
        CURVE -> style.curve
    }

    fun setIn(style: CaptionStyle, value: Float): CaptionStyle = when (this) {
        LETTER_SPACING -> style.copy(letterSpacing = value)
        LINE_SPACING -> style.copy(lineSpacing = value)
        CURVE -> style.copy(curve = value)
    }
}

/** The alignment and the three sliders for the words [text]. Letter spacing is left out for a script that joins its letters, where it does nothing. */
@Composable
internal fun TextShapeRows(style: CaptionStyle, text: String, actions: StyleActions) {
    val alignment = stringResource(Res.string.style_align)
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(alignment, MemixTheme.type.label, Modifier.semantics { heading() }, color = MemixColors.textSecondary)
        SegmentedChoice(
            listOf(Res.string.align_left, Res.string.align_center, Res.string.align_right).map { Segment(stringResource(it)) },
            style.align.ordinal,
            { actions.onAlign(CaptionAlign.entries[it]) },
            alignment,
        )
    }
    if (!remember(text) { text.joinsLetters() }) StyleSlider(TextSlider.LETTER_SPACING, style, actions)
    StyleSlider(TextSlider.LINE_SPACING, style, actions)
    StyleSlider(TextSlider.CURVE, style, actions)
}

// The words follow the finger; the release is the one undo step.
@Composable
private fun StyleSlider(slider: TextSlider, style: CaptionStyle, actions: StyleActions) {
    val saved = slider.valueIn(style)
    var dragged by remember(saved) { mutableStateOf<Float?>(null) }
    val value = dragged ?: saved
    Slider(
        label = stringResource(slider.label),
        value = value,
        onValueChange = { moved ->
            val rounded = (moved * PERCENT).roundToInt() / PERCENT
            if (rounded != dragged) {
                dragged = rounded
                actions.onSlide(slider, rounded)
            }
        },
        valueText = stringResource(Res.string.position_size_value, (value * PERCENT).roundToInt()),
        valueRange = slider.range,
        defaultValue = 0f,
        step = SLIDER_STEP,
        onValueChangeFinished = {
            val released = dragged
            // Back where it started: the saved value doesn't change, so nothing else would let go of the finger's.
            if (released == saved) dragged = null
            if (released != null) actions.onSlideEnd(slider, released)
        },
        snapValue = 0f,
        snapDistance = (slider.range.endInclusive - slider.range.start) * SNAP_SHARE,
        origin = 0f,
    )
}

private const val PERCENT = 100f
private const val SLIDER_STEP = 0.05f
private const val SNAP_SHARE = 0.02f
