package app.memix.core.ui.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.component.OptionTile
import app.memix.core.designsystem.component.OptionTileLayout
import app.memix.core.designsystem.component.Slider
import app.memix.core.model.project.BodyEffect
import app.memix.core.model.project.BodyEffectCatalog
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.body_aura
import memix.core.ui.generated.resources.body_copies
import memix.core.ui.generated.resources.body_dark
import memix.core.ui.generated.resources.body_effects
import memix.core.ui.generated.resources.body_gray
import memix.core.ui.generated.resources.body_neon
import memix.core.ui.generated.resources.body_shadows
import memix.core.ui.generated.resources.body_strength
import memix.core.ui.generated.resources.filters_none
import memix.core.ui.generated.resources.position_size_value
import memix.core.ui.generated.resources.shadow_glow
import memix.core.ui.generated.resources.style_color
import memix.core.ui.generated.resources.style_outline
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What is drawn around a cut-out person (L-54, L-55; spec docs/ux/specs/L-54-body-effects.md), for the photo cut-out screen and the video panel: the [offered] effects as tiles,
 * the color of one that has a color, and how strong it is. [onNone] adds a None tile (a photo; the video panel removes the effect in its header). The slider reports its
 * way to [onStrength] and its release to [onStrengthFinished].
 */
@Composable
fun BodyEffectRows(
    effect: BodyEffect?,
    offered: List<String>,
    onPick: (BodyEffect) -> Unit,
    onStrength: (Float) -> Unit,
    onStrengthFinished: () -> Unit,
    onNone: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        // The video panel's title says it already.
        ChoiceRow(stringResource(Res.string.body_effects), showHeading = onNone != null) {
            if (onNone != null) EffectTile(null, Res.string.filters_none, selected = effect == null, onNone)
            offered.forEach { id -> EffectTile(id, nameOf(id), selected = effect?.id == id) { onPick(BodyEffectCatalog.picked(id, effect)) } }
        }
        if (effect != null && BodyEffectCatalog.hasColor(effect.id)) {
            ChoiceRow(stringResource(Res.string.style_color)) { CanvasColorSwatches(effect.color) { onPick(effect.copy(color = it)) } }
        }
        if (effect != null) {
            Slider(
                label = stringResource(Res.string.body_strength),
                value = effect.strength,
                onValueChange = onStrength,
                valueText = stringResource(Res.string.position_size_value, (effect.strength * PERCENT).roundToInt()),
                defaultValue = BodyEffectCatalog.startOf(effect.id).strength,
                step = STRENGTH_STEP,
                onValueChangeFinished = onStrengthFinished,
            )
        }
    }
}

@Composable
private fun EffectTile(id: String?, name: StringResource, selected: Boolean, onClick: () -> Unit) {
    OptionTile(stringResource(name), selected, onClick, OptionTileLayout.STACKED, Modifier.keptInViewWhen(selected)) { tint ->
        Canvas(Modifier.fillMaxSize()) { drawEffect(id, tint) }
    }
}

private fun nameOf(id: String): StringResource = when (id) {
    BodyEffectCatalog.OUTLINE -> Res.string.style_outline
    BodyEffectCatalog.GLOW -> Res.string.shadow_glow
    BodyEffectCatalog.NEON -> Res.string.body_neon
    BodyEffectCatalog.AURA -> Res.string.body_aura
    BodyEffectCatalog.COPIES -> Res.string.body_copies
    BodyEffectCatalog.SHADOWS -> Res.string.body_shadows
    BodyEffectCatalog.GRAY -> Res.string.body_gray
    else -> Res.string.body_dark
}

// The tile's picture: the same little person in one tint, with the effect around them.
private fun DrawScope.drawEffect(id: String?, tint: Color) {
    val line = size.minDimension / 14f
    when (id) {
        BodyEffectCatalog.OUTLINE -> {
            person(tint, SMALL)
            person(tint, WHOLE, line = line)
        }
        BodyEffectCatalog.GLOW -> {
            person(tint, SMALL)
            person(tint.copy(alpha = 0.5f), 0.88f, line = 2f * line)
            person(tint.copy(alpha = 0.25f), 1.1f, line = 2f * line)
        }
        BodyEffectCatalog.NEON -> {
            person(tint, 0.62f, line = line)
            person(tint.copy(alpha = 0.45f), WHOLE, line = 1.6f * line)
        }
        BodyEffectCatalog.AURA -> {
            person(tint, SMALL)
            // Flames: short strokes that leave the person upward.
            for ((x, y) in FLAMES) drawLine(tint, Offset(size.width * x, size.height * y), Offset(size.width * (x + (x - 0.5f) * 0.12f), size.height * (y - 0.16f)), line * 1.2f)
        }
        BodyEffectCatalog.COPIES -> {
            person(tint.copy(alpha = 0.3f), SMALL, shift = -0.3f)
            person(tint.copy(alpha = 0.3f), SMALL, shift = 0.3f)
            person(tint, SMALL)
        }
        BodyEffectCatalog.SHADOWS -> {
            person(tint.copy(alpha = 0.3f), 0.85f, shift = 0.2f)
            person(tint, 0.85f, shift = -0.08f)
        }
        BodyEffectCatalog.GRAY -> {
            for (row in 0..3) drawLine(tint.copy(alpha = 0.4f), Offset(0f, size.height * (0.12f + 0.25f * row)), Offset(size.width, size.height * (0.12f + 0.25f * row)), line)
            person(tint, 0.85f)
        }
        BodyEffectCatalog.DARK -> {
            drawRoundRect(tint.copy(alpha = 0.4f), cornerRadius = CornerRadius(size.minDimension / 8f))
            person(tint, SMALL)
        }
        else -> person(tint, 0.85f)
    }
}

// Head and shoulders, [scale] of the box, moved sideways by [shift] of it; filled, or as a [line] around the shape.
private fun DrawScope.person(color: Color, scale: Float, shift: Float = 0f, line: Float? = null) {
    val unit = size.minDimension * scale
    val middle = center + Offset(size.width * shift, 0f)
    val head = Path().apply { addOval(Rect(middle + Offset(0f, -0.22f * unit), 0.18f * unit)) }
    val round = CornerRadius(0.26f * unit)
    val shoulders = Path().apply {
        addRoundRect(RoundRect(Rect(middle + Offset(-0.36f * unit, 0.04f * unit), Size(0.72f * unit, 0.42f * unit)), topLeft = round, topRight = round))
    }
    val style = if (line == null) Fill else Stroke(line)
    val both = Path.combine(PathOperation.Union, head, shoulders)
    drawPath(both, color, style = style)
}

private const val SMALL = 0.7f
private const val WHOLE = 1f
private const val PERCENT = 100f
private const val STRENGTH_STEP = 0.1f
private val FLAMES = listOf(0.5f to 0.2f, 0.28f to 0.32f, 0.72f to 0.32f, 0.14f to 0.62f, 0.86f to 0.62f)
