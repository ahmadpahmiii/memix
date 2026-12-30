package app.memix.feature.videoeditor

import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.QuickCaptionRequest
import app.memix.core.domain.project.TEXT_SIZE_LADDER
import app.memix.core.domain.project.addText
import app.memix.core.domain.project.addTopAndBottomText
import app.memix.core.domain.project.clampedForText
import app.memix.core.domain.project.editText
import app.memix.core.domain.project.setCaptionStyle
import app.memix.core.domain.project.setTextTransform
import app.memix.core.domain.project.textItem
import app.memix.core.domain.project.textLandingCenterY
import app.memix.core.domain.project.textLandingSpan
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.template.QuickSlot
import app.memix.core.domain.template.fillWords
import app.memix.core.domain.template.fitWords
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.CaptionAlign
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionShadow
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.MemeShortcutCatalog
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.Transform
import app.memix.core.ui.panels.PositionLimit
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.changesPlace
import app.memix.core.ui.panels.limit
import app.memix.core.ui.panels.steppedBy
import app.memix.core.ui.text.EntryWords
import app.memix.core.ui.text.QuickCaptionEntry
import app.memix.core.ui.text.QuickCaptionStep
import app.memix.core.ui.text.TextEntryUi
import app.memix.core.ui.text.TextSlider
import app.memix.feature.videoeditor.timeline.nameOf
import kotlin.math.roundToInt
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The captions (spec P1-10): typing, the Style and Position panels, gestures on the preview and the stand-in that
 * draws a caption while it's edited. Each committed change is one undo step and one preview update; while typing,
 * dragging or holding, only the stand-in changes, never the project.
 */
internal class CaptionControl(private val host: EditorHost) {
    private var nextEntrySerial = 0L

    // The words in the field now; read once, when typing commits.
    private var entryText = ""

    // The last style picked in this editor visit: a new caption takes it (spec → Landing → Style).
    private var lastStyle: CaptionStyle = CaptionCatalog.defaultStyle

    // And the animations that went with it (P4-11): None in the Animate panel takes one out of here too.
    private var lastAnimations: TextAnimationSet = TextAnimationSet.None

    // The stand-in waits for the preview to start and then finish catching up with its commit.
    private var standInSawCatchUp = false
    private var standInTimeout: Job? = null

    /** The Text tool: typing a new caption, in the last style, at the first free slot over the playhead. */
    fun startNew() {
        val project = host.currentProject() ?: return
        host.preview?.pause()
        val atUs = host.currentPositionUs()
        val transform = Transform(centerX = 0.5f, centerY = project.textLandingCenterY(atUs))
        entryText = ""
        host.updateUiState { it.copy(textEntry = TextEntryUi(nextEntrySerial++, itemId = null, initialText = "", lastStyle, transform)) }
    }

    /** The Top & bottom tool (spec P4-14): typing the top line first, in the last style, at the top slot. */
    fun startQuick() {
        host.currentProject() ?: return
        host.preview?.pause()
        entryText = ""
        host.updateUiState { it.copy(textEntry = quickEntry(QuickCaptionStep.TOP, topText = "")) }
    }

    /** Next or Skip on the top line: the field clears for the bottom line and the top one stays on the stage. */
    fun advanceQuick() {
        val entry = host.uiState.textEntry ?: return
        if (entry.quick?.step != QuickCaptionStep.TOP) return
        val topText = entryText
        entryText = ""
        host.updateUiState { it.copy(textEntry = quickEntry(QuickCaptionStep.BOTTOM, topText)) }
    }

    private fun quickEntry(step: QuickCaptionStep, topText: String): TextEntryUi {
        val centerY = if (step == QuickCaptionStep.TOP) MemeShortcutCatalog.TOP_CAPTION_CENTER_Y else MemeShortcutCatalog.BOTTOM_CAPTION_CENTER_Y
        return TextEntryUi(nextEntrySerial++, itemId = null, initialText = "", lastStyle, Transform(centerX = 0.5f, centerY = centerY), QuickCaptionEntry(step, topText))
    }

    /** Edit text, or a tap on the selected caption: typing its words, with the preview leaving it to the stand-in. */
    fun editSelected() {
        val item = selectedText() ?: return
        host.preview?.pause()
        showAtPlayhead(item)
        host.preview?.hideCaption(item.id)
        entryText = item.text
        host.updateUiState { it.copy(textEntry = TextEntryUi(nextEntrySerial++, item.id, item.text, item.style, item.transform), textPanel = null) }
    }

    // The words of a template's or a copied meme's place being typed (L-25), and who remembers what was typed.
    private var typedSlot: TypedSlot? = null

    private class TypedSlot(val slot: QuickSlot.Words, val measure: CaptionBlockMeasure, val onTyped: (String) -> Unit)

    /** Typing new words for [slot]: the caption stays on the stage until the first letter, and stays for good when nothing is typed. */
    fun typeWords(slot: QuickSlot.Words, typedBefore: String, hasNext: Boolean, measure: CaptionBlockMeasure, onTyped: (String) -> Unit) {
        val project = host.currentProject() ?: return
        val item = project.textItem(slot.itemId) ?: return
        if (host.uiState.textEntry != null) return
        host.preview?.pause()
        host.select(item.id)
        showAtPlayhead(item)
        host.preview?.hideCaption(item.id)
        entryText = typedBefore
        typedSlot = TypedSlot(slot, measure, onTyped)
        val size = PixelSize(project.canvas.widthPx, project.canvas.heightPx)
        val fit = { typed: String -> if (typed.isBlank()) EntryWords(item.text, item.transform) else fitWords(slot, typed, item.style, item.transform, size, measure).let { EntryWords(it.text, it.transform) } }
        val entry = TextEntryUi(nextEntrySerial++, item.id, typedBefore, item.style, item.transform, hasNext = hasNext, sample = item.text.replace('\n', ' '), fit = fit)
        host.updateUiState { it.copy(textEntry = entry, textPanel = null) }
    }

    /** Next or Skip while a template's words are typed: puts them in and answers whose they were. Null for any other typing. */
    fun advanceSlot(): QuickSlot.Words? {
        val slot = typedSlot?.slot ?: return null
        commitEntry()
        return slot
    }

    fun changeEntry(text: String) {
        entryText = text
    }

    /** Every way out of typing keeps the words (spec → Typing → commit). Returns false when nothing was being typed. */
    fun commitEntry(): Boolean {
        val entry = host.uiState.textEntry ?: return false
        host.updateUiState { it.copy(textEntry = null) }
        val text = entryText
        val itemId = entry.itemId
        val quick = entry.quick
        val typed = typedSlot
        typedSlot = null
        when {
            typed != null -> commitWords(typed, text)
            quick != null -> addQuick(text, quick, entry.style)
            itemId == null -> addNew(text, entry)
            else -> commitEdit(itemId, text)
        }
        return true
    }

    fun openPanel(panel: TextPanel) {
        val item = selectedText() ?: return
        host.preview?.pause()
        showAtPlayhead(item)
        host.updateUiState { it.copy(textPanel = panel) }
    }

    fun closePanel() {
        val panel = host.uiState.textPanel ?: return
        host.updateUiState { it.copy(textPanel = null) }
        host.returnFocusTo(if (panel == TextPanel.STYLE) FocusTarget.STYLE_TOOL else FocusTarget.POSITION_TOOL)
    }

    fun setFont(fontId: String) = restyle(VideoEdit.TEXT_FONT, font = fontId) { it.copy(fontId = fontId) }

    fun setColor(argb: Long) = restyle(VideoEdit.TEXT_COLOR) { it.copy(color = ArgbColor(argb)) }

    fun setOutline(argb: Long?) = restyle(VideoEdit.TEXT_OUTLINE) { it.copy(outlineColor = argb?.let(::ArgbColor)) }

    fun setShadow(shadow: CaptionShadow?) = restyle(VideoEdit.TEXT_SHADOW) { it.copy(shadow = shadow) }

    fun setBox(box: CaptionBox?) = restyle(VideoEdit.TEXT_BOX) { it.copy(box = box) }

    fun setAlign(align: CaptionAlign) = restyle(VideoEdit.TEXT_ALIGN) { it.copy(align = align) }

    /** A Style slider under the finger (L-44): the stand-in shows the caption with [value]; the release commits. */
    fun slide(slider: TextSlider, value: Float) {
        val item = selectedText() ?: return
        host.preview?.hideCaption(item.id)
        showStandIn(item.copy(style = slider.setIn(item.style, value), transform = placeNow(item)), awaitingCommit = false)
    }

    /** A Style slider was let go at [value]: one step, or nothing when it is where it started. */
    fun slideEnd(slider: TextSlider, value: Float) {
        val item = selectedText() ?: return
        if (slider.valueIn(item.style) == value) {
            clearStandIn()
            host.preview?.hideCaption(null)
            return
        }
        val edit = when (slider) {
            TextSlider.LETTER_SPACING -> VideoEdit.TEXT_LETTER_SPACING
            TextSlider.LINE_SPACING -> VideoEdit.TEXT_LINE_SPACING
            TextSlider.CURVE -> VideoEdit.TEXT_CURVE
        }
        restyle(edit) { slider.setIn(it, value) }
    }

    /** The style and animations of a caption the user just set: the next new caption takes them (spec P4-11 → Entry and exit). */
    fun rememberStyle(style: CaptionStyle, animations: TextAnimationSet) {
        lastStyle = style
        lastAnimations = animations
    }

    /** A Position panel tap, or a held arrow's release ([repeats] steps): one step, or an explanation at a limit. */
    fun step(step: PositionStep, repeats: Int) {
        val item = selectedText() ?: return
        val stepped = placeNow(item).steppedBy(step, repeats, TEXT_SIZE_LADDER, centerRangeOf(item.id))
        if (stepped == null) return host.showToast(ToastMessage.Explain(explanationOf(step.limit)))
        val edit = if (step.changesPlace) VideoEdit.POSITION_TEXT else VideoEdit.TRANSFORM_TEXT
        if (!commitTransform(item, stepped, edit)) return
        // The result is spoken, never only seen (P1-10 review P3).
        val result = if (step.changesPlace) {
            ToastMessage.TextPositioned((stepped.centerX * PERCENT).roundToInt(), (stepped.centerY * PERCENT).roundToInt())
        } else {
            ToastMessage.TextTransformed(stepped.scalePercent, stepped.rotationDegrees.roundToInt())
        }
        host.showToast(result, spokenOnly = true)
    }

    /** A held Move arrow: the caption shows [repeats] steps along in the stand-in; the release commits. */
    fun stepHeld(step: PositionStep, repeats: Int) {
        val item = selectedText() ?: return
        val stepped = placeNow(item).steppedBy(step, repeats, TEXT_SIZE_LADDER, centerRangeOf(item.id)) ?: return
        host.preview?.hideCaption(item.id)
        showStandIn(item.copy(transform = stepped), awaitingCommit = false)
    }

    /** A tap on caption [itemId] on the preview: selects it; on the selected caption, typing starts. */
    fun tap(itemId: String) {
        host.preview?.pause()
        if (host.uiState.selectedItemId == itemId) return editSelected()
        host.select(itemId)
    }

    /** A gesture on caption [itemId] began: it's selected, and the preview leaves it to the stand-in until the release. */
    fun startGesture(itemId: String) {
        host.preview?.pause()
        if (host.uiState.selectedItemId != itemId) host.select(itemId)
        host.preview?.hideCaption(itemId)
    }

    /** The gesture ended at [transform]: "Position" when only the place changed, else "Size and rotation". */
    fun endGesture(itemId: String, transform: Transform) {
        val item = host.currentProject()?.textItem(itemId) ?: return
        val clamped = transform.clampedForText(centerRangeOf(itemId))
        val before = placeNow(item)
        val onlyMoved = clamped.scale == before.scale && clamped.rotationDegrees == before.rotationDegrees
        commitTransform(item, clamped, if (onlyMoved) VideoEdit.POSITION_TEXT else VideoEdit.TRANSFORM_TEXT)
    }

    fun cancelGesture() {
        host.preview?.hideCaption(null)
    }

    /** The preview's catching-up state changed; once it has shown the stand-in's commit, the stand-in goes. */
    fun onPreviewCatchingUp(catchingUp: Boolean) {
        if (host.uiState.captionStandIn == null) return
        if (catchingUp) standInSawCatchUp = true else if (standInSawCatchUp) clearStandIn()
    }

    private fun addNew(text: String, entry: TextEntryUi) {
        if (text.isBlank()) return host.returnFocusTo(FocusTarget.TEXT_TOOL)
        val project = host.currentProject() ?: return
        val atUs = host.currentPositionUs()
        val itemId = host.newId()
        val added = host.commit(VideoEdit.ADD_TEXT, font = entry.style.fontId) {
            it.addText(text, entry.style, atUs, itemId, newTrackId = host.newId(), animations = lastAnimations)
        }
        if (!added) return
        val item = host.currentProject()?.textItem(itemId) ?: return
        val landed = host.newLanding(persistentSetOf(itemId))
        host.updateUiState { it.withSelection(itemId, host.currentProject()).copy(landed = landed) }
        showCommittedStandIn(item)
        host.showToast(ToastMessage.TextAdded(textLandingSpan(atUs, project.videoLengthUs()).first), spokenOnly = true)
        host.returnFocusTo(FocusTarget.SELECTED_CAPTION)
    }

    // Both lines span the main clip under the playhead, in one step; the bottom one is selected (spec P4-14 → What lands).
    private fun addQuick(typed: String, quick: QuickCaptionEntry, style: CaptionStyle) {
        val top = if (quick.step == QuickCaptionStep.TOP) typed else quick.topText
        val bottom = if (quick.step == QuickCaptionStep.BOTTOM) typed else ""
        val hasTop = top.isNotBlank()
        val hasBottom = bottom.isNotBlank()
        if (!hasTop && !hasBottom) return host.returnFocusTo(FocusTarget.QUICK_CAPTION_TOOL)
        val request = QuickCaptionRequest(top, bottom, style, lastAnimations, host.newId(), host.newId(), host.newId(), host.newId())
        val atUs = host.currentPositionUs()
        val lines = when {
            hasTop && hasBottom -> "both"
            hasTop -> "top"
            else -> "bottom"
        }
        if (!host.commit(VideoEdit.QUICK_CAPTION, font = style.fontId, value = lines) { it.addTopAndBottomText(request, atUs) }) return
        val selectedId = if (hasBottom) request.bottomId else request.topId
        val landed = host.newLanding(if (hasTop && hasBottom) persistentSetOf(request.topId, request.bottomId) else persistentSetOf(selectedId))
        host.updateUiState { it.withSelection(selectedId, host.currentProject()).copy(landed = landed) }
        host.currentProject()?.textItem(selectedId)?.let(::showCommittedStandIn)
        host.showToast(ToastMessage.QuickCaptionAdded, spokenOnly = true)
        host.returnFocusTo(FocusTarget.SELECTED_CAPTION)
    }

    private fun commitWords(typed: TypedSlot, text: String) {
        val filled = text.isNotBlank() && host.commit(VideoEdit.EDIT_TEXT) { it.fillWords(typed.slot, text, typed.measure) }
        if (!filled) return host.preview?.hideCaption(null) ?: Unit
        typed.onTyped(text)
        host.currentProject()?.textItem(typed.slot.itemId)?.let(::showCommittedStandIn)
    }

    private fun commitEdit(itemId: String, text: String) {
        val before = host.currentProject()?.textItem(itemId) ?: return host.preview?.hideCaption(null) ?: Unit
        val name = host.uiState.timeline.nameOf(itemId)
        // Cleared to blank, the caption goes, as one Delete step (undo brings it back).
        val edit = if (text.isBlank()) VideoEdit.DELETE else VideoEdit.EDIT_TEXT
        if (!host.commit(edit) { it.editText(itemId, text) }) {
            host.preview?.hideCaption(null)
            return
        }
        if (edit == VideoEdit.DELETE) {
            host.select(null)
            host.announce(VideoEdit.DELETE, name)
            return
        }
        showCommittedStandIn(before.copy(text = text))
        host.returnFocusTo(FocusTarget.SELECTED_CAPTION)
    }

    private fun restyle(edit: VideoEdit, font: String? = null, change: (CaptionStyle) -> CaptionStyle) {
        val item = selectedText() ?: return
        val style = change(item.style)
        lastStyle = style
        // Tapping the selected option changes nothing and records nothing (spec → Style panel).
        if (style == item.style) return
        host.preview?.hideCaption(item.id)
        if (!host.commit(edit, pausesPlayback = true, font = font) { it.setCaptionStyle(item.id, style) }) return
        showCommittedStandIn(item.copy(style = style, transform = placeNow(item)))
    }

    // False when it changed nothing (no step).
    private fun commitTransform(item: TextItem, transform: Transform, edit: VideoEdit): Boolean {
        val clamped = transform.clampedForText(centerRangeOf(item.id))
        // A keyed item's every edit is a keyframe edit; the static setter would write fields its engine ignores (spec D4).
        val recorded = if (host.routesThroughKeyframes(item.id)) {
            host.commitLook(edit, item.id) { it.copy(centerX = clamped.centerX, centerY = clamped.centerY, scale = clamped.scale, rotationDegrees = transform.rotationDegrees) }
        } else {
            host.commit(edit) { it.setTextTransform(item.id, transform) }
        }
        if (!recorded) {
            clearStandIn()
            host.preview?.hideCaption(null)
            return false
        }
        showCommittedStandIn(item.copy(transform = clamped))
        return true
    }

    // The committed caption stays drawn by the editor until the preview's new frame shows it.
    private fun showCommittedStandIn(item: TextItem) = showStandIn(item, awaitingCommit = true)

    private fun showStandIn(item: TextItem, awaitingCommit: Boolean) {
        val canvas = host.uiState.canvas ?: return
        val measure = host.uiState.captionMeasure ?: return
        val caption = CaptionUi(
            item.id, item.text, item.style, item.transform, item.startUs, item.startUs + item.durationUs,
            measure.blockOf(item.text, item.style, canvas.widthPx, canvas.heightPx),
        )
        standInSawCatchUp = false
        host.updateUiState { it.copy(captionStandIn = caption) }
        standInTimeout?.cancel()
        if (!awaitingCommit) return
        // Defensive: if the preview never reports catching up (it failed), the stand-in still goes.
        standInTimeout = host.scope.launch {
            delay(STAND_IN_TIMEOUT_MS)
            clearStandIn()
        }
    }

    private fun clearStandIn() {
        standInTimeout?.cancel()
        standInTimeout = null
        standInSawCatchUp = false
        if (host.uiState.captionStandIn != null) host.updateUiState { it.copy(captionStandIn = null) }
    }

    // Opening Edit text, Style or Position with the playhead outside the caption moves it to the caption's start, so the
    // change can be seen (spec → Entry and exit).
    private fun showAtPlayhead(item: TextItem) {
        val atUs = host.currentPositionUs()
        if (atUs >= item.startUs && atUs < item.startUs + item.durationUs) return
        host.preview?.seekTo(item.startUs)
    }

    // The caption's place under the playhead: its own, or the keyframes' (spec P4-02b).
    private fun placeNow(item: TextItem): Transform = host.lookNow(item.id)?.transform ?: item.transform

    // A keyed item may leave the frame by half a frame (spec Question 1).
    private fun centerRangeOf(itemId: String): ClosedFloatingPointRange<Float> =
        if (host.routesThroughKeyframes(itemId)) KeyframeCatalog.CENTER_RANGE else 0f..1f

    private fun selectedText(): TextItem? {
        val itemId = host.uiState.selectedItemId ?: return null
        return host.currentProject()?.textItem(itemId)
    }

    private fun explanationOf(limit: PositionLimit): Explanation = when (limit) {
        PositionLimit.SMALLEST -> Explanation.TEXT_SMALLEST
        PositionLimit.BIGGEST -> Explanation.TEXT_BIGGEST
        PositionLimit.EDGE -> Explanation.TEXT_EDGE
    }

    private val Transform.scalePercent: Int get() = (scale * PERCENT).roundToInt()

    private companion object {
        const val PERCENT = 100
        const val STAND_IN_TIMEOUT_MS = 2_000L
    }
}
