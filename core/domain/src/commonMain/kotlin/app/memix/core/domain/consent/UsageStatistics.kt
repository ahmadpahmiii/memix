package app.memix.core.domain.consent

import kotlinx.coroutines.flow.StateFlow

/**
 * The "Share usage statistics" switch (P5-01), kept on the phone only. On by default; a stored off wins everywhere, so a
 * person who turned it off in one country stays off in the next (spec P5-01 → Analytics).
 */
interface UsageStatistics {
    val enabled: StateFlow<Boolean>

    /** Reads the saved value off the main thread. Called once at start; [enabled] is the default (on) until then. */
    suspend fun load()

    fun setEnabled(enabled: Boolean)
}

/**
 * Whether analytics may collect (spec P5-01 → Analytics, P5-04): never while the switch is off, whatever the region said.
 * Outside the consent regions the switch alone decides (on by default). Inside them nothing is collected until the person
 * has answered, and then only when the answer consented to analytics ([TcfChoices.grantsAnalytics]). An answer that left no
 * TCF keys counts as no consent. While the region is not known nothing is collected.
 */
fun analyticsCollectionAllowed(state: ConsentState, statisticsOn: Boolean): Boolean {
    if (!statisticsOn) return false
    return when (state.status) {
        ConsentStatus.NotRequired -> true
        ConsentStatus.Obtained -> state.tcf?.let { !it.gdprApplies || it.grantsAnalytics } ?: false
        ConsentStatus.Required, ConsentStatus.Unknown -> false
    }
}
