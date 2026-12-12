package app.memix.platform.services

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

/**
 * The activity Google's consent forms show on (they need one). Registered when the app starts, so it never misses the first
 * activity; holds it weakly and forgets it when it is destroyed, so a rotation never leaves a stale screen behind.
 */
internal class CurrentActivity(application: Application) {
    private var started: WeakReference<Activity>? = null

    /** The most recently started activity, or null when none is on screen. Read on the main thread. */
    val activity: Activity? get() = started?.get()?.takeUnless { it.isFinishing || it.isDestroyed }

    init {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                started = WeakReference(activity)
            }

            override fun onActivityDestroyed(activity: Activity) {
                if (started?.get() === activity) started = null
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        })
    }
}
