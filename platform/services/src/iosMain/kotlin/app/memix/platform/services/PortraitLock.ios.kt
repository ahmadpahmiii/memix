package app.memix.platform.services

import androidx.compose.runtime.Composable

// iOS is portrait everywhere, set once in iosApp/Info.plist (UISupportedInterfaceOrientations) on an iPhone-only target, so there is nothing to lock per screen.
@Composable
actual fun LockPortraitOnPhones() = Unit
