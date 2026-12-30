package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_age_body
import memix.feature.hub.generated.resources.hub_age_continue
import memix.feature.hub.generated.resources.hub_age_field
import memix.feature.hub.generated.resources.hub_age_wrong
import org.jetbrains.compose.resources.stringResource

private const val YEAR_DIGITS = 4

/** "What year were you born?", under a title of the sheet or screen it stands on. Asked once; a plain question, with no hint which answer opens anything but the rule itself. */
@Composable
internal fun AgeQuestion(wrong: Boolean, onAnswer: (String) -> Unit) {
    val field = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(wrong) { if (wrong) focus.requestFocus() }
    val label = stringResource(Res.string.hub_age_field)
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        Text(stringResource(Res.string.hub_age_body), MemixTheme.type.body, color = MemixColors.textSecondary)
        BasicTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MemixSize.touchTarget)
                .clip(MemixShapes.radiusMd)
                .background(MemixColors.surfaceRaised)
                .focusRequester(focus)
                .semantics { contentDescription = label },
            inputTransformation = InputTransformation {
                val text = asCharSequence().toString()
                val digits = text.filter { it in '0'..'9' }.take(YEAR_DIGITS)
                if (digits != text) replace(0, length, digits)
            },
            textStyle = MemixTheme.type.body.copy(color = MemixColors.text),
            cursorBrush = SolidColor(MemixColors.text),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            lineLimits = TextFieldLineLimits.SingleLine,
            decorator = { inner ->
                Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) Text(label, MemixTheme.type.body, color = MemixColors.textSecondary, maxLines = 1)
                    inner()
                }
            },
        )
        if (wrong) Text(stringResource(Res.string.hub_age_wrong), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Button(stringResource(Res.string.hub_age_continue), { onAnswer(field.text.toString()) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
    }
}
