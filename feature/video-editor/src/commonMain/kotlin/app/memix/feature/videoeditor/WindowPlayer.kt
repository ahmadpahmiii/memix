package app.memix.feature.videoeditor

import app.memix.core.domain.video.PreviewSession
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What [WindowPlayer] asks of the preview (spec P4-11 → Interactions); [PreviewSession] is adapted by [asWindowPreview]. */
internal interface WindowPreview {
    val isCatchingUp: Boolean
    val isPlaying: Boolean
    val positionUs: Long
    fun seekTo(positionUs: Long)
    fun play()
    fun pause()
}

internal fun PreviewSession.asWindowPreview(): WindowPreview = object : WindowPreview {
    override val isCatchingUp get() = playback.value.isCatchingUp
    override val isPlaying get() = playback.value.isPlaying
    override val positionUs get() = this@asWindowPreview.positionUs.value
    override fun seekTo(positionUs: Long) = this@asWindowPreview.seekTo(positionUs)
    override fun play() = this@asWindowPreview.play()
    override fun pause() = this@asWindowPreview.pause()
}

/**
 * Plays a window of the preview once, then pauses: the one "play the window" helper of the Looks and Animate tools. A newer [play] replaces the running one without
 * pausing (the new one keeps playing); [stop] ends it and pauses, so closing the panel never leaves the preview running to the end of the clip.
 */
internal class WindowPlayer(private val scope: CoroutineScope, private val preview: () -> WindowPreview?) {
    private var job: Job? = null

    /** Plays from [fromUs] to [toUs]; a stage tap (pause) or the limit ends it sooner. */
    fun play(fromUs: Long, toUs: Long) {
        val session = preview() ?: return
        job?.cancel()
        job = scope.launch {
            // The preview builds the new composition first; wait for it to show (a replay has none), then for it to end.
            val waiting = TimeSource.Monotonic.markNow()
            while (isActive && !session.isCatchingUp && waiting.elapsedNow() < REBUILD_START_LIMIT) delay(POLL)
            while (isActive && session.isCatchingUp && waiting.elapsedNow() < REBUILD_LIMIT) delay(POLL)
            session.seekTo(fromUs)
            session.play()
            val started = TimeSource.Monotonic.markNow()
            while (isActive && session.positionUs < toUs && started.elapsedNow() < PLAY_LIMIT) {
                delay(POLL)
                // Playback takes a moment to start; after that, not playing means the user stopped it.
                if (started.elapsedNow() > GRACE && !session.isPlaying) return@launch
            }
            session.pause()
        }
    }

    /** Ends a running window and pauses the preview; does nothing when none runs. */
    fun stop() {
        val running = job?.isActive == true
        job?.cancel()
        job = null
        if (running) preview()?.pause()
    }

    private companion object {
        val PLAY_LIMIT = 6_000.milliseconds
        val REBUILD_START_LIMIT = 400.milliseconds
        val REBUILD_LIMIT = 3_000.milliseconds
        val GRACE = 300.milliseconds
        val POLL = 16.milliseconds
    }
}
