# Phase 4 · hand checks for the owner

The engineers' checks for each ticket's "Done when", copied from their handoffs. Nothing here has run on a device yet (cloud checkout, no emulator): QA folds these into the phase-end pass.

## P4-01a · overlay layers, engine and model

Spec of the editor half: `docs/ux/specs/P4-01b-overlay-layers.md`. Design notes: `docs/TECHNICAL_DESIGN.md` → Overlays. Reference render: `docs/qa/references/P4-01-overlays/`. There is no overlay UI yet: the draft is opened by a debug hook, so everything below needs a debug build (`installDebug`) or `installBenchmark` (the `memix.openEditor` hook works on both; the export hooks need debug).

### 0. Test media

P1-03 step 0 and P1-04 step 0 (`clip-a.mp4` 1280x720 6 s, `clip-b.mp4` 720x1280 6 s, `photo.png` 1080x1080, `clip-1080p.mp4` 1080x1920 32 s) plus `photo-4x3.png` (P1-10, 1440x1080), pushed into `files/debug-media/`. The overlay drafts carry the measured sizes and lengths of exactly these files, so use files of these sizes.

### 1. What was checked without a device

A JVM harness (not in the repo; it compiled the repo's `:core:model`, `:core:domain`, the project codec and the engine planner): 122 checks, all pass. Covered: schema 14 and the 13 to 14 migration (an old JSON without `transform` and `opacity` opens at 14 with default values), the overlay edits and that each is one undo step, the planner output (layers bottom to top, gaps, cuts to the video, photos, skips, missing media), the decoder budget rule, and the placement math checked against a hand copy of Media3 1.11.1's overlay matrix chain (rotation direction, aspect without shear, resolution independence). `:androidApp:assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `:core:data:verifySqlDelightMigration` and `:androidApp:bundleRelease` ran green. Nothing ran on a phone or emulator.

### 2. Overlay check draft (does it look right?)

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor overlay-check
adb logcat -s MemixPreview:* MemixVideoEngine:*
```

The editor opens a 10 s draft of the 1080p clip with five overlays (no overlay tools exist yet; you only watch and scrub). Compare with `docs/qa/references/P4-01-overlays/overlay-check-sheet.png`:

1. Nothing but the main video until 0:01. At 0:01 the red 16:9 video (upper left) and the green square photo (60%, turned counterclockwise 10 degrees) appear; at 0:02 the blue tall video, turned 12 degrees clockwise at 80%; at 0:03 the lower-left 4:3 photo; at 0:04 the purple corner video at lower right (90%). They leave at 0:07, 0:08, 0:09, 0:09 and the end.
2. Stacking: the photo is in front of the blue video, the blue video in front of the red one (later layer is in front). Captions, when there are any, are in front of every overlay.
3. Opacity: the photo (60%) and the blue video (80%) show the main video through them.
4. Seek to 0:05, then 0:09.5, then back to 0:00; scrub across 0:01 to 0:09. Overlays appear and vanish on the second, with no black rectangle and no frozen last frame of an overlay after it ended (the Media3 compositor keeps a finished sequence's last frame unless it is hidden: the thing most likely to go wrong).
5. Play to the end twice: no stutter you can see, no error in logcat.
6. Export it, then compare a frame:

```sh
adb shell am start -S -n app.memix/.android.MainActivity --ez memix.exportLatestDraft true --ez memix.exportWatermarkFree true
adb logcat -s MemixExportCheck:* MemixVideoEngine:*      # "export: done", pull the path it prints
ffmpeg -ss 5 -i export.mp4 -frames:v 1 frame5.png      # same frame as the preview at 0:05; compare with overlay-check-5s.png by eye
ffprobe -v error -show_entries stream=codec_name,width,height,r_frame_rate,duration -of compact export.mp4
```

Pass: the same overlays at the same places, sizes, turns, opacities and stacking as the preview. Note that with overlays the frame rate is 30 whatever the sheet asks (expected, see Limits). Record the export time.

### 3. Five overlays at 1080p, 30 fps (the Done when of P4-01)

Release code, not debug: `./gradlew :androidApp:installBenchmark`, test files pushed, then:

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor overlay-perf
adb logcat -s MemixVideoEngine:* MemixPreview:*          # the first lines: "Video decoder budget N (hardware decoders report [...])"
```

`overlay-perf` is the 1080p clip with five more 1080p videos over it at once (six decoders), each a quarter-size tile. Wait for the first frame, press Play and let it play 10 s. Measure the frames that reach the screen (the `MemixPreview` play-span line counts one decoder only, so don't use its fps):

```sh
adb shell dumpsys SurfaceFlinger --list | grep -i -E "SurfaceView.*app.memix"      # the preview's layer name
adb shell dumpsys SurfaceFlinger --latency "<that layer name>" > before.txt
# play 10 s
adb shell dumpsys SurfaceFlinger --latency "<that layer name>" > after.txt
```

Count the distinct frame timestamps (column 2) in 10 s of playing, fps = count / 10. Write down: phone model, Android version, build type (`benchmark`), the budget line from logcat, median and worst of 3 runs, and whether the picture stutters by eye. Pass: 30 fps or more. If the budget line says less than 6 (say 4), expect the lowest overlay videos to be missing (`Overlays left out of the preview: [...]` in logcat): that is the rule working; write the number down and tell the principal engineer, because the "five at once" target then depends on a proxy decision. Also note memory (`adb shell dumpsys meminfo app.memix`, "TOTAL PSS" before and while playing) and heat after three runs.

### 4. Things to look at because they could not be verified

- **FIRST, high priority: which input is primary.** Media3 takes the first *registered* input as primary (it paces the output and is drawn on top), and the design needs the stage sequence to register first. Nothing here proves it. Failure sign: overlays never show, or the main video covers them. Logcat tag `MemixVideoEngine` also prints "The primary compositor input is W x H, not the stage's 16 x 16" once. If it fails, stop and tell the principal engineer before any other check.
- **Gap-only primary sequence.** The stage is a video sequence that holds only a gap. The code reads as supported (Media3 builds a gap sequence from blank frames) but nobody ran it here. Failure signs: the preview never shows a frame (stays on the spinner), `fail` lines in logcat tag `MemixPreview`, or the export failing with `Unexpected`. Tell the principal engineer, with the logcat.
- **Player swap.** Open a draft with no overlays, then (when the 01b UI exists) add the first overlay: the picture blinks for a few frames while the player is replaced. A crash or a stuck preview there is a bug.
- **Trim drag with overlays.** Dragging a main clip's trim handle shows a one-clip composition on the same player (which then has the multi-input graph). Check the drag still shows frames while `overlay-check` is open.
- **HDR overlay.** An HDR phone clip as an overlay is untested; Media3's compositor rejects HDR textures. Try one if the owner's phone shoots HDR.
- **Frame pace.** With overlays the output paces at 30 fps (the stage's blank frames): a 60 fps export is a 30 fps picture; accepted for now. Experiment worth trying later: replace the stage gap with a 1 x 1 transparent image item at the export frame rate, and see if the output follows it.
- **Edit latency (with `overlay-perf`).** Time to first frame after opening the draft, and after an edit (use `memix.openEditor` then any edit once the 01b UI exists; the `ShowTimingLog` lines in `MemixPreview` give both). Also scrub latency: drag the playhead across the timeline and note the delay per update (target under 100 ms to a new frame). P4-01b keeps drags on the stand-in and commits on release, so these are the cost of the commit and the scrub.
- **Left-out overlays.** The preview state carries `skippedOverlayIds` (`PreviewPlayback`) for P4-01b to show; for now only the logcat line "Overlays left out of the preview" says so.
- **Sound.** Done in P4-01b (see the P4-01b section below).
- **Missing file.** Delete `files/debug-media/photo.png` and reopen: the photo overlay turns into nothing (a gap) and the preview says a file is missing; the rest still draws.
- **Old drafts.** Open a draft saved before this build (any video draft from Phase 3): it opens and looks the same. A draft saved from here opens in the previous build? No: schema 14 says "Needs a newer version of Memix" there, as designed.

## P4-01b · overlay layers in the video editor

Nothing here was run on a device or emulator (this machine has neither). The Gradle checks, a JVM harness for the edits, the plan and the editor logic (203 checks) and Compose renders of the panels, bars, lanes and stage (`docs/ux/reviews/P4-01b/`) were done. Everything below needs the owner's phone, on a `benchmark` build, with the debug draft `overlay-check` (open with `memix.openEditor`) unless said otherwise.

### 1. First, does it work at all
- Tap **Overlay** (fifth tool): the photo picker opens, one item. Pick a video: it lands at the playhead at 50%, centered, selected, with its frame and handle; the bar switches to **Position, Opacity, Delete, Split, Volume, Layer order, Move here, Duplicate, Detach audio**. A second pick lands lower right. **Failure signs:** the picker doesn't open (the `Overlay` request in `EditorMediaPickers`), the overlay is on the timeline but never on the stage (P4-01a's "primary input" log line `The primary compositor input`), or it lands behind the main video.
- Undo after each of: add, drag, Position tap, Opacity release, Bring forward. Each must undo exactly that step (the toast names it).

### 2. The stand-in (no double image)
- Drag an overlay slowly over a bright main video, filmed or screen-recorded, stepped frame by frame around the touch-down and the release. **Pass:** no second copy of the overlay while the finger is down; no jump or flash at the release. **Failure signs:** a faint copy at the old place during the drag (the compositor's hide didn't take: `OverlayVisibility` and the paused re-render), a one-frame flash at the release (the stand-in cleared before the preview caught up, `OverlayControl.onPreviewCatchingUp`), the overlay vanishing at the touch for a moment (its picture wasn't ready; it should then stay drawn by the preview).
- The stand-in's frame of a video overlay is the one at the paused playhead: look for a visible difference between it and the live frame when the video moves a lot (known and accepted: it is a still).
- Pinch with two fingers anywhere on the stage, twist, and drag the handle: bubble "% - deg" shows for size and turn, snap guides and a tick at the canvas center, at the canvas edges (new: the overlay's side flush with an edge) and at 0/90/180/270 degrees.

### 3. Sound (new in this ticket)
- An overlay video with speech: hear it with the main video's sound (preview and the exported file). Volume tool: the slider is heard live. **Failure signs:** nothing from the overlay (the layer sequence's audio track types), the first overlay silent, a click or a gap at its start, a crash on adding the second overlay video with sound (the codec count).
- **Five overlay videos with sound at once** (`overlay-check`, if it has sound; else five clips): does the preview still play at 30 fps and does audio stay in sync? Audio decoders are not in the budget; if this fails, count them.
- Detach audio on an overlay: its sound moves to an Audio lane and the overlay goes silent; undo puts it back.
- Mute the layer? (There is no per-layer mute in the UI; only the original-audio toggle of the main track, which does not mute overlays.) Say whether it should.

### 4. Opacity
- Opacity panel while the video plays: the blend changes live, with no stutter; release = one step. At 10% over a bright main clip it is faint, not gone. **Failure sign:** the overlay snaps to its old opacity for a moment after the release (the committed composition's first frame; look for a flash).

### 5. Position and Layer order panels
- Position at 360 x 640 and 360 x 800 scrolls (the spec's accepted floor); held arrows repeat and move the overlay (stand-in) and commit once on release.
- Two overlays overlapping: Bring forward and Send back swap their stacking; the lanes follow (a lane may appear or go); at the front or back the toast says so. **Not built:** the lane slide and the scroll that keeps the moved clip in view.

### 6. Timeline
- The overlay lane: 28 dp thumbnails (videos show different frames along the clip), `track-video`, the white outline and handles when selected. With five overlay lanes plus a caption lane the lanes scroll and the **Add a meme sound row is pinned at the bottom**; the pill stays centered on the playhead. **Failure signs:** the pill covers the last lane, the pill missing, a sound can't be dropped on a new lane (not supported while pinned).
- Delete the overlay's file (`files/media/<project>/...`) and reopen: the lane says "File missing", nothing on the stage, one toast, and the bar starts with Delete.

### 7. The ratio change
- 9:16 to 16:9 with an overlay inside the frame and one hung off an edge: the first moves in to touch the edge, the second keeps its place; the toast "Layers moved to stay inside the frame." (The string is P1-11's `canvas_layers_moved`, whose wording the designer is changing to "Layers".)

### 8. Left-out overlays
- Add more overlay videos than the phone decodes (`overlay-perf` has ten): a toast says some are left out; they are also missing from an export. The wording is the engineer's proposal (`overlay_skipped_toast`): designer to confirm.

### 9. Things that could not be verified
- The overlay audio on a real phone (decoder count, sync), and that Media3's compositor honors a changed `OverlaySettings` alpha mid-clip while paused (the opacity slider and the stand-in's hiding depend on it; the re-render is a seek to the current position, as the caption switch does).
- Haptics, TalkBack order and the focus after the picker closes; reduce motion.

## P4-02a · keyframes, model and interpolation

Spec of the editor half: `docs/ux/specs/P4-02b-keyframes.md`. Design notes: `docs/TECHNICAL_DESIGN.md` → Keyframes. Reference renders: `docs/qa/references/P4-02-keyframes/`. The keyframe UI is P4-02b (below): the draft `keyframe-check` is opened by a debug hook (`installDebug` or `installBenchmark`; the export hooks need debug). Nothing here has run on a phone or emulator.

### 0. Test media

On top of P4-01's files (`clip-1080p.mp4`) make two more on the desktop and push them into `files/debug-media/` like the others:

```sh
ffmpeg -v error -y -f lavfi -i "color=c=0x2B6EA8:s=1080x1080" \
  -vf "drawgrid=w=90:h=90:t=3:c=white@0.8,drawtext=text='GRID':fontsize=220:fontcolor=white:x=(w-text_w)/2:y=(h-text_h)/2" -frames:v 1 grid-12.png
ffmpeg -v error -y -f lavfi -i "sine=frequency=1000:duration=10:sample_rate=48000" -af volume=0.5 -c:a aac -b:a 128k tone-1k.m4a
```

### 1. What was checked without a device

A JVM harness (not in the repo; it compiles the repo's `:core:model`, `:core:domain`, the project codec and the engine planner and placement): 151 checks, all pass. Covered: schema 15 and the 14 to 15 migration (old JSON without `keyframes` opens at 15, no keyframes anywhere), the round trip of every easing and an unwrapped 720 degree turn, interpolation (each easing against an independent CSS cubic-bezier within 1e-5, geometric scale, linear rotation, hold, hold-before/after, a center outside the frame), `interpolatedVolume` equal to `interpolatedLook(...).volume`, every edit and that each is one undo step (add, remove, move with its range, easing, clear, the auto-key rule with one or two keyframes), the 50 limit, the 33 ms spacing, the clamps per kind of item, split (continuity across the cut; linear exact, smooth within 6%), trim of the start and end (motion unchanged), duplicate, move, Detach audio, the ratio change, the planner (keyframes, the head cut, sound played by the loudest keyframe, the P4-16 log line, captions), the drawn center, turn, scale and alpha through a copy of Media3's matrix chain, and the volume ramp (-12, -6 and -2.5 dB at 0.5, 1.0 and 1.5 s; the biggest step between two samples is under 2e-5; the gain is the curve at the edges of 64-frame blocks, joined linearly). The reference strips come from the same harness. `:androidApp:assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `:core:data:verifySqlDelightMigration` and `:androidApp:bundleRelease` ran green. The Android-only code (`KeyframedGainProcessor`, the per-frame compositor settings, `CaptionOverlay`) is compiled but not run.

### 2. The motion check draft, preview against export

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor keyframe-check
adb logcat -s MemixPreview:* MemixVideoEngine:*
```

The draft: the 10 s 1080p clip (silent); the grid overlay from 1 s to 7 s whose keyframes sit at 1 s and 4 s on the timeline (center (0.2, 0.2) to (0.8, 0.8), scale 40% to 80%, turn 0 to 180 degrees, opacity 100% to 30%, smooth); a caption "POP" from 5 s to 9 s that grows from 50% to 100% in its first second; a 1 kHz tone (audio lane, 0 to 10 s) whose volume goes 0 to 100% by 2 s, holds to 6 s, then 25% at 8 s, all linear. Open the editor, press Play, watch: the overlay glides, grows, turns and fades between 1 s and 4 s, then holds; the caption pops at 5 to 6 s; the tone fades in over 2 s. Compare the preview frame at 1.5, 2.5, 3.25 s and 5.5 s with the strips in `docs/qa/references/P4-02-keyframes/` (`ease-smooth` is the same curve with other numbers: the center at 2.5 s must be halfway, (0.5, 0.5)).

1. **Frame-stepped preview.** Pause, scrub to 1.0, 2.5 and 4.0 s: the overlay is at its first look, halfway, and at its last look. At 0.5 s it isn't there yet, at 5.0 s it holds the last look.
2. **Export and compare.** Export, pull the file, take frames at 1.0, 1.5, 2.5, 3.25, 4.0, 5.5 s:

```sh
adb shell am start -S -n app.memix/.android.MainActivity --ez memix.exportLatestDraft true --ez memix.exportWatermarkFree true
adb logcat -s MemixExportCheck:* MemixVideoEngine:*      # "export: done", pull the path it prints
for t in 1.0 1.5 2.5 3.25 4.0 5.5; do ffmpeg -v error -y -ss $t -i export.mp4 -frames:v 1 frame-$t.png; done
```

   Pass (spec Measured): the overlay's position within 1% of the width, scale within 1%, turn within 1 degree, opacity within 3/255 of the preview frame at the same time, and the caption's size at 5.5 s the same in both. A visible step between a preview frame and the export frame at the same time is a failure: say which property.
3. **Volume.** Play with headphones: the tone starts silent and rises over 2 s with no clicks, holds, and drops to a quarter by 8 s. Export and measure the levels:

```sh
ffmpeg -v error -y -i export.mp4 -vn -af "astats=metadata=1:reset=24000,ametadata=print:key=lavfi.astats.Overall.RMS_level:file=-" -f null - | grep RMS_level | head -60
```

   Pass: around 0.5, 1.0 and 1.5 s the RMS level is about -12, -6 and -2.5 dB below the level at 3 to 6 s (within 0.5 dB), in the preview (listen) and in the file. Seek to 1.5 s in the preview while paused, then press Play: the level continues from the ramp's value (the stream position after a seek is the thing most likely to go wrong, with a sound that has a tail).
4. **Keyed volume on a clip that isn't first.** Make a draft whose main track has two clips with sound, give the second one a volume ramp (0 to 100% over 2 s) with the keyframe code or a copy of `keyframe-check` edited that way, and do the same on an overlay video that starts at 3 s. In the preview, seek into the ramp (second clip's 1 s) while paused, press Play: the level continues from the ramp's value there, not from 0 and not from the clip's end. Export and measure with the ffmpeg command in step 3: the ramp starts when the clip starts. (The source says the stream position Media3 flushes with is inside the item, so no correction is made; this is the check that proves it.)
5. **Seek and loop.** Seek back and forth across 1 to 4 s several times while playing: the overlay always lands on the curve (no stale look), the tone's level follows the position.

### 3. Things to look at because they could not be verified

- **Per-frame overlay settings.** `getOverlaySettings(inputId, presentationTimeUs)` is read per frame; this ticket relies on the time being the composition's (the layer timeline already relied on it). If a keyed overlay jumps or sticks, tell the principal engineer.
- **Caption cost while it moves.** A keyframed caption redraws the frame-sized canvas overlay each frame (a still caption doesn't). Play 5 to 6 s of `keyframe-check` in a `benchmark` build: `adb shell dumpsys gfxinfo app.memix framestats` and SurfaceFlinger fps as in P4-01a §3; write down the device, the median fps, and whether it stutters. If it does, the next step is a bitmap overlay per keyed caption (TECHNICAL_DESIGN → Keyframes).
- **Allocation.** A keyed overlay builds its `OverlaySettings` per frame on the GL thread. Watch for GC pauses in `adb logcat -s art` while a keyed overlay plays.
- **Volume after a tail.** `KeyframedGainProcessor` takes a sound's echo tail out of the position like `FadeGains` does (Media3 counts from the tail). Keyframe a sound that has Echo on, in the preview and the export, and look for the ramp starting late or early by the tail length.
- **Main clip's framing keys.** A keyed main clip's position, size and turn are drawn since P4-16; check them in the P4-16 section. Its volume plays.
- **Sticker keys.** Stickers in a video are drawn from P4-12 on; their keyframes are only stored.
- **Old drafts.** Open any draft saved before this build: it opens and looks the same. A draft saved from here opens in the previous build? No: schema 15 says "Needs a newer version of Memix" there, as designed.

## P4-02b · keyframes, editor

Spec: `docs/ux/specs/P4-02b-keyframes.md`. Notes: `docs/TECHNICAL_DESIGN.md` → Keyframes, editor half. Screenshots (desktop renders, not a phone): `docs/ux/reviews/P4-02b/`. Use the `keyframe-check` draft (P4-02a section) on the owner's phone, release or benchmark build. Nothing here has run on a phone or emulator.

### 1. What was checked without a device
A JVM harness (not in the repo; it compiles the real feature module on the JVM with a fake edit host): 43 checks, all pass. Covered: add, remove, move (Move here and a drag release), Easing and Clear all are one undo step each and Undo takes exactly that; Previous and Next with and without a neighbor; the toasts for Add outside, Move blocked, nothing selected, Easing with none or on the last; the first edit with the bar open makes two keyframes in one step, named after the edit and logged `keyframe_add`; an edit on a keyframe updates it and logs its own id; the static fields (`transform`, `opacity`, `volume`) are never written while keyed (overlay gesture, Position step, Opacity to 0%, sound Volume, caption gesture); a keyed center may leave the frame; which properties each item's bar offers. Desktop renders of the bars, marker row, Easing panel, notes, status lines, es and hi, 200% font.

### 2. Add, move, delete, each one undo step (the Done when)
1. Open `keyframe-check`, tap the overlay, scroll the bar to Keyframes, tap it. The bar replaces the tool bar; the overlay's lane grows a marker row (lanes slide 200 ms); at 360 x 640 the lanes scroll to show it.
2. Scrub to 1 s, tap Add keyframe: a diamond appears within 100 ms, white and large; the tool now reads Remove keyframe in blue. Undo once: it goes.
3. Scrub to 3 s, drag a diamond: the time bubble shows, snaps tick at the playhead and other keyframes, it stops one frame before a neighbor, one buzz at pick-up. Release, Undo once: it goes back.
4. Select a diamond (tap, Previous or Next), scrub elsewhere, Move here: one step. Remove keyframe on a keyframe: one step. Clear all: one step, Undo brings all back.
5. Auto-key: Keyframes, scrub to 1.5 s, drag the overlay on the stage: two diamonds (start and 1.5 s) and "Keyframes on..."; drag at 3 s: a third and "Keyframe added at 0:03.0". Undo takes the edit and its keyframes together. Play: the overlay glides.
6. Opacity panel on a keyed overlay: the note, the slider reaches 0%; Position panel arrows move the overlay at the playhead; a sound clip's Volume at two times ducks it (listen).
7. Easing: put the playhead on the first keyframe, Easing, tap each tile: the segment plays once and stops at the next keyframe (tap the stage to stop it); the tapped tile is one step; a tile already chosen only replays. Easing on the last keyframe or with none explains.
8. Badge: close the bar, select another item: the keyed overlay wears a small diamond at its top-right corner.

### 3. Numbers to take (release or benchmark, the owner's phone)
- Janky frames below 5% for three 3 s drags of a keyed overlay on the stage (`dumpsys gfxinfo`). The stage follows the keyframes through a derived state, so a keyed overlay recomposes the stage per frame while playing: check this is smooth.
- Time from the Add tap to the diamond on screen (under 100 ms).
- LeakCanary: open the bar, add, drag a diamond, change easing, clear, close the editor, five times.

### 4. Things that could not be verified
- Everything on a phone: gestures, haptics, TalkBack (marker group and actions, announcements), reduce motion, 360 x 640 and 800 lanes.
- The lanes' scroll-into-view when the bar opens, and the slide, are only seen in the renders as their end state.
- Playing a segment from the Easing panel (seek, play, stop at the next keyframe).
- Delegated: the diamond fade, the selected diamond's size animation, edge auto-scroll while dragging, the spoken new node after Previous or Next, and `explain_fit_keyed` (needs P4-16's per-clip Fit tool) are not built; see the TECHNICAL_DESIGN limits.

## P4-04 · green screen keying

Spec: `docs/ux/specs/P4-04-green-screen.md`. Notes: `docs/TECHNICAL_DESIGN.md` → Green screen. Screenshots (desktop renders, not a phone): `docs/ux/reviews/P4-04/`. Reference renders: `docs/qa/references/P4-04-green-screen/`. Scenes: `--es memix.openEditor greenscreen-check` (the 10 s 1080p clip with three `chroma-check` pictures over it: green, blue already keyed with Blue, off-green `#6BB536`) and `greenscreen-main` (the green picture as the main clip over the canvas Image background). The pictures are drawn on first use into `files/debug-media/` (PNG, `ChromaCheckFixture`). For a video fixture: `ffmpeg -loop 1 -i chroma-check.png -t 4 -r 30 -vf noise=alls=4:allf=t -c:v libx264 -pix_fmt yuv420p chroma-check.mp4` (desktop only), push it to `files/debug-media/` and swap the media in `greenScreenCheck()`.

### 1. What was checked without a device
JVM harnesses (not in the repo): 37 checks on the key math, edits, JSON round trip and the 15 to 16 migration (an old draft's JSON without `chromaKey` opens unkeyed), the pick mapping (overlay turn and scale, main Fit), and the fixture's Done when; 37 checks on the real `GreenScreenControl` with a fake edit host (opening keys at the defaults as one step, swatch, slider release, Turn off, Undo closing the panel, pick mode, miss banner, "nothing found"). All pass. On the CPU mirror at the defaults: backdrop cleared 100% (need 99.5), subject kept 100% (99), strand centers kept 100% (99), band G - max(R, B) 0/255 (6). The Android shader (`ChromaKeyEffect`, `BackdropEffect`) and everything on screen were compiled, not run.

### 2. The Done when, on a phone
1. Open `greenscreen-check`, tap the green picture, Green screen (fourth tool): keyed at once, backdrop gone, the main video shows through, no green rim. Undo once: unkeyed and the panel closes.
2. Strength and Edge softness: the matte follows the thumb live (playing and paused); one step per release. Blue swatch on the green picture: nothing left to remove, the banner "Nothing to remove here" after 600 ms or after the color change.
3. Eyedropper on the off-green picture: banner, playback pauses, press shows the loupe above the finger, release picks (one step, Picked swatch). Release outside the picture: the miss banner for 2 s. Eyedropper again, Done or back ends the mode.
4. `greenscreen-main`: Green screen on the main clip: the canvas background picture shows through. With Color background: the color. With Blur: black (delegated, below).
5. Turn off: one step, panel closes. Opacity at 50% on a keyed overlay: the keyed alpha is multiplied.
6. Export 1080p30 and compare frame 1.0 s with the preview and `docs/qa/references/P4-04-green-screen/default-key.png` (alpha within 3/255 for 99% of pixels, per the spec).
7. Drag a keyed overlay: its picture stays where it was until release (no stand-in, below).

### 3. Numbers to take (release or benchmark, the owner's phone)
- Preview of a keyed 1080p overlay over the 1080p main video at 30 fps or more; janky frames under 5% for three 3 s Strength drags.
- LeakCanary: open the panel, pick, drag both sliders, Turn off, close the editor, five times.
- The owner's real green clip, defaults only or Strength or Softness alone.

### 4. Things that could not be verified
- Everything on a phone: the GL pass (orientation, `Presentation` alpha through the compositor, the picture backdrop's flip), the pick's loupe, haptics-free gestures, TalkBack, reduce motion.
- Delegated: Blur background under a keyed main clip is black; a keyed overlay has no drag stand-in; the pick reads a 960 px frame from the thumbnail reader rather than the decoder's own frame; "nothing found" uses the whole source frame.

## P4-03b · shape masks

Spec: `docs/ux/specs/P4-03b-shape-masks-and-blend.md` (mask half; blend is P4-03a, deferred). Notes: `docs/TECHNICAL_DESIGN.md` → Shape masks. Screenshots (desktop renders, not a phone): `docs/ux/reviews/P4-03b/`. Reference renders: `docs/qa/references/P4-03-masks/`. Scenes: `--es memix.openEditor mask-check` (the 10 s 1080p clip with four masked `mask-grid` overlays at the corners and an unmasked one in the middle) and `mask-main` (the grid as the main clip, a Circle, over the canvas Image background). The grid is drawn on first use into `files/debug-media/`.

### 1. What was checked without a device
JVM harnesses (not in the repo): 64 checks on `MaskMath` (each shape's edge, softness, Invert, rounded corners, portrait boxes), the edits, Position steps and limits, box geometry, the JSON round trip and the 16 to 17 migration (a draft's JSON without `mask` opens unmasked); 60 checks on `MaskControl` (one undo step each, value ids, held steps, explanations, panel sync), the gesture arithmetic (move, handle, edges, band, pinch, snaps) and the stage's hit testing. The reference renders were drawn from the same arithmetic; the Done when's edge numbers were measured on them (edge within 1% of the box width, soft edge band within 2% of the shorter side).

### 2. The Done when, on a phone
1. Open `mask-check`: each corner overlay shows its mask as in the references (rounded rectangle, soft circle, inverted turned Linear, soft turned Mirror). Export 1080p30, frame at 1.0 s: edge within 1% of the box width on three samples, inside 253/255 or more, outside 2/255 or less away from the edge band, preview and export within 3/255 on 99% of pixels. The top risks: the shader's y flip (the Linear arrow's side), the turn direction, and the main clip's box on Fit.
2. Tap the middle overlay, Mask (after Green screen): the panel opens on Shape with None selected. Pick each shape: it appears at its defaults with its frame and handles; one undo step each. Edge softness, Invert, Rounded corners: live while dragging, one step on release.
3. Stage: drag inside moves 1:1; the corner handle sizes and turns; the edge handles size one side; two fingers pinch, twist and pan; SegmentTick at the centre, the flush side and 0/90/180/270 degrees; a tap outside the clip's box plays or pauses; no stand-in flash; Undo is ignored while a finger is down.
4. Position tab: Width, Height, Rotation, Move, Center; the limit toasts; a hold repeats and is one step.
5. Done: the frame goes, the mask stays. Undo after each edit takes exactly that edit away. An old draft opens unmasked.
6. `mask-main`: the Circle on the main clip shows the canvas picture around it; with a Color background the color; with Blur: black (delegated). A keyed clip plus a Circle: the mask cuts the keyed subject.
7. TalkBack: tiles read "Circle, 3 of 5, selected"; the Position tab is the whole no-drag route; the spoken result after a step; the clip's description gains "Mask: Circle".

### 3. Numbers to take (release or benchmark, the owner's phone)
- A masked 1080p overlay over the 1080p main video at 30 fps or more; janky frames under 5% for three 3 s mask drags.
- LeakCanary: open the panel, pick shapes, drag, Invert, switch tabs, Done, close the editor, five times.

### 4. Things that could not be verified
- Everything on a phone: the GL pass (orientation, the main clip's box through `Presentation` and `BackdropEffect`), the gestures and haptics, TalkBack, reduce motion, the panel's pinned tabs at 360 x 640.
- Delegated: Blur background under a masked main clip is black; the flush snap needs the shape's axes aligned with the box's; the guides draw the centre lines only; mask parameters are not keyframed.

## P4-07 · video filters and adjustments

Spec: `docs/ux/specs/P4-07-video-filters-addendum.md` (on `P2-04-image-tools.md`). Notes: `docs/TECHNICAL_DESIGN.md` → Video filters and adjustments. Screenshots (desktop renders, not a phone): `docs/ux/reviews/P4-07/`. Reference renders, photo path and video twin side by side: `docs/qa/references/P4-07-video-filters/`. Scenes: `--es memix.openEditor filters-check` (three main clips, the 1080p video, the grid picture and the patterned 3:2 picture, and a 5 s overlay video, no looks) and `filters-mixed` (the clips already differ: Cinema 80% with a vignette on the video, Mono on the patterned picture, nothing on the grid, Vivid on the overlay).

### 1. What was checked without a device
A throwaway JVM harness (not in the repo; compiles `:core:model` and `:core:domain`): 245 checks, all pass.
- **Parity (the Done when).** The video twin (`VideoLookMath`, line by line what the two shaders compute) against the photo path (`ImagePipeline`) on three procedural 1080 x 1440 pictures (a chart with a gray ramp, skin and color patches and a hue sweep; a hard-edged picture; a soft one): all 20 filters at 100% and 50%, the six adjustments at -100, 0, +100 and 50, and all six plus a filter together, 198 cases: worst mean difference 0.221/255 per channel, 100% of pixels within 6/255 (and within 3/255), worst single pixel 2/255. The same look at 2160 halved against 1080: 100% within 3/255 on the soft picture, 99.2% on the chart. The sharpen kernel's merged taps equal the full kernel, and the tap count stays within the shader's 9 for every size from 240 to 4320 px short side.
- Edits and model: the all-clips edit, the mixed-state write (one setting to every clip, the rest per clip), a clip and an overlay, a sound refused, new clips taking the shared look (none when mixed or empty), Split, Duplicate and Replace keeping it, geometry kept when the look changes, Reset per tab, the analytics ids each step logs, a neutral look saved as none.
- Filter then key: the matte is identical with and without the look. Limited range: a studio-swing source expanded to full range gives the full-range still's look within 2/255.
- Builds: `assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `verifySqlDelightMigration`, `bundleRelease` green.

### 2. The Done when, on a phone
1. **Same looks as the photo editor.** Open `photo-image-tools` and `filters-check`; for each of the 20 filters at 100%, and a sample at 50%, put the same still on a photo layer and as a main photo clip and compare (the main bar's Filters, a tile): same ids, same order, the same look. Export 1080p30 and pull the frame at 1.5 s: against the photo render at 1080, mean difference at most 2/255 per channel and 99% of pixels within 6/255 (the encoder's allowance); `docs/qa/references/P4-07-video-filters/filters-100-*.png` show what to expect. The six adjustments at -100, 0, +100 on the gray ramp.
2. **Main bar, every main clip.** `filters-check`, nothing selected: Filters (main bar, after Voiceover): the title reads "Filters, all clips", Filters tab, the strip shows the video's frame. Tap Noir: every main clip is Noir, the overlay is not; one undo step ("Filter, all clips"); Undo takes it from all three. Intensity: live while dragging, one step on release.
3. **A clip's own bar.** Tap the grid clip, swipe the bar to Filters (after Mask): the title reads "Filters"; Vivid on that clip only. The playhead jumps to the clip when it was outside it. The overlay's bar has Filters too and the look draws on the overlay only.
4. **Mixed.** `filters-mixed`, Filters from the main bar: no tile selected, no Intensity row, the hint under the tabs; Adjust shows the clip under the playhead. Tap Warm: all three clips become Warm, their sliders stay as they were. Drag Contrast: all three clips get that value, the filters stay.
5. **Adjust.** Brightness, Contrast, Saturation, Warmth, Sharpen, Vignette: live on the playing video (30 fps, no stutter), one step on release (steps of 10 with a keyboard or TalkBack). The first drag on a clip that has no look, or Sharpen from 0 on a clip with only color looks, builds one new composition (a one-off hitch, delegated); later drags are smooth.
6. **Reset** (header, per tab, for the panel's scope): Filters removes the filter, Adjust zeroes the six; one step; "Reset" in Undo.
7. **Other edits.** Add media after a look every main clip shares: the new clip has it; with different looks it has none. Split and Duplicate keep it, Replace keeps it, Ratio change leaves it. The timeline thumbnails show no color (geometry only). The clip's spoken description gains "Filter: Vivid" or "Adjusted".
8. **Pipeline.** A Fit clip (the 1080p video in 9:16 is a full-frame fit; the 3:2 picture is Fit with bars): the bars stay black and the vignette darkens the clip's edges, not the bars. A keyed overlay with a filter: the key is unchanged and the subject is graded. Blur background: the blurred copy has the look; under a keyed or masked clip Blur is black (P4-04, P4-03b).
9. **Old draft.** A draft saved before this build opens with no look; the media file's size and hash don't change.
10. **API 29.** The same on an API 29 emulator (the shaders are GLES 2).
11. **Analytics (debug log).** A tile: `tool_use` `filter` with the filter id (`none` on removal); each slider release: its own `adjust_*`; Reset: the ids that changed.

### 3. Numbers to take (release or benchmark, the owner's phone)
- A filter plus Adjust on the 1080p main clip with one 1080p overlay: preview at 30 fps or more (Media3 logs); an Adjust drag for 3 s three times: janky frames under 5% (`dumpsys gfxinfo`); the first five tiles within 300 ms of opening the Filters tab. Sharpen is the costly one (25 texture fetches per pixel at 1080 short side; 81 at 2160): **measure the 1080 and 4K sharpen cost on the benchmark build (`installBenchmark`), never debug**. If the preview can't hold 30 fps, the spec's lower-resolution fallback is not built; report the device.
- Editor equals export: a preview screenshot against the export frame, 99% of pixels within 3/255.
- LeakCanary: open Filters from the main bar and from a clip, change tiles and sliders, Reset, close the editor, five times.

### 4. Things that could not be verified
- Everything on a GPU: both shaders (pass 1's table lookup orientation, pass 2's generated kernel and the vignette centre), the live holder, the rebuild on the first drag, the effect order with a key, a mask and Fit, 8-bit rounding between the passes, API 29. The parity numbers are for the CPU twin; the twin is the shaders' math written out, not the shaders.
- The frame at the playhead for the tiles (read through the thumbnail reader), TalkBack, reduce motion, the pinned tabs at 360 x 640.
- Delegated: on an overlay the look runs after the scaling pass; the sharpen radius is capped at 3.99 px; the lower-resolution fallback is not built; Filters is after Mask on the clip bars (P4-16's tools are not built).

## P4-06a · video effects: the framework, Motion, Light and Color

Spec: `docs/ux/specs/P4-06-video-effects.md`. Notes: `docs/TECHNICAL_DESIGN.md` → Video effects. Screenshots (desktop renders, not a phone): `docs/ux/reviews/P4-06a/`. Reference renders (the CPU twin, 540 x 960): `docs/qa/references/P4-06-effects/`. Scenes: `--es memix.openEditor effects-check` (the 4 s scene clip, a caption "CHECK", a sticker item, no effects), `stack-two` (a zoom punch on lane 1 and a Deep-fry on lane 2 over the same second) and `stack-two-reverse` (the other way round).

### 0. Test media
Make the clip on a desktop (ffmpeg, not in the app) with `docs/qa/references/P4-06-effects/make-effects-check.sh 1 effects-check.mp4` and push it to `files/debug-media/effects-check.mp4`: 1080 x 1920, 30 fps, 4 s, no sound: a 12 x 12 grid of 90 x 120 px cells with a letter in each (row r starts at letter r), 7 colour bars under it, a white 120 px square that moves across and up and down. The same script with scale 0.5 and `png-seq` made the frames the references were drawn from. The draft carries 4 000 000 us and 1080 x 1920 as the measured facts.

### 1. What was checked without a device
A throwaway JVM harness (not in the repo; compiles `:core:model`, `:core:domain`, the project codec and `EffectSpans`): 140 checks, all pass.
- Envelopes: zoom punch at 80 ms is 1.35 at the default 70% (within 1%) and 1.0 at 600 ms; Steady ramps over min(80 ms, L/4); Decay about 2% at the end; Ramp full at the end then 0; intensity 0 is 0.
- Edits: landing at the playhead and ending at the end (under 0.5 s left, or past the end), the first free lane, Change effect keeping place, length and intensity, Intensity clamped, split, trim (minimum 0.1 s), move, duplicate and delete on effect items, a main-clip delete does not move effects, an unbuilt or unknown id adds nothing.
- The three-at-once rule: three overlapping are allowed, a fourth is not, back-to-back items don't count, a move onto three others exceeds.
- Persistence: effect items round trip through the project codec; a version-18 draft (no effect items) opens as version 19.
- The CPU twin (`EffectMath`): strength 0 changes nothing, deterministic, every one of the 15 changes the frame, opaque, the cover property (no canvas edge shows for Shake, Wobble, Bounce, Zoom punch, Slow push at three strengths over 400 time steps), size independence (a detailed frame at 540 x 960 against its half-size twin: mean difference under 6/255).
- Stacking: zoom then deep-fry differs from deep-fry then zoom (the references `stack-two-*.png`).
- **Photosensitivity** (WCAG 2.2 SC 2.3.1; frame-by-frame mean relative luminance of the scene with the effect, 30 fps, flashes counted as pairs of opposing changes of at least 10% of the range): Flash 100%: luminance 0.223 to 0.854, 1 flash; Flash default 80%: 1; two Flash items 0.34 s apart: 2; three: 3 (the most any second can hold). Light pulse 100% and default: the swell is under 0.10 on this scene (0.225 to 0.285), 0 flashes. The Glitch and Static plots belong to 06b.
- Builds: `assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `verifySqlDelightMigration`, `bundleRelease` green.

Not checked: **everything on a GPU** (all the shaders, the ping-pong targets, the grain texture, the glow's quarter-size passes, the framebuffer query), the live preview path on a player, the export, API 29, the tile frame read, TalkBack, reduce motion, LeakCanary, the timeline lane drawing and drag. The GLSL was not run through a validator.

### 2. The Done when, on a phone
1. **The shaders compile.** Open `effects-check`, add every one of the 15 effects once (Effects, a tile). Logcat tag `MemixPreview`: no shader or GL error; the preview shows each effect. A blank or frozen picture means a shader failed: note which.
2. **Each effect matches its reference.** For each of the 30 reference files (`<id>-100-<ms>.png`, `<id>-50-<ms>.png`) place the effect on a 2 s item at 1.0 s with the intensity (Intensity panel, steps of 10%: 100 and 50), pause at 1.0 s + the file's ms in the preview, and compare: the picture should match the reference up to the caption's font. Export 1080p30 and pull the frame at the same instant (`ffmpeg -ss <1.0 + ms> -i export.mp4 -frames:v 1 f.png`): scaled to 540 wide it matches the reference within 3/255 per channel for 99% of pixels (the encoder's allowance; the caption is the one difference). Preview and export frames equal within the same allowance.
3. **Zoom punch, the headline.** Scrub to 1.5 s, Effects, Zoom punch: the sheet closes, the item lands selected on a new violet lane (bonk, the lanes scroll to it, TalkBack says "Effect added"), 0.6 s long at 70%. At 80 ms into the item the picture is 1.35x (measure the grid cells: 90 px become 121.5 px at 1080 wide) and back to 1.0x at 0.6 s.
4. **Intensity.** Select the item, Intensity (3rd tool after Delete): the panel opens with the effect's name, the slider at 70%, one line of description; drag while the video plays: the picture follows live, one undo step "Intensity" on release (steps of 10 from a keyboard). 0% shows the video untouched (compare the exported frame with the unaffected one: identical).
5. **Change effect.** Change effect (bar): the sheet titled "Change effect", the current tile ringed white, a tap on it does nothing, another tile swaps it in place with the same length and intensity; one undo step.
6. **Stacking.** `stack-two` and `stack-two-reverse`: the two frames at 1.08 s differ, in lane order (references `stack-two-zoom-then-fry.png`, `stack-two-fry-then-zoom.png`). The caption "CHECK" is fried and zoomed with the rest. With a free export (the watermark on) the "Memix" mark is not fried or moved. Add a third overlapping effect: it lands. A fourth: nothing lands and the toast reads "Three effects at once is the most. Move one first." Drag an item onto three others, trim one to overlap three, duplicate one onto three: each is refused with the same toast and the item stays where it was.
7. **Ripple.** Delete the first main clip: the effect items keep their times.
8. **The sheet.** Tabs Motion, Light, Color only (no Glitch, Blur or Retro). Opens on Motion, then on the last tab for the visit. Tiles are the frame at the playhead with each effect at its peak; a tile not made yet is a plain square and still works. 3 columns at 360 dp; at 360 x 640 the grid scrolls. Spanish and Hindi at 200%: names wrap, the grid scrolls (desktop renders in `docs/ux/reviews/P4-06a/`).
9. **The lane.** The violet Effects lane, the effect's name on the item; trim handles and drag as every item; selected is white; an item past the end of the video has the wash.
10. **Old draft.** A draft saved before this build opens with no effects and no effect lane.
11. **Landing near the end.** Playhead 0.3 s before the end, Flash: it lands ending at the end, 0.25 s long. Playhead at the end: the same. A 0.4 s video, Slow push: 0.4 s long from 0:00.
12. **Analytics (debug log).** A tile: `tool_use` `effect_add` with `value` the effect id; Change effect: `effect_change` with `value`; an Intensity release: `effect_intensity`; Delete: `effect_delete` (not `delete`); moves, trims, splits, duplicates: the shared ids.
13. **LeakCanary.** Open the sheet, switch tabs, land, change, Intensity, delete, close the editor; five times: no leak (the tile frame reader and the tiles are released with the sheet).
14. **Flash rate.** Place three Flash items within a second: they land; a fourth within that second is refused with "Flashes can't come faster than three a second. Move one first." (also by move, trim, duplicate).
15. **Old debug scenes.** `ExportCheckProject` and `SampleProject` carry a 400 ms zoom punch that now draws: their frames around 3.5 to 4 s differ from older pictures; don't compare them with old references.
16. **Export draws what the preview draws.** Export `stack-two` with and without the watermark; frames at 1.08 s equal the preview's.

### 3. Numbers to take (release or benchmark, the owner's phone)
- Perf items to watch: shader programs compile on first use of each effect (a hitch the first time), and the passthrough blit runs when an effects pass is idle between items.
- Each of the 15 effects alone at 100% over the 1080p main clip with one overlay: preview at 30 fps or more (Media3 `MemixPreview` play-span lines); then three of the heaviest stacked (Glow, Deep-fry, Spotlight): 30 fps or more; janky frames under 5% (`dumpsys gfxinfo`) during a 3 s Intensity drag. **Glow (four passes, 16 reads per low-res pixel plus two 2 x reach + 1 tap blurs on a quarter-size copy) and Deep-fry (a 3 x 3 grain read per pixel and the 25-tap sharpen) are the costly ones.** If a phone can't hold 30 fps the spec's lower-resolution preview is not built: report the device and the effect.
- Export 60 s at 1080p30 with a Deep-fry and a Glow item over the whole video: time against the same export without effects.
- Memory: the three full-size targets and the grain texture (about 8 MB each at 1080 x 1920, plus 0.5 MB) are made on first use and released with the player.

## P4-06b · video effects: Glitch, Blur and Retro

Spec: `docs/ux/specs/P4-06-video-effects.md`. Notes: `docs/TECHNICAL_DESIGN.md` → Video effects, second batch. Screenshots (desktop renders, not a phone): `docs/ux/reviews/P4-06b/`. References (CPU twin, 540 x 960) and the luminance table and plots: `docs/qa/references/P4-06-effects/` (README there). Scene: `--es memix.openEditor effects-check` as in P4-06a (make the clip as in P4-06a → 0).

### 1. What was checked without a device
The same throwaway JVM harness as P4-06a (extended): 300 checks pass, including the luminance runs.
- The twins: strength 0 changes nothing, deterministic, every one of the 30 changes the frame, opaque; 540 x 960 against 270 x 480 agree for the 06b effects except Old screen (its stripes are whole pixels).
- Randomness: the frame index rounds the time to the nearest 1/30 s (0, 16 666 us, 16 667 us, 33 333 us, 1 s); Film grain's field changes 24 times a second; the same frame time gives the same Static frame whatever the time into the item; the next frame differs; Static's noise is zero-mean (mean luma within 3%).
- Glitch: bursts are 3 frames, never more than 3 in any 30 frames (3000 frames checked), about 3 slots in 4 hold one; 6 to 10 slices 2 to 9% tall, shift up to 8% of the width; outside a burst the frame is untouched; burst frames differ from each other; 800 ms is the middle of a burst.
- Shapes: RGB split moves red right of green and leaves green alone; Tear's band is 12% tall, centered at 600 ms and nearer the top at 300 ms; Pixelate's block is one colour and a tiny strength changes less than a big one; Blur, Radial blur, Smear, Soft focus remove detail; Tilt blur keeps the middle row sharp and blurs the top; Blur at strength 0.01 is nearly the sharp frame; Blur's numbers at 1080p (sigma 27 px, 6.75 in the copy, reach 21); Mirror at 100% is the left half mirrored, at 50% folds at three quarters; Fisheye keeps the corners.
- **Shader safety**, with no validator: the generated sources of all 13 programs were written out and read by a script (every declared uniform is used, no bare integer literal in a float context, no int variable outside a loop header or `float()`, no reserved word as a name): clean; loop bounds are constants (the Gaussian's reach is written into the source).
- **Photosensitivity:** every effect of the three tabs at 100% and with three stacked, and Glitch + Static + VHS: at most 1 flash in any second (table and plots in the references README).
- Builds: `assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `verifySqlDelightMigration`, `bundleRelease` green (see the commit message).

Not checked: **everything on a GPU** (all 13 new programs, the noise texture's `GL_REPEAT` read, the four-pass quarter-size chain, the shift uniforms), the preview's frame rate, API 29, the export.

### 2. The Done when, on a phone
1. **The shaders compile.** `effects-check`, add each of the 15 effects once (Effects: Glitch, Blur, Retro tabs). Logcat tag `MemixPreview`: no shader or GL error; each shows. A blank or frozen picture means a failed shader: note which.
2. **Each effect matches its reference.** For the 30 new reference files (`<id>-100-<ms>.png`, `<id>-50-<ms>.png`): add the effect as an item, set Intensity 100 or 50, **start the item at 0:00** for Glitch, Static, Film grain and VHS (so the hash sees the same time as the references), pause at the file's ms and compare; export 1080p30 and compare the frame scaled to 540 wide (99% of pixels within 3/255 for the effects with no noise; for Static, Film grain, VHS, Glitch the look and the amount of noise, not the grain; Old screen and VHS stripes can sit at another phase).
3. **Glitch.** A 1 s item at 70%: short bursts (about 3 a second at most) of sideways slices with red and blue split, the picture clean between them; the same frames on a second play-through and in the export.
4. **Tear.** A band 12% tall sweeps down every 1.2 s and shears sideways.
5. **Blur family.** Blur, Tilt blur (the middle band stays sharp), Soft focus (brighter, dreamy), Radial blur (streaks out from the center), Smear (horizontal): drag Intensity through 0 to 100% while playing; the picture follows with no jump at the low end.
6. **Retro.** VHS (scanlines, a band drifting up, noise, color fringes), Old screen (bent edges with a dark rim, scanlines, a vignette), Film grain (fine flicker 24 times a second), Fisheye (bulge, no edge shows), Mirror (the fold from the right edge to the middle with Intensity).
7. **Stacking.** Three at once with the heaviest (Blur, Radial blur, VHS): lands; a fourth is refused as in 06a.
8. **The sheet.** Six tabs: Motion, Glitch, Light, Color, Blur, Retro, each with five tiles; tiles are the frame at the playhead with the effect at its peak (Glitch at a burst's middle, Tear with the band at half height); at 360 x 640 the grid scrolls; Spanish and Hindi at 200%: names wrap (Desenfoque inclinado, Granulado de filme, Desfoque radial), tabs scroll sideways (desktop renders in `docs/ux/reviews/P4-06b/`).
9. **Old draft with a 06b id** (none exist yet): n/a. A draft from this build opened on 06a code would keep the items and skip them (not checkable here).
10. **LeakCanary:** open the sheet on each of the three new tabs, land, close the editor, five times: no leak. Also leave the editor with a Static or VHS item selected: the noise texture is released with the player (no GL error on re-entry).

### 3. Numbers to take (release or benchmark, the owner's phone)
- Each of the 15 new effects alone at 100% over the 1080p main clip with one overlay: preview at 30 fps or more (Media3 `MemixPreview` play-span lines); then three of the heaviest stacked (Blur x3: 12 passes; Radial blur + VHS + Blur): 30 fps or more; janky frames under 5% (`dumpsys gfxinfo`) during a 3 s Intensity drag. **Costs to expect** (per pixel of the full-size frame): Radial blur 16 reads, VHS 7, the Gaussian three 4 + 1 + the copy's 2 x 43 taps on a 270 x 480 copy, the rest 1 to 3. If a phone can't hold 30 fps, report the device and the effect (the lower-resolution preview is not built).
- Export 60 s at 1080p30 with Blur over the whole video against the same without effects.
- Memory: Blur, Tilt blur and Soft focus use the same two quarter-size targets as Glow; the noise texture is 64 KB; nothing else is new.

## P4-08 · transitions between clips

Spec `docs/ux/specs/P4-08-transitions.md`. Notes: `docs/TECHNICAL_DESIGN.md` → Transitions. Desktop renders of the UI (not a phone): `docs/ux/reviews/P4-08/`. Reference renders (the CPU twin, 270 x 480, one strip per transition at progress 25, 50 and 75% at its default length, plus the two scene pictures): `docs/qa/references/P4-08-transitions/`. **Nothing here has run on a GPU, a phone or an emulator: the shaders, the compositor input order (stage, overlays, main, partner) and the partner's timing are unverified on a device.**

Clips: `docs/qa/references/P4-08-transitions/make-transition-clips.sh <dir>` makes `transition-a.mp4` (lettered grid, moving white square, 440 Hz) and `transition-b.mp4` (colour bars, moving black square, 880 Hz), 6 s each; push both to `files/debug-media/`. Scenes (`--es memix.openEditor <name>`): `transitions-check` (both trimmed from 1.5 s: real footage each side of the cut at 3.0 s; a meme sound at 3.5 s), `transitions-hold` (3 s files: the edge frames are held), `transitions-photos` (two stills), `transitions-set` (Dissolve 0.5 s and Push left 1 s already set, a 1.2 s middle clip).

1. **Shaders compile.** Open `transitions-check`, select clip 1, Transition (swipe the bar), tap each of the 21 tiles in turn; logcat (`MemixPreview`, GL errors) must show no shader error for any of the 20. Top risk.
2. **Each of the 20 against its reference** at 25, 50 and 75% (export 1080p30, extract frames with ffmpeg at 2.75, 3.0, 3.25 s for 0.5 s; scale to 270 wide; 99% of pixels within 3/255). At the window start and end the frame equals plain A and plain B. Also `transitions-hold` (held edge, no judder at the cut), `transitions-check` (real footage both sides: the squares keep moving) and `transitions-photos`.
3. **Audio proof (the Done when).** On `transitions-check` export with each of the 20 at 0.5 s and 2.0 s and with none; decode each (`ffmpeg -i x.mp4 -f s16le -ac 1 -ar 48000 x.raw`): the none export minus each export is within -60 dB over the whole file; audio length within one frame of the video; no 1 ms stretch of digital silence within 1 s of the cut; 20 ms RMS within 0.5 dB of the tone on both sides. Repeat with a muted clip, a sped clip (after P4-09) and with the meme sound. The harness already proves the plan's audio fields identical (40 plans, difference 0.0); this checks the real graph.
4. **Length and sync.** Exported length with and without a transition is equal; the meme sound at 3.5 s is at 3.5 s in both.
5. **Preview.** Tap a tile: the cut plays once from 0.8 s before to 0.4 s after; a stage tap stops it; a second tap on the same tile replays with no undo step; a Duration release plays it. 30 fps or more through each window (play-span log, release or benchmark build); janky frames under 5% over a Duration drag. Blur through is the heaviest (49 taps).
6. **Rebuild feel.** Time from a tile tap to the first transition frame; Preview catching up shows after 1 s if slower.
7. **The cut's cue.** `transitions-set`: the chip sits on both cuts; select clip 1 or 2 and the adjoining chips go; reorder mode, a trim and a move hide it; zoom out until a neighbour is under 48 dp and it goes.
8. **Fit rules.** `transitions-set`: trim clip 2 to 0.9 s: the Dissolve shortens or Push left shortens with the 3 s toast, one Undo restores both; trim to 0.3 s: removed with the other toast. Split a clip with a transition: it stays on the right piece. Delete a neighbour: it goes. Duplicate: both cuts keep it. The last clip's Transition tool toasts; so does a cut with 0.04 s clips.
9. **Undo steps.** A tile, a release, None: one step each, named Transition, Transition length, Remove transition.
10. **Old draft.** Open a schema-19 draft: plain cuts, no tool error; save, reopen.
11. **Missing neighbour file.** The cut plays that clip as black without a crash. A held frame that can't be read leaves its side fading toward black (no crash).
12. **Flashing.** Dip to white shows one swell; Glitch cut at 0.4 s shows three short bursts.
13. **LeakCanary.** Open the panel, ten tiles, drag Duration, close; five times: no leak (the reader and the tiles are released with the panel). Export twice in a row: no leaked GL programs or decoders; the held-frame JPEGs are in `cache/transition-holds/`.
14. **TalkBack.** The clip says "Transition to next clip: Dissolve" last; its actions include Transition; the strip reads "Dissolve, 2 / 21".
15. **Decoder budget.** `overlay-perf` with a transition on a cut: the partner takes one decoder, so one overlay fewer may be skipped (toast).
16. **Flash-rate rule.** Two Glitch cuts within 1 s: the second tile tap is refused with the Flash toast and no step; a Dip to white beside Flash items counts with them (three events in any 1 s is the most). A trim that shortens a transition is never refused for that.
17. **Held-frame cache.** `cache/transition-holds/` names are stable across launches (no new files for the same cut after a restart) and files older than 7 days are gone after the first export or preview of a later run.
18. **Later refinements, not built.** The decoder budget takes one for the whole video while a partner exists; counting it only inside windows would free an overlay slot elsewhere.

## P4-09a · speed, constant 0.1x to 10x

Spec `docs/ux/specs/P4-09-speed.md` (09a part). Notes: `docs/TECHNICAL_DESIGN.md` → Speed. Desktop renders of the UI (not a phone): `docs/ux/reviews/P4-09a/`. Reference numbers and frames: `docs/qa/references/P4-09-speed/`. **What ran:** a desktop JVM harness (173 checks, scratchpad, not in the repo) over the model, the edits, the migration, the plan and Media3's own `SpeedChangingAudioProcessor` (pitch kept at 0.1x to 10x on a 1 kHz tone; length and A/V end drift; a negative control). **What did not run:** anything on a phone, an emulator or a GPU: that CompositionPlayer and Transformer play and export a speed item (it compiles against Media3 1.11.1), real A/V sync, the sound by ear at the extremes, the frame rate at 2x.

Clip: `docs/qa/references/P4-09-speed/make-speed-check.sh <dir>` makes `speed-check.mp4` (10 s, 1080 x 1920, source time burned in to the centisecond, a 1 kHz tone that steps down 3 dB each second and starts over every 5 s); push it to `files/debug-media/`. Scenes (`--es memix.openEditor <name>`): `speed-check` (three clips of the file: 0 to 2 s at 0.25x = 8 s, 2 to 6 s at 2x = 2 s, 6 to 10 s at 4x with Mute = 1 s; a meme sound at 8.5 s), `speed-plain` (the whole file at 1x: set the speed by hand), `speed-overlay` (the file at 1x and a half-size overlay of it at 2x, then a second overlay at 3.2 s).

1. **Speed in the export (the Done when).** Export `speed-check`: clip 1 is 8.00 s, clip 2 2.00 s, clip 3 1.00 s (11.00 s in all, within one frame each). Extract frames with ffmpeg: the burned-in number equals output time x speed within 33 ms (table in the references README). Cut each clip's audio: Keep clips keep 1 kHz within 1% and the level within 1 dB of the source; the Mute clip is under -80 dBFS RMS; the audio length equals the video's within 23 ms (ffprobe, then `ffmpeg -i x.mp4 -f s16le -ac 1 -ar 48000`). Repeat each speed alone on `speed-plain` (tiles 0.25x, 0.5x, 2x, 4x, 8x; slider 0.1x and 10x): length is source / speed.
2. **Preview.** Play each clip: the picture and the tone stay together (watch the burned-in number against the tone's level steps: the step lands when the number crosses a whole second). Seek into the middle of a 0.25x and a 4x clip: sound resumes in step. 2x and 0.5x of a 1080p clip at 30 fps or more (`MemixPreview` play-span lines, release or benchmark build). 10x: frames skip, the sound stays clean.
3. **Pitch by ear.** A voice clip at 2x and 0.5x: faster or slower, not a chipmunk or a monster. At 0.1x and 10x it is rough and the hint shows with Keep; Mute removes it.
4. **Mute.** Sound Mute on a clip: silent in preview and export; the Volume panel shows "Sound is off in Speed." at the top and its slider still moves; Keep again restores the sound; "Mute original audio" (the timeline toggle) and Volume 0 still silence it too.
5. **Lengths and ripple.** On `speed-plain` add a second clip: set the first to 2x, the second moves earlier; Undo once restores both. The meme sound in `speed-check` does not move when clip 1 changes speed (P1-06 rule).
6. **Overlay lane rule.** `speed-overlay`: select the first overlay, Speed, 0.5x: it now runs into the second, so it moves to another layer with the 4 s toast; the second does not move; one Undo reverses both. Speed on a clip whose end is past the video's: the past-end wash stays.
7. **Keyframes.** Add keyframes at 20% and 60% of a clip, set 2x: they stay at 20% and 60% of the new length (the diamonds move); one Undo restores the times and the speed together.
8. **Transitions.** Put a 2 s Dissolve between two clips of 4 s each, speed the first up to 8x: the transition shortens to what fits with the 3 s toast, in the same step. A transition on a 2x clip with spare footage plays its partner at 2x (the picture inside the window keeps moving at the clip's pace).
9. **Detach audio.** A 2x clip: Detach audio makes a sound clip whose Speed (Audio effects) reads 2x and plays in step with the picture within 33 ms. A 4x clip, a 0.25x clip and a Mute clip: the toast "Detach works at 0.5x to 2x with sound kept..." and nothing detaches.
10. **Trim and split.** Trim a 2x clip's end handle: the picture frame under the handle matches (the handle moves in what you see). Split a 2x clip at the playhead: both pieces keep 2x; the right piece starts where the left one stops in the source (the burned-in number is continuous across the cut).
11. **Slider.** Drag over the whole range: the readout moves with the speed and the resulting length; it snaps to 1x with one tick; double-tap the thumb: 1x; arrow keys step 0.1x up to 2x, then 0.5x; TalkBack reads "2x, 1.5 seconds". Dragging only moves the readout: the picture and sound follow after the release (the composition rebuilds); time the rebuild (Preview catching up shows after 1 s if slower). Janky frames under 5% over a 3 s drag (`dumpsys gfxinfo`).
12. **10-minute limit.** A 100 s clip: the slider's left end stops at 0.17x with no toast.
13. **Tiles and bars.** Tiles 0.25x 0.5x 1x 2x 4x 8x: the one equal to the speed is white, with another value none; tapping the selected tile does nothing (no step). The main bar's Speed (last tool) opens the clip under the playhead, or the nearest video clip when the playhead is on a photo; absent with only photos; absent on a photo clip's bar and on a clip whose file is missing. Back closes the panel, then the clip bar.
14. **Retime chip.** "2x" at the bottom-left of every sped clip, selected or not; hidden under 56 dp wide; the duration badge and the keyframe badge are not covered; TalkBack says "Speed 2x" after the keyframes.
15. **Reset.** Reset after changing speed and Sound: 1x, Keep, one step "Reset speed"; Reset with nothing set toasts "Speed is already normal." and records no step.
16. **Old draft.** Open a schema-20 draft: every clip at 1x, Keep; save, reopen. The new debug scenes save at schema 21.
17. **Leaks.** LeakCanary: open the panel, tiles, drag, Sound, close, five times; export twice in a row.
18. **Frame rate and slow-mo.** At 0.1x to 0.25x distinct frames are 3 to 7 a second and a caption or an overlay over the clip is redrawn only when a frame arrives: see whether the caption animation looks stepped; if so it becomes a ticket (a held-frame repeat in the composition).
19. **Not built here.** The curve tab, the six presets and the graph (P4-09b); reverse and freeze frame (P4-10: their fields are saved and ignored); the P4-16 pointer to Crop and Fill; a live preview while the slider moves.

## P4-09b · speed curves

Spec `docs/ux/specs/P4-09-speed.md` (Curve). Notes: `docs/TECHNICAL_DESIGN.md` -> Speed curves. Desktop renders of the UI (not a phone): `docs/ux/reviews/P4-09b/`. **What ran:** a desktop JVM harness (134 checks, scratchpad, not in the repo) over the curve math, the edits, split and trim, the overlay cut, the plan and Media3's own `SpeedChangingAudioProcessor` with the engine's provider and a tone. Audio numbers (4 s tone, 1 kHz, level steps each 0.5 s, 48 kHz): Media3 alone leaves 7 to 23 clicks per preset at the joins, up to 20225 of 32768 per sample step; with `JoinSmootherProcessor` none for the six presets and a custom curve. **Not run (no device or GPU here):** everything below.

Clip and scene: `speed-check.mp4` as in P4-09a (push it to `files/debug-media/`). `adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor speed-curve-check` opens three clips of the file: 0 to 4 s with Bullet (about 6.6 s long), 4 to 8 s with Pulse (about 4.0 s), 8 to 10 s with a custom curve of four points (0.5x, 3x, 0.3x, 2x). `speed-plain` is the same clip at 1x for building a curve by hand.

1. **A curve plays the same in preview and export (the Done when).** Export `speed-curve-check`. Per clip: the video length is within one frame of the panel's length caption (Bullet 6.63 s, Pulse 4.03 s on the JVM sums). Extract frames at ten output times of each clip: the burned-in source time equals the integral of the curve within one source frame (33 ms) and equals what the editor's preview shows when stepped to the same times (screen recording, stepped by the playhead). The tone's level steps (every second of the source) fall at the same output times in the preview and the export within 33 ms.
2. **Audio at the joins (by ear and by waveform).** Play the Bullet clip with headphones: where the speed changes there is a short dip in the level (the replacement for the spec's 10 ms crossfade), no click. If the dips read as a stutter on speech or music, say so: the follow-up is our own continuous time stretch. Check Mute silences it, Keep restores it, and Volume 0 still silences it. Look at the exported waveform around a join (Audacity or `ffmpeg -af astats`): no step over a quarter of full scale.
3. **Presets.** Curve tab: each of the six tiles draws its points and turns white; the clip's length and the graph's caption change; one Undo each. Pick the same tile again: nothing (no step). Move one point: no tile is white.
4. **Graph by finger.** Tap empty graph: a point appears on the curve (the shape is the same) and is selected; tap an existing point: it is selected (white, bigger); drag a point: LongPress haptic at pick-up, SegmentTick as it passes 1x, the curve and the length caption follow the finger, the stage changes on release; one Undo for the whole drag. End points move only up and down; an inner point stops 1% short of its neighbor. At 8 points a tap or Add point shows "That's the most points a curve can have." and nothing else changes.
5. **No-drag route.** Select a point with Previous and Next ("Point 2 of 5"); Time minus and plus move it 2% a tap, a hold repeats and ends in one step; Speed minus and plus move it one place on the speed grid; Remove point on an inner point removes it, on an end point explains "The first and last points stay. Move them instead."; Add point puts one in the middle of the longest gap. With TalkBack each point is a node "Point 2 of 5, 50 percent, 0.15x" with the actions Move earlier or later, Faster or Slower and Remove.
6. **Tabs.** A clip with a curve opens on Curve; a constant clip on Normal. Tap a speed tile while a curve is set: the curve goes and the speed is the tile's, one step; Undo brings the curve back. Reset clears both.
7. **Retime chip and spoken text.** A curved clip wears the speed dial alone on its chip (after the reverse icon when reversed); TalkBack reads "Speed curve" after the keyframes.
8. **Length and ripple.** Apply Bullet to the first of two main clips: the second moves later; Undo restores both. A sound on the timeline stays where it was (P1-06). Keyframes at 40% stay at 40% of the new length; Undo restores the times and the curve together. An overlay curved into its neighbor moves lane with the toast. A transition that no longer fits shortens with the toast.
9. **Split and trim.** Split a curved clip: the picture at the cut is the same frame on both sides, the pieces add up to the whole within about 1% (the cut re-eases the curve, a few points appear in the graph), the right piece plays the same curve. Trim the end and the start of a curved clip: the handle follows the finger, the frame shown is the one that will be the end, and the length after release is within about 1% of where it was let go. Drag a handle outward on a curved clip: the revealed footage plays at the speed of the end it grows from.
10. **Reverse with a curve.** Reverse a curved clip: the curve is over the picture in playing order, so a slow dip near the end of the original now comes near the start; the burned-in time still falls and the dip lands where the graph shows it.
11. **Detach audio** on a curved clip: the toast "Detach works at 0.5x to 2x with sound kept..." and nothing detaches.
12. **A transition beside a curved clip** (Dissolve, spare footage on both sides): the partner picture inside the window moves at the clip's edge speed; no jump at the cut beyond what a constant-speed clip shows.
13. **Preview speed and leaks.** Bullet and Pulse on a 1080p clip at 30 fps or more in a release-type build (`MemixPreview` play-span lines); a 36-piece curve (Pulse) rebuilds the composition in the same time as a constant speed does (measure the "Updating the preview" time); a drag of a point for 3 s, three times: janky frames under 5%. LeakCanary: open the panel, switch tabs, pick presets, drag, step, close; five times.
14. **Old drafts.** A draft saved before this ticket opens at 1x with the Normal tab; a draft with a curve opens on Curve; a damaged curve (fewer than 2 or more than 8 points) plays at the clip's constant speed.
15. **Length against Media3.** Log the built `EditedMediaItem` presentation duration against `retime.timelineLengthUs` for Ramp up, Bullet and a trimmed, reversed overlay with a curve: they agree within 1 ms.
16. **Ear test of the dips.** Play a curved clip on music and on speech through the phone speaker and through headphones (Bullet, Pulse, Ramp up): the dips at the joins must not read as stutter. Note which presets fail; the fallback is Mute or the continuous time stretch follow-up.
17. **10-minute limit.** On a 100 s clip, tap the 0.1x tile, pick a long preset, drag a point to make it longer than 10 minutes: each shows "That would make the clip longer than 10 minutes. Try a faster speed." and nothing changes.
18. **Rough edges known before the check:** a split or a trim of a curve is within about 1.2% of the length it was asked for (Ramp up cut half way, the worst preset); the played pieces are within 29.7 ms of source from the smooth curve on a 10 s clip (the bar is 33 ms; shorter clips drift less); dips at the joins (above); the curve's graph draws the smooth curve while the engine plays 5 to 35 pieces of it.

## P4-10 · reverse (60 s cap) and freeze frame

Spec `docs/ux/specs/P4-10-reverse-and-freeze.md`. Notes: `docs/TECHNICAL_DESIGN.md` → Reverse and freeze frame. Desktop renders of the UI (not a phone): `docs/ux/reviews/P4-10/`. Reference frames: `docs/qa/references/P4-10-reverse-freeze/` (made with ffmpeg's `reverse` filter as the stand-in for what the phone must show). **What ran:** a desktop JVM harness (86 checks: the frame and PCM mirroring, the burned-in source time falling one frame per frame, every edit, the plan swap) and the Gradle checks (`assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `verifySqlDelightMigration`, `bundleRelease`). **What did not run, and needs the owner's phone:** everything that touches a codec: the Transformer all-intra pass, the muxing, the AAC encode, playback of the copy, export equal to preview, and every time, memory and cache number below.

Clips: `docs/qa/references/P4-10-reverse-freeze/make-reverse-check.sh <dir>` makes `reverse-check.mp4` (10 s) and `reverse-long.mp4` (61 s): 1080 x 1920, 30 fps, the source time burned in as "03.27" and the frame number "f098", a sine sweep that falls from 2 kHz to 200 Hz every 10 s. Push both to the app's `files/debug-media/` (as the speed clip). Scenes (`adb shell am broadcast` / `memix.openEditor`): `reverse-check` (the clip, reversed), `reverse-plain` (two clips at 1x, 0 to 6 s and 6 to 10 s), `reverse-long` (61 s).

1. **Reversed plays smoothly (the Done when).** `reverse-check` in a benchmark build: the first play shows the clip's first frame (burned-in "09.97") and silence while the copy is made (the "Reversing" line only appears after a second); once ready it plays backward. Media3 logs: 30 fps or more, under 5% janky frames; record the fps. Screen-record and step frame by frame: the burned-in number falls by one frame (33 ms) per output frame, no repeat or skip over 10 s. The sound is the sweep backward (a rising pitch), no clicks.
2. **Scrub.** With the copy ready, drag the playhead across the clip: the right frame within 100 ms; no frames out of order.
3. **Time, memory, cache (record all of them, owner's phone, benchmark build).** Reverse the first 60 s of `reverse-long` (trim to 60 s first): time from the tap to ready, the peak of `adb shell dumpsys meminfo app.memix` while it runs (heap and native), the size of `files/../cache/reversed/*.mp4` (`adb shell run-as app.memix ls -l cache/reversed`; a debuggable build), and free space before and after. The estimates to compare with are in TECHNICAL_DESIGN (about 20 to 70 s, about 225 MB after, 450 MB peak); if the time is far above a minute on the phone, lower `FreezeReverseCatalog.MAX_REVERSE_SOURCE_US` and tell the PM (spec Question 1).
4. **All-intra honored.** Look for the log line "This phone's encoder didn't make every frame a key frame" (tag `MemixReverse`) on the first reverse. If it appears, the phone's encoder ignores `iFrameInterval = 0` and the reverse switches itself off: that phone needs the fallback (decode GOP by GOP) and the ticket must come back.
5. **Preparing state.** On a long clip the "Reversing 40%" line shows after a second, rises steadily, the other clips of the project play meanwhile (add a second clip), the reversed clip holds its first frame and is silent when the playhead reaches it, and a stage tap still plays and pauses; the line fades when ready; TalkBack says the percent at most every 25% and "Reversed clip ready" at the end.
6. **Cancel.** Turn Reverse off (tap the active tool) or Undo during preparation: the work stops at once (the log shows no "Reversed ... into" line, `cache/reversed` has no `.tmp` left, CPU back to idle).
7. **Trim reuse.** Reverse `reverse-check`, wait, trim the reversed clip shorter from either end: no "Reversing" line (the copy is reused). Trim it longer than its range (extend a handle), a new copy is made.
8. **60 s limit.** `reverse-long` (61 s): Reverse toasts "Reverse works on clips up to 60 seconds. Split this one first." and changes nothing, no step. Trim to 60.0 s: Reverse is allowed.
9. **Split a reversed clip.** The two pieces stay reversed; the left piece shows the later part of the source (burned-in 09.xx at its start). Undo restores one clip. Duplicate and Replace keep the flag.
10. **Speed with reverse.** Reverse a clip at 2x and at 0.5x: it plays backward at that speed, its length is unchanged, the sound follows (pitch kept); Mute silences it.
11. **Reverse in an overlay.** On a video overlay (Overlay tool), Reverse is in its bar after Speed; it plays backward over the main clip; the overlay and the main clip can both be reversed (two copies, one at a time).
12. **Transitions at a reversed clip.** A Dissolve between two reversed clips: the window shows the held edge frames (no backward footage beyond the range); no glitch at the cut.
13. **Export equals preview.** Export a project with a reversed clip: the export screen's progress covers the copy first (about the first 30% when a copy had to be made), the frames at five times show the same source time as the preview within one source frame, and the audio is the reversed sweep (look at the spectrogram: a rising line).
14. **Failure.** Fill the phone (or kill the codec by reversing a corrupt file): Reverse switches itself off with one toast ("Couldn't reverse this clip. Try again." or the space message), one undo step, no `tool_use`.
15. **Detach audio on a reversed clip** toasts "Reversed clips can't detach their sound. Turn Reverse off first."
16. **Freeze frame (the main clip bar).** `reverse-plain`, select clip 1, move the playhead to 3.00 s: Freeze frame. Three pieces plus the second clip; a 2.00 s still lands selected with the freeze icon chip, the project grows by exactly 2.0 s, later main clips move by it and a meme sound placed before does not; playback paused with the playhead on the still's start. The still shows the burned-in 03.00; the left piece ends at 03.00 and the right starts there (no gap or repeat, check the burned-in numbers); export: the still equals the source frame within 3/255. One Undo removes it and rejoins the clip.
17. **Freeze near the ends.** Playhead 0.05 s into the clip: the still lands before it with the first frame; 0.05 s from its end: after it with the last frame; no pieces under 0.1 s.
18. **Freeze outside.** Select a clip and move the playhead to another one: the tool toasts "Move the playhead onto the clip first." and records nothing. A photo clip and a freeze clip have no Freeze frame or Reverse in their bar.
19. **The freeze clip.** Trim its end handle: stops at 0.1 s and 10 s. Its bar has Split, Delete, Filters, Green screen, Mask, Transition, Duplicate, Reorder (no Replace, Volume, Speed, Reverse, Freeze, Detach). It takes a transition and a filter. A freeze on a clip with a filter keeps the filter. A freeze on a reversed clip shows the frame the viewer saw at the playhead.
20. **Freeze with a transition.** A clip with a Dissolve to the next one: Freeze in its middle: the transition is on the right piece (leading into the next clip), the two new cuts are plain.
21. **Old draft.** Open a schema-20 or earlier draft: no reversed clips, no freezes; save, reopen.
22. **Leaks.** LeakCanary: reverse, wait, un-reverse, freeze, undo, close the editor; five times; `cache/reversed` has no `.tmp` and no copy of a clip no longer in a project older than a week.
23. **Accessibility.** TalkBack: Reverse reads "Reverse, switch, on" with the click label "Play this clip forwards again"; after Freeze frame focus announces "Frozen frame added"; a reversed clip's description says "Reversed", a freeze "Frozen frame". Spanish at 200% font: "Congelar fotograma" wraps to three lines and the bar grows.
24. **Not built here / known limits.** The reverse space toast has no "Free up space" action (the toast has no action slot in the editor yet; the P1-02 wording is reused); extending a reversed clip past 60 s fails its copy and switches Reverse off; a source with more than two audio channels reverses with no sound; the copy is capped at 1080p and 30 fps; the all-intra copy is 30 Mbps and about 225 MB per 60 s; reversed copies are not removed at once when Reverse is turned off (they go after a week or at 1 GB).
25. **Project delete.** Deleting a project removes `media/<id>/`, freeze JPEGs included (check with `run-as` that the folder is gone); Undo of the delete within its window brings them back; Duplicate gives the copy its own freeze JPEGs.
26. **Encoder retries.** Look for the `MemixReverse` lines "All-intra ignored; retrying with a 0.033s key frame interval" and "Encoder refused 30 Mbps; retrying at 15 Mbps": either means that phone needed a retry (record which). Only a failure after both is the decode-GOP fallback case.
27. **Trim cap.** On a reversed clip trim an end handle outward: it stops where the trimmed source reaches 60 s (at 2x, 30 s on the timeline).

## P4-16 · Clip crop, rotate, flip, Fit or Fill, move and size

Engineer checks, not run on a device or emulator (none in this session). A JVM harness (not in the repo; it compiles the repo's `:core:model`, `:core:domain` and the engine planner) checks the geometry and shown size, the edits and their one-step shape, the same-shape and framing-keys refusals (volume-only keys don't refuse), Replace, the ratio rule for a moved clip, the eyedropper mapping, the mask stage box of a moved, scaled and turned main clip (and of a keyed one), `FramingMatrix`, the plan, and the transition partner's folded framing. `docs/qa/references/P4-16-framing/` are drawn from the same numbers on the desktop (CPU twin), not by the GPU.

Set up: `docs/qa/references/P4-16-framing/make-framing-check.sh framing-check.mp4` on a desktop (ffmpeg), push to `files/debug-media/framing-check.mp4`, then open the debug scene `framing-check` (eight 2 s clips, one per reference file in the table order; the overlay scene is the last clip).

1. **References.** Pause at 1.0, 3.0, 5.0 ... 15.0 s and compare each frame with its file (letters mirror; the triangle and the circle show the turn). Export and compare the exported frames at the same times with the preview (within 1% of the width, same orientation).
2. **Order.** Turn, mirror and crop go before the key, look, Fit or Fill, mask and framing: on clip 3 add Green screen (pick a color with the eyedropper: the picked point is the one under the finger) and Filters, and check they act on the cropped picture.
3. **Crop screen.** Select clip 1, Crop: no Straighten; the picture area is `surface-raised` until the frame shows; rotate, flip, the Canvas tile, Edges; Done is one step "Crop" (one Undo takes turn, flip and crop together); Close, back and Escape apply nothing. Reopening shows the saved crop.
4. **Fill or Fit.** The tool reads Fill on a Fit clip and Fit after; only that clip changes; framing resets; Undo restores the framing. A clip already the canvas's shape: `explain_clip_fit_same`. A clip whose keys move it: `explain_fit_keyed`; a clip with volume keys only switches. The Canvas panel's Fit or Fill sets every clip except those whose keys move them and resets framing; a mixed project has neither tile selected.
5. **Live drag.** Select a main clip at its standard place over a color or picture background: the preview may show "Updating the preview" once (the clip is rebuilt movable); then drag, pinch, twist and the handle: the picture follows the finger, frame, guides and bubble follow; one step "Position and size"; a tap plays or pauses; an unselected main clip takes no drag. Over Blur: the first drag shows on release (known limit), and a moved clip has black behind it (decision). A held Position arrow moves the picture live. Drag fast while paused: no stutter build-up (seeks are coalesced).
6. **Mask with framing.** Move, scale and turn a main clip, then open Mask: the mask's frame sits on the moved clip, and drawing matches the stage. Same on a keyed main clip while scrubbing.
7. **Keyframes.** Add a keyframe on a main clip, move it, scrub: preview and export draw the motion; a transition on a keyed clip does not pop at the cut, and over Blur the background doesn't change at the cut.
8. **Thumbnails and stand-ins.** The strip, Reorder tiles and the drafts cover are rotated and cropped like the preview; right after a crop the strip keeps its old tiles until the new ones fade in (never blank). An overlay cropped and mirrored: drag it, the stand-in under the finger is cropped and mirrored too. Effects and Transition tiles show the cropped clip.
9. **Replace** clears crop, turn and mirror and keeps Fit or Fill and framing. **Ratio change** with a moved Fit clip keeps it inside with the shared toast. TalkBack: the clip says Cropped, Rotated, Flipped, Moved or resized; Position is a custom action. Indonesian: Reset is spoken "Atur ulang posisi dan ukuran".
10. **Old drafts** open unchanged. **Leaks:** LeakCanary, open Crop, rotate, flip, Done, Fill, drag, close the editor, five times.

## P4-11 · Text animations (in, out, loop) and text Looks

Engineer checks, not run on a device or emulator (none in this session). A JVM harness (not in the repo; it compiles `:core:model`, `:core:domain` and the engine planner) ran 207 checks, all passing: every In and Out is identity at rest (p = 1, q = 0), every loop at time 0 (Shake included), the formulas at their named points (Pop 1.15 at 60%, slide offsets, Drop bounces to the floor three times, Fall fades only in the last 40%, Pulse 1.08, Wobble 4 degrees, Float 2%, Blink 30% alpha), Typewriter shows exactly floor(N/2) clusters at p = 0.5 and Erase ceil(N/2) at q = 0.5 on Latin, Devanagari, emoji and accented text, In plus Out never overlap, the same frame is the same answer in any evaluation order, Shake is bounded to 1.2% and equal at every speed, the edits and their caps (a caption of 0.1 s still takes one animation, no room next to a long other one), every look applies, keeps words, place, timing and keyframes and is recognised as current afterwards, Split keeps In and Loop left, Out and Loop right with the loop in phase, the planner carries the animations and cluster count, and the version-21 JSON of a caption decodes unanimated. **Flash check (WCAG 2.3.1):** every loop at Slow, Normal and Fast and every In and Out at its shortest scanned at 1 ms: Blink Fast is 2 cycles and at most 2 flashes in any second (Normal 1, Slow 1); nothing else changes luminance more than once.

Set up: open the debug scene `text-anim-check` (the lettered grid picture `grid-12.png`, pushed as for P4-02, held 4 s, six captions on six lanes, each already animated). Reference sheets: `docs/qa/references/P4-11-text-animations/`.

1. **Preview = export.** Play the scene; pause at 0.25, 0.5, 1.0, 2.0, 3.5 s and step; export at 1080p30 and compare the exported frames at the same times (within 1% of the width, scale within 2%). The same frame exported twice and the preview after a seek must be identical, Shake included. For the 22-id table of the spec, Clear a caption and set the one animation in the Animate panel; frames go to `docs/qa/references/P4-11-text-animation/<id>-<t>.png`.
2. **Typewriter and Erase.** On the Devanagari caption and the accented one: no line re-wraps or re-centres between the first and last frame; a Devanagari conjunct is never split; at p = 0.5 exactly floor(N/2) clusters show. The box (the boxed caption with Typewriter set) is whole from the first frame.
3. **Stacking.** A caption with a slide keyframe, Pop and Pulse: preview equals export; add Deep-fry or Shake from Effects over it: the animated caption is changed too. Rest state equals no animation (compare the first frame of a Pulse with the plain caption).
4. **Looks sheet.** Looks on a selected caption: ten tiles with your own words over your own frame (three columns at 360 dp, grid scrolls); current look ringed after applying; the animated looks wear the badge; a tap applies one step "Look", closes the sheet and plays once; Undo restores style and animations together; words, place, size and keyframes never move. Classic removes everything. Spanish, Hindi and 200% font: names wrap, tiles stay square.
5. **Animate panel.** Opens on the first tab with an animation, else In; None first; a tile is one step "Text animation" and plays the window once (In: start to 0.5 s past it; Out: 0.5 s before to the end; Loop: two cycles, 4 s at most); the chosen tile replays with no step; Duration releases one step "Animation length" (0.1 s steps, hidden on None); Loop shows Speed (not for Shake: the fixed-speed hint); Clear is one step, with nothing set it toasts; a caption with no room explains `anim_too_short`. A tap on the stage stops the play. At 360 x 640 Duration is under the fold.
6. **Edits.** Split a caption with In, Out and Loop: no animation at the cut, the loop continues in phase; Trim the end: the Out moves with it; Duplicate and Move keep them; a very short caption cuts In and Out to fit. Last style used: after a Pop caption, the next new caption pops too; None or Clear takes it out of the memory.
7. **Timeline and bar.** The animation cue (the `animate` glyph in `on-track`) on an item at least 56 dp wide, left of the keyframe badge, label cut before it; Animate shows its active look while any animation is set. TalkBack: "Animated: in Pop, out Fade" after the keyframes, a tab with an animation spoken "In, Pop"; the Looks tile spoken with "selected" or "with animation".
8. **Speed.** Four animated captions at once over a 1080p clip hold 30 fps in a release-type build (`installBenchmark`, `dumpsys SurfaceFlinger --latency`); janky frames under 5% during a 3 s Duration drag. The overlay redraws a full frame per frame only while an animation moves; an idle caption draws once (check the Perfetto trace is quiet when paused).
9. **Old drafts** open with no animation. **Leaks:** LeakCanary: open the sheet, apply, open the panel, tiles, Clear, close; repeat five times.
10. **Per-frame redraw numbers (record device, OS and build type: release or `installBenchmark`, never debug).** With 1 and then 3 animated captions over a 1080p clip: preview fps (`dumpsys SurfaceFlinger --latency <SurfaceView layer>`) and janky frames (`dumpsys gfxinfo`), and the export time of a 60 s video at 1080p30 with none, 1 and 3 animated captions (start to file written, logcat). Compare each with no animation; the redraw is a full-frame software draw and upload per frame, so a fall under 30 fps is the finding to report.
11. **Reveal clipping on Android.** A centered, multi-line caption (the two-line one in the scene, then a long one that wraps) with Typewriter and Erase: stepping frame by frame, earlier lines stay put and whole, the current line grows from its own left edge (never re-centres), the outline is not cut oddly at the cluster boundary, and an Arabic or Hebrew caption (typed from the keyboard) reveals from its right edge or, if it does not, the fallback to show it whole is the fix to make.
12. **Closing the Animate panel** (Done, back, Escape) while a tile's preview plays pauses the preview; a second tile tapped during a play does not pause between them.

## P4-12a · Stickers in video

Spec: `docs/ux/specs/P4-12-stickers-in-video.md` (video part). Notes: `docs/TECHNICAL_DESIGN.md` -> Stickers in video. References: `docs/qa/references/P4-12-stickers/`. Desktop renders: `docs/ux/reviews/P4-12a/`. Nothing here has run on a phone or emulator (cloud checkout). Debug build (`installDebug`): the fixture packs and the scenes' pictures are drawn on first use into `files/debug-media/stickers/`.

### 1. Checked without a device
A JVM harness (not in the repo; compiles `:core:model`, `:core:domain`, the planner and the fixture code): 93 checks, all pass. Frame lookup at the spec's times, the 100 ms rule, variable delays, landing length and span (3.6 s, 4 s, 10 s, 3 s, ends at the end), GIF and WebP header parsing, GIF encode then the engine's LZW decode (exact), trim, outward trim, move, split, duplicate and replace keep the loop phase, the 4-moving rule for add, move, trim, duplicate, stills uncounted, planner order and cut, opacity keyframes, a schema 22 sticker opens at 23.

### 2. Scenes
```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor sticker-loop-check
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor sticker-check
```
1. `sticker-loop-check`: pause, step to each time in the reference table; compare the number with preview and with an export (`memix.exportLatestDraft`). Trim, Move, Split as in the reference README.
2. `sticker-check`: four moving stickers at once over 1.0 to 5.0 s on four lanes plus stills. Play: 30 fps or more at 1080p (measure with `dumpsys SurfaceFlinger --latency`, release or benchmark build). Open Stickers, tap an animated tile: a fifth refuses with the toast, nothing lands. Five minutes of looping: memory flat (Android Studio profiler), LeakCanary quiet.
3. Stickers tool: tabs My stickers, Fixture reactions, Fixture motion (credit "Memix fixtures", play chips). Tap a tile: lands at the playhead selected with the bar, sheet closes, TalkBack says "Sticker added at ...". Gestures: drag, pinch, handle; Position and Opacity panels; each is one Undo step ("Position", "Size and rotation", "Opacity"). Opacity moves live.
4. Add from your files: pick a GIF, a WebP, a PNG (lands at once and joins My stickers, also in the photo editor for PNG); a JPEG (unsupported toast), a file over 15 MB or 2048 px, over 300 frames or 30 s, a damaged file: each toast, sheet stays open.
5. Replace (bar): new picture at frame 0 at the item's start. Delete from My stickers: long-press, Undo within 8 s.
6. Old draft check: open a draft saved before this build (schema 22): it opens, no stickers in video.

### 3. Measure on the phone (release or benchmark build)
- Open time: `adb logcat -s MemixVideoEngine:*` while landing a 1024 px GIF with 100+ frames, then scrubbing to it from 3 s away: the picture opens on a background thread about 0.5 s before the sticker shows; note how long a seek straight onto an unopened sticker shows no sticker (it appears on the next redraw).
- Decode cost: Perfetto trace of a paused scrub back and forth over a long GIF or WebP (300 frames, 1024 px): time per frame while playing forward, and the replay time of a scrub back to the start (up to 300 decodes); note the worst.
- Memory: Android Studio profiler, four moving stickers at 1024 px for 5 minutes: flat; and a broken file (a GIF with one byte flipped, a truncated WebP) must show no sticker and no crash in preview or export.

### 4. Known limits
Lane item shows the word "Sticker", not the picture. The drag stand-in shows the first frame. A very long animation scrubbed backward replays from frame 0 (up to 300 decodes). Ratio change does not re-fit stickers. The photo editor still uses its own sheet and strings until P4-12b.

## P4-12b · Stickers, photo editor

Spec: `docs/ux/specs/P4-12-stickers-in-video.md` (photo part). Notes: `docs/TECHNICAL_DESIGN.md` -> Stickers in the photo editor and the GIF export. Desktop renders: `docs/ux/reviews/P4-12b/`. Nothing here has run on a phone or emulator (cloud session).

### 1. Checked without a device
A JVM harness (not in the repo; compiles the GIF encoder files, the P4-12a `GifFrames` and `LzwDecoder` with a stub `Bitmap`, `:core:model` and `:core:domain`): 2,799 checks, all pass. Encode, then decode with the P4-12a decoder: flat images with up to 255 colors come back bit-exact (60 random cases, changed rectangles and transparent "same as before" pixels included); a gradient and noise stay within a mean error of 7.5 to 12 (dithered, 255 colors; the worst case for a palette); LZW at every code-width boundary, table-full resets and long runs (13 sizes, 4 contents, up to 200,000 pixels); 400 fuzzed files (1 pixel wide or tall, 1 to 9 frames, random alpha, all-white, 300 colors); refusals (0 or 70,000 px, negative delay, frame before begin, short frame, double begin, frame after finish); the file's structure (GIF89a, global table flag, NETSCAPE2.0 loop 0, every delay 5 cs, disposal 1, no comment or XMP block, a clean block walk). The domain: frame counts (1.2 s = 24, cut at 200), the plan for visible and hidden layers, the size guess growing with the size, the 480 and 720 output sizes. **Not run:** anything with Compose, Android or the decoders on a device: the canvas clock, the scene session, the encoder driven by the real renderer, MediaStore, the Exported loop.

### 2. Scene and exports
```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor photo-gif-check
# the hook renders without the sheet: JPG, PNG and GIF of the same draft, watermark off to compare, then on
adb shell am start -n app.memix/.android.MainActivity --es memix.exportPhoto photo-gif-check --es memix.exportPhotoFormat gif --ei memix.exportShortSide 480 --ez memix.exportWatermarkFree true
adb shell am start -n app.memix/.android.MainActivity --es memix.exportPhoto photo-gif-check --es memix.exportPhotoFormat png --ez memix.exportWatermarkFree true
adb logcat -s MemixPhotoExport:*   # then pull cache/photo-exports/* with run-as
```
`photo-gif-check`: a 4:5 canvas, the grid picture, the numbered `sticker-loop-check` at 200% (12 frames of 100 ms), the bouncing ball and the pulsing heart, a still skull. It is the debug scene of the video sync check drawn on a photo.
1. **Canvas plays.** The moving stickers play on open; the Pause / Play button sits at the stage's bottom-end corner (48 dp, `scrim` disc), above an open panel; Pause freezes every sticker on its frame, Play continues from there; the control is gone when the last moving sticker is hidden or deleted and back on Undo. With the phone's animator scale at 0 (Developer options) or "Remove animations", the editor opens paused on frame 0 and Play starts it. Adding a moving sticker restarts all loops at frame 0.
2. **Clock, not wall time.** Pause at any moment: the number on the loop sticker is the one the GIF has at that time (frame k of the GIF is at k x 50 ms, so the number is floor((k x 0.05 mod 1.2) / 0.1)). Compare the paused canvas with the GIF frame of the same time.
3. **Four at once.** Add a fifth moving sticker from the sheet: the sheet closes, the toast "Four moving stickers at once is the most. Remove one first." shows, nothing lands. A hidden moving sticker doesn't count. The same refusal and toast for Show (unhide) and Duplicate of a moving sticker when four already move; Undo and Redo only move between states that were allowed.
4. **Export sheet.** On this canvas: JPG, PNG and GIF segments, the hint under Format with JPG or PNG; GIF: "Up to 256 colors. Plays in a loop.", sizes 480 and 720 (default 480), no Copy, Save to gallery is the whole row; facts "GIF · 480 x 600 · 3.6 s" (the longest loop is the ball's or the heart's) and "About ..."; on a canvas with no moving sticker only JPG and PNG show, and a remembered GIF falls back to JPG. A 720 px GIF of a long loop over 10 MB shows the big notice and Save stays on; a loop over 10 s shows the cut notice and the file is exactly 10 s.
5. **Saving.** Tap Save: the button reads "Making GIF... n%", the bar fills monotonically, the controls are inert; Close, the scrim and back cancel at once with the toast "Export stopped." and no file left in `Pictures/Memix` (check the gallery and `adb shell ls /sdcard/Pictures/Memix`). Rotate the phone and leave the app mid-save: the save carries on and the Exported screen opens when it ends.
6. **The file.** `Memix_<yyyyMMdd_HHmmss>.gif` in `Pictures/Memix`, `image/gif`. `ffprobe -show_streams file.gif`: 480 x 600, 20 fps (every delay 5 cs), infinite loop, frames = length x 20, no metadata beyond the header. Opens animated in the gallery and in a chat app. Frame 0 against the PNG export of the same draft: mean error pinned at the first passing build (target under 6/255; compute with ImageMagick `compare -metric MAE`). The watermark is on every frame. The size is within 40% of "About ..." (720 px too): log lines `estimate ... actual ...` in `MemixPhotoExport`; the second export on the phone uses the measured rate.
7. **Exported screen.** The GIF loops at the screen's size; a tap on the picture pauses and plays (TalkBack action "Pause" / "Play"); with animations off it stays on the first frame until tapped; Share opens the system sheet with `image/gif`; the pill says "Saved to your gallery · GIF · 480 x 600".
8. **Stickers sheet in the photo editor (moved to the shared sheet).** My stickers with GIF, WebP and PNG, play chips on animated tiles; Add from your files (a GIF lands at once and joins My stickers, also in the video editor); the WhatsApp packs row under it while My stickers has stickers (its second line and the tap as before); the empty state with Remove background (a photo exists) or Add photo; Delete with Undo; a long-press menu; tabs for packs only when packs exist (debug fixture packs). Compare it with the video editor's sheet: same look.
9. **WhatsApp builder.** The builder lists only still PNGs: a GIF in My stickers is not offered (no tile, no disabled tile); a built pack reports `animated_sticker_pack` 0 (it is always static); the pack still opens in WhatsApp.
10. **Old drafts.** A photo draft with PNG stickers opens and exports as before; a draft from before this build (schema 23) needs no migration (no schema change).

### 3. Measure on the phone (release or benchmark build, name the device)
- Editor: four moving stickers at the sizes of the scene: dropped frames (`dumpsys gfxinfo` janky %) while playing; decoder cost per frame (Perfetto section around `frame()`); memory flat over 5 minutes (LeakCanary and the profiler): the frames are fresh bitmaps at display size, so churn is expected, retained memory is not.
- GIF export time and size: 480 and 720 px, a 1.2 s and a 10 s loop, on a 4:5 and a 9:16 canvas; note the two passes (the first tenth of the bar is the palette sample), peak memory (one scene bitmap plus the pixel array plus one frame in the encoder), and the cancel latency (should be under one frame's time, about the render time).

### 4. Known limits
The palette comes from up to 12 sample frames: a color that only shows in another frame maps to the nearest entry. A frame that can't be decoded keeps the one before. The Exported GIF loop uses the in-app decoder (up to 2048 px on the long side); a bigger one shows the still first frame. Canvas ratios taller than 9:16 at 720 px are the largest GIFs the screen opens.

## P4-13a · Video background removal for people (MediaPipe person segmentation, per-frame cache, low-res preview)

Spec `docs/ux/specs/P4-13-video-background-removal.md` (the 13a part). Notes: `docs/TECHNICAL_DESIGN.md` → Video background removal for people. Desktop renders of the panel (not a phone): `docs/ux/reviews/P4-13a/`.

**What ran (10 Dec 2026, a cloud session with no emulator and no phone):** the Gradle checks (`assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `verifySqlDelightMigration`, `bundleRelease`); a desktop JVM harness (1,242 checks: the mask codec round trip and fuzz, truncation never decodes, the cache layout and the 30 fps grid math, every edit, the gap rule of the writer, resume by existence, the cache trim keeping the kept folders); the Compose renders of the panel. **What did not run, and needs the owner's phone or the emulator:** everything that touches a codec, the model or GL: the decode, MediaPipe's masks, the shader, the Checkerboard view, every time and memory number, and the R8 keep rule. The mask orientation (the shader flips the mask's rows) and which MediaPipe output is the person (`confidenceMasks().last()`) are read from the library and the model card, not seen.

**Clips (desktop, no third-party footage).** `docs/qa/references/P4-13-cutout-video/make-cutout-check.sh <dir>` (ffmpeg and Python with Pillow) makes `cutout-check.mp4` (10 s, 1080 x 1920, 30 fps: a stylized person swaying on a flat green wall, a white square marker on the wall), `cutout-leaves.mp4` (the person walks out at 4 s) and `cutout-empty.mp4` (4 s, nobody). A cartoon may be found only in part: for the 98% numbers film one real 10 s clip against a plain wall and push it as `cutout-check.mp4`. Push all to the app's `files/debug-media/` (as the speed clip). Scenes (`adb shell am start ... --es memix.openEditor <name>`): `cutout-check` (the clip, no cut-out), `cutout-done` (the setting already in the draft, no cache: the cache-lost path), `cutout-leaves`, `cutout-empty`, `cutout-long` (the 61 s clip of P4-10; push `reverse-long.mp4`), `cutout-overlay` (the person clip as a full-frame overlay over `clip-1080p.mp4`). Failure cards without a real failure: `--es memix.bgRemoveFail <unavailable|offline|memory|storage|thermal|none>` (the P2-07 hook, now also for video; `off` clears it).

### 1. Steps (debug build first, then the benchmark build for step 14)
1. **The tool.** `cutout-check`: select the clip: Remove BG sits right after Green screen. Nothing selected: Remove BG in the main bar after Filters, before Speed; it selects the clip under the playhead. Select a photo clip or a caption: absent. The overlay bar of `cutout-overlay`: Remove BG after Green screen. Photo overlays: absent.
2. **One tap.** Tap Remove BG: the panel opens at once with "Removing the background… N%" and the hint "You can keep editing…"; the percent rises; the stage plays the cut frames and the original after them (move the playhead past the finished point: the person is not cut there yet). Logcat: `bg_remove` at the end with `success`, `duration_ms`, `clip_s`. Time to cut the 10 s clip: write it down (device, build type).
3. **Ready.** The View choice shows (Checkerboard by default): only this clip, the person on the checkerboard, the pill "Showing this clip only"; the wall is gone (at least 98% of wall pixels transparent) and the person is kept (98% of person pixels opaque) at five times (screenshots). In video: the composition as it will export. Remove cut-out in the header: one step, the panel closes, the clip is whole.
4. **Keep editing while it works.** Close the panel with Done mid-cut: the stage banner "Removing background N%" shows after a second, the clip wears the cut-out chip (icon only), the editor stays usable (trim another clip, add a caption). Export while working: the toast "Wait for the background removal to finish, or cancel it." and no sheet. After it ends: the Export sheet opens.
5. **Undo cancels.** Tap Remove BG, Undo at 30%: the work stops within a second, the clip is as before, no chip. Redo starts the cut again and continues from the cached frames (the percent starts above 0).
6. **A main clip hint.** The first cut of a main clip: the toast "The background is gone. Put a video behind it, or pick a color in Canvas." Change the canvas color in Canvas: it shows behind the person. Blur background shows black (the known limit shared with Green screen).
7. **Overlay.** `cutout-overlay`: cut the overlay: the 1080p clip shows through the cut; with In video on, the person is over the base clip.
8. **Speed, reverse, crop, split, trim reuse the cache.** On a cut clip: Speed 2x, Reverse (wait for the copy), Crop, Split, trim inward: no new work (no percent, no banner), the cut follows the picture. Trim outward past the cut range: only the new frames are cut (the status shows). Replace the clip's media: the cut-out goes.
9. **People gaps.** `cutout-leaves`: the person is cut until about 4 s and the frame is empty after it (a gap over 0.3 s empties). A missed frame inside a run keeps the picture (no flicker).
10. **Nothing found.** `cutout-empty`: the card "We couldn't find a person in this clip" with the photo hint; the step is undone; no Try again (the message says what to do instead). Failure cards: `memix.bgRemoveFail unavailable`, `offline`, `memory` show their cards with Try again; `storage` shows the plain toast; `thermal` shows the "can't remove right now" card. Every failure undoes the step.
11. **Over 60 s.** `cutout-long`: Remove BG shows "Background removal works on up to 60 seconds. Trim the clip first." and changes nothing.
12. **Cache lost.** With a cut done: Settings → Storage → Clear cache (or `adb shell run-as app.memix.debug rm -r cache/cutout`), reopen the editor: the cut starts again by itself with the toast "Redoing the cut-out for this clip." and the Export explains until done. `cutout-done` does the same from a fresh draft.
13. **Hot phone.** If the phone reaches a severe thermal status the status reads "Paused while the phone cools down." and the cut continues by itself (`adb shell cmd thermalservice override-status 3` then `reset`).
14. **Release build (R8).** `./gradlew :androidApp:installBenchmark`: repeat steps 2 and 3. If the debug build cuts and the benchmark build fails in native code, the keep rule in `androidApp/proguard-rules.pro` is not enough: read `adb logcat` for the missing class and widen the rule.
15. **Old drafts.** A draft saved before this build (schema 23) opens unchanged and saves as 24; open a 24 draft with cut-outs: the settings survive a save and reopen (cache intact: no redo toast).
16. **TalkBack.** The panel title takes focus; the percent is read at most every 25%; "Background removed from the clip" at the end; the clip's description ends with "Background removed"; Remove BG in the bar says "on" when the clip has one. 200% font: the panel scrolls (Spanish, Hindi).

### 2. Measure on the phone (benchmark build, name the device)
- Time to cut a 10 s 1080p30 clip (the Done-when number the PM judges); the same for 60 s. Decoder and model cost per frame: add a log line around `maskOf` if needed (not committed).
- Preview fps with a cut-out clip and one overlay: 30 or more (`dumpsys gfxinfo`, janky frames). The mask is one 8-bit texture upload per 30 fps frame; a mask file is read on the GL thread, a few KB.
- Memory flat: tap Remove BG, undo, tap again, finish, Done, close; five times (LeakCanary and the profiler). The model, decoder and codec are released in `use {}` blocks of the job.
- Cache size of the 10 s and 60 s clips (`du -sh cache/cutout`) against the estimate (typical 1.5 MB, worst 40 MB for 60 s).

### 3. Known limits
The edge is a threshold and a ramp in mask values on the 256-pixel answer (13b: the distance ramp at the output size). No Edge size, Steady edges or Brush UI. The export reads the same low-resolution cut. The clip chip has the icon, not the percent. Keep screen on while working is not wired. The Checkerboard view draws an overlay as a full-frame main clip. The cartoon fixture may not be recognized as a person.

## P4-13b · Video background removal: full-resolution export, refine, progress

Spec `docs/ux/specs/P4-13-video-background-removal.md` (the 13b part and "Amendments after the 13a review"). Notes: `docs/TECHNICAL_DESIGN.md` → Video background removal for people (P4-13b). Reference renders of the refine (CPU twin of the shader, not a phone): `docs/qa/references/P4-13b-cutout-video/`. Desktop renders of the panel: `docs/ux/reviews/P4-13b/`.

**What ran (11 Dec 2026, a cloud session with no emulator and no phone):** the Gradle checks listed in the handoff; a desktop JVM harness (distance field accuracy to a fraction of a mask pixel, the ramp widths 0.2% to 1.5%, Edge size moving the edge 0.2% a step, the same field read at 540 and 1920 wide agreeing, Steady edges lowering the edge change by at least 40%, the guided step staying inside the 6 px band, the edits and their caps, the cache key not moving with settings, the stage-to-picture mapping for Fit, Fill, overlay, Checkerboard and a turned clip). **Not run:** the shader, the strokes bitmap, the brush gestures, the export on any device.

**Scenes** (same `cutout-check.mp4` as 13a, see its section): `cutout-refined` (settings in the draft: Edge softness 0, Edge size +3, Steady edges 100%, one Erase and one Restore stroke; no cache, so it is made on open) and `cutout-framed` (a clip turned a quarter and cropped, with a cut-out, to check the brush lands where it is painted).

### 1. Steps (debug build; step 12 on the benchmark build)
1. **Progress bar and Cancel.** `cutout-check`, tap Remove BG: the panel shows the line "Removing the background… N%", a bar that fills with the real percent (no looping), the full-width Cancel and the hint. The clip's chip on the timeline reads the percent ("40%") from the first second, with the panel open or closed (on a clip 56 dp wide or more). Tap Cancel: the work stops within 1 s, the clip is as before (no chip), the panel closes, focus returns to the Remove BG tool. Logcat: `bg_remove` with `success=false`, `reason=cancelled`. A second tap continues from the cached frames (the percent starts above 0).
2. **Pill.** Ready on Checkerboard: "Showing this clip only" sits at the stage's top; a toast shows under it, never over it. In video: no pill.
3. **Edges tab.** Ready: tabs Edges and Brush stay in view while the controls scroll. Edge softness 0, 30%, 100% (`cutout-check`, a straight edge or the hair of a real clip): the edge goes from crisp to a wide soft ramp; dragging near 0 snaps with one tick. Edge size -5 and +5: the cut shrinks and grows by about 1% of the shorter side (a halo goes, hair is cut off). Steady edges 0 and 100%: the edge shimmers less at 100% with a little lag when the person moves fast. While a thumb is down the stage follows; on release one step "Cut-out edges" (Undo shows it, `tool_use cutout_adjust` with `value` `softness`, `edge_size` or `steady`). Double-tap a thumb: it goes to its default (30%, 0, 50%).
4. **Brush tab.** Erase and Restore, five sizes (Medium by default). One finger paints on the stage: a white translucent path shows while the finger moves; on release the preview rebuilds (the "updating" line may show) and the stroke is in every frame of the clip. A tap without moving plays or pauses. A second finger ends the stroke without painting. One step "Cut-out brush" per stroke (`tool_use cutout_brush`). Paint over the wall behind the person with Erase, then play: it is gone in all frames. Restore over a hole the model made. Past 2,000 points the toast "This clip has as many brush strokes as it can hold." shows and the stroke is cut off or dropped. In `cutout-framed` and on an overlay (View: In video and Checkerboard), the stroke lands under the finger: that is the picture mapping through a turn, crop and the overlay's placement.
5. **No zoom.** The spec asks for a pinch zoom of the stage (1x to 5x) and a Fit button in the Brush tab; neither is built (the preview is a SurfaceView, which Compose can't scale). Paint with the Thin and Fine sizes instead; the designer decides.
6. **Export matches the preview.** `cutout-refined` or a cut `cutout-check`: export 1080p. Compare 10 frames per clip against the preview at the same View (scaled to 1080): within 3/255 on 99% of the pixels outside a 6 px edge band; the export's edge no softer. Look for halos or a jagged edge where the guided step (export only, at most 0.3% of the shorter side, less at high softness and none from about 70%; none at Edge size 4 or more) pulls the edge toward the colors of the frame; if it looks wrong, set `CutOutMaskSource(guided = false)` in `Media3VideoEngine` to compare.
7. **Export time.** 10 s cut-out clip against the same export without it: at most 3 times. Write down the device. The Export sheet shows "Clips with a removed background take longer to export." when any clip has a cut-out.
8. **Free up space.** Fill the phone (or `memix.bgRemoveFail storage`): the toast "Not enough space to remove the background…" has a Free up space action that opens the phone's storage screen; absent where the phone has none.
9. **Cache and settings.** Change Edge softness, Steady edges, Edge size and add a stroke: no new work (no percent, no chip). Trim outward: only the new frames are cut. Replace the media: the cut-out and its strokes go. Undo the stroke: the stage shows without it.
10. **Old drafts.** A schema 24 draft (13a) opens unchanged: no migration (the settings and strokes fields were already in 24); a 13a draft shows the 13b look of its settings (the 13a threshold ramp is gone).
11. **TalkBack.** Tabs, the three sliders (steps land on 10% and on whole steps), Cancel, the brush mode choice and the size tiles are reachable; the percent is announced at most every 25%. The brush itself is the essential drag with no alternative (WCAG 2.5.7 exception). 200% font: Spanish and Hindi.
12. **Release build.** `installBenchmark`: repeat steps 1, 3, 4 and 6 (shader compile and R8).

### 2. Measure on the phone (benchmark build, name the device)
- Preview fps with a cut-out clip, Steady edges 100% (nine masks averaged and a distance field per new source frame on the GL thread, about 37,000 mask pixels): 30 or more; the cost per new mask frame: log the time around `CutOutRefiner.prepare` (average and worst over a 10 s clip at Steady 0% and 100%; not committed) and write it down with the device.
- Export time of a 10 s cut-out clip against the same without it (at most 3 times); the same with `guided = false` to see what the guided step costs.
- Memory flat across five cut, cancel, adjust and brush rounds (LeakCanary, profiler): the field arrays, the strokes bitmap (recycled after upload) and the textures are released with the effect.

### 3. Known limits
No pinch zoom in the Brush tab. The guided step is a conservative heuristic (colors one and a half mask pixels each side of the edge), unverified on a device. Frames not cut yet show the original, strokes included. The spoken clip description doesn't carry the percent while working (the polite announcements every 25% do). Strokes are not live: a stroke lands with the project (a short rebuild).

## P4-05a · Templates: backend and data layer (owner steps)

Spec `docs/ux/specs/P4-05-templates.md`. Notes: `docs/TECHNICAL_DESIGN.md` → Backend (Template preset) and Template catalog (P4-05a). Nothing here is applied to the live project from a cloud session. The screen is built by the next ticket step; until then the data layer is checked on the desktop only.

### 1. Owner steps (project `drnhpnixnewqjfmrchrr`; confirm the ref first)
1. **Apply the migration** `supabase/migrations/20261201100000_templates_poster_and_preset.sql` in the SQL editor (after `20261111120000_api_role_grants.sql`; rename the local file to the version Supabase assigns, as for the earlier ones). Check: `select column_name from information_schema.columns where table_name = 'templates' and column_name = 'poster_path'` returns a row; `select conname from pg_constraint where conrelid = 'public.templates'::regclass and conname like 'templates_%'` lists `templates_preset_shape`, `templates_active_has_poster`, `templates_poster_is_webp`, `templates_preview_is_mp4`. If the table already holds rows, `alter table public.templates validate constraint <name>` for each once the rows are fixed.
2. **Add the template categories** in the dashboard (`categories`, `kind = template`, English name required, the other four optional, ids `template_video_<x>` or `template_photo_<x>` so the chips know their side; P4-15 chooses the list).
3. **Upload each template's files** to the public bucket `media` with `scripts/media/upload_media.py` (keys are immutable; one year cache header): `templates/<yyyy>/<mm>/<id>-poster.webp` (WebP still, 9:16 for video, 4:5 for photo, at most 60 KB), `templates/<yyyy>/<mm>/<id>-preview.mp4` (muted, 3 to 6 s, at most 2 MB; check with `ffprobe`), and the files for `asset_paths`. Then insert the row (`poster_path`, `preview_path`, `asset_paths`, `preset` as in the design, license fields filled; CC-BY needs `credit`).
4. **Check as anon** (publishable key, from `.env` or the app's `local.properties`; do not paste it anywhere): `GET /rest/v1/templates?select=id,poster_path,preview_path&limit=3` returns the active rows; the same request for a row set to `is_active = false` (set it, request, set it back) returns nothing; `PATCH`, `DELETE` and `POST` on `templates` answer 401 or 403 (`42501`); `GET /storage/v1/object/public/media/<poster_path>` answers 200 with a `Cache-Control` of a year. Paste the requests (without the key) into the ticket's QA notes.

### 2. Checks on the phone, once the Templates screen exists (debug build, then a build with `memix.supabase.*` set)
1. **Fixtures.** Debug build with no Supabase settings: the Templates tab lists the two fixtures (Video and Photo sides, one each); their posters are plain rectangles and the preview says it needs the internet (the files do not exist). With the settings and an empty `templates` table the same.
2. **Real rows.** After step 1 above, with real rows: pull to refresh; the fixtures disappear and the rows show with posters; open one: the preview plays.
3. **Offline.** Airplane mode, restart: the list and an opened template still show from the cache; a category not opened before shows the offline line.
4. **Takedown.** Set one row `is_active = false`; after the next refresh (force with pull to refresh) it leaves the list; a Template screen opened before stays usable.
5. **Newer preset.** Set one row's `preset.version` to 2 (the constraint allows it): the app must not list it and nothing else changes.
6. **Language.** Slot labels and sample captions follow the app language; a language missing from the row falls back to English.


## P4-05a · Templates: the tab and the Template screen (UI)

Spec `docs/ux/specs/P4-05-templates.md`; notes in `docs/TECHNICAL_DESIGN.md` → Template catalog (P4-05a), UI half. Built in a cloud session with no emulator: only the desktop renders (`docs/ux/reviews/P4-05a/`) and a JVM harness of the ViewModels (24 checks) were run. Everything below is still to do on the emulator or the phone (debug build, or `installBenchmark` for 7 and 8). The pull to refresh the data-layer notes above mention does not exist: the spec has none; the lists refresh on open (6 h rule) and by Try again.

1. **Open.** `adb shell am start -n app.memix/.android.MainActivity --es memix.openTemplates list` (debug build, no Supabase settings): the Templates tab shows, Video side, All chip (the fixtures have no trending). A normal tap on the Templates item gives the same.
2. **Tab states.** Switch to Photo (4:5 cards) and back; the Video chip you picked is kept. Cards show the type word, and the length on video cards. A card pressed steps to a lighter gray. The heading scrolls away, the switch and chips stay.
3. **Paging.** Against a catalog with over 30 rows (a real project, or temporarily seed rows): scroll: the next 30 arrive when the last row is two rows away; at the end nothing more loads. Airplane mode mid-scroll: "Couldn't load more." with Try again.
4. **Offline.** Open Video and Photo online, open a template (let its preview play once), airplane mode, force-stop, reopen: list, posters and chips show within 1 s with "You're offline. Showing what's saved."; open the card: the poster and the preview (from the cache) play. A template never opened online says "Preview needs the internet." under its poster. A cold install in airplane mode: the centered offline state; online again: Try again recovers.
5. **Template screen.** Card tap: pushes over the tabs with no bottom nav; the preview is muted, plays three times, then pauses on its first frame; tap the picture or the control to pause and resume; the sound control toggles (and states "Turn preview sound on" in TalkBack); the app to the background releases the player, and back in the app it returns paused at the same place (item 12). With "Remove animations" on in the phone's settings it opens paused on the poster. Facts: type word, length (`0:06`), "2 clips · 1 caption", and "By ..." only when the row has a credit. Back (top-left and system) returns to the tab with scroll, side and chip as they were.
6. **Takedown.** Set a row `is_active = false` and refresh: it leaves the list; an open Template screen keeps working. Open a template id that was never saved (`--es memix.openTemplates <id>`) after takedown: "This template isn't available".
7. **Smoothness (benchmark build; name the device).** With 60 templates: scroll the grid with `adb shell input swipe` then `dumpsys gfxinfo app.memix` (janky frames under 5%); no frame drops when a poster arrives.
8. **Memory.** LeakCanary and the profiler: switch sides and chips, open and close five templates: the preview player is released each time (no ExoPlayer left), memory flat. The R8 release build runs Coil and Ktor (posters load): not verified in this session.
9. **TalkBack and 200% font.** Heading, switch, chips ("Trending, selected"), cards read "name, type, length"; the result count is spoken when a chip changes; Spanish and Hindi at 200%: nothing is cut off apart from the notes under Known limits.
10. **Analytics.** `adb logcat -s MemixAnalytics` (debug): a card tap logs `template_open {template_id, type}` once.
11. **Offline posters under R8 (benchmark build, for the End-of-build QA list).** Load a real poster online (a real catalog row), go offline, force-stop, reopen the tab: the poster still shows. This also proves Coil and Ktor survive R8.
12. **Preview player release.** Open a template, press Home (or open the editor over it): the ExoPlayer is released at once (no decoder held; `adb shell dumpsys media.codec` shows none from Memix); back to the screen: it returns paused at the same place.
13. **Chips from data.** Photo side with no photo templates in a category: that chip is not shown; with more than 30 templates every category with one shows.
14. **TalkBack card.** A card is read once ("name, type, length"), not name and badge words again.

### Known limits
- The grid does not cross-fade when a chip changes (spec Motion: 200 ms); it swaps at once.
- A category chip with no templates on the current side is hidden once the side's All list has fully loaded (item 13); before that every category of the side shows, and the empty-category line covers a chip that turns out empty. The chip row appears a moment after the grid on a cold first load.
- A failed refresh with rows on screen and a non-offline error is silent (no toast).
- At 200% font the Hindi heading still leaves a gap of about 50 dp above the switch (the Latin headings are fixed); the card badge wraps to two lines.
- iOS: the preview is a stub (poster and "needs the internet"); not compiled here (no macOS).

## P4-05b · Templates: slot fill and Open in editor

Spec `docs/ux/specs/P4-05-templates.md`; notes in `docs/TECHNICAL_DESIGN.md` -> Slot fill and Open in editor. Built in a cloud session with no emulator: only the JVM harness and desktop renders (`docs/ux/reviews/P4-05b/`). Debug build, no Supabase settings (the three fixture templates show). Push two short test videos first (one over 3 s, one under 3 s) and one photo to the gallery.

### A user fills a 2-slot preset and exports it
1. `adb shell am start -n app.memix/.android.MainActivity --es memix.openTemplates list`, Video side: open "Fixture: two clips and a caption".
2. Under "Your clips" two empty rows ("Your reaction", "The moment"); under "Your text" one empty field. Tap Open in editor: a toast "Add a clip for every slot" shows and the page scrolls to the first empty row.
3. Tap row 1, pick the longer video: the import sheet shows, then the row shows its first frame, its length and "Tap to change", with the note "Only the first 3 s are used". Row 2: pick the shorter video: note "This clip is shorter than the slot. It holds its last frame."
4. Type a caption (counter appears from 80 characters; stops at 100). Leave it empty once to check that no caption is added.
5. Tap Open in editor: the button shows the busy look briefly, the video editor opens paused at 0:00 on the result with the toast "Press play to see your meme. Everything is editable." Check: clip 1 is 3 s, clip 2 follows (held last frame to 6 s), the caption spans the 6 s at the top, a Record scratch sound at 1.2 s (starter pack must be installed), a zoom punch at 3 s. Play it.
6. Edit something (move the caption), then Export; open the exported file with ffprobe/the gallery: 6 s long, the caption visible, the sound audible. Back from the editor goes to the Templates list, not the Template screen.
7. `adb logcat -s MemixAnalytics`: `project_create` with `editor=video source=template template_id=00000000-0000-4000-8000-0000000f0001`.

### More checks
8. Green-screen fixture: pick one clip, Open in editor: the clip is the main video, the template's green clip is an overlay with its green removed. Photo fixture: pick a photo, title and subtitle fields (capitals keyboard), Open in editor: photo editor with the Demotivational format and the typed text; an empty subtitle adds no text layer.
9. Busy button: needs a template with a hosted asset (the green-screen overlay is local, so it never shows "Getting the template... N%"). With a real catalog row and the network off, tap Open in editor on a filled preset whose asset is not saved: the toast says to connect; turn the network on and tap again.
10. Picker: cancel it (the row stays); pick a corrupt or unsupported file (the row says it could not be used, plus the import sheet's line); fill the phone's storage (the toast "Not enough space" and the Free up space action).
11. Fill kept: fill slots, leave to the list, open the same template: the clips and captions are still there; force-stop: the fill is gone (check whether the leftover cleaner removed the unused `media/<id>` folder at the next start; not verified).
12. TalkBack and 200% font (es and hi): rows read "label, number of count, state"; the duration badge keeps its size; nothing is cut off; the Open in editor bar stays above the keyboard while typing.
13. Memory and smoothness (benchmark build, name the device): open and leave the Template screen five times, fill and open in editor: no leak (LeakCanary), the preview player is released when the editor opens; typing in the caption field does not drop frames (`dumpsys gfxinfo`).
14. Back while Open in editor runs (fill the preset, tap it, press Back at once, repeat 5 times): no crash; `adb shell run-as app.memix ls files/media` shows no folder of an unsaved project left after the next start; when the open did finish, the draft appears once in Drafts and a second open of the template starts with empty slots.
15. Fill template A, then fill a slot of template B: A's copies are deleted (`ls files/media/<A project id>` gone), and A shows empty slots again when reopened.
16. Open and leave the Template screen with its files already downloaded (or after a catalog refresh): the button never flashes "Getting the template... 0%".
17. Hindi, filled row: the gap before the danda in the "Only the first 3 s are used" note looks like a font-fallback problem; compare on the phone (design review note 2). TalkBack reads a filled video row with its length.

### Known limits
- The clip is copied at the pick, not at Open in editor (spec said at open): a template left after picking keeps copies until the leftover cleaner runs at the next start.
- No 500 MB trim of downloaded template files (`TODO(L-10)`) and no stall watchdog for a hung download (only the 120 s request timeout).
- Sound cues resolve only to starter-pack sounds; others are skipped silently.
- The Open in editor button uses the standard button height, not 56 dp.
- iOS: the fixtures' files are not bundled (stub); not compiled here.


## P4-14 · Meme shortcuts: Sound + zoom, Top & bottom, Beat markers

Spec `docs/ux/specs/P4-14-meme-shortcuts.md`. Debug draft `shortcuts-check` (`memix.openEditor` hook, as the other scenes): a 12 s click-track clip, a 3 s clip and a photo, and three effects over 6.0 to 7.0 s (for the refusal). Make the clip on the desktop and push it to `files/debug-media/shortcuts-check.mp4` (1080 x 1920, 30 fps, a tick every 0.5 s with the beat number burned in):

```
ffmpeg -f lavfi -i "color=c=0x202020:s=1080x1920:r=30:d=12" -f lavfi -i "sine=f=1000:d=0.03,apad=whole_dur=0.5,aloop=loop=-1:size=2e9" -t 12 \
  -vf "drawtext=text='%{eif\:floor(t/0.5)+1\:d}':fontsize=400:fontcolor=white:x=(w-tw)/2:y=(h-th)/2" -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest shortcuts-check.mp4
```

Check list (benchmark build for 11 to 13; name the device):
1. **Done when, Sound + zoom in one tap:** open `shortcuts-check`, Meme sounds, switch **+ Zoom** on, Add on a starter sound: one tap lands a meme sound at the playhead and a `zoom_punch` effect (600 ms, 70%) whose start equals the sound's; the effects lane slides in; both bonk; one Undo removes both, one Redo puts both back; Undo reads "Undo: Add sound and zoom". Logcat `Analytics`: `sound_zoom`, `effect_add value=zoom_punch`, `sound_add`.
2. The switch is off after leaving and reopening the editor, and stays on while the sheet is closed and reopened in one visit; hidden in an empty project; at font 200% it sits under the title; spoken "Add a zoom punch with each sound, switch, on" and a row's Add reads "Add X and zoom to video".
3. **Refusal:** playhead at 6.5 s, switch on, Add: the sound lands alone, the message "Sound added. Three effects already overlap here, so there is no zoom." shows, one step "Add sound" only.
4. A library sound not on the phone: the sound and the zoom land after the download; a failed download lands neither; a sound at the very end moves early and its zoom starts at the moved start.
5. **Top & bottom:** tool after Text (absent in an empty project); playhead in the 3 s clip: type, Next, type, Done. Both captions span 12 to 15 s on two text lanes at 0.25 and 0.75, the bottom selected, one Undo removes both. Skip the top: only the bottom. Both blank: nothing, no step. Back at step 1 commits the top only; Back at step 2 commits both. Classic font asks the keyboard for caps; the top caption stays on the stage during step 2. Playhead past the end: the last clip. Spanish ("Siguiente") and Hindi at 200%.
6. **Beats:** Beats tool after Voiceover opens the bar (the first time in a visit shows the 4 s hint). Play, tap the pad on 20 beats: 20 markers, none lost, triangles on the ruler as they land, one SegmentTick per tap; a tap within 100 ms of one adds nothing (the tap offset is not measured); the run is one Undo ("Undo: Beat markers"); paused tap adds one step each; Previous and Next jump in order and select (white, larger triangle); Remove takes the selected one or the one under the playhead; Clear all is one step; 500 markers then the toast; markers survive force-stop and reopen; an old draft opens with none.
7. Hairlines run through the lanes only while the bar is open. Drag a sound's end or start within `space-2` of a marker: it snaps with one SegmentTick (scrub snap: check 11). A tap on a triangle selects it and moves the playhead (no undo step). TalkBack: the playhead's action "Add beat marker here" adds one.
8. **Tap offset (QA measures it on the owner's phone):** play `shortcuts-check` and tap the pad on each tick for 40 beats (the owner taps); read the markers with `adb shell run-as app.memix cat` of the saved draft's `beatMarkersUs` (or step the ruler), subtract the nearest k x 0.5 s, and take the median error. `MemeShortcutCatalog.BEAT_TAP_OFFSET_US` ships at 0; set it only if the median is over 40 ms (a positive value moves markers earlier). Record the number and the device.
9. **Smoothness:** 500 markers, scroll and zoom the timeline: no visible lag, under 5% janky frames (`dumpsys gfxinfo`); the pad adds no visible lag during playback at 30 fps; tapping a marker in during playback does not rebuild the player (no stall).
10. **Leaks (LeakCanary):** open the picker, toggle the switch, land, undo; tap along 30 beats, Clear all, close; Top & bottom five times; repeat the whole sequence five times.

11. **Scrub snap:** with markers and the beat bar closed or open, drag the playhead (finger down on the timeline) slowly across a marker: the playhead sticks to it within `space-2` with one SegmentTick per engagement, and moving on releases it. A fling after lift-off never snaps. With no markers, scrubbing is unchanged.
12. **Spoken confirmation (TalkBack):** paused double-tap on the pad says "Beat marker added at <time>"; a tap-along run says "N beat markers added" when it ends (pause, 3 s idle, bar close, another edit, Undo, Redo, leaving the editor); a run of exactly one says the "added at" line. Logcat `Analytics` shows one `beat_marker count=N` at each of those ends, never lost.
13. **Designer's unrendered states (`docs/ux/reviews/P4-14/REVIEW.md`), on a device:** (a) picker switch off and on at 360 dp, Spanish and Hindi at 200% (switch under the title), state kept on sheet reopen and off after the editor is reopened; (b) landing with zoom: both bonk, one Undo, Effects lane slides in, spoken "{name} and zoom added at {time}"; (c) zoom refusal with three overlapping effects: sound alone plus the message; (d) ruler markers normal, selected, and 60 markers zoomed out, lines only while the bar is open; (e) beat bar on the phone: 120 BPM tap-along, hint stays 4 s, Back closes the bar, play paused on open, sound drag snaps to a marker; (f) Top & bottom result on two text lanes with the bottom selected, Classic caps keyboard, field name spoken at step 2 (if not, announce `quick_caption_bottom_hint`); (g) TalkBack on the pad; (h) main bar at 200% font: Add media still reachable.
14. **Top & bottom keyboard:** the field is multi-line with no IME action key; Enter is a new line and the button next to the field moves on (Skip, Next, Done).

### Known limits (P4-14)
- Marker nodes for TalkBack (one per marker) are not built; the pad, Previous, Next and the playhead action are the screen-reader routes, and the pad and run end now speak their result.
- The tap offset is **not measured**: `BEAT_TAP_OFFSET_US` ships at 0. While playing, the marker is stamped with the player clock sample read when the pad's press is handled (`Media3PreviewSession.sampleClock`), not the VM's last cached position. QA measures the offset (check 8).
- The beat hint reuses the explanation toast's 4 s (`BEAT_HINT_MS` was removed as unused).
- The IME action key of Top & bottom is not set: multi-line, no action key, the button moves on.
- Markers do not follow a main-clip edit (by design) and are not drawn dimmed past the end of the video (polish, skipped).
- Device numbers (tap offset, janky frames) are measured by QA; none was taken here.

## P4-15a · Template and sticker-pack loader with original fixtures

Script `scripts/media/intake_catalog.py`; notes in `docs/TECHNICAL_DESIGN.md` → CMS workflow; the skill `content-intake`. Nothing here touches the live project, and nothing here needs a phone: it is a desktop tool. Python 3.9+, ffmpeg and ffprobe (preview checks); Pillow only for `make_fixture_art.py`.

### 1. Checks done on the desktop (cloud session, 12 Dec 2026)
1. `python3 scripts/media/intake_catalog.py check content/intake/fixtures --dry-run`: 5 pass (3 templates, 2 packs); the table lists `source_url`, `license_type`, `license_proof` and `credit` for every item; nothing written.
2. `check content/intake/fixtures-broken`: exit 1, all 5 items refused with the reasons: missing proof and credit; royalty-free plus a YouTube source; preset.version must be 1 (also refused as 1.0 and 2), an unknown effect, a fractional time, a keying block on a preset kind, a bad photoFormat, a wrong category side; a 9:16 poster on a photo template and a preview with an audio track; a CC-BY credit that is only the title, a PNG named `.gif`, a GIF of 301 frames; a hand-set `id`. `approve --all` and `sql` on it approve and write nothing.
3. `approve content/intake/fixtures --all --by fixture`, then `sql content/intake/fixtures`: 5 items in `load.sql`. Editing an approved item (credit) makes `sql --dry-run` refuse it ("changed after it was approved").
4. `load content/intake/fixtures` is refused (fixture); `load --dry-run` prints every upload (key, size, type, cache header, public URL) and the SQL without a network call. On a copy with `"fixture": false`, `load` with no `.env` stops at the missing `SUPABASE_URL` and `SUPABASE_SECRET_KEY` before any request.
5. Local Postgres 16 (a throwaway cluster, API roles `anon` and `authenticated`, all migrations in order including `20261201100000` and `20261212100000`): the fixture `load.sql` applied twice (idempotent); 3 templates, 2 packs, 14 stickers, 3 categories; `template_preset_valid` true for all three presets; the bucket's `allowed_mime_types` includes `image/gif`; as `anon` the three tables read 3, 2 and 14 rows, an insert into `templates` answers `permission denied`, and a preset with a label that has no `en` is refused by `templates_preset_shape`.

### 2. Owner steps for P4-15b (real content)
1. Apply `supabase/migrations/20261212100000_media_bucket_allow_gif.sql` in the SQL editor of project `drnhpnixnewqjfmrchrr` (confirm the ref first), after the earlier unapplied migrations (`20261111120000`, `20261201100000`). Check: `select allowed_mime_types from storage.buckets where id = 'media'` lists `image/gif`.
2. Copy `content/intake/_template/` to `content/intake/<name>/` (its README says what to fill in; every example is refused until the TODOs are replaced) and fill `manifest.json` (`categories` of the batch), `items/*.json`, `files/`, `proofs/`. Never copy the fixtures: the loader refuses fixture content in a real folder. Proofs are text snapshots (URL, license text, date, author) or cropped images with no account names, emails or tabs; no browser screenshots of logged-in pages; keep a batch under about 20 MB, no raw originals. Each item needs its four license fields: `source_url`, `license_type` (CC0, CC-BY, own), `license_proof` (https URL or a file under `content/`), `credit`. Use no YouTube rips; items that need royalty-free or written licenses need your approval first.
3. `python3 scripts/media/intake_catalog.py check content/intake/<name>` until it exits 0; read `review.md`, open every source and proof, look at the posters, previews and stickers.
4. `approve content/intake/<name> --all` (or `--ids`), then `load content/intake/<name> --dry-run`, then `load content/intake/<name>` on the Mac that has `.env` (`SUPABASE_URL`, `SUPABASE_SECRET_KEY`); apply the written `load.sql` in the SQL editor. Template category ids must exist (the manifest's `categories` insert them).
5. After the next catalog refresh, open a template and a pack in the app (the fixtures disappear from the Templates tab once live rows exist). Commit `items/`, `proofs/`, `approvals.json`, `review.md`, `load.sql`.

### 3. Decisions for owner review
- **"Show every license field"** is the loader's table (`review.md` and the printed table), not an app screen: the app reads only `license_type`, `source_url` and `credit` of a template row and never `license_proof`, and the P4-05 spec shows only the credit line. The debug build's in-code fixtures are unchanged.
- **Accepted licenses** for templates and packs are the sound rule (CC0, CC-BY, own); royalty-free and licensed need your approval first.
- **Credit is required on every item**, own work included ("Memix"); the database requires it only for CC-BY.
- **Catalog size limits** that the app does not set: a sticker file up to 2 MB, a pack up to 40 stickers, a poster 240 to 1080 px wide.
- **Preview and poster shapes** follow the migration comments: muted H.264 preview of 3 to 6 s and 2 MB; poster WebP 60 KB at 9:16 (video kinds) or 4:5 (photo kinds).
- **L-05** is not approved and not built (flash check, CC-BY credit line in the app, Report pack); `RULE_HOOKS` in the script is where a flash check would go.

### 4. Known limits
- The preset checks mirror `template_preset_valid` and the app's `TemplateSpec` by hand; if either changes, the script's `preset_problems` must follow. Effect ids, style ids and photo formats are read from the app's own sources (`EffectCatalog.kt`, `TemplateCatalog.kt`); panels layout ids are a pattern (`cols|rows-2..6`, `grid-3..6`).
- The animated WebP and GIF readers look at the headers and frame tables only; they do not decode pixels, so a file that parses but cannot be decoded by Android is not caught. The first real pack should be opened in the Stickers sheet once.
- The debug assets bundled in the app (`androidApp/src/debug/assets/fixtures/templates/*-preview.mp4`) carry an AAC audio track and the photo fixture's poster is 9:16; the loader's own fixtures follow the migration rules (muted, 4:5). The app's bundled files were not changed.
- No flash check, no scan of the picture content, and no cross-check that a sound cue's sound is live in the `sounds` table (a warning names sounds that are not starter sounds).
- `fixture` folders are committed with their `load.sql`; do not apply it to the live project.
- `load.sql` is insert-only (`on conflict do nothing`) and `upload_media.py` skips a key that already exists without comparing contents: an edited item needs a `revision` bump (new id, new keys) and the old row set inactive by hand.
- Review fixes (12 Dec): ids are always derived (a hand-set `id` is refused); `month` must be `yyyy/01..12`; every key goes through `upload_media.check_key` in `check`, so `sql` and `load` refuse the same things; the approval hash covers `month` and `categories`; fixture content in a non-fixture folder is refused; a damaged manifest stops `sql` and `load`. Extra broken sets: `content/intake/fixtures-broken-manifest/` (bad categories, fixture leak) and `content/intake/_template/` (all refused).
