package app.memix.core.ui.trace

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.memix.core.model.project.EffectTab
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield

// Copied only to the two disposable benchmark builds. A fresh app process owns each iteration.
object EffectsProbe {
    private var tab = EffectTab.MOTION
    private var drawn = 0
    private var ready = CompletableDeferred<Unit>()
    var finished by mutableStateOf(false)
        private set

    // On the UI thread, after the actual Image drew. Repeated draws of one tile count once.
    fun onDraw(category: EffectTab, position: Int) {
        if (category != tab || position !in 1..3) return
        drawn = drawn or (1 shl (position - 1))
        if (drawn == 7) ready.complete(Unit)
    }

    suspend fun run(open: () -> Unit, switch: () -> Unit) {
        delay(1000) // Let the hand-check scene settle before issuing the first editor intent.
        measure(EffectTab.MOTION, "MemixMotion", open)
        measure(EffectTab.RETRO, "MemixRetro", switch)
        // A cancelled interval also closes in finally. Only complete pairs get this separate marker.
        val completed = beginTraceSection("MemixDone")
        finished = true
        endTraceSection("MemixDone", completed)
    }

    private suspend fun measure(category: EffectTab, name: String, send: () -> Unit) {
        tab = category
        drawn = 0
        ready = CompletableDeferred()
        val cookie = beginTraceSection(name)
        try {
            send()
            ready.await()
        } finally {
            endTraceSection(name, cookie)
        }
        yield() // Leave the draw callback before changing editor state.
    }
}
