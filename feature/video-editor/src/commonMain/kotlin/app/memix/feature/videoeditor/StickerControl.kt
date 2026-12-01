package app.memix.feature.videoeditor

import app.memix.core.domain.project.clampedForSticker
import app.memix.core.domain.project.setStickerOpacity
import app.memix.core.domain.project.setStickerTransform
import app.memix.core.domain.project.stickerItem
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.PhotoCatalog
import app.memix.core.model.project.SizeLadder
import app.memix.core.model.project.StickerAnimationCatalog
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.Transform
import app.memix.core.ui.panels.PositionLimit
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.changesPlace
import app.memix.core.ui.panels.limit
import app.memix.core.ui.panels.steppedBy
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The stickers on the stage (spec docs/ux/specs/P4-12-stickers-in-video.md → The stage, Panels): picking one, its gestures, its Position and Opacity panels. Each committed
 * change is one undo step. While a finger or a held arrow moves a sticker the preview leaves it out (the hide switch it shares with the captions) and the editor's stand-in
 * follows, so it never shows twice; the project changes on release only. The Opacity slider is seen live by the preview ([app.memix.core.domain.video.PreviewSession.previewOpacity]).
 * The panels are the overlays' ([OverlayPanelUi]); the selection says whose.
 */
internal class StickerControl(private val host: EditorHost) {
    // The stand-in waits for the preview to start and then finish catching up with its commit (the captions' rule).
    private var standInSawCatchUp = false
    private var standInTimeout: Job? = null

    // A held Position arrow shows the stand-in but hasn't been released yet: if its panel goes away first, the sticker must show again.
    private var holdingArrow = false

    /** The selected sticker, or null when the selection isn't one. */
    fun selectedSticker(): StickerItem? {
        val itemId = host.uiState.selectedItemId ?: return null
        return host.currentProject()?.stickerItem(itemId)
    }

    /** A tap on a sticker that isn't selected: pauses and selects it. */
    fun select(itemId: String) {
        cancelHeldArrow()
        host.preview?.pause()
        host.select(itemId)
    }

    /** A gesture on sticker [itemId] began: it's selected, and the preview leaves it to the stand-in until the release. */
    fun startGesture(itemId: String) {
        host.preview?.pause()
        if (host.uiState.selectedItemId != itemId) host.select(itemId)
        host.preview?.hideCaption(itemId)
    }

    /** The gesture ended at [transform]: "Position" when only the place changed, else "Size and rotation". */
    fun endGesture(itemId: String, transform: Transform) {
        val sticker = host.currentProject()?.stickerItem(itemId) ?: return showPreviewsSticker()
        val clamped = transform.clampedForSticker(centerRangeOf(itemId))
        val before = placeNow(sticker)
        val onlyMoved = clamped.scale == before.scale && clamped.rotationDegrees == before.rotationDegrees
        commitTransform(sticker, transform, if (onlyMoved) VideoEdit.POSITION_STICKER else VideoEdit.TRANSFORM_STICKER)
    }

    fun cancelGesture() = showPreviewsSticker()

    fun openPanel(panel: OverlayPanel) {
        val sticker = selectedSticker() ?: return
        // Opacity keeps playing, so the fade is seen; a keyed item's panel shows its values under the playhead, so the playhead waits too.
        val keyed = host.routesThroughKeyframes(sticker.id)
        if (panel != OverlayPanel.OPACITY || keyed) host.preview?.pause()
        showAtPlayhead(sticker)
        host.updateUiState { it.copy(overlayPanel = OverlayPanelUi(panel, sticker.id, opacityNow(sticker), keyed)) }
    }

    fun closePanel() {
        cancelHeldArrow()
        val panel = host.uiState.overlayPanel ?: return
        host.updateUiState { it.copy(overlayPanel = null) }
        host.returnFocusTo(if (panel.panel == OverlayPanel.OPACITY) FocusTarget.OPACITY_TOOL else FocusTarget.POSITION_TOOL)
    }

    /** A held arrow that never got its release (panel closed, selection changed): the sticker shows where it was. */
    fun cancelHeldArrow() {
        if (!holdingArrow) return
        clearStandIn()
        showPreviewsSticker()
    }

    /** The opacity slider moved to [opacity]: the preview shows it at once; nothing is committed yet. */
    fun opacityChanged(opacity: Float) {
        val panel = host.uiState.overlayPanel ?: return
        val value = opacity.coerceIn(if (host.routesThroughKeyframes(panel.itemId)) KeyframeCatalog.OPACITY_RANGE else StickerAnimationCatalog.OPACITY_RANGE)
        host.preview?.previewOpacity(panel.itemId, value)
        host.updateUiState { it.copy(overlayPanel = panel.copy(opacity = value)) }
    }

    /** The slider was let go (or stepped): one "Opacity" step, none if it is where it began. */
    fun opacityReleased() {
        val panel = host.uiState.overlayPanel ?: return
        val recorded = if (host.routesThroughKeyframes(panel.itemId)) {
            host.commitLook(VideoEdit.STICKER_OPACITY, panel.itemId, pausesPlayback = false) { it.copy(opacity = panel.opacity) }
        } else {
            host.commit(VideoEdit.STICKER_OPACITY, pausesPlayback = false) { it.setStickerOpacity(panel.itemId, panel.opacity) }
        }
        host.preview?.previewOpacity(panel.itemId, null)
        if (recorded) host.showToast(ToastMessage.OverlayOpacity((panel.opacity * PERCENT).roundToInt()), spokenOnly = true)
    }

    /** A Position panel tap, or a held arrow's release ([repeats] steps): one step, or an explanation at a limit. */
    fun step(step: PositionStep, repeats: Int) {
        val sticker = selectedSticker() ?: return
        val stepped = placeNow(sticker).steppedBy(step, repeats, SIZE_LADDER, centerRangeOf(sticker.id))
            ?: return host.showToast(ToastMessage.Explain(explanationOf(step.limit)))
        val edit = if (step.changesPlace) VideoEdit.POSITION_STICKER else VideoEdit.TRANSFORM_STICKER
        if (!commitTransform(sticker, stepped, edit)) return
        // The result is spoken, never only seen.
        val result = if (step.changesPlace) {
            ToastMessage.TextPositioned((stepped.centerX * PERCENT).roundToInt(), (stepped.centerY * PERCENT).roundToInt())
        } else {
            ToastMessage.TextTransformed((stepped.scale * PERCENT).roundToInt(), stepped.rotationDegrees.roundToInt())
        }
        host.showToast(result, spokenOnly = true)
    }

    /** A held Move arrow: the sticker shows [repeats] steps along in the stand-in; the release commits. */
    fun stepHeld(step: PositionStep, repeats: Int) {
        val sticker = selectedSticker() ?: return
        val stepped = placeNow(sticker).steppedBy(step, repeats, SIZE_LADDER, centerRangeOf(sticker.id)) ?: return
        host.preview?.hideCaption(sticker.id)
        holdingArrow = true
        showStandIn(StickerStandInUi(sticker.id, stepped.clampedForSticker(centerRangeOf(sticker.id)), opacityNow(sticker)), awaitingCommit = false)
    }

    /** The preview's catching-up state changed; once it has shown the stand-in's commit, the stand-in goes. */
    fun onPreviewCatchingUp(catchingUp: Boolean) {
        if (host.uiState.stickerStandIn == null) return
        if (catchingUp) standInSawCatchUp = true else if (standInSawCatchUp) clearStandIn()
    }

    /** The sticker a stand-in belongs to went (an undo): so does the stand-in. */
    fun dropStandInOf(vanished: (String) -> Boolean) {
        val standIn = host.uiState.stickerStandIn ?: return
        if (vanished(standIn.itemId)) clearStandIn()
    }

    // False when it changed nothing (no step).
    private fun commitTransform(sticker: StickerItem, transform: Transform, edit: VideoEdit): Boolean {
        val clamped = transform.clampedForSticker(centerRangeOf(sticker.id))
        host.preview?.hideCaption(sticker.id)
        // A keyed item's every edit is a keyframe edit; the static setter would write fields its engine ignores (spec D4).
        val recorded = if (host.routesThroughKeyframes(sticker.id)) {
            host.commitLook(edit, sticker.id) { it.copy(centerX = clamped.centerX, centerY = clamped.centerY, scale = clamped.scale, rotationDegrees = transform.rotationDegrees) }
        } else {
            host.commit(edit) { it.setStickerTransform(sticker.id, clamped) }
        }
        if (!recorded) {
            clearStandIn()
            showPreviewsSticker()
            return false
        }
        // The committed sticker stays drawn by the editor until the preview's new frame shows it.
        showStandIn(StickerStandInUi(sticker.id, clamped, opacityNow(sticker)), awaitingCommit = true)
        return true
    }

    // The sticker's place and opacity under the playhead: its own, or the keyframes' (spec P4-02b → Value panels while the item has keyframes).
    private fun placeNow(sticker: StickerItem): Transform = host.lookNow(sticker.id)?.transform ?: sticker.transform

    private fun opacityNow(sticker: StickerItem): Float = host.lookNow(sticker.id)?.opacity ?: sticker.opacity

    // A keyed item may leave the frame by half a frame (spec Question 1).
    private fun centerRangeOf(itemId: String): ClosedFloatingPointRange<Float> =
        if (host.routesThroughKeyframes(itemId)) KeyframeCatalog.CENTER_RANGE else 0f..1f

    // The preview draws every sticker again.
    private fun showPreviewsSticker() {
        host.preview?.hideCaption(null)
    }

    private fun showStandIn(standIn: StickerStandInUi, awaitingCommit: Boolean) {
        holdingArrow = !awaitingCommit
        standInSawCatchUp = false
        host.updateUiState { it.copy(stickerStandIn = standIn) }
        standInTimeout?.cancel()
        if (!awaitingCommit) return
        // Defensive: if the preview never reports catching up (it failed), the stand-in still goes.
        standInTimeout = host.scope.launch {
            delay(STAND_IN_TIMEOUT_MS)
            clearStandIn()
        }
    }

    private fun clearStandIn() {
        holdingArrow = false
        standInTimeout?.cancel()
        standInTimeout = null
        standInSawCatchUp = false
        if (host.uiState.stickerStandIn != null) host.updateUiState { it.copy(stickerStandIn = null) }
    }

    // Opening Position or Opacity with the playhead outside the sticker moves it to the sticker's start, so the change can be seen.
    private fun showAtPlayhead(sticker: StickerItem) {
        val atUs = host.currentPositionUs()
        if (atUs >= sticker.startUs && atUs < sticker.startUs + sticker.durationUs) return
        host.preview?.seekTo(sticker.startUs)
    }

    private fun explanationOf(limit: PositionLimit): Explanation = when (limit) {
        PositionLimit.SMALLEST -> Explanation.TEXT_SMALLEST
        PositionLimit.BIGGEST -> Explanation.TEXT_BIGGEST
        PositionLimit.EDGE -> Explanation.OVERLAY_EDGE
    }

    private companion object {
        const val PERCENT = 100
        const val STAND_IN_TIMEOUT_MS = 2_000L

        // The photo editor's size steps for a sticker (spec P2-03): the same 10% to 500% as the sticker range, so the two editors' Position panels read alike.
        val SIZE_LADDER = SizeLadder(PhotoCatalog.IMAGE_SIZE_STEPS)
    }
}
