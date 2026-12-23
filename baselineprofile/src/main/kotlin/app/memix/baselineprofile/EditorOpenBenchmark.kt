package app.memix.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memix.baselineprofile.MemixJourneys.openEditorScene
import app.memix.baselineprofile.MemixJourneys.targetPackage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How long the editor takes to open on the `timeline-check` scene (the "open an editor under 1 s" target), read from the app's own
 * trace sections `Memix.previewOpen` (preview created to its first picture) and `Memix.timelineFirstFrame` (timeline composed
 * to its first drawn frame). Prints durations; asserts nothing. Run: `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalMetricApi::class)
class EditorOpenBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test fun editorOpenNone() = open(CompilationMode.None())

    @Test fun editorOpenWithProfile() =
        open(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.UseIfAvailable))

    private fun open(compilation: CompilationMode) = rule.measureRepeated(
        packageName = targetPackage,
        metrics = listOf(
            FrameTimingMetric(),
            TraceSectionMetric("Memix.previewOpen", TraceSectionMetric.Mode.Sum),
            TraceSectionMetric("Memix.timelineFirstFrame", TraceSectionMetric.Mode.Sum),
        ),
        compilationMode = compilation,
        startupMode = null,
        iterations = ITERATIONS,
        setupBlock = { pressHome() },
    ) { openEditorScene() }

    private companion object {
        const val ITERATIONS = 8
    }
}
