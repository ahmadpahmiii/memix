package app.memix.engine.video.reverse

import app.memix.core.domain.Logger
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.FreezeReverseCatalog
import app.memix.engine.video.AppActivity
import app.memix.engine.video.FitFillFraming
import app.memix.engine.video.cfKey
import app.memix.engine.video.MediaException
import app.memix.engine.video.MediaProblem
import app.memix.engine.video.SamplePath
import app.memix.engine.video.abandon
import app.memix.engine.video.awaitForeground
import app.memix.engine.video.cmTimeToMicros
import app.memix.engine.video.finish
import app.memix.engine.video.microsToCMTime
import app.memix.engine.video.problemOf
import app.memix.engine.video.pumpSamples
import app.memix.engine.video.shownSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderStatusFailed
import platform.AVFoundation.AVAssetReaderTrackOutput
import platform.AVFoundation.AVAssetReaderVideoCompositionOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterStatusFailed
import platform.AVFAudio.AVEncoderBitRateKey
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.AVMutableVideoCompositionInstruction
import platform.AVFoundation.AVMutableVideoCompositionLayerInstruction
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.AVVideoAllowFrameReorderingKey
import platform.AVFoundation.AVVideoAverageBitRateKey
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeH264
import platform.AVFoundation.AVVideoCompressionPropertiesKey
import platform.AVFoundation.AVVideoHeightKey
import platform.AVFoundation.AVVideoMaxKeyFrameIntervalKey
import platform.AVFoundation.AVVideoProfileLevelH264HighAutoLevel
import platform.AVFoundation.AVVideoProfileLevelKey
import platform.AVFoundation.AVVideoWidthKey
import platform.AVFoundation.addMutableTrackWithMediaType
import platform.AVFoundation.duration
import platform.AVFoundation.tracksWithMediaType
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreFoundation.CFRelease
import platform.CoreMedia.CMSampleBufferCreateCopyWithNewTiming
import platform.CoreMedia.CMSampleBufferGetFormatDescription
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMSampleBufferGetTotalSampleSize
import platform.CoreMedia.CMSampleBufferRef
import platform.CoreMedia.CMSampleBufferRefVar
import platform.CoreMedia.CMSampleTimingInfo
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreMedia.kCMTimeFlags_Valid
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL

/**
 * Makes the reversed copy of one range of a video (P4-10), the iOS twin of Android's `ReverseCopyMaker`, with AVFoundation only:
 *
 * 1. **Intra pass.** The range is decoded and re-encoded as H.264 in which every frame is a key frame, upright, at most 1080p and 30 fps ([writeIntraFile]).
 * 2. **Turn around.** Every frame of that file stands on its own, so its compressed samples are read back to front in blocks and appended to the new MP4 with
 *    mirrored times ([ReverseMath]), without being decoded or encoded again ([writeReversed]). The sound is read as 16-bit PCM from the original file, each
 *    chunk turned around and the chunks written in reverse order through the writer's AAC encoder, interleaved with the frames.
 *
 * Memory is one block of compressed samples ([BLOCK_BYTES]) plus the sound as PCM (about 10 MB for 60 s of stereo). The disk holds the intra file next to the
 * copy until the end. Runs on a background thread, stops while the app is not in front and when cancelled. Fails with a [ReverseException].
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosReverseCopyMaker(private val logger: Logger) {
    /**
     * Writes the reversed [key] range of [source] to [target], through a ".part.mp4" file next to it that is renamed when whole. [onProgress] gets 0 to 1.
     * Cancelling stops at the next frame and leaves no file behind.
     */
    suspend fun make(key: ReversalKey, source: NSURL, target: NSURL, onProgress: (Float) -> Unit) = withContext(Dispatchers.Default) {
        // The editor refuses a longer range; a longer one here would be a bug or an old draft, and a copy of it would not fit the phone.
        if (key.spanUs > FreezeReverseCatalog.MAX_REVERSE_SOURCE_US + SLACK_US) throw ReverseException("The range is longer than the 60 s limit: ${key.spanUs} µs", tooLong = true)
        val path = target.path ?: throw ReverseException("No cache folder")
        val intra = NSURL.fileURLWithPath("$path.intra.mp4")
        val part = NSURL.fileURLWithPath("$path.part.mp4")
        val files = NSFileManager.defaultManager
        try {
            requireRoomFor(key, path)
            writeIntraFile(key, source, intra) { onProgress(it * INTRA_SHARE) }
            writeReversed(key, source, intra, part) { onProgress(INTRA_SHARE + it * (1f - INTRA_SHARE)) }
            files.removeItemAtURL(target, null)
            if (!files.moveItemAtURL(part, toURL = target, error = null)) throw ReverseException("The copy couldn't be named")
        } catch (e: MediaException) {
            throw ReverseException("The copy couldn't be made: ${e.message}", noSpace = e.problem == MediaProblem.STORAGE_FULL, cause = e)
        } finally {
            files.removeItemAtURL(intra, null)
            files.removeItemAtURL(part, null)
        }
    }

    // About twice the intra file plus a margin, so a full phone says so before half a minute of work, not after it.
    private fun requireRoomFor(key: ReversalKey, path: String) {
        val needed = INTRA_BITRATE_BPS * (key.spanUs / MICROS_PER_SECOND.toDouble()) / BITS_PER_BYTE * 2 + MARGIN_BYTES
        val free = (NSFileManager.defaultManager.attributesOfFileSystemForPath(path.substringBeforeLast('/'), null)?.get("NSFileSystemFreeSize") as? Number)?.toLong() ?: return
        if (free < needed) throw ReverseException("Not enough space: $free of ${needed.toLong()} bytes", noSpace = true)
    }

    private suspend fun writeIntraFile(key: ReversalKey, source: NSURL, intra: NSURL, onProgress: (Float) -> Unit) {
        val asset = AVURLAsset(source, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val sourceTrack = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: throw MediaException(MediaProblem.DECODER, "No picture in the file")
        val shown = sourceTrack.shownSize()
        val scale = min(1.0, MAX_SHORT_SIDE_PX / min(shown.width, shown.height))
        val width = evenAtLeastTwo(shown.width * scale)
        val height = evenAtLeastTwo(shown.height * scale)

        val composition = AVMutableComposition()
        val track = checkNotNull(composition.addMutableTrackWithMediaType(AVMediaTypeVideo, 0)) { "AVFoundation gave no video track" }
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val inserted = track.insertTimeRange(CMTimeRangeMake(microsToCMTime(key.startUs), microsToCMTime(key.spanUs)), sourceTrack, microsToCMTime(0L), error.ptr)
            if (!inserted) throw MediaException(problemOf(error.value, reading = true, leftWhileHolding = false), "The range couldn't be read: ${error.value?.code}")
        }
        val layer = AVMutableVideoCompositionLayerInstruction.videoCompositionLayerInstructionWithAssetTrack(track)
        layer.setTransform(FitFillFraming.fittedTransform(sourceTrack, width.toDouble(), height.toDouble(), FrameFit.FIT), microsToCMTime(0L))
        val instruction = AVMutableVideoCompositionInstruction()
        instruction.setTimeRange(CMTimeRangeMake(microsToCMTime(0L), microsToCMTime(key.spanUs)))
        instruction.setLayerInstructions(listOf(layer))
        val videoComposition = AVMutableVideoComposition()
        videoComposition.setRenderSize(platform.CoreGraphics.CGSizeMake(width.toDouble(), height.toDouble()))
        videoComposition.setFrameDuration(CMTimeMake(1, FRAME_RATE))
        videoComposition.setInstructions(listOf(instruction))

        val reader = readerOf(composition)
        val output = AVAssetReaderVideoCompositionOutput(listOf(track), mapOf(cfKey(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_32BGRA))
        output.setVideoComposition(videoComposition)
        reader.addOutput(output)
        val writer = writerOf(intra)
        val input = AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeVideo, intraVideoSettings(width, height))
        input.setExpectsMediaDataInRealTime(false)
        writer.addInput(input)
        try {
            pumpSamples(reader, writer, listOf(SamplePath(output, input, isVideo = true))) { timeUs -> onProgress((timeUs.toFloat() / key.spanUs).coerceIn(0f, 1f)) }
        } catch (e: Exception) {
            reader.cancelReading()
            writer.abandon()
            throw e
        }
    }

    private fun intraVideoSettings(width: Int, height: Int): Map<Any?, Any?> = mapOf(
        AVVideoCodecKey to AVVideoCodecTypeH264,
        AVVideoWidthKey to width,
        AVVideoHeightKey to height,
        AVVideoCompressionPropertiesKey to mapOf(
            AVVideoAverageBitRateKey to INTRA_BITRATE_BPS,
            // Every frame a key frame, in presentation order: what lets the frames be read and written back to front.
            AVVideoMaxKeyFrameIntervalKey to 1,
            AVVideoAllowFrameReorderingKey to false,
            AVVideoProfileLevelKey to AVVideoProfileLevelH264HighAutoLevel,
        ),
    )

    /** What the scan of the intra file found: each frame's start and compressed size, and the format its samples share. */
    private class Scan(val startsUs: LongArray, val sizes: IntArray, val format: platform.CoreMedia.CMFormatDescriptionRef?)

    private suspend fun writeReversed(key: ReversalKey, source: NSURL, intra: NSURL, output: NSURL, onProgress: (Float) -> Unit) {
        val intraAsset = AVURLAsset(intra, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val intraTrack = intraAsset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: throw ReverseException("The intra file has no picture")
        val scan = scan(intraAsset, intraTrack)
        // From here the scan holds a retained format; every way out lets go of it.
        var sound: ReversedSound? = null
        try {
            val span = ReverseMath.spanOf(scan.startsUs, FALLBACK_FRAME_US)
            val reversedStarts = ReverseMath.reversedStartsUs(scan.startsUs, span)
            sound = ReversedSound.read(source, key, span)

            val writer = writerOf(output)
            val videoInput = AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeVideo, null, sourceFormatHint = scan.format)
            videoInput.setExpectsMediaDataInRealTime(false)
            writer.addInput(videoInput)
            val soundInput = sound?.let {
                AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeAudio, aacSettings(), sourceFormatHint = it.format).also { input ->
                    input.setExpectsMediaDataInRealTime(false)
                    writer.addInput(input)
                }
            }
            try {
                if (!writer.startWriting()) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The copy couldn't be started: ${writer.error?.code}")
                writer.startSessionAtSourceTime(microsToCMTime(0L))
                val soundFeed = sound?.let { SoundFeed(it, checkNotNull(soundInput), writer) }
                writeBlocks(intraAsset, intraTrack, scan, reversedStarts, span, videoInput, writer, soundFeed, onProgress)
                videoInput.markAsFinished()
                soundFeed?.finish()
                finish(writer)
            } catch (e: Exception) {
                writer.abandon()
                throw e
            }
        } finally {
            sound?.release()
            scan.format?.let { CFRelease(it) }
        }
    }

    private fun aacSettings(): Map<Any?, Any?> = mapOf(
        AVFormatIDKey to kAudioFormatMPEG4AAC,
        AVSampleRateKey to ReversedSound.SAMPLE_RATE,
        AVNumberOfChannelsKey to ReversedSound.CHANNELS,
        AVEncoderBitRateKey to AAC_BITRATE_BPS,
    )

    // One walk over the intra file without keeping any picture: every frame's start and size.
    private suspend fun scan(asset: AVURLAsset, track: AVAssetTrack): Scan {
        val reader = readerOf(asset)
        val output = AVAssetReaderTrackOutput(track, null)
        output.setAlwaysCopiesSampleData(false)
        reader.addOutput(output)
        if (!reader.startReading()) throw MediaException(problemOf(reader.error, reading = true, leftWhileHolding = false), "The intra file couldn't be read: ${reader.error?.code}")
        val starts = ArrayList<Long>()
        val sizes = ArrayList<Int>()
        var format: platform.CoreMedia.CMFormatDescriptionRef? = null
        try {
            while (true) {
                coroutineContext.ensureActive()
                val more = autoreleasepool {
                    val sample = output.copyNextSampleBuffer() ?: return@autoreleasepool false
                    try {
                        if (format == null) format = CMSampleBufferGetFormatDescription(sample)?.also { platform.CoreFoundation.CFRetain(it) }
                        starts += cmTimeToMicros(CMSampleBufferGetPresentationTimeStamp(sample))
                        sizes += CMSampleBufferGetTotalSampleSize(sample).toInt()
                    } finally {
                        CFRelease(sample)
                    }
                    true
                }
                if (!more) break
            }
            if (reader.status == AVAssetReaderStatusFailed) throw MediaException(problemOf(reader.error, reading = true, leftWhileHolding = false), "The intra file stopped: ${reader.error?.code}")
            if (starts.isEmpty()) throw ReverseException("The intra file has no frames")
        } catch (e: Exception) {
            format?.let { CFRelease(it) }
            throw e
        }
        return Scan(starts.toLongArray(), sizes.toIntArray(), format)
    }

    // Blocks of frames from the end of the file: each read forward into memory (a reader over just that time range) and written back to front.
    private suspend fun writeBlocks(
        asset: AVURLAsset,
        track: AVAssetTrack,
        scan: Scan,
        reversedStarts: LongArray,
        spanUs: Long,
        input: AVAssetWriterInput,
        writer: AVAssetWriter,
        soundFeed: SoundFeed?,
        onProgress: (Float) -> Unit,
    ) {
        var written = 0
        for (block in ReverseMath.blocksFromEnd(scan.sizes, BLOCK_BYTES)) {
            coroutineContext.ensureActive()
            val samples = readBlock(asset, track, scan, block)
            try {
                for (frame in block.reversed()) {
                    val durationUs = (if (frame + 1 < scan.startsUs.size) scan.startsUs[frame + 1] else spanUs) - scan.startsUs[frame]
                    awaitReady(input, writer)
                    autoreleasepool {
                        val turned = withNewTiming(samples[frame - block.first], reversedStarts[frame], durationUs)
                        val appended = input.appendSampleBuffer(turned)
                        CFRelease(turned)
                        if (!appended) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The copy stopped: ${writer.error?.code}")
                        soundFeed?.feedUpTo(reversedStarts[frame] + SOUND_LEAD_US)
                    }
                    written++
                }
            } finally {
                samples.forEach { CFRelease(it) }
            }
            onProgress(written.toFloat() / scan.sizes.size)
        }
    }

    // The frames of [block], in the order they were encoded; a block that comes back short means the file is damaged.
    private suspend fun readBlock(asset: AVURLAsset, track: AVAssetTrack, scan: Scan, block: IntRange): List<CMSampleBufferRef> {
        val reader = readerOf(asset)
        // Halfway between neighbouring frames, so no frame sits on a boundary.
        val fromUs = if (block.first == 0) 0L else (scan.startsUs[block.first - 1] + scan.startsUs[block.first]) / 2
        val toUs = if (block.last == scan.startsUs.lastIndex) Long.MAX_VALUE / 4 else (scan.startsUs[block.last] + scan.startsUs[block.last + 1]) / 2
        reader.setTimeRange(CMTimeRangeMake(microsToCMTime(fromUs), microsToCMTime(if (toUs > Long.MAX_VALUE / 8) INDEFINITE_US else toUs - fromUs)))
        val output = AVAssetReaderTrackOutput(track, null)
        output.setAlwaysCopiesSampleData(false)
        reader.addOutput(output)
        if (!reader.startReading()) throw MediaException(problemOf(reader.error, reading = true, leftWhileHolding = false), "A block couldn't be read: ${reader.error?.code}")
        val samples = ArrayList<CMSampleBufferRef>(block.count())
        try {
            while (true) {
                coroutineContext.ensureActive()
                samples += output.copyNextSampleBuffer() ?: break
            }
            if (samples.size != block.count()) throw ReverseException("A block of the intra file came back with ${samples.size} of ${block.count()} frames")
            return samples
        } catch (e: Exception) {
            samples.forEach { CFRelease(it) }
            reader.cancelReading()
            throw e
        }
    }

    private suspend fun awaitReady(input: AVAssetWriterInput, writer: AVAssetWriter) {
        while (!input.readyForMoreMediaData) {
            coroutineContext.ensureActive()
            awaitForeground()
            if (writer.status == AVAssetWriterStatusFailed) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The copy failed: ${writer.error?.code}")
            delay(WAIT_MS)
        }
    }

    private fun withNewTiming(sample: CMSampleBufferRef, startUs: Long, durationUs: Long): CMSampleBufferRef = memScoped {
        val timing = alloc<CMSampleTimingInfo>()
        timing.presentationTimeStamp.set(startUs)
        // Every frame is a key frame in presentation order, so decoding order is the same.
        timing.decodeTimeStamp.set(startUs)
        timing.duration.set(durationUs)
        val out = alloc<CMSampleBufferRefVar>()
        val status = CMSampleBufferCreateCopyWithNewTiming(null, sample, 1, timing.ptr, out.ptr)
        out.value?.takeIf { status == 0 } ?: throw ReverseException("A frame couldn't be re-timed (status $status)")
    }

    private fun readerOf(asset: platform.AVFoundation.AVAsset): AVAssetReader = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        AVAssetReader(asset, error.ptr) ?: throw MediaException(problemOf(error.value, reading = true, leftWhileHolding = false), "No reader: ${error.value?.code}")
    }

    private fun writerOf(url: NSURL): AVAssetWriter = memScoped {
        NSFileManager.defaultManager.removeItemAtURL(url, null)
        val error = alloc<ObjCObjectVar<NSError?>>()
        AVAssetWriter(url, AVFileTypeMPEG4, error.ptr) ?: throw MediaException(problemOf(error.value, reading = false, leftWhileHolding = false), "No writer: ${error.value?.code}")
    }

    private fun evenAtLeastTwo(length: Double): Int = max(2, (length / 2).roundToInt() * 2)

    private companion object {
        const val INTRA_BITRATE_BPS = 30_000_000
        const val AAC_BITRATE_BPS = 128_000
        const val MAX_SHORT_SIDE_PX = 1080.0
        const val FRAME_RATE = 30
        const val INTRA_SHARE = 0.85f
        const val BLOCK_BYTES = 24L * 1024 * 1024
        const val MARGIN_BYTES = 100L * 1024 * 1024
        const val FALLBACK_FRAME_US = 33_333L
        const val SLACK_US = 1_000L
        const val MICROS_PER_SECOND = 1_000_000L
        const val BITS_PER_BYTE = 8
        const val WAIT_MS = 4L

        /** How far ahead of the frame being written the sound is fed, so the writer never waits for one input while the other is full. */
        const val SOUND_LEAD_US = 500_000L

        /** A reader's range that runs to the end of the file. */
        const val INDEFINITE_US = 4_000_000_000L
    }
}

/** Sets a [platform.CoreMedia.CMTime] inside a struct to [us] microseconds. */
@OptIn(ExperimentalForeignApi::class)
private fun platform.CoreMedia.CMTime.set(us: Long) {
    value = us
    timescale = 1_000_000
    flags = kCMTimeFlags_Valid
    epoch = 0
}
