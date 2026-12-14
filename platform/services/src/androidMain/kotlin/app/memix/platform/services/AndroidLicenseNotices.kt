package app.memix.platform.services

import android.content.Context
import app.memix.core.domain.Logger
import app.memix.core.domain.credits.LicenseNotices

private const val SOFTWARE_RAW_NAME = "aboutlibraries"
private const val BUNDLED_ASSET = "credits/bundled_notices.json"

/** Reads the build's two license files: the AboutLibraries raw resource and the generated asset (see [NoticeBook]). */
internal fun androidLicenseNotices(context: Context, logger: Logger): LicenseNotices = NoticeBook(
    softwareJson = {
        // By name, because the resource belongs to the app module, which this one cannot see. The app keeps it from shrinking (res/raw/keep.xml).
        val id = context.resources.getIdentifier(SOFTWARE_RAW_NAME, "raw", context.packageName)
        if (id == 0) null else context.resources.openRawResource(id).use { it.readBytes().decodeToString() }
    },
    bundledJson = { runCatching { context.assets.open(BUNDLED_ASSET).use { it.readBytes().decodeToString() } }.getOrNull() },
    logger = logger,
)
