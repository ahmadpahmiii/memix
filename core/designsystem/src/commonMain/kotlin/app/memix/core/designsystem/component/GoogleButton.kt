package app.memix.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import memix.core.designsystem.generated.resources.Res
import memix.core.designsystem.generated.resources.google_g
import org.jetbrains.compose.resources.painterResource

/**
 * Google's sign-in button (L-76). Its colors, its logo with the size and the room around it, and the words it may carry ("Continue with Google" is one of them) are Google's rules,
 * not ours: developers.google.com/identity/branding-guidelines. The logo is Google's own file from there; never recolor or redraw it. The label is in the phone's own
 * font, because Google's isn't in the app. [busy] is the same progress state as on [Button].
 */
@Composable
fun GoogleButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, busy: Boolean = false) {
    val interactionSource = remember { MutableInteractionSource() }
    val container = pressedColor(interactionSource, if (busy) MemixColors.surfaceRaised else MemixColors.google, if (busy) MemixColors.surfaceRaised else MemixColors.googlePressed)
    Row(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .drawBehind { drawRect(container.value) }
            .clickable(interactionSource, indication = null, enabled = !busy, role = Role.Button, onClick = onClick)
            .padding(horizontal = MemixSpacing.space3, vertical = MemixSpacing.space3),
        horizontalArrangement = Arrangement.spacedBy(LogoGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!busy) Image(painterResource(Res.drawable.google_g), contentDescription = null, modifier = Modifier.size(LogoSize))
        Text(text, LabelStyle, color = if (busy) MemixColors.textSecondary else MemixColors.onGoogle, textAlign = TextAlign.Center)
    }
}

private val LogoSize = 20.dp
private val LogoGap = 10.dp
private val LabelStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
