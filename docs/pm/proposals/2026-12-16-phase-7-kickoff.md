# Phase 7 kickoff: iOS ready checks, splits, order, owner decisions

**Date:** 16 Dec 2026 · **Author:** PM · **Status:** **Applied 17 Dec** under the owner's standing instruction ("always use your recommendation"): decisions 1A to 4A taken, splits and order in TICKETS. Was: **Proposed.** The splits and order apply by delegation when the coordinator starts Phase 7. Decisions 1 to 4 are the owner's: they involve money, accounts or a change to the 17 Nov working mode. TICKETS gets the split rows when the coordinator says "apply".

Context: Phases 4 to 6 have every buildable half built as provisional accepts. Phase 7 is planned 8 Mar to 2 May 2027 (iOS launch about 2 May). The owner's 17 Nov mode says iOS code is written here and links only on the owner's Mac or in CI.

## What exists today

- `iosApp/` (Xcode project, `iOSApp.swift`) hosts the shared `ComposeApp` framework.
- 26 `*.ios.kt` files hold stubs with `TODO(P7-xx)` markers:
  - P7-02: 3
  - P7-03: 5
  - P7-04: 7
  - P7-05: 12
  - P7-06: 1
  - P7-07: 2
  - P7-08: 17
  - P7-09: 9
  - P7-10: 1
- **The iOS framework has not compiled since this branch began.** CI only runs on `main`, `phase-*` and `claude/phase-*`, so `claude/friendly-brown-km8lwu` never triggered it. The owner's mode also put CI off until the PR. Architecture rule 7 has therefore gone unchecked for Phases 3 to 6. The first iOS compile may show Android-only APIs in shared code and stub signatures that drifted.
- **Nothing in `iosMain` can compile in a cloud session.** Kotlin/Native for Apple targets needs a macOS host. Without decision 1, Phase 7 code would be written blind.

## Ready check (16 Dec)

Rule:
- Phases 1 to 6 are built (provisional), so the Needs are met.
- Every ticket is split like Phase 6:
  - an **"a" half** written here, compiled by CI or on the Mac;
  - a **"b" half** on the owner's Mac and iPhone: link, run, Instruments, reference comparisons.
- Done-when numbers (real-time export, no leaks, parity with Android) are always "b".

| Ticket | Verdict | Spec? | Owner inputs | Note |
| --- | --- | --- | --- | --- |
| P7-01 Apple Developer, bundle id, signing | **Owner** | none | Enrollment (US$99 a year), bundle id, decision 2 | Was meant to start during Phase 5; status unknown |
| P7-02a iOS shell: compile fix pass, language switch, portrait lock, idle timer, safe areas, back swipe | **Ready, first; needs decision 1** | **Yes, small:** an "iOS adaptations" note from the designer (safe areas, swipe-back on pushed screens, haptics, keyboard, status bar) | none | The compile fix pass comes before anything else |
| P7-03a `AVMutableComposition` tracks and `AVPlayerLayer` preview (UIKitView) | Ready after 02a | none (same screens) | none | L |
| P7-04 custom compositor (Metal / Core Image) | **Split proposed: 04a1 and 04a2.** 04a1: compositor frame, overlays, transform, crop and turn, masks, keying, filters and LUTs, captions in Core Text. 04a2: the 30 effects, the 20 transitions and the text animations | none | none | As written it is bigger than L: everything in Phase 4 has to render the same declarative specs. Parity is judged against `docs/qa/references/` |
| P7-05a `AVAssetWriter` export, background task, progress, result and template preview players | Ready after 03a | none | none | M. Real-time export on the owner's iPhone is "b" |
| P7-06a audio: `AVAudioMix`, the P3-09 effects, voiceover (`AVAudioApplication` permission), speed | Ready after 03a | none | none | M. Same-sound-as-Android is "b" |
| P7-07a Vision segmenter: foreground mask (photos), person segmentation with a sequence handler (video) | Ready after 02a | none | none | iOS 17 floor (PRD) |
| P7-08 platform services | **Split proposed: 08a1 and 08a2.** 08a1: PHPicker, document pickers (audio, stickers), share sheet, pasteboard, `NWPathMonitor`, calendar, credits lists, output volume. 08a2: Firebase (Analytics, Crashlytics, Remote Config) and AdMob with UMP and the tracking prompt (ATT) | 08a1: the share row on iOS (decision 3), then a designer amendment to the P5-05 spec | 08a2: `GoogleService-Info.plist` (owner), the iOS AdMob app and unit ids, SDK packages added in Xcode on the Mac | 08a2 means adding Swift packages to the Xcode project, which is reliable only in Xcode; the engineer writes the Kotlin side and a checklist for the owner |
| P7-09a photo encoders (ImageIO, WebP with alpha, GIF), WhatsApp sticker export (pasteboard hand-off) | Ready after 02a | none | none | M |
| P7-10 TestFlight, App Store listing, privacy labels, App Review | **Split proposed:** 10a, the PM drafts the App Store privacy labels (mirroring `play-forms.md`), the ATT purpose string and review notes, with the listing copy reused from P6-03a; 10b is the owner's submission | none | Decision 4 (privacy labels need the same SDK disclosures) | |

**Strings.** iOS permission texts (photo library add, microphone, tracking) live in `InfoPlist.strings` and need en, id, es, pt and hi. `checkTranslations` doesn't cover them yet, so the 02a or 08a engineer should extend it.

## Order (one builder at a time; designer and PM work alongside)

1. P7-02a, starting with the compile fix pass
2. P7-08a1, so media can enter the app
3. P7-03a
4. P7-05a, a working preview-to-export path early
5. P7-06a
6. P7-04a1
7. P7-04a2
8. P7-07a
9. P7-09a
10. P7-08a2 (Firebase and ads, needs the Mac for the packages)
11. P7-10a (PM)

Designer first: the iOS adaptations note (for 02a), then the iOS share-row amendment after decision 3.

## Owner decisions

**1. How Phase 7 code gets compiled.**
- *Problem:* Kotlin code for iOS can't compile in a cloud session. The iOS compile hasn't run since this branch began, so errors from Phases 3 to 6 are waiting. Writing four L-sized engine tickets without a compiler would leave a large, unknown fix pass for the end.
- *Considerations:*
  - CI already has an "iOS framework compile" job on a macOS runner. Turning it on for this branch is a one-line trigger change, plus pushes that each run CI.
  - GitHub Actions minutes are free for public repositories (unverified for macOS runners at this size).
  - A run takes a few minutes, up to about 15 the first time while the Kotlin/Native caches build.
  - The owner's Mac also works but needs the owner each time.
- **A (recommended):** run the existing CI iOS compile job on pushes to this branch for Phase 7. Each "a" ticket is accepted only with a green iOS compile.
- B: the owner runs `./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64` on the Mac at the end of each ticket.
- C: write blind and fix everything at the end (not recommended: highest risk to the 2 May date).

**2. iOS signing and upload.**
- *Problem:* P7-01 says "signing in CI", but for Android the owner chose manual signing and upload with no keys in CI (21 Oct).
- *Considerations:* CI signing needs the distribution certificate, profile and App Store Connect key as CI secrets (`docs/CREDENTIALS.md` lists them). Manual archive and upload from Xcode keeps every Apple secret on the Mac and matches Android.
- **A (recommended):** manual. Archive and upload from Xcode on the Mac; CI only compiles. P7-01's Done when becomes "the owner archives a signed build in Xcode".
- B: sign in CI as written (more setup, secrets in CI).

**3. The share row on iOS.**
- *Problem:* on Android the row opens each app directly with plain intents (decision 1A). iOS has no general way to open a named app with a file except the system share sheet. Instagram Stories and TikTok need their own SDKs and registered app ids, which decision 1A ruled out.
- *Considerations:* a row with fewer tiles on iOS is honest and needs no keys. Faking direct tiles that just open the system sheet would confuse users.
- **A (recommended):** on iOS, show Photos (open the saved item), WhatsApp if a no-SDK route works on the owner's iPhone (unverified), and More (the system share sheet, which lists installed apps). The designer amends the P5-05 spec.
- B: only Photos and More.
- C: add the TikTok and Meta SDKs on iOS (accounts, keys, app reviews; reverses 1A for iOS).

**4. App Store privacy labels and the tracking prompt.**
- *Problem:* the App Store needs privacy labels, and AdMob on iOS asks for Apple's tracking permission (ATT) to use the advertising identifier.
- *Considerations:*
  - The labels must mirror the Play Data safety answers and the policy. The policy needs an iOS paragraph for the tracking prompt.
  - Without ATT consent, iOS ads are less personalized and earn less.
- **A (recommended):** show the tracking prompt once, after Google's consent form where one shows and otherwise on first launch after the Region sheet, with no custom screen before it. The PM drafts the labels and the policy paragraph in P7-10a.
- B: never ask (no IDFA; simpler; lower ad revenue).
