package app.memix.core.domain.photo

import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.SavedTo
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project

/** Save to the gallery, or put the picture on the clipboard (spec docs/ux/specs/P2-08-photo-export.md → Export sheet). */
enum class PhotoExportAction(val eventValue: String) {
    SAVE("save"),
    COPY("copy"),
}

/** What the sheet chose: the file [format], the JPG [quality] (ignored for PNG and GIF) and the canvas's shorter side in pixels (480 or 720 for a GIF). */
data class PhotoExportSettings(val format: PhotoExportFormat, val quality: Int, val shortSidePx: Int)

/** Where a rendered picture goes. */
enum class PhotoDestination {
    /** The gallery's "Memix" album: the user's saved pictures. */
    GALLERY,

    /** One file in the app's cache for the clipboard; the next start deletes it. */
    CLIPBOARD_FILE,

    /** The app's cache, for the debug export hook, whose owner steps pull the file with adb. */
    APP_CACHE,
}

/** One render: the [settings], where it goes, and whether the "Memix" mark is drawn (on for every export; only the debug hook turns it off). */
data class PhotoRenderRequest(val settings: PhotoExportSettings, val destination: PhotoDestination, val watermark: Boolean = true)

/**
 * A finished picture: a content URI in the gallery, or an absolute path in the app's cache. [savedTo] says where the picture went for the user: Android writes straight into
 * the gallery ([SavedTo.GALLERY], the default); iOS saves the finished file to Photos after the render ([SavedTo.PHOTOS], or [SavedTo.NOT_SAVED] when access is refused and
 * [SavedTo.SAVE_FAILED] when the save itself failed; the file is then only inside Memix) (spec P7-09-photo-exported-ios.md).
 */
data class RenderedPhoto(val location: String, val sizeBytes: Long, val pixelSize: PixelSize, val format: PhotoExportFormat, val savedTo: SavedTo = SavedTo.GALLERY)

/** What [PhotoRenderer.render] ends with. */
sealed interface PhotoRenderOutcome {
    data class Done(val photo: RenderedPhoto) : PhotoRenderOutcome

    data class Failed(val error: ExportError) : PhotoRenderOutcome
}

/**
 * Draws a photo project's scene at export size and writes the picture (spec P2-08). The scene is drawn by the one
 * scene-drawing function the editor uses, so the file equals what the user saw, plus the mark drawn last.
 */
interface PhotoRenderer {
    /**
     * Renders [project] as [request] says. Runs off the main thread and cancels at once: a partial file is deleted.
     * Failures come back as [PhotoRenderOutcome.Failed] (a full disk, a size the phone can't make, a picture that
     * can't be read); only cancellation is thrown. A GIF calls [onProgress] with 0 to 1 as its frames are done (never backward, from any thread);
     * a JPG or PNG doesn't.
     */
    suspend fun render(project: Project, request: PhotoRenderRequest, onProgress: (Float) -> Unit = {}): PhotoRenderOutcome

    /** True where a Save adds the picture to the phone's Photos app after rendering (iOS): the Export sheet's button then says "Save to Photos". */
    val savesToPhotos: Boolean get() = false

    /** Deletes the clipboard copies earlier runs left in the cache. Call at start-up, never while a copy is being made. */
    suspend fun deleteOldCopies()
}

/** Puts a picture on the clipboard so the user can paste it in a chat (Android: a FileProvider URI in a `ClipData`). */
interface PictureClipboard {
    /** True when the phone shows its own confirmation after a copy (Android 13 and up), so the app must not add a second. */
    val confirmsCopyItself: Boolean

    /** Copies the file at [path] as an image of [mimeType]. False when the clipboard refused it. */
    fun copyPicture(path: String, mimeType: String): Boolean
}
