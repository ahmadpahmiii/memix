package app.memix.core.domain.region

/** Opens Memix's page in the phone's settings, where the language is changed on iOS (Region sheet's Language row). Main thread. */
class OpenLanguageSettingsUseCase(private val languageSwitch: AppLanguageSwitch) {
    operator fun invoke() = languageSwitch.openSystemSettings()
}
