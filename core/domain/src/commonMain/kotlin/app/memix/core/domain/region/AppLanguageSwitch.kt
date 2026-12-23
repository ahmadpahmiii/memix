package app.memix.core.domain.region

import app.memix.core.model.AppLanguage
import kotlinx.coroutines.flow.StateFlow

/** The language Memix shows, and the phone's own. Implemented in :platform:services; the platform switches the strings. */
interface AppLanguageSwitch {
    /** The language the app shows now: the per-app choice, else the phone's, else English when that is not one of the five. */
    val current: StateFlow<AppLanguage>

    /** True where Memix can switch its own language at runtime (every Android version); the Region sheet then shows the language tiles. */
    val canChange: Boolean

    /**
     * True where the language is changed only in the phone's own settings page for Memix (iOS, Settings → Memix → Language, spec P7
     * iOS adaptations → Language). The Region sheet then shows one row that calls [openSystemSettings] instead of the tiles.
     */
    val changesInSystemSettings: Boolean get() = false

    /** The phone's own language subtag ("fr"), whatever the app shows; null when the phone has none. */
    fun phoneLanguageCode(): String?

    /** Name of the language with [code] written in the app's current language ("French"). */
    fun languageName(code: String): String

    /**
     * Makes the app show [language]. [current] changes at once; on Android the screen is recreated (when it is not already in that language) so every string redraws.
     * Does nothing when [canChange] is false. Call from the main thread.
     */
    fun apply(language: AppLanguage)

    /** Opens Memix's page in the phone's settings, where the language is changed. Does nothing unless [changesInSystemSettings]. Call from the main thread. */
    fun openSystemSettings() = Unit
}
