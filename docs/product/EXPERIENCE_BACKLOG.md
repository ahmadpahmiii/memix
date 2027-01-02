# Memix Unified Experience & Performance Backlog

**Date:** 2 January 2027 · **Base revision:** `main` (`3599b5ce`, includes PR #40 merged 2 Jan 2027) · **Companion strategy:** [PRODUCT_EXPERIENCE_OPTIMIZATION.md](PRODUCT_EXPERIENCE_OPTIMIZATION.md) · **Validation log:** [EXPERIENCE_VALIDATION.md](../qa/EXPERIENCE_VALIDATION.md)

This is the single unified backlog combining UX, product alignment, performance, and architecture work. It **maps to existing tickets in [docs/TICKETS.md](../TICKETS.md)** and **does not silently reorder approved tickets or expand v1 scope**. Items marked **Needs owner approval** remain proposed until explicitly approved in [docs/pm/decision-log.md](../pm/decision-log.md).

**Priority definitions:**
- **P0:** Release blockers, crashes, data loss, and broken core journeys.
- **P1:** Meme creation, sound discovery, and editor responsiveness.
- **P2:** Everyday editing, recovery polish, accessibility/memory hygiene, and retention improvements.
- **P3:** Experimental architecture and post-beta opportunities.

---

## P0 — Release Blockers, Broken Core Journeys & Distribution Gates

### EXP-01 · Close Live Community & Meme Hub Release Flags
- **Related ticket:** `P6-13` (G1)
- **User problem:** External testers would see unfinished community shelves, sign-in prompts, and a `Memes` tab replacing `Drafts` in bottom navigation.
- **UX impact:** Breaks navigation expectations (`F-10`), exposes unmoderated UGC/account flows, and violates first-release policy.
- **Technical root cause or hypothesis:** Confirmed operational state — both `community_sharing` and `meme_hub` are `true` in live Supabase (`public.feature_flags`) and `ID` is active in `hub_countries` from the owner's 31 Dec private test; `HubUseCases.kt:44-51` caches last open status until refresh.
- **Evidence & confidence:** High — `decision-log.md` (31 Dec 2026), R1 live snapshot (`PRODUCT_ALIGNMENT_AUDIT.md`), `App.kt:1555-1569`.
- **Affected modules & files:** Live Supabase (`public.feature_flags`, `hub_countries`), `docs/runbooks/community-flags.md`, old `upload-starters` Edge Function.
- **Proposed implementation:** Run `update public.feature_flags set is_on = false;`, shut `ID` test hub country (`hub_posts.py shut ID`), delete `upload-starters`, verify curl/SQL checks in `community-flags.md`, and verify fresh install has no Community/Hub UI.
- **Language & architecture decision:** Operational/SQL only; keep deferred Kotlin/Supabase code intact behind server flags.
- **Expected measurable improvement:** 0 community/hub exposures on fresh closed-beta installs; `Drafts` permanently in bottom bar slot 5.
- **Dependencies:** Owner finishes private hub test.
- **Acceptance criteria:** `community-flags.md` verification commands pass; fresh install shows no Community tab, no Memes tab, no Post/Share-to-community actions; direct anon API writes refused.
- **Verification method:** Server verification commands + fresh-install smoke check on phone.
- **Risk & rollback strategy:** Low risk; rollback is re-enabling flags in Supabase (only for private owner testing).
- **Effort estimation:** S (< 1 hour)
- **Implementation status:** Built & live; awaiting owner switch-off before external distribution.
- **Owner approval requirement:** Already approved (`P6-13`, 30 Dec 2026); owner executes.

### EXP-02 · Complete Publishing Materials, Store Forms & Indonesia Legal Check
- **Related tickets:** `P6-04b`, `P6-05b`, `P6-12` (G4)
- **User problem:** App cannot legally or compliantly distribute to closed-test or public Indonesia users on Play Console.
- **UX impact:** Missing/inaccurate privacy policy URL blanks the About sheet's policy row; inaccurate Play forms risk rejection or removal.
- **Technical root cause or hypothesis:** Confirmed operational blocker — `scripts/site/build_site.py --check-publish` fails with **34 unresolved placeholders** (`pub-0000000000000000`, `[OWNER'S LEGAL NAME]`, etc.), `site/privacy.html` & `site/support.html` include deferred community/sign-in sections, and `docs/pm/policy/indonesia.md` has no counsel answers yet.
- **Evidence & confidence:** High — reproduced `build_site.py --check-publish` (34 markers) on `065decf1`; `docs/pm/policy/play-forms.md`.
- **Affected modules & files:** `docs/pm/policy/indonesia.md` (drafted in this initiative), `docs/pm/policy/privacy-policy.md`, `docs/pm/policy/support.md`, `docs/pm/policy/play-forms.md`, `site/`.
- **Proposed implementation:** Team prepares `docs/pm/policy/indonesia.md` brief (done in this branch) for owner to send to Indonesian counsel; owner strips community/sign-in paragraphs for first release, fills real domain/publisher/contact privately, publishes pages + `app-ads.txt`, sets Remote Config `privacy_policy_url`, and submits Play Console forms (16+ audience, first-release Data safety).
- **Language & architecture decision:** Docs/static site/ops only; no app code change.
- **Expected measurable improvement:** `build_site.py --check-publish` exits 0; all Play closed-test compliance gates cleared.
- **Dependencies:** Owner domain, AdMob publisher ID, Indonesian counsel answers.
- **Acceptance criteria:** Live HTTPS privacy/support/`app-ads.txt` URLs with 0 placeholders and accurate first-release scope; Play forms accepted; `indonesia.md` answers & F1/F2 closed.
- **Verification method:** `python3 scripts/site/build_site.py --check-publish`, live URL curl, Play Console status.
- **Risk & rollback strategy:** High regulatory/store risk if skipped; rollback via policy page republish before rollout.
- **Effort estimation:** M (owner + external counsel lead time)
- **Implementation status:** `P6-04a`/`P6-05a` built; `P6-12` question brief authored in this branch; owner execution open.
- **Owner approval requirement:** Already approved (`P6-04b`, `P6-05b`, `P6-12`).

### EXP-03 · Fix Repeat Unreadable-Draft Failure Silencing & Drafts Return Scroll
- **Related tickets:** `P1-14`, `BUG-006`, `BUG-007`, `UX-04` (G5 partial, G6)
- **User problem:** Tapping a second unreadable draft does nothing at all (`BUG-006`), and creating a new meme from the Drafts tab leaves the new draft hidden off-screen above the top of the list on return (`BUG-007`).
- **UX impact:** Makes Drafts feel unresponsive or as if newly created work was lost.
- **Technical root cause or hypothesis:** Confirmed code defects:
  1. `App.kt:367` resets `editorCouldntOpenCount = 0L` after delivery while `DraftsViewModel.kt:80,387-391` deduplicates against `lastEditorFailure = 1L`, so every 2nd+ failed open sends `1L` again and is ignored.
  2. `DraftsViewModel.kt:131,197` only tracks `openedDraft` when tapping an existing row; returning after creating a new meme from Drafts leaves `openedDraft == null`, so Compose `LazyColumn` (`DraftsScreen.kt:132-133`) stays anchored to the old index-0 key (now index 1).
- **Evidence & confidence:** High — directly traced in `App.kt:287,366-367,670-674`, `DraftsViewModel.kt:80,129-140,194-217,387-391`, `DraftsScreen.kt:132-133`, and QA `docs/qa/bugs.md`.
- **Affected modules & files:** `composeApp/src/commonMain/kotlin/app/memix/App.kt`, `feature/drafts/src/commonMain/kotlin/app/memix/feature/drafts/DraftsViewModel.kt`.
- **Proposed implementation:**
  1. Maintain a strictly monotonic `nextEditorCouldntOpenSerial` in `App.kt` alongside `editorCouldntOpenCount` (cleared to `0L` after dispatch so process death never replays stale toasts, while every new failure delivers `1, 2, 3, ...`).
  2. In `DraftsViewModel`, track `knownDraftIds` since initial load and `isShown`; when a brand-new draft arrives at index 0 (`topId !in knownDraftIds`, covering fast and slow imports alike), call `requestFocus(topId, scrollToTop = true)` immediately if shown or store `pendingNewTopId` to scroll on the next `Shown`.
- **Language & architecture decision:** Pure Kotlin (`commonMain`), zero new abstractions, zero schema/string changes.
- **Expected measurable improvement:** 100% of repeat unreadable-draft taps show `"This draft can't be opened"`; 100% of new drafts created from Drafts are immediately visible at index 0 on return.
- **Dependencies:** None.
- **Acceptance criteria:** Two consecutive unreadable-draft opens each display the toast; returning to Drafts after creating a new meme scrolls to index 0 and shows the new draft; switching tabs without creating a draft preserves scroll position; Android + iOS CI builds pass.
- **Verification method:** Independent code + simplicity + security review, CI Android/iOS build & P6-15 host checks, plus scoped manual retest on phone (`BUG-006`/`BUG-007`).
- **Risk & rollback strategy:** Very low risk; single small commit cleanly revertible via `git revert`.
- **Effort estimation:** S (< 0.5 day)
- **Implementation status:** **Implemented in this branch** (pending CI + phone retest).
- **Owner approval requirement:** Already approved open bugs (`docs/pm/STATUS.md` line 23, `P1-14`).

### EXP-04 · Diagnose Physical Android Benchmark Failure (Run `53204008750`) & Capture Phone Baseline
- **Related tickets:** `P6-02b`, `P6-01a`, PR #40, PR #41
- **User problem:** Zero real-phone timing, FPS, scrub, export, or memory evidence exists; PR #40's effect-tile optimization (merged into `main` at `3599b5ce` on 2 Jan 2027) still lacks physical Android validation.
- **UX impact:** Unverified cold-start, timeline scroll, scrub lag, and export performance risk shipping stutter on target mid-range Indonesian Android phones.
- **Technical root cause or hypothesis:** Confirmed failure in GitHub Actions run `53204008750` (`shiba`, API 34, base `953da22`, 59 s, `1 test cases failed`, exit code 10). Exact root cause is **unverified** because `ci/ftl/run.sh` (`set -e`) exited before reading private GCS failure outputs (`gs://<FTL_DEFAULT_BUCKET>/memix/53204008750-1/base/`). Leading code hypotheses are documented in `docs/qa/EXPERIENCE_VALIDATION.md`.
- **Evidence & confidence:** High for failure facts (`gh run view 53204008750`); low for root cause until GCS XML/logcat is inspected.
- **Affected modules & files:** `ci/ftl/run.sh`, `ci/ftl/EffectsBenchmark.kt`, `ci/ftl/prepare.py`, `docs/qa/phase-6/engineer-hand-checks.md`, `androidApp/src/main/generated/baselineProfiles/` (to be generated on phone).
- **Proposed implementation:** (1) Owner runs zero-cost `gcloud storage cat` on existing GCS artifacts for run `53204008750` to capture exact stack trace; (2) print sanitized JUnit failure summaries on non-zero exit in `ci/ftl/run.sh` (without leaking buckets, raw logs, or device metadata); (3) execute `P6-02b` on owner's USB phone (`generateBaselineProfile`, `StartupBenchmark`, `TimelineScrollBenchmark`, Perfetto traces, LeakCanary, 60 s export) and record numbers in `engineer-hand-checks.md` and `EXPERIENCE_VALIDATION.md`.
- **Language & architecture decision:** Existing AndroidX Macrobenchmark + Perfetto tooling; no new dependencies or paid infra.
- **Expected measurable improvement:** Complete reproducible physical-device baseline for every PRD target + unblocked validation of PR #40.
- **Dependencies:** Owner access to the isolated Test Lab project (`<FTL_PROJECT_ID>`) GCS bucket and physical Android phone.
- **Acceptance criteria:** Exact cause of run `53204008750` recorded from GCS logs; PR #40 (`3599b5ce`) validated on physical Android (or revised if regressions appear); all `P6-02b` table rows populated with real phone measurements and committed baseline profiles.
- **Verification method:** GCS logcat/XML inspection, FTL `compare` run (after owner approval), and local `benchmarkRelease` + Perfetto traces on phone.
- **Risk & rollback strategy:** Zero product risk in `ci/ftl/run.sh`; PR #40 is merged into `main` (`3599b5ce`), so physical Android validation remains required before claiming mobile gains or closing `P6-02b`.
- **Effort estimation:** M (1–2 days with device access)
- **Implementation status:** Sanitized JUnit failure reporting implemented in `ci/ftl/run.sh` (D3); waiting on owner GCS read ($0) & USB phone `P6-02b` run.
- **Owner approval requirement:** Approved (Decision D3, 2 Jan 2027); any new FTL device run still stays owner-triggered.

### EXP-05 · Load First 100 Licensed Sounds (≥40 Indonesian) & Review/Add Indonesian Templates
- **Related tickets:** `P3-12b1`, `P4-15b1` (G2)
- **User problem:** Indonesian creators find only 10 generic global sounds, 0 Indonesian regional sounds, and 0 server templates, undermining Memix's core differentiator.
- **UX impact:** Directly drives sound-picker abandonment and fails the Indonesia-first meme promise.
- **Technical root cause or hypothesis:** Confirmed content/inventory gap (0 `ID`-tagged sounds, 0 collections, 0 ranks, 0 active catalog templates in R1 snapshot; 37 bundled templates lack recorded Indonesian/English reader verdicts).
- **Evidence & confidence:** High — R1 snapshot (`PRODUCT_ALIGNMENT_AUDIT.md`), `docs/TICKETS.md` (`P3-12b1`, `P4-15b1`).
- **Affected modules & files:** `scripts/media/intake_catalog.py`, `content/intake/`, Supabase `sounds` / `templates` / `trending`, `docs/content/publishing.md`.
- **Proposed implementation:** Run approved intake workflow (`P3-12a`, `P6-09`, `P6-18`) in batches of ~50 on owner's Mac with `FREESOUND_API_KEY` + ≥20 original Indonesian recordings; collect Indonesian & English reader verdicts on the 37 bundled templates and add 10 Indonesian formats (`P4-15b1`).
- **Language & architecture decision:** Content & existing Python intake scripts only; strict CC0/CC-BY/own licensing and strong-profanity gate.
- **Expected measurable improvement:** ≥100 live licensed sounds (≥40 Indonesian), ≥20 sounds in Local ID, 47 launch templates (37 reviewed + 10 Indonesian).
- **Dependencies:** `FREESOUND_API_KEY`, owner listening/license review, Indonesian & English readers.
- **Acceptance criteria:** Database `P6-18` publishing constraints satisfied for all rows; `Local` (ID) shows ≥20 sounds; reader verdicts logged for all 37 bundled templates + 10 new ID templates added.
- **Verification method:** Supabase row/integrity checks + `P6-11` participant sound discovery.
- **Risk & rollback strategy:** Any contested item immediately deactivated via `is_active = false` without app update.
- **Effort estimation:** L (content creation & review)
- **Implementation status:** Tooling & DB rules ready (`P3-12a`, `P4-15a`, `P6-18`); content loading blocked on owner.
- **Owner approval requirement:** Already approved (`P3-12b1`, `P4-15b1`); per-batch license approval required.

---

## P1 — Meme Creation, Sound Discovery & Editor Responsiveness

### EXP-06 · Honest Online Fallback When Initial Trending Sound Tab Is Empty
- **Related ticket:** `P3-05`, `P3-02`, `S1` (G3)
- **User problem:** Online users opening Sounds or the editor Sound Picker land on an empty `Trending` tab whenever current-month rankings have 0 rows, requiring an extra `"Browse global"` tap.
- **UX impact:** Breaks the PRD's 2-tap sound-placement rule (`P3-05`) on first impression and risks immediate picker abandonment.
- **Technical root cause or hypothesis:** Confirmed code path — `SoundsViewModel.kt:205` defaults to `SoundsTab.TRENDING`; `SqlDelightSoundCatalogRepository.kt:249-259` returns empty list when the current UTC month has no rows; `SoundsViewModel.kt:688-697` only falls back to starters when offline and `loadedPages == 0`.
- **Evidence & confidence:** High for defect; medium for retention lift until measured.
- **Affected modules & files:** `feature/sounds/src/commonMain/kotlin/app/memix/feature/sounds/SoundsViewModel.kt`.
- **Proposed implementation:** When initial auto-opened `TRENDING` completes online with 0 rows and `GLOBAL` has usable rows, switch cleanly to the honestly labeled `GLOBAL` tab (never relabeling Global/picks as Trending). Preserve explicit user tab selections, `SoundPickerMemory`, real monthly ranks when present, and offline starter fallback.
- **Language & architecture decision:** Pure Kotlin (`commonMain`), minimal state logic in `SoundsViewModel`.
- **Expected measurable improvement:** Restores 2-tap sound placement (`Open picker → +`) on fresh online installs even when monthly ranks are unpopulated.
- **Dependencies:** Owner approval of Decision D1.
- **Acceptance criteria:** Fresh picker with 0 trending ranks displays playable `Global` rows on open; explicit tap on `Trending` still shows empty state; populated trending ranks still open on `Trending`; offline first launch still shows 10 starters; no new strings or schema changes.
- **Verification method:** JVM ViewModel checks + manual phone check online (0 ranks and >0 ranks) & airplane mode.
- **Risk & rollback strategy:** Very low risk; single localized change in `SoundsViewModel`, trivial revert.
- **Effort estimation:** S (< 0.5 day)
- **Implementation status:** **Implemented in this branch** (`SoundsViewModel.kt`, `SoundsUiState.kt`; pending CI + phone check).
- **Owner approval requirement:** **Approved (Decision D1, 2 Jan 2027).**

### EXP-07 · Separate Template Open Failure Feedback from Drafts Toast
- **Related tickets:** `P4-05b`, `L-39`, `S2` (G5)
- **User problem:** When a ready template fails to open, the user sees `"This draft can't be opened. Update Memix, or delete it."`, which makes no sense and suggests deleting a draft that does not exist.
- **UX impact:** Confusing recovery path that erodes trust in saved work.
- **Technical root cause or hypothesis:** Confirmed code path — `App.kt:355,905,915` routed template open failures into `editorCouldntOpenCount`, which displayed `DraftsToast.CantOpen` (`feature/drafts/.../values/strings.xml:50`).
- **Evidence & confidence:** High for code defect; medium for frequency.
- **Affected modules & files:** `composeApp/src/commonMain/kotlin/app/memix/App.kt`, `feature/drafts/` (`DraftsUiState.kt`, `DraftsViewModel.kt`, `DraftsToastHost.kt`, 5-language strings).
- **Proposed implementation:** Give template open failures their own `DraftsToast.TemplateCantOpen` variant and 5-language string (`drafts_template_cant_open`) without draft-deletion advice, keeping monotonic serial delivery independent of `DraftsToast.CantOpen`; keep chat-story open/creation failures on the existing `DraftsToast.CantOpen` fallback (`isTemplate = false`, matching `main`) so they are never mislabeled as templates without adding an unapproved 5-language string.
- **Language & architecture decision:** Pure Kotlin + Compose string resources (5 languages).
- **Expected measurable improvement:** Accurate, non-destructive recovery messaging on 100% of template failures without mislabeling chat stories.
- **Dependencies:** Owner approval of Decision D2 (approved 2 Jan 2027).
- **Acceptance criteria:** Two consecutive failed template opens each show template-appropriate copy in all 5 languages; chat-story open/creation failures do not display template wording; `checkTranslations` passes; draft failures still show draft-specific toast.
- **Verification method:** `checkTranslations`, CI Android/iOS builds, manual failure check.
- **Risk & rollback strategy:** Low risk; UI copy and event routing only.
- **Effort estimation:** S (< 0.5 day)
- **Implementation status:** **Implemented in this branch** (`App.kt`, `DraftsUiState.kt`, `DraftsViewModel.kt`, `DraftsToastHost.kt`, 5 languages; CI green on `1ba0fb53`, chat-story separation refined in follow-up commit; pending manual check).
- **Owner approval requirement:** **Approved (Decision D2, 2 Jan 2027).**

### EXP-08 · Validate & Complete On-Demand Effect/Filter/Transition Tile Rendering
- **Related tickets:** `P6-02b`, PR #40
- **User problem:** Opening Effects or switching effect tabs (and opening Photo/Video Filters) queues dozens of off-screen CPU bitmap renders, delaying visible tiles and spiking CPU/heat.
- **UX impact:** Blank placeholders for ~800 ms on tab switch (desktop) and UI/playback contention while browsing looks.
- **Technical root cause or hypothesis:** Confirmed in code (`EffectTiles.kt`, `FilterThumbnails.kt:109-113`, `TransitionTiles.kt:60-63`). PR #40 (merged into `main` at `3599b5ce` on 2 Jan 2027) fixes lazy scheduling & cancellation for `EffectTiles`, reducing desktop Retro switch from `795.5 ms` → `56.7 ms` and CPU `790 ms` → `90 ms`, **but still re-downscales & `readPixels` per tile**. `FilterThumbnails` still renders ~33 filters eagerly and repeats geometry shaping per filter.
- **Evidence & confidence:** High for desktop queue waste (PR #40); **unverified on physical Android** pending `EXP-04`.
- **Affected modules & files:** `feature/video-editor/.../effects/EffectTiles.kt`, `EffectsSheet.kt`, `core/ui/.../look/FilterThumbnails.kt`, `feature/video-editor/.../transitions/TransitionTiles.kt`.
- **Proposed implementation:** (1) Complete physical Android comparison (`EXP-04`) to validate PR #40 (`3599b5ce`) on real hardware; (2) cache the downscaled 288 px base `IntArray` once per `EffectTiles` frame (`.copyOf()` per tile) to eliminate repeated `ImageBitmap` + `CanvasDrawScope` + `readPixels` work; (3) apply the same shape-once + visible-item-first pattern to `FilterThumbnails` (and `TransitionTiles` once `P6-20` un-hides transitions) if `P6-02b` traces show filter-strip contention.
- **Language & architecture decision:** Pure Kotlin/Compose (`commonMain`); no Rust needed.
- **Expected measurable improvement:** First visible row latency cut by ~80%+ on tab switch; >80% reduction in bitmap allocations during sheet browsing.
- **Dependencies:** `EXP-04` (physical baseline comparison for PR #40).
- **Acceptance criteria:** Physical Android `EffectsBenchmark` confirms faster Motion→Retro draw & lower/equal frame overrun vs `953da22`; 100% pixel parity preserved; no stale tiles on rapid tab-switch or close/reopen.
- **Verification method:** Physical Android benchmark (`EffectsBenchmark` / Perfetto) + visual parity check.
- **Risk & rollback strategy:** Low risk; isolated to preview thumbnail caches, zero impact on export/drafts; trivial revert.
- **Effort estimation:** M (1–2 days including verification)
- **Implementation status:** PR #40 merged into `main` (`3599b5ce`) on 2 Jan 2027 (physical Android validation still open); base-pixel cache & `FilterThumbnails` follow-up queued behind physical baseline.
- **Owner approval requirement:** Physical Android validation still required before closing `P6-02b`; follow-up `FilterThumbnails` work requires baseline trigger per `2027-01-01-smooth-editing.md`.

### EXP-09 · Optimize Media3 Seek Coalescing, Composited Rebuilds & Main-Clip Arming
- **Related tickets:** `P6-02b`, `P6-20`, `BUG-005`, `BUG-016`, `BUG-019`, `BUG-020`
- **User problem:** Scrubbing, trim dragging, and live color/mask/opacity drags can stall behind unthrottled seeks; composited previews take ~235 ms per edit (emulator) and ignore live drags until finger release (`BUG-016`); tapping a main clip triggers a full player rebuild.
- **UX impact:** Directly threatens the `< 100 ms` scrub and edit response PRD targets and makes editing feel sluggish.
- **Technical root cause or hypothesis:** Confirmed in `Media3PreviewSession.kt`:
  - `seekTo` (`:289`), `showTrimFrame` (`:385`), and `redrawWhenPaused` (`:370`) dispatch `player.seekTo` without chase coalescing (unlike `redrawFramingFrame` at `:490-506`).
  - `playerFor()` (`:772-782`) and `rebuildAfterSeek()` (`:296-302`) still tear down and recreate `CompositionPlayer` on every composited edit/seek (Media3 1.11.1 workaround active on 1.12.0-beta01).
  - `armClipFraming` (`:508-517`, called on every main-clip tap from `VideoEditorViewModel.kt:257`) triggers `startRebuild()`.
- **Evidence & confidence:** High for code mechanism; **device impact unmeasured** until `EXP-04` traces isolate seek/rebuild share.
- **Affected modules & files:** `engine/video/src/androidMain/kotlin/app/memix/engine/video/Media3PreviewSession.kt`, `feature/video-editor/.../VideoEditorViewModel.kt`.
- **Proposed implementation:** Triggered by `P6-02b` traces, change **one workaround at a time**: (1) add chase coalescing to `seekTo`/`showTrimFrame`/`redrawWhenPaused` (latest target wins on release); (2) avoid full player rebuild on clip selection (`armClipFraming`) until an actual drag begins or keep framing pass lightweight; (3) test on real phone whether Media3 1.12 `DefaultGlFrameProcessor` allows skipping full-player teardown on composited seeks and restoring live paused drags (`BUG-016`) without regressing `BUG-004`/`BUG-012`; (4) reuse main `Handler` (`:360`).
- **Language & architecture decision:** Android Kotlin (`Media3`); preserve single Media3 composition shared with export.
- **Expected measurable improvement:** Edit-to-frame latency from ~235 ms (emulator) toward `< 100 ms`; elimination of seek queue backlog during fast scrubs; live paused drags restored on composited drafts.
- **Dependencies:** `EXP-04` (phone traces before changing Media3 workarounds).
- **Acceptance criteria:** `< 100 ms` scrub and edit median on phone (`P6-02b`); 0 regressions across all 5 `BUG-012` cases, `BUG-004` replay, `BUG-005`, export parity, and LeakCanary.
- **Verification method:** Perfetto `Memix.editShown` + input-to-display frame traces + `BUG-012` regression matrix on real phone (including Android 10–12 when available).
- **Risk & rollback strategy:** Medium risk (Media3 1.12 beta quirks); change one workaround per commit with instant rollback if any freeze returns.
- **Effort estimation:** M (2–3 days)
- **Implementation status:** Not started; gated on `EXP-04` traces per `2027-01-01-smooth-editing.md` Step 3.
- **Owner approval requirement:** Part of approved `P6-02b` smooth-editing plan once traces isolate the cost (Decision D4).

### EXP-10 · Eliminate Timeline Per-Frame Semantics Re-Measure & Draw-Phase Allocations
- **Related ticket:** `P6-02b` (P1-05 60 FPS timeline)
- **User problem:** Dense multi-track timelines can drop frames during 60 fps playback and scrubbing due to unnecessary Compose measure passes and GC pressure.
- **UX impact:** Subtle timeline jitter and elevated battery/CPU draw during sustained editing.
- **Technical root cause or hypothesis:** Confirmed in code:
  1. `TimelineSemantics.kt:252,312-338`: non-`@Immutable` `ItemFacts` defeats skipping, and reading `state.playheadUs` inside `TrackRowSemantics`'s `Layout` measure block forces re-measurement + `Pair` list allocation across every visible item on every playback/scrub frame.
  2. `TimelinePainter.kt:775,784,811,845`: `listOfNotNull(...)` and `ColorFilter.tint(...)` allocated per frame inside draw scope.
- **Evidence & confidence:** High for code allocation/re-measure path; phone frame-time delta unmeasured until `TimelineScrollBenchmark`.
- **Affected modules & files:** `feature/video-editor/.../timeline/TimelineSemantics.kt`, `TimelinePainter.kt`.
- **Proposed implementation:** Make `ItemFacts` `@Immutable` data class; move playhead-dependent placement out of measure into `placementScope` (or only update semantics bounds when scrolled past threshold / settled, preserving TalkBack accuracy); hoist `ColorFilter.tint(...)` fields (matching existing `animationCueTint`) and replace `listOfNotNull` in `drawRetimeChip` with zero-alloc branching.
- **Language & architecture decision:** Pure Compose/Kotlin (`commonMain`).
- **Expected measurable improvement:** Near-zero per-frame allocations in timeline draw/semantics; reduced `frameDurationCpuMs` P95/P99 during playback and scrub.
- **Dependencies:** None (ideally measured against `TimelineScrollBenchmark` baseline).
- **Acceptance criteria:** Timeline maintains 60 FPS / `< 5%` janky frames on phone (`P6-02b`); TalkBack item focus, bounds, and `"Trim to playhead"` actions remain intact; Android + iOS builds green.
- **Verification method:** `TimelineScrollBenchmark` + Perfetto + TalkBack manual check.
- **Risk & rollback strategy:** Low risk; localized to two timeline UI files; easy revert.
- **Effort estimation:** S (1 day)
- **Implementation status:** **Implemented in this branch** (`TimelineSemantics.kt`, `TimelinePainter.kt`; pending CI + `TimelineScrollBenchmark`/TalkBack check).
- **Owner approval requirement:** **Approved (Decision D4, 2 Jan 2027).**

### EXP-11 · Fix Main-Thread LUT Parsing & iOS Preview Callback Thread-Safety / Scrub Coalescing
- **Related tickets:** `P6-02b`, `P7-03b`
- **User problem:** Selecting a photo filter can hitch the main thread while reading/parsing `.lut` files; on iOS, rapid scrubbing floods `AVPlayer.seekToTime` and completion callbacks mutate preview state from arbitrary threads.
- **UX impact:** Micro-freezes when tapping filters on Android/iOS; race conditions or dropped final frames on iOS scrubbing.
- **Technical root cause or hypothesis:** Confirmed in code:
  1. `AndroidImageToolRenderer.kt:38-39` and `IosImageToolRenderer.kt:47-48` call `lutOf(filterId)` **before** `withContext(cpuDispatcher)`.
  2. `IosPreviewSession.kt:277-283,583,649-652` mutates `redrawInFlight`/`redrawAgain` and calls `startPlayer()` directly inside `AVPlayer.seekToTime` completion blocks without dispatching to Main; `:219` and `:357` lack chase coalescing; `:232-242` lacks Android's `sameComposition` fast-path for effect-only edits.
- **Evidence & confidence:** High — directly observed in source.
- **Affected modules & files:** `engine/photo/.../AndroidImageToolRenderer.kt`, `IosImageToolRenderer.kt`, `engine/video/src/iosMain/.../IosPreviewSession.kt`.
- **Proposed implementation:** Move `lutOf(...)` inside `withContext(cpuDispatcher)` on both platforms; dispatch `AVPlayer.seekToTime` completion handlers onto the main coroutine dispatcher; unify `seekTo`, `redrawFrame`, `redrawWhenPaused`, and `showTrimFrame` behind a generation-guarded `chaseSeek` coalescer on iOS; keep iOS `sameComposition` fast-path conditional on Instruments (`P7-03b`).
- **Language & architecture decision:** Platform Kotlin (`androidMain`/`iosMain`) behind existing `ImageToolRenderer` and `PreviewSession` ports.
- **Expected measurable improvement:** Eliminates main-thread file I/O on filter selection; eliminates iOS preview thread-safety race and smooths iOS scrub settling.
- **Dependencies:** None for Android/shared compile; iOS runtime check requires Mac/iPhone (`P7-03b`).
- **Acceptance criteria:** Zero disk/LUT reads on Main thread; iOS framework compiles cleanly in CI; `seekToTime` state mutations confined to Main; exact frame shown on scrub release.
- **Verification method:** Code review + Android/iOS CI compile + StrictMode/Perfetto (Android) and Xcode Thread Sanitizer/Instruments (iOS `P7-03b`).
- **Risk & rollback strategy:** Low risk; preserves all contracts and output parity.
- **Effort estimation:** S (1 day)
- **Implementation status:** **Implemented in this branch** (`AndroidImageToolRenderer.kt`, `IosImageToolRenderer.kt`, `IosPreviewSession.kt`; pending CI Android/iOS compile + device verification).
- **Owner approval requirement:** **Approved (Decision D4, 2 Jan 2027).**

### EXP-12 · Verify Audible Sound-Hit Sync on Phone
- **Related ticket:** `P6-10`
- **User problem:** If meme sounds land audibly late or early relative to the visual punchline, Memix's core value proposition fails.
- **UX impact:** Creators must manually drag every sound after adding it.
- **Technical root cause or hypothesis:** Emulator preview log flagged `Sound onset ... off by` 0.6–2.7 s (`docs/qa/full-app-2026-12-30/report.md:90`). Log timestamps do not prove audible lag on real hardware; slow-attack sounds (`Sitcom laugh`, `Deep boom`, `Crickets`) may need ear verification (`2026-12-30-market-and-rules.md:80-93`).
- **Evidence & confidence:** Low confidence in audible defect until two listeners test on a real phone.
- **Affected modules & files:** `docs/qa/phase-6/`, `core/domain/.../video/AudioPeaks.kt` (only if `>= 2 of 10` sounds are off by `> 100 ms`).
- **Proposed implementation:** Place each of the 10 starter sounds on a clear visual hit, listen in preview and exported MP4 with two listeners, record table in `docs/qa/phase-6/`. Only add per-sound onset correction if the `>= 2 of 10 > 100 ms` rule triggers.
- **Language & architecture decision:** QA/research first; no speculative code change.
- **Expected measurable improvement:** Validated ≤1 frame A/V sync or targeted per-sound fix.
- **Dependencies:** `P6-01a` (real phone).
- **Acceptance criteria:** Two-listener listening table and go/no-go decision committed under `docs/qa/phase-6/`.
- **Verification method:** Manual ear test + `ffprobe` onset check on exported video.
- **Risk & rollback strategy:** No code risk.
- **Effort estimation:** S (0.5 day)
- **Implementation status:** Not started (waits for `P6-01a`).
- **Owner approval requirement:** Already approved (`P6-10`).

---

## P2 — Everyday Editing, Memory Hygiene, Accessibility & Retention

### EXP-13 · Run P6-11 + UX-06 Timed Creator Validation Study
- **Related tickets:** `P6-11`, `UX-06`, `UX-05`
- **User problem:** Everyday-editing friction hypotheses (`F-05..F-08`, `F-15..F-19`), meme speed (`< 30 s` photo meme), missing Indonesian sounds, and watermark sensitivity are unvalidated with real users.
- **UX impact:** Changing tool order or defaults without creator evidence risks hurting meme speed without improving retention.
- **Technical root cause or hypothesis:** Unvalidated product/UX hypotheses (`H1`, `H2`, `H3`).
- **Evidence & confidence:** High confidence that user testing is required; low confidence in individual `P1`/`P2` UI proposals until tested.
- **Affected modules & files:** `docs/ux/research/` (5 session sheets + 1-page synthesis).
- **Proposed implementation:** Run unassisted timed sessions with 5 Indonesian meme creators (posting ≥3×/week) comparing their usual app vs Memix across meme tasks (`P6-11`) plus the 3 everyday tasks in `UX-06` (crop+brighten+save photo, trim+title+save video, reopen+edit title later). Apply the `>= 3 of 5` stumble rule for `UX-07..UX-13`.
- **Language & architecture decision:** Research only; zero code.
- **Expected measurable improvement:** Evidence-backed decisions on tool order, naming, watermark, and Indonesian sound priorities.
- **Dependencies:** `P6-01a`, `P1-15` (first Play upload), `P6-13` flags off.
- **Acceptance criteria:** 5 session sheets + 1 summary page in `docs/ux/research/` answering: photo meme `< 30 s`? Nobody moves sound? `>= 3 of 5` want to keep Memix? Stumble counts per `UX-06` task.
- **Verification method:** Direct observation and timed recordings by owner.
- **Risk & rollback strategy:** No code risk.
- **Effort estimation:** M (owner sessions)
- **Implementation status:** Ready after `P6-01a` + first Play upload.
- **Owner approval requirement:** Already approved (`P6-11`, `UX-06`).

### EXP-14 · Fix `"Canvas"` Error Copy Mismatch, TalkBack Export Live Region, Focus Rings & Hindi Spelling
- **Related tickets:** `UX-10`, `BUG-010`, `P5-06a`
- **User problem:** Sighted users hit error messages referencing `"Canvas"` when the visible control only shows `"9:16"`; TalkBack ignores 0 dp export progress announcements; keyboard focus is invisible on effect tiles and export result preview; Hindi spells "create" inconsistently (`बनाएं` vs `बनाएँ`).
- **UX impact:** Clearer error recovery, working screen-reader export progress, WCAG 2.2 AA focus visibility, and consistent Hindi UI polish.
- **Technical root cause or hypothesis:** Confirmed in code:
  - `feature/video-editor/.../values/strings.xml:134,136,569` cite `"Canvas"`.
  - `ExportScreen.kt:314` uses `Modifier.size(0.dp)` for polite live region; `ExportScreen.kt:404` and `EffectsSheet.kt:121` lack `.focusRing(...)`.
  - `values-hi/strings.xml` mixes `बनाएं` and `बनाएँ` across 6 feature modules (`BUG-010`).
- **Evidence & confidence:** High — directly inspected in code.
- **Affected modules & files:** `feature/export/.../ExportScreen.kt`, `feature/video-editor/.../effects/EffectsSheet.kt`, `feature/video-editor/.../VideoEditorScreen.kt`, `values*/strings.xml` (5 languages for `UX-10`; 5 `values-hi` modules for `BUG-010`).
- **Proposed implementation:** Change `MilestoneAnnouncement` to hairline height (`fillMaxWidth().height(MemixStroke.strokeHairline)` matching `SoundsScreen.kt:234`); add `.focusRing(...)` before `.clip(...)` on `EffectTile` and `ExportScreen.Result`; format the visible ratio pill (`ratioLabel`) into `explain_export_shape`, `explain_export_no_shape`, and `cutout_video_main_hint` across all 5 languages; standardize Hindi `बनाएँ` → `बनाएं` (`BUG-010`).
- **Language & architecture decision:** Compose UI + string resources (`commonMain`).
- **Expected measurable improvement:** TalkBack reads export % milestones reliably; zero invisible focus traps; consistent copy across 5 languages.
- **Dependencies:** Owner approval of Decision D5 (approved 2 Jan 2027); `P5-06b` native review still checks Hindi overall.
- **Acceptance criteria:** `checkTranslations` passes; TalkBack announces 25%/50%/75% export milestones; keyboard Tab shows focus rings on effect tiles and export preview.
- **Verification method:** `checkTranslations`, CI builds, TalkBack + keyboard manual pass (`UX-05`).
- **Risk & rollback strategy:** Very low risk; UI modifier & copy edits only.
- **Effort estimation:** S (0.5 day)
- **Implementation status:** **Implemented in this branch** (`ExportScreen.kt`, `EffectsSheet.kt`, `VideoEditorScreen.kt`, 5-language `UX-10` strings, 5-module `BUG-010` Hindi unification; pending CI + manual a11y pass).
- **Owner approval requirement:** **Approved (Decision D5, 2 Jan 2027).**

### EXP-15 · Memory, Cache & Decode Hygiene (Photo Export, Segmentation, Animation & Sound Controller)
- **Related tickets:** `P6-02b`, `P2-08`, `P4-13a`, `P4-12a`, `P3-03`
- **User problem:** Peak RAM spikes on 3–4 GB Android phones during 4-panel photo exports, video background removal, animated stickers, or long sound-browsing sessions can cause OOMs or GL stutters.
- **UX impact:** Fewer crashes/stutters on lower-RAM Indonesian Android devices.
- **Technical root cause or hypothesis:** Confirmed in code:
  1. `PhotoSceneRenderer.kt:154-157` decodes `plainPathsOf(project)` at `MAX_DECODE_PX = 4096` regardless of 1080/2160 export size.
  2. `CutOutMasks.kt:42-53` performs synchronous `file.readBytes()` + decode on the Media3 GL thread on LRU miss.
  3. `VideoFrameDecoder.kt:58-64,109,131` + `PersonVideoCutter.kt:74,83` allocates a new `IntArray` + `Bitmap` per frame and YUV-converts skipped 60 fps / already-cached frames.
  4. `GifFrames.kt:98-99` allocates two `IntArray`s per row on interlaced GIFs; `WebpFrames.kt:55,64,88` decodes without `inBitmap` reuse.
  5. `SoundPreviewController.kt:45,85,143,291` (`waveforms`, `mineIdByPath`) and `SceneBitmaps.kt:82` (`masks`) lack eviction bounds.
- **Evidence & confidence:** High for code allocation/I-O patterns; real-phone OOM/jank impact unmeasured until `P6-01b` (3–4 GB phone) & `P6-02b`.
- **Affected modules & files:** `engine/photo/.../PhotoSceneRenderer.kt`, `engine/video/.../CutOutMasks.kt`, `engine/segmentation/.../VideoFrameDecoder.kt`, `PersonVideoCutter.kt`, `engine/animation/.../GifFrames.kt`, `WebpFrames.kt`, `feature/sounds/.../SoundPreviewController.kt`, `feature/photo-editor/.../SceneBitmaps.kt`.
- **Proposed implementation:** Scale `plainPathsOf` decode target to export dimensions; add off-GL prefetch window to `CutOutMaskReader`; reuse `Bitmap`/`IntArray` in `VideoFrameDecoder` and check `index <= lastIndex || files.has(index)` before YUV conversion; hoist interlaced GIF lookup arrays and enable `inBitmap` reuse in `WebpFrames`; cap `SoundPreviewController.waveforms` (LRU) and prune `SceneBitmaps.masks` via `letGoOfFilesLeftOut`.
- **Language & architecture decision:** Pure Kotlin across existing engine/feature modules; avoids Rust/FFI complexity and binary-size growth.
- **Expected measurable improvement:** Lower peak PSS/native heap on 4-panel photo exports and video segmentation; reduced GL stalls during cut-out/sticker playback.
- **Dependencies:** Measure on 3–4 GB phone during `P6-01b` / `P6-02b`.
- **Acceptance criteria:** `dumpsys meminfo` shows bounded PSS across 5 editor cycles and 4-panel exports; 0 visual/export parity regressions; existing animation/segmentation harnesses stay green.
- **Verification method:** `dumpsys meminfo` + LeakCanary + Perfetto on 3–4 GB phone + existing reference renders.
- **Risk & rollback strategy:** Low-to-medium risk (pixel buffer reuse requires careful lifecycle checks); split into small, independent PRs per module.
- **Effort estimation:** M (2–3 days total across small sub-PRs)
- **Implementation status:** Not started; queue after `P6-02b` baseline.
- **Owner approval requirement:** Fits under `P6-02b` / `P6-01b` when triggered by device measurements.

### EXP-16 · Evidence-Gated Everyday UX Proposals (`UX-07..UX-09`, `UX-11..UX-22`)
- **Related tickets:** `UX-07`, `UX-08`, `UX-09`, `UX-11`, `UX-12`, `UX-13`, `UX-14..UX-22` (F-05..F-19)
- **User problem:** Everyday users may struggle to spot `Crop`/`Edit photo` off the first 5 photo tools, miss `"Trim"` wording, get surprised by 9:16 video default / 1080 px photo cap / 3 s captions / thumbnail button above share row, or want draft storage sizes.
- **UX impact:** Potential retention lift for returning everyday editors if confirmed by real creators.
- **Technical root cause or hypothesis:** **Unvalidated hypotheses** (`H1`/`H2`/`H3`).
- **Evidence & confidence:** Low-to-medium — code behavior confirmed, user harm unverified.
- **Affected modules & files:** `PhotoEditorScreen.kt`, `EditorToolBar.kt`, `ExportScreen.kt`, `SoundsScreen.kt`, `SoundsBlocks.kt`, `PhotoExportCatalog.kt`, `CreateVideoProjectUseCase.kt` (note: `UX-15` Original video ratio requires `schemaVersion` bump + migration).
- **Proposed implementation:** Hold all items until `EXP-13` (`P6-11` + `UX-06`) completes. Promote only items where `>= 3 of 5` creators stumble, starting with zero-schema changes (`UX-07` photo toolbar order, `UX-08` "Color" wording, `UX-09` "Trim" label, `UX-11` hide CC0 code, `UX-12` share row above thumbnail, `UX-13` clarify `+` Use flow).
- **Language & architecture decision:** Compose UI + 5-language strings (`UX-15` needs KMP model migration if ever approved).
- **Expected measurable improvement:** Reduced wrong taps and faster everyday crop/trim/share completion for confirmed stumble points.
- **Dependencies:** `EXP-13` (`P6-11` + `UX-06`) evidence + UI specs + owner approval.
- **Acceptance criteria:** Per-item UX spec, 5 languages, 48 dp targets, WCAG AA, 200% text, reduced motion, and before/after task verification.
- **Verification method:** Follow-up usability check + closed-test analytics (`P6-16`).
- **Risk & rollback strategy:** Reordering meme-first toolbars without evidence risks slowing meme creation; gated on `>= 3 of 5` rule.
- **Effort estimation:** S per P1 copy/order item; M for `UX-15`/`UX-16`/`UX-17`/`UX-22`.
- **Implementation status:** Proposed / held for `P6-11` + `UX-06`.
- **Owner approval requirement:** **Yes (Decision D5)** — requires owner approval after `P6-11` evidence.

---

## P3 — Experimental Architecture & Post-Beta Opportunities (Strictly Conditional)

### EXP-17 · Selective All-Intra Preview Proxies & Adaptive Interactive Resolution
- **Related tickets:** `P6-02b` (post-closed-test conditional experiment in `2027-01-01-smooth-editing.md`)
- **User problem:** High-resolution (4K60) or sparse-keyframe clips may still miss `< 100 ms` scrub latency on mid-range Android devices even after Kotlin seek coalescing and Media3 1.12 optimization.
- **UX impact:** Sluggish scrubbing on long-GOP camera clips.
- **Technical root cause or hypothesis:** Hardware decoder GOP seek latency on sparse-keyframe sources; GPU fragment fill cost at 1080p/4K interactive drag.
- **Evidence & confidence:** Low — completely unmeasured on target hardware yet.
- **Affected modules & files:** `engine/video/src/androidMain/.../copies/CopyMaker.kt`, `Media3PreviewSession.kt`.
- **Proposed implementation:** Only if `EXP-09` still misses `< 100 ms` on real phones: (a) test reduced interactive render resolution during drag (restoring full detail on pause, zero export impact); (b) test disposable background all-intra proxy range reuse via `CopyMaker` stored in evictable backup-excluded cache, yielding to playback/recording/export.
- **Language & architecture decision:** Android Media3 / `MediaCodec` (`CopyMaker` reuse); project model and export remain completely independent of cache.
- **Expected measurable improvement:** `< 100 ms` scrub latency on sparse-keyframe / high-res clips without delaying editor open.
- **Dependencies:** Closed test complete + `EXP-09` phone traces proving simpler fixes insufficient + scoped implementation brief.
- **Acceptance criteria:** Verified end-to-end gain surviving cold import, sustained editing, thermal, low-storage fallback, cache deletion, and preview/export parity checks (`2027-01-01-smooth-editing.md`).
- **Verification method:** Same-device baseline vs candidate Perfetto traces (1080p30, sparse-keyframe, 6-track, 4K60).
- **Risk & rollback strategy:** High complexity/storage/thermal risk; revert immediately if cold-start cost, heat, or export parity regresses.
- **Effort estimation:** L (4–5 days)
- **Implementation status:** Conditional experiment (not authorized yet).
- **Owner approval requirement:** **Yes** — requires measured trigger + explicit owner approval after closed test.

### EXP-18 · Narrow Swift (iOS) or Rust/GL Compute Evaluation
- **Related tickets:** `P7-02b..P7-06b`, `2027-01-01-smooth-editing.md`
- **User problem:** Persistent iOS timeline/gesture jank or CPU-bound photo/mask processing that survives Kotlin/Compose optimization.
- **UX impact:** Smooth parity between Android and iPhone editors.
- **Technical root cause or hypothesis:** Unmeasured — **no evidence currently justifies Swift UI replacement or Rust FFI**.
- **Evidence & confidence:** Low — iOS has not been profiled with Xcode Instruments on a physical iPhone (`P7-02b..P7-06b`); Android has no physical baseline (`P6-02b`).
- **Affected modules & files:** Candidate boundaries only: `iosApp/` / `:engine:video` (`iosMain`) for Swift; `:engine:photo` (AGSL/GL shader before Rust) or `:engine:segmentation` if proven.
- **Proposed implementation:** Only after optimized Compose/Kotlin measurements on real devices prove a persistent bottleneck: run a scoped spike comparing optimized Compose/Kotlin vs the narrow alternative on identical media, including JNI/FFI copy cost, binary size vs 50 MB cap, build time, accessibility, and maintenance.
- **Language & architecture decision:** Compose + Kotlin default; narrow Swift or Rust requires explicit written justification and rollback plan.
- **Expected measurable improvement:** Close specific measured budget miss that Kotlin/Compose could not meet.
- **Dependencies:** `P6-02b` (Android) and `P7-02b..P7-06b` (iPhone Instruments) baselines + `EXP-08..EXP-11` completed first.
- **Acceptance criteria:** Clear end-to-end gain on target device, binary size `< 50 MB`, full GPL-3.0 / dependency license compliance, zero business logic outside KMP.
- **Verification method:** Same-device Xcode Instruments / Perfetto A/B comparison.
- **Risk & rollback strategy:** High maintenance/toolchain risk; retain Compose/Kotlin if results are equivalent.
- **Effort estimation:** L (spike + evaluation)
- **Implementation status:** Deferred / no trigger met.
- **Owner approval requirement:** **Yes** — explicit owner approval required before introducing any new language/SDK/dependency.
