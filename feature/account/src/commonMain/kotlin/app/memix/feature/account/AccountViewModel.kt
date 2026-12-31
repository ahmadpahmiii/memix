package app.memix.feature.account

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.account.MyAccountUseCase
import app.memix.core.domain.hub.HubProfile
import app.memix.core.domain.hub.HubProfileUseCase
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Who is signed in, how others see them (L-77), signing out and deleting the account (L-76). */
class AccountViewModel(private val myAccount: MyAccountUseCase, private val profiles: HubProfileUseCase) : MemixViewModel<AccountUiState, AccountIntent>(AccountUiState()) {
    private var job: Job? = null

    init {
        viewModelScope.launch {
            // The address stays drawn while the screen slides away.
            myAccount.observe().collect { account -> updateState { it.copy(email = account?.email ?: it.email, signedOut = account == null) } }
        }
        viewModelScope.launch { profiles.observeWithHub().collect { (profile, hasHub) -> updateState { it.copy(profile = profile, showsProfile = hasHub) } } }
        viewModelScope.launch { profiles.refresh() }
    }

    override fun onIntent(intent: AccountIntent) = when (intent) {
        AccountIntent.SignOut -> start { myAccount.signOut() }
        AccountIntent.AskDelete -> updateState { it.copy(confirming = true, message = null) }
        AccountIntent.Cancel -> updateState { if (it.deleting) it else it.copy(confirming = false) }
        AccountIntent.Delete -> start { delete() }
    }

    private suspend fun delete() {
        updateState { it.copy(deleting = true) }
        val message = when (val result = myAccount.delete()) {
            is Outcome.Success -> null
            is Outcome.Failure -> when (result.error) {
                AppError.Offline -> AccountMessage.OFFLINE
                // The server doesn't know the session: signed out elsewhere, or an earlier try did delete the account and its answer got lost.
                AppError.NotAllowed -> AccountMessage.SIGNED_OUT
                else -> AccountMessage.FAILED
            }
        }
        updateState { it.copy(deleting = false, confirming = false, message = message) }
    }

    private fun start(step: suspend () -> Unit) {
        if (job?.isActive != true) job = viewModelScope.launch { step() }
    }
}

enum class AccountMessage { OFFLINE, SIGNED_OUT, FAILED }

@Immutable
data class AccountUiState(
    val email: String = "",
    val profile: HubProfile? = null,
    /** Only where there is a hub to be seen in. */
    val showsProfile: Boolean = false,
    val signedOut: Boolean = false,
    val confirming: Boolean = false,
    val deleting: Boolean = false,
    val message: AccountMessage? = null,
) {
    /** Nothing left to show or to say. */
    val isOver: Boolean get() = signedOut && !deleting && message == null
}

sealed interface AccountIntent {
    data object SignOut : AccountIntent
    data object AskDelete : AccountIntent
    data object Cancel : AccountIntent
    data object Delete : AccountIntent
}
