package app.memix.debug

// The photo editor's debug scenes are Android hand checks; iOS has no twin (P7-09a checks the photo engine through the real editor, see engineer-hand-checks.md).
internal actual suspend fun writeDebugPhotos(): Boolean = false

internal actual suspend fun writeDebugPng(image: androidx.compose.ui.graphics.ImageBitmap, fileName: String): String? = null
