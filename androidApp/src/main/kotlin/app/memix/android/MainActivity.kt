package app.memix.android

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.memix.App
import app.memix.SharedMedia
import app.memix.debug.AdCountersReset
import app.memix.debug.WatermarkRewardHook
import app.memix.debug.BgRemoveFailure
import app.memix.debug.DraftsCheck
import app.memix.debug.ExportCheck
import app.memix.debug.ImportSaveFailure
import app.memix.debug.MemixTestCrash
import app.memix.debug.PhotoExportCheck
import app.memix.debug.SceneRender
import app.memix.debug.SegmentCheck
import app.memix.debug.VoiceoverOffset
import app.memix.platform.services.ConsentDebug
import app.memix.platform.services.LanguageOverride
import app.memix.platform.services.VersionCodeCheck
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    // What another app shared (L-13), until the app has taken it.
    private var sharedMedia by mutableStateOf<SharedMedia?>(null)

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(LanguageOverride.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        // Memix is dark-only, so system bar icons stay light even when the phone uses a light theme.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val isDebugBuild = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val handChecks = resources.getBoolean(R.bool.memix_hand_checks)
        // Debug and benchmark builds (P0-08, P1-15): adb shell am start -n app.memix/.android.MainActivity --ez memix.testCrash true
        // The benchmark build is minified, so this is the way to see that a crash reaches Crashlytics deobfuscated.
        if (handChecks && intent.getBooleanExtra("memix.testCrash", false)) throw MemixTestCrash()
        // Debug-only project checks (P1-01 round trip, P1-07 auto-save): --es memix.projectCheck <step>, see ProjectChecks.kt.
        val projectCheckStep = intent.getStringExtra("memix.projectCheck")
        if (isDebugBuild && projectCheckStep != null && savedInstanceState == null) startProjectCheck(projectCheckStep)
        // Debug-only export (P1-03): push the test media first (TECHNICAL_DESIGN), then --ez memix.exportCheck true. Logcat tag MemixExportCheck.
        // P1-13: add --ez memix.exportWatermarkFree true to leave out the "Memix" mark (for frame comparisons with the preview).
        val watermark = !intent.getBooleanExtra("memix.exportWatermarkFree", false)
        if (isDebugBuild && intent.getBooleanExtra("memix.exportCheck", false)) lifecycleScope.launch { ExportCheck().run(watermark) }
        // Debug-only (P1-08 export sync): --ez memix.exportLatestDraft true exports the draft edited last and logs where its
        // sounds start. Logcat tag MemixExportCheck; steps in docs/qa/phase-1/engineer-hand-checks.md → P1-08. P1-10: add
        // --ei memix.exportShortSide 720 for a 720p file (captions laid out at the canvas size either way).
        if (isDebugBuild && savedInstanceState == null && intent.getBooleanExtra("memix.exportLatestDraft", false)) {
            val shortSide = intent.getIntExtra("memix.exportShortSide", 0).takeIf { it > 0 }
            lifecycleScope.launch { ExportCheck().runLatestDraft(shortSide, watermark) }
        }
        // Debug and benchmark builds (P1-04): --es memix.openEditor <project> opens a hand-check project in the editor.
        // Projects and steps: docs/qa/phase-1/engineer-hand-checks.md → P1-04. Logcat tag MemixEditorCheck.
        val editorCheck = if (handChecks && savedInstanceState == null) intent.getStringExtra("memix.openEditor") else null
        // Debug and benchmark builds (P1-02 N2): --ez memix.failImportSave true makes the next import's first save fail as if
        // the phone were full. Steps: docs/qa/phase-1/engineer-hand-checks.md → P1-04.
        if (handChecks && savedInstanceState == null && intent.getBooleanExtra("memix.failImportSave", false)) ImportSaveFailure.arm()
        // Debug and benchmark builds (P1-14): --ez memix.draftsCheck true saves 25 drafts for the Drafts list checks. Logcat tag
        // MemixDraftsCheck; steps in docs/qa/phase-1/engineer-hand-checks.md → P1-14.
        if (handChecks && savedInstanceState == null && intent.getBooleanExtra("memix.draftsCheck", false)) lifecycleScope.launch { DraftsCheck().run() }
        // Debug and benchmark builds (P2-01): --es memix.renderScene <photo project id> --ei memix.renderWidth 1080 writes the saved
        // scene to cache/scene-renders/<id>-<width>.png through the editor's scene-drawing function. Logcat tag MemixSceneRender.
        val renderScene = if (handChecks && savedInstanceState == null) intent.getStringExtra("memix.renderScene") else null
        if (renderScene != null) {
            val width = intent.getIntExtra("memix.renderWidth", 1080)
            // P2-02: --ei memix.renderShortSide 1080|2160 sizes the canvas's shorter side instead of the width (the formats' two export sizes).
            val shortSide = intent.getIntExtra("memix.renderShortSide", 0)
            lifecycleScope.launch { SceneRender().run(renderScene, width, shortSide) }
        }
        // Debug and benchmark builds (P2-08): --es memix.exportPhoto <photo project id> exports it through the sheet's own renderer; options
        // --es memix.exportPhotoFormat jpg|png, --ei memix.exportPhotoQuality 90, --ei memix.exportShortSide 1080|2160,
        // --es memix.exportPhotoTo cache|gallery|clipboard, --ez memix.exportWatermarkFree true. Logcat tag MemixPhotoExport.
        val exportPhoto = if (handChecks && savedInstanceState == null) intent.getStringExtra("memix.exportPhoto") else null
        if (exportPhoto != null) {
            val format = intent.getStringExtra("memix.exportPhotoFormat")
            val quality = intent.getIntExtra("memix.exportPhotoQuality", 0)
            val shortSide = intent.getIntExtra("memix.exportShortSide", 0)
            val destination = intent.getStringExtra("memix.exportPhotoTo")
            lifecycleScope.launch { PhotoExportCheck().run(exportPhoto, format, quality, shortSide, destination, watermark) }
        }
        // Debug and benchmark builds (P2-07): --es memix.bgRemoveFail unavailable|offline|memory|none|slow|off makes the cut-out end that way
        // (the spec's bg-remove-fail:<kind> hooks), so each status card can be reached. Steps in docs/qa/phase-2/engineer-hand-checks.md.
        if (handChecks && savedInstanceState == null) intent.getStringExtra("memix.bgRemoveFail")?.let(BgRemoveFailure::arm)
        // Debug and benchmark builds (P2-06): --es memix.segmentCheck <photo path under files/> --ei memix.segmentPasses 6 (--ez memix.segmentKeepMasks true) runs
        // the cut-out that many times and logs each duration. Logcat tag MemixSegmentCheck; steps in docs/qa/phase-2/engineer-hand-checks.md.
        val segmentCheck = if (handChecks && savedInstanceState == null) intent.getStringExtra("memix.segmentCheck") else null
        if (segmentCheck != null) {
            val passes = intent.getIntExtra("memix.segmentPasses", 6)
            val keepMasks = intent.getBooleanExtra("memix.segmentKeepMasks", false)
            lifecycleScope.launch { SegmentCheck().run(segmentCheck, passes, keepMasks) }
        }
        // Debug and benchmark builds (P3-08): --el memix.voiceoverOffsetUs <µs> moves every voiceover take later on the timeline (negative: earlier)
        // for the clap test; each take's offsets are logged under the tag MemixVoiceover. Steps in docs/qa/phase-3/engineer-hand-checks.md → P3-08.
        if (handChecks && intent.hasExtra("memix.voiceoverOffsetUs")) VoiceoverOffset.arm(intent.getLongExtra("memix.voiceoverOffsetUs", 0L))
        // Debug and benchmark builds (P4-05a): --es memix.openTemplates list opens the Templates tab; --es memix.openTemplates <template id> opens that template.
        val templatesCheck = if (handChecks && savedInstanceState == null) intent.getStringExtra("memix.openTemplates") else null
        // Debug and benchmark builds (P5-01): --es memix.consentGeography eea|not_eea|regulated_us|other|off makes Google's consent check see that
        // region (kept until `off`, so a launch from the icon keeps it); --ez memix.consentReset true clears the saved answer first. Release builds
        // never arm it. Steps in docs/qa/phase-5/engineer-hand-checks.md -> P5-01. Logcat tags MemixAds and MemixAnalytics.
        if (handChecks) {
            ConsentDebug.arm(this, intent.getStringExtra("memix.consentGeography"), reset = savedInstanceState == null && intent.getBooleanExtra("memix.consentReset", false))
        }
        // Debug and benchmark builds (P5-03): --ez memix.adCountersReset true forgets the finished-export count and the interstitials shown, for the 10-export
        // hand check. Steps in docs/qa/phase-5/engineer-hand-checks.md -> P5-03. Logcat tag MemixAds.
        if (handChecks && savedInstanceState == null && intent.getBooleanExtra("memix.adCountersReset", false)) lifecycleScope.launch { AdCountersReset().run() }
        // Debug and benchmark builds (P5-02): --es memix.watermarkReward grant|clear holds or drops the rewarded ad's reward without an ad.
        if (handChecks && savedInstanceState == null) intent.getStringExtra("memix.watermarkReward")?.let { WatermarkRewardHook().run(it) }
        // Debug and benchmark builds (P6-17, P6-14): --el memix.versionCode 2 makes the forced update and the hidden tools take this build for that version. Steps in docs/runbooks/force-update.md.
        if (handChecks && intent.hasExtra("memix.versionCode")) VersionCodeCheck.arm(intent.getLongExtra("memix.versionCode", 0L))
        sharedMedia = if (savedInstanceState == null) intent.sharedMedia() else savedInstanceState.sharedMedia()
        setContent {
            App(isDebugBuild, debugEditorProject = editorCheck, debugTemplates = templatesCheck, sharedMedia = sharedMedia, onSharedMediaTaken = { sharedMedia = null })
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        sharedMedia?.let(outState::putSharedMedia)
    }

    // A share while Memix is already open.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.sharedMedia()?.let { sharedMedia = it }
    }
}
