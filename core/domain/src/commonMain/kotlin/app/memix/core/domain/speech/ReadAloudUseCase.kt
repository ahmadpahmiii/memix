package app.memix.core.domain.speech

import app.memix.core.domain.AppConfig
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.translate.TextTranslator
import app.memix.core.domain.translate.calm
import app.memix.core.domain.translate.said
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.SpeechCatalog
import app.memix.core.model.project.TextItem
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** [captions], said one after the other, as the sound [media]. */
class CaptionReading(val captions: List<TextItem>, val media: MediaRef)

/** Reads captions aloud with the phone's own voices (L-57). The sounds go straight into the draft's own folder; nothing is changed in the project. Main-safe. */
class ReadAloudUseCase(
    private val appConfig: AppConfig,
    private val reader: VoiceReader,
    private val translator: TextTranslator,
    private val mediaFiles: MediaFiles,
    private val inspector: MediaInspector,
    private val leftoverCleaner: LeftoverMediaCleaner,
) {
    /** Off until the terms of the phones' voices are read and allow it (docs/ux/specs/L-57-read-aloud.md → The switch). */
    val isOn: Boolean get() = appConfig.isReadAloudOn

    suspend fun voices(): Map<SpeechLanguage, List<ReadingVoice>> = reader.voices()

    /** The one of [languages] that [captions] are in, the first when the phone can't tell; null when it has no voice for their language. */
    suspend fun languageOf(captions: List<TextItem>, languages: List<SpeechLanguage>): SpeechLanguage? {
        val tag = translator.languageOf(captions.said(" ").calm().withoutPictures()) ?: return languages.firstOrNull()
        // In their own order: of two countries with one language, the user's comes first.
        return languages.firstOrNull { it.tag.mainLanguage() == tag.mainLanguage() }
    }

    /** One reading for each of [stretches] that the voice can say, in the same order; none when it can't say any. */
    suspend operator fun invoke(projectId: String, stretches: List<List<TextItem>>, language: SpeechLanguage, voice: ReadingVoice, onProgress: (Float) -> Unit): List<CaptionReading> {
        // The launch cleanup deletes what no saved draft uses, which a new project's readings are until its first save.
        leftoverCleaner.awaitDone()
        val lines = stretches.map { ReadingLine(it.said(SpeechCatalog.joinerOf(language.tag)).calm().withoutPictures(), MediaPaths.newCopy(projectId, MediaKind.AUDIO, "wav")) }
        // Stopped half-way nothing is kept, and a damaged file never is.
        var readings = emptyList<CaptionReading>()
        try {
            reader.read(lines, voice, onProgress)
            readings = stretches.zip(lines).mapNotNull { (stretch, line) ->
                val lengthUs = inspector.inspect(line.destination, MediaKind.AUDIO)?.durationUs ?: return@mapNotNull null
                CaptionReading(stretch, MediaRef(MediaOrigin.Recording, MediaKind.AUDIO, cachedCopyPath = line.destination, durationUs = lengthUs, hasAudio = true))
            }
            return readings
        } finally {
            if (readings.size < lines.size) withContext(NonCancellable) { mediaFiles.delete(lines.map { it.destination } - readings.mapNotNull { it.media.cachedCopyPath }.toSet()) }
        }
    }

    /** Deletes the files of [readings] that didn't land. */
    suspend fun discard(readings: List<CaptionReading>) = mediaFiles.delete(readings.mapNotNull { it.media.cachedCopyPath })

    // A voice says "face with tears of joy" for each 😂.
    private fun String.withoutPictures(): String = filterNot { it.isSurrogate() || it.category == CharCategory.OTHER_SYMBOL || it == PICTURE_MARK }

    private companion object {
        /** Asks for the picture form of the sign before it. */
        const val PICTURE_MARK = '\uFE0F'
    }
}
