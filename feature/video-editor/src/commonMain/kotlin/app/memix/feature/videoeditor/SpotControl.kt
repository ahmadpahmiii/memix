package app.memix.feature.videoeditor

import app.memix.core.domain.EditorTool
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.SpotAt
import app.memix.core.domain.project.addCensor
import app.memix.core.domain.project.boxIn
import app.memix.core.domain.project.canReframe
import app.memix.core.domain.project.canvasSpotOf
import app.memix.core.domain.project.canvasSpotOfCensor
import app.memix.core.domain.project.censorSpotOf
import app.memix.core.domain.project.effectItem
import app.memix.core.domain.project.followSpot
import app.memix.core.domain.project.insideCanvas
import app.memix.core.domain.project.isMoving
import app.memix.core.domain.project.keyableClip
import app.memix.core.domain.project.mainClip
import app.memix.core.domain.project.mainClipAt
import app.memix.core.domain.project.moveCensor
import app.memix.core.domain.project.pictureBoxOf
import app.memix.core.domain.project.projectTimeOf
import app.memix.core.domain.project.reframe
import app.memix.core.domain.project.removeCensor
import app.memix.core.domain.project.setClipCensorMode
import app.memix.core.domain.project.setEffectSpot
import app.memix.core.domain.project.showingWhole
import app.memix.core.domain.project.sourceTimeOf
import app.memix.core.domain.project.spotIn
import app.memix.core.domain.spot.FindHeadsUseCase
import app.memix.core.domain.spot.GrayPicture
import app.memix.core.domain.spot.PictureBox
import app.memix.core.domain.spot.Sight
import app.memix.core.domain.spot.SpotTracker
import app.memix.core.domain.spot.followSubject
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.CensorPlace
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import app.memix.core.model.project.SizeLadder
import app.memix.core.model.project.Transform
import app.memix.core.model.project.geometry
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.steppedBy
import app.memix.feature.videoeditor.timeline.ItemUi
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.min
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Pick a spot (L-30, spec docs/ux/specs/L-30-pick-a-spot.md): a square the user drops on a face or an object. On a Motion effect, Done makes the effect happen there. On a sticker or caption,
 * Follow looks through the main clip for what is in the square and moves the item along with it, as keyframes. On a clip, the square is a censor that follows what it hides (L-46, spec
 * docs/ux/specs/L-46-censor-that-follows.md). Memix proposes the biggest face; the pictures are read and looked at on the phone.
 */
internal class SpotControl(
    private val host: EditorHost,
    private val startThumbnails: StartThumbnailsUseCase,
    private val findHeads: FindHeadsUseCase,
    private val decodeDispatcher: CoroutineDispatcher,
) {
    private var finding: Job? = null
    private var following: Job? = null
    private var playing: Job? = null

    // Where the square was when a Move arrow went down: a held arrow counts its steps from there.
    private var heldFrom: EffectSpot? = null

    fun open() {
        val project = host.currentProject() ?: return
        val item = host.uiState.selectedItemId?.let(host.uiState.timeline::item) ?: return
        val effect = project.effectItem(item.id)
        val atUs = pauseInside(item)
        // Picked on the plain picture: with the effect on, what is under the square would have moved.
        if (effect != null) host.preview?.previewEffectIntensity(item.id, 0f)
        host.updateUiState { it.copy(spotPanel = SpotUi(item.id, follows = effect == null, spot = effect?.spot ?: EffectSpot())) }
        proposeHeads(project, atUs, mayMove = effect?.spot == null)
    }

    /** Auto reframe on a main video clip (L-51): its whole picture shows while the square is put on who must stay in the frame. */
    fun openReframe() {
        val project = host.currentProject() ?: return
        val item = host.uiState.selectedItemId?.let(host.uiState.timeline::item) ?: return
        if (!project.canReframe(item.id)) return host.showToast(ToastMessage.Explain(Explanation.REFRAME_SAME))
        val atUs = pauseInside(item)
        val whole = project.showingWhole(item.id)
        host.preview?.update(whole)
        host.updateUiState { it.copy(spotPanel = SpotUi(item.id, follows = false, spot = EffectSpot(), reframes = true)) }
        proposeHeads(whole, atUs, mayMove = true, whole.mainClip(item.id))
    }

    // The square goes on a frame in which the item shows.
    private fun pauseInside(item: ItemUi): Long {
        playing?.cancel()
        host.preview?.pause()
        val nowUs = host.currentPositionUs()
        if (nowUs in item.startUs until item.endUs) return nowUs
        host.preview?.seekTo(item.startUs)
        return item.startUs
    }

    // The square moves to the biggest face, unless the item already has a spot or the user has moved it by then.
    private fun proposeHeads(project: Project, atUs: Long, mayMove: Boolean, clip: MediaClip? = project.mainClipAt(atUs)) {
        val opened = host.uiState.spotPanel ?: return
        finding?.cancel()
        finding = host.scope.launch {
            if (clip == null) return@launch
            val hidden = clip.censors.mapNotNull { project.canvasSpotOfCensor(clip, atUs, it.spotAt(sourceTimeOf(clip, atUs))) }
            val found = headsAt(project, clip, atUs)
            // A new square goes on a face that still shows.
            val spots = found.filterNot { opened.censor != null && mayMove && hidden.any { square -> project.covers(square, it) } }.toImmutableList()
            val panel = host.uiState.spotPanel?.takeIf { it.itemId == opened.itemId && spots.isNotEmpty() } ?: return@launch
            val moves = mayMove && panel.spot == opened.spot
            host.updateUiState { it.copy(spotPanel = panel.copy(heads = spots, spot = if (moves) spots.first() else panel.spot)) }
            if (moves) host.showToast(ToastMessage.SpotOnFace, spokenOnly = true)
        }
    }

    /** The heads in the main clip's picture at [atUs], biggest first; empty when none is found or it can't be read. */
    suspend fun headsAt(project: Project, atUs: Long): List<EffectSpot> = project.mainClipAt(atUs)?.let { headsAt(project, it, atUs) }.orEmpty()

    private suspend fun headsAt(project: Project, clip: MediaClip, atUs: Long): List<EffectSpot> {
        val reader = startThumbnails()
        val heads = try {
            reader.look(clip.source, sourceTimeOf(clip, atUs), clip.geometry, withHeads = true)?.heads.orEmpty()
        } finally {
            reader.close()
        }
        return heads.mapNotNull { project.canvasSpotOf(clip, atUs, it)?.insideCanvas() }
    }

    /** The square was dropped at [spot]. */
    fun moved(spot: EffectSpot) = place { spot }

    /** A Size button, a Move arrow or Center: the way without dragging. A held arrow shows its steps so far, and its release them all. */
    fun step(step: PositionStep, repeats: Int, isHeld: Boolean) {
        val from = heldFrom ?: host.uiState.spotPanel?.spot ?: return
        heldFrom = from.takeIf { isHeld }
        val stepped = Transform(from.centerX, from.centerY, from.size).steppedBy(step, repeats, SIZES) ?: return
        place { EffectSpot(stepped.centerX, stepped.centerY, stepped.scale) }
    }

    /** The next face Memix found, round and round. */
    fun nextHead() = place { panel -> panel.heads[(panel.heads.indexOf(panel.spot) + 1) % panel.heads.size] }

    private fun place(spotOf: (SpotUi) -> EffectSpot) {
        val panel = host.uiState.spotPanel?.takeIf { it.progress == null } ?: return
        host.updateUiState { it.copy(spotPanel = panel.copy(spot = spotOf(panel).insideCanvas())) }
    }

    /** Whole picture: the effect happens everywhere again. */
    fun useWholePicture() = land(null)

    /** Done on an effect or a still clip, Follow on a sticker, a caption or a video clip. */
    fun done() {
        val panel = host.uiState.spotPanel?.takeIf { it.progress == null } ?: return
        when {
            panel.censor?.isStill == true -> keepCensorStill()
            panel.censor != null -> followHidden(panel, panel.censor)
            panel.reframes -> reframe(panel)
            panel.follows -> follow(panel)
            else -> land(panel.spot)
        }
    }

    /** Back, Escape or Cancel: stops the following first, then closes; the item stays as it was. */
    fun cancel() {
        val panel = host.uiState.spotPanel ?: return
        following?.cancel()
        if (panel.progress != null) return host.updateUiState { it.copy(spotPanel = panel.copy(progress = null)) }
        close(panel)
    }

    private fun close(panel: SpotUi) {
        finding?.cancel()
        heldFrom = null
        host.currentProject()?.effectItem(panel.itemId)?.let { host.preview?.previewEffectIntensity(it.id, it.intensity) }
        host.updateUiState { it.copy(spotPanel = null) }
        host.returnFocusTo(if (panel.reframes) FocusTarget.REFRAME_TOOL else FocusTarget.SPOT_TOOL)
    }

    private fun land(spot: EffectSpot?) {
        val panel = host.uiState.spotPanel ?: return
        close(panel)
        host.commit(VideoEdit.EFFECT_SPOT, value = if (spot == null) "whole" else if (panel.isOnHead) "face" else "square") { it.setEffectSpot(panel.itemId, spot) }
        val item = host.uiState.timeline.item(panel.itemId) ?: return
        show(item.startUs, item.endUs)
    }

    // What was picked plays once, and the playhead comes back to where it starts.
    private fun show(fromUs: Long, toUs: Long) {
        val session = host.preview ?: return
        playing = host.scope.launch { if (session.playOnce(fromUs, toUs)) session.seekTo(fromUs) }
    }

    private fun follow(panel: SpotUi) {
        val project = host.currentProject() ?: return
        val item = host.uiState.timeline.item(panel.itemId) ?: return
        host.preview?.pause()
        val atUs = host.currentPositionUs().coerceIn(item.startUs, item.endUs - 1)
        val clip = project.mainClipAt(atUs)
        if (clip == null || clip.source.kind == MediaKind.IMAGE || clip.freeze != null) return host.showToast(ToastMessage.Explain(Explanation.SPOT_STILL))
        val shown = maxOf(item.startUs, clip.startUs) until minOf(item.endUs, clip.startUs + clip.durationUs)
        host.updateUiState { it.copy(spotPanel = panel.copy(progress = 0f)) }
        following = host.scope.launch {
            val reader = startThumbnails()
            val path = try {
                val box = project.pictureBoxOf(clip, atUs, panel.spot)
                box?.let { followed(it, atUs, shown, MOST_PICTURES) { timeUs, withHeads -> reader.look(clip.source, sourceTimeOf(clip, timeUs), clip.geometry, withHeads) } }
                    ?.mapNotNull { (timeUs, seen) -> if (timeUs == atUs) SpotAt(atUs, panel.spot) else project.canvasSpotOf(clip, timeUs, seen)?.let { SpotAt(timeUs, it) } }
            } finally {
                reader.close()
            }
            if (path == null || path.size < 2) return@launch tellNothingToFollow()
            // An undo took the item away meanwhile.
            if (host.uiState.spotPanel?.itemId != panel.itemId) return@launch
            close(panel)
            if (!host.commit(VideoEdit.FOLLOW, value = if (panel.isOnHead) "face" else "square") { it.followSpot(panel.itemId, atUs, path) }) return@launch
            val isLost = path.first().timeUs > shown.first + LOST_MARGIN_US || path.last().timeUs < shown.last - LOST_MARGIN_US
            host.showToast(if (isLost) ToastMessage.Explain(Explanation.SPOT_LOST) else ToastMessage.SpotFollowed, spokenOnly = !isLost)
            show(path.first().timeUs, path.last().timeUs)
        }
    }

    // The clip fills the frame and goes along with what is in the square, from cut to cut.
    private fun reframe(panel: SpotUi) {
        val whole = host.currentProject()?.showingWhole(panel.itemId) ?: return
        val clip = whole.mainClip(panel.itemId) ?: return
        val atUs = positionIn(clip)
        val box = whole.pictureBoxOf(clip, atUs, panel.spot) ?: return tellNothingToFollow()
        host.updateUiState { it.copy(spotPanel = panel.copy(progress = 0f)) }
        following = host.scope.launch {
            val reader = startThumbnails()
            val shots = try {
                withContext(decodeDispatcher) {
                    followSubject(box, atUs, clip.startUs until clip.startUs + clip.durationUs, { timeUs, withHeads -> reader.look(clip.source, sourceTimeOf(clip, timeUs), clip.geometry, withHeads) }) { progress ->
                        host.updateUiState { it.copy(spotPanel = it.spotPanel?.copy(progress = progress)) }
                        host.uiState.spotPanel != null
                    }
                }
            } finally {
                reader.close()
            }
            if (host.uiState.spotPanel?.itemId != panel.itemId) return@launch
            if (shots == null) return@launch tellNothingToFollow()
            host.commit(VideoEdit.REFRAME, value = if (panel.isOnHead) "face" else "square") { it.reframe(panel.itemId, shots) }
            close(panel)
            host.showToast(ToastMessage.Reframed, spokenOnly = true)
            show(clip.startUs, clip.startUs + clip.durationUs)
        }
    }

    private fun tellNothingToFollow() {
        host.updateUiState { it.copy(spotPanel = it.spotPanel?.copy(progress = null)) }
        host.showToast(ToastMessage.Explain(Explanation.SPOT_PLAIN))
    }

    // shortcut: every picture is sought and decoded on its own, slow on a phone for a long clip; read the clip in one pass, as the person cut-out does, if following takes too long there.
    // Where what is in [box] at [atUs] was at each time of [range], in time order: one run through the pictures from [atUs] to the end, then back to the start, at most [most] of them. Null when
    // there is nothing to hold on to.
    private suspend fun followed(box: PictureBox, atUs: Long, range: LongRange, most: Int, look: suspend (timeUs: Long, withHeads: Boolean) -> Sight?): List<Pair<Long, PictureBox>>? {
        val stepUs = maxOf(STEP_US, (range.last - range.first) / most)
        val after = (atUs + stepUs..range.last step stepUs).toList()
        val before = (atUs - stepUs downTo range.first step stepUs).toList()
        val count = after.size + before.size
        val first = look(atUs, true) ?: return null
        val path = mutableListOf(atUs to box)
        var looked = 0
        for (times in listOf(after, before)) {
            val tracker = SpotTracker(first.picture, box, first.heads)
            if (!tracker.canFollow) return null
            var missed = 0
            for (timeUs in times) {
                // The panel closed without a cancel: the item was deselected or an undo took it away.
                if (host.uiState.spotPanel == null) break
                val found = look(timeUs, tracker.isOnHead)?.let { withContext(decodeDispatcher) { tracker.next(it.picture, it.heads) } }
                if (found == null) missed++ else missed = 0
                if (missed == LOST_AFTER) break
                if (found != null) path += timeUs to found
                looked++
                host.updateUiState { it.copy(spotPanel = it.spotPanel?.copy(progress = looked.toFloat() / count)) }
            }
        }
        return path.sortedBy { it.first }
    }

    // ---- censors (L-46)

    /** Censor on a clip: its first square, or a new one on a face when it has none. */
    fun openCensor() {
        val project = host.currentProject() ?: return
        val item = host.uiState.selectedItemId?.let(host.uiState.timeline::item) ?: return
        val clip = project.keyableClip(item.id) ?: return
        pauseInside(item)
        host.updateUiState { it.copy(spotPanel = SpotUi(item.id, follows = false, spot = EffectSpot(), censor = CensorPick(null, CensorMode.BLUR, isStill = !clip.isMoving))) }
        chooseCensor(clip.censors.firstOrNull()?.id)
    }

    /** The square goes where censor [id] is at the playhead; null starts a new one. */
    fun chooseCensor(id: String?) {
        val project = host.currentProject() ?: return
        val (panel, pick) = censorPanel() ?: return
        val clip = project.keyableClip(panel.itemId) ?: return
        val atUs = positionIn(clip)
        val censor = clip.censors.firstOrNull { it.id == id }
        val spot = censor?.let { project.canvasSpotOfCensor(clip, atUs, it.spotAt(sourceTimeOf(clip, atUs))) }?.insideCanvas() ?: EffectSpot()
        host.updateUiState { it.copy(spotPanel = panel.copy(spot = spot, heads = persistentListOf(), censor = pick.copy(chosenId = censor?.id, mode = censor?.mode ?: pick.mode))) }
        proposeHeads(project, atUs, mayMove = censor == null, clip)
    }

    /** How the chosen square hides, at once; a new one is only marked, until it is put down. */
    fun setCensorMode(mode: CensorMode) {
        val (panel, pick) = censorPanel() ?: return
        host.updateUiState { it.copy(spotPanel = panel.copy(censor = pick.copy(mode = mode))) }
        if (pick.chosenId != null) host.commit(VideoEdit.CENSOR, loggedAs = listOf(toolOf(mode))) { it.setClipCensorMode(panel.itemId, pick.chosenId, mode) }
    }

    /** The chosen square goes, and what it hid shows again. */
    fun deleteCensor() {
        val (panel, pick) = censorPanel() ?: return
        val id = pick.chosenId ?: return
        host.commit(VideoEdit.CENSOR, loggedAs = emptyList()) { it.removeCensor(panel.itemId, id) }
        val next = host.currentProject()?.keyableClip(panel.itemId)?.censors?.firstOrNull() ?: return close(panel)
        chooseCensor(next.id)
    }

    /** The square stays where it is for the whole clip: a photo, a sign the camera doesn't move from, or a plain thing that can't be followed. */
    fun keepCensorStill() {
        val project = host.currentProject() ?: return
        val (panel, pick) = censorPanel() ?: return
        val clip = project.keyableClip(panel.itemId) ?: return
        val atUs = positionIn(clip)
        val spot = project.censorSpotOf(clip, atUs, panel.spot) ?: return tellNothingToFollow()
        if (!putDown(panel, pick, WHOLE_FILE, listOf(CensorPlace(sourceTimeOf(clip, atUs), spot)))) return
        host.showToast(ToastMessage.Censored, spokenOnly = true)
        if (!pick.isStill) show(clip.startUs, clip.startUs + clip.durationUs)
    }

    // The square follows what it hides through the part of the file the clip shows. One that follows already keeps where it was before the playhead: that is how a lost face is found again.
    private fun followHidden(panel: SpotUi, pick: CensorPick) {
        val project = host.currentProject() ?: return
        val clip = project.keyableClip(panel.itemId) ?: return
        val picture = clip.source.pixelSize ?: return tellNothingToFollow()
        host.preview?.pause()
        val sourceUs = sourceTimeOf(clip, positionIn(clip))
        val placed = project.censorSpotOf(clip, positionIn(clip), panel.spot) ?: return tellNothingToFollow()
        val known = clip.censors.firstOrNull { it.id == pick.chosenId }?.path?.takeIf { it.size > 1 }
        val spot = if (known == null) placed.copy(size = placed.size * FOLLOWED_GROWTH) else placed
        val range = when {
            known == null -> clip.trimInUs until clip.trimOutUs
            sourceUs < known.first().timeUs -> clip.trimInUs until known.first().timeUs
            else -> sourceUs until clip.trimOutUs
        }
        host.updateUiState { it.copy(spotPanel = panel.copy(progress = 0f)) }
        following = host.scope.launch {
            val reader = startThumbnails()
            val path = try {
                // Looked at as the file has it, so what a crop cuts off is followed too.
                followed(spot.boxIn(picture), sourceUs, range, MOST_HIDDEN_PICTURES) { timeUs, withHeads -> reader.look(clip.source, timeUs, ClipGeometry.NONE, withHeads) }
            } finally {
                reader.close()
            } ?: return@launch tellNothingToFollow()
            if (host.uiState.spotPanel?.itemId != panel.itemId) return@launch
            val replaced = if (known == null) WHOLE_FILE else if (range.first == sourceUs) sourceUs..Long.MAX_VALUE else 0..range.last
            if (!putDown(panel, pick, replaced, path.map { (timeUs, box) -> CensorPlace(timeUs, if (timeUs == sourceUs) spot else box.spotIn(picture)) })) return@launch
            // Where it was last seen, on the way out or else on the way in: the user looks there whether it is really gone.
            val lostUs = path.last().first.takeIf { it < range.last - LOST_MARGIN_US } ?: path.first().first.takeIf { it > range.first + LOST_MARGIN_US }
            if (lostUs == null) {
                host.showToast(ToastMessage.CensorFollowed)
                show(clip.startUs, clip.startUs + clip.durationUs)
            } else {
                host.preview?.seekTo(projectTimeOf(clip, lostUs))
                host.showToast(ToastMessage.Explain(Explanation.CENSOR_LOST))
            }
        }
    }

    // Closes the panel and keeps the square along [path]; false when nothing changed.
    private fun putDown(panel: SpotUi, pick: CensorPick, replaced: LongRange, path: List<CensorPlace>): Boolean {
        close(panel)
        // An undo can have taken the chosen square away: what is in the square is hidden all the same.
        val id = pick.chosenId?.takeIf { chosen -> host.currentProject()?.keyableClip(panel.itemId)?.censors.orEmpty().any { it.id == chosen } }
        val value = if (panel.isOnHead) "face" else "square"
        return if (id != null) {
            host.commit(VideoEdit.CENSOR, loggedAs = emptyList()) { it.moveCensor(panel.itemId, id, replaced, path) }
        } else {
            host.commit(VideoEdit.CENSOR, value = value, loggedAs = listOf(toolOf(pick.mode))) { it.addCensor(panel.itemId, host.newId(), pick.mode, path) }
        }
    }

    private fun censorPanel(): Pair<SpotUi, CensorPick>? {
        val panel = host.uiState.spotPanel?.takeIf { it.progress == null } ?: return null
        return panel.censor?.let { panel to it }
    }

    private fun positionIn(clip: MediaClip): Long = host.currentPositionUs().coerceIn(clip.startUs, clip.startUs + clip.durationUs - 1)

    private fun toolOf(mode: CensorMode): EditorTool = when (mode) {
        CensorMode.BLUR -> EditorTool.CENSOR_BLUR
        CensorMode.PIXELATE -> EditorTool.CENSOR_PIXELATE
        CensorMode.BAR -> EditorTool.CENSOR_BAR
    }

    // The middle of [spot] is inside [square].
    private fun Project.covers(square: EffectSpot, spot: EffectSpot): Boolean {
        val half = square.size * min(canvas.widthPx, canvas.heightPx) / 2
        return abs(spot.centerX - square.centerX) * canvas.widthPx < half && abs(spot.centerY - square.centerY) * canvas.heightPx < half
    }

    // The picture of [source] at its own time [timeUs], cropped and turned as [geometry] says, small, with the heads in it; null when it can't be read.
    private suspend fun ThumbnailReader.look(source: MediaRef, timeUs: Long, geometry: ClipGeometry, withHeads: Boolean): Sight? {
        val read = frame(source, timeUs, PICTURE_LONG_SIDE_PX, geometry) as? Outcome.Success ?: return null
        val bytes = read.value.jpegBytes
        val heads = if (withHeads) findHeads(bytes) else emptyList()
        return try {
            withContext(decodeDispatcher) {
                val image = bytes.decodeToImageBitmap()
                Sight(GrayPicture(image.width, image.height, IntArray(image.width * image.height).also { image.readPixels(it) }), heads)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A damaged frame: the next one may be fine.
            null
        }
    }

    private companion object {
        const val PICTURE_LONG_SIDE_PX = 320
        const val STEP_US = 100_000L

        /** Half a minute at ten pictures a second; a longer one is looked at in wider steps. */
        const val MOST_PICTURES = 300

        /** A minute, because a hidden face must not get ahead of its square. */
        const val MOST_HIDDEN_PICTURES = 600
        val WHOLE_FILE = 0L..Long.MAX_VALUE

        /** A square that starts to follow gets a margin: a head turns faster than it is looked at. */
        const val FOLLOWED_GROWTH = 1.1f
        const val LOST_AFTER = 5
        const val LOST_MARGIN_US = 700_000L
        val SIZES = SizeLadder((2..20).map { it * 0.05f })
    }
}
