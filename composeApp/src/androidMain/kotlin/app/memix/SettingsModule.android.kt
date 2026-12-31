package app.memix

import android.content.Context
import app.memix.core.data.AccountSettings
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

// SharedPreferences loads its file on the first read, which :core:data runs off the main thread.
internal actual val settingsModule = module {
    single<Settings> { SharedPreferencesSettings(androidContext().getSharedPreferences(SETTINGS_FILE, Context.MODE_PRIVATE)) }
    single<Settings>(AccountSettings) { SharedPreferencesSettings(androidContext().getSharedPreferences(ACCOUNT_FILE, Context.MODE_PRIVATE)) }
}

private const val SETTINGS_FILE = "memix_settings"

// Named in res/xml/backup_rules.xml and data_extraction_rules.xml, which keep it on this phone.
private const val ACCOUNT_FILE = "memix_account"
