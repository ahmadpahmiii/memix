@file:OptIn(ExperimentalForeignApi::class)

package app.memix.engine.video.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import app.memix.core.domain.camera.CameraEvent
import app.memix.core.domain.camera.CameraFailure
import app.memix.core.domain.media.MediaPaths
import app.memix.engine.video.IosAudioSession
import app.memix.engine.video.SessionUse
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureDevicePosition
import platform.AVFoundation.AVCaptureDevicePositionBack
import platform.AVFoundation.AVCaptureDevicePositionFront
import platform.AVFoundation.AVCaptureDeviceRotationCoordinator
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInWideAngleCamera
import platform.AVFoundation.AVCaptureFileOutput
import platform.AVFoundation.AVCaptureFileOutputRecordingDelegateProtocol
import platform.AVFoundation.AVCaptureMovieFileOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionInterruptionEndedNotification
import platform.AVFoundation.AVCaptureSessionPreset1920x1080
import platform.AVFoundation.AVCaptureSessionRuntimeErrorNotification
import platform.AVFoundation.AVCaptureSessionWasInterruptedNotification
import platform.AVFoundation.AVCaptureTorchModeOff
import platform.AVFoundation.AVCaptureTorchModeOn
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVErrorDiskFull
import platform.AVFoundation.AVErrorRecordingSuccessfullyFinishedKey
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.defaultDeviceWithDeviceType
import platform.AVFoundation.hasTorch
import platform.AVFoundation.isTorchModeSupported
import platform.AVFoundation.torchMode
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

/** AVFoundation's capture session with its own movie file output. shortcut: no pinch to zoom, unlike Android; add it when someone misses it. */
@Composable
actual fun CameraView(front: Boolean, light: Boolean, filming: Boolean, withSound: Boolean, onEvent: (CameraEvent) -> Unit, modifier: Modifier) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    // The microphone is part of the session, so allowing it later starts a new one.
    key(withSound) {
        val camera = remember { IosCamera(withSound) { currentOnEvent(it) } }
        DisposableEffect(camera) { onDispose { camera.close() } }
        LaunchedEffect(camera, front) { camera.show(front) }
        LaunchedEffect(camera, front, light) { camera.light(light) }
        LaunchedEffect(camera, filming) { if (filming) camera.film() else camera.stop() }
        UIKitView(factory = { camera.view }, modifier = modifier)
    }
}

/**
 * One visit to the camera. Starting and changing a session blocks, so everything about it runs on [queue], in order; [onEvent] is called on the main thread.
 * The microphone goes through [IosAudioSession], the one owner of the app's sound session, so AVFoundation doesn't change the session by itself.
 */
private class IosCamera(private val withSound: Boolean, private val onEvent: (CameraEvent) -> Unit) {
    private val queue = dispatch_queue_create("app.memix.camera", null)
    private val session = AVCaptureSession()
    private val output = AVCaptureMovieFileOutput()
    val view = CameraPictureView(session)

    // Only touched on [queue].
    private var input: AVCaptureDeviceInput? = null
    private var rotation: AVCaptureDeviceRotationCoordinator? = null
    private var lightOn = false

    // Only touched on the main thread.
    private var audio: IosAudioSession.Lease? = null
    private var closed = false

    // The output holds it only while it films.
    private val delegate = ClipDelegate(::tell)
    private val observers: List<NSObjectProtocol> = listOf(
        observe(AVCaptureSessionWasInterruptedNotification) { onEvent(CameraEvent.Failed(CameraFailure.BUSY)) },
        observe(AVCaptureSessionRuntimeErrorNotification) { onEvent(CameraEvent.Failed(CameraFailure.BUSY)) },
        observe(AVCaptureSessionInterruptionEndedNotification) { dispatch_async(queue) { ready() } },
    )

    private fun observe(name: String?, block: () -> Unit): NSObjectProtocol =
        NSNotificationCenter.defaultCenter.addObserverForName(name, session, NSOperationQueue.mainQueue) { _ -> block() }

    private fun tell(event: CameraEvent) = dispatch_async(dispatch_get_main_queue()) { onEvent(event) }

    suspend fun show(front: Boolean) {
        if (withSound && audio == null) {
            audio = IosAudioSession.acquire(SessionUse.RECORD)
            IosAudioSession.activateForRecording()
        }
        dispatch_async(queue) { connect(if (front) AVCaptureDevicePositionFront else AVCaptureDevicePositionBack) }
    }

    private fun connect(position: AVCaptureDevicePosition) {
        val device = cameraAt(position) ?: cameraAt(AVCaptureDevicePositionBack) ?: cameraAt(AVCaptureDevicePositionFront)
        val camera = device?.let { AVCaptureDeviceInput.deviceInputWithDevice(it, null) } ?: return tell(CameraEvent.Failed(CameraFailure.NO_CAMERA))
        session.beginConfiguration()
        val isFirst = input == null
        input?.let(session::removeInput)
        if (session.canAddInput(camera)) session.addInput(camera)
        input = camera
        if (isFirst) addSoundAndOutput()
        // Full HD is what every app a meme goes to shows.
        if (session.canSetSessionPreset(AVCaptureSessionPreset1920x1080)) session.sessionPreset = AVCaptureSessionPreset1920x1080
        session.commitConfiguration()
        rotation = AVCaptureDeviceRotationCoordinator(device, view.picture)
        if (!session.running) session.startRunning()
        ready()
    }

    private fun addSoundAndOutput() {
        session.automaticallyConfiguresApplicationAudioSession = false
        val microphone = if (withSound) AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeAudio) else null
        microphone?.let { AVCaptureDeviceInput.deviceInputWithDevice(it, null) }?.let { if (session.canAddInput(it)) session.addInput(it) }
        if (session.canAddOutput(output)) session.addOutput(output)
    }

    private fun ready() {
        applyLight()
        tell(CameraEvent.Ready(canSwitch = cameraAt(AVCaptureDevicePositionFront) != null && cameraAt(AVCaptureDevicePositionBack) != null, hasLight = input?.device?.hasTorch == true))
    }

    fun light(on: Boolean) = dispatch_async(queue) {
        lightOn = on
        applyLight()
    }

    private fun applyLight() {
        val device = input?.device ?: return
        val mode = if (lightOn) AVCaptureTorchModeOn else AVCaptureTorchModeOff
        if (!device.hasTorch || device.torchMode == mode || !device.isTorchModeSupported(mode) || !device.lockForConfiguration(null)) return
        device.torchMode = mode
        device.unlockForConfiguration()
    }

    fun film() = dispatch_async(queue) {
        val connection = output.connectionWithMediaType(AVMediaTypeVideo)
        val file = newClipFile()
        // Without a running picture the output would throw instead of answering.
        if (connection == null || !connection.active || !session.running || output.recording) return@dispatch_async tell(CameraEvent.Failed(CameraFailure.FILMING))
        turnUpright(connection)
        output.startRecordingToOutputFileURL(file, recordingDelegate = delegate)
    }

    // The app stays upright, but a phone held sideways films a wide clip.
    private fun turnUpright(connection: AVCaptureConnection) {
        val angle = rotation?.videoRotationAngleForHorizonLevelCapture ?: return
        if (connection.isVideoRotationAngleSupported(angle)) connection.videoRotationAngle = angle
    }

    fun stop() = dispatch_async(queue) { if (output.recording) output.stopRecording() }

    fun close() {
        if (closed) return
        closed = true
        observers.forEach(NSNotificationCenter.defaultCenter::removeObserver)
        dispatch_async(queue) {
            if (output.recording) output.stopRecording()
            session.stopRunning()
            // The sound session goes back to its other users only once the microphone is free.
            dispatch_async(dispatch_get_main_queue()) { audio?.close() }
        }
    }
}

private fun cameraAt(position: AVCaptureDevicePosition): AVCaptureDevice? =
    AVCaptureDevice.defaultDeviceWithDeviceType(AVCaptureDeviceTypeBuiltInWideAngleCamera, AVMediaTypeVideo, position)

@OptIn(ExperimentalUuidApi::class)
private fun newClipFile(): NSURL {
    val folder = NSTemporaryDirectory().trimEnd('/') + "/" + MediaPaths.PICKS_FOLDER
    NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
    return NSURL.fileURLWithPath("$folder/${Uuid.random()}.mov")
}

private class ClipDelegate(private val tell: (CameraEvent) -> Unit) : NSObject(), AVCaptureFileOutputRecordingDelegateProtocol {
    override fun captureOutput(output: AVCaptureFileOutput, didStartRecordingToOutputFileAtURL: NSURL, fromConnections: List<*>) = tell(CameraEvent.Started)

    override fun captureOutput(output: AVCaptureFileOutput, didFinishRecordingToOutputFileAtURL: NSURL, fromConnections: List<*>, error: NSError?) {
        // A call, the app left the screen, a full disk: an error with a file that plays up to there.
        val isWhole = error == null || error.userInfo[AVErrorRecordingSuccessfullyFinishedKey] == true
        val storageFull = error?.code == AVErrorDiskFull
        val address = didFinishRecordingToOutputFileAtURL.absoluteString
        if (isWhole && address != null) return tell(CameraEvent.Finished(address, storageFull))
        NSFileManager.defaultManager.removeItemAtURL(didFinishRecordingToOutputFileAtURL, null)
        tell(CameraEvent.Failed(if (storageFull) CameraFailure.STORAGE_FULL else CameraFailure.FILMING))
    }
}

/** A black view whose one sublayer, the camera's picture, is kept the size of the view. */
private class CameraPictureView(session: AVCaptureSession) : UIView(CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    val picture = AVCaptureVideoPreviewLayer(session = session)

    init {
        backgroundColor = UIColor.blackColor
        picture.videoGravity = AVLayerVideoGravityResizeAspectFill
        layer.addSublayer(picture)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        picture.frame = bounds
        CATransaction.commit()
    }
}
