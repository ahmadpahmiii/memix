package app.memix.feature.templates

import androidx.compose.runtime.Immutable
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSide

enum class TemplateStatus {
    /** Nothing saved for this id yet and the network has not answered. */
    LOADING,
    READY,

    /** The catalog no longer lists it and the phone never saved it. */
    GONE,
    OFFLINE,
    FAILED,
}

/** What the Template screen shows about one template (05b adds the slots). */
@Immutable
data class TemplateDetailUi(
    val id: String,
    val name: LocalizedText,
    val kind: TemplateKind,
    val durationMs: Long?,
    val clipCount: Int,
    /** Every media slot takes photos only, so the summary says photos, not clips. */
    val photoSlotsOnly: Boolean,
    val captionCount: Int,
    /** The attribution the license asks for; null when it asks for none (the screen then shows no credit line). */
    val credit: String?,
    val posterUrl: String?,
    val previewUrl: String?,
) {
    val side: TemplateSide get() = kind.side
}

@Immutable
data class TemplateUiState(
    val status: TemplateStatus = TemplateStatus.LOADING,
    val detail: TemplateDetailUi? = null,
)

sealed interface TemplateIntent {
    /** The screen is up: open the preview, paused when the system asks for no animations. */
    data class StartPreview(val startPlaying: Boolean) : TemplateIntent
    data object TogglePreview : TemplateIntent
    data object ToggleSound : TemplateIntent

    /** The screen is covered or the app left: the player is released (a hardware decoder is not held while nobody looks). */
    data object StopPreview : TemplateIntent

    /** The screen is visible again: the player comes back, paused, at the place it left. */
    data object ResumePreview : TemplateIntent
    data object Retry : TemplateIntent
}
