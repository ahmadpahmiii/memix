package app.memix.engine.video

import android.content.Context
import android.net.Uri
import android.os.Trace
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.sound.SoundPlayer
import app.memix.core.domain.speech.VoiceLoudness
import app.memix.core.domain.video.AudioPeaks
import app.memix.core.domain.video.EXPORT_AUDIO_BITRATE_BPS
import app.memix.core.domain.video.ExportCapabilities
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.ExportOutcome
import app.memix.core.domain.video.ExportSettings
import app.memix.core.domain.video.ExportedVideo
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.video.ResultPlayer
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.engine.video.copies.CopyMaker
import app.memix.engine.video.copies.CopyException
import app.memix.engine.video.copies.PartCutter
import app.memix.engine.video.copies.PreparedClips
import app.memix.engine.video.copies.PreparedCopies
import app.memix.engine.video.voice.VoiceMaker
import app.memix.core.domain.cutout.CutOutCacheLayout
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The Android [VideoEngine]: plans the project in shared code ([CompositionPlanner]), builds a Media3
 * composition from the plan, exports it with Transformer into the app's cache, previews it with
 * CompositionPlayer ([Media3PreviewSession]), and reads the timeline's thumbnails ([MediaThumbnailReader]).
 */
@OptIn(UnstableApi::class)
internal class Media3VideoEngine(
    private val context: Context,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
    /** Draws the captions of every preview and export. */
    private val captionRenderer: AndroidCaptionRenderer,
    /** The app files, for the looks the user imported (L-21). */
    files: MediaFiles,
    /** Builds with hand checks: previews log where each sound is heard ([SoundOnsetLog]). */
    private val measureSoundOnsets: Boolean = false,
) : VideoEngine {
    private val heldFrameFiles = HeldFrames(context, context.cacheDir)
    private val sourceResolver = MediaSourceResolver(context.filesDir, heldFrameFiles)
    private val transformerExport = TransformerExport(context)
    private val voiceMaker = VoiceMaker(logger)
    private val preparedClips = PreparedClips(PreparedCopies(context, File(context.cacheDir, "reversed"), ioDispatcher, CopyMaker(context, transformerExport, logger), voiceMaker, logger), heldFrameFiles)
    private val peaksReader = AudioPeaksReader(context.filesDir, context.cacheDir, ioDispatcher, logger)
    private val partCutter = PartCutter(context.filesDir, ioDispatcher)
    private val decoderBudget = VideoDecoderBudget(logger)
    private val lutTables = LutTables(files, logger)
    private val capabilityScanner = ExportCapabilityScanner(ioDispatcher, GalleryVideoFile.WRITES_STRAIGHT_TO_GALLERY)

    override fun createPreview(project: Project): PreviewSession =
        Media3PreviewSession(context, sourceResolver, captionRenderer, decoderBudget, logger, ioDispatcher, lutTables, preparedClips, project, measureSoundOnsets)

    override fun openThumbnails(): ThumbnailReader = MediaThumbnailReader(context, ioDispatcher, logger)

    override suspend fun waveform(source: MediaRef): Outcome<AudioPeaks> = peaksReader.read(source)

    override suspend fun voiceLoudness(source: MediaRef, fromUs: Long, untilUs: Long, onProgress: (Float) -> Unit): Outcome<VoiceLoudness> = withContext(ioDispatcher) {
        val file = source.cachedCopyPath?.let { File(context.filesDir, it) }?.takeIf { it.isFile } ?: return@withContext Outcome.Failure(AppError.NotFound)
        try {
            Outcome.Success(voiceMaker.loudness(file, fromUs, untilUs, onProgress))
        } catch (e: CopyException) {
            Outcome.Failure(AppError.Unexpected(e))
        }
    }

    override suspend fun cutPart(source: MediaRef, fromUs: Long, untilUs: Long, destination: String): Outcome<LongRange> = partCutter.cut(source.cachedCopyPath, fromUs, untilUs, destination)

    override fun openSoundPlayer(): SoundPlayer = Media3SoundPlayer(context, logger)

    override fun openResultPlayer(location: String): ResultPlayer = Media3ResultPlayer(context, location, logger)

    override suspend fun exportCapabilities(canvasSize: PixelSize): ExportCapabilities = capabilityScanner.capabilitiesFor(canvasSize)

    override suspend fun discardUnfinishedExports() = withContext(ioDispatcher) {
        try {
            GalleryVideoFile.discardUnfinished(context)
        } catch (e: RuntimeException) {
            // The gallery deletes pending items itself after a week; a refused query costs nothing else.
            logger.error(TAG, "Unfinished exports couldn't be cleaned up", e)
        }
    }

    override suspend fun takeExport(location: String): ByteArray? = withContext(ioDispatcher) {
        val file = File(location)
        try {
            file.readBytes()
        } catch (e: IOException) {
            logger.error(TAG, "An export couldn't be read", e)
            null
        } finally {
            file.delete()
        }
    }

    override suspend fun export(
        project: Project,
        settings: ExportSettings,
        onProgress: (Float) -> Unit,
    ): ExportOutcome {
        Trace.beginAsyncSection(EXPORT_TRACE_NAME, EXPORT_TRACE_COOKIE)
        try {
            return when (val planned = CompositionPlanner.plan(project, videoDecoderBudget = withContext(ioDispatcher) { decoderBudget.videoDecoders })) {
                is PlanResult.Unplayable -> unplayable(planned.problem)
                is PlanResult.Ready -> exportPlan(planned.plan, settings, onProgress)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Whatever the steps before the file is written didn't expect: the export fails with a message, the app goes on.
            return failed(e)
        } finally {
            Trace.endAsyncSection(EXPORT_TRACE_NAME, EXPORT_TRACE_COOKIE)
        }
    }

    private suspend fun exportPlan(plan: CompositionPlan, settings: ExportSettings, onProgress: (Float) -> Unit): ExportOutcome {
        plan.notRendered.forEach { logger.debug(TAG, it) }
        val resolved = withContext(ioDispatcher) { sourceResolver.resolve(plan) }
        // A clip already missing exports black and silent, as the preview plays it (the sheet said so first).
        if (resolved.missingItemIds.isNotEmpty()) logger.debug(TAG, "Exporting ${resolved.missingItemIds.size} missing clip(s) as black")
        // Reversed and smoothly slowed clips, and sounds of which only a part plays, wait for their copies first; the Exporting screen's progress covers that time (P4-10, L-59, L-61).
        var preparedCopies = false
        val prepared = try {
            // Reads the cache folder and the source frames: off the main thread.
            withContext(ioDispatcher) {
                preparedClips.forExport(exportOwner, plan, resolved.uriByMedia) { fraction ->
                    preparedCopies = true
                    onProgress(fraction * COPIES_SHARE)
                }
            }
        } catch (e: CopyException) {
            return failed(e)
        }
        val playable = prepared.plan.withGapsFor(resolved.missingItemIds.toSet())
        val renderProgress: (Float) -> Unit = if (preparedCopies) { fraction -> onProgress(COPIES_SHARE + fraction * (1f - COPIES_SHARE)) } else onProgress
        val output = try {
            withContext(ioDispatcher) { ExportOutput.create(context, settings.destination) }
        } catch (e: IOException) {
            return failed(e)
        } catch (e: SecurityException) {
            return failed(e)
        }
        return writeFile(playable, prepared.uriByMedia, resolved.heldFrames, resolved.backgroundFile, settings, output, renderProgress)
    }

    private suspend fun writeFile(
        plan: CompositionPlan,
        sources: Map<MediaRef, Uri>,
        heldFrames: Map<HoldKey, Uri>,
        backgroundFile: File?,
        settings: ExportSettings,
        output: ExportOutput,
        onProgress: (Float) -> Unit,
    ): ExportOutcome {
        val started = TimeSource.Monotonic.markNow()
        var succeeded = false
        try {
            captionRenderer.prepare()
            val captions = plan.captions.takeIf { it.isNotEmpty() }?.let {
                CaptionOverlay(it, captionRenderer, plan.canvasWidthPx, plan.canvasHeightPx)
            }
            val stickers = plan.stickers.takeIf { it.isNotEmpty() }?.let {
                StickerOverlay(it, { sticker -> sticker.source.cachedCopyPath?.let { path -> File(context.filesDir, path) } }, plan.canvasWidthPx, plan.canvasHeightPx, waitsForPictures = true)
            }
            // Off the main thread: a background picture is decoded at the export's frame size (P2-12).
            val composition = withContext(ioDispatcher) {
                Media3CompositionBuilder(
                    plan,
                    sources,
                    settings.frameRate,
                    heldFrames = heldFrames,
                    captionOverlay = captions,
                    stickerOverlay = stickers,
                    watermarkOverlay = if (settings.watermark) WatermarkOverlay(captionRenderer) else null,
                    frameShortSidePx = settings.shortSidePx,
                    frameSizePx = settings.frameSize,
                    backgroundFile = backgroundFile,
                    lutTables = lutTables,
                    // The export alone adds the guided step against the full-resolution frame (P4-13b).
                    cutOutMasks = CutOutMaskSource(File(context.cacheDir, CutOutCacheLayout.ROOT_NAME), guided = true),
                ).build()
            }
            val result = transformerExport.run(
                composition,
                output.transformerPath,
                settings.codec.mimeType(),
                settings.videoBitrateBps,
                output.muxerFactory(),
                onProgress,
            )
            val video = withContext(ioDispatcher) { exportedVideo(output.finish(), result, plan) }
            logEstimateCheck(plan, settings, video, started.elapsedNow().inWholeMilliseconds)
            succeeded = true
            return ExportOutcome.Done(video)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // ExportException from Media3, IOException from the gallery, or IllegalArgumentException/IllegalStateException
            // from Media3's input checks.
            return failed(e)
        } finally {
            // Media3 leaves a failed or cancelled file behind.
            if (!succeeded) withContext(NonCancellable + ioDispatcher) { output.discard() }
        }
    }

    // QA's "never larger than shown" reads this line (spec P1-12 → Measured). The estimate's formula is the sheet's.
    private fun logEstimateCheck(plan: CompositionPlan, settings: ExportSettings, video: ExportedVideo, tookMs: Long) {
        val estimateBytes = settings.videoBitrateBps?.let { videoBps ->
            ((videoBps.toLong() + EXPORT_AUDIO_BITRATE_BPS) * plan.durationUs / MICROS_PER_SECOND * CONTAINER_ALLOWANCE / BITS_PER_BYTE).toLong()
        }
        logger.debug(
            TAG,
            "Exported ${plan.durationUs} µs in $tookMs ms: ${video.sizeBytes} bytes (estimate $estimateBytes), " +
                "averageVideoBitrate=${video.averageVideoBitrateBps}, requested=${settings.videoBitrateBps}, " +
                "${settings.codec} ${settings.frameSize} at ${settings.frameRate} fps",
        )
    }

    private fun exportedVideo(finished: FinishedFile, result: ExportResult, plan: CompositionPlan) = ExportedVideo(
        location = finished.location,
        // Media3 reports whole milliseconds, or nothing when it can't tell; the plan has the intended length.
        durationUs = if (result.approximateDurationMs == C.TIME_UNSET) {
            plan.durationUs
        } else {
            result.approximateDurationMs * MICROS_PER_MILLI
        },
        sizeBytes = finished.sizeBytes,
        hasAudio = result.audioMimeType != null,
        averageVideoBitrateBps = result.averageVideoBitrate.takeIf { it != C.RATE_UNSET_INT },
    )

    private fun unplayable(problem: PlanProblem): ExportOutcome {
        val reason = when (problem) {
            PlanProblem.EmptyMainTrack -> "the main video track is empty"
            is PlanProblem.MainClipOutOfPlace -> "main video clip ${problem.itemId} starts before the clip in front of it ends"
        }
        logger.error(TAG, "Export refused", IllegalArgumentException("Can't export: $reason"))
        return ExportOutcome.Failed(ExportError.UNKNOWN)
    }

    private fun failed(e: Exception): ExportOutcome.Failed {
        val error = exportErrorOf(e)
        val code = (e as? ExportException)?.errorCodeName ?: e::class.simpleName
        // A deleted file or a full disk isn't a bug, so only the rest goes to Crashlytics as an error.
        val expected = error == ExportError.STORAGE_FULL || error == ExportError.MISSING_MEDIA
        if (expected) logger.debug(TAG, "Export stopped: $code") else logger.error(TAG, "Export failed: $code", e)
        return ExportOutcome.Failed(error)
    }

    private companion object {
        const val TAG = "MemixVideoEngine"

        // The first part of an export's progress when reversed copies had to be made (P4-10); the rest is the render.
        const val COPIES_SHARE = 0.3f
        private val exportOwner = Any()
        const val MICROS_PER_MILLI = 1_000L
        const val MICROS_PER_SECOND = 1_000_000L
        const val CONTAINER_ALLOWANCE = 1.05
        const val BITS_PER_BYTE = 8
        // Perfetto name of the whole export; one export runs at a time, so one cookie is enough.
        const val EXPORT_TRACE_NAME = "Memix.export"
        const val EXPORT_TRACE_COOKIE = 1
    }
}
