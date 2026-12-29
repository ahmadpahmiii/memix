package app.memix.core.domain.speech

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.OriginalSound
import app.memix.core.domain.project.originalSoundOf
import app.memix.core.domain.project.projectTimeOf
import app.memix.core.domain.project.tracks
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import app.memix.core.model.project.SpeechCatalog
import app.memix.core.model.project.SpeedCatalog
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.TrackKind

/** Where somebody talks: in the video itself, in an overlay (a reaction), or on the audio lanes (a voiceover, a detached sound). */
enum class SpokenIn { VIDEO, OVERLAY, VOICE }

/** Where this video has sound that can be written down, best guess first: a recorded voiceover is there to be heard. */
fun Project.placesToListen(): List<SpokenIn> {
    val places = SpokenIn.entries.filter { spokenItems(it).isNotEmpty() }
    val hasVoiceover = spokenItems(SpokenIn.VOICE).any { it is AudioClip && it.source.origin == MediaOrigin.Recording }
    return if (hasVoiceover) places.sortedBy { it != SpokenIn.VOICE } else places
}

// A clip that plays backwards says nothing.
internal fun Project.spokenItems(where: SpokenIn): List<TimelineItem> {
    val kind = when (where) {
        SpokenIn.VIDEO -> TrackKind.MAIN_VIDEO
        SpokenIn.OVERLAY -> TrackKind.OVERLAY
        SpokenIn.VOICE -> TrackKind.AUDIO
    }
    return tracks().filter { it.kind == kind }.flatMap { it.items }.filter { item ->
        when (item) {
            is AudioClip -> true
            is MediaClip -> item.source.kind == MediaKind.VIDEO && !item.reversed && originalSoundOf(item.id) == OriginalSound.PLAYS && !SpeedCatalog.silences(item)
            else -> false
        }
    }.sortedBy { it.startUs }
}

/** What [WriteCaptionsUseCase] found, in timeline time. [isCut]: there is more talking than [SpeechCatalog.MAX_CAPTIONS] captions hold. */
data class WrittenCaptions(val captions: List<SpokenWord>, val isCut: Boolean)

/**
 * Auto captions (L-56): listens to what is said in one place of a project, piece by piece, and gives the captions for it. Nothing is changed in the project. A piece the phone can't make out is
 * left out; it fails only when that leaves no words at all. Main-safe.
 */
class WriteCaptionsUseCase(private val videoEngine: VideoEngine, private val writer: SpeechWriter) {
    suspend fun languages(): List<SpeechLanguage> = writer.languages()

    suspend fun download(language: SpeechLanguage, onProgress: (Float) -> Unit): Outcome<Unit> = writer.download(language, onProgress)

    suspend operator fun invoke(project: Project, where: SpokenIn, language: SpeechLanguage, inLines: Boolean, onProgress: (Float) -> Unit): Outcome<WrittenCaptions> {
        val pieces = mutableListOf<Pair<TimelineItem, SoundPiece>>()
        var failure: Outcome.Failure? = null
        for (item in project.spokenItems(where)) {
            val (source, fromUs, untilUs) = item.sound() ?: continue
            when (val peaks = videoEngine.waveform(source)) {
                is Outcome.Success -> peaks.value.piecesWithSound(fromUs, untilUs).mapTo(pieces) { item to it }
                is Outcome.Failure -> failure = peaks
            }
        }
        val allUs = pieces.sumOf { (_, piece) -> piece.untilUs - piece.fromUs }.coerceAtLeast(1)
        val joiner = SpeechCatalog.joinerOf(language.tag)
        val words = mutableListOf<SpokenWord>()
        var doneUs = 0L
        var failedInARow = 0
        for ((item, piece) in pieces) {
            onProgress(doneUs.toFloat() / allUs)
            val source = item.sound()?.source ?: continue
            when (val heard = writer.write(source, piece, language)) {
                is Outcome.Success -> {
                    failedInARow = 0
                    wordsOf(piece, heard.value).mapTo(words) { it.copy(startUs = item.timeOf(it.startUs), untilUs = item.timeOf(it.untilUs)) }
                }
                is Outcome.Failure -> {
                    failure = heard
                    failedInARow++
                    // The user said no, or the phone's recognizer doesn't work at all: trying every piece would only take long.
                    if (heard.error == AppError.NotAllowed || (words.isEmpty() && failedInARow == GIVE_UP_AFTER)) return heard
                }
            }
            doneUs += piece.untilUs - piece.fromUs
            // Enough for every caption there is room for: the rest of a long video isn't listened to for nothing.
            if (captionsOf(words, inLines, joiner).size == SpeechCatalog.MAX_CAPTIONS) return Outcome.Success(WrittenCaptions(captionsOf(words, inLines, joiner), isCut = true))
        }
        if (words.isEmpty() && failure != null) return failure
        return Outcome.Success(WrittenCaptions(captionsOf(words, inLines, joiner), isCut = false))
    }

    private data class Sound(val source: MediaRef, val fromUs: Long, val untilUs: Long)

    private fun TimelineItem.sound(): Sound? = when (this) {
        is AudioClip -> Sound(source, trimInUs, trimOutUs)
        is MediaClip -> Sound(source, trimInUs, trimOutUs)
        else -> null
    }

    private fun TimelineItem.timeOf(sourceUs: Long): Long = when (this) {
        is AudioClip -> startUs + effects.timelineLengthOf((sourceUs - trimInUs).coerceAtLeast(0)).coerceAtMost(durationUs)
        is MediaClip -> projectTimeOf(this, sourceUs)
        else -> startUs
    }

    private companion object {
        const val GIVE_UP_AFTER = 3
    }
}
