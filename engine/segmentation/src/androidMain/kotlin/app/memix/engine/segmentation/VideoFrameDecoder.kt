package app.memix.engine.segmentation

import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Plays the video track of [file] forward, as fast as the decoder goes, and hands each frame from [fromUs] to [toUs] to [onFrame] as a small upright bitmap
 * (P4-13): the longer side is at most [longSidePx], the turn in the file's rotation tag is applied. A sequential decode costs a frame or two of decoder time
 * per frame, where one seek per frame (`MediaMetadataRetriever`) costs a whole group of pictures each. The decoder runs in software-readable YUV (flexible
 * format), read as a [Image]; no GL and no surface. One instance per run; [close] releases the codec and the extractor.
 */
internal class VideoFrameDecoder(private val file: File, private val longSidePx: Int) : AutoCloseable {
    private var extractor: MediaExtractor? = null
    private var codec: MediaCodec? = null

    /**
     * Calls [onFrame] with the presentation time (µs) and the picture of every decoded frame in the range, in order; stops when it returns false, at the end
     * of the range or of the file. The bitmap is the caller's to recycle. [checkActive] runs between frames so a cancel lands within a frame or two.
     * Throws [IOException] for a file that can't be opened or has no video track.
     */
    fun forEachFrame(fromUs: Long, toUs: Long, checkActive: () -> Unit, onFrame: (Long, Bitmap) -> Boolean) {
        val source = MediaExtractor().also { extractor = it }
        source.setDataSource(file.absolutePath)
        val track = (0 until source.trackCount).firstOrNull { source.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(VIDEO_PREFIX) == true }
            ?: throw IOException("no video track in ${file.name}")
        source.selectTrack(track)
        val format = source.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("video track without a type")
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        val decoder = MediaCodec.createDecoderByType(mime).also { codec = it }
        decoder.configure(format, null, null, 0)
        decoder.start()
        source.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val turn = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
        decodeLoop(source, decoder, turn, fromUs, toUs, checkActive, onFrame)
    }

    private fun decodeLoop(source: MediaExtractor, decoder: MediaCodec, turn: Int, fromUs: Long, toUs: Long, checkActive: () -> Unit, onFrame: (Long, Bitmap) -> Boolean) {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        while (!outputDone) {
            checkActive()
            if (!inputDone) inputDone = feedInput(source, decoder, toUs)
            val index = decoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
            if (index < 0) continue
            val endOfStream = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            val inRange = info.size > 0 && info.presentationTimeUs >= fromUs && info.presentationTimeUs < toUs
            var wanted = true
            if (inRange) {
                val image = decoder.getOutputImage(index)
                if (image != null) {
                    val bitmap = image.use { bitmapOf(it, turn) }
                    wanted = onFrame(info.presentationTimeUs, bitmap)
                }
            }
            decoder.releaseOutputBuffer(index, false)
            // Frames come out in presentation order, so the first one past the range is the last needed.
            outputDone = endOfStream || !wanted || info.presentationTimeUs >= toUs
        }
    }

    // Feeds one compressed sample; true once the end of the range or the file went in. Samples past the range's end are not fed (the codec still holds a few frames to flush).
    private fun feedInput(source: MediaExtractor, decoder: MediaCodec, toUs: Long): Boolean {
        val index = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
        if (index < 0) return false
        val buffer = decoder.getInputBuffer(index) ?: return false
        val size = source.readSampleData(buffer, 0)
        val time = source.sampleTime
        if (size < 0 || time > toUs + TAIL_US) {
            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        decoder.queueInputBuffer(index, 0, size, time, 0)
        source.advance()
        return false
    }

    // The frame's YUV planes sampled onto a small ARGB bitmap, upright. Nearest neighbor: the model works on 256 pixels, and the cost stays a few hundred microseconds.
    private fun bitmapOf(image: Image, turn: Int): Bitmap {
        val crop = image.cropRect
        val codedWidth = crop.width()
        val codedHeight = crop.height()
        val upright = turn == QUARTER || turn == THREE_QUARTERS
        val displayWidth = if (upright) codedHeight else codedWidth
        val displayHeight = if (upright) codedWidth else codedHeight
        val scale = minOf(1f, longSidePx.toFloat() / max(displayWidth, displayHeight))
        val outWidth = max(1, (displayWidth * scale).roundToInt())
        val outHeight = max(1, (displayHeight * scale).roundToInt())
        val planes = image.planes
        // The plane buffers and strides are read once, not per pixel: this loop runs 37,000 times a frame.
        val yBuffer = planes[0].buffer
        val yRow = planes[0].rowStride
        val yStep = planes[0].pixelStride
        val uBuffer = planes[1].buffer
        val uRow = planes[1].rowStride
        val uStep = planes[1].pixelStride
        val vBuffer = planes[2].buffer
        val vRow = planes[2].rowStride
        val vStep = planes[2].pixelStride
        val pixels = IntArray(outWidth * outHeight)
        for (ty in 0 until outHeight) {
            val v = (ty + HALF) / outHeight
            for (tx in 0 until outWidth) {
                val u = (tx + HALF) / outWidth
                // The turn picks which of u and v runs across and down the coded picture; plain floats, nothing allocated per pixel.
                val fx: Float
                val fy: Float
                when (turn) {
                    QUARTER -> { fx = v; fy = 1f - u }
                    HALF_TURN -> { fx = 1f - u; fy = 1f - v }
                    THREE_QUARTERS -> { fx = 1f - v; fy = u }
                    else -> { fx = u; fy = v }
                }
                val x = crop.left + (fx * codedWidth).toInt().coerceIn(0, codedWidth - 1)
                val y = crop.top + (fy * codedHeight).toInt().coerceIn(0, codedHeight - 1)
                val luma = yBuffer.get(y * yRow + x * yStep).toInt() and BYTE
                val blue = (uBuffer.get((y / 2) * uRow + (x / 2) * uStep).toInt() and BYTE) - CHROMA_CENTER
                val red = (vBuffer.get((y / 2) * vRow + (x / 2) * vStep).toInt() and BYTE) - CHROMA_CENTER
                pixels[ty * outWidth + tx] = argb(luma, blue, red)
            }
        }
        return Bitmap.createBitmap(pixels, outWidth, outHeight, Bitmap.Config.ARGB_8888)
    }

    // BT.601 limited-range, which is what camera video carries.
    private fun argb(luma: Int, blue: Int, red: Int): Int {
        val scaled = (luma - LUMA_BLACK) * LUMA_GAIN
        val r = ((scaled + RED_GAIN * red) / FIXED).coerceIn(0, BYTE)
        val g = ((scaled - GREEN_BLUE_GAIN * blue - GREEN_RED_GAIN * red) / FIXED).coerceIn(0, BYTE)
        val b = ((scaled + BLUE_GAIN * blue) / FIXED).coerceIn(0, BYTE)
        return (OPAQUE shl ALPHA_SHIFT) or (r shl RED_SHIFT) or (g shl GREEN_SHIFT) or b
    }

    override fun close() {
        // Each release is best effort: a codec that failed to start must not hide the error that got us here.
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor?.release() }
        codec = null
        extractor = null
    }

    private companion object {
        const val VIDEO_PREFIX = "video/"
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val TAIL_US = 1_000_000L
        const val QUARTER = 90
        const val HALF_TURN = 180
        const val THREE_QUARTERS = 270
        const val HALF = 0.5f
        const val BYTE = 0xFF
        const val CHROMA_CENTER = 128
        const val LUMA_BLACK = 16
        const val FIXED = 256
        const val LUMA_GAIN = 298
        const val RED_GAIN = 409
        const val GREEN_BLUE_GAIN = 100
        const val GREEN_RED_GAIN = 208
        const val BLUE_GAIN = 516
        const val OPAQUE = 0xFF
        const val ALPHA_SHIFT = 24
        const val RED_SHIFT = 16
        const val GREEN_SHIFT = 8
    }
}
