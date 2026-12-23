package app.memix.engine.photo

import app.memix.core.domain.Logger
import app.memix.core.domain.photo.BakedPicture
import app.memix.core.domain.photo.ScenePictureBaker
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * "Make it a video meme" bakes the photo scene through [PhotoSceneRenderer], the renderer the photo export uses, so the picture is the export's picture without its mark
 * (spec docs/ux/specs/P2-10-make-it-a-video-meme.md → Rules 1). The picture is opaque (the canvas background is drawn first), so it is a JPEG at the quality Android uses.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosScenePictureBaker(
    private val sceneRenderer: PhotoSceneRenderer,
    private val workDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : ScenePictureBaker {
    override suspend fun bake(project: Project, output: PixelSize): BakedPicture? = withContext(workDispatcher) {
        try {
            val bitmap = sceneRenderer.render(project, output, watermark = false)
            currentCoroutineContext().ensureActive()
            val pixels = IntArray(output.widthPx * output.heightPx).also { bitmap.readPixels(it) }
            var jpeg: ByteArray? = null
            autoreleasepool { jpeg = withOpaqueImage(pixels, output.widthPx, output.heightPx) { ImageIoEncoder.jpegBytes(it, JPEG_QUALITY) } }
            jpeg?.let { BakedPicture(it, output) } ?: run {
                logger.error(TAG, "The scene couldn't be encoded", null)
                null
            }
        } catch (e: UnreadablePictureException) {
            logger.error(TAG, "A picture of the scene can't be read", e)
            null
        } catch (e: OutOfMemoryError) {
            // A canvas this phone can't hold in memory is a calm failure, not a crash.
            logger.error(TAG, "Not enough memory to draw the scene", e)
            null
        }
    }

    private companion object {
        const val TAG = "MemixMakeVideo"

        /** High enough that baked text and edges show no blocks, the same as Android's. */
        const val JPEG_QUALITY = 95
    }
}
