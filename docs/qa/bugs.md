# Bugs

Severity: **S1** crash, data loss, legal/licensing or privacy issue · **S2** main flow broken, no workaround · **S3** workaround exists or visible spec deviation · **S4** cosmetic.
Status: Open → Fixed → Verified (or Won't fix, with the PM's reason).

<!-- Template
## BUG-001 · P1-04 · S2 · Preview freezes after the third split
- Steps: 1. … 2. … 3. …
- Expected: …
- Actual: …
- Evidence: docs/qa/phase-1/screens/P1-04-freeze.png; logcat excerpt below
- Where: Pixel 8 emulator API 34, debug build <commit>
- Status: Open
-->

## BUG-001 · P3-14 · S1 · Memix crashes on every launch
- Steps: 1. Install a debug build of `main` (`b89d5aea`) over an older Memix, or new. 2. Open the app.
- Expected: Home shows.
- Actual: "Memix keeps stopping". `NoDefinitionFoundException: … SoundsViewModel' and qualifier 'homeSounds'`.
- Cause: in `composeApp/…/Koin.kt`, `appModule` is a top-level value declared above the two named qualifiers it uses, so both were still unset when it was built.
- Evidence: logcat line above, 30 Dec 2026.
- Where: Pixel 9 emulator, Android 15, debug build.
- Status: Fixed (branch `fix/home-sounds-launch-crash`), checked on the emulator. Check once on a phone.

## BUG-002 · P3-05 · S1 · Opening the video editor crashes the app
- Steps: 1. Fix BUG-001. 2. Open any video draft, or start a video meme.
- Expected: the editor opens.
- Actual: crash. `NoDefinitionFoundException: … LoadSoundTitlesUseCase'`.
- Cause: the use case was never registered in Koin.
- Where: as BUG-001.
- Status: Fixed (same branch), checked on the emulator.

## BUG-003 · P1-10, P1-13, P4-12a · S1 · Text, stickers and the watermark disappear after the first clip
- Steps: 1. Video meme with three clips and no transition. 2. Add a text and a sticker that run across a cut. 3. Export (or play the preview).
- Expected: both show for their whole time, and the watermark on every picture.
- Actual: all three are gone from the second clip on, in the preview and in the saved file. A free export could be made without the mark.
- Cause: between clips Media3 1.11.1 calls `release()` on the composition's overlays (which drops their picture) and then draws with the same instance. Our three overlays redrew only when their content changed, so the new, empty picture stayed empty.
- Evidence: frames before and after, kept locally in `qa-out/2026-12-30/` (not in the repo).
- Where: as BUG-001. Projects with a transition or a video layer were not affected.
- Status: Fixed (same branch). Checked on the emulator: text and sticker on both sides of the cut, watermark in all 24 one-per-second frames, no blink in 15 frames across the cut. Not checked: an animated sticker across a cut, a phone. The first frame after a cut now waits for the shown stickers to decode: watch for a hitch with animated ones (not measured).

## BUG-004 · P4-08 · S2 · Preview picture stays frozen in a project with transitions
- Steps: 1. Video meme with several clips. 2. Add transitions (seen with 4: Dissolve, Dip to black, Dip to white, Blur through). 3. Tap Play.
- Expected: the picture plays.
- Actual: the picture froze at the first cut while the time and the sound ran. After any scroll Play did nothing, and at the end the button stayed on Pause. The exported file was right.
- Cause: Media3 1.11.1, preview with several video sequences only. Pre-warming never starts the next clip's video; the `setFrameRate` limiter drops a later clip's frames; a player given a second composition can't be trusted once pre-warming is off; a seek leaves it buffering for good; it never reports the end.
- Status: Fixed (branch `fix/composited-preview-freeze`): all 41 s played on the emulator, debug and release code, plus scroll then play, a trim drag, an edit and replay at the end. Check once on a phone.

## BUG-005 · P4-06 · S3 · Paused preview sometimes shows an effect from another moment
- Steps: 1. Put several effects along a video. 2. Pause and scrub.
- Expected: the picture shows the effect at the playhead.
- Actual: sometimes another moment's effect shows and stays (seen: deep fry at 0.0 s, blur at 1.8 s). Reopening is right, and the same scrub was right later. Text stayed right. Cause not known.
- Where: Pixel 9 emulator only so far.
- Status: Open

## BUG-006 · P1-14 · S3 · Tapping a draft that can't be read does nothing
- Steps: 1. Have a draft whose saved data can't be decoded. 2. Tap it in Drafts.
- Expected: a message says the draft can't be opened.
- Actual: nothing happens. Log: `ProjectRepository … JsonDecodingException`.
- Cause: `App.kt` reset `editorCouldntOpenCount` to `0L` after delivery while `DraftsViewModel` deduplicated against `lastEditorFailure = 1L`, so every 2nd+ failed open in a session arrived as serial `1L` and was silently ignored.
- Note: seen only with 3 drafts made by a debug hook in an old effect format, which a user can't have. A damaged draft would be as silent.
- Status: Fixed (branch `exp/product-experience-optimization`: monotonic failure serial in `App.kt`; pending phone/emulator retest).

## BUG-007 · P1-14 · S3 · A meme started from the Drafts tab is hidden above the list on return
- Steps: 1. Scroll position at the top of Drafts. 2. Start a new meme from that tab, edit, go back.
- Expected: the new draft is visible, first.
- Actual: it sits just above the top of the list until you scroll up. Seen twice.
- Cause: `DraftsViewModel.onShown()` only requested `scrollToTop = true` when returning to an existing `openedDraft`; prepending a newly created draft at index 0 left Compose `LazyColumn` anchored to the previous first item (now index 1).
- Status: Fixed (branch `exp/product-experience-optimization`: `knownDraftIds` + `trackNewTop()` in `DraftsViewModel.kt`; pending phone/emulator retest).

## BUG-008 · P4-10 · S4 · A clip shown as 1:00.0 is refused by Reverse
- Steps: 1. Add a clip 60.02 s long. 2. Reverse.
- Expected: it reverses, or the shown length is over 1:00.0.
- Actual: "Reverse works on clips up to 60 seconds. Split this one first."
- Status: Open

## BUG-009 · P4-08 · S4 · "Blur through" shows a dark border and stripes at its middle
- Steps: 1. Put "Blur through" between two clips. 2. Look at the middle of the transition in the exported file.
- Expected: a clean blur to the edges.
- Actual: dark border and stripes.
- Where: Pixel 9 emulator; check on a phone.
- Status: Open

## BUG-010 · P5-06a · S4 · Hindi spells "create" two ways
- Actual: बनाएं and बनाएँ both appear across screens.
- Expected: one spelling.
- Status: Fixed (branch `exp/product-experience-optimization`: unified all 9 `बनाएँ` occurrences across 5 modules to `बनाएं`, matching the existing main-nav/hero convention; pending CI `checkTranslations`).

## BUG-011 · L-56 · S4 · Cancelling the speech model download blames the connection
- Steps: 1. Auto captions on a phone without the language model. 2. Cancel Android's download question.
- Expected: no error, or one that says the download was cancelled.
- Actual: "Check your connection".
- Status: Open

## BUG-012 · P4-01a · S2 · The preview freezes in a video with a layer or a transition
- Steps: tap Play in a video meme with any of these: a video layer that starts after 0:00 (debug scene `overlay-check`); a split video under a layer (a later piece that doesn't start at its file's start); a dissolve between two split pieces; a photo between videos under a layer.
- Expected: the picture keeps playing.
- Actual: the picture stops at the first such change while the sound and time go on. The exported file is right. Same before and after the BUG-004 fix.
- Cause: Media3 1.11.1, [androidx/media#3533](https://github.com/androidx/media/issues/3533) (open, no fix released). A sequence behind the first one can finish a clip only once the picture passes its last frame, and the picture can't until the next clip is there.
- Tried 31 Dec 2026, none committed:
  - In the app: `setStartsAtKeyFrame(true)` on preview clips (split videos play) and a hidden video in a layer's gaps (late video layers play). Neither helps a photo.
  - The change posted on the issue, patched into Media3's class at build time: still stops at a photo, and a split video ends in "Source not found" in Media3's sound mixer.
  - Media3 1.12.0-beta01 with `DefaultGlFrameProcessor` for the composited preview (the maintainer's advice): builds with no other change, and the late layers, split video under a layer, dissolve between split videos, and photo cases all play through. Not checked: smoothness (the frame counter reads differently), export, live edits, a real phone.
- Fix (owner chose the beta, 31 Dec 2026): Media3 1.12.0-beta01, `DefaultGlFrameProcessor` for the composited preview. On the emulator the five cases play, and masks, green screen, looks, transitions, keyframes, speed, an effect and a blend looked the same in preview and export. Side effects: BUG-019, BUG-020. Move to 1.12.0 once it is out.
- **Hidden from testers until it passes on the owner's phone** (owner, 31 Dec 2026; P6-20): a store build shows neither tool; a draft that already has a layer or a transition still plays them.
- Where: Pixel 9 emulator, debug build.
- Status: Fixed (branch `fix/composited-preview-freeze`). Check once on a phone. **Not tried: Android 10 to 12** (the beta draws to the screen another way there; layered and transition previews, adding and removing the first layer) **and HDR clips** in such previews.

## BUG-013 · P1-15 · S1 · The release build closes at every launch
- Steps: 1. `installBenchmark` (release code, R8). 2. Open the app.
- Expected: Home shows.
- Actual: crash before any screen: `Failed to create an instance of androidx.work.impl.WorkDatabase`.
- Cause: AGP 9's R8 dropped the constructor Room and WorkManager call by reflection. CI builds the release but never starts it.
- Status: Fixed (branch `fix/composited-preview-freeze`, two rules in `proguard-rules.pro`): launch, playback and one export checked in the benchmark build.

## BUG-014 · P3-15 · S1 · The app closes at launch on iOS, and so does the Android release build
- Steps: 1. Run `main` on an iOS simulator (or the Android benchmark build with BUG-013 fixed). 2. Open the app.
- Expected: Home shows.
- Actual: crash: `VideoEditorRoute could not find any NavType for argument startingSound` (iOS), `Cannot find class with name ...StartingSound` (Android, R8).
- Cause: a navigation route carried an enum. Only debug Android can pass one.
- Status: Fixed (same branch): the route carries the name. Checked on the iOS 26.5 simulator and in the Android benchmark build.

## BUG-015 · P7-07 · S4 · The closed ad notice may still be read out on iOS
- Steps: 1. First launch on iOS, tap Continue and answer the tracking question. 2. Read the accessibility tree on any screen.
- Actual: the hidden "Our app wants to stay free for you" web dialog is still listed. Not seen on screen, taps work. Not tried with VoiceOver.
- Where: iOS 26.5 simulator.
- Status: Open

## BUG-016 · P4-07 · S3 · A paused preview with transitions or overlays doesn't follow a finger
- Steps: 1. Video meme with a transition or an overlay, paused. 2. Color → Adjust → drag Brightness and hold.
- Expected: the picture changes while you drag.
- Actual: the picture changes when you lift. The same for other live drags (mask, green screen, opacity, moving a clip); a caption or overlay being dragged also stays drawn in its old place until you lift, and a caption being typed stays drawn under the new words.
- Cause: Media3 1.11.1 draws nothing for a paused seek in a composited preview, and a rebuild per finger move would stall the finger. Media3 says 1.12's new frame processor seeks in these previews (see BUG-012); not tried for this.
- Where: Pixel 9 emulator. Present before the BUG-004 fix too.
- Status: Open

## BUG-017 · P7-03 · S1 · iOS closes when a video meme opens
- Steps: 1. iOS. Create → Video meme. 2. Pick videos. 3. Tap done.
- Expected: the video editor opens.
- Actual: crash: `MissingInitImp` when AVFoundation created the custom compositor. Every video project that needs the compositor hit it.
- Cause: the Kotlin class AVFoundation creates itself had no `init` it could call.
- Status: Fixed (branch `fix/composited-preview-freeze`): two videos picked, played past the cut and exported (38 s, 1080p) on the iOS simulator.

## BUG-018 · P4-12 · S2 · A moved or resized sticker vanishes from the preview
- Steps: 1. Video meme with a sticker, paused. 2. Drag the sticker on the stage. 3. Wait two seconds.
- Expected: the sticker stays where you put it.
- Actual: it disappears from the preview (the export is right). Found by code review, on `main`.
- Cause: a sticker edit needs no new composition, and that path never ended the hidden-while-dragged switch.
- Status: Fixed (branch `fix/composited-preview-freeze`): drag checked on the emulator, transition project.

## BUG-019 · P4-01a · S3 · A preview with layers or transitions is brighter than the exported video
- Steps: 1. Video meme with a layer or a transition. 2. Compare the paused preview with the exported file.
- Expected: the same picture.
- Actual: midtones are brighter in the preview (flat grey 138 against 124 in the export; video 10 to 21 levels). Saturated colors within 5. The export is right, and a preview without layers or transitions is right.
- Cause: Media3 1.12.0-beta01 marks the preview surface as BT.709 while its values are sRGB (Android 13 and later); no setting in the app changes it. Same on Media3's main branch.
- Where: Pixel 9 emulator (API 35). Check on a phone.
- Status: Open

## BUG-020 · P4-09a · S4 · The preview holds for about 0.4 s where a trimmed layer starts
- Steps: 1. A video layer trimmed to start several seconds into its file (debug scene `speed-overlay`). 2. Play.
- Expected: smooth picture.
- Actual: the picture holds about 0.4 s as the layer comes in (3 of 3 runs), then goes on. The test file has few key frames. Media3 1.11.1 froze for good at such points.
- Where: Pixel 9 emulator, debug build.
- Status: Open
