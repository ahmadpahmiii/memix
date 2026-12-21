package app.memix.engine.photo

import app.memix.core.domain.Logger
import app.memix.core.model.project.PhotoCatalog
import app.memix.core.ui.scene.AnimatedPicture
import app.memix.core.ui.scene.SceneBitmap
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneImageUse
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import app.memix.core.model.project.PixelSize
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease

/**
 * Decodes the app's copy of a picture with ImageIO (the twin of Android's `AndroidSceneImageSource`): the EXIF orientation applied, scaled while decoding so a 12 MP
 * (or 48 MP) photo never exists in memory at full size for a layer drawn at screen size, never scaled up, HEIC included. The first frame of a GIF or WebP. Every picture is
 * an sRGB bitmap whatever the file's colour space; [SceneImageUse] makes no difference here (Skia bitmaps are readable back).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosSceneImageSource(private val workDispatcher: CoroutineDispatcher, private val logger: Logger) : SceneImageSource {
    override suspend fun decode(path: String, maxLongSidePx: Int, use: SceneImageUse): SceneBitmap? = withContext(workDispatcher) {
        // The decode makes autoreleased Objective-C objects of its own; a pool per picture lets them go as soon as it is done.
        var result: SceneBitmap? = null
        autoreleasepool { result = decodeOne(path, maxLongSidePx) }
        result
    }

    override suspend fun openAnimation(path: String): AnimatedPicture? = withContext(workDispatcher) {
        val url = ImageFiles.existingUrl(path) ?: return@withContext null
        IosAnimatedPicture.open(url, workDispatcher)
    }

    private fun decodeOne(path: String, maxLongSidePx: Int): SceneBitmap? {
        val url = ImageFiles.existingUrl(path) ?: return null
        val source = ImageIoSource.open(url) ?: return null
        try {
            // ImageIO gives no pixel size for some files: the decoded picture's own size then stands in (the turn is applied to it already).
            val declaredSize = source.shownSize()
            val image = source.decode(0, maxLongSidePx.coerceAtMost(PhotoCatalog.MAX_DECODE_PX)) ?: return null
            try {
                val sourceSize = declaredSize ?: PixelSize(CGImageGetWidth(image).toInt(), CGImageGetHeight(image).toInt())
                // The pixel copy is the one allocation of the picture's size; a failure here is a layer that isn't drawn, which its row says (File missing).
                val bitmap = image.toImageBitmap() ?: return null
                return SceneBitmap(bitmap, sourceSize)
            } finally {
                CGImageRelease(image)
            }
        } catch (e: OutOfMemoryError) {
            logger.error(TAG, "Out of memory decoding a layer's picture", e)
            return null
        } finally {
            source.close()
        }
    }

    private companion object {
        const val TAG = "MemixPhotoEngine"
    }
}
