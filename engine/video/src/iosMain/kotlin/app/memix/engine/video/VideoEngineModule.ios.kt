package app.memix.engine.video

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.mysound.MySoundFailure
import app.memix.core.domain.mysound.MySoundSource
import app.memix.core.domain.mysound.SoundConversion
import app.memix.core.domain.mysound.SoundImporter
import app.memix.core.domain.mysound.SoundProbe
import app.memix.core.domain.sound.SoundPlayer
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.domain.template.TemplatePreviewPlayers
import app.memix.core.domain.template.TemplatePreviewState
import app.memix.core.domain.text.CaptionBlockSize
import app.memix.core.domain.text.CaptionMeasurer
import app.memix.core.domain.video.AudioPeaks
import app.memix.core.domain.video.ExportCapabilities
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.ExportOutcome
import app.memix.core.domain.video.ExportSettings
import app.memix.core.domain.video.PreviewPlayback
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.video.PreviewStatus
import app.memix.core.domain.video.ResultPlayer
import app.memix.core.domain.video.Thumbnail
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.domain.video.VideoEngine
import app.memix.core.domain.voiceover.ClockSample
import app.memix.core.domain.voiceover.VoiceOpening
import app.memix.core.domain.voiceover.VoiceRecorder
import app.memix.core.domain.voiceover.VoiceRoute
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.Transform
import app.memix.core.model.project.VideoCutOut
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.ui.scene.NoSceneCaptions
import app.memix.core.ui.scene.SceneCaptions
import kotlin.math.ceil
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.dsl.module

actual val videoEngineModule = module {
    single<VideoEngine> { IosVideoEngine() }
    single<CaptionMeasurer> { EstimatedCaptionMeasurer }
    single<SoundImporter> { UnavailableSoundImporter }
    single<TemplatePreviewPlayers> { UnavailableTemplatePreviewPlayers }
    single<VoiceRecorder> { UnavailableVoiceRecorder }
    // TODO(P7-04): draw photo text layers with the same Core Text layout; nothing draws captions on iOS until then.
    single<SceneCaptions> { NoSceneCaptions }
}

// TODO(P7-05): AVPlayer over the cached preview file, muted, three plays. Until then the Template screen keeps the poster and says the preview needs the internet.
private object UnavailableTemplatePreviewPlayers : TemplatePreviewPlayers {
    override fun open(url: String, startPlaying: Boolean, startPositionMs: Long): TemplatePreviewPlayer = object : TemplatePreviewPlayer {
        override val state: StateFlow<TemplatePreviewState> = MutableStateFlow(TemplatePreviewState(failed = true))

        override fun togglePlayback() = Unit
        override fun pause() = Unit
        override fun toggleMuted() = Unit
        override fun positionMs(): Long = 0L
        override fun close() = Unit
    }
}

// TODO(P7-05): AVAudioEngine input tap into an AAC AVAssetWriter, timestamped with the same monotonic clock as the AVPlayer's. Until then recording says it failed.
private object UnavailableVoiceRecorder : VoiceRecorder {
    override fun route() = VoiceRoute.PHONE_SPEAKER

    override suspend fun open(destination: String) = VoiceOpening.Failed
}

// TODO(P7-05): AVAssetExportSession with the Apple M4A preset reads the pick and writes the .m4a (P3-07). Until then every import says the file is not supported.
private object UnavailableSoundImporter : SoundImporter {
    override suspend fun probe(origin: MediaOrigin, source: MySoundSource) = SoundProbe(null, null, null, MySoundFailure.UNSUPPORTED)

    override suspend fun convert(origin: MediaOrigin, destination: String, onProgress: (Float) -> Unit) =
        SoundConversion.Failed(MySoundFailure.UNSUPPORTED)
}

// TODO(P7-04): measure with Core Text and the bundled fonts, the same rules as Android's AndroidCaptionRenderer. Until
// then an estimate sizes the editor's selection frame; nothing draws captions on iOS.
private object EstimatedCaptionMeasurer : CaptionMeasurer {
    override suspend fun prepare() = Unit

    override fun measure(text: String, style: CaptionStyle, canvasWidthPx: Int, canvasHeightPx: Int, look: CaptionLook): CaptionBlockSize {
        val shortSidePx = minOf(canvasWidthPx, canvasHeightPx).toFloat()
        val fontSizePx = shortSidePx * CaptionCatalog.FONT_SIZE_OF_SHORT_SIDE * look.sizeFactor
        val wrapPx = shortSidePx * look.wrapOfShortSide
        val lines = text.lines()
        val widestPx = lines.maxOf { it.length } * fontSizePx * AVERAGE_GLYPH_WIDTH
        val wrappedLines = lines.sumOf { maxOf(1, ceil(it.length * fontSizePx * AVERAGE_GLYPH_WIDTH / wrapPx).toInt()) }
        // A box adds its padding to the block (spec P2-11); a bubble's words have none.
        val hasBox = style.box != null && look.drawsBox
        val paddingX = if (hasBox) 2f * CaptionCatalog.BOX_PADDING_X_EM * fontSizePx else 0f
        val paddingY = if (hasBox) 2f * CaptionCatalog.BOX_PADDING_Y_EM * fontSizePx else 0f
        return CaptionBlockSize(minOf(widestPx, wrapPx) + paddingX, wrappedLines * fontSizePx * LINE_HEIGHT + paddingY)
    }

    private const val AVERAGE_GLYPH_WIDTH = 0.5f
    private const val LINE_HEIGHT = 1.2f
}

// TODO(P7-05): export with AVMutableComposition and AVAssetWriter, built from the same CompositionPlan as Android.
// TODO(P7-03, P7-05): render AudioEffects from the same spec in AVAudioMix and the composition: fades as volume ramps, speed with scaleTimeRange,
// pitch with AVAudioUnitTimePitch (offline for the export), in the order of AudioEffectsCatalog.CHAIN_ORDER. Until then no sound plays on iOS at all.
// TODO(P7-06): the P3-09b stages read the same specs (VoiceRecipes, AudioEffects.bassFilter and echoSpec, AudioEffectsCatalog.distortionGain):
// the pure kernels in engine/video/commonMain/.../audio (BiquadFilter, SoftClip, RingModulator, EchoLine, PeakLimiter) are shared Kotlin, to be
// run in an AVAudioEngine tap or an offline render; the echo's tail (AudioEffects.tailUs, planned as SoundClip.tailUs) extends the item with silence.
private class IosVideoEngine : VideoEngine {
    override suspend fun export(project: Project, settings: ExportSettings, onProgress: (Float) -> Unit): ExportOutcome =
        ExportOutcome.Failed(ExportError.UNKNOWN)

    // TODO(P7-05): AVAssetExportSession presets and VTCopySupportedPropertyDictionary. Until then nothing is possible, and
    // the sheet explains (spec P1-12 → No resolution possible).
    override suspend fun exportCapabilities(canvasSize: PixelSize): ExportCapabilities = ExportCapabilities(emptyMap(), emptySet())

    // TODO(P7-05): Photos placeholders. Nothing is written yet.
    override suspend fun discardUnfinishedExports() = Unit

    // TODO(P7-03): AVPlayer over the same CompositionPlan. Until then the editor shows its "preview stopped" state.
    override fun createPreview(project: Project): PreviewSession = UnavailablePreviewSession()

    // TODO(P7-03): AVAssetImageGenerator frames (UIImage -> JPEG). Until then the timeline's tiles stay empty.
    override fun openThumbnails(): ThumbnailReader = UnavailableThumbnailReader

    // TODO(P7-03): decode the sound with AVAssetReader into the same peaks (AudioPeaks, 100 a second). Until then no waveform shows.
    override suspend fun waveform(source: MediaRef): Outcome<AudioPeaks> = Outcome.Failure(AppError.Unexpected(UnsupportedOperationException("no waveform on iOS yet")))

    // TODO(P7-03): AVAudioPlayer. Until then the sounds sheet's play buttons do nothing.
    override fun openSoundPlayer(): SoundPlayer = SilentSoundPlayer()

    // TODO(P7-05): AVPlayer on the exported file.
    override fun openResultPlayer(location: String): ResultPlayer = SilentResultPlayer()
}

private class SilentResultPlayer : ResultPlayer {
    override val isPlaying: StateFlow<Boolean> = MutableStateFlow(false)

    override fun togglePlayback() = Unit
    override fun pause() = Unit
    override fun close() = Unit
}

private class SilentSoundPlayer : SoundPlayer {
    override val playing: StateFlow<MediaRef?> = MutableStateFlow(null)
    override val paused: StateFlow<MediaRef?> = MutableStateFlow(null)
    override val failures: Flow<MediaRef> = emptyFlow()

    override fun warmUp() = Unit
    override fun play(sound: MediaRef) = Unit
    override fun pause() = Unit
    override fun resume() = Unit
    override fun stop() = Unit
    override fun positionUs(): Long = 0L
    override fun close() = Unit
}

private class UnavailablePreviewSession : PreviewSession {
    override val playback: StateFlow<PreviewPlayback> = MutableStateFlow(PreviewPlayback.Preparing.copy(status = PreviewStatus.FAILED))
    override val positionUs: StateFlow<Long> = MutableStateFlow(0L)

    override fun play() = Unit
    override fun pause() = Unit
    override fun seekTo(positionUs: Long) = Unit
    override fun setScrubbing(scrubbing: Boolean) = Unit
    override fun update(project: Project) = Unit
    override fun showTrimFrame(clip: MediaClip, sourceTimeUs: Long) = Unit
    override fun endTrimFrames() = Unit
    override fun previewVolume(itemId: String, volume: Float) = Unit

    override fun previewFades(itemId: String, fadeInUs: Long, fadeOutUs: Long) = Unit
    override fun previewBass(itemId: String, bassBoost: Float, distortion: Float) = Unit
    override fun hideCaption(itemId: String?) = Unit
    override fun hideOverlay(itemId: String?) = Unit
    override fun previewOpacity(itemId: String, opacity: Float?) = Unit
    // TODO(P7-04): green screen as a Core Image kernel with the shader's math (ChromaKeyMath, docs/qa/references/P4-04-green-screen/). Until then
    // this whole preview is the unavailable stub, so a keyed clip is not drawn on iOS at all rather than drawn wrong.
    override fun previewChromaKey(itemId: String, key: ChromaKey) = Unit
    // TODO(P7-04): shape masks as a Core Image kernel with the shader's math (MaskMath, docs/qa/references/P4-03-masks/). Same stub rule as the key.
    override fun previewMask(itemId: String, mask: ClipMask) = Unit
    override fun previewClipFraming(itemId: String, framing: Transform?) = Unit
    override fun armClipFraming(itemId: String?) = Unit

    override fun showOnlyClip(itemId: String?) = Unit

    override fun redrawFrame() = Unit

    override fun previewCutOut(itemId: String, settings: VideoCutOut?) = Unit
    // TODO(P7-04): the AVFoundation compositor draws the look (filter and adjustments) from the same ClipLook; until then a video shows no look on iOS.
    override fun previewLook(itemId: String, look: ClipLook) = Unit
    // TODO(P7-04): the 15 effects of P4-06a as Core Image / Metal passes after the compositor, from EffectMath's numbers and the references in
    // docs/qa/references/P4-06-effects/. Until then this whole preview is the unavailable stub: an effect is not drawn on iOS at all, never drawn wrong.
    override fun previewEffectIntensity(itemId: String, intensity: Float) = Unit

    override fun setSilent(silent: Boolean) = Unit
    override fun sampleClock(): ClockSample? = null
    override fun close() = Unit
}

private object UnavailableThumbnailReader : ThumbnailReader {
    override suspend fun thumbnail(source: MediaRef, timeUs: Long, sizePx: Int, geometry: ClipGeometry): Outcome<Thumbnail> =
        Outcome.Failure(AppError.Unexpected(UnsupportedOperationException("Thumbnails on iOS arrive with P7-03")))

    override suspend fun frame(source: MediaRef, timeUs: Long, longSidePx: Int, geometry: ClipGeometry): Outcome<Thumbnail> =
        Outcome.Failure(AppError.Unexpected(UnsupportedOperationException("Thumbnails on iOS arrive with P7-03")))

    override fun close() = Unit
}
