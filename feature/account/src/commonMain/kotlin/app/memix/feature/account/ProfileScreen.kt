package app.memix.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.domain.hub.cleanUsername
import app.memix.core.ui.person.Avatar
import memix.feature.account.generated.resources.Res
import memix.feature.account.generated.resources.account_offline
import memix.feature.account.generated.resources.account_profile_body
import memix.feature.account.generated.resources.account_profile_failed
import memix.feature.account.generated.resources.account_profile_limit
import memix.feature.account.generated.resources.account_profile_not_allowed
import memix.feature.account.generated.resources.account_profile_note
import memix.feature.account.generated.resources.account_profile_photo_add
import memix.feature.account.generated.resources.account_profile_photo_change
import memix.feature.account.generated.resources.account_profile_photo_failed
import memix.feature.account.generated.resources.account_profile_photo_note
import memix.feature.account.generated.resources.account_profile_photo_remove
import memix.feature.account.generated.resources.account_profile_refused
import memix.feature.account.generated.resources.account_profile_save
import memix.feature.account.generated.resources.account_profile_saving
import memix.feature.account.generated.resources.account_profile_taken
import memix.feature.account.generated.resources.account_profile_title
import memix.feature.account.generated.resources.account_profile_username
import memix.feature.account.generated.resources.account_profile_username_note
import memix.feature.account.generated.resources.account_profile_wrong_form
import org.jetbrains.compose.resources.stringResource

/** Username and photo (spec L-77): right after signing in where the hub is open, and later from Your account and My memes. */
@Composable
fun ProfileScreen(state: ProfileUiState, onIntent: (ProfileIntent) -> Unit, onPickPhoto: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.statusBars)) {
        AccountTopBar(stringResource(Res.string.account_profile_title), onClose)
        if (state.isRead) Form(state, onIntent, onPickPhoto)
    }
}

@Composable
private fun Form(state: ProfileUiState, onIntent: (ProfileIntent) -> Unit, onPickPhoto: () -> Unit) {
    val field = rememberTextFieldState(state.profile?.person?.username.orEmpty())
    Page {
        if (state.profile?.refused == true) Text(stringResource(Res.string.account_profile_refused), MemixTheme.type.body)
        Text(stringResource(Res.string.account_profile_body), MemixTheme.type.body, color = MemixColors.textSecondary)
        // At large font the buttons go under the photo.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2), itemVerticalAlignment = Alignment.CenterVertically) {
            Avatar(field.text.toString(), state.photoUrl, size = MemixSize.avatarLargeSize, picked = state.photo)
            Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1)) {
                Button(stringResource(if (state.hasPhoto) Res.string.account_profile_photo_change else Res.string.account_profile_photo_add), onPickPhoto)
                if (state.hasPhoto) Button(stringResource(Res.string.account_profile_photo_remove), { onIntent(ProfileIntent.RemovePhoto) }, variant = ButtonVariant.Ghost)
            }
        }
        Text(stringResource(Res.string.account_profile_photo_note), MemixTheme.type.label, color = MemixColors.textSecondary)
        UsernameField(field, enabled = !state.saving)
        state.message?.let { Text(stringResource(it.text()), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Button(
            stringResource(if (state.saving) Res.string.account_profile_saving else Res.string.account_profile_save),
            { onIntent(ProfileIntent.Save(field.text.toString())) },
            Modifier.fillMaxWidth(),
            ButtonVariant.Primary,
            busy = state.saving,
        )
        Text(stringResource(Res.string.account_profile_note), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

@Composable
private fun UsernameField(field: TextFieldState, enabled: Boolean) {
    val label = stringResource(Res.string.account_profile_username)
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        // The field itself says it to screen readers.
        Text(label, MemixTheme.type.bodyStrong, Modifier.clearAndSetSemantics {})
        BasicTextField(
            state = field,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = MemixSize.touchTarget).clip(MemixShapes.radiusMd).background(MemixColors.surfaceRaised).semantics { contentDescription = label },
            enabled = enabled,
            inputTransformation = InputTransformation {
                val text = asCharSequence().toString()
                val clean = cleanUsername(text)
                if (clean != text) replace(0, length, clean)
            },
            textStyle = MemixTheme.type.body.copy(color = if (enabled) MemixColors.text else MemixColors.textSecondary),
            cursorBrush = SolidColor(MemixColors.text),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Ascii, ImeAction.Done),
            lineLimits = TextFieldLineLimits.SingleLine,
            decorator = { inner -> Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.CenterStart) { inner() } },
        )
        Text(stringResource(Res.string.account_profile_username_note), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

private fun ProfileMessage.text() = when (this) {
    ProfileMessage.WRONG_FORM -> Res.string.account_profile_wrong_form
    ProfileMessage.NOT_ALLOWED -> Res.string.account_profile_not_allowed
    ProfileMessage.TAKEN -> Res.string.account_profile_taken
    ProfileMessage.LIMIT -> Res.string.account_profile_limit
    ProfileMessage.OFFLINE -> Res.string.account_offline
    ProfileMessage.PHOTO_FAILED -> Res.string.account_profile_photo_failed
    ProfileMessage.FAILED -> Res.string.account_profile_failed
}
