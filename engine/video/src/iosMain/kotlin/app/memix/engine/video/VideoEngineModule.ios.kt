package app.memix.engine.video

import app.memix.core.domain.image.PictureSharpener
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.mysound.SoundImporter
import app.memix.core.domain.sound.MediaVolume
import app.memix.core.domain.sound.SoundPlayer
import app.memix.core.domain.speech.SpeechWriter
import app.memix.core.domain.speech.VoiceReader
import app.memix.core.domain.speech.VoiceLoudness
import app.memix.core.domain.steady.FilmPictures
import app.memix.core.domain.template.TemplatePreviewPlayers
import app.memix.core.domain.text.CaptionMeasurer
import app.memix.core.domain.video.AudioPeaks
import app.memix.core.domain.video.ExportCapabilities
import app.memix.core.domain.video.ExportOutcome
import app.memix.core.domain.video.ExportSettings
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.video.ResultPlayer
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.domain.video.VideoEngine
import app.memix.core.domain.voiceover.VoiceRecorder
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.engine.video.compositor.CompositorAssets
import app.memix.engine.video.compositor.CoreTextCaptionMeasurer
import app.memix.engine.video.compositor.IosCutOutMasks
import app.memix.engine.video.copies.CopyException
import app.memix.engine.video.copies.IosPreparedCopies
import app.memix.engine.video.speech.IosSpeechWriter
import app.memix.engine.video.speech.IosVoiceReader
import app.memix.engine.video.steady.IosFilmPictures
import app.memix.engine.video.voice.IosVoiceMaker
import app.memix.engine.video.sharp.NetPictureSharpener
import app.memix.core.ui.scene.SceneCaptions
import org.koin.dsl.module

actual val videoEngineModule = module {
    single { IosPreparedCopies(get()) }
    // The mark's font comes from the caption fonts the composition root reads from the design system's resources (CaptionFontSource).
    single { IosWatermark(get(), get()) }
    // The caption fonts, the filters' tables and the cut-out source the compositor reads (P7-04a1b, P7-07a: the masks `:engine:segmentation` writes, in memory).
    single { CompositorAssets(get(), get(), get(), IosCutOutMasks(get())) }
    single { IosExporter(get(), get(), get(), get(), get(), get()) }
    single<VideoEngine> { IosVideoEngine(get(), get(), get(), IosPeaksReader(get()), get()) }
    single<CaptionMeasurer> { CoreTextCaptionMeasurer(get<CompositorAssets>().typefaces) }
    single<SoundImporter> { IosSoundImporter(get()) }
    // One module owns the audio session, so the volume read lives here and not in :platform:services (P7-06a).
    single<MediaVolume> { IosMediaVolume() }
    single<TemplatePreviewPlayers> { IosTemplatePreviewPlayers(get()) }
    single<VoiceRecorder> { IosVoiceRecorder(get()) }
    // Auto captions (L-56): writes down what is said, on the phone itself.
    single<SpeechWriter> { IosSpeechWriter(get()) }
    single<VoiceReader> { IosVoiceReader(get()) }
    // Steady video (L-58): goes through a file's pictures to measure the camera's shake.
    single<FilmPictures> { IosFilmPictures(get()) }
    // Make HD (L-69): makes a small photo big and sharp.
    single<PictureSharpener> { NetPictureSharpener() }
    // P7-09a: photo text layers (and the free export's mark) are drawn with the same Core Text layout and painter as the compositor's captions.
    single<SceneCaptions> { IosSceneCaptions(get<CompositorAssets>().typefaces, get()) }
}

// The sound is mixed by the AVAudioMix of the composition both the preview and the export build (P7-06a, TECHNICAL_DESIGN -> iOS audio).
private class IosVideoEngine(
    private val logger: Logger,
    private val exporter: IosExporter,
    private val preparedCopies: IosPreparedCopies,
    private val peaks: IosPeaksReader,
    private val assets: CompositorAssets,
) : VideoEngine {
    init {
        // The engine is made on the main thread; this makes the app-state observers there too, before a background worker first reads the state.
        AppActivity.isActive
        AudioTaps.logger = logger
    }

    // P7-05a: AVAssetReader and AVAssetWriter over the same composition the preview plays, then a copy into Photos (TECHNICAL_DESIGN -> iOS export).
    override suspend fun export(project: Project, settings: ExportSettings, onProgress: (Float) -> Unit): ExportOutcome =
        exporter.export(project, settings, onProgress)

    override suspend fun takeExport(location: String): ByteArray? = exporter.take(location)

    override suspend fun exportCapabilities(canvasSize: PixelSize): ExportCapabilities = IosExportCapabilities.forCanvas(canvasSize)

    override suspend fun discardUnfinishedExports() = exporter.discardAll()

    // P7-03a: an AVPlayer over an AVMutableComposition built from the shared CompositionPlan (TECHNICAL_DESIGN -> Video engine, iOS).
    override fun createPreview(project: Project): PreviewSession = IosPreviewSession(project, logger, preparedCopies = preparedCopies, assets = assets)

    // P7-03c: AVAssetImageGenerator frames and ImageIO photos, one square JPEG tile each (TECHNICAL_DESIGN -> Video engine, iOS).
    override fun openThumbnails(): ThumbnailReader = IosThumbnailReader(logger)

    // P7-06a: AVAssetReader decode into the same 100 peaks a second as Android (PeakAccumulator is shared), cached under Caches/waveforms.
    override suspend fun waveform(source: MediaRef): Outcome<AudioPeaks> = peaks.read(source)

    override suspend fun voiceLoudness(source: MediaRef, fromUs: Long, untilUs: Long, onProgress: (Float) -> Unit): Outcome<VoiceLoudness> {
        val url = source.cachedCopyPath?.let { IosAppFiles.existingFile(it) } ?: return Outcome.Failure(AppError.NotFound)
        return try {
            Outcome.Success(IosVoiceMaker().loudness(url, fromUs, untilUs, onProgress))
        } catch (e: CopyException) {
            Outcome.Failure(AppError.Unexpected(e))
        }
    }

    // Never needed: on iPhone the short clips share the long video's file by a hard link (L-65).
    override suspend fun cutPart(source: MediaRef, fromUs: Long, untilUs: Long, destination: String): Outcome<LongRange> = Outcome.Failure(AppError.NotAllowed)

    override fun openSoundPlayer(): SoundPlayer = IosSoundPlayer(logger)

    override fun openResultPlayer(location: String): ResultPlayer = IosResultPlayer(location, logger)
}
