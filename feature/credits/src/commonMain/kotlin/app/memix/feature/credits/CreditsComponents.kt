package app.memix.feature.credits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import memix.feature.credits.generated.resources.Res
import memix.feature.credits.generated.resources.credits_back_a11y
import memix.feature.credits.generated.resources.credits_search_clear_a11y
import org.jetbrains.compose.resources.stringResource

/** The back arrow and the screen title, which wraps rather than being cut (spec P5-07 → License text page). */
@Composable
internal fun CreditsTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().defaultMinSize(minHeight = MemixSize.navRowHeight), verticalAlignment = Alignment.CenterVertically) {
        IconButton(MemixIcons.ArrowBack, stringResource(Res.string.credits_back_a11y), onBack, Modifier.padding(start = MemixSpacing.space1))
        Text(
            title,
            MemixTheme.type.title,
            Modifier.weight(1f).padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space2).semantics { heading() },
        )
    }
}

/** The search box of the lists: a magnifier, the typed text and a Clear button once there is text. Results update as you type. */
@Composable
internal fun CreditsSearchField(query: String, hint: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MemixSpacing.space4)
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .semantics { contentDescription = hint },
        textStyle = MemixTheme.type.body.copy(color = MemixColors.text),
        cursorBrush = SolidColor(MemixColors.text),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { innerField ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(MemixIcons.Search, contentDescription = null, tint = MemixColors.textSecondary, modifier = Modifier.padding(start = MemixSpacing.space3), size = MemixSize.iconMedium)
                Box(Modifier.weight(1f).padding(horizontal = MemixSpacing.space2), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(hint, MemixTheme.type.body, color = MemixColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    innerField()
                }
                if (query.isNotEmpty()) {
                    IconButton(MemixIcons.Close, stringResource(Res.string.credits_search_clear_a11y), { onQueryChange("") }, onSurfaceRaised = true)
                }
            }
        },
    )
}

/** A `surface-raised` line above the list that says something about it ("You're offline…"); announced politely when it appears. */
@Composable
internal fun CreditsStrip(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        MemixTheme.type.label,
        modifier
            .fillMaxWidth()
            .padding(horizontal = MemixSpacing.space4)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .padding(MemixSpacing.space3)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** One index row: title, a line under it and a chevron, at least [MemixSize.navRowHeight] tall, growing with the font. */
@Composable
internal fun CreditsNavRow(title: String, body: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val container = pressedColor(interactionSource, MemixColors.surfaceRaised, MemixColors.hairline)
    Row(
        modifier
            .fillMaxWidth()
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .clip(MemixShapes.radiusMd)
            .drawBehind { drawRect(container.value) }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = MemixSize.navRowHeight)
            .padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, MemixTheme.type.bodyStrong)
            Text(body, MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        Icon(MemixIcons.ChevronRight, contentDescription = null, tint = MemixColors.textSecondary, size = MemixSize.iconMedium)
    }
}
