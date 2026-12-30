package app.memix.feature.templates

import androidx.compose.runtime.Immutable
import app.memix.core.domain.template.SlotNote
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.ProjectType
import app.memix.core.model.template.SlotMedia
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSide
import app.memix.feature.mediaimport.ImportIntent
import app.memix.feature.mediaimport.ProjectImportUi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class TemplateStatus {
    /** Nothing saved for this id yet and the network has not answered. */
    LOADING,
    READY,

    /** The catalog no longer lists it and the phone never saved it. */
    GONE,
    OFFLINE,
    FAILED,
}

/** What the Template screen shows about one template. */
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
    /** False for a template with no preview video: the poster is all there is (L-27). */
    val hasPreview: Boolean,
    /** Shared by someone who uses Memix (L-27). */
    val community: Boolean,
) {
    val side: TemplateSide get() = kind.side
}

/** The first frame of a clip in a slot, square, as encoded picture bytes. [key] says which file it is of, so a replaced clip never shows the old one. */
@Immutable
class SlotThumbnail(val key: String, val bytes: ByteArray)

/** One row of "Your clips". */
@Immutable
data class MediaSlotUi(
    val id: String,
    val label: LocalizedText,
    val accepts: SlotMedia,
    val lengthMs: Long?,
    val filled: Boolean,
    /** The picked clip is a video, with its length for the badge on the thumbnail; null for a photo. */
    val clipDurationUs: Long?,
    val thumbnail: SlotThumbnail?,
    val note: SlotNote?,
    /** How long a longer clip is cut to, for the "Only the first 3 s are used" note. */
    val noteLengthMs: Long?,
    /** The last pick for this slot did not work: the row stays as it was and says so. */
    val pickFailed: Boolean,
)

/** One text field of "Your text". The field keeps its own text while it is on screen; [initialText] is what a returning visit restores. */
@Immutable
data class CaptionSlotUi(
    val id: String,
    val label: LocalizedText,
    val sample: LocalizedText,
    val initialText: String,
    val maxLength: Int,
    /** The keyboard asks for capitals: the slot's font is Classic. */
    val allCaps: Boolean,
)

@Immutable
data class TemplateSlotsUi(
    val media: ImmutableList<MediaSlotUi> = persistentListOf(),
    val captions: ImmutableList<CaptionSlotUi> = persistentListOf(),
    /** The only media slot takes a photo: the heading says "Your photo". */
    val photoOnly: Boolean = false,
)

/** The pinned blue button's look. */
enum class OpenButtonLook {
    /** Blue, takes taps. Also while the files are offline and missing: the tap explains. */
    READY,

    /** "Getting the template… 40%": busy, inert. */
    GETTING,

    /** The project is being made. */
    OPENING,
}

@Immutable
data class OpenButtonUi(
    val look: OpenButtonLook = OpenButtonLook.READY,
    val percent: Int = 0,
    /** The download failed (not for lack of network): the line above the button says so and a tap tries again. */
    val failedLine: Boolean = false,
)

/** The short messages the screen shows for a moment (spec P4-05 → States). */
enum class TemplateToast { FILL_MISSING, OFFLINE_ASSETS, OPEN_FAILED, STORAGE_FULL, REPORT_SENT, REPORT_OFFLINE, REPORT_FAILED }

/** Which system picker a slot asks for, and for which slot. */
data class TemplatePickRequest(val slotId: String, val accepts: SlotMedia)

@Immutable
data class TemplateUiState(
    val status: TemplateStatus = TemplateStatus.LOADING,
    val detail: TemplateDetailUi? = null,
    val slots: TemplateSlotsUi = TemplateSlotsUi(),
    val button: OpenButtonUi = OpenButtonUi(),
    val toast: TemplateToast? = null,
    /** The import sheet's source while a pick is copying; read only by the sheet. */
    val importUi: ProjectImportUi? = null,
    /** Set while the composition root should open the system picker. */
    val pickRequest: TemplatePickRequest? = null,
    /** This phone has reported the template. */
    val reported: Boolean = false,
    /** This phone leaves the template out of its lists (L-71). */
    val hidden: Boolean = false,
    val reportOpen: Boolean = false,
)

/** One-off things for the screen. */
sealed interface TemplateEvent {
    /** The project is saved: the matching editor opens on it and the Template screen leaves the back stack. */
    data class OpenEditor(val projectId: String, val type: ProjectType) : TemplateEvent

    /** Open in editor found an empty clip slot: bring its row into view. */
    data class ScrollToSlot(val slotId: String) : TemplateEvent
}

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

    /** A tap on a clip row: the system picker opens for it. */
    data class PickSlot(val slotId: String) : TemplateIntent

    /** The picker returned (an empty list: nothing picked). */
    data class MediaPicked(val slotId: String, val items: List<MediaOrigin>) : TemplateIntent

    /** The picker is open: the request is done. */
    data object PickerOpened : TemplateIntent

    /** The phone has no app that can pick media. */
    data object PickerUnavailable : TemplateIntent

    /** A button of the import sheet. */
    data class Import(val intent: ImportIntent) : TemplateIntent

    /** "Pick again" on the import sheet's failure. */
    data object PickAgain : TemplateIntent

    /** Words typed in a caption field. */
    data class CaptionChanged(val slotId: String, val text: String) : TemplateIntent

    /** "Hide this template", or its way back (L-71). */
    data object ToggleHidden : TemplateIntent
    data object OpenReport : TemplateIntent
    data object CloseReport : TemplateIntent
    data class Report(val reason: SoundReportReason) : TemplateIntent

    /** The pinned blue button. */
    data object OpenInEditor : TemplateIntent
}
