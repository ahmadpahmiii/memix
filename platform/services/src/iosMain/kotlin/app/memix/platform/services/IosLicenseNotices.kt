package app.memix.platform.services

import app.memix.core.domain.Logger
import app.memix.core.domain.credits.LicenseNotices
import memix.platform.services.generated.resources.Res

private const val BUNDLED_RESOURCE = "files/credits/bundled_notices.json"
private const val SOFTWARE_RESOURCE = "files/credits/aboutlibraries.json"
private const val SWIFT_PACKAGES_RESOURCE = "files/credits/swift_packages.json"

/**
 * The Credits lists on iOS, from the app's resources, both made at build time from the Android build's own sources (one source of truth):
 * Fonts and bundled assets from the manifest (`generateIosBundledNotices`), Open-source software from the AboutLibraries export with the Android-only
 * groups left out (`generateIosAboutLibraries`), plus the Swift packages (Firebase, Google Mobile Ads, UMP and their libraries) from `iosApp/license-config` (`generateIosSwiftPackageNotices`). A file that can't be read gives an empty list and a log line.
 */
internal fun iosLicenseNotices(logger: Logger): LicenseNotices = NoticeBook(
    softwareJson = { readResource(SOFTWARE_RESOURCE) },
    bundledJson = { readResource(BUNDLED_RESOURCE) },
    logger = logger,
    swiftPackagesJson = { readResource(SWIFT_PACKAGES_RESOURCE) },
)

private suspend fun readResource(path: String): String? = try {
    Res.readBytes(path).decodeToString()
} catch (e: Exception) {
    null
}
