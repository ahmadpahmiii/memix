package app.memix.feature.videoeditor

import app.memix.core.domain.video.PreviewSession
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/**
 * Plays from [fromUs] to [toUs] once, right after an edit, then pauses; false when the user stopped it sooner (a tap on the stage). Used by a transition's cut (P4-08 →
 * The Transition panel), a meme moment (L-31) and, whole, a chat story (L-39). It gives up after [limit], so a preview that is stuck never plays on by itself.
 */
internal suspend fun PreviewSession.playOnce(fromUs: Long, toUs: Long, limit: Duration = PLAY_LIMIT): Boolean {
    // The preview builds the new composition first (spec P4-08 → States, "Preview catching up"); the edit plays on it.
    // The rebuild starts a moment after the commit: wait for it to show (a replay has none), then for it to end.
    val waiting = TimeSource.Monotonic.markNow()
    while (!playback.value.isCatchingUp && waiting.elapsedNow() < REBUILD_START_LIMIT) delay(POLL)
    while (playback.value.isCatchingUp && waiting.elapsedNow() < REBUILD_LIMIT) delay(POLL)
    seekTo(fromUs)
    play()
    val started = TimeSource.Monotonic.markNow()
    while (positionUs.value < toUs && started.elapsedNow() < limit) {
        delay(POLL)
        // Playback takes a moment to start; after that, not playing means the user stopped it.
        if (started.elapsedNow() > GRACE && !playback.value.isPlaying) return false
    }
    pause()
    return true
}

private val PLAY_LIMIT = 6_000.milliseconds
private val REBUILD_START_LIMIT = 400.milliseconds
private val REBUILD_LIMIT = 3_000.milliseconds
private val GRACE = 300.milliseconds
private val POLL = 16.milliseconds
