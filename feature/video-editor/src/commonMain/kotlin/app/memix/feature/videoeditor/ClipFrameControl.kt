package app.memix.feature.videoeditor

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.ClipFitResult
import app.memix.core.domain.project.changedClipGeometryTools
import app.memix.core.domain.project.clampedForClip
import app.memix.core.domain.project.clipGeometry
import app.memix.core.domain.project.hasKeyframes
import app.memix.core.domain.project.mainClip
import app.memix.core.domain.project.pictureClip
import app.memix.core.domain.project.resetClipTransform
import app.memix.core.domain.project.setClipGeometry
import app.memix.core.domain.project.setClipTransform
import app.memix.core.domain.project.toggleClipFit
import app.memix.core.domain.video.ReadClipFrameUseCase
import app.memix.core.model.project.ClipFrameCatalog
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.SizeLadder
import app.memix.core.model.project.Transform
import app.memix.core.ui.panels.PositionLimit
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.changesPlace
import app.memix.core.ui.panels.limit
import app.memix.core.ui.panels.steppedBy
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * A clip's framing in the video editor (spec P4-16): the Crop screen of a main clip or an overlay, Fill or Fit of one main clip, and the Position panel, Reset and
 * the stage gestures of a selected main clip. Each committed change is one undo step. While a finger or a held arrow moves a main clip the preview draws it live
 * ([app.memix.core.domain.video.PreviewSession.previewClipFraming]; the selected clip is built movable for that) and the project changes on release only.
 */
internal class ClipFrameControl(
    private val host: EditorHost,
    private val readClipFrame: ReadClipFrameUseCase,
    private val decodeDispatcher: CoroutineDispatcher,
) {
    // A held Position arrow shows the clip live but hasn't been released: if its panel goes away first, the clip is drawn where it was.
    private var holdingArrow = false

    /** The Crop tool: opens the Crop screen at once over `surface-raised`, then fills it with the clip's frame (spec P4-16 → The Crop screen for a clip). */
    fun openCrop() {
        val project = host.currentProject() ?: return
        val itemId = host.uiState.selectedItemId ?: return
        val clip = project.pictureClip(itemId) ?: return
        val size = clip.source.pixelSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 } ?: return host.showToast(ToastMessage.Explain(Explanation.CROP_FRAME_FAILED))
        host.preview?.pause()
        val canvas = project.canvas
        host.updateUiState { it.copy(clipCrop = ClipCropUi(itemId, null, size, clip.edit ?: ImageEdit.NONE, canvas.widthPx.toFloat() / canvas.heightPx)) }
        host.scope.launch { loadFrame(clip) }
    }

    private suspend fun loadFrame(clip: MediaClip) {
        val read = readClipFrame(clip, host.currentPositionUs())
        val picture = (read as? Outcome.Success)?.let { runCatching { withContext(decodeDispatcher) { it.value.jpegBytes.decodeToImageBitmap() } }.getOrNull() }
        // A Close or an undo that came first leaves nothing to fill.
        val open = host.uiState.clipCrop?.takeIf { it.itemId == clip.id } ?: return
        if (picture == null) {
            host.updateUiState { it.copy(clipCrop = null) }
            return host.showToast(ToastMessage.Explain(Explanation.CROP_FRAME_FAILED))
        }
        host.updateUiState { it.copy(clipCrop = ClipCropUi(open.itemId, picture, open.pictureSize, open.initial, open.canvasAspect)) }
    }

    /** Done: the turns, mirrors and crop it ended with, as one "Crop" step (none when they are as they were). */
    fun cropDone(edit: ImageEdit) {
        val crop = host.uiState.clipCrop ?: return
        val itemId = crop.itemId
        host.updateUiState { it.copy(clipCrop = null) }
        host.returnFocusTo(FocusTarget.CROP_TOOL)
        val project = host.currentProject() ?: return
        val before = project.clipGeometry(itemId)
        val after = ClipGeometry(edit.quarterTurns, edit.flipH, edit.flipV, edit.crop)
        if (!host.commit(VideoEdit.CROP, loggedAs = changedClipGeometryTools(before, after)) { it.setClipGeometry(itemId, after) }) return
        host.showToast(ToastMessage.CropApplied, spokenOnly = true)
    }

    /** Close, back or Escape: nothing was applied. */
    fun cropClosed() {
        if (host.uiState.clipCrop == null) return
        host.updateUiState { it.copy(clipCrop = null) }
        host.returnFocusTo(FocusTarget.CROP_TOOL)
    }

    /** The Fill or Fit tool: switches the selected main clip only, or explains why it doesn't. */
    fun toggleFit() {
        val project = host.currentProject() ?: return
        val itemId = host.uiState.selectedItemId ?: return
        when (val result = project.toggleClipFit(itemId)) {
            is ClipFitResult.Changed -> host.commit(if (result.fit == FrameFit.FILL) VideoEdit.CLIP_FILL else VideoEdit.CLIP_FIT) { current ->
                (current.toggleClipFit(itemId) as? ClipFitResult.Changed)?.project ?: current
            }
            ClipFitResult.SameShape -> host.showToast(ToastMessage.Explain(Explanation.CLIP_FIT_SAME))
            ClipFitResult.Keyed -> host.showToast(ToastMessage.Explain(Explanation.CLIP_FIT_KEYED))
            ClipFitResult.NoClip -> Unit
        }
    }

    /** The Position tool of the selected main clip: the playhead goes into the clip, so the change can be seen. */
    fun openPosition() {
        val project = host.currentProject() ?: return
        val clip = host.uiState.selectedItemId?.let(project::mainClip) ?: return
        host.preview?.pause()
        val atUs = host.currentPositionUs()
        if (atUs < clip.startUs || atUs >= clip.startUs + clip.durationUs) host.preview?.seekTo(clip.startUs)
        host.updateUiState { it.copy(clipPosition = ClipPositionUi(clip.id, keyed = host.routesThroughKeyframes(clip.id))) }
    }

    fun closePosition() {
        cancelHeldArrow()
        if (host.uiState.clipPosition == null) return
        host.updateUiState { it.copy(clipPosition = null) }
        host.returnFocusTo(FocusTarget.POSITION_TOOL)
    }

    /** A held arrow that never got its release (panel closed, selection changed): the clip is drawn where it was. */
    fun cancelHeldArrow() {
        if (!holdingArrow) return
        holdingArrow = false
        host.uiState.selectedItemId?.let { host.preview?.previewClipFraming(it, null) }
    }

    /** A Position panel tap, or a held arrow's release ([repeats] steps): one step, or an explanation at a limit. */
    fun step(step: PositionStep, repeats: Int) {
        val clip = selectedClip() ?: return
        holdingArrow = false
        val stepped = placeNow(clip).steppedBy(step, repeats, SIZE_LADDER, centerRangeOf(clip.id))
        if (stepped == null) {
            host.preview?.previewClipFraming(clip.id, null)
            return host.showToast(ToastMessage.Explain(explanationOf(step.limit)))
        }
        if (!commitTransform(clip, stepped, if (step.changesPlace) VideoEdit.CLIP_POSITION else VideoEdit.CLIP_TRANSFORM)) return
        // The result is spoken, never only seen.
        val result = if (step.changesPlace) {
            ToastMessage.TextPositioned((stepped.centerX * PERCENT).roundToInt(), (stepped.centerY * PERCENT).roundToInt())
        } else {
            ToastMessage.TextTransformed((stepped.scale * PERCENT).roundToInt(), stepped.rotationDegrees.roundToInt())
        }
        host.showToast(result, spokenOnly = true)
    }

    /** A held Move arrow: the preview draws the clip [repeats] steps along; the release commits. */
    fun stepHeld(step: PositionStep, repeats: Int) {
        val clip = selectedClip() ?: return
        val stepped = placeNow(clip).steppedBy(step, repeats, SIZE_LADDER, centerRangeOf(clip.id)) ?: return
        holdingArrow = true
        host.preview?.previewClipFraming(clip.id, stepped.clampedForClip(centerRangeOf(clip.id)))
    }

    /** Reset: back at the standard place (100%, no turn, centered), one step; a keyed clip gets it at the playhead. */
    fun reset() {
        val clip = selectedClip() ?: return
        val standard = ClipFrameCatalog.STANDARD
        val recorded = if (host.routesThroughKeyframes(clip.id)) {
            host.commitLook(VideoEdit.CLIP_RESET_POSITION, clip.id) { it.copy(centerX = standard.centerX, centerY = standard.centerY, scale = standard.scale, rotationDegrees = standard.rotationDegrees) }
        } else {
            host.commit(VideoEdit.CLIP_RESET_POSITION) { it.resetClipTransform(clip.id) }
        }
        if (!recorded) host.showToast(ToastMessage.NothingToReset)
    }

    /** A drag, pinch or handle drag on main clip [itemId] began: playback pauses. */
    fun startGesture(itemId: String) {
        host.preview?.pause()
        if (host.uiState.selectedItemId != itemId) host.select(itemId)
    }

    /** The fingers put the clip at [transform]: the preview draws it at once, nothing is committed. */
    fun gestureMoved(itemId: String, transform: Transform) {
        host.preview?.previewClipFraming(itemId, transform.clampedForClip(centerRangeOf(itemId)))
    }

    /** The gesture ended at [transform]: one "Position and size" step. */
    fun endGesture(itemId: String, transform: Transform) {
        val clip = host.currentProject()?.mainClip(itemId)
        if (clip == null || !commitTransform(clip, transform, VideoEdit.CLIP_TRANSFORM)) host.preview?.previewClipFraming(itemId, null)
    }

    fun cancelGesture() {
        host.uiState.selectedItemId?.let { host.preview?.previewClipFraming(it, null) }
    }

    // False when it changed nothing (no step). Both paths store the same clamped place, the turn within −180°…180° included.
    private fun commitTransform(clip: MediaClip, transform: Transform, edit: VideoEdit): Boolean {
        val clamped = transform.clampedForClip(centerRangeOf(clip.id))
        // A keyed clip's every edit is a keyframe edit; the static setter would write a field its engine ignores (spec P4-02b D4).
        return if (host.routesThroughKeyframes(clip.id)) {
            host.commitLook(edit, clip.id) { it.copy(centerX = clamped.centerX, centerY = clamped.centerY, scale = clamped.scale, rotationDegrees = clamped.rotationDegrees) }
        } else {
            host.commit(edit) { it.setClipTransform(clip.id, clamped) }
        }
    }

    private fun selectedClip(): MediaClip? {
        val itemId = host.uiState.selectedItemId ?: return null
        return host.currentProject()?.mainClip(itemId)
    }

    // The clip's framing under the playhead: its own, or the keyframes' (spec P4-02b → Value panels while the item has keyframes).
    private fun placeNow(clip: MediaClip): Transform = host.lookNow(clip.id)?.transform ?: clip.transform

    // A keyed clip may leave the frame by half a frame (spec P4-02b Question 1).
    private fun centerRangeOf(itemId: String): ClosedFloatingPointRange<Float> =
        if (host.currentProject()?.hasKeyframes(itemId) == true) KeyframeCatalog.CENTER_RANGE else 0f..1f

    private fun explanationOf(limit: PositionLimit): Explanation = when (limit) {
        PositionLimit.SMALLEST -> Explanation.TEXT_SMALLEST
        PositionLimit.BIGGEST -> Explanation.TEXT_BIGGEST
        PositionLimit.EDGE -> Explanation.CLIP_EDGE
    }

    private companion object {
        const val PERCENT = 100
        val SIZE_LADDER = SizeLadder(ClipFrameCatalog.SIZE_STEPS)
    }
}
