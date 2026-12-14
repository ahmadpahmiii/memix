package app.memix.core.domain.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The one watermark-free export a completed rewarded ad earns (P5-02, spec P5-02 → Rules). One per process, kept in memory only:
 * never saved in a draft, never in settings, so a process death loses it (accepted: it is one ad).
 *
 * It is held from the moment [grant] runs until an export that was started with it finishes ([spend]). An export that fails or is
 * cancelled never calls [spend], so the reward stays for the next try. [held] never stacks: a second [grant] changes nothing.
 * The export use cases read [held] once, at the tap, and spend only what that export used.
 */
class WatermarkReward {
    private val mutableHeld = MutableStateFlow(false)

    /** True while a reward is waiting for an export. */
    val held: StateFlow<Boolean> = mutableHeld.asStateFlow()

    fun grant() {
        mutableHeld.value = true
    }

    /** An export that went out without the mark finished: the reward is used up. */
    fun spend() {
        mutableHeld.value = false
    }
}
