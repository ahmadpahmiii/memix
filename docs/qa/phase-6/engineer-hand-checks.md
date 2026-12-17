# Phase 6 · hand checks for the owner (engineering)

Nothing here has run on a device yet: P6-02a was built in a cloud checkout with no emulator. These are the steps for **P6-02b** (the owner's Mac and phone). Design notes and the tooling: `docs/TECHNICAL_DESIGN.md` -> Performance tooling.

## P6-02b · profile the app on your phone

### 0. Set up once

1. Phone: Developer options on, USB debugging on, **language English** (the journeys match English labels), screen kept awake, brightness fixed, battery saver off, charger plugged in, cool phone (let it rest 5 minutes after any export).
2. Mac: `adb devices` shows exactly one device (unplug or stop the emulator otherwise).
3. Debug media for the editor journeys (the `timeline-check` scene needs the P1-03 test clips). The benchmark build is not debuggable, so `run-as` only works on a debug install:
   ```bash
   ./gradlew :androidApp:installDebug
   adb push clip-a.mp4 clip-b.mp4 photo.png sound.m4a clip-1080p.mp4 /data/local/tmp/
   adb shell run-as app.memix sh -c 'mkdir -p files/debug-media && cp /data/local/tmp/clip-a.mp4 /data/local/tmp/clip-b.mp4 /data/local/tmp/photo.png /data/local/tmp/sound.m4a /data/local/tmp/clip-1080p.mp4 files/debug-media/'
   ```
   The generator and benchmarks install a release-signed-with-debug-key build over it, which keeps this data. If a journey logs "Skipped: editor scene timeline-check", the media is missing: `adb logcat -s MemixJourneys MemixEditorCheck`.
4. Open the app once by hand and finish the first-run Region sheet and the consent form (answer them), so the journeys land on Home.

### 1. Generate the profile and commit it

```bash
./gradlew :androidApp:generateBaselineProfile
```

It builds the `nonMinifiedRelease` variant and runs `BaselineProfileGenerator` on the phone: `generateStartup` (start to Home only, the startup profile R8 uses for dex layout) and `generate` (cold start to Home, Templates tab, Create sheet, editor timeline scroll, sound picker, Export sheet) and writes `androidApp/src/main/generated/baselineProfiles/baseline-prof.txt` and `startup-prof.txt`.

- Check the file is not tiny: `wc -l androidApp/src/main/generated/baselineProfiles/baseline-prof.txt` should be several thousand lines. A few hundred means a journey was skipped; read `adb logcat -d -s MemixJourneys`.
- Commit both generated files. They contain class and method names only, no secrets.
- Confirm the release bundle carries it: `./gradlew :androidApp:bundleRelease -Pmemix.mappingUpload=none -Pmemix.catalogConfig=none -Pmemix.adsConfig=none`, then `unzip -l androidApp/build/outputs/bundle/release/androidApp-release.aab | grep baseline.prof` shows `BUNDLE-METADATA/com.android.tools.build.profiles/baseline.prof` (the bundle form of `assets/dexopt/baseline.prof`).

### 2. Cold start, before and after

Before = `CompilationMode.None` (nothing compiled ahead of time), after = `Partial` with the profile. Both come from one run on one install, so the numbers are comparable (the hand-written starter profile ships in every build, so two installs would not show the difference):

```bash
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.memix.baselineprofile.StartupBenchmark
```

Read `timeToInitialDisplayMs` (min, median, max) for `coldStartNone` and `coldStartWithProfile` in the console and in `baselineprofile/build/outputs/connected_android_test_additional_output/`. The "with profile" runs use whichever profile the installed build carries, so run this after step 1 is committed and the benchmark build was rebuilt. Target: cold start to Home **under 1.5 s**. As a cross-check by hand, which counts slightly differently:
```bash
for i in 1 2 3 4 5; do adb shell am force-stop app.memix; adb shell am start -W -n app.memix/.android.MainActivity | grep TotalTime; done
```
Use the `benchmarkRelease` install the benchmark run leaves on the phone and note the median.

### 3. Perfetto traces (30 fps preview, 60 fps timeline, 100 ms edits)

Use the `benchmark` build (`./gradlew :androidApp:installBenchmark`, minified like release, profileable). Record with the Perfetto UI's "Record new trace" (ui.perfetto.dev, WebUSB) or `adb shell perfetto -o /data/misc/perfetto-traces/memix.pftrace -t 20s sched freq view gfx input binder_driver am wm -a app.memix` then `adb pull`. Add the atrace category **app** so Memix's own sections show.

Memix's trace sections (search the slice names):

| Section | Meaning | Target |
| --- | --- | --- |
| `Memix.previewOpen` | Editor preview created to its first picture (async track) | with the editor under 1 s |
| `Memix.timelineFirstFrame` | Timeline first composed to its first drawn frame | part of the same 1 s |
| `Memix.editShown` | An edit sent to the preview to its first new picture | **under 100 ms** |
| `Memix.export` | The whole export, whatever happens | see step 5 |

Scenes: `adb shell am start -n app.memix/.android.MainActivity --es memix.openEditor <scene>`.

- **Open an editor (under 1 s):** scene `timeline-check`; from the tap or `am start` to `Memix.previewOpen` ending. Or `adb logcat -s MemixPreview` ("Preview opened in N ms"). Five opens, note the median.
- **Preview 30 fps minimum, 60 where possible:** scene `preview-check` (6 tracks) or `overlay-perf`; play 20 s. In the trace, the app's `RenderThread` and the SurfaceView layer: frames per second and missed deadlines. Plus `adb shell dumpsys SurfaceFlinger --latency "<SurfaceView layer name>"`.
- **Timeline 60 fps:** scene `timeline-check`; swipe the timeline for 10 s (`adb shell input swipe 900 1700 200 1700 300`, repeated, or by hand). `adb shell dumpsys gfxinfo app.memix reset`, swipe, `adb shell dumpsys gfxinfo app.memix framestats`: "Janky frames" under 5%. Or the macro run: `-Pandroid.testInstrumentationRunnerArguments.class=app.memix.baselineprofile.TimelineScrollBenchmark` prints `frameDurationCpuMs` and `frameOverrunMs` percentiles (P50, P90, P95, P99).
- **Edits and scrub (100 ms):** tap Split, Delete or a canvas change in `timeline-check`; `Memix.editShown` or the logcat line "Edit shown in N ms". Drag the playhead and read the trace around each seek to the frame drawn. Ten edits, note the median and worst.

If a number misses, put the trace file name next to it and open a ticket; do not tune blind.

### 4. Memory: LeakCanary passes

Debug build only (`./gradlew :androidApp:installDebug`; LeakCanary shows a notification when it finds a leak). For each, do the journey, leave the screen, wait 10 seconds, press Home and back, and check the notification list for a leak:
1. Open the video editor (`timeline-check`), play, scrub, add a sound, open and close the sound picker, Back to Home. Repeat 5 times.
2. Open the photo editor (`adb shell am start ... --es memix.openEditor photo-layers-10`), edit text and a sticker, Back.
3. Start an export from the editor, cancel it, Back. Then let one export finish and leave the result screen.
4. Templates tab, open a template preview, Back (player released).
5. Sounds tab: preview three sounds, open details, leave the tab.
Also, in the benchmark build: `adb shell dumpsys meminfo app.memix` after step 1 repeated 5 times; "TOTAL PSS" and "Native Heap" should not climb each round. Note the values.

### 5. Export time per resolution

Target: a 60 s 1080p30 export in **60 s or less** (about real time). With the benchmark build:
```bash
adb shell am start -n app.memix/.android.MainActivity --es memix.openEditor export-check
```
Then Export in the sheet at 720p, 1080p and 2K (4K only if the phone offers it) and 30 fps. Time from the tap on "Export video" to the result screen: the trace section `Memix.export` (or the Exported screen after the notification). For a 60 s test, use `adb shell am start ... --es memix.openEditor export-check` then add clips until the project is 60 s, or use a draft of your own. Run each resolution twice with the phone cool; the second run is the one to record. Note: a cut-out clip or reverse copies add time (the sheet says so).

### 6. Where to record the numbers

Fill this table in this file (commit it), one line per measurement, with the phone model, Android version, build type (`benchmark`, `benchmarkRelease` or `debug` for LeakCanary only) and date.

| Target | Value | Before profile | After profile | Phone, OS, build | Date | Trace or log file |
| --- | --- | --- | --- | --- | --- | --- |
| Cold start to Home (under 1.5 s) | | | | | | |
| Warm start | | | | | | |
| Open an editor (under 1 s) | | | | | | |
| Preview 1080p, 6 tracks (30 fps min) | | | | | | |
| Timeline scroll (60 fps, janky under 5%) | | | | | | |
| Scrub / edit response (under 100 ms) | | | | | | |
| Export 60 s 1080p30 (60 s or less) | | | | | | |
| Export 720p / 2K | | | | | | |
| LeakCanary: video editor, photo editor, export, templates, sounds | | | | | | |
| Memory after 5 editor rounds (PSS, native heap) | | | | | | |
| Download size per device (under 50 MB): `bundletool get-size total --apks=<apks> --dimensions=SDK,ABI,SCREEN_DENSITY,LANGUAGE`, or Play Console → App size (release bundle is 42.8 MB with every ABI) | | n/a | n/a | | | |
| Crash-free users (99.5% or more): Crashlytics dashboard during P5-08 and at each P6-06 rollout step | | n/a | n/a | | | |

Large trace files go in the owner's own storage, not the repo; record the file name only.

## P6-08 · new launcher icon

Sound pill and playhead (design/icon/README.md). Install the `benchmark` or debug build on a phone; one themed-icons check needs Android 13+.

1. **Launcher at 48 dp.** Home screen and app drawer: a blue pill with a waveform, a white playhead through a dark slot, on a near-black tile. No old "M". Try the launcher's circle and squircle masks if it offers them; nothing is cut off.
2. **App switcher** (recents card) and **Settings > Apps > Memix**: same icon, sharp.
3. **Share sheet:** share a file to Memix's own entries if any appear, and the "Share" chooser's app row shows the icon.
4. **Themed icons (Android 13+):** Settings > Wallpaper and style > Themed icons on. The icon turns one tint: pill, waveform holes and playhead still read; the playhead stays separate from the pill (if too thin, widen the slot, see the README).
5. **Notification icon:** start an export and pull the shade. The status-bar icon is the white clip silhouette (`ic_notification_export`, its own vector, unchanged by this ticket).
6. **Splash:** cold start. The app sets no splash icon (no `windowSplashScreenAnimatedIcon`), so Android 12+ draws the launcher icon on the system splash: check it shows the new icon on the dark background with no flash of the old one.
7. Reference renders of the vectors: `docs/ux/reviews/P6-08/`.

## P6-09 · intake content rule (owner)

No device needed; run from the repo root on any machine with Python 3.

1. **A refused term is caught.** `python3 scripts/media/intake_catalog.py --extra-list scripts/media/content_rules/test-extra.txt check content/intake/fixtures-broken --dry-run | grep -A1 refused-term`. Expect `REFUSED ... Zorkblat pack` and a line `content rule: title.en has the refused term 'z*******' (extra list)`. Without `--extra-list` that item passes (the test word is not on any real list).
2. **Good fixtures still pass.** `python3 scripts/media/intake_catalog.py check content/intake/fixtures --dry-run | head -6`: five `ok` lines.
3. **Approve needs your look.** On a real batch, `approve <dir> --all` must stop with the checklist sentence; `approve <dir> --all --content-ok` approves. `review.md` ends with one checklist line per item (`[ ]`, `[x]` after approval): listen to every sound and look at every poster, preview and sticker for sexual content, slurs and strong profanity (mild crude humor is fine) before you use `--content-ok`.
4. **A false positive.** When `check` refuses a harmless word, run `approve <dir> --allow <id8>:<lang>:<masked term> --reason "why"` (the refusal prints the exact text to use). Expect `allowed ...`; `check` then passes the item and `approvals.json` (or the sound row's `contentAllow`) holds the reason.
5. **Skim the lists** in `scripts/media/content_rules/` (en, id, es, pt, hi). They are a conservative hand-written starter; add or remove terms as you see fit (mild words such as "shit", "ass", "fart" are deliberately not listed). Decide whether to extend them from a published list before the P3-12b and P4-15b loads.

## Known limits of the P6-02a setup

- Cloud build: the module, the journeys and the benchmarks compile and assemble; none of them has run, so the selectors (English labels "Home", "Templates", "Create", "Video meme", "Timeline", "Add a meme sound", "Meme sounds", "Export", "Export video") are unproven on a device. A wrong label only shortens the profile (the journey logs and skips).
- The journeys cannot enter the system media picker, so "Create, then a video project" opens the Create sheet and the editor opens on the `timeline-check` hand-check scene instead.
- `Memix.previewOpen`, `Memix.editShown` and `Memix.export` are async trace sections; whether a macrobenchmark's `TraceSectionMetric` counts async slices is unproven. If `EditorOpenBenchmark` prints no section numbers, read the sections in Perfetto instead.
