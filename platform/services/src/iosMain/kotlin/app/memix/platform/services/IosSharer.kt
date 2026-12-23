@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import app.memix.core.domain.share.ShareOpenResult
import app.memix.core.domain.share.ShareOption
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.Sharer
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentInteractionController

/**
 * Whether the WhatsApp tile is on the iOS share row. **Off until the owner's P7-08b test passes** (spec P7 adaptations, 4): WhatsApp has no documented
 * way to take a video from another app without its SDK, only the document hand-off below, which community reports say sometimes opens WhatsApp
 * without the file. A build constant, not Remote Config: the answer is the same for every phone and every build after the test, so there is nothing to
 * switch later, and a flag nobody can set wrongly is one less thing to ship. The test: tap the tile on a 15 s export; pass = WhatsApp's chat picker
 * opens with the video attached and playable.
 */
private const val WHATSAPP_ROUTE_PASSED_TEST = false

// Apple does not document this URL; it has opened the Photos app since iOS 13 and apps ship it, but it is an App Review risk (P7-08b notes).
private const val PHOTOS_URL = "photos-redirect://"
private const val WHATSAPP_PROBE_URL = "whatsapp://"
private const val WHATSAPP_VIDEO_UTI = "net.whatsapp.movie"
private const val WHATSAPP_VIDEO_EXTENSION = "wam"
private const val WHATSAPP_IMAGE_UTI = "net.whatsapp.image"
private const val WHATSAPP_IMAGE_EXTENSION = "wai"

/**
 * The iOS share row (decision 3A, spec P7 adaptations, 4): WhatsApp (behind [WHATSAPP_ROUTE_PASSED_TEST]), Photos and More. There is no Memix icon source
 * for another app on iOS, so no tile carries an icon. A [SharedFile.location] is a `file://` URL or an absolute path of the exported file; a location that
 * is a `ph://` item has been saved to Photos already by the export and is only opened. Every UIKit call runs on the main thread.
 */
internal class IosSharer : Sharer {
    // UIKit does not keep the document controller alive while its menu is open.
    private var openInController: UIDocumentInteractionController? = null

    override suspend fun installedTargets(mimeType: String, iconSizePx: Int): List<ShareOption> = withContext(Dispatchers.Main) {
        if (WHATSAPP_ROUTE_PASSED_TEST && canOpenWhatsApp()) listOf(ShareOption(ShareTarget.WHATSAPP)) else emptyList()
    }

    override suspend fun galleryTile(): ShareTarget? = ShareTarget.PHOTOS.takeUnless { PhotosSaver.isRefused() }

    override suspend fun requestGalleryAccess(): Boolean = PhotosSaver.requestAccess()

    override suspend fun saveToGallery(file: SharedFile): Boolean {
        val url = fileUrlOf(file.location) ?: return file.location.startsWith("ph://")
        return PhotosSaver.save(url, isVideo = file.mimeType.startsWith("video/"))
    }

    override suspend fun open(target: ShareTarget, file: SharedFile, chooserTitle: String): Boolean =
        openWithResult(target, file, chooserTitle) == ShareOpenResult.OPENED

    override suspend fun openWithResult(target: ShareTarget, file: SharedFile, chooserTitle: String): ShareOpenResult = withContext(Dispatchers.Main) {
        when (target) {
            ShareTarget.PHOTOS, ShareTarget.GALLERY -> openPhotos(file)
            ShareTarget.MORE -> resultOf(openShareSheet(file))
            ShareTarget.WHATSAPP -> resultOf(WHATSAPP_ROUTE_PASSED_TEST && openWhatsApp(file))
            ShareTarget.TIKTOK, ShareTarget.INSTAGRAM, ShareTarget.YOUTUBE_SHORTS -> ShareOpenResult.FAILED
        }
    }

    private fun resultOf(opened: Boolean) = if (opened) ShareOpenResult.OPENED else ShareOpenResult.FAILED

    // The Photos app has no link to one asset, so it opens where the user left it (Recents, where the new file is first). A file that the export has not
    // put in Photos yet is saved first.
    private suspend fun openPhotos(file: SharedFile): ShareOpenResult {
        val url = fileUrlOf(file.location)
        if (url != null && !PhotosSaver.save(url, isVideo = file.mimeType.startsWith("video/"))) return ShareOpenResult.SAVE_FAILED
        return resultOf(openUrl(PHOTOS_URL))
    }

    private fun openShareSheet(file: SharedFile): Boolean {
        val url = fileUrlOf(file.location) ?: return false
        val presenter = topViewController() ?: return false
        presenter.presentViewController(UIActivityViewController(activityItems = listOf(url), applicationActivities = null), animated = true, completion = null)
        return true
    }

    private fun canOpenWhatsApp(): Boolean = NSURL.URLWithString(WHATSAPP_PROBE_URL)?.let { UIApplication.sharedApplication.canOpenURL(it) } == true

    // WhatsApp takes a file of its own type through the "Open in" menu: a copy named .wam (video) or .wai (picture) with the matching UTI.
    private fun openWhatsApp(file: SharedFile): Boolean {
        val source = fileUrlOf(file.location) ?: return false
        val view = topViewController()?.view ?: return false
        val isVideo = file.mimeType.startsWith("video/")
        val copy = NSURL.fileURLWithPath("${NSTemporaryDirectory().trimEnd('/')}/memix-share.${if (isVideo) WHATSAPP_VIDEO_EXTENSION else WHATSAPP_IMAGE_EXTENSION}")
        NSFileManager.defaultManager.removeItemAtURL(copy, null)
        if (!NSFileManager.defaultManager.copyItemAtURL(source, toURL = copy, error = null)) return false
        val controller = UIDocumentInteractionController.interactionControllerWithURL(copy)
        controller.UTI = if (isVideo) WHATSAPP_VIDEO_UTI else WHATSAPP_IMAGE_UTI
        openInController = controller
        return controller.presentOpenInMenuFromRect(CGRectMake(0.0, 0.0, 1.0, 1.0), inView = view, animated = true)
    }

    private suspend fun openUrl(url: String): Boolean {
        val target = NSURL.URLWithString(url) ?: return false
        return suspendCancellableCoroutine { continuation ->
            UIApplication.sharedApplication.openURL(target, options = emptyMap<Any?, Any>()) { opened -> continuation.resume(opened) }
        }
    }

    private fun fileUrlOf(location: String): NSURL? = when {
        location.startsWith("ph://") -> null
        location.startsWith("file:") -> NSURL.URLWithString(location)
        location.startsWith("/") -> NSURL.fileURLWithPath(location)
        else -> null
    }
}
