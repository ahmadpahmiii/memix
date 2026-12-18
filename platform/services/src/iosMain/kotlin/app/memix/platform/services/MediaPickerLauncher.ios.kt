package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.memix.core.model.project.MediaOrigin
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSItemProvider
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerConfigurationAssetRepresentationModeCurrent
import platform.PhotosUI.PHPickerConfigurationSelectionOrdered
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeMovie
import platform.darwin.NSObject
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_group_create
import platform.darwin.dispatch_group_enter
import platform.darwin.dispatch_group_leave
import platform.darwin.dispatch_group_notify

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

    override fun launch(): Boolean {
        if (delegate != null) return true
        val presenter = topViewController() ?: return false
        StagedPicks.deleteOldFiles()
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
        picker.delegate = pickerDelegate
        presenter.presentViewController(picker, animated = true, completion = null)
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
        val providers = didFinishPicking.filterIsInstance<PHPickerResult>().map { it.itemProvider }
        if (providers.isEmpty()) return onFinished(emptyList())
        // The file handed to each load callback is deleted when the callback returns, so each is moved out inside it; the loads run side by side.
        val staged = arrayOfNulls<String>(providers.size)
        val allLoaded = dispatch_group_create()
        providers.forEachIndexed { index, provider ->
            dispatch_group_enter(allLoaded)
            provider.loadFile { url -> staged[index] = url?.let(StagedPicks::stage) ; dispatch_group_leave(allLoaded) }
        }
        dispatch_group_notify(allLoaded, dispatch_get_main_queue()) {
            onFinished(staged.map { MediaOrigin.GalleryUri(it ?: StagedPicks.unavailable()) })
        }
    }
}

private fun NSItemProvider.loadFile(onLoaded: (platform.Foundation.NSURL?) -> Unit) {
    val type = if (hasItemConformingToTypeIdentifier(UTTypeMovie.identifier)) UTTypeMovie else UTTypeImage
    loadFileRepresentationForTypeIdentifier(type.identifier) { url, _ -> onLoaded(url) }
}
