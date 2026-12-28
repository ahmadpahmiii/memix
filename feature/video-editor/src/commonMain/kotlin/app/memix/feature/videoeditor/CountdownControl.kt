package app.memix.feature.videoeditor

import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.countdown
import app.memix.core.domain.project.countdownClips
import app.memix.core.domain.project.countdownItems
import app.memix.core.domain.project.setCountdown
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.model.project.CountdownCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.text.takeGraphemes
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Countdown (L-40, spec docs/ux/specs/L-40-countdown.md): the video's 3 to 5 clips get their numbers, down to 1, and a list at the side that fills as they play, as one undo
 * step. The sheet reads the countdown back from the project, so it can be renamed or made anew at any time.
 */
internal class CountdownControl(
    private val host: EditorHost,
    private val measure: CaptionBlockMeasure,
    private val startThumbnails: StartThumbnailsUseCase,
    private val decodeDispatcher: CoroutineDispatcher,
    private val pickClips: () -> Unit,
) {
    private var reading: Job? = null
    private var playing: Job? = null

    /** The tool: with too few clips it asks for them first, and [open] follows once they have landed. */
    fun start() {
        val project = host.currentProject() ?: return
        if (project.countdownClips().size < CountdownCatalog.MIN_CLIPS) pickClips() else open()
    }

    fun open() {
        val project = host.currentProject() ?: return
        val clips = project.countdownClips()
        if (clips.size < CountdownCatalog.MIN_CLIPS) return host.showToast(ToastMessage.Explain(Explanation.COUNTDOWN_TOO_FEW))
        if (clips.size > CountdownCatalog.MAX_CLIPS) return host.showToast(ToastMessage.Explain(Explanation.COUNTDOWN_TOO_MANY))
        host.preview?.pause()
        val made = project.countdown()
        val rows = clips.mapIndexed { index, clip -> CountdownClipUi(clip.id, clips.size - index, made?.names?.get(clip.id).orEmpty()) }
        host.updateUiState { it.copy(countdownSheet = CountdownSheetUi(made?.title, rows.toImmutableList(), isMade = made != null)) }
        readPictures(clips)
    }

    fun close() {
        reading?.cancel()
        host.updateUiState { it.copy(countdownSheet = null) }
        host.returnFocusTo(FocusTarget.COUNTDOWN_TOOL)
    }

    /** Add countdown, or Update countdown: [names] in play order. */
    fun make(title: String, names: List<String>) {
        close()
        val clips = host.currentProject()?.countdownClips() ?: return
        val kept = names.map { it.takeGraphemes(CountdownCatalog.MAX_NAME) }
        if (!host.commit(VideoEdit.COUNTDOWN, value = clips.size.toString()) { it.setCountdown(title.takeGraphemes(CountdownCatalog.MAX_TITLE), kept, measure, host::newId) }) return
        val items = host.currentProject()?.countdownItems().orEmpty()
        val landed = host.newLanding(items.map { it.id }.toPersistentSet())
        host.updateUiState { it.copy(landed = landed) }
        host.showToast(ToastMessage.CountdownAdded(clips.size), spokenOnly = true)
        // Until the second number has its name, so the list is seen filling.
        val session = host.preview ?: return
        playing?.cancel()
        playing = host.scope.launch { if (session.playOnce(0L, clips[1].startUs + SECOND_NUMBER_US)) session.seekTo(0L) }
    }

    // Each clip's first frame, one after the other; a clip that can't be read keeps its empty tile.
    private fun readPictures(clips: List<MediaClip>) {
        reading?.cancel()
        reading = host.scope.launch {
            startThumbnails().use { reader ->
                for (clip in clips) {
                    val picture = reader.pictureOf(clip, clip.firstFrameUs, PICTURE_LONG_SIDE_PX, decodeDispatcher) ?: continue
                    host.updateUiState { state ->
                        val sheet = state.countdownSheet ?: return@updateUiState state
                        state.copy(countdownSheet = sheet.copy(clips = sheet.clips.map { if (it.clipId == clip.id) it.copy(picture = picture) else it }.toImmutableList()))
                    }
                }
            }
        }
    }

    private companion object {
        /** Sharp in a 48 dp tile at 3x, also for a tall picture. */
        const val PICTURE_LONG_SIDE_PX = 256
        const val SECOND_NUMBER_US = 1_500_000L
    }
}
