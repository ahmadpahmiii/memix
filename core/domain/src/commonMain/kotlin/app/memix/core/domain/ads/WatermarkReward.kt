package app.memix.core.domain.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The one watermark-free export a completed rewarded ad earns (P5-02, spec P5-02 → Rules). One per process, kept in memory only:
 * never saved in a draft, never in settings, so a process death loses it (accepted: it is one ad).
 *
 * It is held from the moment [grant] runs until an export that claimed it finishes ([spend]). An export [claim]s it at its tap, so a
 * video and a photo export running together cannot both go out without the mark on one reward; an export that fails, is cancelled or is
 * stopped gives the claim back ([release]) and the reward stays for the next try. [held] never stacks: a second [grant] changes nothing.
 * Calls come from any thread.
 */
class WatermarkReward {
    private val mutableHeld = MutableStateFlow(false)
    private val claimed = MutableStateFlow(false)

    /** True while a reward is waiting for an export (claimed by a running one or not). */
    val held: StateFlow<Boolean> = mutableHeld.asStateFlow()

    fun grant() {
        mutableHeld.value = true
    }

    /** True when this caller now owns the reward for one export: it is held and no other running export has claimed it. */
    fun claim(): Boolean = mutableHeld.value && claimed.compareAndSet(expect = false, update = true)

    /** The export that claimed it finished: the reward is used up. */
    fun spend() {
        mutableHeld.value = false
        claimed.value = false
    }

    /** The export that claimed it did not finish: the reward is waiting again. */
    fun release() {
        claimed.value = false
    }

    /** Takes the reward away without an export (the debug hook). */
    fun clear() = spend()
}
