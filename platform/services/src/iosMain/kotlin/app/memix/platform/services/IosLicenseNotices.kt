package app.memix.platform.services

import app.memix.core.domain.Logger
import app.memix.core.domain.credits.LicenseNotices
import memix.platform.services.generated.resources.Res

private const val BUNDLED_RESOURCE = "files/credits/bundled_notices.json"
private const val SOFTWARE_RESOURCE = "files/credits/aboutlibraries.json"

/**
 * The Credits lists on iOS, from the app's resources. Fonts come from the same manifest and generator as Android (`generateIosBundledNotices`, one
 * source of truth). The Open-source software list needs an AboutLibraries export of the iOS dependencies, `files/credits/aboutlibraries.json`, which
 * does not exist yet (P7-08b step in TECHNICAL_DESIGN, iOS platform services); until it does, that list is empty and logs once, as an unreadable file does.
 */
internal fun iosLicenseNotices(logger: Logger): LicenseNotices = NoticeBook(
    softwareJson = { readResource(SOFTWARE_RESOURCE) },
    bundledJson = { readResource(BUNDLED_RESOURCE) },
    logger = logger,
)

private suspend fun readResource(path: String): String? = try {
    Res.readBytes(path).decodeToString()
} catch (e: Exception) {
    null
}
