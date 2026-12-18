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

## P7-02b: the iOS shell (needs P7-02a)

Set up: build and run the `iosApp` scheme on a Face ID iPhone (iOS 17 or later), Release scheme for anything about feel. Record the device and iOS version. Spec: `docs/ux/specs/P7-ios-adaptations.md`; design: TECHNICAL_DESIGN -> iOS shell.

1. **Language row.** First launch: the Region sheet shows Region tiles, then a Language group with one row (the current language in its own script, "Change in Settings"). Tap it: iOS Settings opens on Memix's page and shows a Language entry (all five languages listed; check that `pt` offers Portuguese on a pt-BR phone). Pick Espanol: iOS relaunches Memix; every string is Spanish (Home, the Region sheet, a Compose string and an Apple one such as the share sheet). Switch back. `region_change` must not appear in the debug log for this.
2. **Portrait and iPhone only.** Rotate the phone on Home, an editor, the Exporting screen and the Exported screen: nothing rotates. On an iPad, Memix runs as a phone app (compatibility mode).
3. **Screen stays on.** Auto-Lock set to 30 s. (a) Record a voiceover for 45 s: the screen stays on, and locks 30 s after the take ends. (b) Start an export and leave the phone untouched: the screen stays on until Done or Cancel, then locks after 30 s. (c) Play the preview for 45 s: stays on; pause, and it locks after 30 s. Also press the side button mid-recording and mid-export, then wake the phone: no stuck "always on" afterwards (wait out Auto-Lock once more).
4. **Safe areas.** On Home, both editors, Exporting and Exported: the top bar sits below the Dynamic Island, the tool bar and Primary buttons above the home indicator (fill runs under it), the status bar is light, and a trim drag that starts at the left edge still works. With the keyboard up (caption field) no extra bottom gap.
5. **Swipe-back.** Pushed browse screens (Credits list, Templates detail, Sounds search results): an edge swipe pops with the interactive animation. Video editor, photo editor and Exporting: an edge swipe never leaves the screen (the top-left close button does). A panel or sheet registered after the lock may still close on a swipe; that is fine. If an edge swipe pops an editor, the "latest registered handler wins" assumption in `SwipeBackLock` is wrong: report it. **VoiceOver Escape** (two-finger Z scrub): in both editors with a panel open and with a sheet open it closes that panel or sheet; on a pushed screen it pops. If Escape does nothing in an editor, the lock swallows it: that is a bug for P7-02b (fallback: stop using a back handler and block only the edge pan with a UIKit gesture-delegate on the Compose view controller).
6. **Haptics.** A sound landing on the timeline, a trim hitting its limit, a long-press that lifts a clip, a finished export: each gives one tick, and no tick while recording. Say whether the success feedback at a sound landing feels too heavy against Android (the spec's fallback is a light impact).
7. **Font cap.** Settings -> Accessibility -> Display & Text Size -> Larger Text on, slide to the maximum (AX5), then AX2: Home, the Region sheet (Hindi too), an editor tool bar and the Export sheet look the same at AX3 to AX5 as at AX2, and nothing is clipped at AX2.
8. **Permission prompts.** With the phone set to Indonesian, then Hindi (per-app language is fine): the Photos add-only dialog, the microphone dialog and the tracking dialog show the translated text from `InfoPlist.strings` (the first two need P7-09a and P7-05a; the tracking one P7-08a2). No dialog asks for the full library or the camera.

## P7-08b: iOS platform services (needs P7-08a1, P7-02b)

Set up: build and run the `iosApp` scheme on an iPhone (iOS 17 or later), Release scheme. Record device and iOS version. Spec: `docs/ux/specs/P7-ios-adaptations.md` (sections 2 and 4). Design: `docs/TECHNICAL_DESIGN.md` -> iOS platform services (P7-08a1).

1. **Photo picker.** Create -> Video meme. The system picker opens with no permission dialog before it. Pick 3 items in a chosen order (a video, a photo, a HEIC photo): they land in that order. Then the same with 1 item (Replace) and Photos only (photo meme start). Cancel the picker: nothing happens, tapping again opens it. Pick a video that is in iCloud only (Settings -> Photos -> Optimize iPhone Storage): the import sheet shows at once (within 300 ms) with "Adding your media", the count, an indeterminate bar and Cancel, no percent; when the download ends the percent bar takes over and the video lands. Cancel during the download: back where you started, nothing added, nothing left in `tmp/memix-picks`. Airplane mode during the download: the partial-result screen says "Couldn't be read. If it's in the cloud, check your connection." With Reduce Motion on, the bar is still. Save the screenshots in `docs/ux/reviews/P7-08a1/`. Pick one over the size or length limit: the usual refusal shows.
2. **Document pickers.** My sounds -> Import audio: the Files picker shows audio only; pick an m4a and an mp3 from iCloud Drive and from On My iPhone. Video editor -> Stickers -> Add from your files: GIF, WebP and PNG are selectable, other types are not. Cancel gives no error.
3. **Copies and space.** After an import, the file is under `Library/Application Support/media/<project id>/` (Xcode -> Devices -> download container). Fill the phone nearly full and import: the space message shows, nothing half-written is left (no `.part` file). Cancel a 1 GB import: no `.part` left.
4. **Backup exclusion.** In the downloaded container check `media`, `sounds` and `mysounds` have the `isExcludedFromBackup` flag (`xattr -l` shows `com.apple.metadata:com_apple_backup_excludeItem`).
5. **Share row.** Export a video, on the Exported screen: tiles are Photos and More (WhatsApp absent).
   - Photos: the first save asks the add-only dialog (the text in the phone's language); after Allow, the tile opens the Photos app and the video is first in Recents. Deny: the tile is gone, More remains; the file is not lost. Tap Photos twice quickly: the video is saved once (check Recents has one copy) and Photos opens once (the screen ignores taps for 1 s).
   - More: the system share sheet opens with the video; send it to Messages and Save to Files; closing it returns to the Exported screen as it was. Check `share_target` (more, gallery) in the analytics debug log fires once per successful open only.
5b. **`photos-redirect://` is not documented by Apple.** It has opened the Photos app for years and many apps use it, but it is an App Review risk. If review objects, the fallback is dropping the open (the tile then only saves) or `UIApplication.open` of `photos-redirect://` replaced by nothing; decide with the owner. Also check the save-failure toast: refuse Photos (Settings -> Memix -> Photos -> None), tap Photos: "Couldn't save to Photos. Allow access in Settings." shows and the tile disappears at once.
6. **WhatsApp test (owner, 5 minutes).** With WhatsApp installed, set `WHATSAPP_ROUTE_PASSED_TEST` to true in `IosSharer.kt`, build, export a 15 s video, tap the WhatsApp tile. Pass: WhatsApp's chat picker opens with the video attached and playable. Fail (opens empty, shows a document, sends a file): set the constant back to false and say so in STATUS; the row stays Photos and More. Try a photo export too (`.wai`). Without WhatsApp installed the tile must not show.
7. **Network.** On the Sounds screen: airplane mode on -> the offline look shows within about 2 s; off -> it recovers. Turn cellular data off for Memix in Settings (no Wi-Fi): counts as offline.
8. **Output volume.** Volume buttons to zero, then play a sound preview: "Turn up your volume" shows once; later previews do not repeat it. With volume up it must not show. The session is activated before the read; note if the warning ever shows with the volume up.
9. **Sound preview.** Play, pause, resume, stop a sound; the waveform position follows; start a second sound over the first (the first stops); a call or Siri stops it; leave the screen: no audio continues and Instruments shows no leaked `AVAudioPlayer`. The ring/silent switch on silent still plays previews.
10. **Pasteboard.** Photo editor -> Copy: paste into Messages gives the picture, with transparency for a cut-out (PNG).
11. **Credits.** About -> Credits: the Fonts list shows all fonts and the license text opens; Open-source software lists the shared libraries (about 190, none Android-only such as media3 or ML Kit) and each license text opens. The Swift packages (Firebase, Google Mobile Ads, UMP) are added in P7-08a2.
12. **Calendar.** The drafts list dates on iOS show year-month-day in UTC days (stand-in); say whether the locale-aware format is needed before launch.
