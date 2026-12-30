package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.domain.hub.HubName
import app.memix.core.domain.hub.HubPostToSend
import app.memix.core.domain.hub.MadeHubPost
import app.memix.core.domain.hub.PostToHubUseCase
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PostToHubStatus { MAKING, ASK_AGE, TOO_YOUNG, READY, FROM_THE_WEB, FAILED, SENT }

enum class PostToHubMessage { NEEDS_CONSENT, OFFLINE, LIMIT, FAILED }

@Immutable
data class PostToHubUiState(
    val status: PostToHubStatus = PostToHubStatus.MAKING,
    val wrongYear: Boolean = false,
    /** Exactly the picture that is sent. */
    val picture: ImageBitmap? = null,
    val name: HubName? = null,
    val allowsVersions: Boolean = true,
    val agreed: Boolean = false,
    val sending: Boolean = false,
    val message: PostToHubMessage? = null,
    /** Counts every message shown, so the same one twice in a row is brought into view again. */
    val messageCount: Int = 0,
)

sealed interface PostToHubIntent {
    data object TryAgain : PostToHubIntent
    data class BirthYear(val typed: String) : PostToHubIntent
    data object AnotherName : PostToHubIntent
    data class AllowVersions(val allow: Boolean) : PostToHubIntent
    data class Agreed(val agreed: Boolean) : PostToHubIntent
    data class Send(val language: String) : PostToHubIntent
}

/** Post to Memix (spec L-73 → Post): shows the meme [projectId] as others will see it, and sends it once the person agreed. */
class PostToHubViewModel(
    private val projectId: String,
    private val postToHub: PostToHubUseCase,
    private val age: HubAgeUseCase,
    private val decodeDispatcher: CoroutineDispatcher,
) : MemixViewModel<PostToHubUiState, PostToHubIntent>(PostToHubUiState()) {
    private var made: HubPostToSend? = null
    private var job: Job? = null

    init {
        start()
    }

    override fun onIntent(intent: PostToHubIntent) {
        when (intent) {
            PostToHubIntent.TryAgain -> start()
            is PostToHubIntent.BirthYear -> birthYear(intent.typed)
            PostToHubIntent.AnotherName -> change { it.copy(name = HubName.random()) }
            is PostToHubIntent.AllowVersions -> change { it.copy(allowsVersions = intent.allow) }
            is PostToHubIntent.Agreed -> change { it.copy(agreed = intent.agreed, message = null) }
            is PostToHubIntent.Send -> send(intent.language)
        }
    }

    private fun change(transform: (PostToHubUiState) -> PostToHubUiState) = updateState { if (it.sending) it else transform(it) }

    private fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch { goOn(age.mayTakePart()) }
    }

    private fun birthYear(typed: String) {
        viewModelScope.launch {
            val may = typed.trim().toIntOrNull()?.let { age.answer(it) } ?: return@launch updateState { it.copy(wrongYear = true) }
            goOn(may)
        }
    }

    private suspend fun goOn(mayPost: Boolean?) {
        when (mayPost) {
            null -> return updateState { it.copy(status = PostToHubStatus.ASK_AGE) }
            false -> return updateState { it.copy(status = PostToHubStatus.TOO_YOUNG) }
            true -> updateState { it.copy(status = PostToHubStatus.MAKING) }
        }
        when (val result = postToHub.make(projectId)) {
            is MadeHubPost.Made -> show(result.meme)
            MadeHubPost.FromTheWeb -> updateState { it.copy(status = PostToHubStatus.FROM_THE_WEB) }
            MadeHubPost.Failed -> updateState { it.copy(status = PostToHubStatus.FAILED) }
        }
    }

    private suspend fun show(meme: HubPostToSend) {
        val picture = withContext(decodeDispatcher) { runCatching { meme.pictureJpeg.decodeToImageBitmap() }.getOrNull() }
            ?: return updateState { it.copy(status = PostToHubStatus.FAILED) }
        made = meme
        val name = postToHub.name()
        updateState { it.copy(status = PostToHubStatus.READY, picture = picture, name = name) }
    }

    private fun send(language: String) {
        val form = state.value
        val meme = made ?: return
        val name = form.name ?: return
        if (form.sending || form.status != PostToHubStatus.READY) return
        if (!form.agreed) return say(PostToHubMessage.NEEDS_CONSENT)
        updateState { it.copy(sending = true, message = null) }
        job = viewModelScope.launch {
            val result = postToHub.send(meme, name, language, form.allowsVersions)
            updateState { it.copy(sending = false) }
            when (result) {
                CommunityShareResult.SENT -> updateState { it.copy(status = PostToHubStatus.SENT) }
                CommunityShareResult.OFFLINE -> say(PostToHubMessage.OFFLINE)
                CommunityShareResult.LIMIT -> say(PostToHubMessage.LIMIT)
                CommunityShareResult.FAILED -> say(PostToHubMessage.FAILED)
            }
        }
    }

    private fun say(message: PostToHubMessage) = updateState { it.copy(message = message, messageCount = it.messageCount + 1) }
}
