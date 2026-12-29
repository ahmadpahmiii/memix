package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.domain.speech.SpokenIn
import kotlinx.collections.immutable.ImmutableList

/**
 * The Auto captions sheet (L-56). [languages]: what this phone can write down, null while that is being found out and empty when it can't at all. [places]: where the video has sound to listen to.
 * [hasCaptions]: some were written before, so they can be taken out. [work]: what is going on now, null while choosing.
 */
@Immutable
data class AutoCaptionsUi(
    val languages: ImmutableList<SpeechLanguage>?,
    val language: SpeechLanguage?,
    val places: ImmutableList<SpokenIn>,
    val place: SpokenIn,
    val inLines: Boolean,
    val hasCaptions: Boolean,
    val work: CaptionWork? = null,
    val problem: CaptionProblem? = null,
)

/** Getting the language onto the phone, then listening; [progress] is 0 to 1, or null when the phone doesn't tell. */
@Immutable
data class CaptionWork(val isDownload: Boolean, val progress: Float?)

/** Why there are no captions: a permission was refused, the language didn't arrive, the phone's recognizer failed, or nobody says anything. */
enum class CaptionProblem { NOT_ALLOWED, NO_DOWNLOAD, FAILED, NOTHING_SAID }
