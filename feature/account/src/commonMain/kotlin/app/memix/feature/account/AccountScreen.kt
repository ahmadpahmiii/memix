package app.memix.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Sheet
import app.memix.core.ui.person.ProfileRow
import memix.feature.account.generated.resources.Res
import memix.feature.account.generated.resources.account_cancel
import memix.feature.account.generated.resources.account_delete
import memix.feature.account.generated.resources.account_delete_body
import memix.feature.account.generated.resources.account_delete_failed
import memix.feature.account.generated.resources.account_delete_kept
import memix.feature.account.generated.resources.account_delete_title
import memix.feature.account.generated.resources.account_deleting
import memix.feature.account.generated.resources.account_offline
import memix.feature.account.generated.resources.account_sign_out
import memix.feature.account.generated.resources.account_signed_in_as
import memix.feature.account.generated.resources.account_signed_out
import memix.feature.account.generated.resources.account_title
import org.jetbrains.compose.resources.stringResource

/** Your account (spec L-76), from About while somebody is signed in. Google Play asks for deleting it inside the app. */
@Composable
fun AccountScreen(state: AccountUiState, onIntent: (AccountIntent) -> Unit, onOpenProfile: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(state.isOver) { if (state.isOver) onClose() }
    Box(modifier.fillMaxSize().background(MemixColors.canvas)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            AccountTopBar(stringResource(Res.string.account_title), onClose)
            Page {
                if (!state.signedOut) {
                    Text(stringResource(Res.string.account_signed_in_as), MemixTheme.type.label, color = MemixColors.textSecondary)
                    Text(state.email, MemixTheme.type.bodyStrong)
                    if (state.showsProfile) {
                        val profile = state.profile
                        ProfileRow(profile?.person?.username, profile?.photoUrl, isWaiting = profile?.isWaiting == true, wasRefused = profile?.refused == true, onOpenProfile)
                    }
                    Button(stringResource(Res.string.account_sign_out), { onIntent(AccountIntent.SignOut) }, Modifier.fillMaxWidth())
                    Button(stringResource(Res.string.account_delete), { onIntent(AccountIntent.AskDelete) }, Modifier.fillMaxWidth(), ButtonVariant.Ghost)
                }
                state.message?.let { Text(stringResource(it.text()), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        }
        Sheet(state.confirming, { onIntent(AccountIntent.Cancel) }, stringResource(Res.string.account_delete_title)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
                Text(stringResource(Res.string.account_delete_body), MemixTheme.type.body, color = MemixColors.textSecondary)
                Text(stringResource(Res.string.account_delete_kept), MemixTheme.type.body, color = MemixColors.textSecondary)
                Button(stringResource(if (state.deleting) Res.string.account_deleting else Res.string.account_delete), { onIntent(AccountIntent.Delete) }, Modifier.fillMaxWidth(), ButtonVariant.Danger, busy = state.deleting)
                Button(stringResource(Res.string.account_cancel), { onIntent(AccountIntent.Cancel) }, Modifier.fillMaxWidth(), ButtonVariant.Ghost)
            }
        }
    }
}

private fun AccountMessage.text() = when (this) {
    AccountMessage.OFFLINE -> Res.string.account_offline
    AccountMessage.SIGNED_OUT -> Res.string.account_signed_out
    AccountMessage.FAILED -> Res.string.account_delete_failed
}
