package app.memix.platform.services

import androidx.compose.runtime.Composable

@Composable
actual fun rememberOpenAppSettings(): () -> Unit = ::openAppSettings
