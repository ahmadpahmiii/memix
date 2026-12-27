package app.memix.core.data.template

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.memix.core.data.catalog.CatalogRefreshRules
import app.memix.core.data.catalog.CatalogUnreachableException
import app.memix.core.data.catalog.GLOBAL_REGION_TAG
import app.memix.core.data.catalog.localizedTextOf
import app.memix.core.data.catalog.toJson
import app.memix.core.data.catalog.trendingMonth
import app.memix.core.data.db.MemixDatabase
import app.memix.core.data.db.guardedRead
import app.memix.core.data.db.SelectTemplateFeedPages
import app.memix.core.data.nowEpochUs
import app.memix.core.domain.AppConfig
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.template.TEMPLATE_PAGE_SIZE
import app.memix.core.domain.template.TemplateRepository
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateFeed
import app.memix.core.model.template.TemplateFeedContent
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSpec
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val TAG = "TemplateCatalog"
private const val CATEGORIES_STAMP = "template_categories"
private const val ALL_CATEGORIES = "all"
private const val MAX_TRENDING_TEMPLATES = 50

/**
 * The template catalog in the SQLDelight tables of Templates.sq, filled from [remote]. Reads come only from the tables;
 * the network is touched by the refresh calls, and a failed call leaves the tables as they were.
 */
internal class SqlDelightTemplateRepository(
    database: Lazy<MemixDatabase>,
    private val remote: TemplateCatalogRemote,
    private val appConfig: AppConfig,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    /** Debug and benchmark builds only: the fixtures' files are on the phone, so their addresses are local ones. */
    private val fixtures: TemplateFixtures? = null,
) : TemplateRepository {
    // Opening the database file is disk I/O, so it waits for the first call, which runs on ioDispatcher.
    private val db by lazy { database.value }
    private val queries by lazy { db.templatesQueries }
    private val stamps by lazy { db.catalogQueries }

    override fun observeCategories(): Flow<List<TemplateCategory>> =
        flow {
            emitAll(
                queries.selectTemplateCategories { id, nameJson, sort -> TemplateCategory(id, localizedTextOf(nameJson), sort.toInt()) }
                    .asFlow()
                    .mapToList(ioDispatcher),
            )
        }.flowOn(ioDispatcher).guardedRead(emptyList()) { logger.error(TAG, "Could not read the categories", it) }

    override suspend fun refreshCategories(force: Boolean): Outcome<Unit> = runOnIo("refresh categories") {
        if (!force && isFresh(stamps.selectStamp(CATEGORIES_STAMP).executeAsOneOrNull(), CatalogRefreshRules.categories)) {
            return@runOnIo Outcome.Success(Unit)
        }
        val categories = remote.categories()
        // An empty answer over saved categories is more likely a hiccup than an emptied catalog: keep the old rows.
        if (categories.isEmpty() && queries.selectTemplateCategories { _, _, _ -> 1 }.executeAsList().isNotEmpty()) {
            logger.error(TAG, "The catalog answered with no template categories; keeping the saved ones")
            return@runOnIo Outcome.Success(Unit)
        }
        db.transaction {
            queries.deleteTemplateCategories()
            categories.forEach { queries.insertTemplateCategory(it.id, it.name.toJson(), it.sort.toLong()) }
            stamps.insertStamp(CATEGORIES_STAMP, clock.nowEpochUs())
        }
        Outcome.Success(Unit)
    }

    override fun observeFeed(feed: TemplateFeed): Flow<TemplateFeedContent> {
        val key = feed.cacheKey()
        return flow {
            // The templates query is the trigger; the pages are read after it fires, from the same committed state, because a
            // page load writes both in one transaction. distinctUntilChanged keeps an unchanged list from reaching the screen.
            emitAll(
                queries.selectFeedTemplates(key, ::readTemplate).asFlow().mapToList(ioDispatcher)
                    .map { rows -> contentOf(feed, rows.mapNotNull { it.template }, queries.selectTemplateFeedPages(key).executeAsList()) },
            )
        }.distinctUntilChanged().flowOn(ioDispatcher).guardedRead(TemplateFeedContent.NotLoaded) { logger.error(TAG, "Could not read a feed", it) }
    }

    override suspend fun loadFeedPage(feed: TemplateFeed, pageIndex: Int, force: Boolean): Outcome<Unit> = runOnIo("load feed page") {
        val key = feed.cacheKey()
        val pages = queries.selectTemplateFeedPages(key).executeAsList()
        when {
            pageIndex < 0 || pageIndex > pages.size -> Outcome.Failure(AppError.Unexpected(IllegalArgumentException("No page $pageIndex yet")))
            feed is TemplateFeed.Trending && pageIndex > 0 -> Outcome.Success(Unit)
            !force && pages.getOrNull(pageIndex)?.let { isFresh(it.fetched_at_epoch_us, feed.refreshTime()) } == true -> Outcome.Success(Unit)
            else -> {
                val page = fetchFeedPage(feed, pageIndex)
                val isLast = feed is TemplateFeed.Trending || page.rawCount < TEMPLATE_PAGE_SIZE
                saveFeedPage(key, pageIndex, page.templates, isLast)
                Outcome.Success(Unit)
            }
        }
    }

    override suspend fun search(query: String, regionCode: String?): Outcome<List<Template>> = runOnIo("search") {
        val found = remote.search(query, regionCode?.uppercase() ?: GLOBAL_REGION_TAG, TEMPLATE_PAGE_SIZE)
        // The rows are kept so a result opens its screen at once; read back, they have their files' addresses.
        db.transaction { found.forEach(::insertTemplate) }
        Outcome.Success(found.mapNotNull { queries.selectTemplate(it.id, ::readTemplate).executeAsOneOrNull()?.template })
    }

    override fun observeTemplate(id: String): Flow<Template?> =
        flow {
            emitAll(queries.selectTemplate(id, ::readTemplate).asFlow().mapToOneOrNull(ioDispatcher).map { it?.template })
        }.distinctUntilChanged().flowOn(ioDispatcher).guardedRead(null) { logger.error(TAG, "Could not read a template", it) }

    override suspend fun refreshTemplate(id: String, force: Boolean): Outcome<Unit> = runOnIo("refresh template") {
        val savedAt = queries.selectTemplateFetchedAt(id).executeAsOneOrNull()
        if (!force && isFresh(savedAt, CatalogRefreshRules.templateDetail)) return@runOnIo Outcome.Success(Unit)
        val found = remote.templatesByIds(listOf(id), kinds = null).firstOrNull { it.id == id }
            // Not listed any more (switched off, or a version this app can't read): the saved copy stays as it is, and is
            // stamped now so a refresh that is not forced doesn't ask the network again on every open.
            ?: run {
                queries.touchTemplate(clock.nowEpochUs(), id)
                return@runOnIo Outcome.Failure(AppError.NotFound)
            }
        insertTemplate(found)
        Outcome.Success(Unit)
    }

    private suspend fun fetchFeedPage(feed: TemplateFeed, pageIndex: Int): RemotePage = when (feed) {
        is TemplateFeed.Trending -> fetchTrending(feed)
        is TemplateFeed.Latest -> remote.templates(
            kinds = TemplateKind.of(feed.side),
            regionTags = feed.regionTags(),
            categoryId = feed.categoryId,
            offset = pageIndex * TEMPLATE_PAGE_SIZE,
            limit = TEMPLATE_PAGE_SIZE,
        )
    }

    // The region's ranks first, then the global ones, each by rank, without repeats (as the sound feeds).
    private suspend fun fetchTrending(feed: TemplateFeed.Trending): RemotePage {
        val regionTags = feed.regionTags()
        val ranks = remote.trendingRanks(clock.now().trendingMonth(), regionTags)
        val orderedIds = ranks
            .sortedWith(compareBy({ regionTags.indexOf(it.regionTag) }, { it.rank }))
            .map { it.templateId }
            .distinct()
            .take(MAX_TRENDING_TEMPLATES)
        val byId = remote.templatesByIds(orderedIds, TemplateKind.of(feed.side)).associateBy { it.id }
        val ordered = orderedIds.mapNotNull { byId[it] }
        return RemotePage(ordered, rawCount = ordered.size)
    }

    // Loading page N replaces everything from N on, in one transaction, so a reader never sees half a refresh.
    private fun saveFeedPage(key: String, pageIndex: Int, templates: List<Template>, isLast: Boolean) {
        val firstPosition = pageIndex * TEMPLATE_PAGE_SIZE
        db.transaction {
            templates.forEach(::insertTemplate)
            queries.deleteTemplateFeedEntriesFrom(key, firstPosition.toLong())
            queries.deleteTemplateFeedPagesFrom(key, pageIndex.toLong())
            templates.forEachIndexed { index, template -> queries.insertTemplateFeedEntry(key, (firstPosition + index).toLong(), template.id) }
            queries.insertTemplateFeedPage(key, pageIndex.toLong(), clock.nowEpochUs(), if (isLast) 1L else 0L)
        }
    }

    private fun insertTemplate(template: Template) {
        queries.insertTemplate(
            id = template.id,
            kind = template.kind.wireName,
            titleJson = textMapToJson(template.title.byLanguage),
            categoryId = template.categoryId,
            posterPath = template.posterPath,
            previewPath = template.previewPath,
            assetPathsJson = pathsToJson(template.assetPaths),
            specJson = templateJson.encodeToString(TemplateSpec.serializer(), template.spec),
            licenseType = template.licenseType,
            sourceUrl = template.sourceUrl,
            credit = template.credit,
            fetchedAtEpochUs = clock.nowEpochUs(),
        )
    }

    // Addresses are built on every read, so a changed media_base_url (Remote Config, P6-07) applies without a refresh.
    private fun readTemplate(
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
    ): CachedTemplate = CachedTemplate(
        toTemplateOrNull(
            id, kind, titleJson, categoryId, posterPath, previewPath, assetPathsJson, specJson, licenseType, sourceUrl, credit,
            mediaBaseUrl = appConfig.mediaBaseUrl,
        )?.withFixtureAddresses(fixtures),
    )

    private fun contentOf(feed: TemplateFeed, templates: List<Template>, pages: List<SelectTemplateFeedPages>): TemplateFeedContent {
        // Trending is filtered here, from its one saved list, so the chips work offline and need no request.
        val unique = templates.distinctBy { it.id }
        val shown = if (feed is TemplateFeed.Trending && feed.categoryId != null) unique.filter { it.categoryId == feed.categoryId } else unique
        return TemplateFeedContent(templates = shown, loadedPages = pages.size, endReached = pages.lastOrNull()?.is_last == 1L)
    }

    private fun TemplateFeed.refreshTime(): Duration =
        if (this is TemplateFeed.Trending) CatalogRefreshRules.templateTrending else CatalogRefreshRules.templatePage

    private fun isFresh(fetchedAtEpochUs: Long?, maxAge: Duration): Boolean {
        if (fetchedAtEpochUs == null) return false
        val ageUs = clock.nowEpochUs() - fetchedAtEpochUs
        // A negative age means the clock moved back; refresh rather than trust a copy of unknown age.
        return ageUs in 0 until maxAge.inWholeMicroseconds
    }

    private suspend fun <T> runOnIo(what: String, block: suspend () -> Outcome<T>): Outcome<T> = withContext(ioDispatcher) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: CatalogUnreachableException) {
            logger.debug(TAG, "$what: catalog unreachable (${e.message})")
            Outcome.Failure(AppError.Offline)
        } catch (e: Exception) {
            logger.error(TAG, "$what failed", e)
            Outcome.Failure(AppError.Unexpected(e))
        }
    }
}

/** A cached row read back; the template is null when the row is damaged or of a kind or version this app can't read. */
private class CachedTemplate(val template: Template?)

/** The feed's tags in `templates.regions`: the user's country when known, and global. */
private fun TemplateFeed.regionTags(): List<String> {
    val code = when (this) {
        is TemplateFeed.Trending -> regionCode
        is TemplateFeed.Latest -> regionCode
    }
    return listOfNotNull(code?.uppercase(), GLOBAL_REGION_TAG).distinct()
}

/**
 * The name of the feed's saved list. Trending keeps its category out of the name: it is one short list that the
 * repository filters when reading, so switching chips never needs the network.
 */
internal fun TemplateFeed.cacheKey(): String {
    val sideName = side.name.lowercase()
    return when (this) {
        is TemplateFeed.Trending -> "trending:$sideName:${regionCode?.uppercase() ?: GLOBAL_REGION_TAG}"
        is TemplateFeed.Latest -> "latest:$sideName:${regionCode?.uppercase() ?: GLOBAL_REGION_TAG}:${categoryId ?: ALL_CATEGORIES}"
    }
}
