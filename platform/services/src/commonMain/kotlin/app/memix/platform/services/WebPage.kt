package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.domain.template.PictureSearchPage

/** What a [WebPage] tells its screen. */
sealed interface WebPageEvent {
    /** The page can be seen; [address] is where it is now, to open it there again after the phone was turned. */
    data class Shown(val address: String) : WebPageEvent

    /** The page didn't open, or the system stopped it. Take [WebPage] away; showing it again starts over. */
    data object Failed : WebPageEvent

    /** This phone has no web view (it can be switched off, or be updating). */
    data object Unavailable : WebPageEvent

    /** A tap that leads to another site, for the phone's browser. */
    data class Leave(val url: String) : WebPageEvent
}

/** What a screen asks of the [WebPage] it shows; does nothing while none is there. Use it from the main thread. */
class WebPageControl {
    internal var goBackInPage: () -> Boolean = { false }
    internal var runScript: (script: String, onAnswer: (String?) -> Unit) -> Unit = { _, onAnswer -> onAnswer(null) }

    /** One step back in the page's own history. False when it is at its start: Back then leaves the screen. */
    fun goBack(): Boolean = goBackInPage()

    /** The text [script] answers with, or null when the page couldn't run it. */
    fun run(script: String, onAnswer: (String?) -> Unit) = runScript(script, onAnswer)

    internal fun detach() {
        goBackInPage = { false }
        runScript = { _, onAnswer -> onAnswer(null) }
    }
}

/**
 * A web page inside the app (L-35), opened at [address]. [rules] are asked before the page goes anywhere and again where it arrived, so it only shows what the
 * screen is for. The page gets nothing from the phone: no files, no camera, no microphone, no place, no downloads, no new windows and no way to call the app.
 */
@Composable
expect fun WebPage(address: String, control: WebPageControl, rules: PictureSearchPage, onEvent: (WebPageEvent) -> Unit, modifier: Modifier = Modifier)
