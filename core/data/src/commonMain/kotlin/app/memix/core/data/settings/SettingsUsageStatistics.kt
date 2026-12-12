package app.memix.core.data.settings

import app.memix.core.domain.consent.UsageStatistics
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [UsageStatistics] in the app's key-value settings (P5-01). Read once at construction (a boolean from the settings file,
 * the same cost as the other preferences' first read); a change is written at once. On by default.
 */
internal class SettingsUsageStatistics(private val settings: Settings) : UsageStatistics {
    private val state = MutableStateFlow(settings.getBoolean(KEY, true))

    override val enabled: StateFlow<Boolean> = state.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        state.value = enabled
        settings.putBoolean(KEY, enabled)
    }

    // Saved on phones: never rename it.
    private companion object {
        const val KEY = "privacy.usageStatistics"
    }
}
