package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter

private val AUTHORIZATION_OPTIONS: ULong = UNAuthorizationOptionAlert or UNAuthorizationOptionSound

/**
 * The system's own notification dialog, with no custom text (spec P7 adaptations, 2.1): asked at the first Export video, after the Photos dialog (the export
 * shows that one itself, so this waits for its answer first: two system dialogs never stack). The system asks once; a later call only reports. The export
 * posts its one "Export paused" notification only if this was allowed.
 */
@Composable
actual fun rememberNotificationPermissionRequest(): NotificationPermissionRequest {
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    return remember(scope) {
        NotificationPermissionRequest { onClosed ->
            scope.launch {
                // Undecided Photos shows its dialog now; an answered one returns at once.
                PhotosSaver.requestAccess()
                UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(AUTHORIZATION_OPTIONS) { _, _ ->
                    scope.launch { onClosed() }
                }
            }
        }
    }
}
