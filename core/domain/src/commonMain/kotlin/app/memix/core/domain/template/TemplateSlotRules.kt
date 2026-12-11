package app.memix.core.domain.template

import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.template.MediaSlotSpec

private const val MICROS_PER_MILLI = 1_000L

/** What a picked clip does to its slot's length, shown as a quiet note under the row (spec P4-05 → The slot area). */
enum class SlotNote {
    /** The clip is shorter than the slot: it holds its last frame. */
    SHORTER,

    /** The clip is longer than the slot: only its first part is used. */
    LONGER,
}

/** The note for [media] in [slot], or null: a photo is cut to any length, and a slot with no length takes the clip as it is. */
fun slotNoteOf(slot: MediaSlotSpec, media: MediaRef): SlotNote? {
    val slotUs = slot.lengthMs?.times(MICROS_PER_MILLI) ?: return null
    val clipUs = media.durationUs?.takeIf { media.kind == MediaKind.VIDEO } ?: return null
    return when {
        clipUs < slotUs -> SlotNote.SHORTER
        clipUs > slotUs -> SlotNote.LONGER
        else -> null
    }
}
