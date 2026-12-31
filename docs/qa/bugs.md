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
- Actual: the time and the sound run, the picture does not change (same brightness for 16 s, including the dip to black). Closing and reopening the draft did not help. Right after choosing a transition the log says `MemixPreview: no first frame reported 5000 ms after the composition was set`. The exported file is right.
- Where: Pixel 9 emulator only so far. Check on a phone first: it may be the emulator's video decoders.
- Status: Open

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
- Note: seen only with 3 drafts made by a debug hook in an old effect format, which a user can't have. A damaged draft would be as silent.
- Status: Open

## BUG-007 · P1-14 · S3 · A meme started from the Drafts tab is hidden above the list on return
- Steps: 1. Scroll position at the top of Drafts. 2. Start a new meme from that tab, edit, go back.
- Expected: the new draft is visible, first.
- Actual: it sits just above the top of the list until you scroll up. Seen twice.
- Status: Open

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
- Status: Open

## BUG-011 · L-56 · S4 · Cancelling the speech model download blames the connection
- Steps: 1. Auto captions on a phone without the language model. 2. Cancel Android's download question.
- Expected: no error, or one that says the download was cancelled.
- Actual: "Check your connection".
- Status: Open
