package app.memix.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memix.baselineprofile.MemixJourneys.openEditorScene
import app.memix.baselineprofile.MemixJourneys.scrollTimeline
import app.memix.baselineprofile.MemixJourneys.targetPackage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame timing while the editor's timeline scrolls sideways (the 60 fps target). Prints frame duration and overrun percentiles;
 * asserts nothing. The editor opens on
 * the `timeline-check` hand-check scene, so the debug media must be on the phone (docs/qa/phase-6/engineer-hand-checks.md).
 * Run: `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class TimelineScrollBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test fun timelineScrollNone() = scroll(CompilationMode.None())

    @Test fun timelineScrollWithProfile() =
        scroll(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.UseIfAvailable))

    private fun scroll(compilation: CompilationMode) = rule.measureRepeated(
        packageName = targetPackage,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilation,
        startupMode = null,
        iterations = ITERATIONS,
        setupBlock = { openEditorScene() },
    ) { scrollTimeline() }

    private companion object {
        const val ITERATIONS = 8
    }
}
