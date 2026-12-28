package app.memix.platform.services

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.memix.core.domain.template.PictureSearchPage
import app.memix.core.domain.template.WebStep
import org.json.JSONTokener

@Composable
actual fun WebPage(address: String, control: WebPageControl, rules: PictureSearchPage, onEvent: (WebPageEvent) -> Unit, modifier: Modifier) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val client = PageClient(rules) { currentOnEvent(it) }
    AndroidView(
        factory = { context ->
            try {
                pageView(context, client).also { view ->
                    control.goBackInPage = { view.canGoBack().also { if (it) view.goBack() } }
                    control.runScript = { script, onAnswer -> view.evaluateJavascript(script) { onAnswer(it.asText()) } }
                    view.loadUrl(address)
                }
            } catch (e: RuntimeException) {
                // Android's own web view is switched off, missing or being updated. Told after this frame: a screen can't change while it is built.
                View(context).apply { post { currentOnEvent(WebPageEvent.Unavailable) } }
            }
        },
        modifier = modifier,
        onRelease = { view ->
            control.detach()
            (view as? WebView)?.destroy()
        },
    )
}

// The page is Google's own and doesn't open without JavaScript; nothing of the app is handed to it.
@SuppressLint("SetJavaScriptEnabled")
private fun pageView(context: Context, client: PageClient) = WebView(context).apply {
    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.setGeolocationEnabled(false)
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
    webViewClient = client
}

private class PageClient(private val rules: PictureSearchPage, private val onEvent: (WebPageEvent) -> Unit) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        // A frame inside the page may show what it likes, but not start another app.
        if (!request.isForMainFrame) return request.url.scheme !in FRAME_SCHEMES
        when (val step = rules.stepTo(url)) {
            WebStep.Stay -> return false
            is WebStep.Go -> view.loadUrl(step.url)
            is WebStep.Leave -> onEvent(WebPageEvent.Leave(step.url))
            WebStep.Ignore -> Unit
        }
        return true
    }

    override fun onPageCommitVisible(view: WebView, url: String) = arrived(view, url, isSamePage = false)

    // Opening a picture changes the address without a new page.
    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        if (view.progress == LOADED) arrived(view, url, isSamePage = true)
    }

    private fun arrived(view: WebView, url: String, isSamePage: Boolean) {
        when (val step = rules.arrivedAt(url, isSamePage)) {
            WebStep.Stay -> onEvent(WebPageEvent.Shown(url))
            is WebStep.Go -> view.evaluateJavascript(PictureSearchPage.replaceWith(step.url), null)
            is WebStep.Leave -> {
                onEvent(WebPageEvent.Leave(step.url))
                if (view.canGoBack()) view.goBack() else onEvent(WebPageEvent.Failed)
            }
            WebStep.Ignore -> Unit
        }
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) onEvent(WebPageEvent.Failed)
    }

    // Without this, Android closes the whole app when the page runs out of memory.
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onEvent(WebPageEvent.Failed)
        return true
    }

    private companion object {
        const val LOADED = 100
        val FRAME_SCHEMES = setOf("https", "http", "about", "data", "blob")
    }
}

/** The answer comes as JSON: a text in quotes, or null. */
private fun String?.asText(): String? = this?.let { runCatching { JSONTokener(it).nextValue() as? String }.getOrNull() }
