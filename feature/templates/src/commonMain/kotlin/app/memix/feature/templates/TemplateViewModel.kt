package app.memix.feature.templates

import androidx.lifecycle.viewModelScope
import app.memix.core.designsystem.MemixMotion
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.community.HideCommunityItemUseCase
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.sound.ReportTemplateUseCase
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.template.ObserveTemplateUseCase
import app.memix.core.domain.template.OpenTemplateInEditorUseCase
import app.memix.core.domain.template.OpenTemplatePreviewUseCase
import app.memix.core.domain.template.PrepareTemplateAssetsUseCase
import app.memix.core.domain.template.ReadSlotThumbnailUseCase
import app.memix.core.domain.template.RefreshTemplateUseCase
import app.memix.core.domain.template.TemplateAssetsState
import app.memix.core.domain.template.TemplateFill
import app.memix.core.domain.template.TemplateFills
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.domain.template.slotNoteOf
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.template.SlotMedia
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCatalog
import app.memix.core.ui.MemixViewModel
import app.memix.feature.mediaimport.ImportUiState
import app.memix.feature.mediaimport.LandingResult
import app.memix.feature.mediaimport.ProjectImportUi
import app.memix.feature.mediaimport.ProjectPickImport
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

private const val THUMBNAIL_SIZE_PX = 168
private const val PERCENT = 100f
private val TOAST_TIME = 3_000.milliseconds

/**
 * The Template screen (spec P4-05): the muted looping preview and the facts (05a), and the slot fill with Open in editor (05b).
 * It reads the saved row at once and refreshes it behind (24 h rule), so it opens offline for a template the phone has seen; a
 * template taken down after it was saved keeps working from the copy.
 *
 * What the user puts in is kept by [TemplateFills] for this app run, so leaving and coming back restores it. A clip picked for a slot is
 * copied into the folder of the project the fill reserves (P1-02's import, its sheet and failure copy); nothing is saved until Open in editor.
 */
class TemplateViewModel(
    private val templateId: String,
    observeTemplate: ObserveTemplateUseCase,
    private val refreshTemplate: RefreshTemplateUseCase,
    private val openPreview: OpenTemplatePreviewUseCase,
    importMedia: ImportMediaUseCase,
    private val fills: TemplateFills,
    private val prepareAssets: PrepareTemplateAssetsUseCase,
    private val readThumbnail: ReadSlotThumbnailUseCase,
    private val openInEditor: OpenTemplateInEditorUseCase,
    private val report: ReportTemplateUseCase,
    private val hide: HideCommunityItemUseCase,
) : MemixViewModel<TemplateUiState, TemplateIntent>(TemplateUiState()) {
    private val mutablePreview = MutableStateFlow<TemplatePreviewPlayer?>(null)

    /** The preview player once the screen asked for it and the template has a preview file; closed with this ViewModel. */
    val preview: StateFlow<TemplatePreviewPlayer?> = mutablePreview.asStateFlow()

    private val mutableEvents = Channel<TemplateEvent>(Channel.BUFFERED)
    val events: Flow<TemplateEvent> = mutableEvents.receiveAsFlow()

    private val pick = ProjectPickImport(importMedia, viewModelScope, fills.of(templateId).projectId, SlotLanding())

    private var saved: Template? = null
    private var refreshFailure: AppError? = null
    private var startPlayingWanted: Boolean? = null
    private var previewStopped = false
    private var resumeAtMs = 0L

    private var assets: TemplateAssetsState = TemplateAssetsState.Getting(fraction = null)
    private var assetsJob: Job? = null
    private var assetsFor: Template? = null
    private val thumbnails = HashMap<String, SlotThumbnail>()
    private val thumbnailsLoading = HashSet<String>()
    private val failedPicks = HashSet<String>()
    private var opening = false

    // True from the moment a picked item starts copying until the pick ends.
    private var pickUnderWay = false
    private var toastJob: Job? = null

    init {
        addCloseable(AutoCloseable { mutablePreview.value?.close() })
        updateState { it.copy(importUi = ProjectImportUi(pick.state)) }
        viewModelScope.launch {
            observeTemplate(templateId).collect {
                saved = it
                render()
                openPreviewIfWanted()
                prepareAssetsFor(it)
            }
        }
        viewModelScope.launch { report.observeReported(templateId).collect { reported -> updateState { it.copy(reported = reported) } } }
        viewModelScope.launch { hide.observeHidden().collect { ids -> updateState { it.copy(hidden = templateId in ids) } } }
        refresh(force = false)
    }

    override fun onIntent(intent: TemplateIntent) {
        when (intent) {
            is TemplateIntent.StartPreview -> {
                startPlayingWanted = intent.startPlaying
                openPreviewIfWanted()
            }
            TemplateIntent.TogglePreview -> mutablePreview.value?.togglePlayback()
            TemplateIntent.ToggleSound -> mutablePreview.value?.toggleMuted()
            TemplateIntent.StopPreview -> stopPreview()
            TemplateIntent.ResumePreview -> resumePreview()
            TemplateIntent.Retry -> refresh(force = true)
            is TemplateIntent.PickSlot -> requestPick(intent.slotId)
            is TemplateIntent.MediaPicked -> onMediaPicked(intent.slotId, intent.items)
            TemplateIntent.PickerOpened -> updateState { it.copy(pickRequest = null) }
            TemplateIntent.PickerUnavailable -> onPickerUnavailable()
            is TemplateIntent.Import -> pick.onIntent(intent.intent)
            TemplateIntent.PickAgain -> pickAgain()
            is TemplateIntent.CaptionChanged -> fills.setCaption(templateId, intent.slotId, intent.text)
            TemplateIntent.ToggleHidden -> viewModelScope.launch { hide(templateId, !state.value.hidden) }
            TemplateIntent.OpenReport -> updateState { it.copy(reportOpen = true) }
            TemplateIntent.CloseReport -> updateState { it.copy(reportOpen = false) }
            is TemplateIntent.Report -> sendReport(intent.reason)
            TemplateIntent.OpenInEditor -> openTemplate()
        }
    }

    // ---- The template and its preview ----

    private fun refresh(force: Boolean) {
        viewModelScope.launch {
            refreshFailure = (refreshTemplate(templateId, force) as? Outcome.Failure)?.error
            render()
        }
    }

    private fun openPreviewIfWanted() {
        val startPlaying = startPlayingWanted ?: return
        val url = saved?.previewUrl ?: return
        if (mutablePreview.value != null || previewStopped) return
        mutablePreview.value = openPreview(url, startPlaying)
    }

    private fun stopPreview() {
        val player = mutablePreview.value ?: return
        resumeAtMs = player.positionMs()
        player.close()
        mutablePreview.value = null
        previewStopped = true
    }

    private fun resumePreview() {
        if (!previewStopped) return
        previewStopped = false
        val url = saved?.previewUrl ?: return
        mutablePreview.value = openPreview(url, startPlaying = false, startPositionMs = resumeAtMs)
    }

    // ---- The files the project is built from ----

    // Starts when the template is first known (and again when its files' list changes after a refresh): ready at once offline when they are on the phone.
    private fun prepareAssetsFor(template: Template?) {
        template ?: return
        val sameFiles = assetsFor?.assetPaths == template.assetPaths && assetsFor?.assetUrls == template.assetUrls
        // A row re-emitted with the same files must not restart a running or finished download; only a failure that was not for lack of network tries again.
        val failedOnline = (assets as? TemplateAssetsState.Failed)?.offline == false
        if (sameFiles && assetsFor != null && !failedOnline) return
        startAssets(template)
    }

    private fun startAssets(template: Template) {
        assetsFor = template
        assetsJob?.cancel()
        assets = TemplateAssetsState.Getting(fraction = null)
        assetsJob = viewModelScope.launch {
            prepareAssets(template).collect {
                assets = it
                render()
            }
        }
    }

    // ---- Picking a clip for a slot ----

    private fun requestPick(slotId: String) {
        val slot = saved?.spec?.mediaSlots?.firstOrNull { it.id == slotId } ?: return
        if (state.value.pickRequest != null || pick.state.value != ImportUiState.Idle || opening) return
        updateState { it.copy(pickRequest = TemplatePickRequest(slot.id, slot.accepts)) }
    }

    private fun onMediaPicked(slotId: String, items: List<MediaOrigin>) {
        updateState { it.copy(pickRequest = null) }
        // One item per slot: the file chooser stand-in ignores the picker's limit.
        if (items.isEmpty()) return pick.nothingPicked(slotId)
        pickUnderWay = true
        pick.start(slotId, items.take(1))
    }

    private fun onPickerUnavailable() {
        val request = state.value.pickRequest ?: return
        updateState { it.copy(pickRequest = null) }
        pick.pickerUnavailable(request.slotId)
    }

    // The sheet slides away first, then the same picker opens (spec P1-02 → States, "Pick again").
    private fun pickAgain() {
        val slotId = pick.pickAgain() ?: return
        val accepts = saved?.spec?.mediaSlots?.firstOrNull { it.id == slotId }?.accepts ?: return
        viewModelScope.launch {
            delay(SHEET_SLIDE)
            updateState { it.copy(pickRequest = TemplatePickRequest(slotId, accepts)) }
        }
    }

    private fun loadThumbnail(slotId: String, media: MediaRef) {
        val key = media.cachedCopyPath ?: return
        if (thumbnails[slotId]?.key == key || !thumbnailsLoading.add(key)) return
        viewModelScope.launch {
            val bytes = readThumbnail(media, THUMBNAIL_SIZE_PX)
            thumbnailsLoading -= key
            if (bytes == null) return@launch
            thumbnails[slotId] = SlotThumbnail(key, bytes)
            render()
        }
    }

    private inner class SlotLanding : ProjectPickImport.Landing<String> {
        private var landedSlot: String? = null

        override suspend fun land(request: String, added: List<MediaRef>): LandingResult {
            val slot = saved?.spec?.mediaSlots?.firstOrNull { it.id == request }
            val media = added.firstOrNull()
            // A phone's file chooser can return a kind the slot does not take: nothing changes and the copy is deleted.
            if (slot == null || media == null || !slot.accepts.takes(media.kind)) return LandingResult.Declined
            fills.setMedia(templateId, request, media)
            thumbnails.remove(request)
            failedPicks -= request
            landedSlot = request
            loadThumbnail(request, media)
            render()
            return LandingResult.Landed
        }

        override fun showLanding(request: String, afterSheet: Boolean) = Unit

        override fun onPickEnded(request: String) {
            // Ended with a pick under way and nothing landed: the file did not work. A cancelled picker never reached the copy.
            if (landedSlot != request && pickUnderWay) failedPicks += request
            landedSlot = null
            pickUnderWay = false
            render()
        }
    }

    // ---- Open in editor ----

    private fun openTemplate() {
        val template = saved ?: return
        if (opening) return
        val fill = fills.of(templateId)
        val firstEmpty = template.spec.mediaSlots.firstOrNull { fill.media[it.id] == null }
        if (firstEmpty != null) {
            showToast(TemplateToast.FILL_MISSING)
            mutableEvents.trySend(TemplateEvent.ScrollToSlot(firstEmpty.id))
            return
        }
        when (val files = assets) {
            is TemplateAssetsState.Getting -> return
            is TemplateAssetsState.Failed -> {
                if (files.offline) return showToast(TemplateToast.OFFLINE_ASSETS)
                return startAssets(template)
            }
            TemplateAssetsState.Ready -> Unit
        }
        opening = true
        render()
        viewModelScope.launch {
            when (val opened = openInEditor(template, fill)) {
                is Outcome.Success -> {
                    mutableEvents.send(TemplateEvent.OpenEditor(opened.value.projectId, opened.value.type))
                }
                is Outcome.Failure -> {
                    opening = false
                    render()
                    showToast(if (opened.error == AppError.StorageFull) TemplateToast.STORAGE_FULL else TemplateToast.OPEN_FAILED)
                }
            }
        }
    }

    private fun sendReport(reason: SoundReportReason) {
        if (!state.value.reportOpen) return
        updateState { it.copy(reportOpen = false) }
        viewModelScope.launch {
            when (val sent = report(templateId, reason)) {
                is Outcome.Success -> showToast(TemplateToast.REPORT_SENT)
                is Outcome.Failure -> showToast(if (sent.error == AppError.Offline) TemplateToast.REPORT_OFFLINE else TemplateToast.REPORT_FAILED)
            }
        }
    }

    private fun showToast(toast: TemplateToast) {
        updateState { it.copy(toast = toast) }
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(TOAST_TIME)
            updateState { it.copy(toast = null) }
        }
    }

    // ---- State ----

    private fun render() {
        val template = saved
        val status = when {
            template != null -> TemplateStatus.READY
            refreshFailure == null -> TemplateStatus.LOADING
            refreshFailure == AppError.NotFound -> TemplateStatus.GONE
            refreshFailure == AppError.Offline -> TemplateStatus.OFFLINE
            else -> TemplateStatus.FAILED
        }
        updateState { it.copy(status = status, detail = template?.toDetail(), slots = template?.toSlots() ?: TemplateSlotsUi(), button = buttonUi(template)) }
        template?.let { fills.peek(templateId)?.media?.forEach { (slotId, media) -> loadThumbnail(slotId, media) } }
    }

    private fun buttonUi(template: Template?): OpenButtonUi {
        val fill = fills.peek(templateId)
        val slotsFilled = template?.spec?.mediaSlots?.all { fill?.media?.get(it.id) != null } == true
        val files = assets
        return when {
            opening -> OpenButtonUi(OpenButtonLook.OPENING)
            files is TemplateAssetsState.Getting && slotsFilled ->
                OpenButtonUi(OpenButtonLook.GETTING, percent = ((files.fraction ?: 0f) * PERCENT).roundToInt())
            files is TemplateAssetsState.Failed && !files.offline && slotsFilled -> OpenButtonUi(failedLine = true)
            else -> OpenButtonUi()
        }
    }

    private fun Template.toSlots(): TemplateSlotsUi {
        val fill = fills.peek(templateId) ?: TemplateFill(projectId = "")
        val media = spec.mediaSlots.map { slot ->
            val picked = fill.media[slot.id]
            MediaSlotUi(
                id = slot.id,
                label = LocalizedText(slot.label),
                accepts = slot.accepts,
                lengthMs = slot.lengthMs,
                filled = picked != null,
                clipDurationUs = picked?.durationUs?.takeIf { picked.kind == MediaKind.VIDEO },
                thumbnail = thumbnails[slot.id]?.takeIf { it.key == picked?.cachedCopyPath },
                note = picked?.let { slotNoteOf(slot, it) },
                noteLengthMs = slot.lengthMs,
                pickFailed = slot.id in failedPicks && picked == null,
            )
        }
        val captions = spec.captionSlots.map { slot ->
            CaptionSlotUi(
                id = slot.id,
                label = LocalizedText(slot.label),
                sample = LocalizedText(slot.sample),
                initialText = fill.captions[slot.id].orEmpty(),
                maxLength = slot.maxLength.coerceAtMost(TemplateCatalog.CAPTION_MAX_CHARACTERS),
                allCaps = TemplateCatalog.asksForCapitals(slot.styleId),
            )
        }
        return TemplateSlotsUi(
            media = media.toImmutableList(),
            captions = captions.toImmutableList(),
            photoOnly = spec.mediaSlots.isNotEmpty() && spec.mediaSlots.all { it.accepts == SlotMedia.PHOTO },
        )
    }

    private fun SlotMedia.takes(kind: MediaKind): Boolean = when (this) {
        SlotMedia.VIDEO -> kind == MediaKind.VIDEO
        SlotMedia.PHOTO -> kind == MediaKind.IMAGE
        SlotMedia.ANY -> kind != MediaKind.AUDIO
    }

    private fun Template.toDetail() = TemplateDetailUi(
        id = id,
        name = title,
        kind = kind,
        durationMs = spec.durationMs,
        clipCount = spec.mediaSlots.size,
        photoSlotsOnly = spec.mediaSlots.isNotEmpty() && spec.mediaSlots.all { it.accepts == SlotMedia.PHOTO },
        captionCount = spec.captionSlots.size,
        credit = credit,
        posterUrl = posterUrl,
        previewUrl = previewUrl,
        hasPreview = previewPath.isNotEmpty(),
        community = fromCommunity,
    )

    private companion object {
        val SHEET_SLIDE = MemixMotion.durationSheet.milliseconds
    }
}
