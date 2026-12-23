package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.memix.core.model.project.MediaOrigin
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerConfigurationAssetRepresentationModeCurrent
import platform.PhotosUI.PHPickerConfigurationSelectionOrdered
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.darwin.NSObject

/**
 * PHPicker (iOS 14+) in its own process: no permission and no Info.plist key, and Memix only ever sees what the user picks (the same promise as
 * Android's photo picker). The picked files are staged in the temporary folder before [onPicked] runs (see [StagedPicks]), so the origins it gets
 * are `file://` URLs `IosMediaFiles` copies from. Picks come back in tap order (`ordered` selection).
 */
@Composable
actual fun rememberMediaPickerLauncher(maxItems: Int, media: PickerMedia, onPicked: (List<MediaOrigin>) -> Unit): MediaPickerLauncher {
    val latestOnPicked by rememberUpdatedState(onPicked)
    return remember(maxItems, media) { IosMediaPicker(maxItems, media) { latestOnPicked(it) } }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosMediaPicker(
    private val maxItems: Int,
    private val media: PickerMedia,
    private val onPicked: (List<MediaOrigin>) -> Unit,
) : MediaPickerLauncher {
    // UIKit keeps its delegate weakly, so the picker's own delegate is held here for as long as the picker can call it.
    private var delegate: PickerDelegate? = null
    private var shownPicker: PHPickerViewController? = null

    override fun launch(): Boolean {
        // Busy only while the picker is really on screen: if it was never presented or was dismissed without a callback, a new tap starts over.
        if (delegate != null && shownPicker?.presentingViewController != null) return true
        val presenter = topViewController() ?: return false
        StagedPicks.deleteOldFilesInBackground()
        val configuration = PHPickerConfiguration().apply {
            selectionLimit = maxItems.toLong()
            filter = filterFor(media)
            selection = PHPickerConfigurationSelectionOrdered
            // The file as it is in the library (HEVC video, HEIC photo): no transcode wait. AVFoundation and ImageIO read both.
            preferredAssetRepresentationMode = PHPickerConfigurationAssetRepresentationModeCurrent
        }
        val picker = PHPickerViewController(configuration)
        val pickerDelegate = PickerDelegate { results ->
            delegate = null
            onPicked(results)
        }
        delegate = pickerDelegate
        shownPicker = picker
        picker.delegate = pickerDelegate
        presenter.presentViewController(picker, animated = true) {
            if (picker.presentingViewController == null) delegate = null
        }
        return true
    }

    private fun filterFor(media: PickerMedia): PHPickerFilter = when (media) {
        PickerMedia.IMAGES_AND_VIDEOS -> PHPickerFilter.anyFilterMatchingSubfilters(listOf(PHPickerFilter.imagesFilter, PHPickerFilter.videosFilter))
        PickerMedia.IMAGES_ONLY -> PHPickerFilter.imagesFilter
        PickerMedia.VIDEOS_ONLY -> PHPickerFilter.videosFilter
    }
}

private class PickerDelegate(private val onFinished: (List<MediaOrigin>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        // Nothing is loaded here: the import screen shows at once and loads each item in pick order.
        val origins = didFinishPicking.filterIsInstance<PHPickerResult>().map { MediaOrigin.GalleryUri(PickedItems.register(it.itemProvider)) }
        onFinished(origins)
    }
}
