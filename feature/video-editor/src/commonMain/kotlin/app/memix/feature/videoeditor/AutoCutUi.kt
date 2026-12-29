package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.domain.project.AutoCut

/**
 * The Auto cut panel (L-52, spec docs/ux/specs/L-52-auto-cut.md): the choice [made], the [clips] it cut and how long they are together. [onBeat] is false when nothing keeps time in the
 * song, so the clips are equally long instead. [hasOwnSound]: a video has a sound to keep. [isListening]: Memix still looks for the beat, and there is no cut yet.
 */
@Immutable
data class AutoCutUi(
    val made: AutoCut = AutoCut(),
    val clips: Int = 0,
    val lengthUs: Long = 0L,
    val onBeat: Boolean = true,
    val hasOwnSound: Boolean = false,
    val isListening: Boolean = true,
)
