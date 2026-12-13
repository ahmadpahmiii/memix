package app.memix.core.data.settings

import app.memix.core.domain.ads.InterstitialHistory
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** [InterstitialHistory] in the app's key-value settings; the first read loads the file, so every call runs on [ioDispatcher]. */
internal class SettingsInterstitialHistory(
    private val settings: Settings,
    private val ioDispatcher: CoroutineDispatcher,
) : InterstitialHistory {
    override suspend fun lastShownAtExport(): Int = withContext(ioDispatcher) { settings.getInt(LAST_SHOWN_AT_EXPORT, 0) }

    override suspend fun markShownAt(finishedExports: Int) = withContext(ioDispatcher) { settings.putInt(LAST_SHOWN_AT_EXPORT, finishedExports) }

    override suspend fun clear() = withContext(ioDispatcher) { settings.remove(LAST_SHOWN_AT_EXPORT) }

    // Saved on phones: never rename.
    private companion object {
        const val LAST_SHOWN_AT_EXPORT = "ads.interstitialLastShownAtExport"
    }
}
