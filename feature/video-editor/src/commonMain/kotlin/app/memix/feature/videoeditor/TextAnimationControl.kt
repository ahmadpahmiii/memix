package app.memix.feature.videoeditor

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.TextAnimationFrame
import app.memix.core.domain.project.animationOf
import app.memix.core.domain.project.applyTextLook
import app.memix.core.domain.project.animatedItem
import app.memix.core.domain.project.animationSet
import app.memix.core.domain.project.clearAnimations
import app.memix.core.domain.project.currentLookIn
import app.memix.core.domain.project.hasTransitionAfter
import app.memix.core.domain.project.hasTransitionBefore
import app.memix.core.domain.project.mainLookClips
import app.memix.core.domain.project.maxAnimationUs
import app.memix.core.domain.project.setAnimation
import app.memix.core.domain.project.setAnimationLength
import app.memix.core.domain.project.setAnimationSpeed
import app.memix.core.domain.project.sourceTimeOf
import app.memix.core.domain.project.textItem
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimKind
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TextLookCatalog
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.animations
import app.memix.core.model.project.geometry
import app.memix.core.model.text.graphemeEnds
import app.memix.core.ui.scene.SceneBitmap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The Looks tool of a caption and the Animate tool of a caption, a clip, an overlay or a sticker (spec docs/ux/specs/P4-11-text-animations-and-looks.md, L-43-clip-animations.md). A look tile, an animation tile, a Duration release, a loop speed and Clear
 * are one undo step each ("Look", "Text animation", "Animation length", "Animation speed", "Clear animation"); what each does, and what fits, is decided in `:core:domain`
 * (`TextAnimationEdits`): this only asks. Every change of animation plays on the stage once ([playWindow]); the last style used ([CaptionControl]) takes the look and the animations.
 *
 * The Looks tiles are drawn from one frame of the clip under the caption's midpoint, read from the engine's reader when the sheet opens and held until it closes.
 */
internal class TextAnimationControl(
    private val host: EditorHost,
    private val captions: CaptionControl,
    private val startThumbnails: StartThumbnailsUseCase,
    private val decodeDispatcher: CoroutineDispatcher,
) : AutoCloseable {
    private var reader: ThumbnailReader? = null
    private var frameLoad: Job? = null
    private val windowPlayer = WindowPlayer(host.scope) { host.preview?.asWindowPreview() }

    // ---- Looks ----------------------------------------------------------------------------------------------------------------

    /** The Looks tool of the selected caption: the sheet opens; the playhead moves to the caption when it is outside it. */
    fun openLooks() {
        val item = selectedText() ?: return
        val project = host.currentProject() ?: return
        host.preview?.pause()
        showAtPlayhead(item)
        host.updateUiState { it.copy(looksSheet = LooksSheetUi(item.id, sampleOf(item.text), item.currentLookIn(TextLookCatalog.all)?.id)) }
        loadFrame(project, item)
    }

    /** Close, the scrim, back or Escape: nothing changes; focus goes back to the tool. */
    fun closeLooks() {
        if (host.uiState.looksSheet == null) return
        releaseFrames()
        host.updateUiState { it.copy(looksSheet = null) }
        host.returnFocusTo(FocusTarget.LOOKS_TOOL)
    }

    /** A look tile: the whole look in one step, the sheet closes, and the stage plays the caption once when the look has an In. The tile of the current look does nothing. */
    fun pickLook(lookId: String) {
        val sheet = host.uiState.looksSheet ?: return
        val look = TextLookCatalog.byId(lookId) ?: return
        if (sheet.currentLookId == lookId) return
        val changed = host.commit(VideoEdit.TEXT_LOOK, value = lookId) { it.applyTextLook(sheet.itemId, look) }
        val item = host.currentProject()?.textItem(sheet.itemId)
        // The look's own lengths are remembered, not the ones fitted to this caption (a Typewriter's 0 resolves for the next caption's words).
        if (changed) captions.rememberStyle(look.style, TextAnimationSet(look.animIn, look.animOut, look.animLoop))
        releaseFrames()
        host.updateUiState { it.copy(looksSheet = null) }
        host.returnFocusTo(FocusTarget.LOOKS_TOOL)
        if (!changed || item == null) return
        host.showToast(ToastMessage.LookApplied, spokenOnly = true)
        if (item.animIn != null) playWindow(item, TextAnimKind.IN)
    }

    /** The project changed: the sheet follows its caption (which look it has now) and closes with it. */
    fun looksSyncedWith(sheet: LooksSheetUi?, project: Project): LooksSheetUi? {
        val shown = sheet ?: return null
        val item = project.textItem(shown.itemId)
        if (item == null) return null
        return shown.copy(currentLookId = item.currentLookIn(TextLookCatalog.all)?.id)
    }

    // ---- Animate --------------------------------------------------------------------------------------------------------------

    /** The Animate tool of the selected item: the panel opens on the first tab that has an animation, else In. */
    fun openAnimate() {
        val project = host.currentProject() ?: return
        val item = host.uiState.selectedItemId?.let(project::animatedItem) ?: return
        host.preview?.pause()
        showAtPlayhead(item)
        val first = TextAnimKind.entries.firstOrNull { item.animationOf(it) != null } ?: TextAnimKind.IN
        host.updateUiState { it.copy(animatePanel = panelOf(project, item, first)) }
    }

    /** Done, system back or Escape: the panel closes, the animations stay, the item stays selected. */
    fun closeAnimate() {
        if (host.uiState.animatePanel == null) return
        windowPlayer.stop()
        host.updateUiState { it.copy(animatePanel = null) }
        host.returnFocusTo(FocusTarget.ANIMATE_TOOL)
    }

    fun selectTab(kind: TextAnimKind) {
        val panel = host.uiState.animatePanel ?: return
        host.updateUiState { it.copy(animatePanel = panel.copy(tab = kind)) }
    }

    /** A tile of [kind]'s tab ([id] null is None): one step, then the stage plays it; the tile already chosen only replays it, with no step. */
    fun pick(kind: TextAnimKind, id: String?) {
        val panel = host.uiState.animatePanel ?: return
        val project = host.currentProject() ?: return
        val item = project.animatedItem(panel.itemId) ?: return
        val current = item.animationOf(kind)
        if (current?.id == id) {
            if (id != null) playWindow(item, kind)
            return
        }
        if (id != null && kind != TextAnimKind.LOOP && project.maxAnimationUs(item.id, kind) < TextAnimationCatalog.MIN_DURATION_US) {
            return host.showToast(ToastMessage.Explain(Explanation.ANIM_TOO_SHORT))
        }
        val value = id ?: "${kind.name.lowercase()}_none"
        if (!host.commit(if (panel.hasLetters) VideoEdit.TEXT_ANIMATION else VideoEdit.CLIP_ANIMATION, value = value) { it.setAnimation(item.id, kind, id) }) return
        remember(item.id)
        if (id != null) host.currentProject()?.animatedItem(item.id)?.let { playWindow(it, kind) }
    }

    /** The Duration slider moved: the readout follows (on the 0.1 s grid, up to what fits); nothing is committed yet. */
    fun lengthChanged(kind: TextAnimKind, durationUs: Long) {
        val panel = host.uiState.animatePanel ?: return
        val current = panel.animationOf(kind) ?: return
        val step = TextAnimationCatalog.DURATION_STEP_US
        val snapped = ((durationUs + step / 2) / step) * step
        val clamped = snapped.coerceIn(TextAnimationCatalog.MIN_DURATION_US, panel.maxUsOf(kind).coerceAtLeast(TextAnimationCatalog.MIN_DURATION_US))
        host.updateUiState { it.copy(animatePanel = panel.withAnimation(kind, current.copy(durationUs = clamped))) }
    }

    /** The slider was let go (or stepped): one "Animation length" step, none if it is where it began; the stage plays it. */
    fun lengthReleased(kind: TextAnimKind) {
        val panel = host.uiState.animatePanel ?: return
        val live = panel.animationOf(kind) ?: return
        val value = if (kind == TextAnimKind.IN) "in" else "out"
        val (edit, logged) = if (panel.hasLetters) VideoEdit.TEXT_ANIMATION_LENGTH to value else VideoEdit.CLIP_ANIMATION_LENGTH to "length_$value"
        if (!host.commit(edit, value = logged) { it.setAnimationLength(panel.itemId, kind, live.durationUs) }) return
        remember(panel.itemId)
        host.currentProject()?.animatedItem(panel.itemId)?.let { playWindow(it, kind) }
    }

    /** A loop speed segment: one "Animation speed" step, then the stage plays two cycles. */
    fun speedPicked(cycleUs: Long) {
        val panel = host.uiState.animatePanel ?: return
        val value = when (cycleUs) {
            TextAnimationCatalog.CYCLE_SLOW_US -> "slow"
            TextAnimationCatalog.CYCLE_FAST_US -> "fast"
            else -> "normal"
        }
        val (edit, logged) = if (panel.hasLetters) VideoEdit.TEXT_ANIMATION_SPEED to value else VideoEdit.CLIP_ANIMATION_SPEED to "speed_$value"
        if (!host.commit(edit, value = logged) { it.setAnimationSpeed(panel.itemId, cycleUs) }) return
        remember(panel.itemId)
        host.currentProject()?.animatedItem(panel.itemId)?.let { playWindow(it, TextAnimKind.LOOP) }
    }

    /** Clear: all three animations in one step, or a toast when there is nothing to clear. */
    fun clear() {
        val panel = host.uiState.animatePanel ?: return
        val item = host.currentProject()?.animatedItem(panel.itemId) ?: return
        if (item.animationSet()?.isEmpty == true) return host.showToast(ToastMessage.Explain(Explanation.ANIM_NOTHING_TO_CLEAR))
        val (edit, logged) = if (panel.hasLetters) VideoEdit.TEXT_ANIMATION_CLEAR to null else VideoEdit.CLIP_ANIMATION_CLEAR to "clear"
        if (!host.commit(edit, value = logged) { it.clearAnimations(item.id) }) return
        remember(item.id)
    }

    /** The project changed (an edit, undo or redo): the panel follows its item, and closes when it is gone. */
    fun animateSyncedWith(panel: AnimatePanelUi?, project: Project): AnimatePanelUi? {
        val shown = panel ?: return null
        val item = project.animatedItem(shown.itemId) ?: return null
        return panelOf(project, item, shown.tab)
    }

    /** The project was shown: when the sheet went away with its caption, the frame reader goes too. */
    fun onProjectShown() {
        if (host.uiState.looksSheet == null && reader != null) releaseFrames()
    }

    override fun close() {
        windowPlayer.stop()
        releaseFrames()
    }

    // ---- Shared ---------------------------------------------------------------------------------------------------------------

    private fun panelOf(project: Project, item: TimelineItem, tab: TextAnimKind) = AnimatePanelUi(
        itemId = item.id,
        tab = tab,
        animIn = item.animationOf(TextAnimKind.IN)?.takeIf { TextAnimationCatalog.isKnown(TextAnimKind.IN, it.id) },
        animOut = item.animationOf(TextAnimKind.OUT)?.takeIf { TextAnimationCatalog.isKnown(TextAnimKind.OUT, it.id) },
        animLoop = item.animationOf(TextAnimKind.LOOP)?.takeIf { TextAnimationCatalog.isKnown(TextAnimKind.LOOP, it.id) },
        maxInUs = project.maxAnimationUs(item.id, TextAnimKind.IN),
        maxOutUs = project.maxAnimationUs(item.id, TextAnimKind.OUT),
        hasLetters = item is TextItem,
        transitionIn = project.hasTransitionBefore(item.id),
        transitionOut = project.hasTransitionAfter(item.id),
    )

    private fun AnimatePanelUi.withAnimation(kind: TextAnimKind, anim: TextAnim): AnimatePanelUi = when (kind) {
        TextAnimKind.IN -> copy(animIn = anim)
        TextAnimKind.OUT -> copy(animOut = anim)
        TextAnimKind.LOOP -> copy(animLoop = anim)
    }

    // The last style used carries the caption's animations too, and None takes one out of it (spec → Entry and exit).
    private fun remember(itemId: String) {
        val item = host.currentProject()?.textItem(itemId) ?: return
        captions.rememberStyle(item.style, item.animations)
    }

    // The first 14 user-perceived characters of the words on one line, then an ellipsis (spec → The Looks sheet).
    private fun sampleOf(text: String): String {
        val oneLine = text.replace('\n', ' ').trim()
        val ends = oneLine.graphemeEnds()
        return if (ends.size <= SAMPLE_CLUSTERS) oneLine else oneLine.substring(0, ends[SAMPLE_CLUSTERS - 1]) + ELLIPSIS
    }

    private fun showAtPlayhead(item: TimelineItem) {
        val atUs = host.currentPositionUs()
        if (atUs >= item.startUs && atUs < item.startUs + item.durationUs) return
        host.preview?.seekTo(item.startUs)
    }

    private fun selectedText(): TextItem? {
        val itemId = host.uiState.selectedItemId ?: return null
        return host.currentProject()?.textItem(itemId)
    }

    /**
     * Plays the part of the item that shows [kind]'s animation once, then pauses (spec → Interactions): In from the item's start to 0.5 s past the In, Out from 0.5 s
     * before the Out to the item's end, Loop two cycles from the start (4 s at most). A tap on the stage (pause) or the limit ends it sooner.
     */
    private fun playWindow(item: TimelineItem, kind: TextAnimKind) {
        val set = item.animationSet() ?: return
        val endUs = item.startUs + item.durationUs
        val inUs = TextAnimationFrame.effectiveInUs(set.animIn, set.animOut, item.durationUs)
        val outUs = TextAnimationFrame.effectiveOutUs(set.animIn, set.animOut, item.durationUs)
        val (fromUs, toUs) = when (kind) {
            TextAnimKind.IN -> item.startUs to minOf(item.startUs + inUs + AFTER_US, endUs)
            TextAnimKind.OUT -> maxOf(endUs - outUs - BEFORE_US, item.startUs) to endUs
            TextAnimKind.LOOP -> item.startUs to minOf(item.startUs + loopWindowUs(set.animLoop), endUs)
        }
        windowPlayer.play(fromUs, toUs)
    }

    private fun loopWindowUs(loop: TextAnim?): Long {
        val cycles = if (loop == null || loop.id == TextAnimationCatalog.LOOP_SHAKE) SHAKE_WINDOW_US else 2 * loop.durationUs
        return minOf(cycles, MAX_LOOP_WINDOW_US)
    }

    // One frame of the clip under the caption's midpoint (the first clip when none is), asked for once.
    private fun loadFrame(project: Project, item: TextItem) {
        val atUs = item.startUs + item.durationUs / 2
        val clips = project.mainLookClips()
        val clip = clips.firstOrNull { atUs >= it.startUs && atUs < it.startUs + it.durationUs } ?: clips.firstOrNull() ?: return
        val timeUs = sourceTimeOf(clip, atUs.coerceIn(clip.startUs, clip.startUs + clip.durationUs))
        frameLoad?.cancel()
        frameLoad = host.scope.launch {
            val picture = readFrame(clip, timeUs) ?: return@launch
            host.updateUiState { it.copy(looksSheet = it.looksSheet?.copy(frame = TextLookFrame(picture))) }
        }
    }

    private suspend fun readFrame(clip: MediaClip, timeUs: Long): SceneBitmap? {
        val frameReader = reader ?: startThumbnails().also { reader = it }
        val read = frameReader.frame(clip.source, timeUs, FRAME_LONG_SIDE_PX, clip.geometry) as? Outcome.Success ?: return null
        return try {
            val image = withContext(decodeDispatcher) { read.value.jpegBytes.decodeToImageBitmap() }
            SceneBitmap(image, PixelSize(image.width, image.height))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The engine wrote these bytes itself, so this is unexpected; the tiles stay plain squares.
            null
        }
    }

    // Lets go of the reader whenever the sheet is gone, by whatever route.
    private fun releaseFrames() {
        frameLoad?.cancel()
        reader?.close()
        reader = null
    }

    private companion object {
        /** The tiles are 104 dp wide; a frame this big is sharp on the densest phones and small enough to hold. */
        const val FRAME_LONG_SIDE_PX = 512
        const val SAMPLE_CLUSTERS = 14
        const val ELLIPSIS = "…"
        const val AFTER_US = 500_000L
        const val BEFORE_US = 500_000L
        const val SHAKE_WINDOW_US = 2_000_000L
        const val MAX_LOOP_WINDOW_US = 4_000_000L
    }
}
