package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.domain.sound.OpenSoundPlayerUseCase
import app.memix.core.domain.speech.ReadAloudUseCase
import app.memix.core.domain.speech.ReadingVoice
import app.memix.core.domain.speech.SpeechLanguage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The Read aloud sheet of a caption (L-57). [languages]: those the phone has a voice for, null while that is being found out and empty when it has none. [voices]: those of [language], [voice] the picked
 * one. [isLanguageMissing]: the phone has no voice for the language of this text, so [language] is only the nearest. [hasMore]: there are other texts too, read as well with [readsAll]. [work]: what is
 * going on now, null while choosing. [hasFailed]: the voice couldn't read it.
 */
@Immutable
data class ReadAloudUi(
    val languages: ImmutableList<SpeechLanguage>?,
    val hasMore: Boolean,
    val readsAll: Boolean,
    val language: SpeechLanguage? = null,
    val isLanguageMissing: Boolean = false,
    val voices: ImmutableList<ReadingVoice> = persistentListOf(),
    val voice: ReadingVoice? = null,
    val work: CaptionWork? = null,
    val hasFailed: Boolean = false,
)

/** What reading captions aloud needs (L-57), handed over together so the editor's constructor stays readable. */
class EditorReadAloud(val readAloud: ReadAloudUseCase, val openSoundPlayer: OpenSoundPlayerUseCase)
