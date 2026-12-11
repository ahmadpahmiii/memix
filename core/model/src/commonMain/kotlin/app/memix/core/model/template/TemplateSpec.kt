package app.memix.core.model.template

import app.memix.core.model.catalog.LocalizedText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The versioned recipe in a catalog template's `preset` JSON (TECHNICAL_DESIGN → Backend → Template preset): the slots a user
 * fills and the timed things the template adds. Pure data; opening a template turns it into an ordinary `Project` (P4-05b).
 *
 * Reading is tolerant: fields the app does not know are ignored, and every optional field has a default that means "none",
 * so a catalog written for a newer app still lists on this one as long as [version] is [SUPPORTED_VERSION] or lower.
 * Times are milliseconds, like every duration the catalog stores; [durationUs] converts for the project model.
 * Text is a map from language code to text with English required (catalog rule), read through [labelIn]-style helpers.
 */
@Serializable
data class TemplateSpec(
    /** The shape of this JSON. A row whose version is above [SUPPORTED_VERSION] is not listed. */
    val version: Int,
    /** How long the finished meme plays, for the card's duration chip; null: not shown. */
    val durationMs: Long? = null,
    /** The places the user's clips or photos go, in order. */
    val mediaSlots: List<MediaSlotSpec> = emptyList(),
    /** The places the user's words go. A slot left empty adds no caption. */
    val captionSlots: List<CaptionSlotSpec> = emptyList(),
    /** Meme sounds placed at exact times. */
    val soundCues: List<SoundCueSpec> = emptyList(),
    /** Effects (for example `zoom_punch`) placed at exact times. */
    val effects: List<EffectCueSpec> = emptyList(),
    /** Green screen keying of the template's own video (`video_overlay`, `video_cutout`); null: none. */
    val keying: KeyingSpec? = null,
    /**
     * The photo editor's format a photo template starts in: `classic`, `caption_bar`, `demotivational`, `bubbles`, or the id of a panels
     * layout (`cols-2`, `grid-4`, ...), where every photo slot becomes a cell. Null: plain. Read only by the photo kinds.
     */
    val photoFormat: String? = null,
) {
    val durationUs: Long? get() = durationMs?.let { it * MICROS_PER_MILLI }

    companion object {
        /** The newest preset version this app can build a project from. */
        const val SUPPORTED_VERSION = 1

        private const val MICROS_PER_MILLI = 1_000L
    }
}

/** What a media slot takes. An unknown word in the catalog reads as [ANY]. */
@Serializable
enum class SlotMedia {
    @SerialName("video") VIDEO,
    @SerialName("photo") PHOTO,
    @SerialName("any") ANY,
}

@Serializable
data class MediaSlotSpec(
    val id: String,
    val label: Map<String, String> = emptyMap(),
    val accepts: SlotMedia = SlotMedia.ANY,
    /** The user's clip is cut at this length from its start; null: the clip's own length. */
    val lengthMs: Long? = null,
) {
    fun labelFor(languageCode: String): String = LocalizedText(label).inLanguage(languageCode)
}

@Serializable
data class CaptionSlotSpec(
    val id: String,
    val label: Map<String, String> = emptyMap(),
    /** The placeholder shown in the empty field; the field itself starts empty. */
    val sample: Map<String, String> = emptyMap(),
    val maxLength: Int = DEFAULT_MAX_LENGTH,
    /** Where the caption sits, as fractions of the frame (center). */
    val centerX: Float = 0.5f,
    val centerY: Float = 0.85f,
    val startMs: Long = 0,
    /** How long it shows; null: to the end of the meme. */
    val durationMs: Long? = null,
    /** The template's text style id (a caption style of the editor); null: the editor's default. */
    val styleId: String? = null,
) {
    fun labelFor(languageCode: String): String = LocalizedText(label).inLanguage(languageCode)

    fun sampleFor(languageCode: String): String = LocalizedText(sample).inLanguage(languageCode)

    companion object {
        const val DEFAULT_MAX_LENGTH = TemplateCatalog.CAPTION_MAX_CHARACTERS
    }
}

@Serializable
data class SoundCueSpec(
    /** A catalog sound's id (`MediaOrigin.CatalogItem`). */
    val soundId: String,
    val atMs: Long = 0,
    val volume: Float = 1f,
)

@Serializable
data class EffectCueSpec(
    /** An effect spec id of `:core:model`'s effect registry; an id the app lacks is skipped when the project is built. */
    val effectId: String,
    val atMs: Long = 0,
    val durationMs: Long? = null,
)

@Serializable
data class KeyingSpec(
    /** The color that becomes see-through, `#RRGGBB`. */
    val color: String = "#00FF00",
    val strength: Float = 0.5f,
    val softness: Float = 0.1f,
    /** Where the template's video sits over the user's media: center and width as fractions of the frame. Full frame by default. */
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val widthFraction: Float = 1f,
)
