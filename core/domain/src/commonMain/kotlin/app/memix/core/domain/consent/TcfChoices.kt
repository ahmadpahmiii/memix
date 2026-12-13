package app.memix.core.domain.consent

/**
 * What Google's consent form left in the IAB TCF keys of the app's preferences (`IABTCF_gdprApplies` and
 * `IABTCF_PurposeConsents`), read by the platform after every answer. The one input to the analytics decision inside the
 * consent regions (P5-04): the form is the person's answer, these keys are what it said.
 *
 * [purposeConsents] has one character per TCF purpose, in order: `1` consented, `0` not. Purposes are numbered from 1.
 */
data class TcfChoices(val gdprApplies: Boolean, val purposeConsents: String) {
    fun grants(purpose: Int): Boolean = purposeConsents.getOrNull(purpose - 1) == GRANTED

    /**
     * True when every purpose Memix's product analytics rests on was consented to: storing and reading on the device (1), measuring
     * content performance (8, which feature use is) and developing and improving services (10). Anything less keeps analytics off.
     */
    val grantsAnalytics: Boolean get() = ANALYTICS_PURPOSES.all(::grants)

    companion object {
        private const val GRANTED = '1'
        private const val STORE_AND_ACCESS = 1
        private const val MEASURE_CONTENT_PERFORMANCE = 8
        private const val DEVELOP_AND_IMPROVE = 10
        private val ANALYTICS_PURPOSES = listOf(STORE_AND_ACCESS, MEASURE_CONTENT_PERFORMANCE, DEVELOP_AND_IMPROVE)
    }
}
