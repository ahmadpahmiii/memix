package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import app.memix.core.domain.template.PictureSearchPage
import app.memix.core.domain.template.WebStep
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLErrorCancelled
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLRequest
import platform.WebKit.WKFrameInfo
import platform.WebKit.WKMediaCaptureType
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationTypeBackForward
import platform.WebKit.WKPermissionDecision
import platform.WebKit.WKSecurityOrigin
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKUserScript
import platform.WebKit.WKUserScriptInjectionTime
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun WebPage(address: String, control: WebPageControl, rules: PictureSearchPage, onEvent: (WebPageEvent) -> Unit, modifier: Modifier) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    // Held here: the web view keeps only weak references to its delegates.
    val delegate = remember { PageDelegate(rules) { currentOnEvent(it) } }
    UIKitView(
        factory = {
            pageView(delegate).also { view ->
                control.goBackInPage = { view.canGoBack.also { if (it) view.goBack() } }
                control.runScript = { script, onAnswer -> view.evaluateJavaScript(script) { answer, _ -> onAnswer(answer as? String) } }
                view.open(address)
            }
        },
        modifier = modifier,
        onRelease = { view ->
            control.detach()
            view.navigationDelegate = null
            view.UIDelegate = null
            view.stopLoading()
        },
        // The page takes every touch at once: it scrolls and zooms by itself.
        properties = UIKitInteropProperties(interactionMode = UIKitInteropInteractionMode.NonCooperative),
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun pageView(delegate: PageDelegate): WKWebView {
    // Nothing of a visit stays on the phone.
    val configuration = WKWebViewConfiguration().apply { websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore() }
    configuration.userContentController.addUserScript(WKUserScript(NO_FILES, WKUserScriptInjectionTime.WKUserScriptInjectionTimeAtDocumentStart, forMainFrameOnly = false))
    return WKWebView(CGRectMake(0.0, 0.0, 0.0, 0.0), configuration).apply {
        navigationDelegate = delegate
        UIDelegate = delegate
    }
}

/**
 * iOS opens its own photo and camera picker for a page's file button, and has no setting against it before 18.4. Memix has no use for the camera, so picking it
 * there would end the app. Android asks the app, which doesn't answer.
 *
 * shortcut: a file button in a closed shadow root gets through; answer `runOpenPanel` instead once iOS 18.4 is the oldest version we support.
 */
private const val NO_FILES = """
    document.addEventListener('click', function (event) { if (event.composedPath()[0].type === 'file') event.preventDefault(); }, true);
    ['click', 'showPicker'].forEach(function (name) {
        var original = HTMLInputElement.prototype[name];
        HTMLInputElement.prototype[name] = function () { if (this.type !== 'file') return original.call(this); };
    });
"""

private fun WKWebView.open(address: String) {
    NSURL.URLWithString(address)?.let { loadRequest(NSURLRequest.requestWithURL(it)) }
}

private class PageDelegate(private val rules: PictureSearchPage, private val onEvent: (WebPageEvent) -> Unit) : NSObject(), WKNavigationDelegateProtocol, WKUIDelegateProtocol {
    override fun webView(webView: WKWebView, decidePolicyForNavigationAction: WKNavigationAction, decisionHandler: (WKNavigationActionPolicy) -> Unit) {
        val url = decidePolicyForNavigationAction.request.URL?.absoluteString.orEmpty()
        val frame = decidePolicyForNavigationAction.targetFrame
        val allowed = if (frame != null && !frame.mainFrame) {
            // A frame inside the page may show what it likes, but not start another app.
            FRAME_SCHEMES.any { url.startsWith(it) }
        } else {
            // A step back is corrected where it arrives: a corrected copy opened from here would be a new page, and Back would never get past it.
            decidePolicyForNavigationAction.navigationType == WKNavigationTypeBackForward || goTo(url, webView, newWindow = frame == null)
        }
        decisionHandler(if (allowed) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }

    /** Whether the page goes there itself. A link that asks for a new window opens in this one. */
    private fun goTo(url: String, webView: WKWebView, newWindow: Boolean): Boolean {
        when (val step = rules.stepTo(url)) {
            WebStep.Stay -> if (newWindow) webView.open(url) else return true
            is WebStep.Go -> webView.open(step.url)
            is WebStep.Leave -> onEvent(WebPageEvent.Leave(step.url))
            WebStep.Ignore -> Unit
        }
        return false
    }

    override fun webView(webView: WKWebView, didCommitNavigation: WKNavigation?) {
        val url = webView.URL?.absoluteString.orEmpty()
        when (val step = rules.arrivedAt(url, isSamePage = false)) {
            WebStep.Stay -> onEvent(WebPageEvent.Shown(url))
            is WebStep.Go -> webView.evaluateJavaScript(PictureSearchPage.replaceWith(step.url), completionHandler = null)
            is WebStep.Leave -> {
                onEvent(WebPageEvent.Leave(step.url))
                if (webView.canGoBack) webView.goBack() else onEvent(WebPageEvent.Failed)
            }
            WebStep.Ignore -> Unit
        }
    }

    // Without an answer iOS would ask the person, in Memix's name.
    override fun webView(
        webView: WKWebView,
        requestMediaCapturePermissionForOrigin: WKSecurityOrigin,
        initiatedByFrame: WKFrameInfo,
        type: WKMediaCaptureType,
        decisionHandler: (WKPermissionDecision) -> Unit,
    ) = decisionHandler(WKPermissionDecision.WKPermissionDecisionDeny)

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: NSError) = failed(withError)

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, didFailNavigation: WKNavigation?, withError: NSError) = failed(withError)

    override fun webViewWebContentProcessDidTerminate(webView: WKWebView) = onEvent(WebPageEvent.Failed)

    // A tap that was sent elsewhere, or that came before the page was there, also ends here; nothing went wrong then.
    private fun failed(error: NSError) {
        if (error.domain == NSURLErrorDomain && error.code != NSURLErrorCancelled) onEvent(WebPageEvent.Failed)
    }

    private companion object {
        val FRAME_SCHEMES = listOf("https:", "http:", "about:", "data:", "blob:")
    }
}
