package app.memix.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.IconButton

/** The search box of a list: a magnifier, the typed text and a Clear button once there is text. Results update as you type. [label] is its spoken name. A sheet, which pads its content already, sets [sidePadding] to 0. */
@Composable
fun SearchField(query: String, hint: String, clearLabel: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier, label: String = hint, sidePadding: Dp = MemixSpacing.space4) {
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sidePadding)
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .semantics { contentDescription = label },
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
                    IconButton(MemixIcons.Close, clearLabel, { onQueryChange("") }, onSurfaceRaised = true)
                }
            }
        },
    )
}
