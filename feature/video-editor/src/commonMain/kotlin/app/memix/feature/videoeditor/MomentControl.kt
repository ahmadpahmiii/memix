package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.moment.PrepareMomentUseCase
import app.memix.core.domain.moment.PreparedMoment
import app.memix.core.domain.project.MomentFiles
import app.memix.core.domain.project.ReplayRefusal
import app.memix.core.domain.project.addMoment
import app.memix.core.domain.project.addReplay
import app.memix.core.domain.project.freezePlan
import app.memix.core.domain.project.mainClipAtOrLast
import app.memix.core.domain.project.replayRefusal
import app.memix.core.domain.sticker.CatalogStickerFile
import app.memix.core.domain.sticker.CatalogStickerFileUseCase
import app.memix.core.domain.video.ReadFreezePictureUseCase
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MemeMoment
import app.memix.core.model.project.MemeMomentCatalog
import app.memix.core.model.project.Project
import app.memix.core.model.project.ReplayCatalog
import app.memix.core.model.project.TransitionCatalog
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The Moments tool (L-31, spec docs/ux/specs/L-31-meme-moments.md): a tile puts a whole joke at the playhead as one undo step ([addMoment]), then plays it once. The
 * sticker is selected, so the next touch can drag it onto a head. The sheet stays open while the files are made ready; closing it first cancels the landing.
 */
internal class MomentControl(
    private val host: EditorHost,
    private val prepare: PrepareMomentUseCase,
    private val stickerFile: CatalogStickerFileUseCase,
    private val readPicture: ReadFreezePictureUseCase,
    private val sounds: EditorSoundTools,
) {
    // The tiles' pictures, kept for the visit.
    private var pictures: Map<String, String> = emptyMap()
    private var placing: Job? = null
    private var playing: Job? = null

    fun open() {
        if (host.uiState.timeline.isEmpty) return
        host.preview?.pause()
        host.updateUiState { it.copy(momentsSheet = MomentsSheetUi(tiles())) }
        host.scope.launch {
            for (moment in MemeMomentCatalog.all.filter { it.id !in pictures }) {
                val file = stickerFile(moment.sticker.packId, moment.sticker.stickerId) as? CatalogStickerFile.Ready ?: continue
                pictures = pictures + (moment.id to file.path)
            }
            host.updateUiState { it.copy(momentsSheet = it.momentsSheet?.copy(tiles = tiles())) }
        }
    }

    private fun tiles() = (listOf(MomentTileUi(ReplayCatalog.ID, picturePath = null)) + MemeMomentCatalog.all.map { MomentTileUi(it.id, pictures[it.id]) }).toImmutableList()

    /** Close, the scrim, back or Escape: nothing lands. */
    fun close() {
        placing?.cancel()
        dismiss()
    }

    private fun dismiss() {
        host.updateUiState { it.copy(momentsSheet = null) }
        host.returnFocusTo(FocusTarget.MOMENTS_TOOL)
    }

    fun pick(momentId: String) {
        val sheet = host.uiState.momentsSheet ?: return
        if (momentId == ReplayCatalog.ID) return replay()
        val moment = MemeMomentCatalog.of(momentId) ?: return
        val project = host.currentProject() ?: return
        if (sheet.placingId != null) return
        host.updateUiState { it.copy(momentsSheet = sheet.copy(placingId = momentId)) }
        val atUs = host.currentPositionUs()
        placing = host.scope.launch {
            when (val ready = prepare(project.id, moment)) {
                is Outcome.Success -> land(moment, ready.value, MomentFiles(ready.value.soundFile, sounds.hitOf(ready.value.soundFile), ready.value.sticker, heldFrame(project, moment, atUs)), atUs)
                is Outcome.Failure -> {
                    dismiss()
                    host.showToast(ToastMessage.Explain(if (ready.error == AppError.StorageFull) Explanation.SOUND_NO_SPACE else Explanation.SOUND_UNREADABLE))
                }
            }
        }
    }

    // The frame under the playhead, for a moment that holds it; null for one that doesn't, on a photo, and when it can't be read (the rest still lands).
    private suspend fun heldFrame(project: Project, moment: MemeMoment, atUs: Long): MediaRef? {
        if (!moment.freezes) return null
        val clip = project.mainClipAtOrLast(atUs) ?: return null
        val plan = project.freezePlan(clip.id, atUs) ?: return null
        return (readPicture(project.id, clip.source, plan.sourceTimeUs) as? Outcome.Success)?.value
    }

    private fun land(moment: MemeMoment, ready: PreparedMoment, files: MomentFiles, atUs: Long) {
        dismiss()
        val landing = host.currentProject()?.addMoment(moment, files, atUs, host::newId) ?: return
        sounds.nameSound(ready.sound)
        if (!host.commit(VideoEdit.MOMENT, value = moment.id) { landing.project }) return
        val landed = host.newLanding(landing.itemIds.toPersistentSet(), isSound = true)
        host.updateUiState { it.withSelection(landing.stickerId, host.currentProject()).copy(landed = landed) }
        host.showToast(ToastMessage.MomentAdded(moment.id, landing.startUs), spokenOnly = true)
        if (!landing.isComplete) host.showToast(ToastMessage.Explain(Explanation.MOMENT_PARTLY))
        playOnce(landing.startUs, landing.startUs + moment.lengthUs)
    }

    // Replay (L-37): made of the clip itself, so there is nothing to wait for. Its zoom is selected: the next tap can be Pick a spot, which finds a face.
    private fun replay() {
        dismiss()
        val project = host.currentProject() ?: return
        val atUs = host.currentPositionUs()
        project.replayRefusal(atUs)?.let { return host.showToast(ToastMessage.Explain(if (it == ReplayRefusal.NO_VIDEO) Explanation.REPLAY_NO_VIDEO else Explanation.REPLAY_TOO_EARLY)) }
        val landing = project.addReplay(atUs, host::newId) ?: return
        if (!host.commit(VideoEdit.REPLAY) { landing.project }) return
        val landed = host.newLanding(listOfNotNull(landing.clipId, landing.zoomId).toPersistentSet())
        host.updateUiState { it.withSelection(landing.zoomId ?: landing.clipId, host.currentProject()).copy(landed = landed) }
        host.showToast(ToastMessage.MomentAdded(ReplayCatalog.ID, landing.startUs), spokenOnly = true)
        playOnce(landing.startUs, landing.endUs)
    }

    // The joke plays once, from a little before it, and the playhead comes back to its start, where the sticker can be dragged.
    private fun playOnce(startUs: Long, endUs: Long) {
        val session = host.preview ?: return
        playing?.cancel()
        playing = host.scope.launch {
            if (session.playOnce((startUs - TransitionCatalog.PLAY_LEAD_US).coerceAtLeast(0L), endUs)) session.seekTo(startUs)
        }
    }
}
