@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import app.memix.core.domain.photo.PictureClipboard
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPasteboardOptionExpirationDate
import platform.UIKit.UIPasteboardOptionLocalOnly

/**
 * The one door to `UIPasteboard`. [putData] is also the seam of the WhatsApp sticker hand-off (P7-09a): WhatsApp reads a pack from a pasteboard item of its
 * own type, which the encoders will write here with a short [expiresInSeconds], then open `whatsapp://stickerPack`.
 */
internal object IosPasteboard {
    /** Empties the pasteboard: a hand-off that didn't happen must not leave its payload (a whole sticker pack) there. */
    fun clear() {
        UIPasteboard.generalPasteboard.setItems(emptyList<Map<Any?, Any>>(), emptyMap<Any?, Any>())
    }

    /** Replaces the pasteboard with one item holding [data] under [typeIdentifier]. [localOnly] keeps it off Universal Clipboard. */
    fun putData(typeIdentifier: String, data: NSData, expiresInSeconds: Double? = null, localOnly: Boolean = true) {
        val options = buildMap<Any?, Any> {
            put(UIPasteboardOptionLocalOnly, localOnly)
            expiresInSeconds?.let { put(UIPasteboardOptionExpirationDate, NSDate.dateWithTimeIntervalSinceNow(it)) }
        }
        UIPasteboard.generalPasteboard.setItems(listOf(mapOf(typeIdentifier to data)), options)
    }
}

/** Copies a picture as image data, so a chat app pastes the file itself (PNG keeps a cut-out's transparency). */
internal class IosPictureClipboard : PictureClipboard {
    // iOS 16 asks the user before another app pastes, but says nothing when Memix copies, so Memix shows its own toast.
    override val confirmsCopyItself: Boolean = false

    override fun copyPicture(path: String, mimeType: String): Boolean {
        val data = NSData.dataWithContentsOfURL(NSURL.fileURLWithPath(path)) ?: return false
        IosPasteboard.putData(if (mimeType == "image/png") "public.png" else "public.jpeg", data)
        return true
    }
}
