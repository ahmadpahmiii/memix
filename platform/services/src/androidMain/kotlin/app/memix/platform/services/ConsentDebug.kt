package app.memix.platform.services

import android.content.Context
import android.provider.Settings
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentDebugSettings.DebugGeography
import com.google.android.ump.UserMessagingPlatform
import java.security.MessageDigest

/**
 * Hand-check hooks for the consent flow (P5-01). The composition root arms them in debug and benchmark builds only
 * (`--es memix.consentGeography eea|not_eea|regulated_us|other|off`, `--ez memix.consentReset true` on MainActivity); a
 * release build never calls [arm], so the SDK always sees the phone's real region there.
 *
 * The geography is kept in the app's own preferences, so a launch from the launcher icon keeps it until `off`.
 * Steps: docs/qa/phase-5/engineer-hand-checks.md → P5-01.
 */
object ConsentDebug {
    @Volatile private var armed = false

    fun arm(context: Context, geography: String?, reset: Boolean) {
        armed = true
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (geography != null) preferences.edit().putString(GEOGRAPHY_KEY, geography).apply()
        // The saved answer is cleared before anything reads it: the gate is built later, from the app's first composition.
        if (reset) UserMessagingPlatform.getConsentInformation(context).reset()
    }

    /** The debug settings for one `requestConsentInfoUpdate` call, or null when the hooks are off or the geography is `off`. */
    internal fun settings(context: Context): ConsentDebugSettings? {
        if (!armed) return null
        val geography = when (context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(GEOGRAPHY_KEY, null)) {
            "eea" -> DebugGeography.DEBUG_GEOGRAPHY_EEA
            "not_eea" -> DebugGeography.DEBUG_GEOGRAPHY_NOT_EEA
            "regulated_us" -> DebugGeography.DEBUG_GEOGRAPHY_REGULATED_US_STATE
            "other" -> DebugGeography.DEBUG_GEOGRAPHY_OTHER
            else -> return null
        }
        val builder = ConsentDebugSettings.Builder(context).setDebugGeography(geography)
        // The SDK names a phone by the MD5 of its Android id, and an emulator by the MD5 of "emulator" (read from the UMP 4.0.0
        // bytecode): both are added, so no logcat copy-paste is needed.
        deviceHashes(context).forEach(builder::addTestDeviceHashedId)
        return builder.build()
    }

    private fun deviceHashes(context: Context): List<String> {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        return listOf(androidId, EMULATOR_NAME).map(::md5Upper)
    }

    private fun md5Upper(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02X".format(it) }

    private const val PREFERENCES = "memix_consent_debug"
    private const val GEOGRAPHY_KEY = "geography"
    private const val EMULATOR_NAME = "emulator"
}
