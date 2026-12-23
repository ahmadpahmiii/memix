package app.memix.core.ui.trace

// Instruments signposts are added with the iOS performance pass; until then the sections do nothing on iOS.
internal actual fun beginTraceSection(name: String): Int = 0

internal actual fun endTraceSection(name: String, cookie: Int) = Unit
