package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.EditorTool
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.shorts.BestPart
import app.memix.core.domain.shorts.ListenForPartsUseCase
import app.memix.core.domain.shorts.PartLength
import app.memix.core.domain.shorts.SHORTEST_LONG_VIDEO_US
import app.memix.core.domain.shorts.SaveShortClipsUseCase
import app.memix.core.domain.shorts.bestParts
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What Short clips (L-65) needs: the ear that finds the parts, and what makes a draft of each. */
class EditorShortClips(val listen: ListenForPartsUseCase, val save: SaveShortClipsUseCase)

/**
 * Short clips (L-65, spec docs/ux/specs/L-65-short-clips.md): Memix listens for the lively parts of a long video, the user watches them and ticks some, and each becomes a draft of its own. This
 * project isn't changed, so there is no undo step.
 */
internal class ShortClipsControl(
    private val host: EditorHost,
    private val shortClips: EditorShortClips,
    private val startThumbnails: StartThumbnailsUseCase,
    private val background: CoroutineDispatcher,
) {
    // What was listened to, and what was heard in it.
    private class Heard(val project: Project, val levels: FloatArray)

    private var heard: Heard? = null
    private var finding: Job? = null
    private var playing: Job? = null
    private var making: Job? = null

    fun open() {
        val project = host.currentProject() ?: return
        val videoUs = project.videoLengthUs()
        if (videoUs < SHORTEST_LONG_VIDEO_US) return host.showToast(ToastMessage.Explain(Explanation.SHORT_CLIPS_TOO_SHORT))
        host.preview?.pause()
        host.select(null)
        heard = null
        val lengths = PartLength.entries.filter { it.fits(videoUs) }.toImmutableList()
        val length = if (PartLength.MEDIUM in lengths) PartLength.MEDIUM else PartLength.SHORT
        host.updateUiState { it.copy(shortClips = ShortClipsUi(lengths, length)) }
        find(length)
    }

    fun setLength(length: PartLength) {
        if (panel()?.length == length) return
        stopPlaying()
        update { it.copy(length = length, parts = null) }
        find(length)
    }

    private fun find(length: PartLength) {
        finding?.cancel()
        finding = host.scope.launch {
            val project = heard?.project ?: host.currentProject() ?: return@launch
            val levels = heard?.levels ?: withContext(background) { shortClips.listen(project) }
            if (levels == null) {
                close()
                return@launch host.showToast(ToastMessage.Explain(Explanation.SHORT_CLIPS_SILENT))
            }
            heard = Heard(project, levels)
            val parts = withContext(background) { bestParts(levels, length) }
            update { it.copy(parts = parts.mapIndexed { index, part -> ShortClipUi(part, isTicked = index < TICKED_FIRST) }.toImmutableList()) }
            readPictures(project, parts)
        }
    }

    // The picture each part starts with, one after the other; one that can't be read keeps its empty tile.
    private suspend fun readPictures(project: Project, parts: List<BestPart>) {
        val clips = project.video?.tracks?.firstOrNull { it.kind == TrackKind.MAIN_VIDEO }?.items.orEmpty().filterIsInstance<MediaClip>()
        startThumbnails().use { reader ->
            for ((index, part) in parts.withIndex()) {
                val clip = clips.firstOrNull { part.startUs < it.startUs + it.durationUs } ?: continue
                val atUs = if (clip.source.kind == MediaKind.IMAGE) 0L else clip.sourceTimeAt(part.startUs - clip.startUs)
                val picture = reader.pictureOf(clip, atUs, PICTURE_LONG_SIDE_PX, background) ?: continue
                update(index) { it.copy(picture = picture) }
            }
        }
    }

    /** A tap on a part's picture plays it in the preview; on the one that plays, it stops. */
    fun play(index: Int) {
        val wasPlaying = panel()?.playing == index
        val part = panel()?.parts?.getOrNull(index)?.part ?: return
        stopPlaying()
        if (wasPlaying) return
        val session = host.preview ?: return
        update { it.copy(playing = index) }
        playing = host.scope.launch {
            session.playOnce(part.startUs, part.endUs, limit = part.lengthUs.microseconds + LATE_START)
            update { it.copy(playing = null) }
        }
    }

    private fun stopPlaying() {
        playing?.cancel()
        host.preview?.pause()
        update { it.copy(playing = null) }
    }

    fun tick(index: Int) = update(index) { it.copy(isTicked = !it.isTicked) }

    /** Makes a draft of every ticked part. When it can't go on, the ones it made are no longer ticked, so the next tap makes the rest. */
    fun make() {
        val project = heard?.project ?: return
        val panel = panel()?.takeIf { it.making == null } ?: return
        val ticked = panel.parts.orEmpty().withIndex().filter { it.value.isTicked }
        if (ticked.isEmpty()) return
        stopPlaying()
        update { it.copy(making = ShortClipsUi.MakingUi(0, ticked.size)) }
        making = host.scope.launch {
            val saved = shortClips.save(project, ticked.map { it.value.part }) { done -> update { it.copy(making = ShortClipsUi.MakingUi(done, ticked.size)) } }
            if (saved.made > 0) host.logRun(EditorTool.SHORT_CLIPS, panel.length.eventValue, saved.made)
            if (saved.error == null) {
                close()
                return@launch host.showToast(ToastMessage.ShortClipsMade(saved.made))
            }
            val made = ticked.take(saved.made).map { it.index }
            update { now -> now.copy(making = null, parts = now.parts?.mapIndexed { index, part -> if (index in made) part.copy(isTicked = false) else part }?.toImmutableList()) }
            host.showToast(ToastMessage.Explain(if (saved.error == AppError.StorageFull) Explanation.SHORT_CLIPS_NO_SPACE else Explanation.SHORT_CLIPS_FAILED))
        }
    }

    /** Done, Back or Stop: the drafts made so far stay, one that is half made goes. */
    fun close() {
        stopPlaying()
        making?.cancel()
        host.updateUiState { it.copy(shortClips = null) }
        host.returnFocusTo(FocusTarget.SHORT_CLIPS_TOOL)
        finding?.cancel()
    }

    /** [panel] after an undo or a redo made [project]: its parts are of the video as it was, so it closes. */
    fun syncedWith(panel: ShortClipsUi?, project: Project): ShortClipsUi? = panel?.takeIf { it.making != null || heard == null || project.video == heard?.project?.video }

    private fun panel(): ShortClipsUi? = host.uiState.shortClips

    private fun update(change: (ShortClipsUi) -> ShortClipsUi) = host.updateUiState { state -> state.copy(shortClips = state.shortClips?.let(change)) }

    private fun update(index: Int, change: (ShortClipUi) -> ShortClipUi) =
        update { panel -> panel.copy(parts = panel.parts?.mapIndexed { at, part -> if (at == index) change(part) else part }?.toImmutableList()) }

    private companion object {
        /** Sharp in a 96 dp tile at 3x, also for a tall picture. */
        const val PICTURE_LONG_SIDE_PX = 512
        const val TICKED_FIRST = 3

        /** A preview that is stuck never plays on by itself. */
        val LATE_START = 5.seconds
    }
}
