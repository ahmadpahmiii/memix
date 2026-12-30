package app.memix.engine.video.copies

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Cuts a part out of a video file (L-65) by writing its samples to a new MP4 as they are: nothing is decoded, so ten minutes of 4K take as long as copying the part's bytes. The new file has to
 * begin at a key frame, so it holds a little more than was asked for.
 */
internal class PartCutter(private val filesDir: File, private val dispatcher: CoroutineDispatcher) {
    suspend fun cut(sourcePath: String?, fromUs: Long, untilUs: Long, destination: String): Outcome<LongRange> = withContext(dispatcher) {
        val source = sourcePath?.let { File(filesDir, it) }?.takeIf { it.isFile } ?: return@withContext Outcome.Failure(AppError.NotFound)
        val target = File(filesDir, destination)
        val unfinished = File(filesDir, "$destination.tmp")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            target.parentFile?.mkdirs()
            extractor.setDataSource(source.path)
            val tracks = (0 until extractor.trackCount).associateWith { extractor.getTrackFormat(it) }
            val picture = tracks.keys.first { tracks.mimeOf(it).startsWith("video/") }
            val sound = tracks.keys.firstOrNull { tracks.mimeOf(it).startsWith("audio/") }
            extractor.selectTrack(picture)
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val startUs = extractor.sampleTime.also { if (it < 0) throw IOException("No key frame before $fromUs") }
            if (sound != null) {
                extractor.selectTrack(sound)
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            muxer = MediaMuxer(unfinished.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val format = tracks.getValue(picture)
            if (format.containsKey(MediaFormat.KEY_ROTATION)) muxer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION))
            val places = listOfNotNull(picture, sound).associateWith { muxer.addTrack(tracks.getValue(it)) }
            muxer.start()
            var buffer = ByteBuffer.allocateDirect(FIRST_BUFFER_BYTES)
            val info = MediaCodec.BufferInfo()
            while (extractor.sampleTime in 0..untilUs + TAIL_US) {
                coroutineContext.ensureActive()
                val timeUs = extractor.sampleTime
                // Sound from just before, and pictures that need the ones before the key frame.
                if (timeUs >= startUs) {
                    val size = extractor.sampleSize.toInt()
                    if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect(size * 2)
                    val isKey = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                    info.set(0, extractor.readSampleData(buffer, 0), timeUs - startUs, if (isKey) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(places.getValue(extractor.sampleTrackIndex), buffer, info)
                }
                if (!extractor.advance()) break
            }
            muxer.stop()
            if (!unfinished.renameTo(target)) throw IOException("The part couldn't be named")
            Outcome.Success(startUs..untilUs)
        } catch (e: IOException) {
            failed(e)
        } catch (e: IllegalStateException) {
            // MediaMuxer reports a failed write this way, a full disk among them.
            failed(e)
        } catch (e: IllegalArgumentException) {
            // A kind of picture or sound an MP4 can't hold.
            failed(e)
        } catch (e: NoSuchElementException) {
            failed(e)
        } finally {
            runCatching { muxer?.release() }
            extractor.release()
            unfinished.delete()
        }
    }

    private fun failed(e: Exception): Outcome<LongRange> =
        Outcome.Failure(if (CopyMaker.isLowOnSpace(filesDir)) AppError.StorageFull else AppError.Unexpected(e))

    private fun Map<Int, MediaFormat>.mimeOf(track: Int): String = getValue(track).getString(MediaFormat.KEY_MIME).orEmpty()

    private companion object {
        const val FIRST_BUFFER_BYTES = 1 shl 20

        // Pictures are stored out of order: a later one may stand before the last one that is needed.
        const val TAIL_US = 500_000L
    }
}
