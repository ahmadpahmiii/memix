package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.memix.core.model.project.MediaOrigin
import platform.UniformTypeIdentifiers.UTTypeAudio

@Composable
actual fun rememberAudioFilePickerLauncher(onPicked: (MediaOrigin?) -> Unit): AudioFilePickerLauncher {
    val latestOnPicked by rememberUpdatedState(onPicked)
    return remember {
        val picker = IosDocumentPicker(listOf(UTTypeAudio)) { latestOnPicked(it) }
        object : AudioFilePickerLauncher {
            override fun launch(): Boolean = picker.launch()
        }
    }
}
