package app.memix.engine.video.camera

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.domain.camera.CameraEvent

/**
 * The phone's camera inside the app (L-64): its picture fills [modifier]'s size, and what is filmed is what the picture shows. Put it on the screen only once
 * the camera is allowed; [withSound] needs the microphone to be allowed too. It films while [filming] is true and hands the clip over with
 * [CameraEvent.Finished]; leaving the app, or taking the view away, ends the clip and hands it over the same way. The camera is free again once the view is gone.
 *
 * The clip is a file in [app.memix.core.domain.media.MediaPaths.PICKS_FOLDER] on this phone. Nothing is filmed or kept while [filming] is false.
 */
@Composable
expect fun CameraView(front: Boolean, light: Boolean, filming: Boolean, withSound: Boolean, onEvent: (CameraEvent) -> Unit, modifier: Modifier)
