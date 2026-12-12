package app.memix.feature.sounds

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import memix.feature.sounds.generated.resources.Res
import memix.feature.sounds.generated.resources.a11y_picker_zoom_toggle
import memix.feature.sounds.generated.resources.picker_zoom_toggle
import org.jetbrains.compose.resources.stringResource

/**
 * The "+ Zoom" switch of the editor's Meme sounds sheet (spec P4-14 → Sound + zoom): a selected-chip look, white when on, drawn 36 dp tall in a 48 dp
 * target. With it on, a sound's Add places the sound and a zoom punch in one step. The editor keeps the state for the visit.
 */
@Composable
internal fun PickerZoomSwitch(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val normal = if (on) MemixColors.selection else MemixColors.surfaceRaised
    val container = pressedColor(interactionSource, normal, if (on) normal else MemixColors.hairline)
    val tint = if (on) MemixColors.onPrimary else MemixColors.text
    val spoken = stringResource(Res.string.a11y_picker_zoom_toggle)
    Box(
        modifier
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .toggleable(on, interactionSource, indication = null, role = Role.Switch, onValueChange = { onToggle() })
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .focusRing(interactionSource, MemixShapes.radiusFull)
                .defaultMinSize(minHeight = 36.dp)
                .clip(MemixShapes.radiusFull)
                .drawBehind { drawRect(container.value) }
                .padding(horizontal = MemixSpacing.space3, vertical = MemixSpacing.space2),
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(MemixIcons.Effects, contentDescription = null, tint = tint, size = MemixSize.iconSmall)
            Text(stringResource(Res.string.picker_zoom_toggle), MemixTheme.type.label, color = tint, maxLines = 1)
        }
    }
}
