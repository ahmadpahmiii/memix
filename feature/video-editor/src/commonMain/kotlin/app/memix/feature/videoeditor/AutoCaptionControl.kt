package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.addWrittenCaptions
import app.memix.core.domain.project.withoutWrittenCaptions
import app.memix.core.domain.project.writtenCaptions
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.domain.speech.SpokenIn
import app.memix.core.domain.speech.WriteCaptionsUseCase
import app.memix.core.domain.speech.WrittenCaptions
import app.memix.core.domain.speech.placesToListen
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Auto captions (L-56, spec docs/ux/specs/L-56-auto-captions.md): the phone listens to the video and the words land as ordinary captions, in one undo step. Nothing in the project changes before
 * that, and what is chosen in the sheet stays for this visit.
 */
internal class AutoCaptionControl(private val host: EditorHost, private val writeCaptions: WriteCaptionsUseCase, private val measure: CaptionBlockMeasure) {
    private var languages: ImmutableList<SpeechLanguage>? = null
    private var languageTag: String? = null
    private var place: SpokenIn? = null
    private var inLines = true
    private var asking: Job? = null
    private var working: Job? = null

    fun open() {
        val project = host.currentProject() ?: return
        val places = project.placesToListen().toPersistentList()
        if (places.isEmpty()) return host.showToast(ToastMessage.Explain(Explanation.CAPTIONS_NO_SOUND))
        host.preview?.pause()
        val at = place?.takeIf { it in places } ?: places.first()
        host.updateUiState { it.copy(autoCaptions = AutoCaptionsUi(languages, languages?.chosen(), places, at, inLines, hasCaptions = project.writtenCaptions().isNotEmpty())) }
        // Asked every time: a language may have come or gone since.
        asking?.cancel()
        asking = host.scope.launch {
            val found = writeCaptions.languages().toPersistentList()
            languages = found
            change { it.copy(languages = found, language = found.chosen()) }
        }
    }

    fun pickLanguage(tag: String) {
        languageTag = tag
        change { it.copy(language = it.languages?.chosen(), problem = null) }
    }

    fun pickPlace(where: SpokenIn) {
        place = where
        change { it.copy(place = where, problem = null) }
    }

    fun pickLines(lines: Boolean) {
        inLines = lines
        change { it.copy(inLines = lines) }
    }

    /** The phone wants the microphone permission for this language, and the user said no. */
    fun refused() = change { it.copy(problem = CaptionProblem.NOT_ALLOWED) }

    fun write() {
        val sheet = host.uiState.autoCaptions ?: return
        val language = sheet.language ?: return
        val project = host.currentProject() ?: return
        if (sheet.work != null) return
        asking?.cancel()
        change { it.copy(problem = null, work = CaptionWork(isDownload = !language.isReady, progress = null)) }
        working = host.scope.launch {
            if (!language.isReady) {
                val got = writeCaptions.download(language) { progress -> show(CaptionWork(isDownload = true, progress)) }
                if (got is Outcome.Failure) return@launch fail(CaptionProblem.NO_DOWNLOAD)
                languages = languages?.map { if (it.tag == language.tag) it.copy(isReady = true) else it }?.toPersistentList()
                change { it.copy(languages = languages, language = languages?.chosen()) }
            }
            show(CaptionWork(isDownload = false, progress = 0f))
            when (val written = writeCaptions(project, sheet.place, language, inLines) { progress -> show(CaptionWork(isDownload = false, progress)) }) {
                is Outcome.Success -> if (written.value.captions.isEmpty()) fail(CaptionProblem.NOTHING_SAID) else land(written.value, sheet.place, language)
                is Outcome.Failure -> fail(if (written.error == AppError.NotAllowed) CaptionProblem.NOT_ALLOWED else CaptionProblem.FAILED)
            }
        }
    }

    /** Close, a drag down, back or Escape: stops the work first, then closes the sheet. */
    fun close() {
        asking?.cancel()
        if (host.uiState.autoCaptions?.work != null) {
            working?.cancel()
            return change { it.copy(work = null) }
        }
        host.updateUiState { it.copy(autoCaptions = null) }
        host.returnFocusTo(FocusTarget.AUTO_CAPTIONS_TOOL)
    }

    fun remove() {
        close()
        host.commit(VideoEdit.AUTO_CAPTIONS, value = "remove") { it.withoutWrittenCaptions() }
    }

    private fun land(written: WrittenCaptions, where: SpokenIn, language: SpeechLanguage) {
        change { it.copy(work = null) }
        close()
        val value = "${language.tag}_${if (inLines) "lines" else "words"}"
        if (!host.commit(VideoEdit.AUTO_CAPTIONS, value = value) { it.addWrittenCaptions(written.captions, where, host.newId(), measure, host.newId()) }) return
        val landed = host.currentProject()?.writtenCaptions(where).orEmpty()
        val fromUs = landed.minOfOrNull { it.startUs } ?: return
        val shown = host.newLanding(landed.map { it.id }.toPersistentSet())
        host.updateUiState { it.copy(landed = shown) }
        host.preview?.seekTo(fromUs)
        host.showToast(ToastMessage.CaptionsWritten(landed.size, written.isCut))
    }

    private fun fail(problem: CaptionProblem) = change { it.copy(work = null, problem = problem) }

    // The phone may tell its progress many times a second, also after the user stopped it.
    private fun show(work: CaptionWork) = change { if (it.work == null) it else it.copy(work = work) }

    private fun change(transform: (AutoCaptionsUi) -> AutoCaptionsUi) = host.updateUiState { state -> state.autoCaptions?.let { state.copy(autoCaptions = transform(it)) } ?: state }

    private fun List<SpeechLanguage>.chosen(): SpeechLanguage? = firstOrNull { it.tag == languageTag } ?: firstOrNull()
}
