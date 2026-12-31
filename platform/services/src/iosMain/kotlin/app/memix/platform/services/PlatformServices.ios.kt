package app.memix.platform.services

import app.memix.core.domain.Analytics
import app.memix.core.domain.AppConfig
import app.memix.core.domain.account.GoogleSignIn
import app.memix.core.domain.credits.LicenseNotices
import app.memix.core.domain.DeviceRegion
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.consent.TrackingPermission
import app.memix.core.domain.drafts.AppFilePlaces
import app.memix.core.domain.drafts.LocalCalendar
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.photo.PictureClipboard
import app.memix.core.domain.region.AppLanguageSwitch
import app.memix.core.domain.share.Sharer
import app.memix.core.domain.sound.NetworkStatus
import app.memix.core.domain.translate.TextTranslator
import app.memix.core.domain.sound.SoundLibrary
import app.memix.core.domain.sticker.CatalogStickerSource
import app.memix.core.domain.template.ReadyTemplates
import app.memix.core.domain.stickerpack.WhatsAppStickers
import app.memix.core.domain.video.AppExitReasons
import app.memix.core.domain.video.ExportForeground
import app.memix.core.model.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.dsl.module
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSLocaleLanguageCode
import platform.Foundation.currentLocale
import platform.Foundation.preferredLanguages

actual val platformServicesModule = module {
    single<DeviceRegion> { IosDeviceRegion() }
    single<AppLanguageSwitch> { IosAppLanguageSwitch() }
    // Firebase, UMP and Google Mobile Ads are Swift packages: the app target hands their bridges over in IosNativeServices before Koin starts
    // (IosNativeBridges.kt). A slot left null (no GoogleService-Info.plist, CI) makes that service do nothing.
    single<Logger> { IosLogger(IosNativeServices.crashReporter) }
    single<AppConfig> { IosAppConfig(IosNativeServices.remoteConfig) }
    single<Analytics> { IosAnalytics(IosNativeServices.analytics) }
    single<TrackingPermission> { IosTrackingPermission() }
    single<AdsConsent> { IosAdsConsent(IosNativeServices.consent) }
    single<Ads> { IosAds(IosNativeServices.ads, get(), get(), get()) }
    single<MediaFiles> { IosMediaFiles(Dispatchers.Default, get()) }
    single<AppFilePlaces> { IosFilePlaces }
    single<MediaInspector> { IosMediaInspector(Dispatchers.Default) }
    single<SoundLibrary> { BundledSoundLibrary(get(), get(), Dispatchers.Default) }
    single<ReadyTemplates> { BundledTemplates(get(), get(), get(), get(), get(), Dispatchers.Default) }
    single<CatalogStickerSource> { BundledStickers(get(), get(), Dispatchers.Default) }
    single<ExportForeground> { IosExportForeground(get()) }
    single<Sharer> { IosSharer() }
    single<PictureClipboard> { IosPictureClipboard() }
    single<AppExitReasons> { NoAppExitReasons() }
    single<LocalCalendar> { IosLocalCalendar() }
    single<NetworkStatus> { IosNetworkStatus() }
    single<TextTranslator> { IosTextTranslator(IosNativeServices.translation) }
    single<WhatsAppStickers> { IosWhatsAppStickers() }
    single<GoogleSignIn> { IosGoogleSignIn() }
    single<LicenseNotices> { iosLicenseNotices(get()) }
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

private class NoAppExitReasons : AppExitReasons {
    override suspend fun lastRunStoppedByUser(): Boolean? = null
}
