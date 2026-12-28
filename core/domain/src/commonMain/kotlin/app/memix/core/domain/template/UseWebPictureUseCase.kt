package app.memix.core.domain.template

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.ProjectSource
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.media.SaveGalleryPhotoProjectUseCase
import app.memix.core.domain.project.CreatePhotoProjectUseCase
import app.memix.core.domain.sticker.StickerFileFacts
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Fetches a picture from the site it is on. */
fun interface WebPictures {
    /**
     * The file at [address] (`https:` or `data:`), asked for the way the page the user is looking at asks for it; [browser] is that browser's name for itself.
     * Fails with [AppError.Offline] when a retry may work, else with [AppError.NotFound].
     */
    suspend fun fetch(address: String, browser: String): Outcome<ByteArray>
}

sealed interface WebPictureResult {
    /** The picture is a new photo draft. */
    data class Ready(val projectId: String) : WebPictureResult

    /** The page shows no big picture. */
    data object NoneOpen : WebPictureResult
    data object Offline : WebPictureResult

    /** The site doesn't give it, or it is no picture this phone can read. */
    data object NotUsable : WebPictureResult
    data object NoSpace : WebPictureResult
}

/** "Use this picture" (L-35): the picture that is open on the picture search's page becomes a new photo draft. */
class UseWebPictureUseCase(
    private val webPictures: WebPictures,
    private val mediaFiles: MediaFiles,
    private val inspector: MediaInspector,
    private val leftoverCleaner: LeftoverMediaCleaner,
    private val createPhotoProject: CreatePhotoProjectUseCase,
    private val savePhotoProject: SaveGalleryPhotoProjectUseCase,
) {
    /** [found] is what [PictureSearchPage.FIND_OPEN_PICTURE] answered, or null when the page couldn't run it. */
    suspend operator fun invoke(found: String?): WebPictureResult {
        val address = found.orEmpty().substringAfter('\n', missingDelimiterValue = "")
        if (address.isEmpty()) return WebPictureResult.NoneOpen
        val picture = when (val fetched = webPictures.fetch(address, browser = found.orEmpty().substringBefore('\n'))) {
            is Outcome.Success -> fetched.value
            is Outcome.Failure -> return if (fetched.error == AppError.Offline) WebPictureResult.Offline else WebPictureResult.NotUsable
        }
        // The start-up cleanup deletes folders without a saved draft, which the new folder is until the save.
        leftoverCleaner.awaitDone()
        val project = createPhotoProject()
        var result: WebPictureResult? = null
        try {
            return save(project, picture).also { result = it }
        } finally {
            if (result !is WebPictureResult.Ready) withContext(NonCancellable) { mediaFiles.deleteFolder(MediaPaths.projectFolder(project.id)) }
        }
    }

    private suspend fun save(project: Project, picture: ByteArray): WebPictureResult {
        val path = MediaPaths.newCopy(project.id, MediaKind.IMAGE, StickerFileFacts.read(picture)?.format?.extension)
        when (mediaFiles.write(picture, path)) {
            CopyResult.COPIED -> Unit
            CopyResult.STORAGE_FULL -> return WebPictureResult.NoSpace
            CopyResult.UNREADABLE -> return WebPictureResult.NotUsable
        }
        val facts = inspector.inspect(path, MediaKind.IMAGE) ?: return WebPictureResult.NotUsable
        val photo = MediaRef(MediaOrigin.CatalogItem("$WEB_ORIGIN/${project.id}"), MediaKind.IMAGE, cachedCopyPath = path, pixelSize = facts.pixelSize, hasAudio = false)
        // Once the row may be written, a cancel must not delete the folder under it.
        return when (val saved = withContext(NonCancellable) { savePhotoProject(project, photo, ProjectSource.WEB) }) {
            is Outcome.Success -> WebPictureResult.Ready(project.id)
            is Outcome.Failure -> if (saved.error == AppError.StorageFull) WebPictureResult.NoSpace else WebPictureResult.NotUsable
        }
    }

    private companion object {
        /** The draft owns the only copy, and its address isn't kept. */
        const val WEB_ORIGIN = "web-picture"
    }
}
