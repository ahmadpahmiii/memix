# Phase 7 engineer hand checks

Runbook for the engineer's checks that need the owner's Mac and iPhone. P7-03a is written and compiled by CI only; nothing here has run yet. Record the device, iOS version and build type (a Release scheme, not Debug) next to every number.

## P7-03b: the video preview (needs P7-03a, P7-02b)

Set up: build and run the `iosApp` scheme on an iPhone (iOS 17 or later). Copy the same sample project to Android (emulator or phone) so timestamps can be compared. Android is the reference.

1. **Open and play.** Create a video meme from two videos of different shapes (a portrait and a landscape one) and a photo. Open it in the editor.
   - The first picture shows within 1 s of opening. The Preparing state is gone.
   - Play: the picture and the clip's own sound play; the playhead and time move smoothly; at the end playback stops on the last frame; Play again starts from 0:00.
   - Both videos are upright and fit (Fit) or cover (Fill) the canvas as on Android. Expected gaps against Android until P7-04a1: no background blur or color around a Fit clip (black), the photo's time is black, no captions, stickers, effects or overlays drawn.
2. **Scrub.** Drag the timeline back and forth over a 10 s clip. The picture follows within about 100 ms and nearest-frame jumps are fine; on release the exact frame shows (compare the frame to the same timestamp on Android).
3. **Frame accuracy against Android.** Seek (tap) to 0:00, 1.000 s, 2.500 s and the first and last frame of each clip, on both devices. The same frame content shows (use a clip with a running frame counter or a slate). Note every timestamp where the frame differs by more than one frame (33 ms at 30 fps).
4. **Edits.** Trim, split, reorder and delete a clip; change speed (constant and a curve preset). After each edit the old picture stays until the new one is ready, there is no flash of black, and the position and play state are kept. A speed edit changes the clip's length as on Android.
5. **Missing media.** Delete a clip's file from the app folder (or use a project with a missing copy): that clip plays black and silent, the rest plays, and the editor shows its missing-media notice.
6. **Memory.** In Xcode, Product > Profile > Allocations and Leaks on the device. Open the editor and leave it (Back) five times with the same project, playing a few seconds each time.
   - After the fifth leave, `AVPlayer`, `AVPlayerItem`, `AVMutableComposition`, `AVPlayerLayer` and `IosPreviewSession` instances are not growing run over run (Mark Generation after each open; the retained delta of a generation after the first should be about zero).
   - Leaks shows no leaked `AVPlayer*` or `AVComposition*` object.
   - If one stays alive, look for the periodic time observer (`removeTimeObserver` in `close()`), the end-of-item observer, or a Kotlin lambda held by an Objective-C block.
7. **The timeline scene.** Open a project with at least 10 clips (the timeline scene of `docs/qa/phase-6/engineer-hand-checks.md`, built by hand on iOS since the Android debug hooks are intents). The preview above the timeline plays while the timeline scrolls at 60 fps (Instruments, Animation Hitches, no hitch over 8.3 ms in a 10 s scroll).
8. **Calls that do nothing yet.** Drag the Volume slider, a text, overlay or Filters control: nothing crashes (the Xcode console logs `... does nothing on iOS until P7-...` once per call).

## P7-03c: timeline thumbnails (needs P7-03a)

9. **Tiles.** Open the project of check 1. Tiles appear on every video clip and the photo within about 1 s of opening, and keep filling in while the timeline scrolls and zooms; a tile that can't be read stays empty without a message. A portrait phone video's tiles are upright and a clip rotated or flipped in the editor shows rotated or flipped tiles, a cropped clip shows its crop (compare with Android).
10. **Memory.** Instruments, Allocations: scroll and zoom the timeline for 60 s. Memory stays flat after the first screens of tiles (no steady climb; no live `CGImage` growth). Switch to a project with another clip and back five times: no growth.
11. **Cancel.** Fling the timeline quickly: tiles for where it stops appear first, and the app stays at 60 fps (Animation Hitches). Leave the editor while tiles load: no crash, no log noise.

Known and expected on this build: no sound mixing (volume, fades, pitch; P7-06a), reversed clips are black (P7-05a), waveforms empty (stub), photos black (P7-04a1).

## Report

Fill in per run: device, iOS, build, item number, result, numbers (open to first picture in ms, scrub latency, leaked objects).
