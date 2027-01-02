# Memix Experience & Performance Validation

**Date:** 2 January 2027 · **Base revision:** `main` (`3599b5ce`, includes PR #40 merged 2 January 2027; initial audit base was `065decf1`) · **PR #43 branch:** `exp/product-experience-optimization`
**Companion strategy:** [PRODUCT_EXPERIENCE_OPTIMIZATION.md](../product/PRODUCT_EXPERIENCE_OPTIMIZATION.md) · **Backlog:** [EXPERIENCE_BACKLOG.md](../product/EXPERIENCE_BACKLOG.md)
**Device measurement procedure & blank phone table:** [docs/qa/phase-6/engineer-hand-checks.md](phase-6/engineer-hand-checks.md)

This record separates **measured evidence**, **desktop-only experiments**, **historical emulator/simulator results**, and **unverified gaps**. No mobile performance improvement is claimed without valid physical-device measurements.

---

## 1. Physical Android Benchmark Failure Investigation (Run `53204008750`)

### Verified Facts from GitHub Actions (`gh run view 53204008750`)
- **Workflow:** `Effects benchmark` (`.github/workflows/performance-benchmark.yml`), `workflow_dispatch` on `main` (`065decf1`), mode `compare`, target physical device `shiba` (Pixel 8), API `34`, locale `en`, orientation `portrait`.
- **Build jobs (both PASSED):**
  - `build (base, 953da223eb530476ecbbd7bbf837297bdfe86956)` — job `164757410846`: **SUCCESS** (synthetic `effects-check.mp4` + `photo.png` generated, `prepare.py` instrumentation applied, `:androidApp:assembleBenchmarkRelease` + `:baselineprofile:assembleBenchmarkRelease` built, `collect.sh` manifest & signature checks passed, artifact `effects-base` uploaded).
  - `build (pr40, 3b87fdc5f4e46132cb9ae7faa7f92f7c82bb054e)` — job `164757410602`: **SUCCESS** (identical fixture hash verified by `cmp packages/effects-{base,pr40}/fixtures.sha256`, artifact `effects-pr40` uploaded).
- **Physical job (`164762150632`) — FAILED during baseline (`base`) run:**
  - Google Cloud Workload Identity auth, `setup-gcloud`, unlinked Spark billing check (`billingEnabled == false`, `billingAccountName == ""`), project number check, and physical device catalog check (`shiba`, API 34) all **PASSED**.
  - Baseline APKs (`effects-base/androidApp.apk`, `effects-base/baselineprofile.apk`) uploaded to Firebase Test Lab (`matrix-1zk41fqqu3j3z`).
  - Execution timeline:
    - `21:56:58` — `Test is Pending`
    - `21:57:46` — `Starting attempt 1.` / `Test is Running`
    - `21:59:11` — `A non-retryable error occurred.` / `Done. Test time = 59 (secs)`
    - Outcome table: `Failed | shiba-34-en-portrait | 1 test cases failed`
    - `gcloud firebase test android run` exited with **exit code 10** (instrumentation test failure).
  - **PR #40 was never submitted to Firebase Test Lab** because `ci/ftl/run.sh` runs under `set -euo pipefail` and exits immediately on the first failed `gcloud` run.
  - Note: Test Lab printed deprecation notice (`Firebase Test Lab is deprecated and will be fully shut down on September 30, 2027`).

### Why the Root Cause Cannot Be Declared from Public Logs Alone
Because `ci/ftl/run.sh:32-39` exits immediately when `gcloud` returns exit code 10, it does **not** fetch or print `test_result_1.xml`, `instrumentation.results`, or `logcat` from the private Test Lab GCS bucket (logged in GitHub Actions run `53204008750` job `164762150632` under `memix/53204008750-1/base/`, retained ~90 days).

**Do not infer a root cause or spend additional Spark quota before inspecting those already-stored files.**

### Zero-Cost Diagnostic Commands for the Owner ($0, 0 Test Lab Quota)
Run in Google Cloud Shell or locally with access to the isolated Spark Test Lab project (using the default bucket logged in run `53204008750`):
```bash
GCS_DIR="gs://<FTL_DEFAULT_BUCKET>/memix/53204008750-1/base"
gcloud storage ls "$GCS_DIR/**"
gcloud storage cat "$GCS_DIR/shiba-34-en-portrait/test_result_1.xml"
gcloud storage cat "$GCS_DIR/shiba-34-en-portrait/instrumentation.results" | tail -n 100
gcloud storage cat "$GCS_DIR/shiba-34-en-portrait/logcat" | grep -E "AndroidRuntime|FATAL|Macrobenchmark|MemixEditorCheck|MemixPreview|EffectsBenchmark|EffectsProbe" | tail -n 120
```

### Code-Evidenced Hypotheses to Check Against `test_result_1.xml` & `logcat`
1. **Macrobenchmark preflight / runtime check failure on FTL `shiba-34`:** `EffectsBenchmark.kt:22-33` uses `CompilationMode.Full()` + `FrameTimingMetric()` + `TraceSectionMetric(...)` with `iterations = 10`. A 59 s total test time is far too short for 10 × 15 s timeouts (150 s+), matching either `CompilationMode.Full()` (~20–35 s) + iteration 0 throwing an exception (e.g., `startActivityAndWait` failure, `Perfetto` capture/startup error, `FrameTimingMetric` missing-frames exception, or `androidx.benchmark` device check).
2. **Runtime crash or R8 stripping in `benchmarkRelease` with injected `prepare.py` code:** `prepare.py` injects `EffectsProbe`, `MainActivity` asset copy (`effects-check.mp4`, `photo.png`), and Compose `drawWithContent`/`semantics` hooks into `953da22` built with `isMinifyEnabled = true` and `google-services.ci.json`. Any runtime exception in `MainActivity.onCreate`, `openDebugEditorProject("effects-check")`, or `VideoEditorScreen` under `benchmarkRelease` would fail iteration 0 within seconds.
3. **Fresh-install startup interaction (`RegionSheet` / `StartConsentUseCase`):** On a fresh FTL device, `MainShell` initializes `RegionSheet` and `StartConsentUseCase` while `App.kt:309-316` navigates to `VideoEditorRoute`. Although `VideoEditorRoute` pushes over `MainRoute`, `logcat` will confirm whether `effects-check` actually opened and rendered.
4. **PR #40 status:** PR #40 (`perf/p6-02b-editor-traces`) was merged into `main` (`3599b5ce`) on 2 January 2027. However, **physical Android baseline/validation (`P6-02b`, FTL run `53204008750`) remains unverified** until `ci/ftl/run.sh` (or local USB phone `P6-02b` traces) completes valid physical-device runs with matching Android build fingerprints and verified Perfetto traces.

---

## 2. Baseline vs Candidate Measurements

### A. PR #40 Desktop Experiment (Desktop-Only — Cannot Certify Mobile Targets)
Source: PR #40 description (`3b87fdc` vs `953da22`), Linux x86-64, JDK 21, Kotlin/JVM, Compose Desktop graphics, AWT bitmap adapter, no-op trace backend, fixture `docs/qa/references/P4-06-effects/bounce-100-1000ms.png` (288 × 512 → 162 × 288 tiles), 4 warmups + 11 alternating runs:

| Metric | Baseline (`953da22`) median / worst | Candidate (`3b87fdc`) median / worst | Scope & Limitation |
|---|---:|---:|---|
| Three Motion tiles ready | `38.0 / 149.1 ms` | `38.1 / 80.1 ms` | Desktop CPU only; excludes source decode, Compose layout, display & player contention |
| Three Retro tiles ready after switch | `795.5 / 1612.4 ms` | `56.7 / 115.3 ms` | Isolates queue waste from eager 50-effect loop |
| Whole-process JVM CPU time (4 Retro tiles) | `790 / 1480 ms` | `90 / 450 ms` | Separate 11-sample run; includes GC & JIT |
| Total bitmap conversions (through 4th Retro) | `50 / 50` | `7–8 / 8` | 7 in 3 runs, 8 in 8 runs; 0 on cached revisit |
| Visual pixel parity (all 50 effects × 2 fixtures) | — | `100 / 100` identical | ARGB pixel-hash exact match |

**Code audit note on PR #40:** Even with PR #40's lazy scheduling, `EffectTiles.render(def)` still re-creates `ImageBitmap(width, height)` + `CanvasDrawScope().drawImage` + `readPixels` on every tile instead of caching the scaled 288 px `IntArray` once per frame (`EXP-08`).

### B. Physical Android PRD Quality Baseline (`P6-02b`)

| PRD Target | Approved Budget | Historical Emulator Observation (Not Proof) | Physical Android Baseline | Physical Candidate | Status |
|---|---|---|---|---|---|
| Cold start to Home | `< 1.5 s` | Not measured (no baseline profile generated) | *Pending `P6-02b`* | — | **Unverified** |
| Editor opening | `< 1.0 s` | Not measured | *Pending `P6-02b`* | — | **Unverified** |
| Edit response | `< 100 ms` | ~235 ms layered project on Pixel 9 emulator Media3 1.12 beta (310 ms on 1.11.1) | *Pending `P6-02b`* | — | **Unverified (emulator misses budget)** |
| Scrub response | `< 100 ms` | Not measured | *Pending `P6-02b`* | — | **Unverified** |
| Timeline scrolling | `60 FPS`, `< 5%` jank | Not measured | *Pending `P6-02b`* | — | **Unverified** |
| 1080p 6-track preview | `>= 30 FPS` | 29–30 fps on Pixel 9 emulator (Media3 1.12 beta; 0.4 s hold at trimmed overlay start, `BUG-020`) | *Pending `P6-02b`* | — | **Unverified** |
| 60 s 1080p30 export | `<= 60 s` | Not measured | *Pending `P6-02b`* | — | **Unverified** |
| A/V synchronization | Within 1 frame | Preview log flagged 0.6–2.7 s onset warning on emulator (`report.md:90`) | *Pending `P6-10`* | — | **Unverified by ear** |
| Memory leaks & 5-round PSS | None / no climb | 80-edit emulator run showed no growth (`report.md:124`) | *Pending `P6-02b`* | — | **Unverified** |
| Download size per device | `< 50 MB` | Release AAB ~42.8 MB all-ABI | *Pending `bundletool`* | — | **Unverified per-ABI** |

---

## 3. UX Journey Validation Matrix

| Journey | Code Wiring & Taps Verified (`main` `065decf1`) | Historical QA Evidence | Open Defects Blocking / Affecting Journey | Unverified Cases |
|---|---|---|---|---|
| **1. First meme creation** | 7 taps photo (`LooksRow`), 7–8 taps video; 1-tap first-launch Region sheet | Emulator: `T-018`, `T-019`, `T-026`, `T-068`, `T-229`, `T-342` passed (`report.md`) | `G3` (+1 tap online sound), `G5` (template open fail copy), `ExportScreen.kt:314` 0 dp live region, `BUG-010` Hindi spelling | Real clean install (`T-002`), timed `< 60 s` / `< 30 s` creator runs (`P6-11`), TikTok/Instagram share intents (`T-241`), watermark vs TikTok top bar (`T-237`) |
| **2. Sound-driven meme** | 2 taps when tab has rows; hit alignment (`L-24`), offline 10-sound fallback | Emulator: `T-167` passed partially; `T-335` offline passed | `G2` (0 ID sounds), `G3` (empty online Trending), `F-09` (`+` ambiguity), `F-13` (`CC0` text), `SoundPreviewController` unbounded waveform map | Audible hit sync by ear (`P6-10`), 100-sound catalog (`P3-12b1`), cached preview `< 300 ms` on phone (`P3-03`) |
| **3. Everyday photo editing** | **P6-19** verified in `ImageEdits.kt:53-85` (7 taps + swipe for 4:5 crop) | Emulator: `T-068` save passed; `T-042` crop/turn/mirror **never run** | `AndroidImageToolRenderer.kt:38` main-thread LUT parse, `PhotoSceneRenderer.kt:157` 4096 px over-decode, `FilterThumbnails.kt:109` eager loop | Saved JPG/PNG inspection after P6-19 crop (`T-042`), `UX-06` discoverability of Crop & Edit photo (`F-05`, `F-08`, `F-11`) |
| **4. Everyday video editing** | 9 taps (+3 for wide 16:9); 9:16 default; 3 s text default | Emulator: `T-081` split/trim/delete/reorder passed; `T-106` text partial | `UX-10` (`"Canvas"` wording mismatch), `BUG-008` (60.02 s Reverse refusal), `BUG-009` (`Blur through`), `BUG-011` (speech cancel) | `UX-06` trim/title discoverability (`F-06`, `F-07`, `F-17`), real-phone export timing |
| **5. Returning creator** | **P6-21** verified (`App.kt:897`, 8 drafts on Home); 4 taps + edit | Emulator: `T-084` autosave kill-recovery passed; `T-001` update kept drafts | **`BUG-006`** (repeat unreadable-draft tap silent) & **`BUG-007`** (new draft from Drafts hidden above top) — **fixed on branch `exp/product-experience-optimization`, pending phone retest** | Real-phone `P6-21` latency & 0/1/9-draft states; voluntary multi-day return (`P5-08`, `UX-06`) |
| **6. Editor interaction** | Virtualized timeline (`Timeline.kt`, `TileWindow.kt`, 16 MB LRU); **P6-20** hides overlays/transitions in store builds | Emulator: `BUG-004`/`BUG-012`/`BUG-018` fixed on Media3 1.12 beta; `BUG-005`/`016`/`019`/`020` open | `EffectTiles` (PR #40 merged into `main` `3599b5ce`, physical validation open), `Media3PreviewSession` uncoalesced seeks & composited rebuilds, `CutOutMasks` GL-thread disk I/O (`TimelineSemantics` & `IosPreviewSession` fixes on PR #43) | All `P6-02b` phone metrics, Android 10–12 Media3 1.12 beta, HDR clips, iOS real-iPhone Instruments (`P7-02b..06b`), TalkBack & 200% text (`UX-05`) |

---

## 4. Device, Environment & Build Information

| Environment | Hardware / OS | Revision / Build | Evidence Recorded | Limits |
|---|---|---|---|---|
| **Historical Emulator QA (30–31 Dec)** | Pixel 9 emulator, Android 15 (API 35), 1080×2424 | `main` (`b89d5aea` → `d027dbd8` + PR #33), debug & benchmark | 35 of 438 checks (`docs/qa/full-app-2026-12-30/report.md`), Media3 1.12 beta 5-case freeze pass | Emulator only; 403 checks not run; cannot certify speed/thermals |
| **Historical iOS Simulator (31 Dec)** | iOS 26.5 simulator | `main` + PR #33 | Launch (`BUG-014`), editor open (`BUG-017`), 2-clip 1080p export (38 s), hub tabs | Simulator only; no real iPhone or Instruments pass |
| **Desktop Profiling Harness (PR #40)** | Linux x86-64, JDK 21, Compose Desktop | `953da22` vs `3b87fdc` | `EffectTiles` Motion→Retro switch & 100/100 pixel parity | Desktop JVM/AWT only; no Android decoder/Compose/display contention |
| **Firebase Test Lab (Run `53204008750`)** | Physical Pixel 8 (`shiba`), Android 14 (API 34) | `base` (`953da22`) `benchmarkRelease` | Both APK pairs built; baseline instrumentation failed in 59 s (`exit 10`); PR #40 not reached | Failure details in private GCS bucket; not yet inspected |
| **Initial Devbox (1 Jan 2027)** | Remote Linux x86-64 (`Ubuntu 24.04`), JDK 21, `ANDROID_HOME=/opt/android-sdk` (API 34–36, no emulator) | `main` (`065decf1`) → branch `exp/product-experience-optimization` | Static/code audit, `validate-agent-skills.py` (PASS), `ci/test_select_checks.py` (PASS), `build_site.py --check-publish` (34 placeholders), secret scans | Local `./gradlew` blocked by Maven Central HTTP 429 & missing `compileSdk 37` on devbox; mobile compile & P6-15 host checks verified in GitHub Actions CI |
| **GitHub Actions CI (2 Jan 2027, PR #43 `1ba0fb53`)** | GitHub-hosted Ubuntu & macOS runners | PR #43 (`1ba0fb53`) on `main` (`3599b5ce`) | `Android build and lint`, `iOS framework compile`, `Database checks`, `Secret scan`, and `Effects benchmark` base & pr40 builds all **PASSED** | CI build/lint/host checks only; physical Android/iOS runtime verification remains open |
| **Mac Local Verification (2 Jan 2027)** | macOS arm64, OpenJDK 17.0.19, Swift/Core Image | PR #43 follow-up over `1ba0fb53` on `main` (`3599b5ce`) | `checkTranslations`, `:androidApp:assembleDebug`, `:androidApp:lintDebug`, `:core:data:verifySqlDelightMigration`, `:core:data:testAndroidHostTest`, `:composeApp:linkDebugFrameworkIosSimulatorArm64`, `swift ci/check-kernels.swift engine/video/kernels`, `bash -n ci/ftl/run.sh` + JUnit 1 MiB/redaction/ParseError checks, `validate-agent-skills.py`, `test_select_checks.py`, tracked + range secret scans all **PASSED** | Local compile/lint/host/kernel/script checks only; physical Android/iOS runtime & TalkBack/VoiceOver checks remain open |

---

## 5. Regression Evidence & Current Checks

### Automated & Static Checks Verified on This Initiative
- **GitHub Actions CI on PR #43 (`1ba0fb53` over `main` `3599b5ce`, 2 Jan 2027):** `Android build and lint`, `iOS framework compile`, `Database checks`, `Secret scan`, and `Effects benchmark` (`base` & `pr40` builds) all **PASSED**.
- **Mac local verification (2 Jan 2027, post-review fixes):** `./gradlew checkTranslations :androidApp:assembleDebug :androidApp:lintDebug :core:data:verifySqlDelightMigration :core:data:testAndroidHostTest --console=plain` (**PASS**), `./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64 --console=plain` (**PASS**), `swift ci/check-kernels.swift engine/video/kernels` (**PASS**), `bash -n ci/ftl/run.sh` + 5 JUnit redaction / >1 MiB cap / ParseError checks (**PASS**), `sh scripts/check-secrets.sh` & `--range origin/main` (**PASS**), `git diff --check` (**PASS**).
- `python3 scripts/validate-agent-skills.py`: **PASS** (`Validated 22 workflows, 38 Claude commands and 7 roles.`)
- `python3 -B ci/test_select_checks.py`: **PASS** (`Ran 3 tests in 0.001s — OK`)
- `python3 scripts/site/build_site.py --out /tmp/memix-site-check --check-publish`: **FAIL (expected — confirms G4)** — 34 unresolved placeholders (`app-ads.txt` dummy publisher ID + policy/support placeholders).
- Existing CI protections preserved untouched: `P6-15` (`OldDraftsTest` 43 schema versions + randomized undo validity), SQLDelight migration verification, `checkTranslations` (2,531 string keys × 5 languages), database checks (`P6-13`, `P6-18`), iOS framework compile, and secret scans.
- **Note on prior QA cycle:** Per repository policy (`AGENTS.md`), owner-reported emulator and physical-device QA for the prior validation cycle is preserved without asking for full repeats. For the fixes implemented on `exp/product-experience-optimization`, the smallest affected manual regression is listed below.

### Scoped Manual Regression for Branch `exp/product-experience-optimization`
1. **`BUG-006` repeat check:** Trigger two consecutive unreadable-draft opens in the same app session → confirm `"This draft can't be opened. Update Memix, or delete it."` appears on **both** the 1st and 2nd failure, and does not replay after closing/reopening the app.
2. **`D2` / `EXP-07` template vs chat-story open-failure check:** Trigger two consecutive failed template opens → confirm `"Couldn't open this template. Try again."` (localized in `en/id/es/pt/hi`) appears both times with no `"delete it"` wording, and does not stack with an active Drafts Undo toast. Confirm a failed chat-story creation/open does **not** display template wording (stays on the existing `DraftsToast.CantOpen` fallback via `isTemplate = false`, matching `main`; confirm with the owner if a separate 5-language chat-story toast is desired later).
3. **`BUG-007` return-scroll & scroll-preservation check:** Start on Drafts tab (scrolled to top with ≥3 existing drafts) → tap Create (`+`) → create a photo or video meme → edit and return to Drafts → confirm the newly created draft is immediately visible at index 0; also open an existing photo draft → use `"Make it a video meme"` → return to Drafts and confirm the new video draft scrolls into view; scroll down, switch to Home and back without creating a draft → confirm scroll position is preserved.
4. **`D1` / `EXP-06` empty-Trending fallback check:**
   - Online with 0 monthly trending ranks: open Sounds tab and editor Sound Picker → confirm honestly labeled `Global` opens with playable rows (2-tap Add works); explicitly tap `Trending` → confirm honest empty state shows and is remembered on picker reopen.
   - Offline with cached empty Trending → reconnect online: confirm Sounds reloads and switches to honestly labeled `Global` (unless the user explicitly selected a tab, category, or search query).
   - Online with populated trending ranks: confirm `Trending` stays selected.
   - Airplane mode fresh install: confirm 10 bundled starters still appear.
   - Home screen: confirm `"Trending sounds"` never relabels Global rows as Trending.
5. **`D4` / `EXP-10` & `EXP-11` checks:** Verify photo filter selection (Android + iOS) produces identical visuals without main-thread LUT hitching; verify TalkBack focus, bounds, and `"Trim to playhead"` on dense timelines; verify iOS scrub, trim drag, paused slider redraw, and `Play` from end/mid-clip (`P7-03b`).
6. **`D5` / `EXP-14` (`UX-10`, a11y, `BUG-010`) checks:** With TalkBack on, export a video and confirm 25%/50%/75% milestones are announced; with a hardware keyboard/D-pad, Tab across `EffectsSheet` tiles and `ExportScreen` result preview and confirm visible white focus rings; trigger video cut-out main-clip hint and confirm it cites the visible top ratio pill (e.g. `"9:16"`) rather than `"Canvas"`.

---

## 6. Unverified Cases & Remaining Risks

1. **Physical Android baseline (`P6-02b`) & FTL run `53204008750` root cause:** No real-phone numbers exist for cold start, editor open, 60 fps timeline, `< 100 ms` scrub/edit, 60 s export, or memory/thermals; PR #40 (merged into `main` `3599b5ce` on 2 Jan 2027) remains unvalidated on physical Android hardware.
2. **Owner live-server release flip (`P6-13`):** `community_sharing` and `meme_hub` remain `true` on live Supabase until owner runs the SQL disable command and deletes `upload-starters`.
3. **Indonesian content & creator validation (`P3-12b1`, `P4-15b1`, `P6-11`, `UX-06`, `P6-10`):** 0 ID-tagged sounds live, 0 monthly ranks, no timed creator study, no 2-listener sound-onset ear check.
4. **Publishing & legal gates (`P6-04b`, `P6-05b`, `P6-12`):** 34 unresolved site placeholders, unsubmitted Play forms, and pending Indonesian legal answers.
5. **Android 10–12 & HDR clips with Media3 `1.12.0-beta01` (`BUG-012`, `BUG-019`):** Beta uses a different presentation path on Android 10–12 and produces brighter midtones on composited previews on API 35; move to Media3 `1.12.0` stable once released and verify on Android 10–12 before lifting `P6-20`.
6. **Accessibility & localization in real use (`UX-05`, `P5-06b`):** TalkBack, 200% font scale, keyboard navigation, and paid native-reviewer checks have not been run on devices yet.
7. **iOS real-device parity (`P7-02b..P7-10b`):** No physical iPhone build, Instruments profile, or side-by-side Android/iOS reference comparison has run yet.
