package app.memix.core.ui.trace

import android.os.Trace
import java.util.concurrent.atomic.AtomicInteger

private val nextCookie = AtomicInteger()

internal actual fun beginTraceSection(name: String): Int =
    nextCookie.incrementAndGet().also { cookie -> Trace.beginAsyncSection(name, cookie) }

internal actual fun endTraceSection(name: String, cookie: Int) = Trace.endAsyncSection(name, cookie)
