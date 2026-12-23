package app.memix.engine.segmentation

import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification

/**
 * Whether the app is in front, kept from the system's notifications so no thread has to ask UIKit (its state is main-thread only). Vision runs on the GPU and the Neural Engine,
 * which iOS refuses to an app in the background, so the cut of a video waits here instead of failing every frame. Assumes "in front" until told otherwise: a cut is started from the editor.
 */
internal object AppForeground {
    @kotlin.concurrent.Volatile
    var isActive = true
        private set

    init {
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) { isActive = false }
        center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, NSOperationQueue.mainQueue) { isActive = true }
    }
}
