package app.memix.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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

/** The row that opens a report of a sound (spec P3-03 → Layout 5) or a template (L-27): a Quiet-looking button in `text-secondary`, not the blue of a main action. */
@Composable
fun ReportRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val content by pressedColor(interactionSource, MemixColors.textSecondary, MemixColors.text)
    Row(
        modifier
            .fillMaxWidth()
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .heightIn(min = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = MemixSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MemixIcons.Flag, contentDescription = null, tint = content, size = MemixSize.iconMedium)
        Text(label, MemixTheme.type.bodyStrong, color = content, textAlign = TextAlign.Center)
    }
}
