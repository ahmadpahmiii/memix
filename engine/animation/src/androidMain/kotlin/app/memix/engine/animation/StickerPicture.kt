package app.memix.engine.animation

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import app.memix.core.domain.sticker.StickerFileFacts
import app.memix.core.domain.sticker.StickerFormat
import app.memix.core.model.project.FrameTimeline
import app.memix.core.model.project.StickerAnimationCatalog
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * One sticker's picture for the engine: a still, or an animation whose frame is chosen by the caller from the item's timeline time (see [frameAt]). Opened once when the
 * overlay is built, closed when it is released. Not thread-safe: the GL thread draws with it.
 */
class StickerPicture private constructor(
    /** The picture's size in pixels as drawn: the file's own size, or the size a still was decoded at. */
    val widthPx: Int,
    val heightPx: Int,
    /** Which frame shows when; null for a still. */
    val timeline: FrameTimeline?,
    private val animated: AnimatedFrames?,
    private val still: Bitmap?,
) {
    /** The picture to draw at timeline time [timeUs] for a sticker that starts at [startUs] with loop phase [trimInUs]; null when it can't be decoded. Reused by the next call. */
    fun frameAt(timeUs: Long, startUs: Long, trimInUs: Long): Bitmap? = animated?.frame(indexAt(timeUs, startUs, trimInUs)) ?: still

    /** Frame [index] by number (an animation), or the still; reused by the next call. Null when it can't be decoded. */
    fun frame(index: Int): Bitmap? = animated?.frame(index) ?: still

    /** The index of the frame that shows at [timeUs]; 0 for a still. The overlay redraws only when this changes. */
    fun indexAt(timeUs: Long, startUs: Long, trimInUs: Long): Int = timeline?.frameAt(timeUs, startUs, trimInUs) ?: 0

    fun close() {
        animated?.close()
        still?.recycle()
    }

    companion object {
        /**
         * Opens the sticker file [file], or returns null when it is missing or can't be decoded (it is then not drawn, like a missing clip). A still is decoded at no more than
         * [maxStillLongSidePx], so a big picture never sits in memory at its source size.
         */
        fun open(file: File, maxStillLongSidePx: Int): StickerPicture? = try {
            openUnguarded(file, maxStillLongSidePx)
        } catch (e: RuntimeException) {
            // A damaged or hostile file (a short read, a bad index) is a sticker that isn't drawn, never a crash of the preview or the export.
            null
        } catch (e: OutOfMemoryError) {
            null
        }

        /**
         * Opens the animated GIF whose bytes are [bytes], a file the app made itself (the Exported screen's loop): the long side may be up to [maxLongSidePx], not the sticker
         * limit. Null when it isn't a GIF with more than one frame, or can't be decoded.
         */
        fun openOwnGif(bytes: ByteArray, maxLongSidePx: Int): StickerPicture? = try {
            val facts = StickerFileFacts.read(bytes)?.takeIf { it.format == StickerFormat.GIF && it.isAnimated }
            val frames = facts?.let { GifFrames.open(bytes, maxLongSidePx) }
            val timeline = facts?.timeline()
            if (frames == null || timeline == null || frames.frameCount != timeline.frameCount) {
                frames?.close()
                null
            } else {
                StickerPicture(frames.widthPx, frames.heightPx, timeline, frames, still = null)
            }
        } catch (e: RuntimeException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }

        private fun openUnguarded(file: File, maxStillLongSidePx: Int): StickerPicture? {
            val bytes = try {
                file.takeIf { it.isFile && it.length() <= StickerAnimationCatalog.MAX_FILE_BYTES }?.readBytes()
            } catch (e: IOException) {
                null
            } ?: return null
            val facts = StickerFileFacts.read(bytes) ?: return null
            if (facts.isAnimated) return openAnimation(bytes, facts) ?: openStill(file, maxStillLongSidePx)
            return openStill(file, maxStillLongSidePx)
        }

        // The frame table the decoder read must agree with the one the facts measured (they are read by two parsers), or the loop the editor shows would be wrong.
        private fun openAnimation(bytes: ByteArray, facts: StickerFileFacts): StickerPicture? {
            val frames: AnimatedFrames = when (facts.format) {
                StickerFormat.GIF -> GifFrames.open(bytes)
                StickerFormat.WEBP -> WebpFrames.open(bytes)
                StickerFormat.PNG -> null
            } ?: return null
            val timeline = facts.timeline() ?: return null
            if (frames.frameCount != timeline.frameCount) {
                frames.close()
                return null
            }
            return StickerPicture(frames.widthPx, frames.heightPx, timeline, frames, still = null)
        }

        private fun openStill(file: File, maxLongSidePx: Int): StickerPicture? = try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val longSide = max(info.size.width, info.size.height)
                val scale = if (longSide > maxLongSidePx) maxLongSidePx.toFloat() / longSide else 1f
                decoder.setTargetSize(max(1, (info.size.width * scale).roundToInt()), max(1, (info.size.height * scale).roundToInt()))
                // Drawn onto a software canvas by the overlay, which a hardware bitmap can't be.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            StickerPicture(bitmap.width, bitmap.height, timeline = null, animated = null, still = bitmap)
        } catch (e: IOException) {
            null
        } catch (e: ImageDecoder.DecodeException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }
}
