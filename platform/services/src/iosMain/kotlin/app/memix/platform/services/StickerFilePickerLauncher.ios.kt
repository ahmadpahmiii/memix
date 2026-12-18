package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.memix.core.model.project.MediaOrigin
import platform.UniformTypeIdentifiers.UTTypeGIF
import platform.UniformTypeIdentifiers.UTTypePNG
import platform.UniformTypeIdentifiers.UTTypeWebP

@Composable
actual fun rememberStickerFilePickerLauncher(onPicked: (MediaOrigin?) -> Unit): StickerFilePickerLauncher {
    val latestOnPicked by rememberUpdatedState(onPicked)
    return remember {
        val picker = IosDocumentPicker(listOf(UTTypeGIF, UTTypeWebP, UTTypePNG)) { latestOnPicked(it) }
        object : StickerFilePickerLauncher {
            override fun launch(): Boolean = picker.launch()
        }
    }
}
