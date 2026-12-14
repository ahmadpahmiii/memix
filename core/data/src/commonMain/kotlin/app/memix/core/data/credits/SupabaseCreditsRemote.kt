package app.memix.core.data.credits

import app.memix.core.data.catalog.CatalogGate
import app.memix.core.data.supabase.SupabaseClientSource
import app.memix.core.domain.Logger
import app.memix.core.model.credits.CreditSection
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order

private const val TAG = "CreditsCatalog"

/**
 * Reads only the five columns the screen shows from the existing catalog tables, with the publishable key; the "anyone can read
 * active rows" policies already allow it, so no migration is needed. Nothing here writes.
 */
internal class SupabaseCreditsRemote(private val source: SupabaseClientSource, private val logger: Logger) : CreditsRemote {
    private val gate = CatalogGate(source, logger, TAG)
    private val client get() = source.client

    override suspend fun page(section: CreditSection, afterId: String?): CreditsPage = gate.reachable {
        val rows = client.from(section.table)
            .select(Columns.list("id", "title", "credit", "source_url", "license_type")) {
                filter {
                    eq("is_active", true)
                    // `<> ''` is also false for a null credit, so rows with no credit never come back.
                    neq("credit", "")
                    if (afterId != null) gt("id", afterId)
                }
                order("id", Order.ASCENDING)
                limit(CREDITS_PAGE_SIZE.toLong())
            }
            .decodeList<CreditRow>()
        rows.filter { it.isCcByWithBlankCredit() }.forEach { logger.error(TAG, "CC-BY row ${it.id} has a blank credit, so it is not listed") }
        CreditsPage(rows.mapNotNull { it.toEntry() }, rawCount = rows.size, lastRawId = rows.lastOrNull()?.id)
    }
}

private val CreditSection.table: String
    get() = when (this) {
        CreditSection.SOUNDS -> "sounds"
        CreditSection.TEMPLATES -> "templates"
        CreditSection.STICKER_PACKS -> "sticker_packs"
    }
