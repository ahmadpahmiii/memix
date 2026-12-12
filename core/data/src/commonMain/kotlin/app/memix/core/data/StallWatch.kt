package app.memix.core.data

import kotlin.time.Duration
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** A download received no bytes for the stall time. Counts as a network failure: a retry may work. */
internal class StalledException : Exception("No bytes for too long")

/**
 * Runs [body] and fails it with [StalledException] when no bytes arrive for [stallTime]. [body] calls `sawBytes` with the bytes received
 * so far; each call restarts the wait (collectLatest cancels the old delay), and the first wait starts with the request.
 */
internal suspend fun <T> withStallWatch(stallTime: Duration, body: suspend (sawBytes: (Long) -> Unit) -> T): T = coroutineScope {
    val bytesSeen = MutableStateFlow(-1L)
    val watchdog = launch {
        bytesSeen.collectLatest {
            delay(stallTime)
            throw StalledException()
        }
    }
    try {
        body { received -> bytesSeen.value = received }
    } finally {
        watchdog.cancel()
    }
}
