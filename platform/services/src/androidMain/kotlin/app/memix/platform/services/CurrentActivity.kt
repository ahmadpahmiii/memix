package app.memix.platform.services

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull

/**
 * The activity Google's consent forms show on (they need one). Registered when the app starts, so it never misses the first
 * activity. It forgets an activity when it is destroyed, so a rotation or a language switch never leaves a stale screen
 * behind, and it can tell a waiting call that its activity is gone ([awaitDestroyed]) so the call ends instead of hanging.
 * Lifecycle callbacks arrive on the main thread; call everything here from there.
 */
internal class CurrentActivity(application: Application) {
    private val started = MutableStateFlow<Activity?>(null)
    private var resumed: Activity? = null
    private val destroyed = MutableSharedFlow<Activity>(extraBufferCapacity = DESTROYED_BUFFER)
    private val resumedEvents = MutableSharedFlow<Activity>(extraBufferCapacity = DESTROYED_BUFFER)

    /** Each activity that comes to the front, as it does: an ad that closes brings the app's own activity back, which ends the wait for it (P5-03). */
    val resumes: SharedFlow<Activity> = resumedEvents

    /** The activity the person is looking at right now: resumed and not finishing. Null while the app is in the background or an ad, dialog activity or the share sheet has the screen. */
    val resumedActivity: Activity? get() = resumed?.takeUnless { it.isFinishing || it.isDestroyed }

    /** The most recently started activity that is still alive, or null when none is on screen. */
    val activity: Activity? get() = started.value?.takeUnless { it.isFinishing || it.isDestroyed }

    init {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                started.value = activity
            }

            override fun onActivityDestroyed(activity: Activity) {
                if (started.value === activity) started.value = null
                if (resumed === activity) resumed = null
                destroyed.tryEmit(activity)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) {
                resumed = activity
                resumedEvents.tryEmit(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                if (resumed === activity) resumed = null
            }

            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        })
    }

    /** The activity in front, waiting for the next one to start when there is none (the process is between two activities). */
    suspend fun awaitActivity(): Activity = activity ?: started.filterNotNull().first { !it.isFinishing && !it.isDestroyed }

    /** Returns when [activity] is destroyed (at once if it already is). */
    suspend fun awaitDestroyed(activity: Activity) {
        if (activity.isDestroyed) return
        destroyed.first { it === activity }
    }

    private companion object {
        const val DESTROYED_BUFFER = 8
    }
}
