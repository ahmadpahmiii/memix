package app.memix.feature.videoeditor

import app.memix.core.domain.project.ReadingLanding
import app.memix.core.domain.project.addReadings
import app.memix.core.domain.project.readableStretches
import app.memix.core.domain.sound.SoundPlayer
import app.memix.core.domain.speech.CaptionReading
import app.memix.core.domain.speech.ReadingVoice
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.model.project.TextItem
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Read aloud (L-57, spec docs/ux/specs/L-57-read-aloud.md): a voice of the phone says the selected caption, or all of them, and it lands as an ordinary sound, in one undo step. A tap on a voice lets it
 * say the caption. The voice picked last stays for this visit.
 */
internal class ReadAloudControl(private val host: EditorHost, private val projectId: String, private val tools: EditorReadAloud) {
    private var voicesOf = emptyMap<SpeechLanguage, List<ReadingVoice>>()
    private var chosen = emptyList<TextItem>()
    private var all = emptyList<List<TextItem>>()
    private var lastVoiceId: String? = null
    private var readsAll = false
    private var player: SoundPlayer? = null

    // Only listened to; their files go when the sheet closes.
    private var samples = emptyList<CaptionReading>()
    private var asking: Job? = null
    private var listening: Job? = null
    private var working: Job? = null

    /** Whether captions have the tool. */
    val isOn: Boolean get() = tools.readAloud.isOn

    fun open() {
        val itemId = host.uiState.selectedItemId ?: return
        all = host.currentProject()?.readableStretches(itemId) ?: return
        chosen = all.firstOrNull { stretch -> stretch.any { it.id == itemId } } ?: return host.showToast(ToastMessage.Explain(Explanation.READ_NO_WORDS))
        host.preview?.pause()
        host.updateUiState { it.copy(readAloud = ReadAloudUi(languages = null, hasMore = all.size > 1, readsAll = readsAll)) }
        asking?.cancel()
        asking = host.scope.launch {
            voicesOf = tools.readAloud.voices()
            val languages = voicesOf.keys.toPersistentList()
            val spoken = tools.readAloud.languageOf(chosen, languages)
            change { it.copy(languages = languages, isLanguageMissing = spoken == null).speaking(spoken ?: languages.firstOrNull()) }
        }
    }

    fun pickLanguage(tag: String) {
        stopListening()
        change { it.copy(isLanguageMissing = false, hasFailed = false).speaking(voicesOf.keys.firstOrNull { language -> language.tag == tag }) }
    }

    /** Picks the voice and lets it say the caption; tapped again, it says it again. */
    fun pickVoice(id: String) {
        val sheet = host.uiState.readAloud ?: return
        val language = sheet.language ?: return
        val voice = sheet.voices.firstOrNull { it.id == id } ?: return
        lastVoiceId = id
        change { it.copy(voice = voice, hasFailed = false) }
        stopListening()
        listening = host.scope.launch {
            val sample = tools.readAloud(projectId, listOf(chosen), language, voice) {}
            samples = samples + sample
            val sound = sample.firstOrNull() ?: return@launch change { it.copy(hasFailed = true) }
            (player ?: tools.openSoundPlayer().also { player = it }).play(sound.media)
        }
    }

    fun pickAll(isAll: Boolean) {
        readsAll = isAll
        change { it.copy(readsAll = isAll) }
    }

    fun start() {
        val sheet = host.uiState.readAloud ?: return
        val language = sheet.language ?: return
        val voice = sheet.voice ?: return
        if (sheet.work != null) return
        stopListening()
        val isAll = sheet.hasMore && sheet.readsAll
        change { it.copy(hasFailed = false, work = CaptionWork(isDownload = false, progress = if (isAll) 0f else null)) }
        working = host.scope.launch {
            val readings = tools.readAloud(projectId, if (isAll) all else listOf(chosen), language, voice) { progress -> if (isAll) show(progress) }
            change { it.copy(work = null) }
            if (readings.isEmpty()) change { it.copy(hasFailed = true) } else land(readings, "${language.tag}_${if (isAll) "all" else "one"}")
        }
    }

    /** Close, a drag down, back or Escape: stops the reading first, then closes the sheet. */
    fun close() {
        asking?.cancel()
        stopListening()
        if (host.uiState.readAloud?.work != null) {
            working?.cancel()
            return change { it.copy(work = null) }
        }
        val unused = samples
        samples = emptyList()
        if (unused.isNotEmpty()) host.scope.launch { tools.readAloud.discard(unused) }
        host.updateUiState { it.copy(readAloud = null) }
        host.returnFocusTo(FocusTarget.READ_ALOUD_TOOL)
    }

    /** The editor's ViewModel is gone. */
    fun release() {
        player?.close()
        player = null
    }

    private suspend fun land(readings: List<CaptionReading>, value: String) {
        close()
        var landing: ReadingLanding? = null
        val isIn = host.commit(VideoEdit.READ_ALOUD, value = value) { project -> project.addReadings(readings, host::newId).also { landing = it }.project }
        if (!isIn) return tools.readAloud.discard(readings)
        val sounds = landing?.sounds.orEmpty()
        sounds.firstOrNull()?.let { first ->
            val shown = host.newLanding(sounds.map { it.id }.toPersistentSet())
            host.updateUiState { it.copy(landed = shown) }
            host.preview?.seekTo(first.startUs)
        }
        host.showToast(ToastMessage.ReadAloud(isCut = landing?.isCut == true))
    }

    private fun stopListening() {
        listening?.cancel()
        player?.stop()
    }

    private fun ReadAloudUi.speaking(next: SpeechLanguage?): ReadAloudUi {
        val voices = voicesOf[next].orEmpty().toPersistentList()
        return copy(language = next, voices = voices, voice = voices.firstOrNull { it.id == lastVoiceId } ?: voices.firstOrNull())
    }

    // The last progress may come after the user stopped it.
    private fun show(progress: Float) = change { if (it.work == null) it else it.copy(work = it.work.copy(progress = progress)) }

    private fun change(transform: (ReadAloudUi) -> ReadAloudUi) = host.updateUiState { state -> state.readAloud?.let { state.copy(readAloud = transform(it)) } ?: state }
}
