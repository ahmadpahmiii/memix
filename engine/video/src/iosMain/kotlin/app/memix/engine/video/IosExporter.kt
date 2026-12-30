package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.Sharer
import app.memix.core.domain.video.EXPORT_AUDIO_BITRATE_BPS
import app.memix.core.domain.video.ExportDestination
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.ExportOutcome
import app.memix.core.domain.video.ExportSettings
import app.memix.core.domain.video.ExportedVideo
import app.memix.core.domain.video.SavedTo
import app.memix.core.domain.video.VideoCodec
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.engine.video.compositor.CompositorAssets
import app.memix.engine.video.compositor.CompositorFraming
import app.memix.engine.video.compositor.IOS_VIDEO_DECODER_BUDGET
import app.memix.engine.video.compositor.SharedCoreImage
import app.memix.engine.video.copies.CopyKey
import app.memix.engine.video.copies.CopyOutcome
import app.memix.engine.video.copies.IosPreparedCopies
import app.memix.engine.video.copies.PreparedPiece
import app.memix.engine.video.copies.copyKeys
import app.memix.engine.video.copies.withPreparedClips
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVEncoderBitRateKey
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVLinearPCMIsNonInterleavedKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderAudioMixOutput
import platform.AVFoundation.AVAssetReaderVideoCompositionOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAudioTimePitchAlgorithmSpectral
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVVideoAverageBitRateKey
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeH264
import platform.AVFoundation.AVVideoCodecTypeHEVC
import platform.AVFoundation.AVVideoColorPrimariesKey
import platform.AVFoundation.AVVideoColorPrimaries_ITU_R_709_2
import platform.AVFoundation.AVVideoColorPropertiesKey
import platform.AVFoundation.AVVideoCompressionPropertiesKey
import platform.AVFoundation.AVVideoExpectedSourceFrameRateKey
import platform.AVFoundation.AVVideoHeightKey
import platform.AVFoundation.AVVideoMaxKeyFrameIntervalKey
import platform.AVFoundation.AVVideoProfileLevelH264HighAutoLevel
import platform.AVFoundation.AVVideoProfileLevelKey
import platform.AVFoundation.AVVideoTransferFunctionKey
import platform.AVFoundation.AVVideoTransferFunction_ITU_R_709_2
import platform.AVFoundation.AVVideoWidthKey
import platform.AVFoundation.AVVideoYCbCrMatrixKey
import platform.AVFoundation.AVVideoYCbCrMatrix_ITU_R_709_2
import platform.AVFoundation.tracksWithMediaType
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreVideo.kCVPixelBufferIOSurfacePropertiesKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

/**
 * Writes a project to an MP4 with `AVAssetReader` and `AVAssetWriter` (P7-05a, the iOS twin of `Media3VideoEngine.export`), then puts it in Photos.
 *
 * The same [CompositionPlan] as the preview, built by the same [AvCompositionBuilder], with reversed clips swapped for their copies first. The reader draws
 * the composition through its video composition at the export's frame size and frame rate (every frame is drawn, so a 60 fps source at 30 drops frames, as
 * on Android); the writer encodes H.264 or HEVC at the requested bitrate and AAC audio. The file is Memix's own, in the caches folder; Photos gets a copy
 * only once the file is complete, so the library never shows a half-written video, and only when access was granted (the dialog is asked for while the
 * export runs, as the spec says, because a user who has left the app can't see it).
 *
 * Leaving the app pauses the writing at a frame boundary ([pumpSamples]) and holds the open writer for as long as iOS allows ([AppActivity]); if iOS ended the
 * writer meanwhile, the export fails as `SYSTEM_STOPPED`. Cancelling deletes the file. A file that stays behind (a kill) is deleted by the next export or by
 * [discardAll].
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosExporter(
    private val logger: Logger,
    private val gallery: Sharer,
    private val mediaFiles: MediaFiles,
    private val copies: IosPreparedCopies,
    private val watermark: IosWatermark,
    private val assets: CompositorAssets,
) {
    suspend fun export(project: Project, settings: ExportSettings, onProgress: (Float) -> Unit): ExportOutcome {
        val plan = when (val planned = CompositionPlanner.plan(project, keepSilentItems = false, videoDecoderBudget = IOS_VIDEO_DECODER_BUDGET)) {
            is PlanResult.Unplayable -> return unplayable(planned.problem)
            is PlanResult.Ready -> planned.plan
        }
        val started = TimeSource.Monotonic.markNow()
        val frame = settings.frameSize ?: frameSizeOf(PixelSize(plan.canvasWidthPx, plan.canvasHeightPx), settings.shortSidePx)
        val isForUser = settings.destination == ExportDestination.GALLERY
        val destination = newExportFile(if (isForUser) EXPORTS else PRIVATE_EXPORTS) ?: return ExportOutcome.Failed(ExportError.UNKNOWN)
        val hold = AppActivity.hold()
        var finished = false
        try {
            return coroutineScope {
                // The Photos dialog (the first time) shows while the export runs, not at its end.
                // Null when asking failed: that is a failed save, not a refusal.
                val photosAccess = if (!isForUser) null else async { try { gallery.requestGalleryAccess() } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
                try {
                    val rendered = render(plan, settings, frame, destination, onProgress)
                    // The file is whole: whatever Photos does, it is never deleted from here on.
                    finished = true
                    val savedTo = if (photosAccess == null) SavedTo.NOT_SAVED else saveToPhotos(photosAccess, destination)
                    logger.debug(TAG, "Exported ${plan.durationUs} µs in ${started.elapsedNow().inWholeMilliseconds} ms: ${rendered.sizeBytes} bytes, ${settings.codec} $frame at ${settings.frameRate} fps, saved: $savedTo")
                    ExportOutcome.Done(rendered.video(destination, plan.durationUs, savedTo))
                } finally {
                    photosAccess?.cancel()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Refused) {
            return ExportOutcome.Failed(e.error)
        } catch (e: MediaException) {
            logger.debug(TAG, "Export stopped: ${e.problem} ${e.message}")
            return ExportOutcome.Failed(errorOf(e.problem))
        } catch (e: Exception) {
            logger.error(TAG, "Export failed", e)
            return ExportOutcome.Failed(ExportError.UNKNOWN)
        } finally {
            hold.close()
            // A cancelled or failed export leaves nothing: not even in the caches folder.
            if (!finished) withContext(NonCancellable) { NSFileManager.defaultManager.removeItemAtURL(destination, null) }
        }
    }

    // A refusal (access said no) and a failed save are different to the user: one is fixed in Settings, the other is not.
    private suspend fun saveToPhotos(access: Deferred<Boolean?>, file: NSURL): SavedTo = try {
        when (access.await()) {
            null -> SavedTo.SAVE_FAILED
            false -> SavedTo.NOT_SAVED
            true -> if (gallery.saveToGallery(SharedFile(file.path.orEmpty(), VIDEO_MIME))) SavedTo.PHOTOS else SavedTo.SAVE_FAILED
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "Saving to Photos failed", e)
        SavedTo.SAVE_FAILED
    }

    /** The bytes of an export that isn't the user's file; the file is deleted. */
    suspend fun take(location: String): ByteArray? = withContext(Dispatchers.Default) {
        val bytes = NSData.dataWithContentsOfFile(location)?.let { data -> ByteArray(data.length.toInt()).also { array -> if (array.isNotEmpty()) array.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) } } }
        NSFileManager.defaultManager.removeItemAtPath(location, null)
        bytes
    }

    /** Deletes every file an earlier export left in the caches folder (a kill, or an earlier result nobody needs any more). */
    fun discardAll() = listOf(EXPORTS, PRIVATE_EXPORTS).forEach { name -> exportsFolder(name)?.let { NSFileManager.defaultManager.removeItemAtURL(it, null) } }

    /** The export is refused before or while it renders, for a reason the user is told in the failure screen. */
    private class Refused(val error: ExportError) : Exception()

    private class Rendered(val sizeBytes: Long, val hasAudio: Boolean) {
        fun video(destination: NSURL, durationUs: Long, savedTo: SavedTo) = ExportedVideo(
            location = destination.path.orEmpty(),
            durationUs = durationUs,
            sizeBytes = sizeBytes,
            hasAudio = hasAudio,
            averageVideoBitrateBps = if (durationUs > 0) (sizeBytes * BITS_PER_BYTE * MICROS_PER_SECOND / durationUs).toInt() else null,
            savedTo = savedTo,
        )
    }

    private suspend fun render(plan: CompositionPlan, settings: ExportSettings, frame: PixelSize, destination: NSURL, onProgress: (Float) -> Unit): Rendered {
        // The file Memix keeps and the copy Photos takes both need room.
        if (mediaFiles.allocatableBytes() < estimatedBytes(plan, settings) * FILES_KEPT) throw Refused(ExportError.STORAGE_FULL)
        val reversed = prepareCopies(plan, onProgress)
        if (settings.watermark) watermark.prepare()
        // A free export never goes out without its mark: no mark, no export.
        // Off the main thread: UIKit's image contexts (what the mark is drawn into) may be used from any thread since iOS 4.
        val mark = if (settings.watermark) withContext(Dispatchers.Default) { watermark.markFor(frame.widthPx, frame.heightPx) } ?: throw Refused(ExportError.UNKNOWN) else null
        withContext(Dispatchers.Default) { assets.prepare(reversed.plan) }
        val built = withContext(Dispatchers.Default) {
            AvCompositionBuilder(reversed.plan, CompositorFraming.forExport(frame, settings.frameRate, mark, assets, logger)).build()
        }
        // The compositor is what draws the mark: without it a free export would go out unmarked, and without it nothing is drawn at all.
        val framing = built.framing ?: if (settings.watermark) throw Refused(ExportError.UNKNOWN) else checkNotNull(built.framing) { "The export has no compositor" }
        built.notRendered.forEach { logger.debug(TAG, "Not drawn on iOS yet: $it") }
        if (built.missingItemIds.isNotEmpty()) logger.debug(TAG, "Exporting ${built.missingItemIds.size} missing clip(s) as black")
        // Tracks with nothing on them (an empty lane, an overlay layer with no video clip) are left out of the reader.
        val allVideoTracks = built.composition.tracksWithMediaType(AVMediaTypeVideo).filterIsInstance<AVAssetTrack>()
        // A project of photos only has no video on any track; the reader still needs one to run the compositor on (unverified on a device, hand check P7-04b 1).
        val videoTracks = allVideoTracks.filter { it.hasContent() }.ifEmpty { allVideoTracks.take(1) }
        val audioTracks = built.composition.tracksWithMediaType(AVMediaTypeAudio).filterIsInstance<AVAssetTrack>().filter { it.hasContent() }
        val hasAudio = audioTracks.isNotEmpty()
        val renderShare = 1f - reversed.progressShare
        try {
            write(built, framing, videoTracks, audioTracks, frame, settings, destination, plan.durationUs) { onProgress(reversed.progressShare + renderShare * it) }
        } finally {
            framing.close()
            SharedCoreImage.clearCaches()
        }
        val size = NSFileManager.defaultManager.attributesOfItemAtPath(destination.path.orEmpty(), null)?.get(NSFileSize) as? Number
        return Rendered(size?.toLong() ?: 0L, hasAudio)
    }

    private class PreparedPlan(val plan: CompositionPlan, val progressShare: Float)

    // Reversed and smoothly slowed clips and sounds that keep only their voice or only the rest wait for their copies first; the Exporting screen's progress covers that time (P4-10, L-59, L-61).
    private suspend fun prepareCopies(plan: CompositionPlan, onProgress: (Float) -> Unit): PreparedPlan {
        val keys = plan.copyKeys().toList()
        if (keys.isEmpty()) return PreparedPlan(plan, progressShare = 0f)
        val pieces = HashMap<CopyKey, PreparedPiece>()
        for ((index, key) in keys.withIndex()) {
            when (val outcome = copies.make(key) { onProgress((index + it) / keys.size * COPIES_SHARE) }) {
                is CopyOutcome.Ready -> pieces[key] = outcome.piece
                CopyOutcome.NotNeeded -> Unit
                is CopyOutcome.Failed -> throw Refused(if (outcome.noSpace) ExportError.STORAGE_FULL else ExportError.ENCODER)
            }
        }
        return PreparedPlan(plan.withPreparedClips { pieces[it] }, COPIES_SHARE)
    }

    private suspend fun write(
        built: BuiltComposition,
        framing: VideoFraming,
        videoTracks: List<AVAssetTrack>,
        audioTracks: List<AVAssetTrack>,
        frame: PixelSize,
        settings: ExportSettings,
        destination: NSURL,
        durationUs: Long,
        onProgress: (Float) -> Unit,
    ) =
        withContext(Dispatchers.Default) {
            val composition = built.composition
            val reader = readerOf(composition)
            val writer = writerOf(destination)
            val paths = ArrayList<SamplePath>(2)
            val videoOutput = AVAssetReaderVideoCompositionOutput(videoTracks, readerSettings())
            videoOutput.setVideoComposition(framing.composition)
            reader.addOutput(videoOutput)
            val videoInput = AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeVideo, videoSettings(frame, settings))
            videoInput.setExpectsMediaDataInRealTime(false)
            writer.addInput(videoInput)
            paths += SamplePath(videoOutput, videoInput, isVideo = true)
            if (audioTracks.isNotEmpty()) {
                // The same mix the preview plays (volumes, fades, pitch, voice, bass, echo, limiter), built by the same code: the file sounds like the preview.
                val soundOutput = AVAssetReaderAudioMixOutput(audioTracks, pcmSettings())
                soundOutput.setAudioMix(built.audio?.mix)
                soundOutput.setAudioTimePitchAlgorithm(AVAudioTimePitchAlgorithmSpectral)
                reader.addOutput(soundOutput)
                val soundInput = AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeAudio, aacSettings())
                soundInput.setExpectsMediaDataInRealTime(false)
                writer.addInput(soundInput)
                paths += SamplePath(soundOutput, soundInput, isVideo = false)
            }
            writer.setShouldOptimizeForNetworkUse(true)
            var lastReport = TimeSource.Monotonic.markNow()
            try {
                pumpSamples(reader, writer, paths) { timeUs ->
                    if (lastReport.elapsedNow().inWholeMilliseconds >= PROGRESS_EVERY_MS) {
                        lastReport = TimeSource.Monotonic.markNow()
                        onProgress((timeUs.toFloat() / durationUs).coerceIn(0f, 1f))
                    }
                }
                onProgress(1f)
            } catch (e: Exception) {
                reader.cancelReading()
                writer.abandon()
                throw e
            }
        }

    // IOSurface-backed buffers let the encoder and Core Image share the frame without a copy; BT.709 stated, so the colors don't depend on a guess.
    private fun readerSettings(): Map<Any?, Any?> = mapOf(
        cfKey(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_32BGRA,
        cfKey(kCVPixelBufferIOSurfacePropertiesKey) to emptyMap<Any?, Any?>(),
        AVVideoColorPropertiesKey to bt709(),
    )

    private fun bt709(): Map<Any?, Any?> = mapOf(
        AVVideoColorPrimariesKey to AVVideoColorPrimaries_ITU_R_709_2,
        AVVideoTransferFunctionKey to AVVideoTransferFunction_ITU_R_709_2,
        AVVideoYCbCrMatrixKey to AVVideoYCbCrMatrix_ITU_R_709_2,
    )

    private fun videoSettings(frame: PixelSize, settings: ExportSettings): Map<Any?, Any?> {
        val compression = HashMap<Any?, Any?>()
        settings.videoBitrateBps?.let { compression[AVVideoAverageBitRateKey] = it }
        compression[AVVideoExpectedSourceFrameRateKey] = settings.frameRate
        compression[AVVideoMaxKeyFrameIntervalKey] = settings.frameRate * KEY_FRAME_EVERY_SECONDS
        if (settings.codec == VideoCodec.H264) compression[AVVideoProfileLevelKey] = AVVideoProfileLevelH264HighAutoLevel
        return mapOf(
            AVVideoCodecKey to if (settings.codec == VideoCodec.HEVC) AVVideoCodecTypeHEVC else AVVideoCodecTypeH264,
            AVVideoWidthKey to frame.widthPx,
            AVVideoHeightKey to frame.heightPx,
            AVVideoCompressionPropertiesKey to compression,
            AVVideoColorPropertiesKey to bt709(),
        )
    }

    private fun pcmSettings(): Map<Any?, Any?> = mapOf(
        AVFormatIDKey to kAudioFormatLinearPCM,
        AVLinearPCMBitDepthKey to PCM_BITS,
        AVLinearPCMIsFloatKey to false,
        AVLinearPCMIsBigEndianKey to false,
        AVLinearPCMIsNonInterleavedKey to false,
        AVSampleRateKey to SAMPLE_RATE,
        AVNumberOfChannelsKey to CHANNELS,
    )

    private fun aacSettings(): Map<Any?, Any?> = mapOf(
        AVFormatIDKey to kAudioFormatMPEG4AAC,
        AVSampleRateKey to SAMPLE_RATE,
        AVNumberOfChannelsKey to CHANNELS,
        AVEncoderBitRateKey to EXPORT_AUDIO_BITRATE_BPS,
    )

    private fun readerOf(composition: platform.AVFoundation.AVAsset): AVAssetReader = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        AVAssetReader(composition, error.ptr) ?: throw MediaException(problemOf(error.value, reading = true, AppActivity.wasLeftWhileHolding), "No reader: ${error.value?.code}")
    }

    private fun writerOf(destination: NSURL): AVAssetWriter = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        AVAssetWriter(destination, AVFileTypeMPEG4, error.ptr) ?: throw MediaException(problemOf(error.value, reading = false, AppActivity.wasLeftWhileHolding), "No writer: ${error.value?.code}")
    }

    // The most the file can be (spec P1-12 → Measured), so a phone too full says so at 0% and not after minutes.
    private fun estimatedBytes(plan: CompositionPlan, settings: ExportSettings): Long {
        val videoBps = (settings.videoBitrateBps ?: DEFAULT_VIDEO_BITRATE_BPS).toLong()
        return ((videoBps + EXPORT_AUDIO_BITRATE_BPS) * plan.durationUs / MICROS_PER_SECOND * CONTAINER_ALLOWANCE / BITS_PER_BYTE).toLong()
    }

    private fun unplayable(problem: PlanProblem): ExportOutcome {
        val reason = when (problem) {
            PlanProblem.EmptyMainTrack -> "the main video track is empty"
            is PlanProblem.MainClipOutOfPlace -> "main video clip ${problem.itemId} starts before the clip in front of it ends"
        }
        logger.error(TAG, "Export refused", IllegalArgumentException("Can't export: $reason"))
        return ExportOutcome.Failed(ExportError.UNKNOWN)
    }

    private fun errorOf(problem: MediaProblem) = when (problem) {
        MediaProblem.STORAGE_FULL -> ExportError.STORAGE_FULL
        MediaProblem.INTERRUPTED -> ExportError.SYSTEM_STOPPED
        MediaProblem.MISSING_MEDIA -> ExportError.MISSING_MEDIA
        MediaProblem.DECODER -> ExportError.DECODER
        MediaProblem.ENCODER -> ExportError.ENCODER
    }

    // Two folders: making a video for the hub must not take the file away that the Exported screen still plays and shares.
    private fun newExportFile(folderName: String): NSURL? {
        val folder = exportsFolder(folderName) ?: return null
        val files = NSFileManager.defaultManager
        // Earlier results are gone from the screens by now: one export runs at a time and the Exported screen of the last one has been left.
        files.removeItemAtURL(folder, null)
        if (!files.createDirectoryAtURL(folder, withIntermediateDirectories = true, attributes = null, error = null)) return null
        return NSURL.fileURLWithPath("${folder.path}/${NSUUID().UUIDString}.mp4")
    }

    private fun exportsFolder(name: String): NSURL? {
        val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        return NSURL.fileURLWithPath("$caches/$name", isDirectory = true)
    }

    private companion object {
        const val TAG = "MemixIosExport"
        const val VIDEO_MIME = "video/mp4"
        const val EXPORTS = "exports"
        const val PRIVATE_EXPORTS = "private-exports"

        // The first part of an export's progress when reversed copies had to be made (P4-10); the rest is the render.
        const val COPIES_SHARE = 0.3f
        const val PROGRESS_EVERY_MS = 100L
        const val KEY_FRAME_EVERY_SECONDS = 2
        const val SAMPLE_RATE = 44_100.0
        const val CHANNELS = 2
        const val PCM_BITS = 16
        const val DEFAULT_VIDEO_BITRATE_BPS = 8_000_000
        const val FILES_KEPT = 2
        const val CONTAINER_ALLOWANCE = 1.05
        const val BITS_PER_BYTE = 8
        const val MICROS_PER_SECOND = 1_000_000L
    }
}
