package app.memix.core.ui.trace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * Marks "this screen part showed up" in a system trace (P6-02a): a section called [name] runs from the first composition of the
 * caller to the first frame drawn after it, so a Perfetto trace or a macrobenchmark's TraceSectionMetric reads how long a part took
 * to appear. Costs two trace calls and one coroutine. Leaving the screen early closes the section.
 */
@Composable
fun TraceUntilFirstFrame(name: String) {
    val cookie = remember(name) { beginTraceSection(name) }
    LaunchedEffect(cookie) {
        try {
            // The first frame callback runs before the frame that draws the composition; the second runs after it was drawn.
            withFrameNanos { }
            withFrameNanos { }
        } finally {
            endTraceSection(name, cookie)
        }
    }
}

/** Starts an asynchronous trace section and returns the cookie [endTraceSection] needs. Cheap; a no-op where no tracer exists. */
internal expect fun beginTraceSection(name: String): Int

internal expect fun endTraceSection(name: String, cookie: Int)
