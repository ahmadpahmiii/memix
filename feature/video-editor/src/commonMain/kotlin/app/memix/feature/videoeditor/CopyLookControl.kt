package app.memix.feature.videoeditor

import app.memix.core.domain.project.LookPart
import app.memix.core.domain.project.copyLook
import app.memix.core.domain.project.keyedMainClipIds
import app.memix.core.domain.project.lookPartsOf
import app.memix.core.domain.project.mainLookClips

/** Copy look (L-50, spec docs/ux/specs/L-50-copy-look.md): what the selected main clip looks like, on every other main clip, as one undo step. */
internal class CopyLookControl(private val host: EditorHost) {
    fun open() {
        val itemId = host.uiState.selectedItemId ?: return
        val project = host.currentProject() ?: return
        host.preview?.pause()
        // A plain clip starts with everything on: copying it makes the others plain too.
        val parts = project.lookPartsOf(itemId).ifEmpty { LookPart.entries.toSet() }
        host.updateUiState { it.copy(copyLookSheet = CopyLookSheetUi(parts, othersMove = project.keyedMainClipIds().any { id -> id != itemId })) }
    }

    fun close() {
        host.updateUiState { it.copy(copyLookSheet = null) }
        host.returnFocusTo(FocusTarget.COPY_LOOK_TOOL)
    }

    fun copy(parts: Set<LookPart>) {
        close()
        val itemId = host.uiState.selectedItemId ?: return
        if (parts.isEmpty()) return
        val atUs = host.currentPositionUs()
        host.commit(VideoEdit.COPY_LOOK, value = LookPart.entries.filter { it in parts }.joinToString("_") { it.eventValue }) { it.copyLook(itemId, parts, atUs) }
        // Also when they already looked like this: what it says is true, and a tap always gets its answer.
        val others = host.currentProject()?.mainLookClips()?.count { it.id != itemId } ?: return
        host.showToast(ToastMessage.LookCopied(others))
    }
}
