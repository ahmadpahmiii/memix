package app.memix.engine.video.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.memix.core.domain.camera.CameraEvent
import app.memix.core.domain.camera.CameraFailure
import app.memix.core.domain.media.MediaPaths
import java.io.File
import java.util.UUID
import kotlinx.coroutines.delay

/** CameraX: pinch to zoom, tap to focus and the way the phone is held come with its controller. */
@Composable
actual fun CameraView(front: Boolean, light: Boolean, filming: Boolean, withSound: Boolean, onEvent: (CameraEvent) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnEvent by rememberUpdatedState(onEvent)
    val camera = remember(context) { AndroidCamera(context) { currentOnEvent(it) } }
    DisposableEffect(camera, owner) {
        camera.open(owner)
        onDispose { camera.close() }
    }
    LaunchedEffect(camera, front, camera.startups) { camera.show(front) }
    LaunchedEffect(camera, front, light, camera.startups) { camera.light(light) }
    LaunchedEffect(camera, filming) { if (filming) camera.film(withSound) else camera.stop() }
    AndroidView(factory = { PreviewView(it).also(camera::showIn) }, modifier = modifier, onRelease = { it.controller = null })
}

/** One visit to the camera. Main thread only. */
private class AndroidCamera(private val context: Context, private val onEvent: (CameraEvent) -> Unit) {
    private val controller = LifecycleCameraController(context)
    private var recording: Recording? = null
    private var closed = false
    private var lightOn = false
    private var watched: LiveData<CameraState>? = null

    // Opens again by itself after another app gave the camera back, and after the app was in the background: the light is off then.
    private val stateObserver = Observer<CameraState> { state ->
        when {
            state.error != null -> onEvent(CameraEvent.Failed(CameraFailure.BUSY))
            state.type == CameraState.Type.OPEN -> {
                onEvent(CameraEvent.Ready(canSwitch = has(CameraSelector.DEFAULT_FRONT_CAMERA) && has(CameraSelector.DEFAULT_BACK_CAMERA), hasLight = hasLight()))
                if (lightOn) light(true)
            }
        }
    }

    /** Goes up once CameraX is ready: only then does it know which cameras the phone has. */
    var startups by mutableIntStateOf(0)
        private set

    fun open(owner: LifecycleOwner) {
        controller.setEnabledUseCases(CameraController.VIDEO_CAPTURE)
        // Full HD is what every app a meme goes to shows; a phone without it films the next size down.
        controller.videoCaptureQualitySelector = QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD))
        controller.bindToLifecycle(owner)
        controller.initializationFuture.addListener({ if (!closed) startups++ }, context.mainExecutor)
        deleteOldClips()
    }

    fun showIn(view: PreviewView) {
        view.controller = controller
    }

    suspend fun show(front: Boolean) {
        if (startups == 0) return
        val hasFront = has(CameraSelector.DEFAULT_FRONT_CAMERA)
        val hasBack = has(CameraSelector.DEFAULT_BACK_CAMERA)
        if (!hasFront && !hasBack) return onEvent(CameraEvent.Failed(CameraFailure.NO_CAMERA))
        controller.cameraSelector = if (front && hasFront || !hasBack) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        // Known once the picture has a place on the screen.
        while (controller.cameraInfo == null) delay(POLL_MS)
        unwatch()
        watched = controller.cameraInfo?.cameraState?.also { it.observeForever(stateObserver) }
    }

    private fun unwatch() {
        watched?.removeObserver(stateObserver)
        watched = null
    }

    private fun hasLight(): Boolean = controller.cameraInfo?.hasFlashUnit() == true

    private fun has(selector: CameraSelector): Boolean = try {
        controller.hasCamera(selector)
    } catch (e: IllegalStateException) {
        // CameraX couldn't start: the same as a phone without a camera.
        false
    }

    fun light(on: Boolean) {
        lightOn = on
        if (startups > 0 && hasLight()) controller.enableTorch(on)
    }

    // The microphone is asked about right here; lint only sees that this module's own manifest doesn't name it.
    @SuppressLint("MissingPermission")
    fun film(withSound: Boolean) {
        val folder = clipFolder(context).apply { mkdirs() }
        val file = File(folder, "${UUID.randomUUID()}.mp4")
        val microphone = withSound && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        try {
            val audio = if (microphone) AudioConfig.create(true) else AudioConfig.AUDIO_DISABLED
            recording = controller.startRecording(FileOutputOptions.Builder(file).build(), audio, context.mainExecutor) { event -> onRecording(event, file) }
        } catch (e: IllegalStateException) {
            // Not ready yet, or another clip is still being written.
            onEvent(CameraEvent.Failed(CameraFailure.FILMING))
        }
    }

    fun stop() {
        recording?.stop()
    }

    private fun onRecording(event: VideoRecordEvent, file: File) {
        when (event) {
            is VideoRecordEvent.Start -> onEvent(CameraEvent.Started)
            is VideoRecordEvent.Finalize -> {
                recording = null
                val storageFull = event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE
                if (event.error in WHOLE_FILE && event.recordingStats.numBytesRecorded > 0) {
                    onEvent(CameraEvent.Finished(Uri.fromFile(file).toString(), storageFull))
                } else {
                    file.delete()
                    onEvent(CameraEvent.Failed(if (storageFull) CameraFailure.STORAGE_FULL else CameraFailure.FILMING))
                }
            }
        }
    }

    // A clip that is still being filmed ends here; its last event comes after this.
    fun close() {
        closed = true
        stop()
        unwatch()
        controller.unbind()
    }

    // Left behind when Android ended the app before a clip was used; an import has long finished with anything this old.
    private fun deleteOldClips() {
        val yesterday = System.currentTimeMillis() - DAY_MS
        clipFolder(context).listFiles()?.forEach { if (it.lastModified() < yesterday) it.delete() }
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val POLL_MS = 30L

        /** The ends after which the file can be played: a tap on stop, the app left the screen, a full disk. */
        val WHOLE_FILE = setOf(
            VideoRecordEvent.Finalize.ERROR_NONE,
            VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
            VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
        )

        fun clipFolder(context: Context) = File(context.cacheDir, MediaPaths.PICKS_FOLDER)
    }
}
