package app.memix.core.data.credits

import app.memix.core.data.catalog.CatalogUnreachableException
import app.memix.core.data.catalog.localizedTextOf
import app.memix.core.data.catalog.toJson
import app.memix.core.data.db.MemixDatabase
import app.memix.core.data.nowEpochUs
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.credits.CreditsRefresh
import app.memix.core.domain.credits.CreditsRepository
import app.memix.core.model.credits.CreditEntry
import app.memix.core.model.credits.CreditSection
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

private const val TAG = "CreditsCatalog"

/** The credits list on [remote], with the last complete list kept in Credits.sq. Only a complete read replaces the saved list. */
internal class SqlDelightCreditsRepository(
    database: Lazy<MemixDatabase>,
    private val remote: CreditsRemote,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : CreditsRepository {
    // Opening the database file is disk I/O, so it waits for the first call, which runs on ioDispatcher.
    private val db by lazy { database.value }

    override suspend fun saved(section: CreditSection): List<CreditEntry>? = withContext(ioDispatcher) {
        if (db.catalogQueries.selectStamp(section.stampName).executeAsOneOrNull() == null) return@withContext null
        db.creditsQueries.selectEntries(section.code) { id, titleJson, credit, sourceUrl, licenseType ->
            CreditEntry(id, localizedTextOf(titleJson), credit, sourceUrl, licenseType)
        }.executeAsList()
    }

    override fun refresh(section: CreditSection): Flow<CreditsRefresh> = flow {
        val read = ArrayList<CreditEntry>()
        var offset = 0
        while (true) {
            val page = try {
                remote.page(section, offset)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CatalogUnreachableException) {
                logger.debug(TAG, "${section.code}: catalog unreachable (${e.message})")
                emit(CreditsRefresh.Failed(AppError.Offline))
                return@flow
            } catch (e: Exception) {
                logger.error(TAG, "${section.code}: reading page at $offset failed", e)
                emit(CreditsRefresh.Failed(AppError.Unexpected(e)))
                return@flow
            }
            read += page.entries
            offset += page.rawCount
            val isComplete = page.rawCount < CREDITS_PAGE_SIZE
            if (isComplete) save(section, read)
            emit(CreditsRefresh.Loaded(read.toList(), isComplete))
            if (isComplete) return@flow
        }
    }.flowOn(ioDispatcher)

    private fun save(section: CreditSection, entries: List<CreditEntry>) {
        db.transaction {
            db.creditsQueries.deleteSection(section.code)
            entries.forEach {
                db.creditsQueries.insertEntry(section.code, it.id, it.title.toJson(), it.credit, it.sourceUrl, it.licenseType)
            }
            db.catalogQueries.insertStamp(section.stampName, clock.nowEpochUs())
        }
    }
}

private val CreditSection.code: String
    get() = when (this) {
        CreditSection.SOUNDS -> "sounds"
        CreditSection.TEMPLATES -> "templates"
        CreditSection.STICKER_PACKS -> "sticker_packs"
    }

private val CreditSection.stampName: String get() = "credits_$code"
