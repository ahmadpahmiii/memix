package app.memix.core.domain.template

import kotlinx.coroutines.flow.StateFlow

/** What the Template screen's preview shows and the controls say. */
data class TemplatePreviewState(
    val playing: Boolean = false,
    val muted: Boolean = true,
    /** The first picture is ready, so the poster can fade to the video. */
    val firstFrameShown: Boolean = false,
    /** The file could not be read (offline and never played before, or damaged): the screen keeps the poster. */
    val failed: Boolean = false,
)

/**
 * The small player behind the Template screen's preview (spec P4-05 → The Template screen): muted, plays [LOOP_COUNT] times
 * then stops on its first frame. Not the editor's player. Main thread only; the caller closes it.
 */
interface TemplatePreviewPlayer : AutoCloseable {
    val state: StateFlow<TemplatePreviewState>

    /** Plays when paused (from the start after the last loop), pauses when playing. */
    fun togglePlayback()

    /** Pauses; nothing when it isn't playing (the app left the screen). */
    fun pause()

    fun toggleMuted()

    /** Where it is in the file, so a player released while the screen is covered can come back to the same place. */
    fun positionMs(): Long

    companion object {
        /** Loops before it pauses on the first frame (WCAG 2.2.2: moving content has a stop). */
        const val LOOP_COUNT = 3
    }
}

/** Platform side of the preview. The file is read through a cache on the phone, so a preview played once plays offline. */
interface TemplatePreviewPlayers {
    /** Opens [url] muted at [startPositionMs]; starts playing at once when [startPlaying], else waits paused on that frame. */
    fun open(url: String, startPlaying: Boolean, startPositionMs: Long = 0L): TemplatePreviewPlayer
}

/** Opens the preview player of one template; the caller closes it. */
class OpenTemplatePreviewUseCase(private val players: TemplatePreviewPlayers) {
    operator fun invoke(url: String, startPlaying: Boolean, startPositionMs: Long = 0L): TemplatePreviewPlayer =
        players.open(url, startPlaying, startPositionMs)
}
