package app.memix.engine.video

import app.memix.core.domain.image.PictureSharpener
import app.memix.core.domain.mysound.SoundImporter
import app.memix.core.domain.speech.SpeechWriter
import app.memix.core.domain.speech.VoiceReader
import app.memix.core.domain.steady.FilmPictures
import app.memix.core.domain.template.TemplatePreviewPlayers
import app.memix.core.domain.text.CaptionMeasurer
import app.memix.core.domain.video.VideoEngine
import app.memix.core.domain.voiceover.VoiceRecorder
import app.memix.core.ui.scene.SceneCaptions
import app.memix.engine.video.speech.AndroidSpeechWriter
import app.memix.engine.video.speech.AndroidVoiceReader
import app.memix.engine.video.steady.AndroidFilmPictures
import app.memix.engine.video.sharp.NetPictureSharpener
import kotlinx.coroutines.Dispatchers
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual val videoEngineModule = module {
    // Lazy like every Koin single: nothing Media3 loads until the first export.
    single<VideoEngine> {
        Media3VideoEngine(
            androidContext(),
            files = get(),
            logger = get(),
            ioDispatcher = Dispatchers.IO,
            captionRenderer = get(),
            measureSoundOnsets = getProperty(HAND_CHECKS_PROPERTY, false),
        )
    }
    // My sounds' import (P3-07): converts a picked audio file, or a video's sound, to an .m4a.
    single<SoundImporter> { Media3SoundImporter(androidContext(), ioDispatcher = Dispatchers.IO, logger = get()) }
    // The voiceover microphone (P3-08): used only while the editor is on screen.
    single<VoiceRecorder> { AndroidVoiceRecorder(androidContext(), ioDispatcher = Dispatchers.IO, logger = get(), logDetails = getProperty(HAND_CHECKS_PROPERTY, false)) }
    // Auto captions (L-56): writes down what is said, on the phone itself.
    single<SpeechWriter> { AndroidSpeechWriter(androidContext(), ioDispatcher = Dispatchers.IO, logger = get()) }
    single<VoiceReader> { AndroidVoiceReader(androidContext(), ioDispatcher = Dispatchers.IO, logger = get()) }
    // Steady video (L-58): goes through a file's pictures to measure the camera's shake.
    single<FilmPictures> { AndroidFilmPictures(androidContext(), logger = get()) }
    // Make HD (L-69): makes a small photo big and sharp.
    single<PictureSharpener> { NetPictureSharpener() }
    // One renderer for the editor's caption measures and stand-in and the engine's overlays (P1-10).
    single { AndroidCaptionRenderer(fontSource = get(), ioDispatcher = Dispatchers.IO, logger = get()) }
    single<CaptionMeasurer> { get<AndroidCaptionRenderer>() }
    // The photo editor's text layers draw with the same renderer (P2-03).
    single<SceneCaptions> { AndroidSceneCaptions(get<AndroidCaptionRenderer>()) }
    // The Template screen's muted looping preview (P4-05a); its own small player, never the editor's.
    single<TemplatePreviewPlayers> { AndroidTemplatePreviewPlayers(androidContext(), logger = get()) }
}
