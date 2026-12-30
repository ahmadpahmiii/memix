package app.memix.feature.videoeditor

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.addSungWords
import app.memix.core.domain.project.addWords
import app.memix.core.domain.project.tappedWords
import app.memix.core.domain.project.withoutTappedWords
import app.memix.core.domain.speech.PlaceWordsUseCase
import app.memix.core.domain.speech.PlacedWords
import app.memix.core.domain.speech.SpokenIn
import app.memix.core.domain.speech.SpokenWord
import app.memix.core.domain.speech.WordsMisfit
import app.memix.core.domain.speech.placesToPutWords
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.WordTapCatalog
import app.memix.core.model.text.takeGraphemes
import kotlin.time.Duration.Companion.microseconds
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Tap the words (L-41, spec docs/ux/specs/L-41-tap-the-words.md): the words typed in the sheet are tapped one by one while the video plays. The taps are only kept here; the
 * captions land together at the end as one undo step, so the video never stops for an edit in between. Wherever the video plays from, the words from there on are tapped again.
 * Or Memix finds each word's moment on the voice by itself (L-67, spec docs/ux/specs/L-67-words-on-the-voice.md).
 */
internal class WordTapControl(private val host: EditorHost, private val placeWords: PlaceWordsUseCase, private val measure: CaptionBlockMeasure) {
    private var text = ""
    private var where: SpokenIn? = null
    private var inLines = true
    private var words: List<String> = emptyList()
    private val startsUs = mutableListOf<Long>()
    private var watching: Job? = null
    private var playing: Job? = null
    private var placing: Job? = null

    fun open() {
        val project = host.currentProject() ?: return
        if (host.uiState.timeline.isEmpty) return
        host.preview?.pause()
        val places = project.placesToPutWords().toPersistentList()
        val at = where?.takeIf { it in places } ?: places.firstOrNull()
        host.updateUiState { it.copy(wordsSheet = WordsSheetUi(text, hasTapped = project.tappedWords().isNotEmpty(), places, at, inLines)) }
    }

    fun pickPlace(place: SpokenIn) {
        where = place
        change { it.copy(place = place, problem = null) }
    }

    fun pickLines(lines: Boolean) {
        inLines = lines
        change { it.copy(inLines = lines) }
    }

    /** Put them on the voice. */
    fun place(typed: String) {
        text = typed
        val sheet = host.uiState.wordsSheet ?: return
        val place = sheet.place ?: return
        val project = host.currentProject() ?: return
        val lines = WordTapCatalog.linesOf(typed).firstWords()
        if (lines.isEmpty() || sheet.progress != null) return
        change { it.copy(progress = 0f, problem = null) }
        placing = host.scope.launch {
            // Progress may still come after the user stopped it.
            when (val answer = placeWords(project, place, lines, inLines) { progress -> change { if (it.progress == null) it else it.copy(progress = progress) } }) {
                is Outcome.Success -> when (val words = answer.value) {
                    is PlacedWords.Placed -> landOnVoice(words.captions)
                    is PlacedWords.Misfit -> fail(if (words.why == WordsMisfit.NO_VOICE) WordsProblem.NO_VOICE else WordsProblem.TOO_MANY)
                }
                is Outcome.Failure -> fail(WordsProblem.FAILED)
            }
        }
    }

    private fun landOnVoice(captions: List<SpokenWord>) {
        leaveSheet()
        val id = host.newId()
        if (!host.commit(VideoEdit.WORDS, value = if (inLines) "voice_lines" else "voice_words") { it.addSungWords(captions, id, measure, host.newId()) }) return
        val count = showLanded(id)?.count ?: return
        host.showToast(ToastMessage.CaptionsWritten(count, isCut = false))
    }

    private fun fail(problem: WordsProblem) = change { it.copy(progress = null, problem = problem) }

    private fun change(transform: (WordsSheetUi) -> WordsSheetUi) = host.updateUiState { state -> state.wordsSheet?.let { state.copy(wordsSheet = transform(it)) } ?: state }

    // As many words as fit on one video, none of them longer than a caption may be.
    private fun List<List<String>>.firstWords(): List<List<String>> {
        var left = WordTapCatalog.MAX_WORDS
        return map { line -> line.take(left).also { left -= it.size }.map { it.takeGraphemes(CaptionCatalog.MAX_CHARACTERS) } }.filter { it.isNotEmpty() }
    }

    /** Close, back or Stop: stops looking for the voice first, then closes the sheet; [typed] stays for the next time. */
    fun closeSheet(typed: String) {
        text = typed
        if (host.uiState.wordsSheet?.progress != null) {
            placing?.cancel()
            return change { it.copy(progress = null) }
        }
        leaveSheet()
    }

    private fun leaveSheet() {
        host.updateUiState { it.copy(wordsSheet = null) }
        host.returnFocusTo(FocusTarget.WORDS_TOOL)
    }

    /** Remove the words this sheet put on the video. */
    fun removeTapped(typed: String) {
        closeSheet(typed)
        host.commit(VideoEdit.WORDS, value = "0") { it.withoutTappedWords() }
    }

    /** Start tapping: the bar takes the place of the tools. */
    fun start(typed: String) {
        text = typed
        words = WordTapCatalog.linesOf(typed).firstWords().flatten()
        val session = host.preview
        if (words.isEmpty() || session == null) return
        startsUs.clear()
        playing?.cancel()
        host.updateUiState { it.copy(wordsSheet = null) }
        show(isPlaying = false)
        watching?.cancel()
        watching = host.scope.launch {
            session.playback.map { it.isPlaying }.distinctUntilChanged().collect { isPlaying ->
                if (isPlaying) startsUs.removeAll { it >= host.currentPositionUs() }
                show(isPlaying)
            }
        }
    }

    /** The pad went down: the next word shows from here. While paused it plays the video. */
    fun tap() {
        val session = host.preview ?: return
        if (host.uiState.wordTap == null) return
        if (!session.playback.value.isPlaying) return session.play()
        // The player's own clock: the published position lags it by a frame or two.
        val atUs = ((session.sampleClock()?.positionUs ?: host.currentPositionUs()) - WordTapCatalog.EARLY_US).coerceAtLeast(0L)
        startsUs.removeAll { it > atUs }
        if (startsUs.isNotEmpty() && atUs - startsUs.last() < WordTapCatalog.FASTEST_US) return
        startsUs += atUs
        if (startsUs.size == words.size) finish() else show(isPlaying = true)
    }

    /** Back a little: the video goes on from [BACK_US] before the last tap, and the words from there are tapped again. */
    fun back() {
        val session = host.preview ?: return
        val toUs = ((startsUs.lastOrNull() ?: return) - BACK_US).coerceAtLeast(0L)
        startsUs.removeAll { it >= toUs }
        session.seekTo(toUs)
        show(session.playback.value.isPlaying)
    }

    /** Done, and after the last word: the words tapped so far land. */
    fun finish() {
        if (startsUs.isEmpty()) return cancel()
        val sentenceId = host.newId()
        val said = words.toList()
        val starts = startsUs.toList()
        cancel()
        if (!host.commit(VideoEdit.WORDS, value = starts.size.toString()) { it.addWords(said, starts, sentenceId, measure, host.newId()) }) return
        val landed = showLanded(sentenceId) ?: return
        host.showToast(ToastMessage.WordsAdded(landed.count, landed.fromUs), spokenOnly = true)
    }

    private class Landed(val count: Int, val fromUs: Long)

    // The words bounce and play once, so the user sees at once whether they come with the voice. Null when none landed.
    private fun showLanded(id: String): Landed? {
        val landed = host.currentProject()?.tappedWords().orEmpty().filter { id in it.id }
        val fromUs = landed.minOfOrNull { it.startUs } ?: return null
        val untilUs = landed.maxOf { it.startUs + it.durationUs }
        val bonk = host.newLanding(landed.map { it.id }.toPersistentSet())
        host.updateUiState { it.copy(landed = bonk) }
        playing?.cancel()
        host.preview?.let { session -> playing = host.scope.launch { if (session.playOnce(fromUs, untilUs, limit = (untilUs - fromUs).microseconds * 2)) session.seekTo(fromUs) } }
        return Landed(landed.size, fromUs)
    }

    /** Close, or system back: the taps are gone, the words stay in the sheet. */
    fun cancel() {
        watching?.cancel()
        host.preview?.pause()
        startsUs.clear()
        host.updateUiState { it.copy(wordTap = null) }
        host.returnFocusTo(FocusTarget.WORDS_TOOL)
    }

    private fun show(isPlaying: Boolean) {
        val at = startsUs.size.coerceAtMost(words.lastIndex)
        val bar = WordTapUi(words[at], words.drop(at + 1).take(WORDS_AHEAD).joinToString(" "), startsUs.size, words.size, isPlaying)
        host.updateUiState { it.copy(wordTap = bar) }
    }

    private companion object {
        const val WORDS_AHEAD = 6
        const val BACK_US = 1_500_000L
    }
}
