package app.memix.feature.home

import androidx.lifecycle.viewModelScope
import app.memix.core.domain.RefreshAppConfigUseCase
import app.memix.core.domain.RequiredUpdateUseCase
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.launch

/** [storePage] is where to update while this version may not be used any more (P6-17), else null. */
data class UpdateGateUiState(val storePage: String? = null)

sealed interface UpdateGateIntent {
    /** The app came to the front. */
    data object AppStarted : UpdateGateIntent
}

/** Keeps the app's Remote Config values fresh and says when they ask for a newer version. */
class UpdateGateViewModel(private val refreshAppConfig: RefreshAppConfigUseCase, private val requiredUpdate: RequiredUpdateUseCase) :
    MemixViewModel<UpdateGateUiState, UpdateGateIntent>(UpdateGateUiState()) {

    override fun onIntent(intent: UpdateGateIntent) = when (intent) {
        UpdateGateIntent.AppStarted -> checkForUpdate()
    }

    private fun checkForUpdate() {
        viewModelScope.launch {
            // First what the phone remembers: at once, and without internet.
            showWhatIsRequired()
            refreshAppConfig()
            showWhatIsRequired()
        }
    }

    private suspend fun showWhatIsRequired() {
        val storePage = requiredUpdate()
        updateState { it.copy(storePage = storePage) }
    }
}
