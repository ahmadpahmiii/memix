package app.memix.core.domain.consent

/** What the consent SDK says about this person's region and answer (UMP `ConsentStatus`). */
enum class ConsentStatus {
    /** Not asked yet, or the last ask failed and nothing is saved from an earlier run. */
    Unknown,

    /** Outside the EEA, UK and Switzerland: no form is needed. */
    NotRequired,

    /** In a consent region and no valid answer: the form must be shown before ads. */
    Required,

    /** In a consent region and answered. */
    Obtained,
    ;

    /** True once the region is known and, inside a consent region, answered: nothing more can change before the next ask. */
    val isAnswered: Boolean get() = this == NotRequired || this == Obtained
}

/** Whether the SDK wants a "Privacy choices" entry point in the app (UMP `PrivacyOptionsRequirementStatus`). */
enum class PrivacyOptionsRequirement { Unknown, NotRequired, Required }

/** The consent SDK's current answer. [canRequestAds] is the only gate for any ad request, whatever the status says. */
data class ConsentState(
    val status: ConsentStatus,
    val canRequestAds: Boolean,
    val privacyOptions: PrivacyOptionsRequirement,
    /**
     * The IAB TCF keys the form left (P5-04): [TcfChoices.gdprApplies] true means a GDPR answer whose purposes decide analytics;
     * false means the form said GDPR does not apply. Null when no `IABTCF_gdprApplies` key exists (nothing answered, or a US-state message).
     */
    val tcf: TcfChoices? = null,
    /** True when the form left IAB GPP keys (`IABGPP_HDR_GppString` or `IABGPP_GppSID`): a US-state privacy message, which has no TCF purposes. */
    val usPrivacyMessage: Boolean = false,
) {
    /** True where no consent form applies, so analytics follow the "Share usage statistics" switch alone. */
    val isOutsideConsentRegions: Boolean get() = status == ConsentStatus.NotRequired

    /**
     * The About sheet shows "Privacy choices" (Google's form) when the SDK asks for the entry point, and also while the region
     * is still unknown: a first launch offline in the EEA cannot know yet, and a bare statistics switch would look like the whole story.
     */
    val showsPrivacyChoices: Boolean
        get() = privacyOptions == PrivacyOptionsRequirement.Required || status == ConsentStatus.Unknown

    /**
     * True for a US-state message (or an answer where GDPR does not apply) that still has a privacy-options form: analytics follow the
     * switch there ([analyticsCollectionAllowed]), so the About sheet shows the switch next to "Privacy choices", or nobody could turn
     * analytics off. Inside GDPR the form alone is the control.
     */
    val showsSwitchWithChoices: Boolean
        get() = status == ConsentStatus.Obtained && privacyOptions == PrivacyOptionsRequirement.Required &&
            (usPrivacyMessage || tcf?.gdprApplies == false)

    companion object {
        val Unknown = ConsentState(ConsentStatus.Unknown, canRequestAds = false, PrivacyOptionsRequirement.Unknown)
    }
}
