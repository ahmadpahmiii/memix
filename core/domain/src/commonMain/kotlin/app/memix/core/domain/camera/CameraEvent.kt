package app.memix.core.domain.camera

import app.memix.core.domain.media.MediaFiles
import app.memix.core.model.project.MediaOrigin

/** What the phone's camera tells its screen (L-64). */
sealed interface CameraEvent {
    /** The camera shows its picture. Sent again after each switch between front and back. */
    data class Ready(val canSwitch: Boolean, val hasLight: Boolean) : CameraEvent

    /** The first picture is in the file. */
    data object Started : CameraEvent

    /** The clip is a whole file at [location], a `file:` address. [storageFull]: it ends where the phone ran out of space. */
    data class Finished(val location: String, val storageFull: Boolean) : CameraEvent

    /** Nothing was filmed: no camera, another app holds it, or no space. */
    data class Failed(val reason: CameraFailure) : CameraEvent
}

enum class CameraFailure { NO_CAMERA, BUSY, STORAGE_FULL, FILMING }

/** Deletes a clip the user doesn't want (L-64). A clip that is used is moved into its draft by the import instead. */
class DiscardTakeUseCase(private val mediaFiles: MediaFiles) {
    suspend operator fun invoke(location: String) = mediaFiles.deletePicked(MediaOrigin.GalleryUri(location))
}
