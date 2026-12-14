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
internal class SupabaseCreditsRemote(private val source: SupabaseClientSource, logger: Logger) : CreditsRemote {
    private val gate = CatalogGate(source, logger, TAG)
    private val client get() = source.client

    override suspend fun page(section: CreditSection, offset: Int): CreditsPage = gate.reachable {
        val rows = client.from(section.table)
            .select(Columns.list("id", "title", "credit", "source_url", "license_type")) {
                filter {
                    eq("is_active", true)
                    // `<> ''` is also false for a null credit, so rows with no credit never come back.
                    neq("credit", "")
                }
                order("id", Order.ASCENDING)
                range(offset.toLong() until (offset + CREDITS_PAGE_SIZE).toLong())
            }
            .decodeList<CreditRow>()
        CreditsPage(rows.mapNotNull { it.toEntry() }, rawCount = rows.size)
    }
}

private val CreditSection.table: String
    get() = when (this) {
        CreditSection.SOUNDS -> "sounds"
        CreditSection.TEMPLATES -> "templates"
        CreditSection.STICKER_PACKS -> "sticker_packs"
    }
