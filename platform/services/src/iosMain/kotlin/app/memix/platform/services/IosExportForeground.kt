package app.memix.platform.services

import app.memix.core.domain.Logger
import app.memix.core.domain.video.ExportControls
import app.memix.core.domain.video.ExportForeground
import app.memix.core.domain.video.ExportNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import memix.platform.services.generated.resources.Res
import memix.platform.services.generated.resources.notif_done_text_ios
import memix.platform.services.generated.resources.notif_done_title
import memix.platform.services.generated.resources.notif_failed_text
import memix.platform.services.generated.resources.notif_failed_title
import memix.platform.services.generated.resources.notif_paused_text
import memix.platform.services.generated.resources.notif_paused_title
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter

/** The one notification an iOS export leaves: a newer one (paused, then saved) replaces the older one. */
private const val NOTIFICATION_ID = "app.memix.export"

/**
 * The iOS side of [ExportForeground] (spec P7 adaptations, 5). iOS has no foreground service: the export itself pauses when the user leaves (the engine
 * watches the app's own state) and continues on return. What this does is the talking: while an export runs and the app moves to the background it
 * posts one local notification, "Export paused"; if the export ends while the app is still in the background (it finished or failed inside iOS's short
 * grace period) it posts how it ended instead; and it takes the notification down when the user is back. Without the notification permission the system
 * drops the request, and nothing here depends on it. Main thread only; the observers live as long as the process.
 */
internal class IosExportForeground(private val logger: Logger) : ExportForeground {
    override val keepsRunningWhenLeft: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var running = false

    // One notification at a time through one path: a newer post cancels an older one still reading its text, so "paused" can never land after "done".
    private var postJob: Job? = null

    init {
        // A notification a previous run left (the app was killed mid-export) has no meaning any more.
        takeDownNotification()
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) { if (running) post(::pausedContent) }
        center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, NSOperationQueue.mainQueue) { takeDownNotification() }
    }

    // Started from the user's tap with Memix on screen. There is nothing for iOS to refuse.
    override fun start(controls: ExportControls): Boolean {
        running = true
        takeDownNotification()
        return true
    }

    // iOS has no progress notification: the screen is the only place the percent shows.
    override fun showProgress(percent: Int, secondsLeft: Long?) = Unit

    override fun finish(notice: ExportNotice?) {
        running = false
        // The screen already says how it ended when Memix is in front.
        if (notice == null || UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateBackground) return
        post { resultContent(notice) }
    }

    private suspend fun pausedContent() = getString(Res.string.notif_paused_title) to getString(Res.string.notif_paused_text)

    private suspend fun resultContent(notice: ExportNotice): Pair<String, String> = when (notice) {
        is ExportNotice.Saved -> getString(Res.string.notif_done_title) to getString(Res.string.notif_done_text_ios, notice.lengthLabel, notice.resolutionLabel)
        ExportNotice.Failed, ExportNotice.StoppedBySystem -> getString(Res.string.notif_failed_title) to getString(Res.string.notif_failed_text)
    }

    private fun post(content: suspend () -> Pair<String, String>) {
        postJob?.cancel()
        postJob = scope.launch {
            val (title, text) = try {
                content()
            } catch (e: Exception) {
                logger.error(TAG, "The export notification's text couldn't be read", e)
                return@launch
            }
            val notification = UNMutableNotificationContent().apply {
                setTitle(title)
                setBody(text)
            }
            // No trigger: delivered now.
            val request = UNNotificationRequest.requestWithIdentifier(NOTIFICATION_ID, notification, trigger = null)
            UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request) { error ->
                if (error != null) logger.debug(TAG, "The export notification wasn't posted: ${error.localizedDescription}")
            }
        }
    }

    private fun takeDownNotification() {
        postJob?.cancel()
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removeDeliveredNotificationsWithIdentifiers(listOf(NOTIFICATION_ID))
        center.removePendingNotificationRequestsWithIdentifiers(listOf(NOTIFICATION_ID))
    }

    private companion object {
        const val TAG = "IosExportForeground"
    }
}
