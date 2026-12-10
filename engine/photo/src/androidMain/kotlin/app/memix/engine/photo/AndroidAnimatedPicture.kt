package app.memix.engine.photo

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.memix.core.model.project.FrameTimeline
import app.memix.core.model.project.PixelSize
import app.memix.core.ui.scene.AnimatedPicture
import app.memix.core.ui.scene.SceneBitmap
import app.memix.engine.animation.StickerPicture
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * An animated sticker for the photo editor's canvas and the GIF export: the shared decoder's frames, each copied (and scaled down) into a bitmap of its own, because the
 * decoder reuses one working bitmap and the screen may still be drawing the last frame. One decode at a time (the decoder is not thread-safe).
 */
internal class AndroidAnimatedPicture(
    private val picture: StickerPicture,
    override val timeline: FrameTimeline,
    private val ioDispatcher: CoroutineDispatcher,
) : AnimatedPicture {
    override val sourceSize = PixelSize(picture.widthPx, picture.heightPx)
    private val decoding = Mutex()
    @Volatile private var closed = false
    private var decoderClosed = false

    override suspend fun frame(index: Int, maxLongSidePx: Int): SceneBitmap? = withContext(ioDispatcher) {
        decoding.withLock {
            try {
                if (closed) return@withLock null
                val whole = picture.frame(index.coerceIn(0, timeline.frameCount - 1)) ?: return@withLock null
                val copy = scaledCopy(whole, maxLongSidePx) ?: return@withLock null
                SceneBitmap(copy.asImageBitmap(), sourceSize)
            } finally {
                // A close that came during the decode (or a cancel of it) is finished here, inside the lock, so the decoder never leaks and is never closed under a decode.
                if (closed) closeDecoderLocked()
            }
        }
    }

    // A copy no bigger than asked: the frame is only ever drawn at the size of the stage or the GIF.
    private fun scaledCopy(whole: Bitmap, maxLongSidePx: Int): Bitmap? = try {
        val longSide = max(whole.width, whole.height)
        if (longSide <= maxLongSidePx) {
            whole.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            val scale = maxLongSidePx.toFloat() / longSide
            Bitmap.createScaledBitmap(whole, max(1, (whole.width * scale).roundToInt()), max(1, (whole.height * scale).roundToInt()), true)
        }
    } catch (e: OutOfMemoryError) {
        // Too big for this phone at this moment: the sticker keeps its last frame.
        null
    }

    override fun close() {
        closed = true
        // Busy: the decode in flight closes the decoder itself when it is done.
        if (!decoding.tryLock()) return
        try {
            closeDecoderLocked()
        } finally {
            decoding.unlock()
        }
    }

    private fun closeDecoderLocked() {
        if (decoderClosed) return
        decoderClosed = true
        picture.close()
    }
}
