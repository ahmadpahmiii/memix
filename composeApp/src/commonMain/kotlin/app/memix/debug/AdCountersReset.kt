package app.memix.debug

import app.memix.core.domain.Logger
import app.memix.core.domain.ads.ResetAdCountersUseCase
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * The P5-03 hand check (debug and benchmark builds): `--ez memix.adCountersReset true` forgets the finished-export count and the
 * exports an interstitial showed after, so the 10-export run starts at "no exports yet". Logcat tag MemixAds; steps in
 * docs/qa/phase-5/engineer-hand-checks.md -> P5-03.
 */
class AdCountersReset : KoinComponent {
    private val reset: ResetAdCountersUseCase by inject()
    private val logger: Logger by inject()

    suspend fun run() {
        reset()
        logger.debug(TAG, "Interstitial counters reset: no exports finished, no ad shown")
    }

    private companion object {
        const val TAG = "MemixAds"
    }
}
