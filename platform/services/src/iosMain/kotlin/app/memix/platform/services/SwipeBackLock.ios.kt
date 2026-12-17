package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

// Compose turns the start-edge pan into back events (ComposeUIViewControllerConfiguration has no switch for it), so a handler
// that takes the event and does nothing is how the gesture is turned off.
@Composable
actual fun SwipeBackLock() {
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true) {}
}
