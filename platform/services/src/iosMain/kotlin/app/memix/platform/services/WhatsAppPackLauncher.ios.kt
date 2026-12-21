package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import app.memix.core.domain.stickerpack.WhatsAppCheck
import app.memix.core.domain.stickerpack.WhatsAppStickers
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification

/**
 * Whether WhatsApp sticker packs are offered on iOS. **Off until the owner's P7-09b test passes** (a pack made in Memix reaches WhatsApp's add screen and is added): the hand-off
 * below follows WhatsApp's official iOS documentation (see [WhatsAppStickerPayload]) but has never run on a phone. While it is false the Stickers sheet shows no WhatsApp row and
 * nothing here is reached. A build constant for the reason the share row's is ([WHATSAPP_ROUTE_PASSED_TEST] in `IosSharer`): the answer is the same for every phone.
 */
internal const val WHATSAPP_PACKS_PASSED_TEST = false

private const val WHATSAPP_URL = "whatsapp://"
private const val WHATSAPP_STICKER_URL = "whatsapp://stickerPack"

/**
 * WhatsApp's iOS sticker hand-off (spec docs/ux/specs/P2-09-whatsapp-sticker-pack.md, P7 adaptations): the pack goes on the pasteboard in WhatsApp's own type and
 * `whatsapp://stickerPack` opens WhatsApp's add screen. iOS has no way to ask WhatsApp whether the pack was added and no result code, so coming back to Memix is all that
 * is known: [returned] is called when the app becomes active again, and the pack counts as added for [WhatsAppStickers.check] from then on (an optimistic reading; the
 * user may have tapped Cancel in WhatsApp, which Memix can't see).
 */
@Composable
actual fun rememberWhatsAppPackLauncher(onReturned: () -> Unit): WhatsAppPackLauncher {
    val scope = rememberCoroutineScope()
    val currentOnReturned by rememberUpdatedState(onReturned)
    val launcher = remember(scope) { IosWhatsAppPackLauncher(scope) { currentOnReturned() } }
    DisposableEffect(launcher) { onDispose { launcher.dispose() } }
    return launcher
}

/** Which packs were handed to WhatsApp in this run, for [IosWhatsAppStickers.check]. Main thread. */
internal object WhatsAppHandOffs {
    val packIds = mutableSetOf<String>()

    fun canOpenWhatsApp(): Boolean = NSURL.URLWithString(WHATSAPP_URL)?.let { UIApplication.sharedApplication.canOpenURL(it) } == true
}

@OptIn(ExperimentalForeignApi::class)
internal class IosWhatsAppPackLauncher(private val scope: CoroutineScope, private val onReturned: () -> Unit) : WhatsAppPackLauncher {
    private var observer: Any? = null

    // True when WhatsApp can be opened; the pack is read and sent from here on, and a pack that can't be sent ends like a return (the caller then says it wasn't added).
    override fun launch(packId: String, packName: String): Boolean {
        if (!WhatsAppHandOffs.canOpenWhatsApp()) return false
        scope.launch {
            // Reading and encoding a full pack is a few megabytes: off the main thread. The pasteboard and the URL are the main thread's.
            val payload = withContext(Dispatchers.Default) { WhatsAppStickerPayload.of(packId) }
            if (payload == null) return@launch onReturned()
            IosPasteboard.putData(WhatsAppStickerPayload.PASTEBOARD_TYPE, payload, WhatsAppStickerPayload.EXPIRES_IN_SECONDS)
            listenForReturn()
            // Counted as handed over before the URL opens, because the return can come before the completion handler; taken back when WhatsApp didn't open.
            WhatsAppHandOffs.packIds += packId
            if (!openWhatsApp()) {
                WhatsAppHandOffs.packIds -= packId
                stopListening()
                // The pack is not meant for anything else on the phone: don't leave it on the pasteboard.
                IosPasteboard.clear()
                onReturned()
            }
        }
        return true
    }

    fun dispose() = stopListening()

    private fun listenForReturn() {
        stopListening()
        observer = NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) {
            stopListening()
            onReturned()
        }
    }

    private fun stopListening() {
        observer?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observer = null
    }

    private suspend fun openWhatsApp(): Boolean {
        val url = NSURL.URLWithString(WHATSAPP_STICKER_URL) ?: return false
        return suspendCancellableCoroutine { continuation ->
            UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>()) { opened -> continuation.resume(opened) }
        }
    }
}

internal class IosWhatsAppStickers : WhatsAppStickers {
    override val isSupported: Boolean = WHATSAPP_PACKS_PASSED_TEST

    // Before the hand-off a pack is "not added" (the screen then opens WhatsApp); after it, coming back counts as added (see the launcher's note).
    override suspend fun check(packId: String): WhatsAppCheck = withContext(Dispatchers.Main) {
        when {
            !WhatsAppHandOffs.canOpenWhatsApp() -> WhatsAppCheck.NOT_INSTALLED
            packId in WhatsAppHandOffs.packIds -> WhatsAppCheck.ADDED
            else -> WhatsAppCheck.NOT_ADDED
        }
    }
}
