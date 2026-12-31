package app.memix.feature.account

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.hub.HubProfile
import app.memix.core.domain.hub.HubProfileUseCase
import app.memix.core.domain.hub.SaveProfileResult
import app.memix.core.domain.hub.UsernameProblem
import app.memix.core.domain.hub.usernameProblem
import app.memix.core.model.project.MediaOrigin
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Choosing and changing the username and photo others see in the hub (L-77). */
class ProfileViewModel(private val profiles: HubProfileUseCase) : MemixViewModel<ProfileUiState, ProfileIntent>(ProfileUiState()) {
    private var job: Job? = null
    private var newPhoto: ByteArray? = null

    private val mutableSaved = Channel<Unit>(Channel.BUFFERED)

    /** The server took it. */
    val saved: Flow<Unit> = mutableSaved.receiveAsFlow()

    init {
        viewModelScope.launch { profiles.observe().collect { profile -> updateState { it.copy(isRead = true, profile = profile) } } }
        viewModelScope.launch { profiles.refresh() }
    }

    override fun onIntent(intent: ProfileIntent) = when (intent) {
        is ProfileIntent.PhotoPicked -> read(intent.origin)
        ProfileIntent.PickerUnavailable -> updateState { it.copy(message = ProfileMessage.PHOTO_FAILED) }
        ProfileIntent.RemovePhoto -> {
            newPhoto = null
            updateState { it.copy(photo = null, removesPhoto = true, message = null) }
        }
        is ProfileIntent.Save -> save(intent.username)
    }

    private fun read(origin: MediaOrigin) = start {
        val jpeg = profiles.readPhoto(origin)
        val photo = jpeg?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
        if (photo == null) return@start updateState { it.copy(message = ProfileMessage.PHOTO_FAILED) }
        newPhoto = jpeg
        updateState { it.copy(photo = photo, removesPhoto = false, message = null) }
    }

    private fun save(username: String) {
        when (usernameProblem(username)) {
            UsernameProblem.FORM -> return updateState { it.copy(message = ProfileMessage.WRONG_FORM) }
            UsernameProblem.NOT_ALLOWED -> return updateState { it.copy(message = ProfileMessage.NOT_ALLOWED) }
            null -> Unit
        }
        start {
            updateState { it.copy(saving = true, message = null) }
            val shown = state.value
            // Only a few changes are taken a day: leaving everything as it is isn't one.
            val isSame = username == shown.profile?.person?.username && newPhoto == null && !shown.removesPhoto
            val result = if (isSame) SaveProfileResult.SAVED else profiles.save(username, newPhoto, shown.removesPhoto)
            updateState { it.copy(saving = false, message = result.toMessage()) }
            if (result != SaveProfileResult.SAVED) return@start
            newPhoto = null
            updateState { it.copy(removesPhoto = false) }
            mutableSaved.send(Unit)
        }
    }

    // One at a time, so a photo isn't read while the last one is being sent.
    private fun start(step: suspend () -> Unit) {
        if (job?.isActive != true) job = viewModelScope.launch { step() }
    }

    private fun SaveProfileResult.toMessage(): ProfileMessage? = when (this) {
        // Signed out: the app asks to sign in again in this screen's place.
        SaveProfileResult.SAVED, SaveProfileResult.SIGN_IN -> null
        SaveProfileResult.TAKEN -> ProfileMessage.TAKEN
        SaveProfileResult.NOT_ALLOWED -> ProfileMessage.NOT_ALLOWED
        SaveProfileResult.LIMIT -> ProfileMessage.LIMIT
        SaveProfileResult.OFFLINE -> ProfileMessage.OFFLINE
        SaveProfileResult.FAILED -> ProfileMessage.FAILED
    }
}

enum class ProfileMessage { WRONG_FORM, NOT_ALLOWED, TAKEN, LIMIT, OFFLINE, PHOTO_FAILED, FAILED }

@Immutable
data class ProfileUiState(
    /** False for the blink it takes to read what is there. */
    val isRead: Boolean = false,
    val profile: HubProfile? = null,
    /** Picked and not sent yet; it stays after sending, because only this phone has it until the owner said yes. */
    val photo: ImageBitmap? = null,
    val removesPhoto: Boolean = false,
    val saving: Boolean = false,
    val message: ProfileMessage? = null,
) {
    val photoUrl: String? get() = profile?.photoUrl?.takeIf { !removesPhoto }
    val hasPhoto: Boolean get() = photo != null || photoUrl != null || (profile?.photoWaits == true && !removesPhoto)
}

sealed interface ProfileIntent {
    data class PhotoPicked(val origin: MediaOrigin) : ProfileIntent
    data object PickerUnavailable : ProfileIntent
    data object RemovePhoto : ProfileIntent
    data class Save(val username: String) : ProfileIntent
}
