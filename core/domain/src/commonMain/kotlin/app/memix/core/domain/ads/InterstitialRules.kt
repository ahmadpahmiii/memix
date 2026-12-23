package app.memix.core.domain.ads

/**
 * What decides how often the interstitial after an export may show (PRD -> Monetization and ad rules). Both values come
 * from Firebase Remote Config, so they change without an app update; [of] keeps a wrong console value from turning the
 * ad into every export or into none.
 *
 * [enabled] is the kill switch. [everyNthExport] is "at most 1 per N exports", photo and video counted together.
 */
data class InterstitialRules(val enabled: Boolean, val everyNthExport: Int) {
    init {
        require(everyNthExport in MIN_EVERY_NTH_EXPORT..MAX_EVERY_NTH_EXPORT) { "everyNthExport $everyNthExport is outside $MIN_EVERY_NTH_EXPORT..$MAX_EVERY_NTH_EXPORT" }
    }

    companion object {
        /** The PRD's "1 per 3 exports", used until Remote Config says otherwise. */
        const val DEFAULT_EVERY_NTH_EXPORT = 3

        /** Never closer than every second export, whatever the console says. */
        const val MIN_EVERY_NTH_EXPORT = 3 // CLAUDE.md and PRD: at most 1 interstitial per 3 exports; fewer exports per ad is an owner decision

        /** Further apart than this is "off" in practice; it also stops a typo like 300 from silently disabling the ad. */
        const val MAX_EVERY_NTH_EXPORT = 20

        val Default = InterstitialRules(enabled = true, everyNthExport = DEFAULT_EVERY_NTH_EXPORT)

        /** A value of zero or below (Remote Config's answer for a missing or unreadable number) means "not set": the default. Other values are held to the bounds. */
        fun of(enabled: Boolean, everyNthExport: Long): InterstitialRules {
            val every = if (everyNthExport <= 0L) DEFAULT_EVERY_NTH_EXPORT.toLong() else everyNthExport
            return InterstitialRules(enabled, every.coerceIn(MIN_EVERY_NTH_EXPORT.toLong(), MAX_EVERY_NTH_EXPORT.toLong()).toInt())
        }
    }
}

/**
 * The cap rule, as one pure function. [finishedExports] is how many exports have finished on this phone including the one
 * that just did (video saves, photo saves and photo copies); [lastShownAtExport] is that count when an interstitial last
 * showed, 0 if none ever did.
 *
 * - Never after the first export ever.
 * - At most one per [InterstitialRules.everyNthExport] exports, counted from the last ad that actually showed. An ad that
 *   was skipped (not loaded, app in the background) does not move the count, so the next export is due again.
 * - Only finished exports are counted by the caller; cancelled and failed ones never reach this count.
 */
fun isInterstitialDue(finishedExports: Int, lastShownAtExport: Int, rules: InterstitialRules): Boolean {
    if (!rules.enabled || finishedExports <= FIRST_EXPORT) return false
    // A last-shown mark ahead of the count can only come from the two being reset apart: count from now on.
    val since = finishedExports - lastShownAtExport.coerceAtMost(finishedExports)
    return since >= rules.everyNthExport
}

private const val FIRST_EXPORT = 1
