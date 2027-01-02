# Memix Product Experience & Performance Optimization

**Date:** 2 January 2027 · **Base revision:** `main` at `3599b5ce` (includes PR #40 `perf/p6-02b-editor-traces`, merged 2 January 2027; initial audit baseline was `065decf1`)
**Positioning:** *"Meme-first, everyday-ready."* · **Core experience:** *"Low effort, high satisfaction."*
**Scope:** Android and Indonesia first, iOS from shared code, 16+ audience, five languages (`en`, `id`, `es`, `pt`, `hi`).

This document consolidates the existing [UX audit](../ux/UX_AUDIT.md), [product alignment audit](https://github.com/ahmadpahmiii/memix/blob/docs/product-alignment-audit/docs/product/PRODUCT_ALIGNMENT_AUDIT.md) (branch `docs/product-alignment-audit`), [competitor benchmark](../ux/COMPETITOR_BENCHMARK.md), [smooth editing plan](../pm/proposals/2027-01-01-smooth-editing.md), [launch plan](../pm/proposals/2026-12-30-strategy-and-launch-plan.md), PR #39/#40/#41, and code-level revalidation against `main` (`065decf1`). Owning documents (`docs/PRD.md`, `docs/TICKETS.md`, `docs/TECHNICAL_DESIGN.md`, `docs/pm/decision-log.md`, `docs/runbooks/first-release.md`, `docs/runbooks/tool-visibility.md`) remain authoritative; this initiative links to them rather than duplicating them.

- **Unified prioritized backlog:** [EXPERIENCE_BACKLOG.md](EXPERIENCE_BACKLOG.md)
- **Measurements, FTL failure investigation & validation log:** [EXPERIENCE_VALIDATION.md](../qa/EXPERIENCE_VALIDATION.md)

---

## 1. Integrated Assessment

### Overall state: strong editor core, blocked on release hygiene, sound onboarding, and physical-device proof

The prior product alignment audit scored Memix **13/20 (65%, partially aligned)** on `953da223` and recommended holding external beta distribution. Revalidation against `main` (`065decf1`) confirms that score and disposition remain accurate:

- **What already works well and must be preserved:**
  - Account-free local editing across separate Video and Photo editors (`App.kt`, `HomeScreen.kt`), offline-safe copied project media (`MediaImportFlow`), 100-step named undo (`ProjectHistory.kt`), 500 ms debounced autosave (`ProjectAutoSaver.kt`), and 43-version migration checks (`P6-15`).
  - Fast photo meme path (`LooksRow.kt` "Start with a look", 7 taps from Home to saved JPG/PNG) and 37 offline bundled templates (`29` photo + `8` video).
  - Dedicated meme-sound lane with peak-onset hit alignment (`SoundEdits.kt`, `L-24`), optional `+ Zoom` shortcut (`P4-14`), and local audio/video extraction (`P3-07`).
  - Two highest-visibility UX audit repairs already shipped on `main`: **P6-19** (single untouched photo crop resizes canvas in the same undo step, `ImageEdits.kt:53-85`) and **P6-21** (recent drafts row on Home even with the hub off, `App.kt:897`, `HomeDraftsSection.kt:54-55`), plus **P6-20** (layers and transitions hidden in store builds by default via `SwitchableTool.kt:40-41`).
  - Creator-friendly monetization rules: free editing (including background removal), no banners, no editor or export-time ads, never an interstitial on the first export, at most 1 per 3 finished exports (`InterstitialRules.kt`), and rewarded ad removes the watermark for one export (`WatermarkReward.kt`).
  - Clean visual system (`MemixTheme.kt`, `MemixTokens.kt`), complete 5-language key parity across 2,531 translatable string keys (verified by `checkTranslations` in CI), and virtualized timeline canvas drawing (`Timeline.kt`, `TileWindow.kt`, `TimelineThumbnails.kt` with 16 MB LRU).

- **Why external closed beta must wait until P0 blockers clear:**
  1. **Live server flags are still open for owner testing (G1 / P6-13):** Both `community_sharing` and `meme_hub` remain `true` on the live Supabase project (`decision-log.md`, 31 Dec 2026), which exposes unmoderated community/hub paths and replaces the Drafts tab with Memes (`App.kt:1555-1569`).
  2. **Zero Indonesian regional sounds and empty initial Trending tab (G2 / G3 / P3-12b1):** Live Supabase has 10 active global sounds (with localized ID titles), **0 `ID`-tagged sounds**, **0 collections**, and **0 current-month `trending` ranks**. Online users opening either the Sounds tab or the video editor Sound Picker land on an empty `Trending` tab (`SoundsViewModel.kt:205,688-697`), breaking the 2-tap sound placement promise until they manually switch to Global.
  3. **Publishing & legal blockers unresolved (G4 / P6-04b / P6-05b / P6-12):** `scripts/site/build_site.py --check-publish` fails with **34 unresolved placeholders** (including placeholder AdMob publisher ID `pub-0000000000000000`), and `site/privacy.html` / `site/support.html` still describe deferred community and sign-in features. Indonesia legal questions (`P6-12`) have no counsel answers on file yet.
  4. **Confirmed recovery & navigation defects (BUG-006 / BUG-007 / G5 / G6):** `App.kt:367` resets `editorCouldntOpenCount` to `0L` while `DraftsViewModel.kt:387-391` deduplicates against `lastEditorFailure = 1L`, silently dropping every 2nd+ failed open; failed template/chat opens route into the Drafts toast advising users to *"Update Memix, or delete it"*; and a new meme started from the Drafts tab sits above the viewport on return (`DraftsViewModel.kt:131`, `DraftsScreen.kt:132-133`).
  5. **Zero physical-device performance baseline (P6-02b / Run `53204008750`):** Desktop profiling in PR #40 proves tile queue waste exists (795.5 ms → 56.7 ms on tab switch), but the physical Android comparison (`shiba`, API 34, GitHub Actions run `53204008750`) failed during the baseline instrumentation run (`1 test cases failed`, exit code 10, 59 s) before PR #40 executed. No mobile performance gain can be claimed until physical traces are collected.

---

## 2. Revalidation of Consolidated Product & UX Findings

Every item below was re-checked against `main` (`065decf1`) and separated by disposition:

| # | Finding | Classification | Revalidated State on `main` (`065decf1`) | Owning Ticket / Action |
|---|---|---|---|---|
| 1 | Empty initial sound picker when Trending has no rankings | **Confirmed defect** | `SoundsViewModel.kt:205,688-697` opens on `TRENDING`; online empty response yields `SoundsContent.Empty` + "Browse global" (3+ taps). Offline falls back to 10 starters. | `G3` / Proposed **S1** (needs owner approval) |
| 2 | Insufficient licensed Indonesian sound content | **Operational blocker** | 10 global sounds live, 0 `ID`-tagged, 0 collections, 0 ranks. Launch target: 100 sounds (≥40 Indonesian, ≥20 own recordings). | `P3-12b1` (owner + intake) |
| 3 | Sound discovery & placement friction (`+` ambiguity, CC0 badge, audible onset) | **Mixed: defect + hypothesis + unverified QA** | Placement from populated tab is 2 taps (`EditorSoundTools.kt:69-75`, `SoundEdits.kt:24-62`). Identical `+` icon for Add vs Use (`SoundsScreen.kt:384-385`, F-09) and `"CC0"` meta text (`SoundsBlocks.kt:187`, F-13) remain. Emulator log flagged 0.6–2.7 s onset warning — unverified by ear. | `P6-10` (ear check), `UX-11`, `UX-13` (post-UX-06) |
| 4 | Template and draft recovery failures | **Confirmed defect** | `App.kt:355,367,670-674` + `DraftsViewModel.kt:80,387-391` silently drop 2nd+ failed opens (`BUG-006`). Failed template/chat opens (`App.kt:790,905,915`) trigger draft-deletion copy (`G5`). | `BUG-006` (approved fix in this branch); **S2** template copy (needs owner approval) |
| 5 | Navigation friction when returning to drafts | **Partly fixed + confirmed defect** | **P6-21** fixed Home visibility (`App.kt:897`). **`BUG-007`** remains: creating a new meme from Drafts leaves it above the viewport on return (`DraftsViewModel.kt:131`, `DraftsScreen.kt:132`). | `P6-21` (built), `BUG-007` (approved fix in this branch) |
| 6 | Discoverability of Crop, Color, and Trim | **Partly fixed + hypothesis** | **P6-19** fixed single-photo crop white bars (`ImageEdits.kt:53-85`). Photo `Crop` (6th) and `Edit photo` (7th) stay off the 360 dp 5-tool viewport (`PhotoEditorScreen.kt:509-512`); Video `Edit` has no visible `"Trim"` word (`EditorToolBar.kt:418`); errors cite `"Canvas"` while top control shows ratio only (`strings.xml:134,136,569`). | `P6-19` (built); `UX-07..UX-10` wait for `UX-06` / `P6-11` |
| 7 | First-time user cognitive load | **Intentional + hypothesis** | First launch is 1 screen (Region sheet, prefilled). Store build hides 27 unverified tools (`P6-14`/`P6-20`). Selected video clip bar still holds ~18 tools (`F-17`); impact untested with real creators. | `P6-14`/`P6-20` (built), `UX-06` / `UX-17` |
| 8 | Meme creation speed | **Met in wiring; unverified timed** | Photo meme = 7 taps (via `LooksRow`); Video meme + sound = 7 taps once initial sound list is populated. No timed creator sessions yet. | `P6-11` (timed study) |
| 9 | Export and sharing friction | **Intentional + hypothesis** | Direct share row (`P5-05`), "Best for posting" default (`L-18`), free-space check, background notification all built. `"Make a thumbnail"` sits above `ShareRow` (`ExportScreen.kt:351`, `UX-12`); 1080 px photo default (`PhotoExportCatalog.kt:24`, `UX-16`); watermark friction (`F-15`) unvalidated. | `P6-11`, `UX-12`, `UX-16` |
| 10 | Unvalidated repeat usage & retention assumptions | **Unvalidated hypothesis** | No beta cohort exists. Weekly repeat (`≥2` exports/week, 25% guess), D1 35%, D7 15%, 1.5 exports/DAU, and 5,000 DAU by month 3 are goals, not observed outcomes. | `P5-08`, `P6-11`, `P6-16` |
| 11 | Community and Meme Hub release configuration | **Operational blocker** | Code and database gates exist (`P6-13`), but live Supabase still has `community_sharing = true`, `meme_hub = true`, and `ID` hub open for owner testing. | `P6-13` (owner SQL flip + verify) |
| 12 | Publishing readiness & unresolved release materials | **Operational blocker** | 34 unresolved site placeholders (`build_site.py`), community/sign-in copy still in `site/`, `play-forms.md` unsubmitted, `P6-12` counsel answers missing, 37 bundled templates need reader verdicts (`P4-15b1`). | `P6-04b`, `P6-05b`, `P6-12`, `P4-15b1` |

---

## 3. Integrated UX & Performance Evaluation of the Six Core Journeys

Every journey is evaluated across usability (taps, time to first meaningful interaction, discoverability/cognitive load, states, accessibility/localization) and engineering (perceived vs actual latency, recomposition/allocations, main-thread blocking, decode/bitmap work, memory/thermal/battery, export parity).

### Journey 1 — First meme creation (`Home → Import/Template → Edit → Export → Share`)
- **Usability & taps:** 7 taps for a classic photo meme (`LooksRow`), 7 taps for a video meme with sound (if sound tab is populated; 8 taps today due to `G3`). First launch adds 1 tap (Region `Continue`). `HomeScreen` stacks cards cleanly at `fontScale >= 1.5f`.
- **States & recovery:** Media import handles copy progress, space checks, partial failures, and cancel (`MediaImportFlow`). **Defect:** Ready-template and Chat-story open failures route to Drafts' `"This draft can't be opened. Update Memix, or delete it."` toast and swallow repeats (`App.kt:355,367,790,905,915`).
- **Accessibility & L10n:** **Defect:** `ExportScreen.kt:310-319` (`MilestoneAnnouncement`) uses `Modifier.size(0.dp)` for a TalkBack live region, which TalkBack ignores (unlike `SoundsScreen.kt:234` which uses hairline height). `ExportScreen.kt:404` result preview lacks `.focusRing(...)`. **Defect (`BUG-010`):** Hindi spells "create" both `बनाएं` and `बनाएँ`.
- **Engineering & latency:** `App.kt:641` re-reads Remote Config `hiddenTools` whenever `createSheetOpen` toggles (low cost, initializes all-hidden briefly). `PhotoExportedScreen.kt:124-126` decodes saved image off-main at display size. Cold start and editor-open times remain unmeasured on a physical phone (`P6-02b`).
- **Export parity:** Video/photo watermarks and 3-clip overlay persistence (`BUG-003`) were fixed on emulator; physical-device verification and TikTok/Reels watermark top-margin check remain open (`P6-01a`).

### Journey 2 — Sound-driven meme (`Discover sound → Preview → Select → Position → Export`)
- **Usability & taps:** Intended 2 taps from editor timeline (`Add a meme sound` → `+`). **Broken today online (`G3`):** `SoundsViewModel.kt:205,688-697` opens on `TRENDING`, which returns 0 rows online with current Supabase data (`0` monthly ranks), forcing a manual tap on `Browse global` (3+ taps). On Home, empty Trending hides the entire section (`HomeTrendingSounds.kt:106-111`). Visually identical `+` icon means "Add at playhead" in picker vs "Start new video" on Home/Sounds (`F-09`). Row metadata prints `"CC0"` (`F-13`).
- **States & recovery:** Excellent offline starter fallback (`10` sounds), download progress, retry, and removed-sound states (`SoundsBlocks.kt`).
- **Engineering & performance:**
  - Good: `LibrarySoundRow` (`SoundsScreen.kt:355-362`) draws playback progress inside draw scope (zero recomposition per tick); player warm-up defers past first frame (`withFrameNanos`); player releases on background/close (`SoundPreviewController.kt:161-174`).
  - **Risks:** `SoundPreviewController.kt:45,85,143,291` keeps `state.waveforms` and `mineIdByPath` **unbounded** for the entire app session (unlike `preparedSounds` capped at 100). `SoundPickerSheet.kt:93-101` runs a redundant `PickerClosed` → 250 ms → `PickerExited` effect on initial video editor composition when `visible == false`.
- **Sync & export correctness:** `SoundEdits.kt:24-62` aligns peak onset (`L-24`) deterministically, but emulator logs reported 0.6–2.7 s preview onset offset (`docs/qa/full-app-2026-12-30/report.md:90`). Audible sync on a real phone is **unverified** (`P6-10`).

### Journey 3 — Everyday photo editing (`Import → Crop → Adjust → Text → Save`)
- **Usability & taps:** **P6-19** reduced "crop 4:5 → save" from 10 taps + swipe to **7 taps + 1 horizontal swipe** by auto-fitting canvas on a lone unformatted photo in one undo step (`ImageEdits.kt:53-85`). However, `Crop` (6th) and `Edit photo` (7th) remain off the initial 5-tool 360 dp viewport (`PhotoEditorScreen.kt:509-512`), `"Edit photo"` disagrees with Video's `"Color"` (`F-11`), and `PhotoExportCatalog.kt:21-25` defaults to `1080` px short side with no `"Original"` option (`F-08`).
- **Engineering & performance:**
  - **Main-thread LUT parse (`AndroidImageToolRenderer.kt:38-39`, `IosImageToolRenderer.kt:47-48`):** `lutOf(filterId)` runs **before** `withContext(cpuDispatcher)`, reading/parsing `.lut` files on Main when triggered from `PhotoStage.kt:370-375`.
  - **Bitmap churn per slider tick:** `renderEditedPicture` (`ImageToolRenderer.kt:69-78`) allocates a `shaped` `ImageBitmap`, then `AndroidImageToolRenderer` allocates `IntArray` + output `Bitmap` (and iOS allocates 2 Skia bitmaps + `IntArray` = 3 bitmaps in flight). Partially mitigated by `collectLatest` + downscaled live preview while dragging.
  - **4096 px export over-decoding (`PhotoSceneRenderer.kt:154-157`):** `plainPathsOf(project)` requests `MAX_DECODE_PX = 4096` for panel cells, stickers, and background images even on 1080 px exports (risking high peak RAM on 3–4 GB Android phones).
  - **Unbounded mask cache (`SceneBitmaps.kt:82,140-141`):** `masks` map never evicts removed cut-outs until editor close.
  - **Eager filter thumbnail loop (`FilterThumbnails.kt:109-113`):** Loops all ~33 filters sequentially on panel open and re-runs full geometry `renderEditedPicture` per filter instead of shaping once and rendering visible tiles on demand. `picturePixels()` (`:62`) reads pixels synchronously on caller thread.

### Journey 4 — Everyday video editing (`Import → Trim → Title → Preview → Export`)
- **Usability & taps:** 9 taps for trim + title + export (+3 taps for landscape 16:9 clip because `CreateVideoProjectUseCase.kt:40-46` defaults to 9:16 portrait). First tool is `"Edit"` with scissors; **no visible `"Trim"` label** (`F-06`), though TalkBack exposes handle names and `"Trim to playhead"` (`TimelineSemantics.kt:386-419`). New text defaults to `3 s` (`TextEdits.kt:20`). **Confirmed copy mismatch (`UX-10`):** Top control visually shows only `"9:16"`, while three error/hint messages (`strings.xml:134,136,569`) tell sighted users to look in `"Canvas"`.
- **Engineering & correctness:** Trim drag builds a single-clip composition (`Media3PreviewSession.kt:103,375-386`) and seeks directly on every drag callback without coalescing. `BUG-008` refuses `60.02 s` clips displayed as `1:00.0` in Reverse (`ReverseEdits.kt:25`). `BUG-009` (`Blur through` border/stripes) and `BUG-011` (speech download cancel blames connection) remain open (hidden in store release by `P6-14`/`P6-20`).

### Journey 5 — Returning creator (`Home → Recent drafts → Resume → Edit → Export`)
- **Usability & taps:** 4 taps + edit via **P6-21** (`HomeDraftsSection.kt`, up to 8 recent drafts directly beneath Home entry cards). `See all` routes cleanly to Drafts tab with no back arrow while hub is off.
- **Confirmed defects:**
  1. **`BUG-006` (Repeat unreadable-draft tap does nothing):** `App.kt:367` resets `editorCouldntOpenCount = 0L`, colliding with `DraftsViewModel.kt:80,387-391` (`lastEditorFailure = 1L`) so the 2nd+ failed open produces zero feedback.
  2. **`BUG-007` (New draft created from Drafts hidden above top):** `DraftsViewModel.kt:131,197` only scrolls to top when returning to an existing `openedDraft`; prepending a newly created draft at index 0 shifts Compose `LazyColumn`'s keyed anchor to index 1 (`DraftsScreen.kt:132-133`), pushing the new draft off-screen above the viewport.
- **Engineering & memory:** `DraftThumbnailImages.kt:15-48` decodes 192 px thumbnails off-main with a bounded 60-entry LRU cache (~10 MB). `ObserveProjectSummariesUseCase` reads indexed SQL columns without decoding `project_json`. Autosave (`500 ms`) and `LeftoverMediaCleaner` protect work cleanly.

### Journey 6 — Editor interaction (`Timeline → Scrub → Split → Effects → Adjust → Undo → Preview`)
- **Timeline (`Timeline.kt`, `TimelinePainter.kt`, `TimelineThumbnails.kt`, `TimelineSemantics.kt`):**
  - Strong foundation: playhead/zoom read in draw scope only; horizontal binary-search culling (`forEachItemBetween`); `TileWindow` virtualizes visible screen + 1 screen each side; `TimelineThumbnails` cancels off-window decodes and caps memory at 16 MB LRU.
  - **Confirmed performance hotspots:**
    1. **Per-frame semantics re-measure (`TimelineSemantics.kt:252,312-338`):** Non-`@Immutable` `ItemFacts` defeats skipping, and reading `state.playheadUs` inside `TrackRowSemantics` `Layout` measure re-measures every visible item and allocates a `Pair` list on **every 60 fps playback/scrub frame**.
    2. **Per-frame draw allocations (`TimelinePainter.kt:775,784,811,845`):** `drawRetimeChip` allocates `listOfNotNull(...)` + `ColorFilter.tint(...)` every frame; `drawCutOutChip` and `drawTransitionCues` also allocate `ColorFilter.tint(...)` every frame.
- **Effects & Transition Grids (`EffectTiles.kt`, `EffectsSheet.kt`, `TransitionTiles.kt`):**
  - On `main`, `EffectTiles.kt:42-55` ignores tab switches while busy, eagerly computes all 50 effects, and redundantly downscales + `readPixels` 50× (`:65-78`).
  - **PR #40 (merged into `main` at `3599b5ce` on 2 Jan 2027)** fixes tab-switch queue starvation and cancellation via composition-driven `LaunchedEffect` + `Mutex` (desktop: 795.5 → 56.7 ms, CPU 790 → 90 ms, bitmaps 50 → 7–8, 100/100 pixel parity), **but still redundantly downscales & `readPixels` on every tile render** instead of caching the base 288 px `IntArray` once and calling `.copyOf()`, and still lacks physical Android validation (`P6-02b` / FTL run `53204008750`). `EffectTile` also lacked `.focusRing(...)` (fixed in this branch).
- **Android Preview (`Media3PreviewSession.kt`):**
  - **No seek coalescing** on `seekTo` (`:289`), `showTrimFrame` (`:385`), or `redrawWhenPaused` (`:370`), unlike `redrawFramingFrame` (`:490-506`).
  - **Full `CompositionPlayer` teardown/recreation** on every composited edit and settled seek (`:296-302,772-782`; legacy 1.11.1 workaround still active on 1.12.0-beta01) — directly linked to the ~235 ms emulator edit-shown time (`docs/qa/full-app-2026-12-30/report.md:123`).
  - **`BUG-016` live-drag no-op (`:366-373`):** Paused composited previews ignore slider drags until release.
  - **Full composition rebuild on main-clip selection (`:508-517`):** Selecting a main clip calls `armClipFraming` → `startRebuild()`.
  - **Open preview defects:** `BUG-005` (wrong paused effect frame), `BUG-019` (Media3 1.12.0-beta01 BT.709/sRGB brightness mismatch on composited preview), `BUG-020` (~0.4 s hold at trimmed overlay start).
- **iOS Preview (`IosPreviewSession.kt`):**
  - **No seek coalescing** on `seekTo` (`:219`) or `showTrimFrame` (`:357`).
  - **Thread-safety defect (`:277-283,583,649-652`):** `AVPlayer.seekToTime` completion blocks mutate `redrawInFlight`/`redrawAgain` and invoke `startPlayer()` without dispatching back to the main thread.
  - Effect-only edits lack Android's `sameComposition` fast-path (`:232-242,511-528`).
- **Segmentation & Animation (`CutOutMasks.kt`, `VideoFrameDecoder.kt`, `GifFrames.kt`, `WebpFrames.kt`):**
  - `CutOutMaskReader.maskAt()` (`CutOutMasks.kt:42-53`) performs synchronous `file.readBytes()` + decode on the Media3 GL thread on every LRU miss (12-frame cache).
  - `VideoFrameDecoder.kt:58-64,109,131` allocates a fresh `IntArray` + `Bitmap` per frame (~1,800/min) and decodes/converts frames even when skipped by 60 fps dedup or already cached (`PersonVideoCutter.kt:74,83`).
  - `GifFrames.kt:96-107` allocates two `IntArray`s per row on interlaced GIFs; `WebpFrames.kt:55,64,88` decodes without `inBitmap` reuse on the GL thread; both replay O(N) frames on backward scrub.

---

## 4. UX & Performance Target Mapping

### A. Approved PRD Acceptance Targets (Source of Truth: [PRD.md](../PRD.md#platform-performance-and-quality))

| Metric | Approved Target | Current Measured Status | Verification Path |
|---|---|---|---|
| Cold start to Home | `< 1.5 s` | **Unmeasured on phone** (no generated baseline profile committed yet) | `StartupBenchmark` + `am start -W` (`P6-02b`) |
| Editor opening | `< 1.0 s` | **Unmeasured on phone** | `Memix.previewOpen` + `Memix.timelineFirstFrame` (`P6-02b`) |
| Edit response | `< 100 ms` | **Emulator only:** ~235 ms on layered project (310 ms on 1.11.1); phone unmeasured | `Memix.editShown` (`P6-02b`) |
| Scrubbing response | `< 100 ms` | **Unmeasured on phone** | Perfetto input-to-presented-frame (`P6-02b`) |
| Timeline scrolling | `60 FPS` | **Unmeasured on phone** | `TimelineScrollBenchmark` + `dumpsys gfxinfo` (`P6-02b`) |
| Android janky frames | `< 5%` | **Unmeasured on phone** | `dumpsys gfxinfo framestats` (`P6-02b`) |
| 1080p 6-track preview | `>= 30 FPS` (60 where supported) | **Emulator only:** 29–30 fps on Media3 1.12 beta; phone unmeasured | Perfetto `RenderThread` + `SurfaceFlinger --latency` (`P6-02b`) |
| 60 s 1080p30 export | `<= 60 s` | **Unmeasured on phone** | `Memix.export` on cool phone (`P6-02b`) |
| A/V synchronization | Within 1 frame | **Unverified by ear** (emulator log flagged 0.6–2.7 s onset warning) | `P6-10` two-listener ear test + `ffprobe` |
| Available sound placement | Within 2 taps at playhead | **Conditionally met:** 2 taps when tab has rows; **3+ taps online today (`G3`)** | Code audit + `P6-11` |
| Simple meme creation | Under 60 s | **Unmeasured with real creators** (7 taps wired) | `P6-11` timed sessions |
| Memory leaks | None in editors/export | **Unverified on phone** (emulator 80-edit check showed no growth) | LeakCanary debug + `dumpsys meminfo` (`P6-02b`) |
| Download size | `< 50 MB` | Release AAB ~42.8 MB all-ABI (per-device `bundletool` check open) | `bundletool get-size total` (`P6-02b`) |
| Crash-free users | `>= 99.5%` | **Not in beta yet** | Crashlytics during `P5-08` & `P6-06` |

### B. Experimental Product Hypotheses (Not Approved Acceptance Gates)

| Hypothesis | Target / Signal | Validation Method | Decision Rule |
|---|---|---|---|
| **H-FAST-1:** First meaningful edit | Within `10 s` of Home | `P6-11` observation | Identify entry/import friction before changing Home |
| **H-FAST-2:** Simple photo meme | Within `30 s` median | `P6-11` (existing criterion) | Compare against Meme Generator / CapCut |
| **H-SND-1:** Reduced sound abandonment | Lower empty-tab bounce & zero-result searches | `sound_preview`, `sound_add`, search telemetry (`P6-16`) + `P6-11` | Validate after `G3` + `P3-12b1` land |
| **H-RET-1:** Second-project creation & weekly repeat | `>= 25%` weekly users with `>= 2` exports (starting assumption) | `export_complete` per installation (`P5-08`) | If `< 10%` of week-1 users export in week 4, investigate before building more |
| **H-ED-1:** Everyday editing drives voluntary return | Second-day `source=draft` / everyday photo-video returns | `UX-06` paired with `P6-11` + beta cohort | Only advance `UX-07..UX-13` if `>= 3 of 5` creators stumble at the same step |

---

## 5. Module-by-Module Architecture Decisions

### Default Architecture (Retain)
- **Kotlin Multiplatform (`commonMain`):** `:core:model`, `:core:domain`, `:core:data` — unchanged. Single immutable `Project`, `Long` microseconds, 100 undo steps, 500 ms autosave, SQLDelight, Ktor/Supabase.
- **Compose Multiplatform (`commonMain`):** `:core:designsystem`, `:core:ui`, `:composeApp`, and all 15 `:feature:*` modules — **retain Compose as default on Android and iOS**. Optimize Kotlin scheduling, state stability, draw allocations, and semantics measurement before considering any native UI replacement.
- **Native media engines (Preserve):**
  - Android: **Media3 (`CompositionPlayer` + `Transformer` + `DefaultGlFrameProcessor`)**, `MediaCodec`, OpenGL ES shaders. Do NOT rewrite the rendering engine or bundle FFmpeg.
  - iOS: **AVFoundation (`AVMutableComposition`, `AVPlayer`, `AVVideoCompositing`, `AVAssetWriter`)**, Core Image + Metal-backed `CIContext`, Vision.

### Selective Rust Evaluation (Decision: **Defer — Do NOT introduce Rust now**)

| Module & Candidate Workload | Execution Time & Current Code | Memory & Buffer Copying | JNI / FFI Overhead | Binary Size & Build Complexity | Cross-Platform, Maintenance & Licensing | Verdict |
|---|---|---|---|---|---|---|
| **`:engine:photo`** (`ImagePipeline`, LUT/color pass, `PhotoSceneRenderer`) | Kotlin CPU loop over `IntArray`; currently allocates 2–3 bitmaps per tick + main-thread LUT parse | High today due to Kotlin `Bitmap` → `IntArray` → `Bitmap` copies; JNI `GetIntArrayElements` or `AndroidBitmap_lockPixels` still copies/pins | Low per-call amortized over 1–4 MP frames, high on tiny 288 px tiles | +1.5–4 MB per ABI (`.so` arm64/armeabi-v7a + iOS staticlib); adds `cargo-ndk`, NDK, Rust toolchain to CI | Splits pixel math across Kotlin + Rust (breaks single CPU twin with `EffectMath`/`TransitionMath`); MIT/Apache crates ok, GPL forbidden | **Keep Kotlin + optimize first** (fix main-thread LUT parse, reuse pixel buffers, fix 4096 px over-decode, lazy `FilterThumbnails`). If phone drag still misses `< 5%` jank / `10 updates/s` / `< 500 ms` release, evaluate Android AGSL/GL shader before Rust. |
| **`:engine:video`** (`AudioPeaksReader`, audio DSP processors, waveform gen) | `AudioPeaksReader` runs at `THREAD_PRIORITY_BACKGROUND` + 5 MB disk cache; Media3 audio processors run streaming PCM | Low; streaming buffers | High if called per tiny PCM buffer over JNI | Same NDK + Rust build/CI penalty | Media3 `AudioProcessor` & iOS `MTAudioProcessingTap` already integrate natively | **Keep Kotlin/native.** No measured audio CPU bottleneck exists; JNI crossings per audio buffer risk audio glitches. Re-evaluate only if Perfetto/Instruments proves DSP CPU > budget. |
| **`:engine:segmentation`** (`CutOutRefiner`, `CutOutField`, `VideoFrameDecoder`) | `CutOutRefiner` already reuses `averaged`/`distances`/`encoded`/direct `ByteBuffer` with 0 per-frame allocations! Bottlenecks are **GL-thread disk I/O** (`CutOutMasks.kt:46`) and **redundant `Bitmap` churn / 60 fps decode** (`VideoFrameDecoder.kt:58-64`) | Direct `ByteBuffer` already avoids copy; fixing decoder reuse & async prefetch eliminates real cost without FFI | Medium (per-frame JNI from GL thread) | Same NDK + Rust penalty (+42.8 MB AAB is already close to 50 MB target!) | ML Kit / MediaPipe / Vision already run native C++/Metal inference | **Keep Kotlin + fix I/O & buffer reuse first.** Prefetching masks off the GL thread and skipping cached/duplicate frames solves the actual bottleneck at zero binary-size cost. |
| **`:engine:animation`** (`GifFrames`, `WebpFrames`, `GifEncoder`) | Interlaced GIF row allocs (`GifFrames.kt:98`), missing `inBitmap` reuse (`WebpFrames.kt:55`), O(N) backward scrub | Fixing Kotlin array hoisting & `inBitmap` reuse eliminates churn directly | High per-frame JNI overhead for small sticker frames | Same NDK + Rust penalty toward 50 MB budget | Small pure-Kotlin/Android decoders already pass 2,805 round-trip/fuzz checks | **Keep Kotlin.** Zero evidence justifying Rust/FFI for GIF/WebP sticker decoding/encoding. |

> **Binary-size constraint check:** Current all-ABI release AAB is **42.8 MB** against the **50 MB** PRD download-size target (`docs/qa/phase-6/engineer-hand-checks.md:102`). Adding Rust native libraries across Android ABIs + iOS would directly threaten the 50 MB cap and complicate CI/reproducibility without a single measured mobile CPU trace showing Kotlin is insufficient.

### Selective Swift Evaluation (Decision: **Preserve existing bridges; defer new Swift UI until P7-02b..P7-06b Instruments proof**)
- **Preserve:** Existing `iosApp/` shell, `UIKitView` `AVPlayerLayer` hosting (`P7-03a`), Core Image/Metal compositor (`P7-04a`), Vision segmenter (`P7-07a`), `PHPicker` / share / AdMob / Firebase bridges (`P7-08a`).
- **Evaluate later (only if Instruments on real iPhone isolates a Compose bottleneck after Kotlin fixes):**
  - Timeline scrolling / pinch gestures (`Timeline.kt` after fixing `TimelineSemantics` per-frame re-measure and `IosPreviewSession` seek coalescing + main-thread callback dispatch).
  - Preview surface hosting / gesture overlay (`UIKitView` interop latency).
  - Native camera preview (`CameraView` already platform-specific).
- **Rule:** Keep all project state, ViewModels, and business rules in KMP; retain Compose whenever optimized Compose matches SwiftUI/UIKit on the same iPhone and media.

### External Reference: CanCut (`thumanggors/cancut`)
- **What we take as architectural reference (and nothing more):**
  1. **Visible-card-first lazy scheduling** (implemented in pure Kotlin/Compose in PR #40 for `EffectTiles` — to extend to `FilterThumbnails` and `TransitionTiles` once justified).
  2. **Independent frame access / disposable preview proxies** (concept already mapped in `2027-01-01-smooth-editing.md` via optional reuse of `CopyMaker` all-intra pass — **strictly conditional after closed test** and only if high-res/sparse-keyframe clips still miss `< 100 ms` scrub after seek coalescing and Media3 1.12 cleanup).
- **What we explicitly reject:** Rewriting UI in `egui` or rendering in `wgpu`; bundling `FFmpeg` subprocesses (violates GPL/LGPL & no-FFmpeg policy); adding AI-agent/desktop-grade scope or turning Memix into a CapCut clone.

---

## 6. Integrated Execution Roadmap (Phases A–F)

| Phase | Goal | Key Workstreams | Exit Gate |
|---|---|---|---|
| **Phase A — Consolidation** *(Complete)* | Unify audits, PR #39/#40/#41, CanCut analysis, and live code validation | `PRODUCT_EXPERIENCE_OPTIMIZATION.md`, `EXPERIENCE_BACKLOG.md`, `EXPERIENCE_VALIDATION.md` | All 6 journeys & modules evaluated from code; no duplicate audits |
| **Phase B — Baseline & Release Readiness** *(Active)* | Unblock closed beta and diagnose physical benchmark failure | Inspect existing FTL GCS logs for run `53204008750` ($0); ship approved `BUG-006`/`BUG-007` fixes & `P6-12` brief; owner closes `P6-13` flags, clears 34 site placeholders (`P6-04b`), submits `P6-05b`, completes `P6-01a`/`P6-02b` phone baseline | Release flags verified off; site/forms clean; FTL failure diagnosed; real-phone baseline recorded |
| **Phase C — Core Creator Experience** | Nail fast meme creation, honest sound discovery, and responsive editing | Owner approves & team ships **S1** (empty Trending → Global fallback) + **S2** (template failure copy); owner loads `P3-12b1` (100 sounds, ≥40 ID) & `P4-15b1` (10 ID templates + reader check); validate PR #40 on physical Android + land Kotlin P1 perf fixes (seek coalescing, base-pixel cache, main-thread LUT fix, timeline semantics fix, iOS callback thread safety) | 2-tap sound placement works online; PR #40 validated on physical Android; `< 100 ms` scrub/edit & `60 FPS` timeline verified |
| **Phase D — Everyday Editing & Retention** | Validate hypotheses with real Indonesian creators before moving tools | Run `P6-11` + `UX-06` (5 Indonesian meme creators, meme + everyday tasks); run `P6-10` sound-onset ear check; run 14-day `P5-08` closed test (`>= 12` testers) and review `P6-16` analytics | Evidence-based go/no-go on `UX-07..UX-13`, watermark, and `P6-20` re-enablement |
| **Phase E — Advanced Optimization** *(Conditional)* | Only if Phase C Kotlin/Media3 optimizations still miss PRD budgets on device | Evaluate `CopyMaker`-based selective preview proxies, reduced interactive preview resolution, Android GL/AGSL photo filter pass, or narrow Swift/Rust spike | Same-device baseline vs candidate traces; zero parity or draft regressions |
| **Phase F — Verification & Launch** | Independent reviews, scoped regression, Indonesia staged rollout (`P6-06`) | Independent Kotlin/simplicity/design/a11y/security reviews, `P6-01b` 2-phone core regression, `P6-07b` R2 cutover, `P6-06` 10%→50%→100% rollout | `>= 99.5%` crash-free, all P0 gates green, owner merge & Play sign-off |

---

## 7. Decisions & Approval Status

Owner approved all five recommended choices on **2 January 2027** (`"do all your recomendation"`, recorded in [docs/pm/decision-log.md](../pm/decision-log.md)):

| # | Decision | Options | Trade-off | Decision & Status |
|---|---|---|---|---|
| **D1** | **Empty online Trending fallback (`S1` / `G3`)** | **A.** When online `Trending` returns 0 rows and `Global` has items, open `Global` (honestly labeled) while preserving explicit tab picks and real ranks when present.<br>**B.** Keep current empty screen with `"Browse global"` button until `P3-12b1` populates evidenced monthly ranks. | **A** restores 2-tap sound placement immediately without fabricating trends; **B** costs 1 extra tap and an empty-screen first impression whenever monthly ranks are empty. | **Approved: Option A** — implemented on `exp/product-experience-optimization` |
| **D2** | **Separate template open-failure message (`S2` / `G5`)** | **A.** Add a dedicated 5-language template open-failure toast (`"Couldn't open this template. Try again."`) separate from Drafts' `"Update Memix, or delete it."` (keeping chat-story failures on the existing `DraftsToast.CantOpen` fallback via `isTemplate = false`, matching `main`, so they are not mislabeled as templates without adding an unapproved 5-language string).<br>**B.** Keep shared toast (with `BUG-006` repeat fix already applied). | **A** adds 1 string key across 5 languages and eliminates misleading "delete draft" wording on template errors without mislabeling chat stories; **B** leaves misleading copy on rare template failures. | **Approved: Option A** — implemented on `exp/product-experience-optimization` |
| **D3** | **Physical Android benchmark diagnosis for run `53204008750` & `ci/ftl/run.sh` logging** | **A.** Owner inspects existing GCS `test_result_1.xml` / `logcat` ($0, 0 quota), then approves a small `ci/ftl/run.sh` update to print failure summaries on non-zero exit before spending any new Spark device run.<br>**B.** Run `P6-02b` directly on the owner's USB-connected phone via `./gradlew` and keep FTL unused. | **A** unlocks repeatable CI device comparisons without blind quota burns; **B** avoids FTL entirely (note FTL deprecates Sep 30, 2027) and directly closes `P6-02b`. | **Approved: Option A + B** — sanitized JUnit failure reporting added to `ci/ftl/run.sh`; GCS read & USB phone `P6-02b` stay with owner |
| **D4** | **Prioritize P1 Kotlin performance fixes before vs after closed test** | **A.** Land low-risk, zero-UX-change engineering fixes now (main-thread `lutOf` move, `TimelineSemantics` measure fix, `TimelinePainter` draw-alloc cache, `IosPreviewSession` main-thread callback fix & seek coalescing) behind normal CI + reviews.<br>**B.** Hold Media3 seek/rebuild tuning (`EXP-09`) and further tile-cache refactors until `P6-02b` physical baseline traces are recorded (PR #40 was subsequently merged into `main` at `3599b5ce` on 2 Jan 2027, with physical Android validation still pending). | **A** eliminates guaranteed main-thread/GC/thread-safety defects early; **B** preserves a clean baseline for Media3/PR #40 before/after tracing per `2027-01-01-smooth-editing.md`. | **Approved: Option A + B** — LUT off-main, iOS callback/chase-seek, and timeline semantics/draw fixes implemented; Media3 tuning (`EXP-09`) held for physical traces; PR #40 merged into `main` (`3599b5ce`) with physical validation still open |
| **D5** | **Everyday toolbar & copy changes (`UX-07..UX-13`, `UX-15..UX-19`)** | **A.** Keep all gated behind `UX-06` + `P6-11` (`>= 3 of 5` stumble rule), except `UX-10` (fixing `"Canvas"` error copy to match the visible ratio pill), plus open a11y/spelling repairs (`ExportScreen`, `EffectsSheet`, `BUG-010`).<br>**B.** Reorder Photo toolbar (`Crop`, `Color` in first 5) and rename `"Edit photo"` → `"Color"` now without waiting for `P6-11`. | **A** follows the approved 31 Dec launch plan and avoids breaking meme-first toolbar muscle memory without evidence; **B** improves everyday discoverability sooner at risk of pushing `Add photo`/`Remove BG` off screen. | **Approved: Option A** — `UX-10`, a11y fixes & `BUG-010` implemented; `UX-07..09` & `UX-11..22` remain gated on `P6-11` + `UX-06` |
