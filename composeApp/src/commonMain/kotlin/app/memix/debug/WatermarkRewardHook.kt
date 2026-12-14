package app.memix.debug

import app.memix.core.domain.Logger
import app.memix.core.domain.ads.WatermarkReward
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * The P5-02 hand check (debug and benchmark builds): `--es memix.watermarkReward grant` holds a rewarded ad's reward without an ad, so the
 * next export goes out without the mark; `clear` takes it away. Logcat tag MemixAds; steps in docs/qa/phase-5/engineer-hand-checks.md -> P5-02.
 */
class WatermarkRewardHook : KoinComponent {
    private val reward: WatermarkReward by inject()
    private val logger: Logger by inject()

    fun run(action: String) {
        when (action) {
            "grant" -> reward.grant()
            "clear" -> reward.clear()
            else -> return logger.debug(TAG, "memix.watermarkReward: '$action' is not grant or clear")
        }
        logger.debug(TAG, "Watermark reward debug: $action, held ${reward.held.value}")
    }

    private companion object {
        const val TAG = "MemixAds"
    }
}
