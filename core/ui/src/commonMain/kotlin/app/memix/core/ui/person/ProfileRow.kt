package app.memix.core.ui.person

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.pressedColor
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.profile_change
import memix.core.ui.generated.resources.profile_choose
import memix.core.ui.generated.resources.profile_refused
import memix.core.ui.generated.resources.profile_waiting
import memix.core.ui.generated.resources.profile_why
import org.jetbrains.compose.resources.stringResource

/**
 * The user's own username and photo in the hub and what became of the last change (L-77); a tap opens the screen that changes them. [username] is null while they have none. In
 * My memes and in Your account.
 */
@Composable
fun ProfileRow(username: String?, photoUrl: String?, isWaiting: Boolean, wasRefused: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val container by pressedColor(interactionSource, MemixColors.surfaceRaised, MemixColors.hairline)
    val status = when {
        isWaiting -> Res.string.profile_waiting
        wasRefused -> Res.string.profile_refused
        username == null -> Res.string.profile_why
        else -> Res.string.profile_change
    }
    Row(
        modifier
            .fillMaxWidth()
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minHeight = MemixSize.navRowHeight)
            .clip(MemixShapes.radiusMd)
            .background(container)
            .clickable(interactionSource, indication = null, onClickLabel = stringResource(Res.string.profile_change), role = Role.Button, onClick = onClick)
            .padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (username != null) Avatar(username, photoUrl)
        Column(Modifier.weight(1f)) {
            Text(username ?: stringResource(Res.string.profile_choose), MemixTheme.type.bodyStrong)
            Text(stringResource(status), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        Icon(MemixIcons.ChevronRight, contentDescription = null, tint = MemixColors.textSecondary)
    }
}
