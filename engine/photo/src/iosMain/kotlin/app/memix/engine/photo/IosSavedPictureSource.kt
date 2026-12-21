package app.memix.engine.photo

import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.domain.Logger
import app.memix.core.ui.scene.AnimatedPicture
import app.memix.core.ui.scene.SavedPictureSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGImageRelease

/**
 * Decodes the picture the export saved (its file in the caches folder) for the Exported screen, at the size it is shown (never full size, never scaled up), and opens a
 * saved GIF for looping. The twin of `AndroidSavedPictureSource`; the location is the exported file's path.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosSavedPictureSource(private val workDispatcher: CoroutineDispatcher, private val logger: Logger) : SavedPictureSource {
    override suspend fun decode(location: String, maxLongSidePx: Int): ImageBitmap? = withContext(workDispatcher) {
        var result: ImageBitmap? = null
        autoreleasepool {
            val url = ImageFiles.existingUrl(location) ?: return@autoreleasepool
            val source = ImageIoSource.open(url) ?: return@autoreleasepool
            try {
                val image = source.decode(0, maxLongSidePx) ?: return@autoreleasepool
                try {
                    result = image.toImageBitmap()
                } finally {
                    CGImageRelease(image)
                }
            } finally {
                source.close()
            }
        }
        if (result == null) logger.error(TAG, "The saved picture can't be read", null)
        result
    }

    override suspend fun openAnimation(location: String): AnimatedPicture? = withContext(workDispatcher) {
        val path = ImageFiles.absolutePathOf(location) ?: return@withContext null
        // A file over the guard is shown as its still first frame: its frames are decoded one at a time, but a loop of that size isn't worth the memory.
        val length = ImageFiles.sizeOf(path) ?: return@withContext null
        if (length !in 1..MAX_OWN_GIF_BYTES) return@withContext null
        val url = ImageFiles.existingUrl(location) ?: return@withContext null
        IosAnimatedPicture.open(url, workDispatcher)
    }

    private companion object {
        const val TAG = "MemixPhotoExport"
        const val MAX_OWN_GIF_BYTES = 48L * 1024 * 1024
    }
}
