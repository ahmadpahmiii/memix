package app.memix.feature.videoeditor

import app.memix.core.domain.project.ReverseRefusal
import app.memix.core.domain.project.hasReversedClips
import app.memix.core.domain.project.reversibleClip
import app.memix.core.domain.project.reverseRefusal
import app.memix.core.domain.project.setClipReversed
import app.memix.core.domain.video.CopyFailure

/**
 * The Reverse tool (spec docs/ux/specs/P4-10-reverse-and-freeze.md): a switch on a video clip of the main track or an overlay layer. A tap is one undo step and never
 * waits: the engine prepares the backward picture in the background, and while it does the clip holds its first frame, silent ([CopyWait] shows that wait). It switches Reverse off again, with one toast, for a clip whose
 * copy could not be made.
 */
internal class ReverseControl(private val host: EditorHost) {
    private val wait = CopyWait(host, CopyKind.REVERSE) { it.hasReversedClips() }

    /** The Reverse tool of the selected clip: on becomes off and the other way round; a clip over 60 s explains and changes nothing. */
    fun toggle() {
        val itemId = host.uiState.selectedItemId ?: return
        val project = host.currentProject() ?: return
        val clip = project.reversibleClip(itemId) ?: return
        if (project.reverseRefusal(itemId) == ReverseRefusal.TOO_LONG) return host.showToast(ToastMessage.Explain(Explanation.REVERSE_LONG))
        val on = !clip.reversed
        // Playback goes on: the switch doesn't pause (spec P4-10 → Interactions).
        host.commit(VideoEdit.CLIP_REVERSE, pausesPlayback = false, value = if (on) VALUE_ON else VALUE_OFF) { it.setClipReversed(itemId, on) }
    }

    /** What the preview says about reversed copies: how far the slowest is (null when none is being made) and which clips failed. */
    fun onPlayback(percent: Int?, failures: List<CopyFailure>) {
        wait.onPercent(percent)
        // A clip the engine could not reverse goes back to forward: one toast, and the edit is undone as one step that logs nothing (spec P4-10 → States).
        wait.onFailures(failures.filterNot { it.smooth }) { failure ->
            val off = host.commit(VideoEdit.CLIP_REVERSE, pausesPlayback = false, loggedAs = emptyList()) { it.setClipReversed(failure.itemId, false) }
            if (off) host.showToast(ToastMessage.Explain(if (failure.tooLong) Explanation.REVERSE_LONG else if (failure.noSpace) Explanation.REVERSE_NO_SPACE else Explanation.REVERSE_FAILED))
        }
    }

    private companion object {
        const val VALUE_ON = "on"
        const val VALUE_OFF = "off"
    }
}
