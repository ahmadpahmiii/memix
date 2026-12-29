package app.memix.feature.camera

import androidx.lifecycle.viewModelScope
import app.memix.core.domain.camera.CameraEvent
import app.memix.core.domain.camera.DiscardTakeUseCase
import app.memix.core.domain.camera.LoadTeleprompterUseCase
import app.memix.core.domain.camera.SaveTeleprompterUseCase
import app.memix.core.domain.video.OpenResultPlayerUseCase
import app.memix.core.ui.MemixViewModel
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The camera inside Memix (L-64). The phone's camera itself is on the screen; it is told what to do by the state and answers with [CameraEvent]s. */
class CameraViewModel(
    private val loadTeleprompter: LoadTeleprompterUseCase,
    private val saveTeleprompter: SaveTeleprompterUseCase,
    private val openPlayer: OpenResultPlayerUseCase,
    private val discardTake: DiscardTakeUseCase,
) : MemixViewModel<CameraUiState, CameraIntent>(CameraUiState()) {
    /** The countdown, then the running time of the clip. */
    private var clock: Job? = null

    init {
        addCloseable(AutoCloseable { review()?.player?.close() })
        viewModelScope.launch {
            val saved = loadTeleprompter()
            updateState { it.copy(teleprompter = saved) }
        }
    }

    override fun onIntent(intent: CameraIntent) {
        when (intent) {
            is CameraIntent.AccessRead -> updateState { it.copy(access = intent.access) }
            is CameraIntent.FromCamera -> onCamera(intent.event)
            CameraIntent.Record -> onRecordButton()
            CameraIntent.SwitchCamera -> updateState { it.copy(isFront = !it.isFront, lightOn = false) }
            CameraIntent.ToggleLight -> updateState { it.copy(lightOn = !it.lightOn) }
            CameraIntent.NextTimer -> updateState { it.copy(timer = CameraTimer.entries[(it.timer.ordinal + 1) % CameraTimer.entries.size]) }
            CameraIntent.OpenWords -> updateState { it.copy(isWordsSheetOpen = true) }
            is CameraIntent.ChangeTeleprompter -> updateState { it.copy(teleprompter = intent.teleprompter) }
            CameraIntent.CloseWords -> closeWords()
            CameraIntent.TogglePlayback -> review()?.player?.togglePlayback()
            CameraIntent.RecordAgain -> throwAway(thenClose = false)
            CameraIntent.Back -> goBack()
            CameraIntent.KeepClip -> updateState { it.copy(asksToLeave = false) }
            CameraIntent.ThrowAway -> throwAway(thenClose = true)
            CameraIntent.AppStopped -> onAppStopped()
        }
    }

    private fun review(): CameraStage.Review? = state.value.stage as? CameraStage.Review

    private fun onRecordButton() {
        when (val stage = state.value.stage) {
            CameraStage.Ready -> if (state.value.timer == CameraTimer.OFF) startRecording() else countDown(state.value.timer.seconds)
            is CameraStage.CountingDown -> backToReady()
            // Until the first picture is in, there is no clip to end.
            is CameraStage.Recording -> if (stage.seconds != null) updateState { it.copy(stage = CameraStage.Finishing) }
            CameraStage.Finishing, is CameraStage.Review -> Unit
        }
    }

    private fun startRecording() = updateState { it.copy(stage = CameraStage.Recording(seconds = null), problem = null) }

    private fun countDown(from: Int) {
        clock = viewModelScope.launch {
            for (left in from downTo 1) {
                updateState { it.copy(stage = CameraStage.CountingDown(left, from), problem = null) }
                delay(1.seconds)
            }
            startRecording()
        }
    }

    private fun backToReady() {
        clock?.cancel()
        updateState { it.copy(stage = CameraStage.Ready) }
    }

    private fun onCamera(event: CameraEvent) {
        when (event) {
            is CameraEvent.Ready -> updateState { it.copy(canSwitch = event.canSwitch, hasLight = event.hasLight, problem = null) }
            CameraEvent.Started -> showRunningTime()
            is CameraEvent.Finished -> showClip(event)
            is CameraEvent.Failed -> {
                // A second end of a clip that is already on the screen says nothing new.
                if (review() != null) return
                clock?.cancel()
                updateState { it.copy(stage = CameraStage.Ready, problem = event.reason) }
            }
        }
    }

    private fun showRunningTime() {
        clock?.cancel()
        clock = viewModelScope.launch {
            var seconds = 0
            while (state.value.isFilming) {
                updateState { it.copy(stage = CameraStage.Recording(seconds)) }
                delay(1.seconds)
                seconds++
            }
        }
    }

    // The clip can end by itself: a call, a full phone, the app left the screen.
    private fun showClip(clip: CameraEvent.Finished) {
        clock?.cancel()
        val stage = state.value.stage
        if (stage !is CameraStage.Recording && stage != CameraStage.Finishing) {
            viewModelScope.launch { discardTake(clip.location) }
            return
        }
        val player = openPlayer(clip.location)
        updateState { it.copy(stage = CameraStage.Review(clip.location, player, clip.storageFull), lightOn = false) }
    }

    private fun throwAway(thenClose: Boolean) {
        val clip = review() ?: return
        clip.player.close()
        updateState { it.copy(stage = CameraStage.Ready, asksToLeave = false) }
        viewModelScope.launch {
            discardTake(clip.location)
            if (thenClose) updateState { it.copy(isClosing = true) }
        }
    }

    private fun closeWords() {
        updateState { it.copy(isWordsSheetOpen = false) }
        val words = state.value.teleprompter
        viewModelScope.launch { saveTeleprompter(words) }
    }

    private fun goBack() {
        val stage = state.value.stage
        when (stage) {
            is CameraStage.CountingDown -> backToReady()
            is CameraStage.Recording if stage.seconds != null -> onRecordButton()
            CameraStage.Ready, is CameraStage.Recording, CameraStage.Finishing -> updateState { it.copy(isClosing = true) }
            is CameraStage.Review -> {
                review()?.player?.pause()
                updateState { it.copy(asksToLeave = true) }
            }
        }
    }

    // The phone's camera ends a running clip by itself when the app leaves the screen.
    private fun onAppStopped() {
        if (state.value.stage is CameraStage.CountingDown) backToReady()
        review()?.player?.pause()
    }
}
