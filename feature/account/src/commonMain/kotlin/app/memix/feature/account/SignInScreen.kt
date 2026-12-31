package app.memix.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.GoogleButton
import app.memix.core.designsystem.component.IconButton
import app.memix.core.domain.account.SignInStep
import app.memix.core.ui.AgeQuestion
import app.memix.core.ui.EmptyState
import memix.feature.account.generated.resources.Res
import memix.feature.account.generated.resources.account_age_body
import memix.feature.account.generated.resources.account_age_title
import memix.feature.account.generated.resources.account_back_a11y
import memix.feature.account.generated.resources.account_done
import memix.feature.account.generated.resources.account_failed
import memix.feature.account.generated.resources.account_google
import memix.feature.account.generated.resources.account_no_google_account
import memix.feature.account.generated.resources.account_offline
import memix.feature.account.generated.resources.account_privacy_policy
import memix.feature.account.generated.resources.account_sign_in
import memix.feature.account.generated.resources.account_sign_in_body
import memix.feature.account.generated.resources.account_sign_in_note
import memix.feature.account.generated.resources.account_sign_in_title
import memix.feature.account.generated.resources.account_signing_in
import memix.feature.account.generated.resources.account_too_young_body
import memix.feature.account.generated.resources.account_too_young_title
import memix.feature.account.generated.resources.account_unavailable
import org.jetbrains.compose.resources.stringResource

/** Stands in front of posting a meme and sharing a template (spec L-76) until [SignInUiState.step] is done; the caller shows its own screen then. */
@Composable
fun SignInScreen(state: SignInUiState, onIntent: (SignInIntent) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.statusBars)) {
        // Somebody who is signed in goes straight to the form: no title of this page for a blink.
        if (state.step != null) AccountTopBar(stringResource(Res.string.account_sign_in), onClose)
        when (state.step) {
            SignInStep.ASK_AGE -> Page {
                Heading(stringResource(Res.string.account_age_title))
                AgeQuestion(stringResource(Res.string.account_age_body), state.wrongYear) { onIntent(SignInIntent.BirthYear(it)) }
            }
            SignInStep.TOO_YOUNG -> EmptyState(
                stringResource(Res.string.account_too_young_title),
                stringResource(Res.string.account_too_young_body),
                Modifier.verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Button(stringResource(Res.string.account_done), onClose, variant = ButtonVariant.Primary)
            }
            SignInStep.SIGN_IN -> Page { SignIn(state, onIntent) }
            // Each has a screen of its own.
            SignInStep.CHOOSE_USERNAME, SignInStep.DONE, null -> Unit
        }
    }
}

@Composable
private fun SignIn(state: SignInUiState, onIntent: (SignInIntent) -> Unit) {
    val uriHandler = LocalUriHandler.current
    Heading(stringResource(Res.string.account_sign_in_title))
    Text(stringResource(Res.string.account_sign_in_body), MemixTheme.type.body)
    Text(stringResource(Res.string.account_sign_in_note), MemixTheme.type.body, color = MemixColors.textSecondary)
    GoogleButton(
        stringResource(if (state.signingIn) Res.string.account_signing_in else Res.string.account_google),
        { onIntent(SignInIntent.SignIn) },
        Modifier.fillMaxWidth().padding(top = MemixSpacing.space2),
        busy = state.signingIn,
    )
    state.message?.let { message ->
        Text(stringResource(message.text()), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    state.privacyPolicyUrl?.let { url ->
        Button(stringResource(Res.string.account_privacy_policy), { runCatching { uriHandler.openUri(url) } }, variant = ButtonVariant.Quiet)
    }
}

private fun SignInMessage.text() = when (this) {
    SignInMessage.NO_ACCOUNT_ON_PHONE -> Res.string.account_no_google_account
    SignInMessage.UNAVAILABLE -> Res.string.account_unavailable
    SignInMessage.OFFLINE -> Res.string.account_offline
    SignInMessage.FAILED -> Res.string.account_failed
}

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(MemixSpacing.space4),
    verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    content = content,
)

@Composable
private fun Heading(text: String) = Text(text, MemixTheme.type.titleL, Modifier.semantics { heading() })

@Composable
internal fun AccountTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = MemixSize.navRowHeight), verticalAlignment = Alignment.CenterVertically) {
        IconButton(MemixIcons.ArrowBack, stringResource(Res.string.account_back_a11y), onBack, Modifier.padding(start = MemixSpacing.space1))
        Text(title, MemixTheme.type.title, Modifier.weight(1f).padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space2).semantics { heading() })
    }
}
