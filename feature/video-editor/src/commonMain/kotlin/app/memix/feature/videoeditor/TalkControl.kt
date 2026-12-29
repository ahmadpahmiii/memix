package app.memix.feature.videoeditor

import app.memix.core.domain.EditorTool
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.PHOTO_ROOM_US
import app.memix.core.domain.project.addMouth
import app.memix.core.domain.project.endPhotoAt
import app.memix.core.domain.project.endPhotoWith
import app.memix.core.domain.project.headWithoutMouth
import app.memix.core.domain.project.isShownAt
import app.memix.core.domain.project.kindOfSound
import app.memix.core.domain.project.letTalk
import app.memix.core.domain.project.mouthOpening
import app.memix.core.domain.project.putMouthOn
import app.memix.core.domain.project.replaceStickerItem
import app.memix.core.domain.project.sayableSounds
import app.memix.core.domain.project.soundFileOf
import app.memix.core.domain.project.stickerItem
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.sticker.CatalogStickerFile
import app.memix.core.domain.sticker.CatalogStickerPlacement
import app.memix.core.domain.sticker.StickerSheetUseCases
import app.memix.core.domain.video.ReadWaveformUseCase
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MouthCatalog
import app.memix.core.model.project.Project
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Make it talk (L-38, spec docs/ux/specs/L-38-make-it-talk.md): the Talk tool lands a mouth, on a face when it finds one, saying the sound under the playhead; its panel picks
 * another mouth and what it says: a new recording, a meme sound, or a sound that is already there. A new sound and the mouth that says it are one undo step.
 */
internal class TalkControl(
    private val host: EditorHost,
    private val projectId: String,
    private val stickerUseCases: StickerSheetUseCases,
    private val readWaveform: ReadWaveformUseCase,
    private val stickers: StickerControl,
    private val spots: SpotControl,
    private val sounds: EditorSoundTools,
    private val voice: VoiceoverControl,
) {
    // The tiles' pictures, kept for the visit.
    private var pictures: List<MouthTileUi> = MouthCatalog.ids.map { MouthTileUi(it, picturePath = null) }
    private var working: Job? = null
    private var playing: Job? = null

    /** The Talk tool of the main bar. The mouth lands at once; a face and the sound's shape take a moment and join the same step. */
    fun start() {
        if (host.uiState.timeline.isEmpty) return
        host.preview?.pause()
        val atUs = host.currentPositionUs()
        work {
            val media = placed(MouthCatalog.defaultId) ?: return@work
            val before = host.currentProject() ?: return@work
            val soundId = before.sayableSounds(atUs).firstOrNull { before.isShownAt(it, atUs) }
            val mouthId = host.newId()
            val newTrackId = host.newId()
            if (!host.commit(VideoEdit.TALK, value = soundId?.let(before::kindOfSound) ?: NO_SOUND) { it.addMouth(media, atUs, mouthId, newTrackId) }) return@work
            val step = host.currentProject() ?: return@work
            val landed = host.newLanding(persistentSetOf(mouthId))
            host.updateUiState { it.withSelection(mouthId, step).copy(landed = landed) }
            host.showToast(ToastMessage.StickerAdded(step.stickerItem(mouthId)?.startUs ?: atUs), spokenOnly = true)
            openPanel()
            val head = step.headWithoutMouth(spots.headsAt(step, atUs), mouthId, atUs)
            val opening = soundId?.let { openingOf(step, it) }
            // Not when the user changed something meanwhile: the mouth stays where they put it.
            host.amendLastStep(step) { landedOne ->
                val placed = head?.let { landedOne.putMouthOn(mouthId, it) } ?: landedOne
                if (soundId != null && opening != null) placed.letTalk(mouthId, soundId, opening, host.newId()) else placed
            }
            play(mouthId)
        }
    }

    /** The Talk tool of a mouth's own bar. */
    fun openPanel() {
        stickers.openPanel(OverlayPanel.TALK)
        val project = host.currentProject() ?: return
        host.updateUiState { it.copy(overlayPanel = syncedWith(it.overlayPanel, project)) }
        if (pictures.none { it.picturePath == null }) return
        host.scope.launch {
            pictures = pictures.map { it.copy(picturePath = (stickerUseCases.catalogFile(MouthCatalog.PACK_ID, it.id) as? CatalogStickerFile.Ready)?.path) }
            val now = host.currentProject() ?: return@launch
            host.updateUiState { it.copy(overlayPanel = syncedWith(it.overlayPanel, now)) }
        }
    }

    /** [panel] after an edit, an undo or a redo made [project]: the mouth, the sounds it can say and the one it says. */
    fun syncedWith(panel: OverlayPanelUi?, project: Project): OverlayPanelUi? {
        if (panel?.panel != OverlayPanel.TALK) return panel
        val mouth = project.stickerItem(panel.itemId) ?: return null
        // In one order whatever the mouth says, so the chips don't jump under the finger.
        return panel.copy(talk = TalkUi(pictures.toImmutableList(), MouthCatalog.idOf(mouth.source), project.sayableSounds(atUs = 0).toImmutableList(), mouth.mouth?.soundItemId))
    }

    /** Another mouth on the same place, saying the same. */
    fun pickMouth(mouthPictureId: String) {
        val mouthId = openMouthId() ?: return
        work {
            val media = placed(mouthPictureId) ?: return@work
            if (host.commit(VideoEdit.REPLACE_STICKER) { it.replaceStickerItem(mouthId, media) }) play(mouthId)
        }
    }

    /** A sound that is already on the timeline; tapped again after it was moved or changed, the mouth follows it anew. */
    fun pickSound(soundId: String) {
        val mouthId = openMouthId() ?: return
        work {
            val project = host.currentProject() ?: return@work
            val opening = openingOf(project, soundId) ?: return@work tooQuiet()
            val newTrackId = host.newId()
            host.commit(VideoEdit.TALK, value = project.kindOfSound(soundId)) { it.letTalk(mouthId, soundId, opening, newTrackId) }
            play(mouthId)
        }
    }

    /** Record your voice: the Voiceover panel from the playhead, then back here. A photo at the end of the video lasts as long as the take. */
    fun record() {
        val mouthId = openMouthId() ?: return
        val before = host.currentProject() ?: return
        if (host.preview == null) return
        backToStart(mouthId)
        val roomUs = maxOf(before.videoLengthUs(), host.currentPositionUs() + PHOTO_ROOM_US)
        val hasMadeRoom = host.commit(VideoEdit.TALK, loggedAs = emptyList()) { it.endPhotoAt(roomUs) }
        val roomy = host.currentProject()?.takeIf { hasMadeRoom }
        host.updateUiState { it.copy(overlayPanel = null) }
        voice.open(
            VoiceRequest(roomy) { takeId ->
                if (takeId == null) roomy?.let { host.amendLastStep(it) { before } } else fitPhotoTo(takeId, before.videoLengthUs())
                sayNew(mouthId, takeId)
            },
        )
    }

    /** Meme sounds: the sounds sheet, then back here. */
    fun openSounds() {
        val mouthId = openMouthId() ?: return
        val lengthUs = host.currentProject()?.videoLengthUs() ?: return
        backToStart(mouthId)
        host.updateUiState { it.copy(overlayPanel = null) }
        sounds.openSheet(FocusTarget.TALK_TOOL) { soundId ->
            if (soundId != null) fitPhotoTo(soundId, lengthUs)
            sayNew(mouthId, soundId)
        }
    }

    // The new sound's step also ends the photo with it; [lengthUs] is how long the video was before.
    private fun fitPhotoTo(soundId: String, lengthUs: Long) {
        val step = host.currentProject() ?: return
        host.amendLastStep(step) { it.endPhotoWith(soundId, atLeastUs = lengthUs) }
    }

    // Back to the mouth; with a new sound it joins that sound's step.
    private fun sayNew(mouthId: String, soundId: String?) {
        if (host.currentProject()?.stickerItem(mouthId) == null) return
        host.select(mouthId)
        openPanel()
        if (soundId == null) return
        work {
            val step = host.currentProject() ?: return@work
            val opening = openingOf(step, soundId) ?: return@work tooQuiet()
            val newTrackId = host.newId()
            if (!host.amendLastStep(step) { it.letTalk(mouthId, soundId, opening, newTrackId) }) {
                host.commit(VideoEdit.TALK, loggedAs = emptyList()) { it.letTalk(mouthId, soundId, opening, newTrackId) }
            }
            host.logRun(EditorTool.TALK, step.kindOfSound(soundId), count = 1)
            play(mouthId)
        }
    }

    // One thing at a time: a second tap while a face or a sound is read replaces it.
    private fun work(block: suspend () -> Unit) {
        working?.cancel()
        stopPlaying()
        working = host.scope.launch { block() }
    }

    private suspend fun placed(mouthPictureId: String): MediaRef? {
        val placement = stickerUseCases.placeCatalog(projectId, MouthCatalog.PACK_ID, mouthPictureId)
        // A bundled file is never offline: it can't be written.
        if (placement !is CatalogStickerPlacement.Placed) host.showToast(ToastMessage.Explain(Explanation.SOUND_NO_SPACE))
        return (placement as? CatalogStickerPlacement.Placed)?.media
    }

    private suspend fun openingOf(project: Project, soundId: String): String? {
        val file = project.soundFileOf(soundId) ?: return null
        val peaks = (readWaveform(file) as? Outcome.Success)?.value ?: return null
        return project.mouthOpening(soundId, peaks)
    }

    private fun tooQuiet() = host.showToast(ToastMessage.Explain(Explanation.TALK_QUIET))

    private fun openMouthId(): String? = host.uiState.overlayPanel?.takeIf { it.panel == OverlayPanel.TALK }?.itemId

    // The mouth plays once and the playhead comes back to its start, where it can be dragged.
    private fun play(mouthId: String) {
        val mouth = host.currentProject()?.stickerItem(mouthId) ?: return
        val session = host.preview ?: return
        stopPlaying()
        playing = host.scope.launch {
            if (session.playOnce(mouth.startUs, mouth.startUs + mouth.durationUs)) session.seekTo(mouth.startUs)
        }
    }

    // A sound asked for while the mouth plays belongs where the mouth starts, not where the picture happens to be.
    private fun backToStart(mouthId: String) {
        val isPlaying = playing?.isActive == true
        stopPlaying()
        if (isPlaying) host.currentProject()?.stickerItem(mouthId)?.let { host.preview?.seekTo(it.startUs) }
    }

    private fun stopPlaying() {
        playing?.cancel()
        playing = null
    }

    private companion object {
        const val NO_SOUND = "none"
    }
}
