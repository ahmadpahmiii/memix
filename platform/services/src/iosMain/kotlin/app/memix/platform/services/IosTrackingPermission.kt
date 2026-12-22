package app.memix.platform.services

import app.memix.core.domain.consent.TrackingPermission
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import platform.AppTrackingTransparency.ATTrackingManager
import platform.AppTrackingTransparency.ATTrackingManagerAuthorizationStatusNotDetermined
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState

/**
 * App Tracking Transparency (P7-08a2, decision 4A). The system alert is the only screen: the purpose text is `NSUserTrackingUsageDescription`
 * in `InfoPlist.strings`, and there is no pre-prompt, no toast after a "no" and no analytics event for the answer.
 *
 * "Decided" means the status is anything but "not determined", so a decline, a restriction and "Ask App not to Track" all count as decided and
 * Memix never asks again. [AskTrackingPermissionUseCase] picks the moment; this class only asks when the app is in front (the system ignores a
 * request made from the background and the person would never see it).
 */
internal class IosTrackingPermission : TrackingPermission {
    private val decided = MutableStateFlow(readDecided())
    private val requestPending = Mutex()

    override val isApplicable: Boolean = true

    override val isDecided: StateFlow<Boolean> = decided.asStateFlow()

    override suspend fun askIfUndecided() = withContext(Dispatchers.Main) {
        decided.value = readDecided()
        if (decided.value) return@withContext
        if (UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateActive) return@withContext
        // One request at a time: a cancelled caller leaves the alert up, and the next caller must not stack a second ask on it.
        if (!requestPending.tryLock()) return@withContext
        suspendCancellableCoroutine { continuation ->
            ATTrackingManager.requestTrackingAuthorizationWithCompletionHandler { _ ->
                decided.value = readDecided()
                requestPending.unlock()
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
    }

    override fun openSettings(): Boolean {
        openAppSettings()
        return true
    }

    private fun readDecided(): Boolean = ATTrackingManager.trackingAuthorizationStatus != ATTrackingManagerAuthorizationStatusNotDetermined
}
