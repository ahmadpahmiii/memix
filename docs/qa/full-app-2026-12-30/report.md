# Full app test, 30 Dec 2026

The owner's test list of 30 Dec 2026 (438 checks), run by Claude on an Android emulator.

- **Device:** Pixel 9 emulator, Android 15, 1080 × 2424. One device only.
- **Build:** debug, `main` at `b89d5aea` plus the fixes in this change.
- **`main` moved during the test** (L-74 and L-75, `5ac204a4`). After merging it in: the build, lint, translation check and iOS compile pass; the app opens; Home, Templates, Sounds, Drafts and the video editor show; a three-clip export keeps its text, sticker and watermark across the cut. The new hub features were not tested. BUG-001 and BUG-002 were still in that `main`.
- **Install:** over an older Memix (0.1.0) with its drafts, without deleting it.

## Verdict

**Not ready to launch.** Most of the list is not run yet (403 of 438 checks, including every iPhone check), and nothing was tried on a real phone.

The three launch blockers found on 30 Dec are fixed (BUG-001 to BUG-003). The two rounds of 31 Dec fixed the transition freeze the first round left open (BUG-004), a second freeze (BUG-012), three more launch or editor crashes (BUG-013, BUG-014, BUG-017) and a vanishing sticker (BUG-018). See "Later rounds" at the end.

| Severity | Open | Fixed (all rounds) |
| --- | --- | --- |
| S1 | 0 | 6 |
| S2 | 0 | 3 |
| S3 | 5 | 0 |
| S4 | 6 | 0 |

Full bug entries: `docs/qa/bugs.md`.

## "Do these first" (28 checks)

12 passed, 10 passed in the part that was run, 1 failed, 3 partly, 2 not run.

"Pass, part open" means what was run worked, and the named part was not checked.

| Check | What | Result | Notes |
| --- | --- | --- | --- |
| T-002 | First start, region sheet | Partly | The sheet showed with region and language picked, after an update. No new install (it would delete the old drafts). |
| T-019 | Pick clips | Pass, part open | 3 videos in the picked order. No photos mixed in. |
| T-026 | Photo meme in a few taps | Pass | |
| T-050 | Remove a photo's background | Partly | An object/animal: clean edge, about 3 s (the list says about 1.5 s). No person, brush or softness. |
| T-068 | Save the photo | Pass | PNG and JPG at 1080 × 1620 and 2160 × 3240, watermark top left, in Pictures/Memix. |
| T-079 | Play and move in a video | Pass, part open | Sound and picture together not judged by ear. |
| T-081 | Split, trim, delete, copy, reorder | Pass | |
| T-084 | Close while editing | Pass | Removed from recents about 1 s after the change, process killed: change saved. |
| T-097 | Backward video | Pass | 10 s: matches the source reversed. 59.9 s: about 25 s with "Reversing N%". See BUG-008. |
| T-100 | Steady video | Pass, part open | Frame-to-frame change 14.1 → 1.4 in the export. Made-up shake, not a walking clip. |
| T-106 | Text on a video | Pass, part open | Added, moved, timed. Resize and turn not checked. |
| T-123 | Effects | Pass | 6 effects export in their places, no black first frame. See BUG-005 for the preview. |
| T-129 | Transitions | **Fail** | Fixed 31 Dec (see Later rounds); BUG-009 is open. The export is right and its sound doesn't stop. Removing a video's background was not run. |
| T-134 | One-tap jokes | Pass, part open | All 8 and Replay apply and undo. Not judged by ear; Replay not tried on a real fall. |
| T-140 | Censor that follows a face | Not run | Needs a real face. |
| T-153 | Camera | Pass, part open | Front not mirrored, back matches the preview, 720p. Lips and sound can't be checked on the emulator. |
| T-167 | Meme sound in time | Pass, part open | Lands at the playhead. Move, trim, volume and the saved sound not checked one by one. |
| T-184 | Template without internet | Pass | |
| T-189 | Google picture page | Pass | See "Also noticed". |
| T-212 | Auto captions | Not run | Android asks to download a 63 MB English speech model first; that needs the owner's yes. |
| T-223 | Only the voice | Pass, part open | Music-only part −19.9 → −90.3 dB, speech kept. An 8 s made-up clip, measured, not heard. |
| T-229 | Export a video | Pass | 1080 × 1920, 30 fps, H.264 and AAC. |
| T-232 | Leave while exporting | Pass | Goes on, with a progress notification. |
| T-237 | Watermark | Pass, part open | Failed first (BUG-003). After the fix: all clips, tall and wide, not cut. The private TikTok and Reels post is the owner's. |
| T-241 | Share to other apps | Partly | Only YouTube is installed: the Shorts tile opens its upload screen. Photos and removing an app not run. |
| T-329 | Five languages | Pass, part open | Home, Create, video editor, export in all five; photo editor in Spanish and Hindi only. See BUG-010. |
| T-335 | Airplane mode | Pass | Photo and video memes save; online lists say you're offline. |
| T-342 | Watermark removed by an ad | Pass | Google test ad: that export has no mark, later ones do. |

## Other checks run (7)

| Check | What | Result | Notes |
| --- | --- | --- | --- |
| T-001 | Update keeps drafts | Pass | After the BUG-001 fix. Old photo and video drafts open. Three made by a debug hook don't (BUG-006). |
| T-015 | Home | Partly | No Trending sounds row: the server has no trending data. Template posters are blank on the debug-only sample templates. |
| T-016 | Trending rows | Can't test | No trending data on the server. |
| T-018 | Create sheet | Pass | |
| T-040 | Undo and redo | Partly | 4 steps, not 10. |
| T-053 | Save a sticker | Partly | Saved. Not used in another meme. |
| T-213 | Caption languages | Pass | Indonesian, Hindi, Portuguese and Spanish offered. |

## Not run (403 checks)

| Sections | Checks | Why |
| --- | --- | --- |
| 19–24, meme hub | 68 | Comments, the Memes tab and video memes (21–23) were not in the build tested. Posting and approving need the hub switched on and the admin keys, which are not on this Mac. |
| 31, iPhone | 33 | Needs a Mac and an iPhone. |
| 32–34, phone on USB, live server, store steps | 35 | A real phone, live content, or the owner's own steps. |
| 29–30, large text and screen reader; speed, heat, memory | 18 | Not started. Emulator numbers would not count for speed. |
| The rest of 1–18 and 25–28 | 249 | Not started. |

Of the list's 119 **Must** checks, 86 were not started.

## Also noticed (not filed as bugs)

- Browse memes on Google keeps SafeSearch on, but results can still include swearing. The page came in Indonesian (from the network's location).
- Replacing a clip clears its Clean up setting. Check that this is meant.
- The preview log reports meme sounds starting late by 0.6 to 2.7 s (`Sound onset … off by`). Listen on a phone.
- The first Global sound list after the update timed out ("You're offline"); after a restart it loaded.

## Check on a real phone first

BUG-005, BUG-009, BUG-019 and BUG-020; the fixes for BUG-001 to BUG-004, BUG-012 to BUG-014, BUG-017 and BUG-018; Android 10 to 12; speed and lag; sound timing by ear; the camera's lip sync; TikTok and Reels over the watermark.

## Later rounds, 31 Dec 2026

These were not runs of the 438-check list; they cover the meme hub, the main flows and the fixes.

### Android emulator and iOS simulator, on `main` plus the fixes

| Area | Android | iOS |
| --- | --- | --- |
| App opens | The release-style build closed at launch (BUG-013, BUG-014): fixed | Closed at launch (BUG-014): fixed |
| Video editor | A 41 s project with transitions plays to the end in debug and release builds; timeline scroll then Play; trim drag; edit; export; a sticker added and dragged | Closed on opening a video meme (BUG-017): fixed. Then two videos with a caption, a meme sound and a transition play and export at 1080p; split, dissolve, late layer and photo cases play through |
| Meme hub (switched on) | Tabs, My memes and the way from a meme to the post form work | The same |

- **Post was not pressed** (it sends the picture to the live server). The feed was empty, so reactions, comments and "make my version" are untested.
- The live database now has the feature flags: the meme hub and community sharing are off by default, and both apps hid them after a refresh.

### Media3 1.12.0-beta01 (Android only, for BUG-012)

Pixel 9 emulator, Android 15, debug build.

| Check | Result |
| --- | --- |
| The five freeze cases | All play |
| Preview against the exported file | Same layout and content: masks, green screen, looks, transitions, keyframes, speed, an added effect, Screen blend |
| Preview brightness | **Differs** with layers or transitions: brighter than the export (BUG-019) |
| Smoothness | 29 to 30 pictures a second on moving content; a 0.4 s hold where a trimmed layer starts (BUG-020) |
| Drag, opacity, scrub, undo and redo, scroll then Play | Work |
| Time for an edit to show (layer project) | About 235 ms (310 ms on 1.11.1); the bar is 100 ms |
| Memory over 80 edits | No growth |
| Result screen | The video plays; its first frame is black at rest, on 1.11.1 too (seen on the emulator only) |

**Not tried:** a real phone, Android 10 to 12 (the beta draws to the screen another way there), HDR clips.

