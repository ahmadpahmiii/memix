package app.memix.feature.templates

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.template.UseWebPictureUseCase
import app.memix.core.domain.template.WebPictureResult
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

enum class BrowsePage { OPENING, SHOWN, FAILED }

/** Why the last "Use this picture" gave no meme. */
enum class BrowseMessage { NONE_OPEN, OFFLINE, NOT_USABLE, NO_SPACE }

@Immutable
data class BrowseUiState(
    val page: BrowsePage = BrowsePage.OPENING,
    /** The picture is on its way. */
    val getting: Boolean = false,
    val message: BrowseMessage? = null,
)

sealed interface BrowseIntent {
    data object PageShown : BrowseIntent
    data object PageFailed : BrowseIntent
    data object Retry : BrowseIntent

    /** "Use this picture" was tapped; [found] is what the page answered. */
    data class Use(val found: String?) : BrowseIntent
}

/** The picture search inside Memix (spec L-35): whether its page is there, and the picture on its way to the editor. */
class BrowseViewModel(private val useWebPicture: UseWebPictureUseCase) : MemixViewModel<BrowseUiState, BrowseIntent>(BrowseUiState()) {
    private val mutableOpened = Channel<String>(Channel.BUFFERED)

    /** The new photo draft, for its editor. */
    val opened: Flow<String> = mutableOpened.receiveAsFlow()

    override fun onIntent(intent: BrowseIntent) {
        when (intent) {
            // The browser's own error page also counts as a page to it.
            BrowseIntent.PageShown -> if (state.value.page == BrowsePage.OPENING) updateState { it.copy(page = BrowsePage.SHOWN) }
            BrowseIntent.PageFailed -> updateState { it.copy(page = BrowsePage.FAILED) }
            BrowseIntent.Retry -> updateState { it.copy(page = BrowsePage.OPENING, message = null) }
            is BrowseIntent.Use -> use(intent.found)
        }
    }

    private fun use(found: String?) {
        if (state.value.getting) return
        updateState { it.copy(getting = true, message = null) }
        viewModelScope.launch {
            val message = when (val result = useWebPicture(found)) {
                // The button stays busy: the editor is on its way in.
                is WebPictureResult.Ready -> return@launch mutableOpened.send(result.projectId)
                WebPictureResult.NoneOpen -> BrowseMessage.NONE_OPEN
                WebPictureResult.Offline -> BrowseMessage.OFFLINE
                WebPictureResult.NotUsable -> BrowseMessage.NOT_USABLE
                WebPictureResult.NoSpace -> BrowseMessage.NO_SPACE
            }
            updateState { it.copy(getting = false, message = message) }
        }
    }
}
