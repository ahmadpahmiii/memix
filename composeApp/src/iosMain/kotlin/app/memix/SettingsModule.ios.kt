package app.memix

import app.memix.core.data.AccountSettings
import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import com.russhwolf.settings.NSUserDefaultsSettings
import com.russhwolf.settings.Settings
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.dsl.module
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSUserDefaults
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService

@OptIn(ExperimentalSettingsImplementation::class, ExperimentalSettingsApi::class, ExperimentalForeignApi::class)
internal actual val settingsModule = module {
    single<Settings> { NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults) }
    // "This device only": the session stays out of every backup, like on Android.
    single<Settings>(AccountSettings) {
        KeychainSettings(kSecAttrService to CFBridgingRetain("app.memix.account"), kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
    }
}
