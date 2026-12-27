package app.memix.core.data.settings

import app.memix.core.domain.share.QualityTipPreferences
import app.memix.core.domain.share.ShareTarget
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** [QualityTipPreferences] in the app's key-value settings. Every call runs on [ioDispatcher]. */
internal class SettingsQualityTipPreferences(
    private val settings: Settings,
    private val ioDispatcher: CoroutineDispatcher,
) : QualityTipPreferences {
    override suspend fun tipShown(target: ShareTarget): Boolean = withContext(ioDispatcher) { settings.getBoolean(keyOf(target), false) }

    override suspend fun markTipShown(target: ShareTarget) = withContext(ioDispatcher) { settings.putBoolean(keyOf(target), true) }

    // Saved on phones: never rename it.
    private fun keyOf(target: ShareTarget) = "share.qualityTipShown.${target.analyticsValue}"
}
