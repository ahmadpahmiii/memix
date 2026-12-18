package app.memix.engine.video

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIBackgroundTaskInvalid

/**
 * Whether Memix is the app the user is in, and the short grace period iOS gives an app that was just left (spec P7 adaptations, 5: an export
 * pauses when you leave and continues when you return). The export reads [isActive] between frames and stops feeding the writer while it is false: iOS
 * refuses GPU work from a backgrounded app and ends the app soon after, so the one safe thing is to hold still at a frame boundary with the writer open.
 *
 * The grace period (`beginBackgroundTask`) is taken only while an export is [holding] it, from the moment the app resigns active, and ended when the app
 * is active again, when the export ends, or when iOS says time is up. It buys the seconds in which the writer can stay open and the "Export paused"
 * notification can be posted; it is not used to keep rendering. Observers live as long as the process. Reads are safe from any thread.
 */
internal object AppActivity {
    private val mutableActive = MutableStateFlow(UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive)
    private val mutableHolding = MutableStateFlow(false)
    private var graceTask = UIBackgroundTaskInvalid

    /** False from the moment the app is about to be left (also for a system dialog or the control center) until it is in front again. */
    val isActive: StateFlow<Boolean> = mutableActive

    /** True once the app was left during the current hold: a writer that failed after that failed because of it, not because of the media. */
    var wasLeftWhileHolding = false
        private set

    init {
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(UIApplicationWillResignActiveNotification, null, NSOperationQueue.mainQueue) {
            mutableActive.value = false
            if (mutableHolding.value) {
                wasLeftWhileHolding = true
                beginGrace()
            }
        }
        center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) {
            mutableActive.value = true
            endGrace()
        }
    }

    /** An export starts: leaving the app from now on takes the grace period. Close the result when the export ends. */
    fun hold(): AutoCloseable {
        wasLeftWhileHolding = false
        mutableHolding.value = true
        return AutoCloseable {
            mutableHolding.value = false
            endGrace()
        }
    }

    // Main thread only: the observers run on the main queue, and the export closes its hold from there.
    private fun beginGrace() {
        if (graceTask != UIBackgroundTaskInvalid) return
        graceTask = UIApplication.sharedApplication.beginBackgroundTaskWithName("Memix export") {
            // iOS is about to suspend the app: nothing more to do than let go of the task, as it requires.
            endGrace()
        }
    }

    private fun endGrace() {
        if (graceTask == UIBackgroundTaskInvalid) return
        UIApplication.sharedApplication.endBackgroundTask(graceTask)
        graceTask = UIBackgroundTaskInvalid
    }
}
