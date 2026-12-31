# Memix — project brief for Claude Code

Memix ("Memix: Meme Video & Photo" on the stores) is a meme maker with **two separate editors** (video and photo), a large **licensed, regional meme-sound library**, and meme templates. Kotlin Multiplatform + Compose Multiplatform, **Android first** (launch ≈ 7 Mar 2027), iOS later from the same code (≈ 2 May 2027). Solo developer working with Claude. Ads-only monetization, no account needed to make memes (posting to the hub and sharing a template ask for a Google sign-in, L-76), everything renders on the phone.

## Read before you write code

| Need | File |
| --- | --- |
| What we're building and why, scope, rules, metrics | `docs/PRD.md` |
| Modules, data model, engine interfaces, backend schema, CI | `docs/TECHNICAL_DESIGN.md` |
| What to build next, acceptance criteria, sizes, dependencies | `docs/TICKETS.md` |
| Colors, type, spacing, components, Compose mapping | `docs/DESIGN_SYSTEM.md` + `design/tokens.json` |
| What each screen looks like | `design/screens/*.dc.html` (open in a browser) |
| Where things stand, ticket statuses, decisions | `docs/pm/STATUS.md`, `docs/pm/decision-log.md` |
| Screen spec for a UI ticket | `docs/ux/specs/` |
| Bugs and QA results | `docs/qa/` |

**The repo files are the source of truth** (owner, 8 Oct 2026). The Claude Docs and design artifacts linked at the top of some docs are the original plan, kept for reference only; don't sync changes back to them. If code and docs disagree, stop and ask — don't silently pick one. When behavior, a module or a command changes, update the docs in the same ticket commit, including any skill or agent file that names it (grep `.claude/` for the old name).

## Stack (pin latest stable in `gradle/libs.versions.toml` on project creation)

- Kotlin Multiplatform, Compose Multiplatform (shared UI), Gradle version catalog.
- Clean architecture + MVVM: one `StateFlow<UiState>` per ViewModel, `Intent`/event in, one-way data flow. Coroutines + Flow.
- Koin (DI), Multiplatform Navigation Compose, lifecycle ViewModel, kotlinx.serialization, Ktor + supabase-kt (postgrest-kt), SQLDelight, multiplatform-settings, Coil 3.
- Video: **Media3** (Transformer, Composition, CompositionPlayer, GL effects) on Android; **AVFoundation** (AVMutableComposition, custom Metal/Core Image compositor, AVAssetWriter) on iOS — both behind `VideoEngine`.
- Background removal behind `Segmenter`: ML Kit Subject Segmentation (photo, beta) + MediaPipe Image Segmenter VIDEO mode (people in video) on Android; Vision `VNGenerateForegroundInstanceMaskRequest` (iOS 17+) and `VNGeneratePersonSegmentationRequest` + `VNSequenceRequestHandler` on iOS.
- Speech to text (auto captions, L-56) behind `SpeechWriter`, always on the phone: the on-device `SpeechRecognizer` on Android; `SFSpeechRecognizer` with on-device required on iOS.
- Backend: Supabase (Postgres catalog + RLS, dashboard as CMS) + Cloudflare R2 (all media files, zero egress). Firebase Crashlytics, Analytics, Remote Config. AdMob + UMP consent.

## Architecture rules (enforced in review)

1. `:core:model` and `:core:domain` are pure `commonMain` — no Android/iOS imports, no Ktor/SQLDelight types.
2. Features (`:feature:*`) call **use cases only**. Never a repository, engine or SDK directly.
3. Platform code lives only in `androidMain` / `iosMain` of `:engine:*` and `:platform:services`, behind interfaces declared in `:core:domain`, plus the composition root (`:androidApp`, `:composeApp`) for app entry and wiring (for example creating the SQLDelight driver and debug hand-check hooks). No feature logic in the composition root.
4. Time is **microseconds (`Long`)** everywhere in the project model. Clips are positioned by time, never by index.
5. Effects, filters and transitions are **declarative specs** (id + params) in `:core:model`; each engine renders the same spec. Every new spec gets a reference render in `docs/qa/references/`.
6. `Project` is immutable; every edit returns a new `Project` (undo keeps 100). Autosave 500 ms after the last change. Bump `schemaVersion` + add a migration for any persisted shape change, and check by opening an old draft.
7. The iOS framework must compile on every push to a phase branch and every PR, even before iOS work starts (keeps Android-only APIs out of shared code).

## Design rules (v2 — "neutral chrome, one blue")

- Dark only. Neutral, untinted grays: canvas `#111111`, surface `#1B1B1B`, surface-raised `#2C2C2C`, hairline `#393939`; preview stage `#000000`.
- **One accent:** primary sky blue `#2BB3F3` (text on it `#111111`) for the one main action per screen, the global Create button, the active tool, links, progress, and anything that is a meme sound.
- **Selection is white** `#FFFFFF`: selected clip/layer outline, trim handles, playhead, selected chip.
- Track colors: video `#3D3D3D`, text `#E78E40`, sticker `#D8AE31`, meme sound `#2BB3F3`, audio `#3DAE79`, effect `#AA84EB`; labels on them `#111111`.
- No outlines around shapes, no hard/offset shadows, no gradients. Depth by value steps. Only sheets/menus get a soft shadow.
- **Never hardcode** a color, size, radius or font in a screen: use `MemixTheme` tokens. Missing token → add it to `design/tokens.json` + `docs/DESIGN_SYSTEM.md` + the Kotlin token object first.
- The v1 palette (yellow `#FFE14D`, pink `#FF4FA3`, black outlines, hard shadows) is rejected. Don't reintroduce it.
- Fonts: Anton (wordmark, Home hero, entry cards, meme captions), Space Grotesk (UI), Space Mono (timecodes). All OFL, bundled.
- Copy: sentence case, verb first, "you/your", no emoji in chrome. Every user-facing string is a resource in **en, id, es, pt, hi**.

## Hard "don'ts"

- No FFmpeg / FFmpegKit or any GPL/LGPL library inside the app (desktop content scripts may use ffmpeg). Memix's own code is GPL-3.0 (`LICENSE`; owner, 31 Dec 2026) with added permissions for Google's SDKs and app stores (`GPL-EXCEPTION.md`: a new closed library needs a line there); that doesn't open the door to other people's GPL code, which the app stores and the closed Google SDKs (ML Kit, AdMob, Firebase) would clash with.
- No secrets or account config in the repo. Every credential, where it lives and how CI gets it: `docs/CREDENTIALS.md`. Secrets live in `.env` (template `.env.example`), `local.properties` and CI secrets. The app ships only the Supabase publishable key (RLS: read active rows, insert `reports`). Turn on the secret check once per clone: `git config core.hooksPath .githooks`.
- No pull request without a security review. `.claude/hooks/pr_security_gate.py` (registered in `.claude/settings.json`) blocks every pull request until `scripts/check-secrets.sh` is clean for the files and every commit since `main`, the branch is pushed, and the `security-reviewer` agent passed that exact commit. The repo is public, so a key deleted in a later commit is still exposed: rotate it first.
- No catalog content without a recorded license (`source_url`, `license_type`, `license_proof`, `credit`; for a community sound, template or sticker the proof is the sharing statement its sender agreed to). No YouTube rips.
- No ads inside the editors or during export; interstitial max 1 per 3 exports and never on the first; rewarded ad removes the watermark for one export; no banners.
- No ML Kit **GenAI** tool (speech recognition, text to speech, summaries and the rest): its terms forbid apps that people under 18 are likely to use, and Memix is for 16 and older, so also for people of 16 and 17. Subject Segmentation and Translate follow other terms and may stay.
- No uploads of user media, no cloud rendering in v1, and **no accounts, with one exception** (owner, 31 Dec 2026, L-76): posting a meme to the hub and sharing a template need a Google sign-in, with the year of birth asked first. The server keeps which account sent what (`sent_log`, secret key only). Others see only the username and photo the person chose for the hub (L-77), never anything of the Google account. Never put a login in front of anything else, and never say that Google checks the age: it doesn't. **Four exceptions for uploads** (owner, 27 and 30 Dec 2026): a sound the user chooses to share with the community, with its name and picture (L-22), a meme the user chooses to share as a template (L-27: a photo without its words; of a video only the recipe, never the video), a sticker the user chooses to share, with its name (L-33), and a photo or video meme (at most 30 seconds) the user chooses to post to the meme hub, with reactions and comments on it (L-73 to L-75; switched off until the owner opens a country), next to the username and photo they chose (L-77). Nobody sees a sound, template, sticker, meme, username, photo or written comment before the owner approves it; reactions and the ready-made replies show at once. **All four are off in the first release** (owner, 30 Dec 2026): the flags `community_sharing` and `meme_hub` in the database, off by default and checked by the server (`docs/runbooks/community-flags.md`). The code stays. They go through the `submit-sound`, `submit-template`, `submit-sticker`, `hub` and `account` Edge Functions only; the app never gets write access to a table or a bucket.

## Team

Seven agents in `.claude/agents/`: five role agents, the `memix-ux-researcher` and the `security-reviewer`. The main session orchestrates them with the `ticket-workflow` skill.

| Agent | Owns | May edit |
| --- | --- | --- |
| `product-manager` | Goals, PRD, tickets, status board, ready checks, ticket and phase verdicts, proposals, `/retro` | `docs/PRD.md`, `docs/TICKETS.md`, `docs/pm/` (hook-enforced) |
| `ux-designer` | UX research, screen specs, design system and tokens, copy, design reviews | `design/`, `docs/DESIGN_SYSTEM.md`, `docs/ux/` (hook-enforced) |
| `memix-ux-researcher` | UX audits, competitor workflow benchmarks, the UX backlog and proposed principles; findings only, no specs or designs | `docs/ux/UX_AUDIT.md`, `COMPETITOR_BENCHMARK.md`, `UX_BACKLOG.md`, `DESIGN_PRINCIPLES.md` and `research/` in `docs/ux/` (hook-enforced) |
| `principal-mobile-engineer` | All app code, architecture, performance, code review of every Kotlin change | app modules, Gradle, CI |
| `backend-engineer` | Supabase, R2, content scripts, remote data layer, cost and security | `supabase/`, `scripts/`, `:core:data` remote |
| `qa-engineer` | Manual QA at the end of every phase: design + result, bugs, phase verdict | `docs/qa/` (hook-enforced) |
| `security-reviewer` | Scans every commit a pull request would add for credentials, keys and files that must stay local; PASS or BLOCK per pushed commit | Its verdict in `.git/` and its memory (hook-enforced); never code |

- **Authority:** the PM proposes scope, priority and date changes; **the owner decides**. Nobody changes scope silently.
- **Asking the owner to decide** (owner, 8 Oct 2026): for each decision give the **problem** (what's wrong or missing, in plain words), the **considerations** (what each option costs and gives: time, money, risk, user impact), and the **suggested fixes** as lettered options with one recommendation. Keep the language simple; the owner answers in short form ("1A, 2B").
- **Branches and PRs:** one branch per phase (`phase-<n>`), one PR per phase, opened only when the phase is done. Tickets are commits on the phase branch. **Exception for Phases 3 to 7** (owner, 22 Dec 2026, option A of `docs/pm/proposals/2026-12-22-phase-3-to-7-pull-request.md`): they were built on one branch, `claude/friendly-brown-km8lwu`, so they land as **one PR per launch scope**, cut from the same history with no rewrite. PR 1 (Android launch: Phases 3 to 6) is opened from `phase-6`, a branch pointer at `9bf17bf` (the last Phase 6 commit), after the Phase 6 gate. PR 2 (iOS: Phase 7) is opened from `claude/friendly-brown-km8lwu` after the Phase 7 gate. A fix to Phase 3 to 6 code found before PR 1 merges is committed on `phase-6`, then merged forward into `claude/friendly-brown-km8lwu` with a merge commit (never a rebase or cherry-pick). Phase 7 work stays on `claude/friendly-brown-km8lwu` only. **Superseded 23 Dec 2026 (owner):** "merge all code all branch into main right now": Phases 3 to 7 were merged into `main` in one PR, before the device pass, the QA re-test and the phase gates. The owner checks on `main`; any fix from those checks goes on a new branch from `main` with its own PR (security review first, as always).
- **Per ticket:** PM ready check → designer spec (UI tickets) → engineer builds and checks by hand → principal code review → designer review (UI) → PM ticket check → commit on the phase branch (`<ID>: <ticket name>`, handoff in the commit message) and push.
- **One builder at a time** (owner, 8 Oct 2026, to stay inside usage limits): only one agent builds code at once; small helpers (ready checks, reviews, research) may run alongside. Builders write their handoff file early and update it as they go.
- **End of phase:** QA manual pass (emulator via adb + a short device checklist for the owner; cloud sessions have no emulator, so QA runs in Claude Code on the owner's Mac with the Android Studio emulator) → fixes → QA re-test → PM phase gate → `/retro` → internal-testing build (the owner builds, signs and uploads it by hand; owner, 21 Oct 2026) → `security-reviewer` PASS on the pushed head → one PR from `phase-<n>` to `main` (Phases 3 to 7: the two launch-scope PRs above). The owner merges.
- **Improving the team:** at every phase gate the PM runs `/retro` and proposes exact edits to agents, skills or rules. The owner approves; applied changes are logged in `.claude/agents/CHANGELOG.md`. Each agent keeps lessons in `.claude/agent-memory/<agent>/MEMORY.md`.

## Quality without automated tests

- The project has **no automated tests**: no unit, UI, screenshot or golden-frame tests. Don't write them or ask for them. **One exception** (owner, 30 Dec 2026, P6-15): two checks in CI, that old drafts still open and that random edits with undo leave a valid draft. Nothing beyond these two.
- Every push to a phase branch and every PR builds Android, runs lint, compiles the iOS framework, builds the `iosApp` target for the simulator (`xcodebuild`, unsigned, with no Firebase plist and no real AdMob ids: the Swift wrapper around Firebase, Google Mobile Ads and UMP and the Swift package graph compile) and compiles the Core Image kernels of the iOS compositor in CI (`ci/check-kernels.swift`: a syntax check of `engine/video/kernels/*.cikernel` by Core Image itself, nothing is rendered or compared).
- Every ticket is run by hand on an emulator or phone. The ticket's commit message lists what was checked and measured; screenshots of UI states go in `docs/ux/reviews/<ID>/`.
- The `:baselineprofile` module (P6-02a) is a PM-approved profiling tool: it records the Baseline Profile and prints benchmark numbers on a device, has no assertions and is not a test suite.
- New effects get a reference render in `docs/qa/references/` for visual comparison and iOS parity.
- **Definition of done:**
  - CI green
  - "Done when" checked by hand
  - tokens only
  - strings in en, id, es, pt, hi, and `./gradlew checkTranslations` passes (it also runs inside `lint` and every build)
  - PRD analytics events fire
  - code review and design review passed
  - docs updated
- Verify current library APIs against official docs when a ticket starts (Media3, ML Kit, MediaPipe and Compose MP move fast). Don't trust memory for class names or versions.

## Commands

Run from the repo root. The Gradle daemon runs on JDK 21 (`gradle/gradle-daemon-jvm.properties`; Gradle finds or downloads it, and CI sets up Temurin 21); app bytecode still targets JVM 17. `local.properties` (not committed) holds `sdk.dir`.

```bash
./gradlew :androidApp:assembleDebug                       # Android debug build
./gradlew lint                                            # Android lint; covers the KMP library modules through checkDependencies
./gradlew :core:data:testAndroidHostTest                  # the two automatic checks (P6-15): old drafts still open, random edits leave a valid draft; under a minute, no phone; a new draft format writes its own sample there: commit it
./gradlew checkTranslations                               # missing, untranslated or broken-format strings in id, es, pt, hi (also runs before every preBuild and lint)
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64 # iOS framework compiles (needs macOS)
./gradlew :engine:video:compileIosMainKotlinMetadata   # fast iOS-source type-check against the Apple bindings; works on Linux in seconds; for quick checks while writing
./gradlew :composeApp:compileKotlinIosSimulatorArm64     # real iOS compile of every module; works on Linux in about a minute; run it before every push that touches shared or iOS code: it finds errors the type-check above misses (the framework link still needs macOS or CI)
./gradlew :androidApp:installDebug                        # install on the running emulator/phone for hand checks
./gradlew :androidApp:installBenchmark                    # release code (R8-minified) signed with the debug key, for fps, cold-start and device checks (never uploaded)
./gradlew :androidApp:generateBaselineProfile             # on the Mac with a phone: records the Baseline Profile (P6-02) into androidApp/src/main/generated/baselineProfiles/
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest  # on the Mac with a phone: startup, editor-open and timeline-scroll macrobenchmarks (they print numbers, assert nothing)
./gradlew :androidApp:bundleRelease -Pmemix.mappingUpload=none -Pmemix.catalogConfig=none -Pmemix.adsConfig=none  # unsigned release bundle: runs R8 as CI does (the catalog flag skips the release check for memix.supabase.* in local.properties, the ads flag the one for memix.admob.appId and forces Google's test ids into the bundle); the owner signs and uploads from Android Studio (see the play-release skill)
xcodebuild -project iosApp/iosApp.xcodeproj -target iosApp -sdk iphonesimulator -arch arm64 SYMROOT="$PWD/iosApp/build" build  # iOS app for the simulator
```

Since AGP 9, the Android app is its own module (`:androidApp`); `:composeApp` is the shared KMP module that builds the `ComposeApp` framework for `iosApp/`. Shared Gradle setup lives in `build-logic/` (`memix.kmp.library`, `memix.kmp.compose`).

The first iOS link after adding a library takes up to 15 minutes while Kotlin/Native builds its caches; later links take under a minute. After the JDK changes, or on a "spawn helper" error, run `./gradlew --stop`.

## Current phase

**Launch plan (owner, 30 Dec 2026): no new feature, tool or hub code until the closed test has run.** What to do next, in order: "Approved 30 Dec 2026" under Phase 6 in `docs/TICKETS.md`, starting with P6-01a, the first hour on a real phone. Why: `docs/pm/proposals/2026-12-30-strategy-and-launch-plan.md`. The rest of this section is how the code got here.

P7 · iOS: started 17 Dec 2026 on `claude/friendly-brown-km8lwu`, on top of the unmerged Phases 3 to 6. Every P7 ticket is split into an "a" half written here (accepted only when CI's iOS framework compile is green on this branch) and a "b" half on the owner's Mac and iPhone; P7-01 (Apple Developer enrollment) is the owner's. As of 22 Dec 2026 every "a" half is written and provisionally accepted (P7-02a, 03a, 03c, 04a1a, 04a1b, 04a2a, 04a2b, 05a, 06a, 07a, 08a1, 08a2, 09a, 10a), with CI green including the iOS app build; what remains is the owner's Mac and iPhone "b" halves (device checks on the End-of-build list in `docs/pm/STATUS.md`), the QA re-test, the PM phase gate, `/retro`, and the phase gates. On 23 Dec 2026 the owner had Phases 3 to 7 merged into `main` in one PR before the device pass (see Branches and PRs); the device checks now run on `main`. Phase 6: every buildable ticket built as a provisional accept (P6-02a, 03a, 04a, 05a, 07a, P6-08 app icon, P6-09 intake content rule); the "b" halves, P6-01 and P6-06 are the owner's. Phase 5: every buildable ticket built as a provisional accept (P5-01 to P5-05, P5-06a, P5-07, L-10); P5-06b (paid native reviewers) and P5-08 (closed test from about 25 Jan) are the owner's. Phase 4: every buildable ticket a provisional accept; P4-03a blend modes deferred to the owner (route B or C plus a device spike); P4-15b owner-gated (licensed content; the loader is ready). Phase 6 tickets are split into an "a" half built here and a "b" half for the owner or a device. Owner, 15 Dec: when an agent hits a usage limit, schedule a check-in just after the reset and resume it without waiting to be asked. Owner, 17 Dec: for every question or validation, take the best recommendation and apply it without asking, and log it for review; CI now runs on every push to this branch (decision 1A), so the iOS framework compiles while Phase 7 is written. Owner, 17 Nov: build the code and features of every remaining phase (4, 5, 6, 7) back to back in the Phase 2/3 working mode, with local build green per ticket (`:androidApp:assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`), each ticket a provisional accept, and delegated decisions taken as recommended and logged for owner review in `docs/pm/STATUS.md`. All manual testing, device checks, the owner's live steps (Supabase migrations and uploads, Remote Config) and owner-gated content, including the Phase 1–3 debts, are collected in the "End-of-build QA and approval list" in `docs/pm/STATUS.md`; the owner approves them at the end. The combined Phase 1+2 QA on `main` runs separately in the owner's other session. iOS (Phase 7) code is written here but links only on the owner's Mac or in CI. Keep this line updated as phases advance.

## Open items that affect code

Settled by the owner on 8 Oct 2026 (decision log):
- Video background removal is **people only** in v1.
- Watermark: small "Memix" text, **top-left**, 3% margin.
- Media files live in **Supabase Storage for now** and move to Cloudflare R2 before launch. Read the media base URL from Remote Config (`media_base_url`), never hardcode it, so the move needs no app change.
- Performance bar: **no visible lag and no memory leaks, on Android and iOS**. There is no named reference phone; the numbers in the tickets (30 fps preview, 60 fps timeline, 100 ms edits, export time) are measured on the owner's own phone.
- Hindi uses a Devanagari display font (the designer picks an OFL face, e.g. Teko) where Anton has no glyphs.

Settled by the owner on 14 Oct 2026:
- Trending lists: Indonesia at launch (30 Dec 2026), then United States, India, Brazil, Mexico, one per app language. More can be added later without an app change.
- The owner listens to the 10 starter sounds at phase-end QA, in the app; P1-08 doesn't wait for it.
- P1-08 (meme sounds) is built before P1-16 (add media and replace).

Settled by the owner on 21 Oct 2026:
- Play release (P1-15): the owner sets up signing and the Play Console and uploads builds by hand. No upload key, keystore or service account goes into the repo or CI.
- Background image behind clips: one Phase 2 ticket for both editors. Crop, rotate and flip a clip (plus per-clip Fit or Fill): a new Phase 4 ticket.
- Analytics: an optional `value` on the canvas `tool_use` events (ratio or `custom`, `fit`/`fill`, `blur`/`color`), and a new `export_cancel` event.
- P1-12: a simple Share button (system share sheet) on the result screen; notification permission is asked once, at the first tap on "Export video".

Settled by the owner on 22 Oct 2026 ("use your recommendation"):
- Watermark top margin: built at 3% (separate top/left constants); the owner posts one private test to TikTok and Reels at phase-end QA and decides then (moving it is one constant).
- Agents run on a model outside the weekly Opus allowance (Sonnet) from now on, to keep the weekly limit free.

Settled by the owner on 30 Dec 2026 (strategy review, option A on all seven):
- The app opens in Indonesia first, then one country at a time. All five languages stay complete.
- Launch content: 100 sounds (at least 40 Indonesian, 20 of them our own recordings) and 47 templates; 500 sounds by month 6.
- Off or hidden in the first release: the meme hub, community sharing, the picture search (L-35), and every tool that hasn't passed on a phone (P6-14; hidden, never deleted).
- No strong swearing in our own sounds in the first release.
- The launch dates move; the owner sets new ones after P6-01a.

Settled by the owner on 31 Dec 2026 (UX audit, `docs/ux/UX_BACKLOG.md`; tickets P6-19 to P6-21):
- Memix stays meme-first; simple everyday edits must work well, and no tool is added only for them.
- A photo alone without a format: the canvas takes the crop's shape. Anything else on it: the canvas stays.
- Layers and transitions are hidden in the closed test unless the Media3 beta passes on the owner's phone (BUG-012).
- Recent drafts show on Home also while the hub is closed.

Settled by the owner on 31 Dec 2026:
- **Memix is for 16 and older**, the whole app, in every note, policy and store form. The owner sets the age in the stores when publishing. No age question for the whole app; the one before the first reaction, comment, post or shared template stays (it opens in the year somebody turns 17: with only a year known, that is when everyone is 16).
- In the hub a signed-in person is seen by a username and, if they want, a photo they choose (L-77); the owner looks at both first. An exception to "no new hub code", like the sign-in; no followers, messages or profile pages come with it.

Still open:
- WhatsApp sticker-pack spec must be checked at P2-09.

## Skills in this repo (`.claude/skills/`)

- **Workflow:** `ticket-workflow`, `product-acceptance`, `retro`, `play-release` (manual: `/play-release`)
- **Engineering:** `memix-architecture`, `code-standards`, `mobile-performance`, `new-feature`, `android-media-engine`, `media-effect`, `background-removal`, `ios-port`
- **Design:** `ux-research`, `screen-spec`, `design-tokens`
- **Backend:** `supabase-change`, `content-intake`
- **QA:** `qa-verification`

Three outside skill plugins are also turned on for everyone who opens the repo (`.claude/settings.json`; security-checked and added 23 Dec 2026, owner's request). Each is pinned to the exact commit that was checked, so an update by its author changes nothing here; read the new version before moving a pin:

- **Ponytail** (5.4.0): the least code that works. It asks for a small test with new logic; this project has no automated tests, so skip that part.
- **Unslop**: spots generic AI design and wording.
- **Impeccable** (4.13.20): design audit and polish. It reads `PRODUCT.md`, a short map of the PRD; telemetry is off (`.impeccable/config.json` and `DO_NOT_TRACK`).

This file, `docs/DESIGN_SYSTEM.md` and `design/tokens.json` win over anything these plugins suggest: they refine the look, they don't replace it.
