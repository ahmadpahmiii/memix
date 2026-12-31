package app.memix.core.data.template

import app.memix.core.data.catalog.CatalogGate
import app.memix.core.data.supabase.SupabaseClientSource
import app.memix.core.domain.Logger
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.catalog.isCollection
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSpec
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val TAG = "TemplateCatalog"

// Only what the screens show and the project build needs: no tags, regions, license_proof or added_by.
private const val TEMPLATE_COLUMNS =
    "id,kind,title,category_id,poster_path,preview_path,asset_paths,preset,license_type,source_url,credit"

/**
 * The template catalog on Supabase, read with the publishable key (TECHNICAL_DESIGN → Backend, app-call table). Nothing here
 * writes. The query asks only for preset versions this app can read, so a newer template is never downloaded.
 */
internal class SupabaseTemplateCatalogRemote(
    private val source: SupabaseClientSource,
    private val logger: Logger,
) : TemplateCatalogRemote {
    private val gate = CatalogGate(source, logger, TAG)
    private val client get() = source.client
    private val readableVersions = (1..TemplateSpec.SUPPORTED_VERSION).toList()

    override val isConfigured: Boolean get() = gate.isConfigured

    override suspend fun categories(): List<TemplateCategory> = gate.reachable {
        client.from("categories")
            .select(Columns.list("id", "name", "sort")) {
                filter {
                    eq("kind", "template")
                    eq("is_active", true)
                }
                order("sort", Order.ASCENDING)
            }
            .decodeList<CategoryRow>()
            .map { TemplateCategory(id = it.id, name = LocalizedText(it.name), sort = it.sort) }
    }

    override suspend fun templates(
        kinds: List<TemplateKind>,
        regionTags: List<String>,
        categoryId: String?,
        offset: Int,
        limit: Int,
    ): RemotePage = gate.reachable {
        val rows = client.from("templates")
            .select(Columns.raw(TEMPLATE_COLUMNS)) {
                filter {
                    eq("is_active", true)
                    isIn("kind", kinds.map { it.wireName })
                    overlaps("regions", regionTags)
                    isIn("preset->>version", readableVersions)
                    if (categoryId != null) if (isCollection(categoryId)) contains("tags", listOf(categoryId)) else eq("category_id", categoryId)
                }
                order("created_at", Order.DESCENDING)
                // A tiebreaker: rows made in one batch share created_at, and page boundaries must not move between requests.
                order("id", Order.ASCENDING)
                range(offset.toLong() until (offset + limit).toLong())
            }
            .decodeList<JsonObject>()
        RemotePage(decodeTemplateRows(rows, ::logSkipped), rawCount = rows.size)
    }

    override suspend fun trendingRanks(month: String, regionTags: List<String>): List<TemplateRank> = gate.reachable {
        client.from("trending")
            .select(Columns.list("region", "rank", "item_id")) {
                filter {
                    eq("month", month)
                    eq("kind", "template")
                    isIn("region", regionTags)
                }
                order("rank", Order.ASCENDING)
            }
            .decodeList<TrendingRow>()
            .map { TemplateRank(regionTag = it.region, rank = it.rank, templateId = it.itemId) }
    }

    override suspend fun templatesByIds(ids: List<String>, kinds: List<TemplateKind>?): List<Template> = gate.reachable {
        if (ids.isEmpty()) return@reachable emptyList()
        val rows = client.from("templates")
            .select(Columns.raw(TEMPLATE_COLUMNS)) {
                filter {
                    eq("is_active", true)
                    isIn("id", ids)
                    isIn("preset->>version", readableVersions)
                    if (kinds != null) isIn("kind", kinds.map { it.wireName })
                }
            }
            .decodeList<JsonObject>()
        decodeTemplateRows(rows, ::logSkipped)
    }

    override suspend fun search(query: String, regionTag: String, limit: Int): List<Template> = gate.reachable {
        val parameters = buildJsonObject {
            put("q", query)
            put("region", regionTag)
            put("lim", limit)
        }
        decodeTemplateRows(client.postgrest.rpc("search_templates", parameters).decodeList<JsonObject>(), ::logSkipped)
    }

    private fun logSkipped(id: String) = logger.debug(TAG, "Template $id is not readable by this app version; not listed")
}

@Serializable
private class CategoryRow(val id: String, val name: Map<String, String>, val sort: Int)

@Serializable
private class TrendingRow(val region: String, val rank: Int, @SerialName("item_id") val itemId: String)
