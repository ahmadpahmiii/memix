package app.memix.feature.camera

import androidx.compose.runtime.Immutable
import app.memix.core.domain.camera.CameraEvent
import app.memix.core.domain.camera.CameraFailure
import app.memix.core.domain.camera.Teleprompter
import app.memix.core.domain.video.ResultPlayer

/** What the camera screen shows (L-64, spec docs/ux/specs/L-64-camera.md). */
@Immutable
data class CameraUiState(
    /** What the phone lets Memix use; null until its dialogs have been answered. */
    val access: CameraAccess? = null,
    val stage: CameraStage = CameraStage.Ready,
    val isFront: Boolean = true,
    val canSwitch: Boolean = false,
    val hasLight: Boolean = false,
    val lightOn: Boolean = false,
    val timer: CameraTimer = CameraTimer.OFF,
    val teleprompter: Teleprompter = Teleprompter(),
    val isWordsSheetOpen: Boolean = false,
    /** Why there is no picture, or why the last clip isn't there. */
    val problem: CameraFailure? = null,
    /** Asks before a clip that wasn't used is thrown away. */
    val asksToLeave: Boolean = false,
    /** The screen closes itself. */
    val isClosing: Boolean = false,
) {
    /** What the phone's camera should be doing. */
    val isFilming: Boolean get() = stage is CameraStage.Recording
}

@Immutable
data class CameraAccess(val camera: Boolean, val microphone: Boolean)

@Immutable
sealed interface CameraStage {
    data object Ready : CameraStage

    data class CountingDown(val secondsLeft: Int, val from: Int) : CameraStage

    /** [seconds] recorded so far; null until the first picture is in the file. */
    data class Recording(val seconds: Int?) : CameraStage

    /** The file is being closed. */
    data object Finishing : CameraStage

    /** The clip at [location] can be watched, used or thrown away. */
    data class Review(val location: String, val player: ResultPlayer, val endsEarly: Boolean) : CameraStage
}

/** How long to get into the picture before it records. */
enum class CameraTimer(val seconds: Int) {
    OFF(0),
    THREE(3),
    TEN(10),
}

sealed interface CameraIntent {
    data class AccessRead(val access: CameraAccess) : CameraIntent
    data class FromCamera(val event: CameraEvent) : CameraIntent

    /** The record button: starts, stops the countdown, or ends the clip. */
    data object Record : CameraIntent
    data object SwitchCamera : CameraIntent
    data object ToggleLight : CameraIntent
    data object NextTimer : CameraIntent
    data object OpenWords : CameraIntent
    data class ChangeTeleprompter(val teleprompter: Teleprompter) : CameraIntent
    data object CloseWords : CameraIntent
    data object TogglePlayback : CameraIntent
    data object RecordAgain : CameraIntent

    /** Back, Escape and the close button: one step out of what is on the screen. */
    data object Back : CameraIntent
    data object KeepClip : CameraIntent
    data object ThrowAway : CameraIntent
    data object AppStopped : CameraIntent
}
