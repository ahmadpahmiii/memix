package app.memix.engine.video

import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.video.AudioPeaks
import app.memix.core.model.project.MediaRef
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVLinearPCMIsNonInterleavedKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderStatusFailed
import platform.AVFoundation.AVAssetReaderTrackOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.tracksWithMediaType
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreFoundation.CFRelease
import platform.CoreMedia.CMBlockBufferCopyDataBytes
import platform.CoreMedia.CMBlockBufferGetDataLength
import platform.CoreMedia.CMSampleBufferGetDataBuffer
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.posix.memcpy

/**
 * Reads the peaks of a sound for the timeline's waveform (P3-09, [app.memix.core.domain.video.VideoEngine.waveform]), the iOS twin of Android's
 * `AudioPeaksReader`: decodes the file's audio once with `AVAssetReader` to 16-bit stereo PCM and feeds the shared [PeakAccumulator], which makes the same
 * 100 peaks a second, scaled to the loudest, as Android does. The peaks are kept in `Caches/waveforms/` (the system may clear it: they are then read again);
 * the file's size and time are in the cache name, and the file format is Android's: a tag, the peaks per second, then the profile, one byte per peak and one per strike.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosPeaksReader(private val logger: Logger) {
    /** The peaks of [source]; [AppError.NotFound] when its file isn't on the phone, [AppError.Unexpected] when it can't be decoded. */
    suspend fun read(source: MediaRef): Outcome<AudioPeaks> = withContext(Dispatchers.Default) {
        val url = source.cachedCopyPath?.let { IosAppFiles.existingFile(it) } ?: return@withContext Outcome.Failure(AppError.NotFound)
        val cache = cacheFileOf(url)
        val peaks = cache?.let(::readCached) ?: decode(url)?.also { found -> cache?.let { writeCached(it, found) } }
        if (peaks != null) Outcome.Success(peaks) else Outcome.Failure(AppError.Unexpected(IllegalStateException("The sound can't be decoded")))
    }

    private suspend fun decode(url: NSURL): AudioPeaks? {
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val track = asset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack ?: return null
        val reader = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVAssetReader(asset, error.ptr)
        } ?: return null
        val output = AVAssetReaderTrackOutput(track, pcmSettings())
        output.setAlwaysCopiesSampleData(false)
        if (!reader.canAddOutput(output)) return null
        reader.addOutput(output)
        if (!reader.startReading()) {
            logger.debug(TAG, "Waveform: the sound can't be read (${reader.error?.code})")
            return null
        }
        val accumulator = PeakAccumulator(SAMPLE_RATE, CHANNELS)
        var samples = ShortArray(INITIAL_SAMPLES)
        val started = TimeSource.Monotonic.markNow()
        // Checked before cancelReading below, which sets the status to cancelled.
        var failed = false
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                // A file that never ends must not hold the thread for good.
                if (started.elapsedNow() > MAX_DECODE_TIME) return null
                val count = autoreleasepool {
                    val sample = output.copyNextSampleBuffer() ?: return@autoreleasepool -1
                    try {
                        val block = CMSampleBufferGetDataBuffer(sample) ?: return@autoreleasepool 0
                        val bytes = CMBlockBufferGetDataLength(block).toInt()
                        val shorts = bytes / BYTES_PER_SAMPLE
                        if (samples.size < shorts) samples = ShortArray(shorts)
                        val status = samples.usePinned { CMBlockBufferCopyDataBytes(block, 0u, (shorts * BYTES_PER_SAMPLE).toULong(), it.addressOf(0)) }
                        if (status == 0) shorts else 0
                    } finally {
                        CFRelease(sample)
                    }
                }
                if (count < 0) break
                accumulator.add(samples, count)
            }
            failed = reader.status == AVAssetReaderStatusFailed
        } finally {
            // Every exit lets the reader go: a finished read, a time-out, a failure and a cancel.
            reader.cancelReading()
        }
        // A read that failed part-way would show half a waveform: better none, the spec's answer for a sound that can't be decoded.
        if (failed) return null
        return accumulator.finish()
    }

    private fun pcmSettings(): Map<Any?, Any?> = mapOf(
        AVFormatIDKey to kAudioFormatLinearPCM,
        AVLinearPCMBitDepthKey to BYTES_PER_SAMPLE * 8,
        AVLinearPCMIsFloatKey to false,
        AVLinearPCMIsBigEndianKey to false,
        AVLinearPCMIsNonInterleavedKey to false,
        AVSampleRateKey to SAMPLE_RATE.toDouble(),
        AVNumberOfChannelsKey to CHANNELS,
    )

    private fun cacheFolder(): String? {
        val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        return "$caches/waveforms"
    }

    private fun cacheFileOf(url: NSURL): NSURL? {
        val folder = cacheFolder() ?: return null
        val path = url.path.orEmpty()
        val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(path, null) ?: return null
        val size = (attributes[NSFileSize] as? Number)?.toLong() ?: 0L
        val modified = (attributes[NSFileModificationDate] as? NSDate)?.timeIntervalSinceReferenceDate?.toLong() ?: 0L
        return NSURL.fileURLWithPath("$folder/${path.hashCode().toUInt().toString(HEX)}-$size-$modified.peaks")
    }

    private fun readCached(file: NSURL): AudioPeaks? {
        val data = NSData.dataWithContentsOfURL(file) ?: return null
        val length = data.length.toInt()
        if (length < HEADER_BYTES) return null
        val bytes = ByteArray(length)
        bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        if (intAt(bytes, 0) != CACHE_TAG) return null
        return AudioPeaks.fromBytes(intAt(bytes, Int.SIZE_BYTES), bytes, HEADER_BYTES)
    }

    // Written to a temporary name and moved, so a process killed mid-write never leaves half a file to be read.
    private fun writeCached(file: NSURL, peaks: AudioPeaks) {
        val folder = cacheFolder() ?: return
        val files = NSFileManager.defaultManager
        files.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
        pruneCache(folder)
        val levels = peaks.bytes()
        val bytes = ByteArray(HEADER_BYTES + levels.size)
        putInt(bytes, 0, CACHE_TAG)
        putInt(bytes, Int.SIZE_BYTES, peaks.peaksPerSecond)
        levels.copyInto(bytes, HEADER_BYTES)
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        // Only a cache: the waveform still shows, and the next open decodes again.
        if (!data.writeToURL(file, atomically = true)) logger.debug(TAG, "Waveform cache not written")
    }

    // Only a cache: the oldest files go when the folder is over its cap, so it can't grow with every project ever opened.
    private fun pruneCache(folder: String) {
        val files = NSFileManager.defaultManager
        val entries = (files.contentsOfDirectoryAtPath(folder, null) as? List<*>)?.filterIsInstance<String>().orEmpty().mapNotNull { name ->
            val attributes = files.attributesOfItemAtPath("$folder/$name", null) ?: return@mapNotNull null
            Triple(name, (attributes[NSFileSize] as? Number)?.toLong() ?: 0L, (attributes[NSFileModificationDate] as? NSDate)?.timeIntervalSinceReferenceDate ?: 0.0)
        }.sortedBy { it.third }
        var total = entries.sumOf { it.second }
        for ((name, size, _) in entries) {
            if (total <= MAX_CACHE_BYTES) return
            files.removeItemAtPath("$folder/$name", null)
            total -= size
        }
    }

    private fun intAt(bytes: ByteArray, at: Int): Int =
        (bytes[at].toInt() and BYTE) shl 24 or ((bytes[at + 1].toInt() and BYTE) shl 16) or ((bytes[at + 2].toInt() and BYTE) shl 8) or (bytes[at + 3].toInt() and BYTE)

    private fun putInt(bytes: ByteArray, at: Int, value: Int) {
        bytes[at] = (value ushr 24).toByte()
        bytes[at + 1] = (value ushr 16).toByte()
        bytes[at + 2] = (value ushr 8).toByte()
        bytes[at + 3] = value.toByte()
    }

    private companion object {
        const val TAG = "MemixWaveform"
        const val SAMPLE_RATE = 44_100
        const val CHANNELS = 2
        const val BYTES_PER_SAMPLE = 2
        const val INITIAL_SAMPLES = 32_768
        const val HEADER_BYTES = 8
        const val CACHE_TAG = 0x4D585033 // "MXP3", as Android's cache
        const val HEX = 16
        const val BYTE = 0xFF
        const val MAX_CACHE_BYTES = 5L * 1024 * 1024
        val MAX_DECODE_TIME = 90.seconds
    }
}
