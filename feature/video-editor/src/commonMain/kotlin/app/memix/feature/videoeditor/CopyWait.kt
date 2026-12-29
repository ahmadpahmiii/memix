package app.memix.feature.videoeditor

import app.memix.core.domain.video.CopyFailure
import app.memix.core.model.project.FreezeReverseCatalog
import app.memix.core.model.project.Project
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the engine prepares a copy of a clip for: Reverse (P4-10) or smooth slow motion (L-59). */
enum class CopyKind { REVERSE, SMOOTH }

/**
 * The wait while the engine prepares copies of one [kind]: it shows ("Reversing 40%", "Smoothing 40%") once it has taken a second, is spoken every quarter, and its end is spoken
 * while a clip still wants the copy ([isWanted]). The user can go on editing meanwhile.
 */
internal class CopyWait(private val host: EditorHost, private val kind: CopyKind, private val isWanted: (Project) -> Boolean) {
    private var statusTimer: Job? = null
    private var preparing = false
    private var statusShown = false
    private var lastSpokenQuarter = 0
    private var latestPercent = 0
    private val failuresHandled = mutableSetOf<String>()

    /** How far the slowest copy is (null when none is being made): the status appears only when it isn't ready after a second and goes with a fade when it is. */
    fun onPercent(percent: Int?) {
        if (percent == null) return finish()
        if (!preparing) {
            preparing = true
            lastSpokenQuarter = 0
            statusTimer = host.scope.launch {
                delay(FreezeReverseCatalog.STATUS_AFTER_MS.milliseconds)
                statusShown = true
                show(latestPercent)
            }
        }
        latestPercent = percent
        if (!statusShown) return
        show(percent)
        speakEveryQuarter(percent)
    }

    /** Runs [switchOff] once for each clip in [failures], all of this kind. */
    fun onFailures(failures: List<CopyFailure>, switchOff: (CopyFailure) -> Unit) {
        failuresHandled.retainAll(failures.map { it.itemId }.toSet())
        failures.filter { failuresHandled.add(it.itemId) }.forEach(switchOff)
    }

    private fun show(percent: Int?) = host.updateUiState {
        when (kind) {
            CopyKind.REVERSE -> it.copy(reversePercent = percent)
            CopyKind.SMOOTH -> it.copy(smoothPercent = percent)
        }
    }

    // A screen reader hears the progress at most every 25% (spec P4-10 → Accessibility), never on each percent.
    private fun speakEveryQuarter(percent: Int) {
        val quarter = percent / QUARTER
        if (quarter <= lastSpokenQuarter) return
        lastSpokenQuarter = quarter
        host.showToast(ToastMessage.CopyProgress(kind, quarter * QUARTER), spokenOnly = true)
    }

    private fun finish() {
        if (!preparing) return
        preparing = false
        statusTimer?.cancel()
        statusTimer = null
        if (!statusShown) return
        statusShown = false
        show(null)
        // Switching it off while the copy was being made also ends the wait, and nothing is ready then.
        if (host.currentProject()?.let(isWanted) == true) host.showToast(ToastMessage.CopyReady(kind), spokenOnly = true)
    }

    private companion object {
        const val QUARTER = 25
    }
}
