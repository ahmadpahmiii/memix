package app.memix.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memix.baselineprofile.MemixJourneys.startToHome
import app.memix.baselineprofile.MemixJourneys.targetPackage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold and warm start to Home, with no ahead-of-time compilation and with the baseline profile (P6-02a). A measurement tool: it
 * prints `timeToInitialDisplayMs` per iteration and asserts nothing. Compare each `...None` with its `...WithProfile`; until a
 * profile is committed (P6-02b) the two are the same code. Run: `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test fun coldStartNone() = start(StartupMode.COLD, CompilationMode.None())

    @Test fun coldStartWithProfile() = start(StartupMode.COLD, withProfile())

    @Test fun warmStartNone() = start(StartupMode.WARM, CompilationMode.None())

    @Test fun warmStartWithProfile() = start(StartupMode.WARM, withProfile())

    private fun start(mode: StartupMode, compilation: CompilationMode) = rule.measureRepeated(
        packageName = targetPackage,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilation,
        startupMode = mode,
        iterations = ITERATIONS,
        setupBlock = { pressHome() },
    ) { startToHome() }

    /** Uses the profile when one is installed and falls back to no compilation, so the class runs before the first profile exists. */
    private fun withProfile() = CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.UseIfAvailable)

    private companion object {
        const val ITERATIONS = 10
    }
}
