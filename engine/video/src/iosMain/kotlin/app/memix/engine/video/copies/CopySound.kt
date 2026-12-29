package app.memix.engine.video.copies

import app.memix.engine.video.AppActivity
import app.memix.engine.video.MediaException
import app.memix.engine.video.awaitForeground
import app.memix.engine.video.microsToCMTime
import app.memix.engine.video.problemOf
import kotlin.coroutines.coroutineContext
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVLinearPCMIsNonInterleavedKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderTrackOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterStatusFailed
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.tracksWithMediaType
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreMedia.CMBlockBufferCopyDataBytes
import platform.CoreMedia.CMBlockBufferCreateWithMemoryBlock
import platform.CoreMedia.CMBlockBufferGetDataLength
import platform.CoreMedia.CMBlockBufferRefVar
import platform.CoreMedia.CMBlockBufferReplaceDataBytes
import platform.CoreMedia.CMFormatDescriptionRef
import platform.CoreMedia.CMSampleBufferCreate
import platform.CoreMedia.CMSampleBufferGetDataBuffer
import platform.CoreMedia.CMSampleBufferGetFormatDescription
import platform.CoreMedia.CMSampleBufferGetNumSamples
import platform.CoreMedia.CMSampleBufferRef
import platform.CoreMedia.CMSampleBufferRefVar
import platform.CoreMedia.CMSampleTimingInfo
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreMedia.kCMBlockBufferAssureMemoryNowFlag
import platform.CoreMedia.kCMTimeFlags_Valid
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.posix.size_tVar

/**
 * The sound of a prepared copy's range in memory: the file's sound as 16-bit interleaved PCM at [SAMPLE_RATE], in the chunks the reader returned. For a reversed copy (P4-10) each is
 * turned around frame by frame and the chunks are kept last first, so playing them in this order is the whole range backward. About 10 MB for 60 s of stereo.
 * A source with more than two channels is mixed down by the reader. Reversed, the sound is placed to END where the picture ends ([startFrame]): the file's
 * silent tail (a sound shorter than its picture) becomes a silent lead-in, which is what keeps the lips in step.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class CopySound private constructor(private val chunks: List<Chunk>, val format: CMFormatDescriptionRef, val startFrame: Long) {
    private class Chunk(val bytes: ByteArray, val frames: Int)

    /** Lets go of the format the sound kept. */
    fun release() = CFRelease(format)

    /** The sound's chunks as writer samples in order; fed to [input] by [SoundFeed]. */
    internal fun chunkCount(): Int = chunks.size

    internal fun sampleOf(index: Int, startFrame: Long): Pair<CMSampleBufferRef, Int> {
        val chunk = chunks[index]
        return pcmSample(chunk.bytes, chunk.frames, startFrame, format) to chunk.frames
    }

    companion object {
        const val SAMPLE_RATE = 44_100.0
        private const val MICROS_PER_SECOND = 1_000_000L
        const val CHANNELS = 2
        private const val BYTES_PER_SAMPLE = 2
        private const val BYTES_PER_FRAME = CHANNELS * BYTES_PER_SAMPLE

        /** The sound of [key]'s range in [source], or null when the file has none (the copy is then silent, as the original was). */
        suspend fun read(source: NSURL, key: CopyKey, spanUs: Long): CopySound? {
            val asset = AVURLAsset(source, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
            val chunks = ArrayList<Chunk>()
            var format: CMFormatDescriptionRef? = null
            try {
                readPcm(asset, key.startUs, key.spanUs) { sample ->
                    if (format == null) format = CMSampleBufferGetFormatDescription(sample)?.also { CFRetain(it) }
                    chunkOf(sample, backward = key.reversed)?.let { chunks += it }
                    true
                }
            } catch (e: Exception) {
                format?.let { CFRelease(it) }
                throw e
            }
            val shared = format ?: return null
            if (chunks.isEmpty()) {
                CFRelease(shared)
                return null
            }
            val totalFrames = chunks.sumOf { it.frames.toLong() }
            val spanFrames = (spanUs * SAMPLE_RATE / MICROS_PER_SECOND).toLong()
            if (!key.reversed) return CopySound(chunks, shared, startFrame = 0L)
            chunks.reverse()
            return CopySound(chunks, shared, startFrame = maxOf(0L, spanFrames - totalFrames))
        }

        // The chunk's bytes, copied out of the reader's buffer and, for a reversed copy, turned around frame by frame.
        private fun chunkOf(sample: CMSampleBufferRef, backward: Boolean): Chunk? {
            val frames = CMSampleBufferGetNumSamples(sample).toInt()
            val block = CMSampleBufferGetDataBuffer(sample) ?: return null
            val length = CMBlockBufferGetDataLength(block).toInt()
            if (frames <= 0 || length < frames * BYTES_PER_FRAME) return null
            val bytes = ByteArray(frames * BYTES_PER_FRAME)
            val status = bytes.usePinned { CMBlockBufferCopyDataBytes(block, 0u, bytes.size.toULong(), it.addressOf(0)) }
            if (status != 0) return null
            if (backward) reverseFrames(bytes)
            return Chunk(bytes, frames)
        }

        private fun reverseFrames(bytes: ByteArray) {
            var low = 0
            var high = bytes.size - BYTES_PER_FRAME
            while (low < high) {
                for (i in 0 until BYTES_PER_FRAME) {
                    val held = bytes[low + i]
                    bytes[low + i] = bytes[high + i]
                    bytes[high + i] = held
                }
                low += BYTES_PER_FRAME
                high -= BYTES_PER_FRAME
            }
        }

        // PCM bytes as a sample buffer the writer's encoder takes: [frames] frames starting [startFrame] frames into the file.
        private fun pcmSample(bytes: ByteArray, frames: Int, startFrame: Long, format: CMFormatDescriptionRef): CMSampleBufferRef = memScoped {
            val block = alloc<CMBlockBufferRefVar>()
            val blockStatus = CMBlockBufferCreateWithMemoryBlock(null, null, bytes.size.toULong(), null, null, 0u, bytes.size.toULong(), kCMBlockBufferAssureMemoryNowFlag, block.ptr)
            val data = block.value
            if (blockStatus != 0 || data == null) throw CopyException("The sound's memory couldn't be allocated (status $blockStatus)", noSpace = true)
            try {
                bytes.usePinned { CMBlockBufferReplaceDataBytes(it.addressOf(0), data, 0u, bytes.size.toULong()) }
                val timing = alloc<CMSampleTimingInfo>()
                timing.duration.apply { value = 1; timescale = SAMPLE_RATE.toInt(); flags = kCMTimeFlags_Valid; epoch = 0 }
                timing.presentationTimeStamp.apply { value = startFrame; timescale = SAMPLE_RATE.toInt(); flags = kCMTimeFlags_Valid; epoch = 0 }
                timing.decodeTimeStamp.apply { value = 0; timescale = 0; flags = 0u; epoch = 0 }
                val frameSize = alloc<size_tVar>()
                frameSize.value = BYTES_PER_FRAME.toULong()
                val out = alloc<CMSampleBufferRefVar>()
                val status = CMSampleBufferCreate(null, data, true, null, null, format, frames.toLong(), 1, timing.ptr, 1, frameSize.ptr, out.ptr)
                out.value?.takeIf { status == 0 } ?: throw CopyException("A piece of sound couldn't be made (status $status)")
            } finally {
                CFRelease(data)
            }
        }
    }
}

/**
 * Hands [onBuffer] the sound of [asset] from [startUs] on, [spanUs] of it, as 16-bit interleaved PCM at [CopySound.SAMPLE_RATE] in [CopySound.CHANNELS] channels, until it answers false.
 * Returns false when the file has no sound. A source with more channels is mixed down by the reader.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal suspend fun readPcm(asset: AVURLAsset, startUs: Long, spanUs: Long, onBuffer: (CMSampleBufferRef) -> Boolean): Boolean {
    val track = asset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack ?: return false
    val reader = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        AVAssetReader(asset, error.ptr) ?: throw MediaException(problemOf(error.value, reading = true, leftWhileHolding = false), "No sound reader")
    }
    reader.setTimeRange(CMTimeRangeMake(microsToCMTime(startUs), microsToCMTime(spanUs)))
    val output = AVAssetReaderTrackOutput(track, PCM_SETTINGS)
    output.setAlwaysCopiesSampleData(false)
    reader.addOutput(output)
    if (!reader.startReading()) throw MediaException(problemOf(reader.error, reading = true, leftWhileHolding = false), "The sound couldn't be read: ${reader.error?.code}")
    while (true) {
        coroutineContext.ensureActive()
        val more = autoreleasepool {
            val sample = output.copyNextSampleBuffer() ?: return@autoreleasepool false
            try {
                onBuffer(sample)
            } finally {
                CFRelease(sample)
            }
        }
        if (!more) return true
    }
}

private val PCM_SETTINGS: Map<Any?, Any?> = mapOf(
    AVFormatIDKey to kAudioFormatLinearPCM,
    AVLinearPCMBitDepthKey to 16,
    AVLinearPCMIsFloatKey to false,
    AVLinearPCMIsBigEndianKey to false,
    AVLinearPCMIsNonInterleavedKey to false,
    AVSampleRateKey to CopySound.SAMPLE_RATE,
    AVNumberOfChannelsKey to CopySound.CHANNELS,
)

/**
 * Feeds a [CopySound] to its writer input alongside the frames: [feedUpTo] sends the chunks that start before a time, as far as the input takes them
 * (it never waits), and [finish] sends the rest and closes the input. The writer wants both inputs fed in step with time; the frames call this after each one.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class SoundFeed(private val sound: CopySound, private val input: AVAssetWriterInput, private val writer: AVAssetWriter) {
    private var next = 0
    private var framesFed = sound.startFrame

    fun feedUpTo(untilUs: Long) {
        while (next < sound.chunkCount() && framesFed * MICROS_PER_SECOND / CopySound.SAMPLE_RATE.toLong() <= untilUs && input.readyForMoreMediaData) append()
    }

    suspend fun finish() {
        while (next < sound.chunkCount()) {
            coroutineContext.ensureActive()
            awaitForeground()
            if (writer.status == AVAssetWriterStatusFailed) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The copy failed: ${writer.error?.code}")
            if (input.readyForMoreMediaData) append() else delay(WAIT_MS)
        }
        input.markAsFinished()
    }

    private fun append() {
        val (sample, frames) = sound.sampleOf(next, framesFed)
        val appended = input.appendSampleBuffer(sample)
        CFRelease(sample)
        if (!appended) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The sound stopped: ${writer.error?.code}")
        framesFed += frames
        next++
    }

    private companion object {
        const val MICROS_PER_SECOND = 1_000_000L
        const val WAIT_MS = 4L
    }
}
