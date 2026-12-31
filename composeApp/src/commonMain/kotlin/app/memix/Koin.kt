package app.memix

import app.memix.core.data.dataModule
import app.memix.core.data.template.DebugTemplateFixtures
import app.memix.core.data.template.TemplateAssetRules
import app.memix.core.data.template.TemplateFixtures
import app.memix.core.designsystem.readCaptionFontFile
import app.memix.core.domain.HiddenToolsUseCase
import app.memix.core.domain.RefreshAppConfigUseCase
import app.memix.core.domain.RequiredUpdateUseCase
import app.memix.core.domain.account.MyAccountUseCase
import app.memix.core.domain.account.SignInUseCase
import app.memix.core.domain.ads.ExportInterstitial
import app.memix.core.domain.ads.PrepareInterstitialUseCase
import app.memix.core.domain.ads.RemoveWatermarkUseCase
import app.memix.core.domain.ads.ResetAdCountersUseCase
import app.memix.core.domain.ads.ShowInterstitialAfterExportUseCase
import app.memix.core.domain.ads.WatermarkReward
import app.memix.core.domain.camera.DiscardTakeUseCase
import app.memix.core.domain.camera.LoadTeleprompterUseCase
import app.memix.core.domain.camera.SaveTeleprompterUseCase
import app.memix.core.domain.catalog.CheckRemovedSoundsUseCase
import app.memix.core.domain.catalog.LoadSoundFeedPageUseCase
import app.memix.core.domain.catalog.LoadSoundTitlesUseCase
import app.memix.core.domain.catalog.LoadWaveformUseCase
import app.memix.core.domain.catalog.ObserveRemovedSoundIdsUseCase
import app.memix.core.domain.catalog.ObserveSoundCategoriesUseCase
import app.memix.core.domain.catalog.ObserveSoundFeedUseCase
import app.memix.core.domain.catalog.RefreshSoundCategoriesUseCase
import app.memix.core.domain.catalog.SearchSoundsUseCase
import app.memix.core.domain.catalog.SoundPictureUrlUseCase
import app.memix.core.domain.chat.StartChatStoryUseCase
import app.memix.core.domain.community.HideCommunityItemUseCase
import app.memix.core.domain.community.MakeTemplateUseCase
import app.memix.core.domain.community.ObserveTemplateSharingUseCase
import app.memix.core.domain.community.ReadSquarePictureUseCase
import app.memix.core.domain.community.ShareSoundUseCase
import app.memix.core.domain.community.ShareStickerUseCase
import app.memix.core.domain.community.ShareTemplateUseCase
import app.memix.core.domain.consent.AskTrackingPermissionUseCase
import app.memix.core.domain.consent.AwaitConsentUseCase
import app.memix.core.domain.consent.ConsentGate
import app.memix.core.domain.consent.GetAboutInfoUseCase
import app.memix.core.domain.consent.ObserveAnalyticsNoticeUseCase
import app.memix.core.domain.consent.ObservePrivacyEntryUseCase
import app.memix.core.domain.consent.OpenAdTrackingSettingsUseCase
import app.memix.core.domain.consent.OpenPrivacyChoicesUseCase
import app.memix.core.domain.consent.SetConsentFormAllowedUseCase
import app.memix.core.domain.consent.SetUsageStatisticsUseCase
import app.memix.core.domain.consent.StartConsentUseCase
import app.memix.core.domain.credits.ArrangeCreditsUseCase
import app.memix.core.domain.credits.ListLicenseNoticesUseCase
import app.memix.core.domain.credits.ReadLicenseTextUseCase
import app.memix.core.domain.credits.ReadSavedCreditsUseCase
import app.memix.core.domain.credits.RefreshCreditsUseCase
import app.memix.core.domain.drafts.DeleteDraftUseCase
import app.memix.core.domain.drafts.DescribeEditTimeUseCase
import app.memix.core.domain.drafts.DuplicateDraftUseCase
import app.memix.core.domain.drafts.OpenDraftFileUseCase
import app.memix.core.domain.drafts.ReadDraftThumbnailUseCase
import app.memix.core.domain.drafts.RenameDraftUseCase
import app.memix.core.domain.drafts.SendDraftUseCase
import app.memix.core.domain.drafts.UpdateDraftThumbnailUseCase
import app.memix.core.domain.eyes.ReadEyesUseCase
import app.memix.core.domain.hub.BrowseHubUseCase
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.domain.hub.HubAnswering
import app.memix.core.domain.hub.HubCommentsUseCase
import app.memix.core.domain.hub.HubOpenUseCase
import app.memix.core.domain.hub.HubProfileUseCase
import app.memix.core.domain.hub.HubReactionsUseCase
import app.memix.core.domain.hub.MakeHubVersionUseCase
import app.memix.core.domain.hub.MyHubPostsUseCase
import app.memix.core.domain.hub.PostToHubUseCase
import app.memix.core.domain.hub.ShareHubPostUseCase
import app.memix.core.domain.image.MakeHdUseCase
import app.memix.core.domain.image.ManageLooksUseCase
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.SaveGalleryPhotoProjectUseCase
import app.memix.core.domain.media.SaveGalleryProjectUseCase
import app.memix.core.domain.moment.PrepareMomentUseCase
import app.memix.core.domain.mysound.DeleteMySoundUseCase
import app.memix.core.domain.mysound.ImportMySoundUseCase
import app.memix.core.domain.mysound.LeftoverMySoundsCleaner
import app.memix.core.domain.mysound.ObserveMySoundsUseCase
import app.memix.core.domain.mysound.PrepareMySoundUseCase
import app.memix.core.domain.mysound.RenameMySoundUseCase
import app.memix.core.domain.mysound.SearchMySoundsUseCase
import app.memix.core.domain.photo.ExportPhotoUseCase
import app.memix.core.domain.photo.KeepPictureUseCase
import app.memix.core.domain.photo.MakeVideoMemeUseCase
import app.memix.core.domain.photo.PhotoExportSheetFactsUseCase
import app.memix.core.domain.photo.VideoMemeNoteUseCase
import app.memix.core.domain.project.CreatePhotoProjectUseCase
import app.memix.core.domain.project.CreateVideoProjectUseCase
import app.memix.core.domain.project.DeleteProjectUseCase
import app.memix.core.domain.project.FindBeatsUseCase
import app.memix.core.domain.project.GetProjectUseCase
import app.memix.core.domain.project.MemeStarts
import app.memix.core.domain.project.ObserveProjectSummariesUseCase
import app.memix.core.domain.project.OpenPhotoDraftUseCase
import app.memix.core.domain.project.OpenVideoDraftUseCase
import app.memix.core.domain.project.SaveProjectUseCase
import app.memix.core.domain.project.StartEditSessionUseCase
import app.memix.core.domain.region.ConfirmRegionUseCase
import app.memix.core.domain.region.GetRegionSetupUseCase
import app.memix.core.domain.region.ObserveRegionUseCase
import app.memix.core.domain.region.OpenLanguageSettingsUseCase
import app.memix.core.domain.segmentation.RemoveBackgroundUseCase
import app.memix.core.domain.segmentation.VideoCutOutUseCase
import app.memix.core.domain.share.ListShareOptionsUseCase
import app.memix.core.domain.share.SaveToGalleryUseCase
import app.memix.core.domain.share.ShareToTargetUseCase
import app.memix.core.domain.share.ShowQualityTipUseCase
import app.memix.core.domain.shorts.ListenForPartsUseCase
import app.memix.core.domain.shorts.SaveShortClipsUseCase
import app.memix.core.domain.sound.GetSavedSoundIdsUseCase
import app.memix.core.domain.sound.LoadStarterSoundsUseCase
import app.memix.core.domain.sound.LogSoundEventsUseCase
import app.memix.core.domain.sound.LowVolumeWarningUseCase
import app.memix.core.domain.sound.ObserveFavoriteSoundIdsUseCase
import app.memix.core.domain.sound.ObserveFavoriteSoundsUseCase
import app.memix.core.domain.sound.ObserveRecentSoundsUseCase
import app.memix.core.domain.sound.ObserveReportedSoundIdsUseCase
import app.memix.core.domain.sound.OpenSoundPlayerUseCase
import app.memix.core.domain.sound.PendingMemeSound
import app.memix.core.domain.sound.PlaceSoundInProjectUseCase
import app.memix.core.domain.sound.PrepareSoundUseCase
import app.memix.core.domain.sound.RecordRecentSoundUseCase
import app.memix.core.domain.sound.ReportSoundUseCase
import app.memix.core.domain.sound.ReportTemplateUseCase
import app.memix.core.domain.sound.SoundsOnPhone
import app.memix.core.domain.sound.ToggleFavoriteSoundUseCase
import app.memix.core.domain.speech.PlaceWordsUseCase
import app.memix.core.domain.speech.ReadAloudUseCase
import app.memix.core.domain.speech.WriteCaptionsUseCase
import app.memix.core.domain.spot.FindFacesUseCase
import app.memix.core.domain.spot.FindHeadsUseCase
import app.memix.core.domain.steady.ReadShakeUseCase
import app.memix.core.domain.sticker.CatalogStickerFileUseCase
import app.memix.core.domain.sticker.DeleteStickerUseCase
import app.memix.core.domain.sticker.ImportStickerFileUseCase
import app.memix.core.domain.sticker.ListCatalogStickerPacksUseCase
import app.memix.core.domain.sticker.ListMyStickersUseCase
import app.memix.core.domain.sticker.ListStickersUseCase
import app.memix.core.domain.sticker.PlaceCatalogStickerUseCase
import app.memix.core.domain.sticker.PlaceStickerUseCase
import app.memix.core.domain.sticker.SaveStickerUseCase
import app.memix.core.domain.sticker.StickerSheetUseCases
import app.memix.core.domain.stickerpack.CheckPackInWhatsAppUseCase
import app.memix.core.domain.stickerpack.DeleteStickerPackUseCase
import app.memix.core.domain.stickerpack.GetStickerPacksRowUseCase
import app.memix.core.domain.stickerpack.ListStickerPacksUseCase
import app.memix.core.domain.stickerpack.PrepareStickerPackUseCase
import app.memix.core.domain.template.LoadTemplateFeedPageUseCase
import app.memix.core.domain.template.LogTemplateOpenUseCase
import app.memix.core.domain.template.LogTemplateWebSearchUseCase
import app.memix.core.domain.template.MakeAnotherUseCase
import app.memix.core.domain.template.ObserveTemplateCategoriesUseCase
import app.memix.core.domain.template.ObserveTemplateFeedUseCase
import app.memix.core.domain.template.ObserveTemplateUseCase
import app.memix.core.domain.template.OpenReadyTemplateUseCase
import app.memix.core.domain.template.OpenTemplateInEditorUseCase
import app.memix.core.domain.template.OpenTemplatePreviewUseCase
import app.memix.core.domain.template.PrepareTemplateAssetsUseCase
import app.memix.core.domain.template.QuickFills
import app.memix.core.domain.template.ReadSlotThumbnailUseCase
import app.memix.core.domain.template.ReadyTemplatePosters
import app.memix.core.domain.template.RefreshTemplateCategoriesUseCase
import app.memix.core.domain.template.RefreshTemplateUseCase
import app.memix.core.domain.template.SearchTemplatesUseCase
import app.memix.core.domain.template.TemplateFillFiles
import app.memix.core.domain.template.TemplateFills
import app.memix.core.domain.template.UseWebPictureUseCase
import app.memix.core.domain.text.CaptionFontSource
import app.memix.core.domain.text.MeasureCaptionUseCase
import app.memix.core.domain.text.PrepareCaptionsUseCase
import app.memix.core.domain.thumbnail.MakeThumbnailUseCase
import app.memix.core.domain.translate.TranslateCaptionsUseCase
import app.memix.core.domain.video.ExportNotificationPermissionUseCase
import app.memix.core.domain.video.ExportSheetFactsUseCase
import app.memix.core.domain.video.ExportVideoUseCase
import app.memix.core.domain.video.GetExportCapabilitiesUseCase
import app.memix.core.domain.video.OpenResultPlayerUseCase
import app.memix.core.domain.video.ReadClipFrameUseCase
import app.memix.core.domain.video.ReadFreezePictureUseCase
import app.memix.core.domain.video.ReadWaveformUseCase
import app.memix.core.domain.video.RecoverUnfinishedExportUseCase
import app.memix.core.domain.video.StartPreviewUseCase
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.domain.voiceover.DiscardVoiceTakeUseCase
import app.memix.core.domain.voiceover.MicrophoneAskedUseCase
import app.memix.core.domain.voiceover.PlaceVoiceTakeUseCase
import app.memix.core.domain.voiceover.StartVoiceTakeUseCase
import app.memix.core.domain.voiceover.VoiceRouteUseCase
import app.memix.core.domain.voiceover.VoiceoverTuning
import app.memix.core.model.credits.CreditSection
import app.memix.core.model.credits.NoticeKind
import app.memix.core.ui.scene.ImageToolRenderer
import app.memix.debug.BgRemoveFailure
import app.memix.debug.DebugEdits
import app.memix.debug.EditorSaveDiffLog
import app.memix.debug.ImportSaveFailure
import app.memix.debug.templateFixtureFiles
import app.memix.engine.photo.photoEngineModule
import app.memix.engine.segmentation.segmentationEngineModule
import app.memix.engine.video.HAND_CHECKS_PROPERTY
import app.memix.engine.video.videoEngineModule
import app.memix.feature.account.AccountViewModel
import app.memix.feature.account.ProfileViewModel
import app.memix.feature.account.SignInViewModel
import app.memix.feature.camera.CameraViewModel
import app.memix.feature.credits.CreditsListViewModel
import app.memix.feature.credits.LicenseTextViewModel
import app.memix.feature.credits.NoticeListViewModel
import app.memix.feature.drafts.DraftsViewModel
import app.memix.feature.export.ExportViewModel
import app.memix.feature.export.PhotoExportedViewModel
import app.memix.feature.export.ThumbnailViewModel
import app.memix.feature.home.AboutViewModel
import app.memix.feature.home.HomeViewModel
import app.memix.feature.home.UpdateGateViewModel
import app.memix.feature.hub.HomeHubViewModel
import app.memix.feature.hub.HubActionCases
import app.memix.feature.hub.HubFeedViewModel
import app.memix.feature.hub.HubPostViewModel
import app.memix.feature.hub.MyHubViewModel
import app.memix.feature.hub.PostToHubViewModel
import app.memix.feature.mediaimport.MediaImportViewModel
import app.memix.feature.mediaimport.PhotoMemeImportViewModel
import app.memix.feature.onboarding.RegionSheetViewModel
import app.memix.feature.photoeditor.PhotoEditorViewModel
import app.memix.feature.sounds.MySoundTools
import app.memix.feature.sounds.SoundPickerMemory
import app.memix.feature.sounds.SoundPreviewTools
import app.memix.feature.sounds.SoundReportTools
import app.memix.feature.sounds.SoundShareTools
import app.memix.feature.sounds.SoundsMode
import app.memix.feature.sounds.SoundsTabExit
import app.memix.feature.sounds.SoundsViewModel
import app.memix.feature.stickerpack.StickerPackViewModel
import app.memix.feature.templates.BrowseViewModel
import app.memix.feature.templates.HomeTemplatesViewModel
import app.memix.feature.templates.ShareTemplateViewModel
import app.memix.feature.templates.TemplateViewModel
import app.memix.feature.templates.TemplatesViewModel
import app.memix.feature.videoeditor.EditorCaptionRendering
import app.memix.feature.videoeditor.EditorCutOut
import app.memix.feature.videoeditor.EditorDebugEdit
import app.memix.feature.videoeditor.EditorExport
import app.memix.feature.videoeditor.EditorReadAloud
import app.memix.feature.videoeditor.EditorShortClips
import app.memix.feature.videoeditor.EditorSounds
import app.memix.feature.videoeditor.EditorVoiceover
import app.memix.feature.videoeditor.VideoEditorViewModel
import app.memix.platform.services.platformServicesModule
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

// Outlives every screen, so the save an editor starts as it closes still finishes (P1-07).
private val appScope = named("appScope")

// Above appModule on purpose: top-level values start in file order, so a qualifier declared below it is still null
// when the module registers, and Home crashes at launch.
/** Qualifier of the sound picker's [SoundsViewModel], which the editor's picker uses instead of the Sounds tab's. */
val SOUND_PICKER = named("soundPicker")

/** Qualifier of the [SoundsViewModel] behind Home's "Trending sounds" row (P3-14). */
val HOME_SOUNDS = named("homeSounds")

private val appModule = module {
    single<Clock> { Clock.System }
    single(appScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    factoryOf(::ObserveRegionUseCase)
    factoryOf(::GetRegionSetupUseCase)
    factoryOf(::ConfirmRegionUseCase)
    factoryOf(::OpenLanguageSettingsUseCase)
    // Consent, ads and the analytics switch (P5-01): one gate for the process, in the app's scope.
    single { ConsentGate(get(), get(), get(), get(), get(), get(appScope)) }
    factoryOf(::StartConsentUseCase)
    factoryOf(::SetConsentFormAllowedUseCase)
    factoryOf(::AwaitConsentUseCase)
    // The interstitial after an export (P5-03): one decision-maker for the process; the result screens and the tabs use the thin use cases.
    single { ExportInterstitial(get(), get(), get(), get(), get(), get()) }
    factoryOf(::ShowInterstitialAfterExportUseCase)
    factoryOf(::PrepareInterstitialUseCase)
    factoryOf(::ResetAdCountersUseCase)
    // The rewarded ad on the Export sheets (P5-02): the reward lives in memory for the process; one coordinator in the app's scope.
    single { WatermarkReward() }
    single { RemoveWatermarkUseCase(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(appScope)) }
    factoryOf(::ObserveAnalyticsNoticeUseCase)
    factoryOf(::ObservePrivacyEntryUseCase)
    factoryOf(::SetUsageStatisticsUseCase)
    factoryOf(::OpenPrivacyChoicesUseCase)
    factory { GetAboutInfoUseCase(get(), get(), Dispatchers.Default) }
    factoryOf(::OpenAdTrackingSettingsUseCase)
    // The phone's tracking permission (iOS, P7-08a2): asked once from Home after consent and the Region sheet.
    factoryOf(::AskTrackingPermissionUseCase)
    factoryOf(::RefreshAppConfigUseCase)
    factory { RequiredUpdateUseCase(get(), Dispatchers.Default) }
    factory { HiddenToolsUseCase(get(), Dispatchers.Default) }
    // Credits and licenses (P5-07).
    factoryOf(::ReadSavedCreditsUseCase)
    factoryOf(::RefreshCreditsUseCase)
    factory { ArrangeCreditsUseCase(Dispatchers.Default) }
    factory { ListLicenseNoticesUseCase(get(), Dispatchers.IO) }
    factory { ReadLicenseTextUseCase(get(), Dispatchers.IO) }
    viewModel { (section: CreditSection, language: String) -> CreditsListViewModel(section, get(), get(), get(), language) }
    viewModel { (kind: NoticeKind) -> NoticeListViewModel(kind, get()) }
    viewModel { (kind: NoticeKind, id: String) -> LicenseTextViewModel(kind, id, get()) }
    factoryOf(::CreateVideoProjectUseCase)
    factoryOf(::CreatePhotoProjectUseCase)
    factoryOf(::SaveProjectUseCase)
    factoryOf(::GetProjectUseCase)
    factoryOf(::DeleteProjectUseCase)
    factoryOf(::ObserveProjectSummariesUseCase)
    factoryOf(::OpenVideoDraftUseCase)
    factoryOf(::OpenPhotoDraftUseCase)
    factoryOf(::StartPreviewUseCase)
    factoryOf(::StartThumbnailsUseCase)
    factoryOf(::ReadWaveformUseCase)
    factoryOf(::FindBeatsUseCase)
    factoryOf(::ReadFreezePictureUseCase)
    factoryOf(::ReadClipFrameUseCase)
    factory { StartEditSessionUseCase(get(), get(), get(), get(), get(appScope)) }
    // One per process: it remembers where the memes made since the app opened came from (P6-16).
    singleOf(::MemeStarts)
    // Created at start-up so it clears last run's leftover media in the background before any import copies.
    single(createdAtStart = true) { LeftoverMediaCleaner(get(), get(), get(), get(), get(appScope)) }
    factoryOf(::ImportMediaUseCase)
    factoryOf(::RemoveBackgroundUseCase)
    factoryOf(::KeepPictureUseCase)
    factoryOf(::MakeHdUseCase)
    factoryOf(::SaveStickerUseCase)
    factoryOf(::ListStickersUseCase)
    factoryOf(::PlaceStickerUseCase)
    factoryOf(::DeleteStickerUseCase)
    // The Stickers sheet of both editors (P4-12a, L-29): My stickers with GIF and WebP, a picked file, and the packs that come with the app.
    factoryOf(::ListMyStickersUseCase)
    factoryOf(::ImportStickerFileUseCase)
    factoryOf(::ListCatalogStickerPacksUseCase)
    factoryOf(::CatalogStickerFileUseCase)
    factoryOf(::PlaceCatalogStickerUseCase)
    // Community stickers (L-33); the shelves themselves are bound in dataModule.
    factoryOf(::ShareStickerUseCase)
    // WhatsApp sticker packs (P2-09).
    factoryOf(::ListStickerPacksUseCase)
    factoryOf(::GetStickerPacksRowUseCase)
    factoryOf(::PrepareStickerPackUseCase)
    factoryOf(::DeleteStickerPackUseCase)
    factoryOf(::CheckPackInWhatsAppUseCase)
    factoryOf(::SaveGalleryProjectUseCase)
    factoryOf(::SaveGalleryPhotoProjectUseCase)
    // Drafts list (P1-14). The thumbnail writer and the delete with undo outlive every screen: singles in the app's scope.
    single { UpdateDraftThumbnailUseCase(get(), get(), get(), get(), get(appScope)) }
    single { DeleteDraftUseCase(get(), get(), get(), get(appScope)) }
    factoryOf(::RenameDraftUseCase)
    factoryOf(::DuplicateDraftUseCase)
    factoryOf(::SendDraftUseCase)
    factoryOf(::OpenDraftFileUseCase)
    factoryOf(::DescribeEditTimeUseCase)
    factoryOf(::ReadDraftThumbnailUseCase)
    factoryOf(::LoadStarterSoundsUseCase)
    factoryOf(::PrepareSoundUseCase)
    factoryOf(::PrepareMomentUseCase)
    factoryOf(::StartChatStoryUseCase)
    factoryOf(::FindHeadsUseCase)
    factoryOf(::FindFacesUseCase)
    factory { ReadShakeUseCase(get(), Dispatchers.Default) }
    factory { ReadEyesUseCase(get(), get(), Dispatchers.Default) }
    factoryOf(::WriteCaptionsUseCase)
    factoryOf(::PlaceWordsUseCase)
    factoryOf(::TranslateCaptionsUseCase)
    factoryOf(::ReadAloudUseCase)
    factoryOf(::OpenSoundPlayerUseCase)
    factoryOf(::LogSoundEventsUseCase)
    // Once per app session, so a single (P3-03).
    singleOf(::LowVolumeWarningUseCase)
    // The online sound catalog (P3-01); the Sounds screen (P3-02) and the picker (P3-05) use these.
    factoryOf(::ObserveSoundCategoriesUseCase)
    factoryOf(::RefreshSoundCategoriesUseCase)
    // Templates (P4-05a): the Templates tab and the Template screen call these only.
    factoryOf(::ObserveTemplateCategoriesUseCase)
    factoryOf(::RefreshTemplateCategoriesUseCase)
    factoryOf(::ObserveTemplateFeedUseCase)
    factoryOf(::LoadTemplateFeedPageUseCase)
    factoryOf(::ObserveTemplateUseCase)
    factoryOf(::RefreshTemplateUseCase)
    factoryOf(::OpenTemplatePreviewUseCase)
    // Slot fill and Open in editor (P4-05b). The fills outlive the screen: leaving a template and coming back restores them.
    single { TemplateFills(TemplateFillFiles { media -> get<MediaFiles>().delete(listOfNotNull(media.cachedCopyPath)) }) }
    factoryOf(::PrepareTemplateAssetsUseCase)
    factoryOf(::ReadSlotThumbnailUseCase)
    factoryOf(::OpenTemplateInEditorUseCase)
    factoryOf(::LogTemplateOpenUseCase)
    factoryOf(::SearchTemplatesUseCase)
    factoryOf(::LogTemplateWebSearchUseCase)
    factoryOf(::UseWebPictureUseCase)
    // Ready templates and "Make another like this" (L-25, L-26): what to change first waits here for the editor.
    singleOf(::QuickFills)
    singleOf(::ReadyTemplatePosters)
    factoryOf(::OpenReadyTemplateUseCase)
    factoryOf(::MakeAnotherUseCase)
    factoryOf(::ObserveSoundFeedUseCase)
    factoryOf(::LoadSoundFeedPageUseCase)
    factoryOf(::SearchSoundsUseCase)
    factoryOf(::GetSavedSoundIdsUseCase)
    // Favorites and recently used (P3-06): the Sounds screen shows and toggles them, the editor records a landing.
    factoryOf(::ObserveFavoriteSoundIdsUseCase)
    factoryOf(::ObserveFavoriteSoundsUseCase)
    factoryOf(::ObserveRecentSoundsUseCase)
    factoryOf(::ToggleFavoriteSoundUseCase)
    factoryOf(::RecordRecentSoundUseCase)
    factoryOf(::LoadWaveformUseCase)
    factoryOf(::SoundPictureUrlUseCase)
    // Downloads, the offline look and the removed-sound check (P3-04).
    factoryOf(::SoundsOnPhone)
    factoryOf(::ObserveRemovedSoundIdsUseCase)
    factoryOf(::CheckRemovedSoundsUseCase)
    factoryOf(::LoadSoundTitlesUseCase)
    factoryOf(::EditorSounds)
    // The voiceover tool (P3-08): the take's file, the route note, the microphone flag and the hand-check settings.
    factoryOf(::StartVoiceTakeUseCase)
    factoryOf(::DiscardVoiceTakeUseCase)
    factoryOf(::VoiceRouteUseCase)
    factoryOf(::MicrophoneAskedUseCase)
    factoryOf(::PlaceVoiceTakeUseCase)
    single { VoiceoverTuning(logOffsets = getProperty(HAND_CHECKS_PROPERTY, false)) }
    factoryOf(::EditorVoiceover)
    factoryOf(::ListenForPartsUseCase)
    factoryOf(::SaveShortClipsUseCase)
    factoryOf(::EditorShortClips)
    // A landed library sound gets its own file in the project's folder (P3-05); the previews' parts come as one bundle.
    factoryOf(::PlaceSoundInProjectUseCase)
    factoryOf(::SoundPreviewTools)
    // Report a sound (P3-10): the details sheet's Report pane sends through these; the reported ids come from the phone.
    factoryOf(::ObserveReportedSoundIdsUseCase)
    factoryOf(::ReportSoundUseCase)
    factoryOf(::ReportTemplateUseCase)
    factoryOf(::SoundReportTools)
    // "Hide this" next to Report (L-71).
    factoryOf(::HideCommunityItemUseCase)
    // My sounds (P3-07): the list, the import, rename, and delete with Undo (one delete waits at a time, in the app's scope).
    factoryOf(::ObserveMySoundsUseCase)
    factoryOf(::ImportMySoundUseCase)
    factoryOf(::RenameMySoundUseCase)
    factoryOf(::PrepareMySoundUseCase)
    factoryOf(::SearchMySoundsUseCase)
    single { DeleteMySoundUseCase(get(), get(), get(appScope)) }
    // Deletes unfinished conversions and the files of sounds deleted just before the app stopped; imports wait for it.
    single(createdAtStart = true) { LeftoverMySoundsCleaner(get(), get(), get(), get(appScope)) }
    factoryOf(::MySoundTools)
    // Sharing a My sound with everyone (L-22).
    factoryOf(::ShareSoundUseCase)
    // A finished meme becomes a template for everyone (L-27).
    factoryOf(::ObserveTemplateSharingUseCase)
    factoryOf(::MakeTemplateUseCase)
    factoryOf(::ShareTemplateUseCase)
    // The meme hub (L-73 to L-75).
    factoryOf(::HubOpenUseCase)
    factoryOf(::HubAgeUseCase)
    factoryOf(::BrowseHubUseCase)
    factoryOf(::HubReactionsUseCase)
    factoryOf(::HubCommentsUseCase)
    // One: it carries the meme being answered from its screen to the Post form.
    singleOf(::HubAnswering)
    factoryOf(::HubActionCases)
    factoryOf(::MakeHubVersionUseCase)
    factoryOf(::ShareHubPostUseCase)
    factoryOf(::MyHubPostsUseCase)
    // Signing in with Google before posting a meme or sharing a template (L-76).
    factoryOf(::SignInUseCase)
    factoryOf(::MyAccountUseCase)
    viewModelOf(::SignInViewModel)
    viewModelOf(::AccountViewModel)
    // The username and photo others see in the hub (L-77).
    factoryOf(::HubProfileUseCase)
    viewModelOf(::ProfileViewModel)
    factoryOf(::PostToHubUseCase)
    factoryOf(::ReadSquarePictureUseCase)
    factory { SoundShareTools(get(), get(), encodePng = get<ImageToolRenderer>()::encodePng) }
    // The library sound a Use is carrying to the next new video meme (P3-15); the import ViewModel owns one.
    factoryOf(::PendingMemeSound)
    // The caption fonts live with the interface fonts in the design system; the engine's renderer reads them (P1-10).
    single<CaptionFontSource> { CaptionFontSource(::readCaptionFontFile) }
    factoryOf(::PrepareCaptionsUseCase)
    factoryOf(::MeasureCaptionUseCase)
    factoryOf(::EditorCaptionRendering)
    // The one export at a time outlives every screen (the Exporting screen, the editor, the notification), so it's a
    // single in the app's scope (P1-12). Its state moves on the main thread.
    single { ExportVideoUseCase(get(), get(), get(), get(), get(), get(), get(appScope), Dispatchers.Main) }
    factoryOf(::GetExportCapabilitiesUseCase)
    factoryOf(::ExportSheetFactsUseCase)
    factoryOf(::ExportNotificationPermissionUseCase)
    factoryOf(::RecoverUnfinishedExportUseCase)
    factoryOf(::OpenResultPlayerUseCase)
    factoryOf(::LoadTeleprompterUseCase)
    factoryOf(::SaveTeleprompterUseCase)
    factoryOf(::DiscardTakeUseCase)
    viewModelOf(::CameraViewModel)
    factoryOf(::ListShareOptionsUseCase)
    factoryOf(::ShareToTargetUseCase)
    factoryOf(::ShowQualityTipUseCase)
    factory { ManageLooksUseCase(get(), get(), Dispatchers.Default) }
    factoryOf(::SaveToGalleryUseCase)
    factoryOf(::EditorExport)
    // Video background removal (P4-13): the use case and the analytics, handed to the editor together.
    factoryOf(::VideoCutOutUseCase)
    factoryOf(::EditorCutOut)
    factoryOf(::StickerSheetUseCases)
    // The photo export (P2-08) outlives the sheet too: a single in the app's scope, like the video's.
    single { ExportPhotoUseCase(get(), get(), get(), get(), get(), get(), get(), get(), get(appScope), Dispatchers.Main) }
    factoryOf(::PhotoExportSheetFactsUseCase)
    // Make it a video meme (P2-10) and its one-time note.
    factoryOf(::MakeVideoMemeUseCase)
    factoryOf(::VideoMemeNoteUseCase)
    viewModelOf(::HomeViewModel)
    viewModelOf(::UpdateGateViewModel)
    viewModelOf(::AboutViewModel)
    viewModelOf(::TemplatesViewModel)
    viewModelOf(::HomeTemplatesViewModel)
    viewModelOf(::BrowseViewModel)
    viewModel { (templateId: String) ->
        TemplateViewModel(
            templateId = templateId,
            observeTemplate = get(),
            refreshTemplate = get(),
            openPreview = get(),
            importMedia = get(),
            fills = get(),
            prepareAssets = get(),
            readThumbnail = get(),
            openInEditor = get(),
            report = get(),
            hide = get(),
        )
    }
    viewModelOf(::HomeHubViewModel)
    viewModelOf(::HubFeedViewModel)
    viewModelOf(::MyHubViewModel)
    viewModel { (postId: String) -> HubPostViewModel(postId, get(), get(), get(), get(), get()) }
    viewModel { (projectId: String) -> PostToHubViewModel(projectId, get(), get(), decodeDispatcher = Dispatchers.Default) }
    viewModel { (projectId: String) -> ShareTemplateViewModel(projectId, get(), get(), decodeDispatcher = Dispatchers.Default) }
    viewModelOf(::RegionSheetViewModel)
    singleOf(::SoundsTabExit)
    // The last tab the editor's sound picker showed this run (P3-05).
    singleOf(::SoundPickerMemory)
    viewModel { soundsViewModel(SoundsMode.LIBRARY) }
    // The editor's picker is its own instance of the same lists (P3-05).
    viewModel(SOUND_PICKER) { soundsViewModel(SoundsMode.PICKER) }
    // Home's trending row is a third one (P3-14).
    viewModel(HOME_SOUNDS) { soundsViewModel(SoundsMode.HOME) }
    viewModelOf(::ExportViewModel)
    viewModelOf(::PhotoExportedViewModel)
    factoryOf(::MakeThumbnailUseCase)
    viewModelOf(::ThumbnailViewModel)
    viewModelOf(::StickerPackViewModel)
    viewModelOf(::MediaImportViewModel)
    viewModelOf(::PhotoMemeImportViewModel)
    viewModel { DraftsViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), decodeDispatcher = Dispatchers.Default) }
    viewModel { params ->
        PhotoEditorViewModel(
            projectId = params.get(),
            newBlank = params.get(),
            openPhotoDraft = get(),
            createPhotoProject = get(),
            startEditSession = get(),
            updateDraftThumbnail = get(),
            importMedia = get(),
            prepareCaptions = get(),
            measureCaption = get(),
            removeBackground = get(),
            keepPicture = get(),
            analytics = get(),
            saveSticker = get(),
            manageLooks = get(),
            stickerUseCases = get(),
            getStickerPacksRow = get(),
            exportPhoto = get(),
            exportFacts = get(),
            removeWatermark = get(),
            makeVideoMeme = get(),
            quickFills = get(),
            findHeads = get(),
            findFaces = get(),
            hiddenTools = get(),
        )
    }
    viewModel { params ->
        VideoEditorViewModel(
            projectId = params.get(),
            openVideoDraft = get(),
            startEditSession = get(),
            startPreview = get(),
            startThumbnails = get(),
            manageLooks = get(),
            readWaveform = get(),
            readFreezePicture = get(),
            readClipFrame = get(),
            sounds = get(),
            voiceover = get(),
            captionRendering = get(),
            export = get(),
            cutOutUseCases = get(),
            stickerUseCases = get(),
            importMedia = get(),
            updateDraftThumbnail = get(),
            videoMemeNote = get(),
            decodeDispatcher = Dispatchers.Default,
            // Bound only in builds with hand checks (handCheckModule).
            debugEdit = getOrNull(),
            quickFills = get(),
            findHeads = get(),
            readShake = get(),
            readEyes = get(),
            writeCaptions = get(),
            placeWords = get(),
            translateCaptions = get(),
            readAloudTools = EditorReadAloud(get(), get()),
            shortClipTools = get(),
            hiddenTools = get(),
        )
    }
}

private const val HAND_CHECK_TEMPLATE_CACHE_BYTES = 24L * 1024 * 1024

// Debug and benchmark builds: the editor's test edit for the P1-07 hand checks (TECHNICAL_DESIGN → Debug hand checks),
// the import's save that can be made to fail once for the P1-02 N2 check, and the editor saves' change log for the
// P1-16 Replace check. Loaded after appModule, so its SaveGalleryProjectUseCase and StartEditSessionUseCase replace
// the plain ones.
private val handCheckModule = module {
    single<EditorDebugEdit> { DebugEdits.shortenLastClip }
    // Templates that show while the catalog has no rows (P4-05a): the three original fixtures of P4-05b, their files bundled in the debug app.
    single<TemplateFixtures> { DebugTemplateFixtures(templateFixtureFiles()) }
    // The downloaded template files are trimmed at 24 MB instead of 500 MB, so a few real templates show the trim (L-10 hand check).
    single { TemplateAssetRules(cacheLimitBytes = HAND_CHECK_TEMPLATE_CACHE_BYTES) }
    factory { RemoveBackgroundUseCase(BgRemoveFailure.around(get()), get()) }
    factory { SaveGalleryProjectUseCase(SaveProjectUseCase(ImportSaveFailure.around(get()), get()), get(), get(), get(), get(), get(), get()) }
    factory { StartEditSessionUseCase(SaveProjectUseCase(EditorSaveDiffLog.around(get(), get()), get()), get(), get(), get(), get(appScope)) }
}

/**
 * Called once per process: from the Android Application and from the iOS App init. [handChecks] turns on the
 * hand-check hooks (Android debug and benchmark builds).
 */
fun initKoin(handChecks: Boolean = false, platformSetup: KoinAppDeclaration = {}) {
    startKoin {
        platformSetup()
        properties(mapOf(HAND_CHECKS_PROPERTY to handChecks))
        modules(platformServicesModule, databaseDriverModule, settingsModule, dataModule, videoEngineModule, photoEngineModule, segmentationEngineModule, appModule)
        if (handChecks) modules(handCheckModule)
    }
}

private fun org.koin.core.scope.Scope.soundsViewModel(mode: SoundsMode) = SoundsViewModel(
    observeCategories = get(),
    refreshCategories = get(),
    observeFeed = get(),
    loadFeedPage = get(),
    searchSounds = get(),
    observeRegion = get(),
    getSavedSoundIds = get(),
    observeFavoriteIds = get(),
    observeFavorites = get(),
    observeRecents = get(),
    toggleFavorite = get(),
    previewTools = get(),
    onPhone = get(),
    observeRemovedIds = get(),
    checkRemoved = get(),
    reportTools = get(),
    mineTools = get(),
    shareTools = get(),
    tabExit = get(),
    mode = mode,
    pickerMemory = get(),
)
