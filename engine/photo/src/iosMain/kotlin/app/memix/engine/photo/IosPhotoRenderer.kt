package app.memix.engine.photo

import app.memix.core.domain.Logger
import app.memix.core.domain.photo.PhotoDestination
import app.memix.core.domain.photo.PhotoRenderOutcome
import app.memix.core.domain.photo.PhotoRenderRequest
import app.memix.core.domain.photo.PhotoRenderer
import app.memix.core.domain.photo.RenderedPhoto
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.Sharer
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.SavedTo
import app.memix.core.model.project.PhotoExportCatalog
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.engine.photo.gif.GifOutput
import app.memix.engine.photo.gif.GifSceneEncoder
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.refTo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.localeWithLocaleIdentifier

/**
 * The iOS photo export (spec docs/ux/specs/P2-08-photo-export.md, the twin of `AndroidPhotoRenderer`): the scene is drawn at the output size by [PhotoSceneRenderer], encoded
 * by ImageIO (JPEG and PNG, sRGB, no EXIF) or by the shared `GifSceneEncoder`, and written to a file in the caches folder. A Save then adds the file to Photos with
 * add-only access (spec P7 adaptations, 2.1); when Photos says no, or the save fails, the file is still the result and the Exported screen offers More only. The file's path
 * is the result's location. Cancellation deletes the partial file.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosPhotoRenderer(
    private val sceneRenderer: PhotoSceneRenderer,
    private val gallery: Sharer,
    private val workDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : PhotoRenderer {
    private val gifEncoder = GifSceneEncoder(sceneRenderer, workDispatcher)

    private var exportCounter = 0

    override val savesToPhotos: Boolean = true

    override suspend fun render(project: Project, request: PhotoRenderRequest, onProgress: (Float) -> Unit): PhotoRenderOutcome {
        val settings = request.settings
        val output = PhotoExportCatalog.outputSize(project.canvas, settings.shortSidePx)
        val path = newFilePath(request) ?: return PhotoRenderOutcome.Failed(ExportError.STORAGE_FULL)
        try {
            val sizeBytes = withContext(workDispatcher) { write(project, request, output, path, onProgress) }
            currentCoroutineContext().ensureActive()
            val savedTo = if (request.destination == PhotoDestination.GALLERY) saveToPhotos(path, settings.format) else SavedTo.GALLERY
            return PhotoRenderOutcome.Done(RenderedPhoto(path, sizeBytes, output, settings.format, savedTo))
        } catch (e: CancellationException) {
            withContext(NonCancellable) { ImageFiles.delete(path) }
            throw e
        } catch (e: Throwable) {
            // Out-of-memory included: a size this phone can't make is a calm notice, not a crash.
            ImageFiles.delete(path)
            logger.error(TAG, "The picture couldn't be made", e)
            return PhotoRenderOutcome.Failed(errorOf(e))
        }
    }

    override suspend fun deleteOldCopies() = withContext(workDispatcher) {
        ImageFiles.deleteCacheFolder(COPIES_FOLDER)
        ImageFiles.deleteCacheFolder(EXPORTS_FOLDER)
    }

    // Draws and encodes the picture into [path]; the file's size in bytes.
    private suspend fun write(project: Project, request: PhotoRenderRequest, output: PixelSize, path: String, onProgress: (Float) -> Unit): Long {
        val settings = request.settings
        if (settings.format == PhotoExportFormat.GIF) {
            PosixFileOutput(path).use { out -> gifEncoder.encode(project, output, request.watermark, out, onProgress) }
        } else {
            val bitmap = sceneRenderer.render(project, output, request.watermark)
            currentCoroutineContext().ensureActive()
            val pixels = IntArray(output.widthPx * output.heightPx).also { bitmap.readPixels(it) }
            encode(pixels, output, settings.format, settings.quality, NSURL.fileURLWithPath(path))
        }
        return ImageFiles.sizeOf(path) ?: 0L
    }

    private fun encode(pixels: IntArray, output: PixelSize, format: PhotoExportFormat, quality: Int, url: NSURL) {
        var written = false
        autoreleasepool {
            written = withOpaqueImage(pixels, output.widthPx, output.heightPx) { image ->
                when (format) {
                    PhotoExportFormat.JPG -> ImageIoEncoder.writeJpeg(image, quality, url)
                    PhotoExportFormat.PNG -> ImageIoEncoder.writePng(image, url)
                    PhotoExportFormat.GIF -> throw IllegalStateException("A GIF is written by the GIF encoder")
                }
            } == true
        }
        if (!written) throw PictureWriteException(isDiskFull())
    }

    // The add-only save of the finished file. Never fails the export: the file is whole, and the Exported screen says what Photos did. A refusal (access is off, fixed in
    // Settings) and a failed save (access is on, Try again) are different states.
    private suspend fun saveToPhotos(path: String, format: PhotoExportFormat): SavedTo = try {
        when {
            !gallery.requestGalleryAccess() -> SavedTo.NOT_SAVED
            gallery.saveToGallery(SharedFile(path, format.mimeType)) -> SavedTo.PHOTOS
            else -> SavedTo.SAVE_FAILED
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "Saving the picture to Photos failed", e)
        SavedTo.SAVE_FAILED
    }

    private fun newFilePath(request: PhotoRenderRequest): String? {
        val folder = ImageFiles.cacheFolder(if (request.destination == PhotoDestination.CLIPBOARD_FILE) COPIES_FOLDER else EXPORTS_FOLDER) ?: return null
        val stamp = NSDateFormatter().apply {
            locale = NSLocale.localeWithLocaleIdentifier("en_US_POSIX")
            dateFormat = NAME_TIME_FORMAT
        }.stringFromDate(NSDate())
        // To the millisecond, and a counter for two exports in the same one, so a new picture never overwrites one the screen still shows.
        return "$folder/Memix_${stamp}_${++exportCounter}.${request.settings.format.fileExtension}"
    }

    private companion object {
        const val TAG = "MemixPhotoExport"
        const val COPIES_FOLDER = "photo-copies"
        const val EXPORTS_FOLDER = "photo-exports"
        const val NAME_TIME_FORMAT = "yyyyMMdd_HHmmss_SSS"
    }
}

/** A picture's file couldn't be written; [diskFull] says whether the phone is out of space (the export's `storage_full`). */
internal class PictureWriteException(val diskFull: Boolean) : Exception("The picture couldn't be written")

// Less free space than this after a failed write is taken as a full disk: ImageIO and stdio say only "failed".
internal fun isDiskFull(): Boolean = (ImageFiles.freeBytes() ?: Long.MAX_VALUE) < LOW_SPACE_BYTES

private const val LOW_SPACE_BYTES = 20L * 1024 * 1024

/** The `export_fail` code for a failure (spec P2-08 → Analytics): a full disk, a picture that can't be read, and everything else a phone can't do at this size as `encoder`. */
internal fun errorOf(e: Throwable): ExportError = when {
    e is PictureWriteException && e.diskFull -> ExportError.STORAGE_FULL
    e is UnreadablePictureException -> ExportError.MISSING_MEDIA
    e is PictureWriteException || e is OutOfMemoryError || e is IllegalStateException -> ExportError.ENCODER
    else -> ExportError.UNKNOWN
}

// A GIF is written as it is made, frame by frame, through stdio (buffered); a failed write says whether the disk is full.
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class PosixFileOutput(path: String) : GifOutput, AutoCloseable {
    private val file = platform.posix.fopen(path, "wb") ?: throw PictureWriteException(isDiskFull())

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        if (length == 0) return
        val written = kotlinx.cinterop.memScoped { platform.posix.fwrite(bytes.refTo(offset), 1u, length.toULong(), file) }
        if (written.toInt() != length) throw PictureWriteException(isDiskFull())
    }

    override fun close() {
        if (platform.posix.fclose(file) != 0) throw PictureWriteException(isDiskFull())
    }
}
