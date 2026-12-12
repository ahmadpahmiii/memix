package app.memix.core.domain.consent

import kotlinx.coroutines.flow.StateFlow

/**
 * The "Share usage statistics" switch (P5-01), kept on the phone only. On by default; a stored off wins everywhere, so a
 * person who turned it off in one country stays off in the next (spec P5-01 → Analytics).
 */
interface UsageStatistics {
    val enabled: StateFlow<Boolean>

    fun setEnabled(enabled: Boolean)
}

/**
 * Whether analytics may collect: outside the consent regions the switch decides; inside them (or while the region is not
 * known) nothing is collected until P5-04 reads the person's answer into Firebase consent mode.
 */
fun analyticsCollectionAllowed(state: ConsentState, statisticsOn: Boolean): Boolean =
    statisticsOn && state.isOutsideConsentRegions
