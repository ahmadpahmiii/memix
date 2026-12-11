package app.memix.feature.templates

import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.template.ObserveTemplateUseCase
import app.memix.core.domain.template.OpenTemplatePreviewUseCase
import app.memix.core.domain.template.RefreshTemplateUseCase
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.model.template.SlotMedia
import app.memix.core.model.template.Template
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The Template screen (spec P4-05 → The Template screen). It reads the saved row at once and refreshes it behind (24 h rule), so it opens
 * offline for a template the phone has seen. A template taken down after it was saved keeps working from the copy.
 */
class TemplateViewModel(
    private val templateId: String,
    observeTemplate: ObserveTemplateUseCase,
    private val refreshTemplate: RefreshTemplateUseCase,
    private val openPreview: OpenTemplatePreviewUseCase,
) : MemixViewModel<TemplateUiState, TemplateIntent>(TemplateUiState()) {
    private val mutablePreview = MutableStateFlow<TemplatePreviewPlayer?>(null)

    /** The preview player once the screen asked for it and the template has a preview file; closed with this ViewModel. */
    val preview: StateFlow<TemplatePreviewPlayer?> = mutablePreview.asStateFlow()

    private var saved: Template? = null
    private var refreshFailure: AppError? = null
    private var startPlayingWanted: Boolean? = null
    private var previewStopped = false
    private var resumeAtMs = 0L

    init {
        addCloseable(AutoCloseable { mutablePreview.value?.close() })
        viewModelScope.launch {
            observeTemplate(templateId).collect {
                saved = it
                render()
                openPreviewIfWanted()
            }
        }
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
        }
    }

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

    private fun render() {
        val template = saved
        val status = when {
            template != null -> TemplateStatus.READY
            refreshFailure == null -> TemplateStatus.LOADING
            refreshFailure == AppError.NotFound -> TemplateStatus.GONE
            refreshFailure == AppError.Offline -> TemplateStatus.OFFLINE
            else -> TemplateStatus.FAILED
        }
        updateState { TemplateUiState(status, template?.toDetail()) }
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
    )
}
