package app.memix.feature.account

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.account.SignInResult
import app.memix.core.domain.account.SignInStep
import app.memix.core.domain.account.SignInUseCase
import app.memix.core.domain.consent.GetAboutInfoUseCase
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What stands between somebody and posting a meme or sharing a template (L-76): the age question, then signing in. */
class SignInViewModel(
    private val signIn: SignInUseCase,
    private val age: HubAgeUseCase,
    private val getAboutInfo: GetAboutInfoUseCase,
) : MemixViewModel<SignInUiState, SignInIntent>(SignInUiState()) {
    private var job: Job? = null

    init {
        viewModelScope.launch { signIn.observeStep().collect { step -> updateState { it.copy(step = step) } } }
        viewModelScope.launch {
            val url = getAboutInfo().privacyPolicyUrl
            updateState { it.copy(privacyPolicyUrl = url) }
        }
    }

    override fun onIntent(intent: SignInIntent) = when (intent) {
        is SignInIntent.BirthYear -> answer(intent.text)
        SignInIntent.SignIn -> openGoogle()
    }

    private fun answer(text: String) {
        updateState { it.copy(wrongYear = false) }
        viewModelScope.launch {
            val allowed = text.toIntOrNull()?.let { age.answer(it) }
            updateState { it.copy(wrongYear = allowed == null) }
        }
    }

    private fun openGoogle() {
        if (job?.isActive == true) return
        updateState { it.copy(signingIn = true, message = null) }
        job = viewModelScope.launch {
            val result = signIn()
            updateState { it.copy(signingIn = false, message = result.toMessage()) }
        }
    }

    // Closing Google's window needs no words, and the other two change the step.
    private fun SignInResult.toMessage(): SignInMessage? = when (this) {
        SignInResult.SIGNED_IN, SignInResult.CLOSED, SignInResult.NEEDS_AGE -> null
        SignInResult.NO_ACCOUNT_ON_PHONE -> SignInMessage.NO_ACCOUNT_ON_PHONE
        SignInResult.UNAVAILABLE -> SignInMessage.UNAVAILABLE
        SignInResult.OFFLINE -> SignInMessage.OFFLINE
        SignInResult.FAILED -> SignInMessage.FAILED
    }
}

enum class SignInMessage { NO_ACCOUNT_ON_PHONE, UNAVAILABLE, OFFLINE, FAILED }

@Immutable
data class SignInUiState(
    /** Null for the blink it takes to read it. */
    val step: SignInStep? = null,
    val wrongYear: Boolean = false,
    val signingIn: Boolean = false,
    val message: SignInMessage? = null,
    /** Null until a policy is published. */
    val privacyPolicyUrl: String? = null,
)

sealed interface SignInIntent {
    data class BirthYear(val text: String) : SignInIntent
    data object SignIn : SignInIntent
}
