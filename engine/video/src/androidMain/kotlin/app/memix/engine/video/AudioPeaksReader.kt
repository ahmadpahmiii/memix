package app.memix.engine.video

import android.os.Process
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.video.AudioPeaks
import app.memix.core.model.project.MediaRef
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Reads the peaks of a sound for the timeline's waveform (P3-09, [app.memix.core.domain.video.VideoEngine.waveform]): decodes
 * the file's audio once with the phone's own decoder and keeps the peaks in `cache/waveforms/`, so the next open of the project
 * reads a few kilobytes instead of decoding again. Media copies are never changed in place, so a cached file stays right; the
 * file's size and time are in its name anyway. The cache may be cleared by the system: the peaks are then read again.
 */
internal class AudioPeaksReader(
    private val filesDir: File,
    cacheDir: File,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) {
    private val peaksDir = File(cacheDir, "waveforms")

    /** The peaks of [source]; [AppError.NotFound] when its file isn't on the phone, [AppError.Unexpected] when it can't be decoded. */
    suspend fun read(source: MediaRef): Outcome<AudioPeaks> = withContext(dispatcher) {
        val file = source.cachedCopyPath?.let { File(filesDir, it) }?.takeIf { it.isFile } ?: return@withContext Outcome.Failure(AppError.NotFound)
        val cached = File(peaksDir, cacheNameOf(file))
        val peaks = readCached(cached) ?: decodeInBackground(file)?.also { writeCached(cached, it) }
        if (peaks != null) Outcome.Success(peaks) else Outcome.Failure(AppError.Unexpected(IllegalStateException("The sound can't be decoded")))
    }

    // Decoding is a long CPU run that must not compete with the editor's own threads; the dispatcher's thread gets its priority back after.
    private suspend fun decodeInBackground(file: File): AudioPeaks? {
        val before = Process.getThreadPriority(Process.myTid())
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        try {
            return decode(file)
        } finally {
            Process.setThreadPriority(before)
        }
    }

    private suspend fun decode(file: File): AudioPeaks? {
        var accumulator: PeakAccumulator? = null
        val isWhole = SoundDecoder(logger).decode(
            file,
            // The decoder's own numbers win over the file header's (HE-AAC reports its real rate here).
            onFormat = { rate, channels -> accumulator = PeakAccumulator(rate, channels) },
            onSamples = { samples, count, _ -> accumulator?.add(samples, count); true },
        )
        return if (isWhole) accumulator?.finish() else null
    }

    // Header: a tag, the peaks per second, then the profile, one byte per peak and one per strike.
    private fun readCached(file: File): AudioPeaks? {
        if (!file.isFile) return null
        return try {
            val bytes = file.readBytes()
            val header = ByteBuffer.wrap(bytes)
            if (bytes.size < HEADER_BYTES || header.int != CACHE_TAG) return null
            AudioPeaks.fromBytes(header.int, bytes, HEADER_BYTES)
        } catch (e: IOException) {
            logger.debug(TAG, "Waveform cache unreadable (${e::class.simpleName}); decoding again")
            null
        }
    }

    // Written to a temporary name and moved, so a process killed mid-write never leaves half a file to be read.
    private fun writeCached(file: File, peaks: AudioPeaks) {
        try {
            peaksDir.mkdirs()
            val temporary = File(peaksDir, "${file.name}.tmp")
            val levels = peaks.bytes()
            pruneCache()
            temporary.writeBytes(ByteBuffer.allocate(HEADER_BYTES + levels.size).putInt(CACHE_TAG).putInt(peaks.peaksPerSecond).put(levels).array())
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            // Only a cache: the waveform still shows, and the next open decodes again.
            logger.debug(TAG, "Waveform cache not written (${e::class.simpleName})")
        }
    }

    // Only a cache: the oldest files go when the folder is over its cap, so it can't grow with every project ever opened.
    private fun pruneCache() {
        val files = peaksDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= MAX_CACHE_BYTES) return
            total -= file.length()
            file.delete()
        }
    }

    private fun cacheNameOf(file: File): String = "${file.path.hashCode().toUInt().toString(HEX)}-${file.length()}-${file.lastModified()}.peaks"

    private companion object {
        const val TAG = "MemixWaveform"
        const val HEADER_BYTES = 8
        const val CACHE_TAG = 0x4D585033 // "MXP3": the older ones had no profile (L-53) or no strikes (L-45), so they are read again
        const val HEX = 16
        const val MAX_CACHE_BYTES = 5L * 1024 * 1024
    }
}
