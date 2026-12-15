package app.memix.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.memix.baselineprofile.MemixJourneys.openCreateSheet
import app.memix.baselineprofile.MemixJourneys.openEditorScene
import app.memix.baselineprofile.MemixJourneys.openExportSheet
import app.memix.baselineprofile.MemixJourneys.openSoundPicker
import app.memix.baselineprofile.MemixJourneys.openTemplatesTab
import app.memix.baselineprofile.MemixJourneys.scrollTimeline
import app.memix.baselineprofile.MemixJourneys.startToHome
import app.memix.baselineprofile.MemixJourneys.targetPackage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the Baseline Profile (P6-02a): the classes and methods the critical journeys run, which ART then compiles ahead of time.
 * Run on a phone or emulator with `./gradlew :androidApp:generateBaselineProfile` (docs/TECHNICAL_DESIGN.md -> Performance tooling).
 * This is a recorder, not a test: it asserts nothing, and a journey that cannot reach its screen is skipped.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    /** Only the start to Home: the startup profile R8 uses to lay the dex out, so it must stay small. */
    @Test
    fun generateStartup() = rule.collect(packageName = targetPackage, includeInStartupProfile = true) {
        startToHome()
    }

    /** Every critical journey, for the baseline profile ART compiles ahead of time (not part of the startup profile). */
    @Test
    fun generate() = rule.collect(packageName = targetPackage, includeInStartupProfile = false) {
        startToHome()
        openTemplatesTab()
        openCreateSheet()
        if (openEditorScene()) scrollTimeline()
        openSoundPicker()
        openExportSheet()
    }
}
