package app.memix.feature.home

import androidx.compose.runtime.Immutable

/** The About sheet's privacy row (spec P5-01): Google's form where consent applies, else the usage statistics switch. */
sealed interface PrivacyRowUi {
    /** [opening] is true once the form has taken over 300 ms to appear: the subtitle says "Opening…" and taps are ignored. */
    data class Choices(val opening: Boolean = false) : PrivacyRowUi

    data class Switch(val on: Boolean) : PrivacyRowUi

    /** A US-state message: Google's form and the switch, both rows (P5-04). */
    data class ChoicesAndSwitch(val opening: Boolean = false, val on: Boolean) : PrivacyRowUi
}

/** The one-line messages the sheet shows for a few seconds. */
enum class AboutToast { PrivacyChoicesFailed, LinkFailed }

/**
 * The About sheet. [privacyPolicyUrl] is null until a policy is published (the row is then not drawn). [versionLabel] is
 * "1.0.0 (123)". The fields below [visible] keep their last content while the sheet slides away.
 */
@Immutable
data class AboutUiState(
    val visible: Boolean = false,
    val privacy: PrivacyRowUi = PrivacyRowUi.Choices(),
    val privacyPolicyUrl: String? = null,
    val versionLabel: String = "",
    /** iOS only (P7-08a2): the "Ad tracking" row that opens the phone's Settings. It reads no tracking status; Settings shows the truth. */
    val showsAdTracking: Boolean = false,
    /** The user posted or laughed in the meme hub from this phone (L-73). */
    val showsMyMemes: Boolean = false,
    /** The address of the Google account somebody signed in with (L-76); null while nobody is. */
    val accountEmail: String? = null,
    val toast: AboutToast? = null,
)

sealed interface AboutIntent {
    /** From Home's About button. */
    data object Open : AboutIntent

    /** Close, a scrim tap, a drag down, back and Escape. */
    data object Dismiss : AboutIntent
    data class SetUsageStatistics(val enabled: Boolean) : AboutIntent
    data object OpenPrivacyChoices : AboutIntent

    /** The iOS "Ad tracking" row. */
    data object OpenAdTrackingSettings : AboutIntent

    /** The phone had nothing to open the privacy policy link with. */
    data object PolicyLinkFailed : AboutIntent
    data object ToastShown : AboutIntent
}
