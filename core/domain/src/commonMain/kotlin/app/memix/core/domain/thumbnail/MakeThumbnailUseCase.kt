package app.memix.core.domain.thumbnail

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.EditorTool
import app.memix.core.domain.Outcome
import app.memix.core.domain.ProjectSource
import app.memix.core.domain.drafts.UpdateDraftThumbnailUseCase
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.photo.PhotoDestination
import app.memix.core.domain.photo.PhotoExportSettings
import app.memix.core.domain.photo.PhotoRenderOutcome
import app.memix.core.domain.photo.PhotoRenderRequest
import app.memix.core.domain.photo.PhotoRenderer
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.CreatePhotoProjectUseCase
import app.memix.core.domain.project.MemeStarts
import app.memix.core.domain.project.SaveProjectUseCase
import app.memix.core.domain.sticker.StickerFileFacts
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.SavedTo
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.model.project.Canvas
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PhotoExportCatalog
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.model.project.PhotoScene
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** The picture under the title: a JPEG or PNG in [bytes], [size] pixels big in the file it came from. [isOwnPhoto]: a photo the user picked, not a frame of the video. */
class ThumbnailPicture(val bytes: ByteArray, val size: PixelSize, val isOwnPhoto: Boolean)

/** Makes a video's thumbnail (L-42) into a picture in the gallery, or into a photo draft. It leaves no file behind but those. */
class MakeThumbnailUseCase(
    private val mediaFiles: MediaFiles,
    private val inspector: MediaInspector,
    private val leftoverCleaner: LeftoverMediaCleaner,
    private val createPhotoProject: CreatePhotoProjectUseCase,
    private val saveProject: SaveProjectUseCase,
    private val updateDraftThumbnail: UpdateDraftThumbnailUseCase,
    private val renderer: PhotoRenderer,
    private val analytics: Analytics,
    private val memeStarts: MemeStarts,
) {
    /** The photo the user picked at [origin], read with [reader]; null when it can't be used. */
    suspend fun readPhoto(origin: MediaOrigin, reader: ThumbnailReader): ThumbnailPicture? = inNewFolder { project ->
        val path = MediaPaths.newCopy(project.id, MediaKind.IMAGE, mediaFiles.describe(origin)?.extension)
        if (mediaFiles.copy(origin, path) {} != CopyResult.COPIED) return@inNewFolder null
        val size = inspector.inspect(path, MediaKind.IMAGE)?.pixelSize ?: return@inNewFolder null
        val photo = reader.frame(MediaRef(origin, MediaKind.IMAGE, cachedCopyPath = path), 0L, LONG_SIDE_PX) as? Outcome.Success
        photo?.let { ThumbnailPicture(it.value.jpegBytes, size, isOwnPhoto = true) }
    }

    /** Puts the thumbnail in the gallery. [watermark]: the video went out with the mark, so a photo gets it too; a frame of the video has it already. */
    suspend fun save(canvas: Canvas, picture: ThumbnailPicture, title: ThumbnailTitle, watermark: Boolean, measure: CaptionBlockMeasure): PhotoRenderOutcome = inNewFolder { empty ->
        when (val built = build(empty, canvas, picture, title, measure)) {
            is Outcome.Failure -> PhotoRenderOutcome.Failed(if (built.error == AppError.StorageFull) ExportError.STORAGE_FULL else ExportError.UNKNOWN)
            is Outcome.Success -> {
                val settings = PhotoExportSettings(PhotoExportFormat.JPG, PhotoExportCatalog.DEFAULT_QUALITY, SHORT_SIDE_PX)
                val outcome = renderer.render(built.value, PhotoRenderRequest(settings, PhotoDestination.GALLERY, watermark && picture.isOwnPhoto))
                val isInGallery = outcome is PhotoRenderOutcome.Done && (outcome.photo.savedTo == SavedTo.GALLERY || outcome.photo.savedTo == SavedTo.PHOTOS)
                if (isInGallery) analytics.log(AnalyticsEvent.ToolUse(ProjectType.VIDEO, EditorTool.THUMBNAIL, value = if (picture.isOwnPhoto) "photo" else "frame"))
                outcome
            }
        }
    }

    /** The thumbnail as a new photo draft, whose id this is. */
    suspend fun openInEditor(canvas: Canvas, picture: ThumbnailPicture, title: ThumbnailTitle, measure: CaptionBlockMeasure): Outcome<String> {
        var kept = false
        return inNewFolder(keep = { kept }) { empty ->
            val project = when (val built = build(empty, canvas, picture, title, measure)) {
                is Outcome.Failure -> return@inNewFolder built
                is Outcome.Success -> built.value
            }
            // Once the row may be written, a cancel must not delete the folder under it.
            withContext(NonCancellable) {
                when (val saved = saveProject(project)) {
                    is Outcome.Failure -> saved
                    is Outcome.Success -> {
                        kept = true
                        memeStarts.started(project, ProjectSource.THUMBNAIL)
                        updateDraftThumbnail(project)
                        Outcome.Success(project.id)
                    }
                }
            }
        }
    }

    private suspend fun build(empty: Project, canvas: Canvas, picture: ThumbnailPicture, title: ThumbnailTitle, measure: CaptionBlockMeasure): Outcome<Project> {
        val path = MediaPaths.newCopy(empty.id, MediaKind.IMAGE, StickerFileFacts.read(picture.bytes)?.format?.extension)
        when (mediaFiles.write(picture.bytes, path)) {
            CopyResult.COPIED -> Unit
            CopyResult.STORAGE_FULL -> return Outcome.Failure(AppError.StorageFull)
            CopyResult.UNREADABLE -> return Outcome.Failure(AppError.Unexpected(IllegalStateException("The thumbnail's picture couldn't be written")))
        }
        val source = MediaRef(MediaOrigin.CatalogItem("video-thumbnail/${empty.id}"), MediaKind.IMAGE, cachedCopyPath = path, pixelSize = picture.size, hasAudio = false)
        return Outcome.Success(empty.copy(canvas = canvas, photo = PhotoScene(thumbnailLayers(canvas, source, title, measure))))
    }

    // An empty photo project whose folder is deleted afterwards, unless [keep] says a draft was made of it.
    private suspend fun <T> inNewFolder(keep: () -> Boolean = { false }, work: suspend (Project) -> T): T {
        // The start-up cleanup deletes folders without a saved draft, which this one is.
        leftoverCleaner.awaitDone()
        val project = createPhotoProject()
        try {
            return work(project)
        } finally {
            if (!keep()) withContext(NonCancellable) { mediaFiles.deleteFolder(MediaPaths.projectFolder(project.id)) }
        }
    }

    companion object {
        /** What the apps ask for: 1080 × 1920, or the video's own shape with this shorter side. */
        private const val SHORT_SIDE_PX = 1080

        /** The long side a picture is read at for the finished file. */
        const val LONG_SIDE_PX = 1920
    }
}
