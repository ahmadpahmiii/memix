package app.memix.platform.services

import app.memix.core.model.project.MediaOrigin
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTType
import platform.darwin.NSObject

/**
 * The system document picker for one file of [types] (My sounds' audio import, the sticker "Add from your files"). It opens with `asCopy`, so the
 * system copies the file into the app's temporary folder and no security-scoped access is needed; the copy is moved to [StagedPicks] like a PHPicker pick.
 * The result is a `file://` origin, or null when nothing was picked.
 */
internal class IosDocumentPicker(private val types: List<UTType>, private val onPicked: (MediaOrigin?) -> Unit) {
    // UIKit keeps its delegate weakly, so it is held here for as long as the picker can call it.
    private var delegate: DocumentDelegate? = null
    private var shownPicker: UIDocumentPickerViewController? = null

    fun launch(): Boolean {
        // Busy only while the picker is really on screen (see the photo picker).
        if (delegate != null && shownPicker?.presentingViewController != null) return true
        val presenter = topViewController() ?: return false
        StagedPicks.deleteOldFilesInBackground()
        val pickerDelegate = DocumentDelegate { origin ->
            delegate = null
            onPicked(origin)
        }
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)
        picker.allowsMultipleSelection = false
        delegate = pickerDelegate
        shownPicker = picker
        picker.delegate = pickerDelegate
        presenter.presentViewController(picker, animated = true) {
            if (picker.presentingViewController == null) delegate = null
        }
        return true
    }
}

private class DocumentDelegate(private val onFinished: (MediaOrigin?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val staged = (didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.let(StagedPicks::stage)
        onFinished(staged?.let { MediaOrigin.GalleryUri(it) })
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = onFinished(null)
}
