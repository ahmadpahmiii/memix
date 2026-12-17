package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification

/**
 * The one owner of `UIApplication.idleTimerDisabled`. Each screen that needs the phone awake holds it while it works; the
 * timer is off while any hold is open and the app is in the foreground. Counting stops two overlapping holds (a voiceover
 * recording over a playing preview) from switching it back on when the first ends. The two lifecycle observers live for the whole process (the object is never released). Main thread only, like Compose.
 */
internal object IdleTimer {
    private var holds = 0
    private var inForeground = true

    init {
        // A true value left behind in the background would keep the phone awake (spec iOS adaptations → Idle timer).
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) {
            inForeground = false
            apply()
        }
        center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, NSOperationQueue.mainQueue) {
            inForeground = true
            apply()
        }
    }

    fun hold() {
        holds++
        apply()
    }

    fun release() {
        holds = (holds - 1).coerceAtLeast(0)
        apply()
    }

    private fun apply() {
        UIApplication.sharedApplication.idleTimerDisabled = holds > 0 && inForeground
    }
}

@Composable
internal fun HoldIdleTimer(keepOn: Boolean) {
    DisposableEffect(keepOn) {
        if (keepOn) IdleTimer.hold()
        onDispose { if (keepOn) IdleTimer.release() }
    }
}

@Composable
actual fun KeepScreenOnWhileWorking(keepOn: Boolean) = HoldIdleTimer(keepOn)
