package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.memix.core.model.project.MediaOrigin
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeGIF
import platform.UniformTypeIdentifiers.UTTypePNG
import platform.UniformTypeIdentifiers.UTTypeWebP

@Composable
actual fun rememberDocumentPickerLauncher(kind: DocumentKind, onPicked: (MediaOrigin?) -> Unit): DocumentPickerLauncher {
    val latestOnPicked by rememberUpdatedState(onPicked)
    return remember {
        val picker = IosDocumentPicker(kind.types) { latestOnPicked(it) }
        object : DocumentPickerLauncher {
            override fun launch(): Boolean = picker.launch()
        }
    }
}

private val DocumentKind.types: List<UTType>
    get() = when (this) {
        DocumentKind.AUDIO -> listOf(UTTypeAudio)
        DocumentKind.STICKER -> listOf(UTTypeGIF, UTTypeWebP, UTTypePNG)
        DocumentKind.LOOK, DocumentKind.DRAFT -> listOf(UTTypeData)
    }
