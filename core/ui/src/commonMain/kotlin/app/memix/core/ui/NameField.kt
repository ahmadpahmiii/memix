package app.memix.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text

/**
 * A one-line name: of something shared with everyone (L-27, L-33), or in a countdown (L-40). [label] is its spoken name, [hint] shows while it is empty and [limit] cuts what is
 * typed to what fits.
 */
@Composable
fun NameField(field: TextFieldState, label: String, focus: FocusRequester, enabled: Boolean, limit: (String) -> String, hint: String = "", imeAction: ImeAction = ImeAction.Done) {
    BasicTextField(
        state = field,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .focusRequester(focus)
            .semantics { contentDescription = label },
        enabled = enabled,
        inputTransformation = remember(limit) {
            InputTransformation {
                val text = asCharSequence().toString()
                val limited = limit(text.replace('\n', ' ').replace('\r', ' '))
                if (limited != text) replace(0, length, limited)
            }
        },
        textStyle = MemixTheme.type.body.copy(color = if (enabled) MemixColors.text else MemixColors.textSecondary),
        cursorBrush = SolidColor(MemixColors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        lineLimits = TextFieldLineLimits.SingleLine,
        decorator = { inner -> Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.CenterStart) {
            if (field.text.isEmpty()) Text(hint, MemixTheme.type.body, color = MemixColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            inner()
        } },
    )
}
