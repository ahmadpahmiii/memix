package app.memix.core.data.template

import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateKind

/** The template catalog's server side, as the repository needs it. [SupabaseTemplateCatalogRemote] is the real one. */
internal interface TemplateCatalogRemote {
    /** False in a build with no Supabase settings; every call then throws `CatalogUnreachableException`. */
    val isConfigured: Boolean

    suspend fun categories(): List<TemplateCategory>

    /**
     * Active templates of [kinds] whose regions include any of [regionTags] (`global` or a country code), optionally in
     * one category, newest first. Rows the app can't read are left out, so a page may hold fewer than [limit] rows
     * without being the last: the caller decides "last" from the number of rows the server sent, which is [RemotePage.rawCount].
     */
    suspend fun templates(kinds: List<TemplateKind>, regionTags: List<String>, categoryId: String?, offset: Int, limit: Int): RemotePage

    /** The trending ranks of templates for [month] (`2026-12-01`) in any of [regionTags]. */
    suspend fun trendingRanks(month: String, regionTags: List<String>): List<TemplateRank>

    /** The active templates among [ids] (of [kinds] when given), in any order; ones that were switched off are missing. */
    suspend fun templatesByIds(ids: List<String>, kinds: List<TemplateKind>?): List<Template>

    /** At most [limit] active templates for [regionTag] and global whose names or tags are like [query], best first. */
    suspend fun search(query: String, regionTag: String, limit: Int): List<Template>
}

internal class RemotePage(val templates: List<Template>, val rawCount: Int)

internal class TemplateRank(val regionTag: String, val rank: Int, val templateId: String)
