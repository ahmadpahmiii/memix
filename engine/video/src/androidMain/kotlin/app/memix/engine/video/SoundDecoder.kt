package app.memix.engine.video

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import app.memix.core.domain.Logger
import java.io.File
import java.io.IOException
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Decodes the sound of a file with the phone's own decoder to 16-bit samples: for the waveform (P3-09) and for writing down what is said (L-56). Not main-safe. */
internal class SoundDecoder(private val logger: Logger) {
    /**
     * Decodes the first sound track of [file] from about [fromUs] on (never later). [onFormat] tells the sample rate and the channels before the first samples; [onSamples] gets interleaved samples,
     * how many of the array count, and the time of the first, and says whether to go on. False when the file has no sound this phone can decode.
     */
    suspend fun decode(file: File, fromUs: Long = 0L, onFormat: (rate: Int, channels: Int) -> Unit, onSamples: (samples: ShortArray, count: Int, atUs: Long) -> Boolean): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).mimeType().startsWith("audio/") } ?: return false
            extractor.selectTrack(track)
            if (fromUs > 0) extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val format = extractor.getTrackFormat(track)
            decoder = MediaCodec.createDecoderByType(format.mimeType()).also {
                it.configure(format, null, null, 0)
                it.start()
            }
            onFormat(format.intOr(MediaFormat.KEY_SAMPLE_RATE, DEFAULT_SAMPLE_RATE), format.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1))
            decodeAll(extractor, decoder, onFormat, onSamples)
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            logger.debug(TAG, "${file.name} can't be read (${e::class.simpleName})")
            return false
        } catch (e: IllegalStateException) {
            // MediaCodec and MediaExtractor report a file they can't decode like this.
            logger.debug(TAG, "${file.name} can't be decoded (${e::class.simpleName})")
            return false
        } catch (e: IllegalArgumentException) {
            logger.debug(TAG, "${file.name} has no usable audio (${e::class.simpleName})")
            return false
        } finally {
            decoder?.let {
                runCatching { it.stop() }
                it.release()
            }
            extractor.release()
        }
    }

    // The usual synchronous decode loop: feed the extractor's samples in, read PCM out, until the decoder says it's done.
    private suspend fun decodeAll(extractor: MediaExtractor, decoder: MediaCodec, onFormat: (Int, Int) -> Unit, onSamples: (ShortArray, Int, Long) -> Boolean) {
        val info = MediaCodec.BufferInfo()
        var samples = ShortArray(0)
        var floatSamples = FloatArray(0)
        var isFloat = false
        var inputDone = false
        var outputDone = false
        var idleOutputs = 0
        val started = TimeSource.Monotonic.markNow()
        while (!outputDone) {
            currentCoroutineContext().ensureActive()
            // A decoder that stops answering, or a file that never ends, must not hold the thread for good.
            check(idleOutputs < MAX_IDLE_OUTPUTS && started.elapsedNow() < MAX_DECODE_TIME) { "the decoder stalled" }
            if (!inputDone) inputDone = feedInput(extractor, decoder)
            val index = decoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
            idleOutputs = if (index == MediaCodec.INFO_TRY_AGAIN_LATER) idleOutputs + 1 else 0
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val output = decoder.outputFormat
                    isFloat = output.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) == AudioFormat.ENCODING_PCM_FLOAT
                    onFormat(output.intOr(MediaFormat.KEY_SAMPLE_RATE, DEFAULT_SAMPLE_RATE), output.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1))
                }
                index >= 0 -> {
                    val buffer = decoder.getOutputBuffer(index)
                    outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (buffer != null && info.size > 0) {
                        buffer.position(info.offset).limit(info.offset + info.size)
                        val count = info.size / (if (isFloat) Float.SIZE_BYTES else Short.SIZE_BYTES)
                        if (samples.size < count) samples = ShortArray(count)
                        if (isFloat) {
                            if (floatSamples.size < count) floatSamples = FloatArray(count)
                            buffer.order(ByteOrder.nativeOrder()).asFloatBuffer().get(floatSamples, 0, count)
                            for (i in 0 until count) samples[i] = (floatSamples[i].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                        } else {
                            buffer.order(ByteOrder.nativeOrder()).asShortBuffer().get(samples, 0, count)
                        }
                        if (!onSamples(samples, count, info.presentationTimeUs)) outputDone = true
                    }
                    decoder.releaseOutputBuffer(index, false)
                }
            }
        }
    }

    /** Queues the next compressed sample, or the end of the stream; true once the end was queued. */
    private fun feedInput(extractor: MediaExtractor, decoder: MediaCodec): Boolean {
        val index = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
        if (index < 0) return false
        val buffer = decoder.getInputBuffer(index) ?: return false
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    private fun MediaFormat.mimeType(): String = getString(MediaFormat.KEY_MIME).orEmpty()

    private fun MediaFormat.intOr(key: String, fallback: Int): Int = if (containsKey(key)) getInteger(key) else fallback

    private companion object {
        const val TAG = "MemixSoundDecoder"
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val DEFAULT_SAMPLE_RATE = 44_100
        const val MAX_IDLE_OUTPUTS = 500
        val MAX_DECODE_TIME = 90.seconds
    }
}
