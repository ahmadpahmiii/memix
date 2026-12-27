package app.memix.core.model.template

import app.memix.core.model.catalog.LocalizedText

/** The two sides of the Templates tab. */
enum class TemplateSide { VIDEO, PHOTO }

/** A template's kind, as the catalog's `kind` column spells it. */
enum class TemplateKind(val wireName: String, val side: TemplateSide) {
    VIDEO_OVERLAY("video_overlay", TemplateSide.VIDEO),
    VIDEO_CUTOUT("video_cutout", TemplateSide.VIDEO),
    VIDEO_PRESET("video_preset", TemplateSide.VIDEO),
    PHOTO_FORMAT("photo_format", TemplateSide.PHOTO),
    PHOTO_TEMPLATE("photo_template", TemplateSide.PHOTO),
    ;

    companion object {
        /** The kind for a catalog value, or null for one this app does not know (the row is then not listed). */
        fun fromWire(value: String): TemplateKind? = entries.firstOrNull { it.wireName == value }

        fun of(side: TemplateSide): List<TemplateKind> = entries.filter { it.side == side }
    }
}

/**
 * A template category chip. The catalog names it in every app language. A category belongs to a side by its id
 * (`template_video_*` or `template_photo_*`); any other id shows on both.
 */
data class TemplateCategory(val id: String, val name: LocalizedText, val sort: Int) {
    fun isFor(side: TemplateSide): Boolean = when {
        id.startsWith(VIDEO_ID_PREFIX) -> side == TemplateSide.VIDEO
        id.startsWith(PHOTO_ID_PREFIX) -> side == TemplateSide.PHOTO
        else -> true
    }

    private companion object {
        const val VIDEO_ID_PREFIX = "template_video"
        const val PHOTO_ID_PREFIX = "template_photo"
    }
}

/**
 * A catalog template as the Templates tab and the Template screen show it (spec P4-05).
 * The `*Path` values are catalog storage keys; the `*Url` values are the same files under `media_base_url`
 * (null while no base URL is configured, so the screen shows its offline look instead of a broken address).
 */
data class Template(
    /** Permanent catalog id. */
    val id: String,
    val kind: TemplateKind,
    val title: LocalizedText,
    val categoryId: String,
    /** The still shown in the grid (WebP, at most 60 KB); null: a plain rectangle with the name. */
    val posterPath: String?,
    /** The muted preview video (mp4, 3 to 6 s, at most 2 MB). */
    val previewPath: String,
    /** The files the template needs to build a project (its video, a character, sounds, a picture). */
    val assetPaths: List<String>,
    val spec: TemplateSpec,
    /** `CC0`, `CC-BY`, `royalty-free`, `own` or `licensed`. */
    val licenseType: String,
    val sourceUrl: String,
    /** The attribution the license asks for; null when it asks for none. */
    val credit: String?,
    val posterUrl: String? = null,
    val previewUrl: String? = null,
    /** The addresses of [assetPaths], in the same order; null where no base URL is configured. */
    val assetUrls: List<String?> = emptyList(),
    /** Words people look for it by, famous meme names included; never shown (L-28). */
    val searchWords: String = "",
    /** Part of the app itself (L-25): it opens in the editor at once, and its card is drawn from [TemplateSpec.scene]. */
    val isReady: Boolean = false,
) {
    val side: TemplateSide get() = kind.side

    /** What the credit line shows: the attribution, else the license type. Never translated. */
    val creditLine: String get() = credit ?: licenseType

    /** Shared by someone who uses Memix (L-27); its source is the id it had in the owner's inbox. */
    val fromCommunity: Boolean get() = sourceUrl.startsWith("community:")
}

/** One list on the Templates tab. [categoryId] is the selected chip, or null for "All". */
sealed interface TemplateFeed {
    val side: TemplateSide
    val categoryId: String?

    /** This month's trending for [regionCode] (null: no region known), then global, without repeats; in rank order. */
    data class Trending(override val side: TemplateSide, val regionCode: String?, override val categoryId: String? = null) : TemplateFeed

    /** Every template for [regionCode] and global, newest first (the "All" chip, or one category). */
    data class Latest(override val side: TemplateSide, val regionCode: String?, override val categoryId: String? = null) : TemplateFeed
}

/**
 * What a feed holds right now, as saved on the phone. [loadedPages] is 0 until the first page has ever arrived, which is
 * how the screen tells "nothing cached yet" from "loaded and empty".
 */
data class TemplateFeedContent(
    val templates: List<Template>,
    val loadedPages: Int,
    val endReached: Boolean,
) {
    companion object {
        val NotLoaded = TemplateFeedContent(templates = emptyList(), loadedPages = 0, endReached = false)
    }
}
