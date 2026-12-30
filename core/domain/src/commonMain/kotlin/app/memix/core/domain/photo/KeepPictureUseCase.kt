package app.memix.core.domain.photo

import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaPaths
import app.memix.core.model.project.MediaKind

/** Keeps a picture the editor made (L-16) as a new file in the project's media folder; the one it was made from stays, for Undo. */
class KeepPictureUseCase(private val mediaFiles: MediaFiles) {
    /** The new file's path from [png], or null when it couldn't be written (the storage is full). */
    suspend operator fun invoke(projectId: String, png: ByteArray): String? =
        MediaPaths.newCopy(projectId, MediaKind.IMAGE, "png").takeIf { mediaFiles.write(png, it) == CopyResult.COPIED }
}
