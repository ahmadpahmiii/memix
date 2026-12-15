package app.memix.baselineprofile

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Direction

/**
 * The user journeys the profile generator records and the benchmarks measure (P6-02a). Each one drives the real app through
 * accessibility labels and hand-check hooks, so it needs no test tags in the app code.
 *
 * Assumptions, written in docs/qa/phase-6/engineer-hand-checks.md: the phone's language is English (labels are matched by their
 * English text), and the debug media for the `timeline-check` scene was pushed under a debug install first (the benchmark build
 * keeps that data). A journey whose screen never shows logs why under [TAG] and returns, so a missing prerequisite shortens
 * the profile instead of failing the run.
 */
internal object MemixJourneys {
    const val TAG = "MemixJourneys"
    private const val MAIN_ACTIVITY = "app.memix.android.MainActivity"
    private const val SCENE_EXTRA = "memix.openEditor"
    private const val TEMPLATES_EXTRA = "memix.openTemplates"
    private const val EDITOR_SCENE = "timeline-check"
    private const val SCREEN_TIMEOUT_MS = 15_000L
    private const val SWIPE_PERCENT = 0.8f
    private const val SWIPE_STEPS = 20
    private const val POLL_MS = 250L
    private const val SWIPES_PER_DIRECTION = 3

    val targetPackage: String
        get() = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "app.memix"

    /** Cold or warm start to the Home tab. */
    fun MacrobenchmarkScope.startToHome() {
        pressHome()
        startActivityAndWait()
        if (!waitForLabel("Home")) Log.w(TAG, "Home never showed; is the first-run Region sheet or the consent form in the way?")
    }

    /** Open the Templates tab with the app's own tab hook, then scroll its list. */
    fun MacrobenchmarkScope.openTemplatesTab() {
        launchWithExtra(TEMPLATES_EXTRA, "list")
        if (!waitForLabel("Templates")) return skip("Templates tab")
        device.waitForIdle()
        scrollListDown()
    }

    /** The Create sheet's entry cards, which lead to the media picker (a system screen the journeys do not enter). */
    fun MacrobenchmarkScope.openCreateSheet() {
        startToHome()
        val create = findLabelled("Create") ?: return skip("Create button")
        create.click()
        if (!waitForLabel("Video meme")) return skip("Create sheet")
        device.pressBack()
    }

    /** Open the video editor on the hand-check timeline scene and wait for its timeline. Returns whether it showed. */
    fun MacrobenchmarkScope.openEditorScene(): Boolean {
        launchWithExtra(SCENE_EXTRA, EDITOR_SCENE)
        val shown = waitForLabel("Timeline")
        if (!shown) skip("editor scene $EDITOR_SCENE (push the debug media first)")
        return shown
    }

    /** Scroll the editor's timeline sideways and back, the 60 fps path. */
    fun MacrobenchmarkScope.scrollTimeline() {
        val timeline = findLabelled("Timeline") ?: return skip("timeline scroll")
        timeline.setGestureMargin(device.displayWidth / 10)
        repeat(SWIPES_PER_DIRECTION) { timeline.swipe(Direction.LEFT, SWIPE_PERCENT) }
        repeat(SWIPES_PER_DIRECTION) { timeline.swipe(Direction.RIGHT, SWIPE_PERCENT) }
        device.waitForIdle()
    }

    /** Open the editor's meme sound picker, then close it. */
    fun MacrobenchmarkScope.openSoundPicker() {
        if (!openEditorScene()) return
        val add = findLabelled("Add a meme sound") ?: return skip("Add a meme sound row")
        add.click()
        if (!waitForLabel("Meme sounds")) return skip("sound picker")
        device.waitForIdle()
        scrollListDown()
        device.pressBack()
    }

    /** Open the editor's Export sheet and stop there: no export starts, no ad shows. */
    fun MacrobenchmarkScope.openExportSheet() {
        if (!openEditorScene()) return
        val export = findLabelled("Export") ?: return skip("Export button")
        export.click()
        if (!waitForLabel("Export video")) return skip("Export sheet")
        device.waitForIdle()
        device.pressBack()
    }

    private fun MacrobenchmarkScope.launchWithExtra(name: String, value: String) {
        pressHome()
        val intent = Intent(Intent.ACTION_MAIN)
            .setClassName(targetPackage, MAIN_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(name, value)
        startActivityAndWait(intent)
    }

    private fun MacrobenchmarkScope.waitForLabel(label: String): Boolean {
        val deadlineMs = SystemClock.elapsedRealtime() + SCREEN_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadlineMs) {
            if (findLabelled(label) != null) return true
            SystemClock.sleep(POLL_MS)
        }
        return false
    }

    /** Compose shows a Text as the node's text and a semantics contentDescription as its description; accept either. */
    private fun MacrobenchmarkScope.findLabelled(label: String): UiObject2? =
        device.findObject(By.text(label)) ?: device.findObject(By.desc(label))

    private fun MacrobenchmarkScope.scrollListDown() {
        val width = device.displayWidth
        val height = device.displayHeight
        repeat(SWIPES_PER_DIRECTION) { device.swipe(width / 2, height * 7 / 10, width / 2, height * 3 / 10, SWIPE_STEPS) }
        device.waitForIdle()
    }

    private fun skip(what: String) {
        Log.w(TAG, "Skipped: $what did not show. The profile or the numbers will not cover it.")
    }

}
