package app.memix.feature.templates

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.community.MadeTemplate
import app.memix.core.domain.community.MakeTemplateUseCase
import app.memix.core.domain.community.ShareTemplateUseCase
import app.memix.core.domain.community.TemplateToShare
import app.memix.core.model.template.TemplateKind
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Share as a template (spec L-23-fast-memes.md → L-27): makes a template of the meme [projectId], shows what others will get, and sends it once the person agreed. */
class ShareTemplateViewModel(
    private val projectId: String,
    private val makeTemplate: MakeTemplateUseCase,
    private val shareTemplate: ShareTemplateUseCase,
    private val decodeDispatcher: CoroutineDispatcher,
) : MemixViewModel<ShareTemplateUiState, ShareTemplateIntent>(ShareTemplateUiState()) {
    private var made: TemplateToShare? = null
    private var job: Job? = null

    init {
        make()
    }

    override fun onIntent(intent: ShareTemplateIntent) {
        when (intent) {
            ShareTemplateIntent.TryAgain -> make()
            is ShareTemplateIntent.Agreed -> if (!state.value.sending) updateState { it.copy(agreed = intent.agreed, message = null) }
            is ShareTemplateIntent.Send -> send(intent.title, intent.language)
        }
    }

    private fun make() {
        if (job?.isActive == true) return
        updateState { it.copy(status = ShareTemplateStatus.MAKING) }
        job = viewModelScope.launch {
            when (val result = makeTemplate(projectId)) {
                is MadeTemplate.Made -> show(result.template)
                MadeTemplate.NoWords -> updateState { it.copy(status = ShareTemplateStatus.NO_WORDS) }
                MadeTemplate.Failed -> updateState { it.copy(status = ShareTemplateStatus.FAILED) }
            }
        }
    }

    private suspend fun show(template: TemplateToShare) {
        val poster = withContext(decodeDispatcher) { runCatching { template.posterJpeg.decodeToImageBitmap() }.getOrNull() }
            ?: return updateState { it.copy(status = ShareTemplateStatus.FAILED) }
        made = template
        val words = if (template.kind == TemplateKind.VIDEO_PRESET) template.spec.captionSlots.flatMap { it.sample.values } else emptyList()
        updateState { it.copy(status = ShareTemplateStatus.READY, poster = poster, kind = template.kind, words = words) }
    }

    private fun send(title: String, language: String) {
        val template = made ?: return
        val form = state.value
        if (form.sending || form.status != ShareTemplateStatus.READY) return
        if (title.isBlank()) return say(ShareTemplateMessage.NEEDS_NAME)
        if (!form.agreed) return say(ShareTemplateMessage.NEEDS_CONSENT)
        updateState { it.copy(sending = true, message = null) }
        job = viewModelScope.launch {
            val result = shareTemplate(template, title, language)
            updateState { it.copy(sending = false) }
            when (result) {
                CommunityShareResult.SENT -> updateState { it.copy(status = ShareTemplateStatus.SENT) }
                CommunityShareResult.OFFLINE -> say(ShareTemplateMessage.OFFLINE)
                CommunityShareResult.LIMIT -> say(ShareTemplateMessage.LIMIT)
                // The app asks to sign in again in this form's place (L-76).
                CommunityShareResult.SIGN_IN -> Unit
                CommunityShareResult.FAILED -> say(ShareTemplateMessage.FAILED)
            }
        }
    }

    private fun say(message: ShareTemplateMessage) = updateState { it.copy(message = message, messageCount = it.messageCount + 1) }
}

enum class ShareTemplateStatus { MAKING, READY, NO_WORDS, FAILED, SENT }

enum class ShareTemplateMessage { NEEDS_NAME, NEEDS_CONSENT, OFFLINE, LIMIT, FAILED }

@Immutable
data class ShareTemplateUiState(
    val status: ShareTemplateStatus = ShareTemplateStatus.MAKING,
    /** Exactly the picture that is sent. */
    val poster: ImageBitmap? = null,
    val kind: TemplateKind = TemplateKind.PHOTO_TEMPLATE,
    /** Every text a video's recipe sends: its [poster] shows only the ones on screen at the end. Empty for a photo. */
    val words: List<String> = emptyList(),
    val agreed: Boolean = false,
    val sending: Boolean = false,
    val message: ShareTemplateMessage? = null,
    /** Counts every message shown, so the same one twice in a row moves the focus again. */
    val messageCount: Int = 0,
)

sealed interface ShareTemplateIntent {
    data object TryAgain : ShareTemplateIntent
    data class Agreed(val agreed: Boolean) : ShareTemplateIntent
    data class Send(val title: String, val language: String) : ShareTemplateIntent
}
