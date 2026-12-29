package app.memix.engine.video.steady

import android.content.Context
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MediaExtractorCompat
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.steady.FilmPicture
import app.memix.core.domain.steady.FilmPictures
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Goes through a video file with the phone's decoder and reads the brightness of every picture (L-58). The file is taken apart by Media3's own parser, not the phone's, so that a picture's time is
 * the one the player and the export give it. Runs on the caller's dispatcher and blocks it.
 */
@OptIn(UnstableApi::class)
internal class AndroidFilmPictures(private val context: Context, private val logger: Logger) : FilmPictures {
    override suspend fun read(path: String, fromUs: Long, toUs: Long, longSidePx: Int, onPicture: (FilmPicture) -> Unit): Outcome<Unit> {
        val file = File(context.filesDir, path)
        if (!file.isFile) return Outcome.Failure(AppError.NotFound)
        val extractor = MediaExtractorCompat(context)
        var decoder: MediaCodec? = null
        return try {
            extractor.setDataSource(context, Uri.fromFile(file), null)
            val format = extractor.selectVideo() ?: throw IOException("No picture in the file")
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME).orEmpty()).also { decoder = it }
            codec.configure(format, null, null, 0)
            codec.start()
            extractor.seekTo(fromUs, MediaExtractorCompat.SEEK_TO_PREVIOUS_SYNC)
            decode(extractor, codec, fromUs, toUs) { timeUs, image -> onPicture(DecodedPicture(timeUs, image, turnOf(format), longSidePx)) }
            Outcome.Success(Unit)
        } catch (e: IOException) {
            failed(e)
        } catch (e: IllegalStateException) {
            // A decoder that breaks off (MediaCodec.CodecException among them), or that another app needed more.
            if (e is CancellationException) throw e
            failed(e)
        } catch (e: IllegalArgumentException) {
            // A format this phone has no decoder for.
            failed(e)
        } finally {
            decoder?.release()
            extractor.release()
        }
    }

    private fun failed(e: Exception): Outcome<Unit> {
        logger.debug(TAG, "The pictures can't be read: $e")
        return Outcome.Failure(AppError.Unexpected(e))
    }

    private fun MediaExtractorCompat.selectVideo(): MediaFormat? {
        val track = (0 until trackCount).firstOrNull { getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") } ?: return null
        selectTrack(track)
        return getTrackFormat(track)
    }

    private fun turnOf(format: MediaFormat): Int = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0

    private suspend fun decode(extractor: MediaExtractorCompat, codec: MediaCodec, fromUs: Long, toUs: Long, onImage: (Long, Image) -> Unit) {
        val info = MediaCodec.BufferInfo()
        var allFed = false
        var idle = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            if (!allFed) allFed = feed(extractor, codec, toUs)
            val index = codec.dequeueOutputBuffer(info, WAIT_US)
            if (index < 0) {
                if (++idle > MOST_IDLE) throw IOException("The decoder gives no more pictures")
                continue
            }
            idle = 0
            // Pictures come out in the order they are shown.
            val isWanted = info.size > 0 && info.presentationTimeUs in fromUs until toUs
            if (isWanted) codec.getOutputImage(index)?.use { onImage(info.presentationTimeUs, it) }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || info.presentationTimeUs >= toUs) return
        }
    }

    // Hands the decoder the next compressed picture when it has room; true once it got the last one.
    private fun feed(extractor: MediaExtractorCompat, codec: MediaCodec, toUs: Long): Boolean {
        val index = codec.dequeueInputBuffer(0)
        if (index < 0) return false
        val buffer = codec.getInputBuffer(index) ?: return false
        val size = extractor.readSampleData(buffer, 0)
        // Pictures are stored in another order than they are shown in: a few after the end may belong before it.
        if (size < 0 || extractor.sampleTime > toUs + TAIL_US) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    private class DecodedPicture(override val timeUs: Long, private val image: Image, turn: Int, longSidePx: Int) : FilmPicture {
        private val shrinker = image.cropRect.let { crop ->
            when (turn.mod(FULL_TURN)) {
                90 -> GrayShrinker(crop.width(), crop.height(), 0, 1, -1, 0, longSidePx)
                180 -> GrayShrinker(crop.width(), crop.height(), -1, 0, 0, -1, longSidePx)
                270 -> GrayShrinker(crop.width(), crop.height(), 0, -1, 1, 0, longSidePx)
                else -> GrayShrinker(crop.width(), crop.height(), 1, 0, 0, 1, longSidePx)
            }
        }
        override val width = shrinker.width
        override val height = shrinker.height

        override fun levels(): FloatArray {
            val crop = image.cropRect
            val plane = image.planes[0]
            val bytes: ByteBuffer = plane.buffer
            return shrinker.shrink(crop.width() * plane.pixelStride, plane.pixelStride) { row, into ->
                bytes.position((crop.top + row) * plane.rowStride + crop.left * plane.pixelStride)
                bytes.get(into)
            }
        }
    }

    private companion object {
        const val TAG = "FilmPictures"
        const val WAIT_US = 10_000L

        /** Ten seconds without a picture. */
        const val MOST_IDLE = 1_000
        const val TAIL_US = 1_000_000L
        const val FULL_TURN = 360
    }
}
