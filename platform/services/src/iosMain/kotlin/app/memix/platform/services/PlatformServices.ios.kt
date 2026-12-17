package app.memix.platform.services

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppConfig
import app.memix.core.domain.credits.LicenseNotices
import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.credits.NoticeSummary
import app.memix.core.model.credits.NoticeText
import app.memix.core.domain.ads.InterstitialRules
import app.memix.core.domain.DeviceRegion
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.consent.ConsentState
import app.memix.core.domain.consent.ConsentStatus
import app.memix.core.domain.consent.FormEnd
import app.memix.core.domain.consent.PrivacyOptionsRequirement
import app.memix.core.domain.consent.RewardedOutcome
import app.memix.core.domain.Outcome
import app.memix.core.domain.drafts.LocalCalendar
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.photo.PictureClipboard
import app.memix.core.domain.region.AppLanguageSwitch
import app.memix.core.domain.share.ShareOption
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.Sharer
import app.memix.core.domain.sound.MediaVolume
import app.memix.core.domain.sound.NetworkStatus
import app.memix.core.domain.sound.SoundLibrary
import app.memix.core.domain.stickerpack.WhatsAppStickers
import app.memix.core.domain.video.AppExitReasons
import app.memix.core.domain.video.ExportControls
import app.memix.core.domain.video.ExportForeground
import app.memix.core.domain.video.ExportNotice
import app.memix.core.model.AppLanguage
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.koin.dsl.module
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSLocaleLanguageCode
import platform.Foundation.currentLocale
import platform.Foundation.preferredLanguages

actual val platformServicesModule = module {
    single<DeviceRegion> { IosDeviceRegion() }
    single<AppLanguageSwitch> { IosAppLanguageSwitch() }
    single<Logger> { IosLogger() }
    single<AppConfig> { DefaultAppConfig() }
    single<Analytics> { NoAnalytics() }
    single<AdsConsent> { NoAdsConsent() }
    single<Ads> { NoAds() }
    single<MediaFiles> { NoMediaFiles() }
    single<MediaInspector> { NoMediaInspector() }
    single<SoundLibrary> { BundledSoundLibrary(get(), get(), Dispatchers.Default) }
    single<ExportForeground> { NoExportForeground() }
    single<Sharer> { NoSharer() }
    single<PictureClipboard> { NoPictureClipboard() }
    single<AppExitReasons> { NoAppExitReasons() }
    single<LocalCalendar> { IosLocalCalendar() }
    single<MediaVolume> { NoMediaVolume() }
    single<NetworkStatus> { NoNetworkStatus() }
    single<WhatsAppStickers> { NoWhatsAppStickers() }
    single<LicenseNotices> { NoLicenseNotices() }
}

// TODO(P7-08): write the Fonts and Open-source software lists for iOS. The Android build writes them from its own classpath; the iOS
// build needs the same AboutLibraries export for the iOS targets and the same bundled-notices file (NoticeBook already reads both formats).
private class NoLicenseNotices : LicenseNotices {
    override suspend fun list(kind: NoticeKind): List<NoticeSummary> = emptyList()

    override suspend fun text(kind: NoticeKind, id: String): NoticeText? = null
}

// iOS keeps the system region in currentLocale even when the app has its own language.
private class IosDeviceRegion : DeviceRegion {
    override fun regionCode(): String? = NSLocale.currentLocale.objectForKey(NSLocaleCountryCode) as? String

    override fun displayName(regionCode: String, language: AppLanguage): String =
        NSLocale(localeIdentifier = language.code).displayNameForKey(NSLocaleCountryCode, regionCode) ?: regionCode
}

// iOS changes one app's language in Settings -> Memix -> Language (listed by CFBundleLocalizations), and relaunches the app. Compose
// resources read NSLocale.preferredLanguages, which carries that choice, so strings follow with no code; the Region sheet shows one
// row that opens the Settings page instead of the language tiles.
private class IosAppLanguageSwitch : AppLanguageSwitch {
    private val phoneTag = NSLocale.preferredLanguages.firstOrNull() as? String
    private val phoneLanguage = AppLanguage.languageSubtag(phoneTag)

    override val current: StateFlow<AppLanguage> = MutableStateFlow(AppLanguage.fromTag(phoneTag) ?: AppLanguage.Default)
    override val canChange: Boolean = false
    override val changesInSystemSettings: Boolean = true

    override fun phoneLanguageCode(): String? = phoneLanguage

    override fun languageName(code: String): String =
        NSLocale(localeIdentifier = current.value.code).displayNameForKey(NSLocaleLanguageCode, code) ?: code

    override fun apply(language: AppLanguage) = Unit

    override fun openSystemSettings() = openAppSettings()
}

// TODO(P7-08): Crashlytics breadcrumbs and non-fatals on iOS.
private class IosLogger : Logger {
    override fun debug(tag: String, message: String) {
        println("D/$tag: $message")
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        println("E/$tag: $message${throwable?.let { "\n" + it.stackTraceToString() }.orEmpty()}")
    }
}

// TODO(P7-08): Firebase Remote Config on iOS; until then iOS uses the defaults.
private class DefaultAppConfig : AppConfig {
    override suspend fun refresh(): Outcome<Unit> = Outcome.Success(Unit)
    override val mediaBaseUrl: String = ""
    override val privacyPolicyUrl: String = ""
    override val versionLabel: String = ""
    override val rewardedAdUnitId: String = ""
    override val interstitialAdUnitId: String = ""
    // TODO(P7-08): Remote Config on iOS; until then the in-app default.
    override val interstitialRules: InterstitialRules = InterstitialRules.Default

    // TODO(P7-08): read the Supabase settings from the iOS build configuration; until then the catalog serves from the phone only.
    override val supabaseUrl: String = ""
    override val supabasePublishableKey: String = ""
}

// TODO(P7-08): Firebase Analytics on iOS; until then nothing is logged.
private class NoAnalytics : Analytics {
    override fun log(event: AnalyticsEvent) = Unit

    override fun setCollectionEnabled(enabled: Boolean) = Unit
}

// TODO(P7-08): AdMob with UMP and the tracking prompt on iOS. Until then iOS reports "no consent region" so the About sheet shows the
// statistics switch, and never starts an ad SDK.
private class NoAdsConsent : AdsConsent {
    override val state: StateFlow<ConsentState> = MutableStateFlow(ConsentState(ConsentStatus.NotRequired, canRequestAds = false, PrivacyOptionsRequirement.NotRequired))

    override suspend fun loadSavedAnswer() = Unit

    override suspend fun updateInfo(): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun loadForm(): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun showLoadedForm(): Outcome<FormEnd> = Outcome.Success(FormEnd.Closed)

    override suspend fun showFormIfRequired(): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun showPrivacyOptions(): Outcome<Unit> = Outcome.Success(Unit)
}

// TODO(P7-08): Google Mobile Ads on iOS.
private class NoAds : Ads {
    override suspend fun initialize() = Unit

    override suspend fun preloadInterstitial() = Unit

    override suspend fun showInterstitial(): Boolean = false

    override suspend fun preloadRewarded() = Unit

    override suspend fun awaitRewardedAd(loadWait: Duration): Boolean = false

    override suspend fun showRewarded(onRewardEarned: () -> Unit): RewardedOutcome = RewardedOutcome.NoFill
}

// TODO(P7-05): iOS exports run as a background task (beginBackgroundTask). Until then nothing exports on iOS.
private class NoExportForeground : ExportForeground {
    override fun start(controls: ExportControls): Boolean = false

    override fun showProgress(percent: Int, secondsLeft: Long?) = Unit

    override fun finish(notice: ExportNotice?) = Unit
}

// TODO(P7-09): UIActivityViewController.
private class NoSharer : Sharer {
    override suspend fun installedTargets(mimeType: String, iconSizePx: Int): List<ShareOption> = emptyList()

    override suspend fun open(target: ShareTarget, file: SharedFile, chooserTitle: String): Boolean = false
}

// TODO(P7-09): UIPasteboard with the picture as an image.
private class NoPictureClipboard : PictureClipboard {
    override val confirmsCopyItself: Boolean = false

    override fun copyPicture(path: String, mimeType: String): Boolean = false
}

private class NoAppExitReasons : AppExitReasons {
    override suspend fun lastRunStoppedByUser(): Boolean? = null
}

// TODO(P7-08): AVAudioSession.outputVolume. Until then iOS never warns; nothing on iOS plays previews before P7-03.
private class NoMediaVolume : MediaVolume {
    override fun isSilent(): Boolean = false
}

// TODO(P7-08): NWPathMonitor. Until then iOS always counts as online and a failed download shows its own Failed look.
private class NoNetworkStatus : NetworkStatus {
    override fun observeOnline(): Flow<Boolean> = flowOf(true)
}
