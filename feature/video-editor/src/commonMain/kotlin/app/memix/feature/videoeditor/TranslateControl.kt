package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.addTranslations
import app.memix.core.domain.project.captionStretches
import app.memix.core.domain.project.translatedCaptions
import app.memix.core.domain.project.withoutTranslations
import app.memix.core.domain.translate.CaptionTranslation
import app.memix.core.domain.translate.TranslateCaptionsUseCase
import app.memix.core.domain.translate.TranslationLanguage
import app.memix.core.model.project.SpeechCatalog
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Captions in a second language (L-63, spec docs/ux/specs/L-63-second-language.md): the phone translates the words on the video and they land as ordinary captions, in one undo step. Nothing in the
 * project changes before that, and what is chosen in the sheet stays for this visit.
 */
internal class TranslateControl(private val host: EditorHost, private val translate: TranslateCaptionsUseCase, private val measure: CaptionBlockMeasure) {
    private var fromTag: String? = null
    private var toTag: String? = null
    private var isUnder = true
    private var asking: Job? = null
    private var working: Job? = null

    fun open() {
        val project = host.currentProject() ?: return
        if (project.captionStretches().isEmpty()) return host.showToast(ToastMessage.Explain(Explanation.TRANSLATE_NO_CAPTIONS))
        host.preview?.pause()
        val sheet = TranslateUi(languages = null, from = null, to = null, isUnder = isUnder, hasTranslations = project.translatedCaptions().isNotEmpty(), isGoogle = translate.isGoogle)
        host.updateUiState { it.copy(translate = sheet) }
        asking?.cancel()
        asking = host.scope.launch {
            val languages = translate.languages().toPersistentList()
            val from = languages.find(fromTag) ?: translate.languageOf(project, languages) ?: languages.firstOrNull()
            val to = languages.find(toTag).takeIf { it != from } ?: languages.firstOrNull { it != from }
            change { it.copy(languages = languages, from = from, to = to) }
        }
    }

    /** Picking the language of the other side swaps the two. */
    fun pickFrom(tag: String) = change { sheet ->
        val from = sheet.languages?.find(tag)
        fromTag = tag
        sheet.copy(from = from, to = if (from == sheet.to) sheet.from else sheet.to, problem = null)
    }

    fun pickTo(tag: String) = change { sheet ->
        val to = sheet.languages?.find(tag)
        toTag = tag
        sheet.copy(to = to, from = if (to == sheet.from) sheet.to else sheet.from, problem = null)
    }

    fun pickPlace(under: Boolean) {
        isUnder = under
        change { it.copy(isUnder = under) }
    }

    fun start() {
        val sheet = host.uiState.translate ?: return
        val from = sheet.from ?: return
        val to = sheet.to ?: return
        val project = host.currentProject() ?: return
        if (sheet.work != null) return
        val needsDownload = !from.isReady || !to.isReady
        change { it.copy(problem = null, work = CaptionWork(isDownload = needsDownload, progress = null)) }
        working = host.scope.launch {
            if (needsDownload) {
                val got = translate.download(from, to)
                if (got is Outcome.Failure) return@launch fail(if (got.error == AppError.StorageFull) TranslateProblem.NO_ROOM else TranslateProblem.NO_DOWNLOAD)
                show(CaptionWork(isDownload = false, progress = null))
            }
            when (val done = translate(project, from, to) { progress -> show(CaptionWork(isDownload = false, progress)) }) {
                is Outcome.Success -> if (done.value.isEmpty()) fail(TranslateProblem.FAILED) else land(done.value, sheet.isUnder, from, to)
                is Outcome.Failure -> when (done.error) {
                    // The user closed the phone's own question about the download.
                    AppError.NotAllowed -> change { it.copy(work = null) }
                    AppError.Offline -> fail(TranslateProblem.NO_DOWNLOAD)
                    else -> fail(TranslateProblem.FAILED)
                }
            }
        }
    }

    /** Close, a drag down, back or Escape: stops the work first, then closes the sheet. */
    fun close() {
        asking?.cancel()
        if (host.uiState.translate?.work != null) {
            working?.cancel()
            return change { it.copy(work = null) }
        }
        host.updateUiState { it.copy(translate = null) }
        host.returnFocusTo(FocusTarget.TRANSLATE_TOOL)
    }

    fun remove() {
        close()
        host.commit(VideoEdit.TRANSLATE, value = "remove") { it.withoutTranslations() }
    }

    private fun land(translations: List<CaptionTranslation>, under: Boolean, from: TranslationLanguage, to: TranslationLanguage) {
        change { it.copy(work = null) }
        close()
        var landed = emptyList<String>()
        val value = "${from.tag}_${to.tag}_${if (under) "under" else "instead"}"
        val isIn = host.commit(VideoEdit.TRANSLATE, value = value) { project ->
            project.addTranslations(translations, under, SpeechCatalog.joinerOf(to.tag), measure, host::newId).also { landed = it.itemIds }.project
        }
        if (!isIn) return
        val shown = host.newLanding(landed.toPersistentSet())
        host.updateUiState { it.copy(landed = shown) }
        host.preview?.seekTo(translations.first().captions.first().startUs)
        host.showToast(ToastMessage.CaptionsTranslated(translate.isGoogle))
    }

    private fun fail(problem: TranslateProblem) = change { it.copy(work = null, problem = problem) }

    // The last progress may come after the user stopped it.
    private fun show(work: CaptionWork) = change { if (it.work == null) it else it.copy(work = work) }

    private fun change(transform: (TranslateUi) -> TranslateUi) = host.updateUiState { state -> state.translate?.let { state.copy(translate = transform(it)) } ?: state }

    private fun ImmutableList<TranslationLanguage>.find(tag: String?): TranslationLanguage? = firstOrNull { it.tag == tag }
}
