package app.memix.core.data

import app.memix.core.data.account.AccountSession
import app.memix.core.data.account.SupabaseAccounts
import app.memix.core.data.catalog.SqlDelightSoundCatalogRepository
import app.memix.core.data.community.KtorCommunityInbox
import app.memix.core.data.credits.SqlDelightCreditsRepository
import app.memix.core.data.credits.SupabaseCreditsRemote
import app.memix.core.data.catalog.SqlDelightSoundCollectionsRepository
import app.memix.core.data.drafts.DiskFileBundles
import app.memix.core.data.template.KtorWebPictures
import app.memix.core.data.supabase.SupabaseClientSource
import app.memix.core.data.supabase.SupabaseConfig
import app.memix.core.data.catalog.SupabaseSoundCatalogRemote
import app.memix.core.data.db.MemixDatabase
import app.memix.core.data.project.ProjectJsonCodec
import app.memix.core.data.project.ProjectJsonMigrator
import app.memix.core.data.project.SqlDelightProjectRepository
import app.memix.core.data.project.projectMigrations
import app.memix.core.data.hub.SettingsHubMemory
import app.memix.core.data.hub.SupabaseHub
import app.memix.core.data.mysound.SqlDelightMySounds
import app.memix.core.data.report.SqlDelightSoundReports
import app.memix.core.data.report.SupabaseSoundReportRemote
import app.memix.core.data.settings.SettingsExportPreferences
import app.memix.core.data.settings.SettingsHiddenItems
import app.memix.core.data.settings.SettingsImportedLooks
import app.memix.core.data.settings.SettingsInterstitialHistory
import app.memix.core.data.sound.FileSoundDownloads
import app.memix.core.data.template.FileTemplateAssets
import app.memix.core.data.template.TemplateAssetRules
import app.memix.core.data.template.FixtureTemplateCatalogRemote
import app.memix.core.data.template.ReadyFirstTemplateRepository
import app.memix.core.data.template.SqlDelightTemplateRepository
import app.memix.core.data.template.SupabaseTemplateCatalogRemote
import app.memix.core.data.template.TemplateCatalogRemote
import app.memix.core.data.template.TemplateFixtures
import app.memix.core.data.sound.KtorSoundFileSource
import app.memix.core.data.sticker.CommunityStickerShelf
import app.memix.core.data.sticker.FileStickerDownloads
import app.memix.core.data.sticker.KlipyStickerShelf
import app.memix.core.data.stickerpack.FileStickerPackRepository
import app.memix.core.data.settings.SettingsPhotoExportPreferences
import app.memix.core.data.settings.SettingsQualityTipPreferences
import app.memix.core.data.settings.SettingsRegionPreferences
import app.memix.core.data.settings.SettingsUsageStatistics
import app.memix.core.data.settings.SettingsVideoMemeNotePreferences
import app.memix.core.data.settings.SettingsTeleprompterStore
import app.memix.core.data.settings.SettingsVoiceoverPreferences
import app.memix.core.domain.account.Accounts
import app.memix.core.domain.camera.TeleprompterStore
import app.memix.core.domain.community.CommunityTemplates
import app.memix.core.domain.community.HiddenItems
import app.memix.core.domain.drafts.FileBundles
import app.memix.core.domain.image.ImportedLooks
import app.memix.core.domain.AppConfig
import app.memix.core.domain.catalog.SoundCatalogRepository
import app.memix.core.domain.community.CommunitySounds
import app.memix.core.domain.community.CommunityStickers
import app.memix.core.domain.credits.CreditsRepository
import app.memix.core.domain.hub.Hub
import app.memix.core.domain.hub.HubMemory
import app.memix.core.domain.mysound.MySoundsRepository
import app.memix.core.domain.ads.InterstitialHistory
import app.memix.core.domain.photo.PhotoExportPreferences
import app.memix.core.domain.photo.VideoMemeNotePreferences
import app.memix.core.domain.voiceover.VoiceoverPreferences
import app.memix.core.domain.consent.UsageStatistics
import app.memix.core.domain.region.RegionPreferences
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.sound.SoundCollectionsRepository
import app.memix.core.domain.sound.SoundDownloads
import app.memix.core.domain.sound.SoundReports
import app.memix.core.domain.sticker.BrowseStickerShelvesUseCase
import app.memix.core.domain.sticker.StickerDownloads
import app.memix.core.domain.stickerpack.StickerPackRepository
import app.memix.core.domain.template.WebPictures
import app.memix.core.domain.template.TemplateAssets
import app.memix.core.domain.template.TemplateRepository
import app.memix.core.domain.share.QualityTipPreferences
import app.memix.core.domain.video.ExportPreferences
import app.memix.core.model.project.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.qualifier.named
import org.koin.dsl.binds
import org.koin.dsl.module

/** The app's one SQLite file. The app layer opens it with its platform's SqlDriver and [MemixDatabase.Schema]. */
const val MEMIX_DATABASE_FILE = "memix.db"

/** The name of the second key-value store, which holds only the signed-in session (L-76): the app layer gives it one that no backup takes along. */
val AccountSettings = named("account")

/**
 * Binds the domain's repository interfaces. Needs a `SqlDriver` for [MEMIX_DATABASE_FILE] and the app's key-value
 * `Settings` in the graph (the composition root creates both with its platform's storage), plus the platform's
 * `AppConfig`, `Logger` and a `Clock`.
 */
val dataModule = module {
    single<ExportPreferences> { SettingsExportPreferences(get(), Dispatchers.IO) }
    single<QualityTipPreferences> { SettingsQualityTipPreferences(get(), Dispatchers.IO) }
    single<ImportedLooks> { SettingsImportedLooks(get(), Dispatchers.IO) }
    single<FileBundles> { DiskFileBundles(get(), Dispatchers.IO, get()) }
    single<InterstitialHistory> { SettingsInterstitialHistory(get(), Dispatchers.IO) }
    single<PhotoExportPreferences> { SettingsPhotoExportPreferences(get(), Dispatchers.IO) }
    single<VideoMemeNotePreferences> { SettingsVideoMemeNotePreferences(get(), Dispatchers.IO) }
    single<HiddenItems> { SettingsHiddenItems(get(), Dispatchers.IO) }
    single<VoiceoverPreferences> { SettingsVoiceoverPreferences(get(), Dispatchers.IO) }
    single<TeleprompterStore> { SettingsTeleprompterStore(get(), Dispatchers.IO) }
    single<RegionPreferences> { SettingsRegionPreferences(get(), Dispatchers.IO) }
    single<UsageStatistics> { SettingsUsageStatistics(get(), Dispatchers.IO) }
    single<StickerPackRepository> { FileStickerPackRepository(get(), get()) }
    single { MemixDatabase(get()) }
    single<ProjectRepository> {
        SqlDelightProjectRepository(
            database = lazy { get<MemixDatabase>() },
            codec = ProjectJsonCodec(ProjectJsonMigrator(projectMigrations, Project.CURRENT_SCHEMA_VERSION)),
            ioDispatcher = Dispatchers.IO,
            logger = get(),
        )
    }
    // The one Supabase client of the catalog and the reports; the URL and key are read when the first request is made, not at start-up.
    single {
        val appConfig = get<AppConfig>()
        SupabaseClientSource(lazy { SupabaseConfig(appConfig.supabaseUrl, appConfig.supabasePublishableKey) })
    }
    single<SoundCatalogRepository> {
        SqlDelightSoundCatalogRepository(
            database = lazy { get<MemixDatabase>() },
            remote = SupabaseSoundCatalogRemote(get(), logger = get()),
            appConfig = get(),
            clock = get(),
            ioDispatcher = Dispatchers.IO,
            logger = get(),
        )
    }
    // The credits of catalog items that ask for one (P5-07): read from the existing tables, the last complete list kept on the phone.
    single<CreditsRepository> {
        SqlDelightCreditsRepository(
            database = lazy { get<MemixDatabase>() },
            remote = SupabaseCreditsRemote(get(), logger = get()),
            clock = get(),
            ioDispatcher = Dispatchers.IO,
            logger = get(),
        )
    }
    // The template catalog (P4-05a). In builds with hand checks a bound TemplateFixtures stands in while the catalog has no rows.
    single<TemplateRepository> {
        val live: TemplateCatalogRemote = SupabaseTemplateCatalogRemote(get(), logger = get())
        val fixtures = getOrNull<TemplateFixtures>()
        val catalog = SqlDelightTemplateRepository(
            database = lazy { get<MemixDatabase>() },
            remote = if (fixtures == null) live else FixtureTemplateCatalogRemote(live, fixtures),
            appConfig = get(),
            clock = get(),
            ioDispatcher = Dispatchers.IO,
            logger = get(),
            fixtures = fixtures,
        )
        // The app's own templates (L-25) come first in every list.
        ReadyFirstTemplateRepository(catalog, get())
    }
    // The files a template builds its project from, downloaded on the Template screen (P4-05b) and trimmed to 500 MB (L-10); fixtures are already on the phone.
    single<TemplateAssets> {
        FileTemplateAssets(
            source = KtorSoundFileSource(),
            mediaFiles = get(),
            appConfig = get(),
            network = get(),
            fixtures = getOrNull<TemplateFixtures>(),
            logger = get(),
            ioDispatcher = Dispatchers.IO,
            database = lazy { get<MemixDatabase>() },
            clock = get(),
            // Builds with hand checks bind a small cache limit so a trim can be seen (composeApp handCheckModule).
            rules = getOrNull<TemplateAssetRules>() ?: TemplateAssetRules(),
        )
    }
    // Reports of library sounds (P3-10) and the phone's memory of them.
    single<SoundReports> {
        SqlDelightSoundReports(
            database = lazy { get<MemixDatabase>() },
            remote = SupabaseSoundReportRemote(get()),
            clock = get(),
            ioDispatcher = Dispatchers.IO,
            logger = get(),
        )
    }
    // The Google account that posting to the hub and sharing a template ask for (L-76).
    single {
        val appConfig = get<AppConfig>()
        SupabaseAccounts(
            config = lazy { SupabaseConfig(appConfig.supabaseUrl, appConfig.supabasePublishableKey) },
            appConfig = appConfig,
            settings = lazy { get(AccountSettings) },
            clock = get(),
            logger = get(),
            ioDispatcher = Dispatchers.IO,
        )
    } binds arrayOf(Accounts::class, AccountSession::class)
    // Sounds (L-22), templates (L-27) and stickers (L-33) people share with everyone, sent to the owner's inbox.
    single {
        val appConfig = get<AppConfig>()
        KtorCommunityInbox(lazy { SupabaseConfig(appConfig.supabaseUrl, appConfig.supabasePublishableKey) }, account = get(), logger = get())
    } binds arrayOf(CommunitySounds::class, CommunityTemplates::class, CommunityStickers::class)
    // The meme hub (L-73).
    single<HubMemory> { SettingsHubMemory(get(), Dispatchers.IO) }
    single<Hub> {
        val appConfig = get<AppConfig>()
        SupabaseHub(
            source = get(),
            config = lazy { SupabaseConfig(appConfig.supabaseUrl, appConfig.supabasePublishableKey) },
            appConfig = appConfig,
            files = KtorSoundFileSource(),
            account = get(),
            settings = get(),
            clock = get(),
            logger = get(),
            ioDispatcher = Dispatchers.IO,
        )
    }
    // "Use this picture" on the picture search's page (L-35).
    single<WebPictures> { KtorWebPictures(KtorSoundFileSource(), get(), Dispatchers.IO) }
    // The online tabs of the Stickers sheet (L-33, L-34), in their order, and the files they show.
    single<StickerDownloads> { FileStickerDownloads(KtorSoundFileSource(), get(), get(), Dispatchers.IO) }
    single {
        val shelves = listOf(KlipyStickerShelf(get(), get(), get(), get(), Dispatchers.IO), CommunityStickerShelf(get(), get(), get(), get(), get(), Dispatchers.IO))
        BrowseStickerShelvesUseCase(shelves, get(), get(), get(), get(), get())
    }
    single<SoundCollectionsRepository> {
        SqlDelightSoundCollectionsRepository(database = lazy { get<MemixDatabase>() }, clock = get(), ioDispatcher = Dispatchers.IO, logger = get())
    }
    // The user's own sounds (P3-07): a list on this phone, never synced.
    single<MySoundsRepository> { SqlDelightMySounds(database = lazy { get<MemixDatabase>() }, ioDispatcher = Dispatchers.IO, logger = get()) }
    // The downloaded sounds and their 500 MB cache (P3-04). Projects copy a sound when it lands (P3-05), so any file may go.
    single<SoundDownloads> {
        FileSoundDownloads(
            database = lazy { get<MemixDatabase>() },
            source = KtorSoundFileSource(),
            mediaFiles = get(),
            appConfig = get(),
            clock = get(),
            logger = get(),
            ioDispatcher = Dispatchers.IO,
        )
    }
}
