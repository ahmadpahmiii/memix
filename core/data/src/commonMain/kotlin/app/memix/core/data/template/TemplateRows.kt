package app.memix.core.data.template

import app.memix.core.domain.media.mediaUrl
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSpec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Reads the catalog's `preset` JSON. Tolerant on purpose: unknown fields are skipped, an unknown or null value of a field
 * that has a default (a slot's `accepts`) falls back to the default. A time must be a whole number (3000, not 3000.0): the
 * migration's check refuses anything else, and a row that still carries one is not listed.
 */
internal val templateJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

private val textMapSerializer = MapSerializer(String.serializer(), String.serializer())
private val pathsSerializer = ListSerializer(String.serializer())

/** One `templates` row as the app asks for it (TEMPLATE_COLUMNS in the remote). Other columns are never requested. */
@Serializable
internal class TemplateRow(
    val id: String,
    val kind: String,
    val title: Map<String, String>,
    @SerialName("category_id") val categoryId: String,
    @SerialName("poster_path") val posterPath: String? = null,
    /** Null on a community template (L-27), which has no preview video; kept as an empty path. */
    @SerialName("preview_path") val previewPath: String? = null,
    @SerialName("asset_paths") val assetPaths: List<String> = emptyList(),
    val preset: JsonElement,
    @SerialName("license_type") val licenseType: String,
    @SerialName("source_url") val sourceUrl: String,
    val credit: String? = null,
)

/**
 * The spec in [preset], or null when it can't be read or its version is newer than this app knows (the row is then not
 * listed, spec P4-05 → Versioning). A preset that is not an object, or lacks `version`, is null too.
 */
internal fun parseTemplateSpec(preset: JsonElement): TemplateSpec? {
    val spec = runCatching { templateJson.decodeFromJsonElement(TemplateSpec.serializer(), preset) }.getOrNull() ?: return null
    return if (spec.version in 1..TemplateSpec.SUPPORTED_VERSION) spec else null
}

internal fun parseTemplateSpec(presetJson: String): TemplateSpec? =
    runCatching { templateJson.parseToJsonElement(presetJson) }.getOrNull()?.let(::parseTemplateSpec)

/** The template for a catalog row, or null when its kind or preset is unknown to this app. Never throws. */
internal fun TemplateRow.toTemplateOrNull(): Template? {
    val templateKind = TemplateKind.fromWire(kind) ?: return null
    val spec = parseTemplateSpec(preset) ?: return null
    return Template(
        id = id,
        kind = templateKind,
        title = LocalizedText(title),
        categoryId = categoryId,
        posterPath = posterPath,
        previewPath = previewPath.orEmpty(),
        assetPaths = assetPaths,
        spec = spec,
        licenseType = licenseType,
        sourceUrl = sourceUrl,
        credit = credit,
    )
}

/**
 * Reads a PostgREST answer row by row, so one damaged row (a missing column, a preset of a newer version) is left out
 * and the rest of the list still shows.
 */
internal fun decodeTemplateRows(rows: List<JsonObject>, onSkipped: (String) -> Unit = {}): List<Template> =
    rows.mapNotNull { row ->
        val template = runCatching { templateJson.decodeFromJsonElement(TemplateRow.serializer(), row) }.getOrNull()?.toTemplateOrNull()
        if (template == null) onSkipped(row["id"]?.toString() ?: "unknown id")
        template
    }

/** The same template with its files' addresses built from [mediaBaseUrl] (null addresses while the base is empty). */
internal fun Template.withMediaUrls(mediaBaseUrl: String): Template = copy(
    posterUrl = posterPath?.let { mediaUrl(mediaBaseUrl, it) },
    previewUrl = mediaUrl(mediaBaseUrl, previewPath),
    assetUrls = assetPaths.map { mediaUrl(mediaBaseUrl, it) },
)

/** A fixture's files are on the phone: its poster and preview play from there, whatever `media_base_url` says (debug builds). */
internal fun Template.withFixtureAddresses(fixtures: TemplateFixtures?): Template {
    fixtures ?: return this
    val poster = posterPath?.let(fixtures::addressOf)
    val preview = fixtures.addressOf(previewPath)
    return copy(posterUrl = poster ?: posterUrl, previewUrl = preview ?: previewUrl)
}

internal fun textMapToJson(text: Map<String, String>): String = templateJson.encodeToString(textMapSerializer, text)

internal fun pathsToJson(paths: List<String>): String = templateJson.encodeToString(pathsSerializer, paths)

/**
 * The mapper for SQLDelight's generated template queries (same column order as the SELECTs in Templates.sq). A damaged
 * cached row reads as null and is left out of the list.
 */
internal fun toTemplateOrNull(
    id: String,
    kind: String,
    titleJson: String,
    categoryId: String,
    posterPath: String?,
    previewPath: String,
    assetPathsJson: String,
    specJson: String,
    licenseType: String,
    sourceUrl: String,
    credit: String?,
    mediaBaseUrl: String,
): Template? {
    val templateKind = TemplateKind.fromWire(kind) ?: return null
    val spec = parseTemplateSpec(specJson) ?: return null
    val title = runCatching { templateJson.decodeFromString(textMapSerializer, titleJson) }.getOrDefault(emptyMap())
    val paths = runCatching { templateJson.decodeFromString(pathsSerializer, assetPathsJson) }.getOrDefault(emptyList())
    return Template(
        id = id,
        kind = templateKind,
        title = LocalizedText(title),
        categoryId = categoryId,
        posterPath = posterPath,
        previewPath = previewPath,
        assetPaths = paths,
        spec = spec,
        licenseType = licenseType,
        sourceUrl = sourceUrl,
        credit = credit,
    ).withMediaUrls(mediaBaseUrl)
}
