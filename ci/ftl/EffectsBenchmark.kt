package app.memix.baselineprofile

import android.content.Intent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** On-demand profiling only. The report collector checks trace coverage, never a speed threshold. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalMetricApi::class)
class EffectsBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test fun motionToRetro() = rule.measureRepeated(
        packageName = "app.memix",
        metrics = listOf(
            FrameTimingMetric(),
            TraceSectionMetric("MemixDone", TraceSectionMetric.Mode.Count),
            TraceSectionMetric("MemixMotion", TraceSectionMetric.Mode.Sum),
            TraceSectionMetric("MemixRetro", TraceSectionMetric.Mode.Sum),
        ),
        compilationMode = CompilationMode.Full(),
        iterations = 10,
        setupBlock = { killProcess(); pressHome() },
    ) {
        val launch = Intent(Intent.ACTION_MAIN)
            .setClassName("app.memix", "app.memix.android.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra("memix.openEditor", "effects-check")
        startActivityAndWait(launch)
        device.wait(Until.hasObject(By.desc("Memix effects drawn")), 15_000L)
        device.waitForIdle(500)
    }
}
