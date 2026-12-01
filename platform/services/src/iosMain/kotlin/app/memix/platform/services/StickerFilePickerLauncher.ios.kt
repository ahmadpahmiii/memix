package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.memix.core.model.project.MediaOrigin

// TODO(P7-08): UIDocumentPickerViewController for GIF, WebP and PNG. Until then Add from your files says "Memix can't read that file" on iOS.
@Composable
actual fun rememberStickerFilePickerLauncher(onPicked: (MediaOrigin?) -> Unit): StickerFilePickerLauncher =
    remember {
        object : StickerFilePickerLauncher {
            override fun launch(): Boolean = false
        }
    }
