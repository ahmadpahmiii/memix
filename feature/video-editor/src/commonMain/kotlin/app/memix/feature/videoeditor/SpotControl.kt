package app.memix.feature.videoeditor

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.SpotAt
import app.memix.core.domain.project.canvasSpotOf
import app.memix.core.domain.project.effectItem
import app.memix.core.domain.project.followSpot
import app.memix.core.domain.project.insideCanvas
import app.memix.core.domain.project.mainClipAt
import app.memix.core.domain.project.pictureBoxOf
import app.memix.core.domain.project.setEffectSpot
import app.memix.core.domain.project.sourceTimeOf
import app.memix.core.domain.spot.FindHeadsUseCase
import app.memix.core.domain.spot.GrayPicture
import app.memix.core.domain.spot.PictureBox
import app.memix.core.domain.spot.SpotTracker
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.domain.video.ThumbnailReader
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Project
import app.memix.core.model.project.SizeLadder
import app.memix.core.model.project.Transform
import app.memix.core.model.project.geometry
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.steppedBy
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Pick a spot (L-30, spec docs/ux/specs/L-30-pick-a-spot.md): a square the user drops on a face or an object. On a Motion effect, Done makes the effect happen there. On a sticker or caption,
 * Follow looks through the main clip for what is in the square and moves the item along with it, as keyframes. Memix proposes the biggest face; the pictures are read and looked at on the phone.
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
        playing?.cancel()
        host.preview?.pause()
        // The square goes on a frame in which the item shows.
        val isInside = host.currentPositionUs() in item.startUs until item.endUs
        val atUs = if (isInside) host.currentPositionUs() else item.startUs
        if (!isInside) host.preview?.seekTo(atUs)
        // Picked on the plain picture: with the effect on, what is under the square would have moved.
        if (effect != null) host.preview?.previewEffectIntensity(item.id, 0f)
        host.updateUiState { it.copy(spotPanel = SpotUi(item.id, follows = effect == null, spot = effect?.spot ?: EffectSpot())) }
        proposeHeads(project, atUs, mayMove = effect?.spot == null)
    }

    // The square moves to the biggest face, unless the item already has a spot or the user has moved it by then.
    private fun proposeHeads(project: Project, atUs: Long, mayMove: Boolean) {
        val opened = host.uiState.spotPanel ?: return
        finding = host.scope.launch {
            val spots = headsAt(project, atUs).toImmutableList()
            val panel = host.uiState.spotPanel?.takeIf { it.itemId == opened.itemId && spots.isNotEmpty() } ?: return@launch
            val moves = mayMove && panel.spot == opened.spot
            host.updateUiState { it.copy(spotPanel = panel.copy(heads = spots, spot = if (moves) spots.first() else panel.spot)) }
            if (moves) host.showToast(ToastMessage.SpotOnFace, spokenOnly = true)
        }
    }

    /** The heads in the main clip's picture at [atUs], biggest first; empty when none is found or it can't be read. */
    suspend fun headsAt(project: Project, atUs: Long): List<EffectSpot> {
        val clip = project.mainClipAt(atUs) ?: return emptyList()
        val reader = startThumbnails()
        val heads = try {
            reader.look(clip, atUs, withHeads = true)?.heads.orEmpty()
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

    /** Done on an effect, Follow on a sticker or caption. */
    fun done() {
        val panel = host.uiState.spotPanel?.takeIf { it.progress == null } ?: return
        if (panel.follows) follow(panel) else land(panel.spot)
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
        host.returnFocusTo(FocusTarget.SPOT_TOOL)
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
                FollowedPath(project, clip, reader, panel).through(atUs, shown)
            } finally {
                reader.close()
            }
            if (path == null) {
                host.updateUiState { it.copy(spotPanel = it.spotPanel?.copy(progress = null)) }
                return@launch host.showToast(ToastMessage.Explain(Explanation.SPOT_PLAIN))
            }
            // An undo took the item away meanwhile.
            if (host.uiState.spotPanel?.itemId != panel.itemId) return@launch
            close(panel)
            if (!host.commit(VideoEdit.FOLLOW, value = if (panel.isOnHead) "face" else "square") { it.followSpot(panel.itemId, atUs, path) }) return@launch
            val isLost = path.first().timeUs > shown.first + LOST_MARGIN_US || path.last().timeUs < shown.last - LOST_MARGIN_US
            host.showToast(if (isLost) ToastMessage.Explain(Explanation.SPOT_LOST) else ToastMessage.SpotFollowed, spokenOnly = !isLost)
            show(path.first().timeUs, path.last().timeUs)
        }
    }

    // shortcut: every picture is sought and decoded on its own, slow on a phone for a long clip; read the clip in one pass, as the person cut-out does, if following takes too long there.
    // One run through the clip's pictures, from the frame the square was put on to the end of what is shown, then back to its start.
    private inner class FollowedPath(private val project: Project, private val clip: MediaClip, private val reader: ThumbnailReader, private val panel: SpotUi) {
        private var looked = 0

        suspend fun through(atUs: Long, shown: LongRange): List<SpotAt>? {
            val stepUs = maxOf(STEP_US, (shown.last - shown.first) / MOST_PICTURES)
            val after = (atUs + stepUs..shown.last step stepUs).toList()
            val before = (atUs - stepUs downTo shown.first step stepUs).toList()
            val box = project.pictureBoxOf(clip, atUs, panel.spot) ?: return null
            val first = reader.look(clip, atUs, withHeads = true) ?: return null
            val path = mutableListOf(SpotAt(atUs, panel.spot))
            for (times in listOf(after, before)) {
                val tracker = SpotTracker(first.picture, box, first.heads)
                if (!tracker.canFollow) return null
                path += track(tracker, times, count = after.size + before.size)
            }
            return path.sortedBy { it.timeUs }.takeIf { it.size > 1 }
        }

        private suspend fun track(tracker: SpotTracker, times: List<Long>, count: Int): List<SpotAt> {
            val found = mutableListOf<SpotAt>()
            var missed = 0
            for (timeUs in times) {
                // The panel closed without a cancel: the item was deselected or an undo took it away.
                if (host.uiState.spotPanel == null) break
                val seen = reader.look(clip, timeUs, withHeads = tracker.isOnHead)
                val box = seen?.let { withContext(decodeDispatcher) { tracker.next(it.picture, it.heads) } }
                val spot = box?.let { project.canvasSpotOf(clip, timeUs, it) }
                if (spot == null) missed++ else missed = 0
                if (missed == LOST_AFTER) break
                if (spot != null) found += SpotAt(timeUs, spot)
                looked++
                host.updateUiState { it.copy(spotPanel = it.spotPanel?.copy(progress = looked.toFloat() / count)) }
            }
            return found
        }
    }

    private class Seen(val picture: GrayPicture, val heads: List<PictureBox>)

    // The picture the clip draws at project time [atUs], small, with the heads in it; null when it can't be read.
    private suspend fun ThumbnailReader.look(clip: MediaClip, atUs: Long, withHeads: Boolean): Seen? {
        val read = frame(clip.source, sourceTimeOf(clip, atUs), PICTURE_LONG_SIDE_PX, clip.geometry) as? Outcome.Success ?: return null
        val bytes = read.value.jpegBytes
        val heads = if (withHeads) findHeads(bytes) else emptyList()
        return try {
            withContext(decodeDispatcher) {
                val image = bytes.decodeToImageBitmap()
                Seen(GrayPicture(image.width, image.height, IntArray(image.width * image.height).also { image.readPixels(it) }), heads)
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
        const val LOST_AFTER = 5
        const val LOST_MARGIN_US = 700_000L
        val SIZES = SizeLadder((2..20).map { it * 0.05f })
    }
}
