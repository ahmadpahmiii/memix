package app.memix.core.ui.trace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * Marks "this screen part showed up" in a system trace (P6-02a): a section called [name] runs from the first composition of the
 * caller to the first frame drawn after it, so a Perfetto trace or a macrobenchmark's TraceSectionMetric reads how long a part took
 * to appear. Leaving the screen early closes the section.
 */
@Composable
fun TraceUntilFirstFrame(name: String) {
    val section = remember(name) { TraceSection(name) }
    // The callback of the first frame after composition runs before that frame's layout and draw, so this ends the section at the
    // start of the frame that shows the part: one frame (about 16 ms) short of "drawn", the cheapest honest mark that needs no draw hook.
    LaunchedEffect(section) {
        withFrameNanos { }
        section.end()
    }
}

/** Begins when the composition remembers it (after composition, never during it) and ends exactly once, however the screen part leaves. */
private class TraceSection(private val name: String) : RememberObserver {
    private var cookie = NOT_STARTED

    override fun onRemembered() {
        cookie = beginTraceSection(name)
    }

    fun end() {
        if (cookie == NOT_STARTED) return
        endTraceSection(name, cookie)
        cookie = NOT_STARTED
    }

    override fun onForgotten() = end()

    override fun onAbandoned() = Unit

    private companion object {
        const val NOT_STARTED = -1
    }
}

/** Starts an asynchronous trace section and returns the cookie [endTraceSection] needs. Cheap; a no-op where no tracer exists. */
internal expect fun beginTraceSection(name: String): Int

internal expect fun endTraceSection(name: String, cookie: Int)

/** Elapsed work across coroutine suspensions, including jobs interrupted by cancellation. Use fixed, non-user labels. */
suspend fun <T> traceWork(name: String, work: suspend () -> T): T {
    val cookie = beginTraceSection(name)
    return try {
        work()
    } finally {
        endTraceSection(name, cookie)
    }
}
