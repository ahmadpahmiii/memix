package app.memix.core.data.settings

import app.memix.core.domain.consent.UsageStatistics
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * [UsageStatistics] in the app's key-value settings (P5-01). Read once by [load] on [ioDispatcher], so building it costs the main
 * thread nothing; a change is written at once. On by default. A change made before [load] finishes is not overwritten by it.
 */
internal class SettingsUsageStatistics(private val settings: Settings, private val ioDispatcher: CoroutineDispatcher) : UsageStatistics {
    private val state = MutableStateFlow(true)

    override val enabled: StateFlow<Boolean> = state.asStateFlow()

    override suspend fun load() {
        val saved = withContext(ioDispatcher) { settings.getBoolean(KEY, true) }
        // compareAndSet keeps a person's tap that landed first (the default is the only value load may replace).
        state.compareAndSet(true, saved)
    }

    override fun setEnabled(enabled: Boolean) {
        state.value = enabled
        settings.putBoolean(KEY, enabled)
    }

    // Saved on phones: never rename it.
    private companion object {
        const val KEY = "privacy.usageStatistics"
    }
}
