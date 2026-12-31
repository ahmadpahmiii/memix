# Memix: the full test list

Made on 30 Dec 2026 from the tickets, the status board, the product plan, the screen specs and the code. 438 checks. **Nothing on this list has been tested by the person who wrote it.** Most features were only built and drawn on a computer, and never ran on a phone.

**How to read an item.** The box is for you to tick. `T-001` is its number and never changes. Then: how important it is, what you need, what to do, what should happen, and the ticket.

- **Must:** if this fails, do not launch. **Should:** fix it before launch if you can. **Nice:** can wait.
- **Needs:** any phone · any phone + USB to the Mac · a second phone · a Mac and iPhone · the Mac only · the live server · a real ad account · a paid reviewer · your own account (a website you sign in to).
- "Any phone" means an Android phone with Android 10 or newer. Use your best phone first, then an old one if you have it.
- **Do not try to do it all in one day.** Do the short list first, then all "Must" items, then the rest.

## Do these first (under an hour)

These find the worst problems. Do them in this order. If one fails, write it down and go on with the next. If Memix crashes in more than three of them, stop and let Claude fix it first.

1. T-002 · First start and the region sheet
2. T-026 · A photo meme in a few taps
3. T-050 · Remove the background of a photo
4. T-068 · Save the photo
5. T-184 · A template without internet
6. T-189 · The Google picture page
7. T-019 · Pick clips for a video
8. T-079 · Play and move in the video
9. T-081 · Split, trim, delete, move clips
10. T-106 · A text on a video
11. T-167 · A meme sound in time
12. T-134 · One-tap jokes
13. T-129 · Transitions
14. T-123 · Effects
15. T-140 · A censor that follows a face
16. T-100 · Steady video
17. T-097 · Backward video (only the 10 second clip now)
18. T-212 · Auto captions
19. T-223 · Only the voice
20. T-153 · The camera
21. T-229 · Export a video
22. T-232 · Leave Memix while it exports
23. T-237 · The watermark
24. T-241 · Share to TikTok, WhatsApp and the others
25. T-084 · Close Memix while editing; the draft is safe

**T-129 and the tests with an overlay decide something** (31 Dec 2026): the Media3 beta repaired their frozen preview on the emulator (BUG-012), and testers see neither tool until it also passes on a phone (P6-20). A build made on a computer shows both, so test them there. A preview that is brighter than the saved file is known (BUG-019).
26. T-342 · Watch a test ad, no watermark
27. T-335 · No internet
28. T-329 · The five languages (only Home now)

## Before you start

**1. Get the newest code.** Wait until L-74 and L-75 (hub, steps 2 and 3) are merged into `main`. Then, in the Memix folder on the Mac:

```bash
git checkout main && git pull
git config core.hooksPath .githooks        # once
./gradlew :androidApp:installDebug         # the normal test build, phone plugged in with USB debugging on
./gradlew :androidApp:installBenchmark     # the build like in the store: for speed and one full round
```

The two builds have the same name on the phone, so the second one replaces the first. For the iPhone: open `iosApp/iosApp.xcodeproj` in Xcode and run it.

**2. Files that must be on the Mac** (never in the repo; what goes where: `docs/CREDENTIALS.md`):

- `local.properties`: the path of the Android SDK, the Supabase address and its publishable key. Without them the online lists stay empty.
- `androidApp/google-services.json`: the real one, for Remote Config, crash reports and statistics.
- `.env`: the Supabase secret key, only for the scripts that approve shared items and hub posts. Also install `ffmpeg` and Python 3.

**3. Accounts you need open:** Supabase, Firebase, and private test accounts in TikTok, Instagram, WhatsApp and YouTube. AdMob, Play Console, Cloudflare and Apple are only for the last sections.

**4. On the phone:** Android 13 or newer for Auto captions. At least 10 GB free. The apps TikTok, Instagram, WhatsApp and YouTube.

**5. Pictures, videos and sounds to have on the phone:**

- [ ] Photos: a selfie, a group, a pet, an object, a street with a sign, a very big photo (12 MP or more), a small meme from a chat (about 500 pixels), a picture with no person, faces with light and with dark skin
- [ ] A person talking to the camera, 10 to 20 seconds, filmed upright
- [ ] The same, filmed on its side (wide)
- [ ] A person who walks and turns, 10 seconds
- [ ] A clip you filmed while walking, 10 seconds
- [ ] Someone who falls or jumps
- [ ] A person reading a text beside the camera
- [ ] A person talking while a song plays, and one next to a fan
- [ ] A 4K video with 60 fps, a 240 fps video, a video with no sound, a clip that came through WhatsApp
- [ ] A 10 minute video with people talking
- [ ] A green screen clip
- [ ] A song you may use, as a file, with its words as text. Also one mp3, wav and m4a
- [ ] A GIF, a moving WebP, a PNG with a clear background, a GIF over 15 MB
- [ ] A `.cube` color file

**6. A second phone** makes the community and hub checks real. Without one, use an emulator on the Mac.

## When something fails

Do not try to fix it. Write this, and go on:

> **T-000** · phone and Android version · build (debug or benchmark) and date
> 1. What I did, step by step
> 2. What happened, and what should have happened
> 3. Every time, or only once?
> 4. Screenshot or screen recording, and the file name if it is about an export

Send it to the Claude session that helps you. If you can, plug in the phone at once, so Claude can read the log.

**For the Claude session that helps the owner:**

- Read `CLAUDE.md`, `docs/qa/README.md` and the skill `qa-verification` first. The spec of each ticket is in `docs/ux/specs/`, the exact device commands are in `docs/qa/phase-<n>/engineer-hand-checks.md`.
- Go through the list item by item. The owner says what he sees; you set up, read `adb logcat`, and check files. Tick a box only when the owner or you really saw it work. Write the phone, the build and the numbers next to it.
- Write each failure in `docs/qa/bugs.md` with a number `BUG-001`, the T number, how bad it is (S1 to S4), the steps and the picture. Read first whether it is a known limit in the spec.
- Fixes go on a new branch from `main` with their own pull request, after the security review. After a fix, test that item again and add a line to `docs/qa/regression.md`.
- Never change a T number. A new check gets the next free number at the end of its section.
- The repo is public: no names, mail addresses, keys or private pictures in it.

---

## 1. First start, update and app basics

> Details: `docs/qa/phase-5/engineer-hand-checks.md` (P5-01), `docs/qa/phase-3/engineer-hand-checks.md` (P3-11), `docs/qa/phase-6/engineer-hand-checks.md` (P6-08).

- [ ] **T-001** · **Must** · any phone\
  Do this one first, if an older Memix is on your phone: keep some drafts, do not delete the app, and install the new version over it.\
  *Should happen:* All old drafts open and look the same. (P1-01, L-70)
- [ ] **T-002** · **Must** · any phone\
  Delete Memix, install it new, open it. (Deleting it also deletes your drafts.)\
  *Should happen:* Home shows, then one sheet "Region and language" with your phone's region and language already picked. No crash, no sign-up. (P3-11, P0-05)
- [ ] **T-003** · **Must** · any phone\
  On that sheet pick another region and another language. Tap Continue.\
  *Should happen:* The app changes language at once. The sheet does not come back after a restart. (P3-11)
- [ ] **T-004** · **Should** · any phone\
  Delete and install it again. Turn on airplane mode. Open Memix.\
  *Should happen:* The region sheet comes within about 3 seconds. Home works. (P5-01, P3-11)
- [ ] **T-005** · **Must** · any phone + USB to the Mac\
  Start with the test setting for Europe (command in P5-01, step 1). Answer Google's consent form.\
  *Should happen:* The form shows first, then the region sheet. Never both on top of each other. After a restart the form does not come back. (P5-01)
- [ ] **T-006** · **Should** · any phone + USB to the Mac\
  Same test, but change the language in the region sheet, turn the phone, and turn dark mode on and off while the form is open.\
  *Should happen:* The form shows once. Nothing hangs. (P5-01)
- [ ] **T-007** · **Should** · any phone\
  On a slow connection, tap Continue fast and open an editor.\
  *Should happen:* The consent form never comes over the photo picker or an editor. (P5-01)
- [ ] **T-008** · **Must** · any phone\
  Close Memix, wait, open it again from the icon. Do it 5 times.\
  *Should happen:* It opens each time. Home shows in about 1.5 seconds or less. (P6-02)
- [ ] **T-009** · **Should** · any phone\
  Look at the icon on the home screen, in the recent apps, in Settings and on the start screen.\
  *Should happen:* Blue sound pill on black. Nothing cut off. No old "M". (P6-08)
- [ ] **T-010** · **Nice** · any phone\
  Turn on themed icons (Android 13 and newer).\
  *Should happen:* The icon has one color and you can still read it. (P6-08)
- [ ] **T-011** · **Should** · any phone\
  Tap all five places in the bottom bar. Use the phone's back button on each.\
  *Should happen:* The right screen opens. Back goes to Home, then leaves the app. (P0-05)
- [ ] **T-012** · **Should** · any phone\
  In the phone's settings choose the three-button navigation. Look at Home, both editors, the template screen and full screen.\
  *Should happen:* The phone's buttons never cover a Memix button. (L-15, L-27)
- [ ] **T-013** · **Should** · any phone\
  Close sheets by dragging down slowly, and by a quick flick.\
  *Should happen:* They close. A very short drag springs back. (Audit 23 Dec)
- [ ] **T-014** · **Nice** · any phone\
  Press and hold the Credits row, an empty photo slot and a panel photo tile.\
  *Should happen:* Each shows that it is pressed. (Audit 23 Dec)

## 2. Home, Create and sharing into Memix

- [ ] **T-015** · **Must** · any phone\
  Look at Home.\
  *Should happen:* Video meme, Photo meme, Meme templates and Trending sounds show. Pictures load. Nothing overlaps. (P0-05, L-03, L-25, P3-14)
- [ ] **T-016** · **Should** · the live server\
  Tap a sound in Trending sounds on Home. Then add it to a video.\
  *Should happen:* It plays, then it is in a new video meme. (P3-14, P3-15)
- [ ] **T-017** · **Should** · any phone\
  Tap a template on Home, and "See all".\
  *Should happen:* The template opens. "See all" opens the Templates tab. (L-03, L-25)
- [ ] **T-018** · **Must** · any phone\
  Tap Create (+).\
  *Should happen:* You see Video meme, Photo meme, Record with the camera, Start with a blank canvas, Tell a chat story, Start from a template. Each one opens the right thing. (P0-05, L-39, L-64)
- [ ] **T-019** · **Must** · any phone\
  Create, Video meme: pick 3 videos and photos in a special order.\
  *Should happen:* No permission question. The clips are in the order you picked. (P1-02)
- [ ] **T-020** · **Should** · any phone\
  Pick a very big video. Tap Cancel while it is copied.\
  *Should happen:* You see the progress. Cancel stops it and leaves no draft. (P1-02)
- [ ] **T-021** · **Should** · any phone\
  Open the picker and go back without picking.\
  *Should happen:* You are back where you were. No empty draft. (P1-02, P1-04)
- [ ] **T-022** · **Must** · any phone\
  In the gallery, share one photo to Memix. Do it with Memix closed, on Home, and with an editor open.\
  *Should happen:* Memix asks "Video or Photo meme" and starts with the photo. The open draft is kept, with the last words you typed. (L-13)
- [ ] **T-023** · **Should** · any phone\
  Share one video, then three mixed items to Memix.\
  *Should happen:* A video meme starts with them. (L-13)
- [ ] **T-024** · **Should** · any phone\
  Share a photo to Memix while an export is running. Share twice quickly.\
  *Should happen:* The export goes on. The new meme starts after you leave the export screen. (L-13)
- [ ] **T-025** · **Should** · any phone\
  After sharing, tap the Memix icon.\
  *Should happen:* The same Memix is there. Not a second one, and the photo is not added twice. (L-13)

## 3. Photo meme: start, text and layers

> Details: `docs/qa/phase-2/engineer-hand-checks.md`. Specs: `docs/ux/specs/P2-*.md`, `L-23-fast-memes.md`, `L-72-tool-bars-meme-first.md`.

- [ ] **T-026** · **Must** · any phone\
  Home, Photo meme, pick a photo, pick Classic, type, Next, type, Done.\
  *Should happen:* A meme with two texts in about five taps before typing. The keyboard opens by itself. (L-23)
- [ ] **T-027** · **Should** · any phone\
  Do the same with Caption bar, Demotivational, Panels and Bubbles.\
  *Should happen:* Each look fits the photo. One Undo takes the look away. (L-23, P2-02)
- [ ] **T-028** · **Should** · any phone\
  In Panels, fill the cells with photos. Drag a divider. Move and zoom a photo in its cell.\
  *Should happen:* It follows your finger. Photos never leave an empty edge. (P2-02)
- [ ] **T-029** · **Should** · any phone\
  In Bubbles, add a bubble, type, change its shape, drag its tail.\
  *Should happen:* The bubble grows with the text and the tail points where you put it. (P2-02)
- [ ] **T-030** · **Should** · any phone\
  Switch between all formats, then press Undo until the start.\
  *Should happen:* No text or photo is ever lost. (P2-02)
- [ ] **T-031** · **Must** · any phone\
  Look at the tool bar with nothing selected.\
  *Should happen:* You see Formats, Text, Stickers, Add photo and Remove BG first. Improve holds Light, Erase object and Make HD. (L-72)
- [ ] **T-032** · **Should** · any phone\
  Open Improve, use a tool, go back. Do it with the photo selected and not selected.\
  *Should happen:* Back returns to the same place in the bar. (L-72)
- [ ] **T-033** · **Must** · any phone\
  Add text. Move it, make it bigger with two fingers, turn it, edit it, delete it.\
  *Should happen:* It follows your fingers with no delay. (P2-03, P1-10)
- [ ] **T-034** · **Should** · any phone\
  Change the font, color, outline, shadow and box of a text.\
  *Should happen:* Each change shows at once. A soft shadow is really soft. (P2-03, P2-11)
- [ ] **T-035** · **Should** · any phone\
  Try the nine new fonts, left and right alignment, letter and line space, Curve and Glow.\
  *Should happen:* All look right. Dragging Curve on a long text follows your finger. (L-44)
- [ ] **T-036** · **Should** · any phone\
  Add a second photo as a layer. Move it, turn it, make it see-through, copy it, delete it.\
  *Should happen:* It lands on top and acts like any layer. (P2-13, P2-01)
- [ ] **T-037** · **Should** · any phone\
  Open Layers. Change the order, lock one, hide one.\
  *Should happen:* A locked layer does not move and Memix says why. A hidden one is not in the export. (P2-01)
- [ ] **T-038** · **Should** · any phone\
  Change the canvas shape (9:16, 1:1, your own size). Set a color and a picture as background.\
  *Should happen:* Everything stays inside the frame. One Undo brings the old shape back. (P2-01, P2-12)
- [ ] **T-039** · **Should** · any phone\
  Start with a blank canvas, add nothing and leave.\
  *Should happen:* No empty draft is left. (P2-03, P2-02)
- [ ] **T-040** · **Must** · any phone\
  Make 10 changes. Press Undo 10 times, then Redo 10 times.\
  *Should happen:* Every step goes back and comes again exactly. (P1-07, P2-01)
- [ ] **T-041** · **Must** · any phone\
  Make a photo meme. Close Memix from the recent apps right after a change. Open the draft.\
  *Should happen:* Everything is there, also brush strokes and cut-outs. (P1-07, P2-07)

## 4. Photo meme: picture tools

> Specs with their own checks at the end: L-16, L-17 and L-60 (faces), L-19 to L-21 (color), L-62, L-66, L-69.

- [ ] **T-042** · **Must** · any phone\
  Crop, turn, mirror and straighten a photo.\
  *Should happen:* The result is right, also after you save it. Your gallery photo is not changed. (P2-04)
- [ ] **T-043** · **Should** · any phone\
  Try all 32 filters and Deep-fry on one photo.\
  *Should happen:* Every tile shows the look you then get. None looks broken. (P2-04, L-47)
- [ ] **T-044** · **Should** · any phone\
  In Edit photo, move every color slider. Use Auto on a dark, a flat and a yellow photo.\
  *Should happen:* The picture follows with no delay. Auto makes it better. (L-19)
- [ ] **T-045** · **Should** · any phone\
  Hold the compare button, then let go.\
  *Should happen:* You see the photo before, then after. (L-19)
- [ ] **T-046** · **Should** · any phone\
  Use Color mix, Curve and the color wheels.\
  *Should happen:* Changing one color leaves the other colors alone. No steps or stripes in a sky or a dark wall. (L-20, L-21)
- [ ] **T-047** · **Nice** · any phone\
  Add a real .cube file as a LUT. Remove it. Try a wrong file too.\
  *Should happen:* The look works in both editors. The old draft that used it still shows it. A wrong file gives a clear message. (L-21)
- [ ] **T-048** · **Should** · any phone\
  Draw with different sizes and colors. Use the eraser.\
  *Should happen:* The line follows your finger. The eraser never touches the photo. (P2-05)
- [ ] **T-049** · **Must** · any phone\
  Put Censor on a phone number: Blur, Pixelate and Black bar. Ask two people to read it in the saved picture.\
  *Should happen:* Nobody can read it. (P2-05)
- [ ] **T-050** · **Must** · any phone\
  Remove the background of a person, a pet and an object.\
  *Should happen:* The cut-out comes in about 1.5 seconds (the first time it may download a tool). Edges look clean. (P2-06, P2-07)
- [ ] **T-051** · **Should** · any phone\
  Use the Erase and Restore brush and the softness slider. Apply. Open it again.\
  *Should happen:* Your strokes are still there. (P2-07)
- [ ] **T-052** · **Should** · any phone\
  Remove the background with airplane mode on, on a phone that never used it. Also try a photo of an empty wall.\
  *Should happen:* A calm message each time. No crash. (P2-06, P2-07)
- [ ] **T-053** · **Should** · any phone\
  Save a cut-out as a sticker. Use it in another meme.\
  *Should happen:* It is in My stickers with a clear background. (P2-07, P2-14)
- [ ] **T-054** · **Should** · any phone\
  On a cut-out, use Outline and the other three edges. Save as sticker.\
  *Should happen:* The edge follows the shape and stays on the sticker. (L-54, L-55)
- [ ] **T-055** · **Should** · any phone\
  Erase object: paint over a sign in a holiday photo. Then a thing that fills a third of the photo.\
  *Should happen:* The thing is gone. It takes under about 6 seconds. The app stays calm. (L-16)
- [ ] **T-056** · **Nice** · any phone\
  Zoom in and erase a small spot on a face. Apply, Undo, Redo, close and open the draft.\
  *Should happen:* The result stays the same. (L-16)
- [ ] **T-057** · **Should** · any phone\
  Face on a selfie: tap Alien, then move Intensity.\
  *Should happen:* Tiles show your own face within 2 seconds. The slider has no delay. (L-60, L-17)
- [ ] **T-058** · **Should** · any phone\
  Face on a group photo.\
  *Should happen:* Every face has a line. A tap picks one and only that one changes. (L-60)
- [ ] **T-059** · **Should** · any phone\
  Use Smooth skin at 100% on light and on dark skin.\
  *Should happen:* No gray or plastic look. Hair, brows and lips stay sharp. (L-60)
- [ ] **T-060** · **Should** · any phone\
  Light on a selfie: tap Scary and drag the lamp around the face. Then try Soft, Window and Stage.\
  *Should happen:* The light follows with no delay. No ring or hard edge around the face. (L-66)
- [ ] **T-061** · **Nice** · any phone\
  Light with Neon on a group photo.\
  *Should happen:* You can pick and move both lamps. (L-66)
- [ ] **T-062** · **Should** · any phone\
  Use Face and Light on a photo with no person.\
  *Should happen:* A short message. Light still works. (L-60, L-66)
- [ ] **T-063** · **Should** · any phone\
  Effects: put Bulge on a selfie and drag and pinch the ring.\
  *Should happen:* The ring starts on the face and follows your finger. (L-62)
- [ ] **T-064** · **Should** · any phone\
  Open all six Effects tabs fast. Put Bulge and Glitch on a cut-out person.\
  *Should happen:* Tiles fill in with no stop. The cut-out edge is clean. (L-62)
- [ ] **T-065** · **Should** · any phone\
  Make HD on a small meme from a chat (about 500 pixels).\
  *Should happen:* Words are clearer. It takes under about 15 seconds. (L-69)
- [ ] **T-066** · **Nice** · any phone\
  Make HD on a picture just under 1280 pixels, and on a sticker with a clear background.\
  *Should happen:* Under about 40 seconds. No dark line around the sticker. (L-69)
- [ ] **T-067** · **Should** · any phone\
  Crop, turn and mirror a photo that has Face and Light on it. Save it.\
  *Should happen:* The saved picture looks like the screen. (L-60, L-66)

## 5. Photo meme: save, GIF, WhatsApp and video

- [ ] **T-068** · **Must** · any phone\
  Save a photo meme as PNG and as JPG, at both sizes.\
  *Should happen:* It is in the Memix album. It looks like the screen. The small "Memix" mark is top left. (P2-08, P1-13)
- [ ] **T-069** · **Should** · any phone\
  Copy the picture and paste it in WhatsApp and Telegram.\
  *Should happen:* The picture arrives. (P2-08)
- [ ] **T-070** · **Should** · any phone\
  Turn the phone, or leave Memix, while it says "Saving...".\
  *Should happen:* One file is saved and the Exported screen opens once. (P2-08)
- [ ] **T-071** · **Should** · any phone\
  Cancel while saving a big picture.\
  *Should happen:* "Export stopped." No file is left. (P2-08)
- [ ] **T-072** · **Should** · any phone\
  Save a photo with effects Blur and Comic at the largest size.\
  *Should happen:* It looks like the screen. You wait under 5 seconds. (L-62)
- [ ] **T-073** · **Should** · any phone\
  Put moving stickers on a photo. Tap Pause and Play. Save as GIF, 480 and 720.\
  *Should happen:* The GIF moves and repeats in the gallery, a browser and a chat. The Memix mark is on every picture of it. (P4-12b)
- [ ] **T-074** · **Should** · any phone\
  Save as GIF when the sticker plays longer than 10 seconds, and make one over 10 MB.\
  *Should happen:* Memix says what it cuts and warns that the file is big. (P4-12b)
- [ ] **T-075** · **Must** · any phone\
  Stickers, WhatsApp packs: pick 3 stickers and tap Add to WhatsApp.\
  *Should happen:* WhatsApp asks to add the pack. The stickers are in WhatsApp and have clear backgrounds. (P2-09)
- [ ] **T-076** · **Should** · any phone\
  Try a pack with 2 stickers, and one with a moving sticker.\
  *Should happen:* Memix asks for 3. Moving stickers are not offered for a pack. (P2-09, P4-12b)
- [ ] **T-077** · **Must** · any phone\
  On a photo meme tap "Make it a video meme".\
  *Should happen:* Everything keeps its place, size and look. The sounds open. (P2-10)
- [ ] **T-078** · **Should** · any phone\
  After saving, tap "Another like this". Change one text and save again.\
  *Should happen:* Under 20 seconds. The first draft is unchanged, also after you delete one of the two. (L-26)

## 6. Video meme: preview, timeline and clips

> Details: `docs/qa/phase-1/engineer-hand-checks.md` and `docs/qa/phase-4/engineer-hand-checks.md`.

- [ ] **T-079** · **Must** · any phone\
  Open a video with 3 clips. Play, pause, and drag the timeline to other places.\
  *Should happen:* Smooth play. Sound and picture together. The picture follows your finger. (P1-04, P1-05)
- [ ] **T-080** · **Should** · any phone\
  Pinch the timeline to zoom. Fling it fast.\
  *Should happen:* It is smooth. The small pictures fill in. (P1-05)
- [ ] **T-081** · **Must** · any phone\
  Split a clip, trim both ends, delete one, copy one, change the order.\
  *Should happen:* Each change shows at once. Never a black picture between clips. (P1-06)
- [ ] **T-082** · **Should** · any phone\
  Add media in the middle, and with the tile at the end. Replace a clip.\
  *Should happen:* The new clip lands after the current clip, or at the end. Replace keeps the length, so sounds and texts stay in place. (P1-16)
- [ ] **T-083** · **Should** · any phone\
  Change the volume of a clip. Mute it. Detach its audio.\
  *Should happen:* The sound is right, never doubled and never late. (P1-09)
- [ ] **T-084** · **Must** · any phone\
  Edit a video. Close Memix from the recent apps one second after a change. Open the draft.\
  *Should happen:* The last change is there. (P1-07)
- [ ] **T-085** · **Should** · any phone\
  Press Undo and Redo many times after different edits.\
  *Should happen:* Everything goes back and comes again. (P1-07)
- [ ] **T-086** · **Should** · any phone\
  Change the shape: 9:16, 1:1, 4:5, 3:4, 16:9 and your own. Try Fit, Fill, color, blur and a picture behind.\
  *Should happen:* Texts stay inside. The picture shows only behind clips that do not fill the frame. (P1-11, P2-12)
- [ ] **T-087** · **Should** · any phone\
  Tap full screen, play, leave. Do it with a text selected.\
  *Should happen:* Only the picture, time and play show. You come back to the same place. (L-15)
- [ ] **T-088** · **Must** · any phone\
  Look at the bar with nothing selected.\
  *Should happen:* Edit, Meme sounds, Text, Top & bottom and Stickers show first. Formats, Captions and Add open more tools. (L-72)
- [ ] **T-089** · **Should** · any phone\
  Open each group and go back, with the arrow and with the phone's back. Undo until the video is empty while a group is open.\
  *Should happen:* You never get stuck. An empty video shows Add media and Camera. (L-72)
- [ ] **T-090** · **Should** · any phone\
  Select a clip and open Speed, Frame and Cut out.\
  *Should happen:* Every tool is there. Back closes the group, then the selection. (L-14)
- [ ] **T-091** · **Should** · any phone\
  Use clips from different phones: 4K 60, a clip filmed upright, one on its side, one with no sound, one from WhatsApp.\
  *Should happen:* All show the right way up and play. (P1-02, P1-04)
- [ ] **T-092** · **Should** · any phone\
  Open a 10 minute video and edit it.\
  *Should happen:* The app stays calm and does not close. (P1-04, P1-05)
- [ ] **T-093** · **Should** · any phone\
  Delete the original video from the gallery. Open the draft.\
  *Should happen:* The draft still works. (P1-02)

## 7. Video meme: speed, frame and camera shake

- [ ] **T-094** · **Should** · any phone\
  Set a clip to 0.5x and 2x. Choose Keep sound, then Mute.\
  *Should happen:* The voice keeps its pitch. Lips and sound stay together. (P4-09a)
- [ ] **T-095** · **Should** · any phone\
  Set a one-minute clip to 100x. Set a 5 second clip to 100x.\
  *Should happen:* The first plays with no sound and does not freeze. The short one stops at 50x and says why. (L-49)
- [ ] **T-096** · **Should** · any phone\
  Use each ready speed curve. Make your own by dragging points.\
  *Should happen:* It plays smoothly and the saved video is the same. (P4-09b)
- [ ] **T-097** · **Must** · any phone\
  Reverse a 10 second clip, then a 60 second clip.\
  *Should happen:* It plays backward smoothly, with backward sound. You see the progress. Note the time. (P4-10)
- [ ] **T-098** · **Should** · any phone\
  Freeze the picture in the middle of a clip.\
  *Should happen:* The picture stands for 2 seconds, then the clip goes on. (P4-10)
- [ ] **T-099** · **Should** · any phone\
  Crop, turn, mirror and move a clip. Use Fill on one clip only.\
  *Should happen:* Only that clip changes. The saved video looks the same. (P4-16)
- [ ] **T-100** · **Must** · any phone\
  Steady on a clip filmed while walking: Medium.\
  *Should happen:* The shake is clearly smaller, in the preview and in the saved video. (L-58)
- [ ] **T-101** · **Should** · any phone\
  The same clip at 2x, 0.5x and backward. Then a 30 second 4K clip, and Cancel halfway.\
  *Should happen:* Still steady. The phone does not get too hot. Cancel works. (L-58)
- [ ] **T-102** · **Should** · any phone\
  Smooth on a clip of a person walking at 0.25x.\
  *Should happen:* No stutter and no torn edges, in preview and saved video. (L-59)
- [ ] **T-103** · **Nice** · any phone\
  Smooth on a speed curve, a backward clip, and a 240 fps clip.\
  *Should happen:* Lips and sound stay together. The 240 fps clip needs no wait. (L-59)
- [ ] **T-104** · **Should** · any phone\
  Auto reframe a wide video of a walking person to 9:16. Then a wide video with cuts.\
  *Should happen:* The person stays in the frame. It moves calmly and jumps exactly at a cut. (L-51)
- [ ] **T-105** · **Should** · any phone\
  Put a filter, frame and animation on one clip. Tap Copy look.\
  *Should happen:* All main clips get it at once. One Undo takes it off all. (L-50)

## 8. Video meme: text, chat and countdown

- [ ] **T-106** · **Must** · any phone\
  Add a text to a video. Move it, make it bigger, turn it. Drag its start and end on the timeline.\
  *Should happen:* It shows only at that time and looks the same in the saved video. (P1-10)
- [ ] **T-107** · **Must** · any phone\
  Tap Top & bottom and type both texts.\
  *Should happen:* Both land in one go over the clip you are on. (P4-14)
- [ ] **T-108** · **Should** · any phone\
  Use each ready Look.\
  *Should happen:* The text changes in one step. Hindi letters show too, never empty boxes. (P4-11)
- [ ] **T-109** · **Should** · any phone\
  Animate a text: In, Out and Loop. Try each one, with Hindi too.\
  *Should happen:* The preview and the saved video move the same way. (P4-11, L-43)
- [ ] **T-110** · **Should** · any phone\
  Animate a clip (Pop and Shake), an overlay and a sticker (Spin).\
  *Should happen:* Smooth. No black edges and no flash of a wrong picture. (L-43)
- [ ] **T-111** · **Should** · any phone\
  Use Curve and Glow with Typewriter on a text.\
  *Should happen:* Letters come one by one along the curve. (L-44)
- [ ] **T-112** · **Should** · any phone\
  Create, Tell a chat story. Type six lines, using only Enter.\
  *Should happen:* The keyboard stays open. The bubbles pop up one by one with a sound. (L-39)
- [ ] **T-113** · **Nice** · any phone\
  Paste a chat from a notes app. Make a chat over a video.\
  *Should happen:* Each line becomes a bubble. (L-39)
- [ ] **T-114** · **Should** · any phone\
  Countdown with 5 clips. Then start it with only 1 clip.\
  *Should happen:* A numbered top 5. With one clip, the gallery opens first, then the sheet. (L-40)
- [ ] **T-115** · **Should** · any phone\
  Ask 3 people to make a text that pops in.\
  *Should happen:* They find Animate without help (not Looks). (P4-11)

## 9. Video meme: layers, masks, effects and looks

- [ ] **T-116** · **Should** · any phone\
  Put 5 videos and photos on top as overlays. Move them and change their order and see-through.\
  *Should happen:* The preview stays smooth. The saved video has the same order and places. (P4-01)
- [ ] **T-117** · **Should** · any phone\
  React: add a selfie video to a meme video. Try all places (top, below, left, right, corner, circle).\
  *Should happen:* Both sounds start together and stay together. The face is not cut at the eyes. (L-36)
- [ ] **T-118** · **Nice** · any phone\
  Post a React video in private. Look at the corner window.\
  *Should happen:* TikTok's buttons do not cover it. (L-36)
- [ ] **T-119** · **Should** · any phone\
  Add keyframes to an overlay: place, size, turn, see-through and volume.\
  *Should happen:* It moves the same in the preview and the saved video. (P4-02)
- [ ] **T-120** · **Should** · any phone\
  Put an overlay on Blend, Screen (fire or smoke on black). Try Multiply and Texture.\
  *Should happen:* Black disappears with Screen, white with Multiply. The saved video is the same. (P4-03a)
- [ ] **T-121** · **Should** · any phone\
  Use every mask shape. Move, stretch and turn it. Try Edge softness 100% and Invert.\
  *Should happen:* The line sits on the edge of the picture. No spots. (P4-03b, L-49)
- [ ] **T-122** · **Should** · any phone\
  Green screen: use a real green clip. Pick the color, change Strength and Softness.\
  *Should happen:* The green is gone at the normal setting. The person has clean edges. (P4-04)
- [ ] **T-123** · **Must** · any phone\
  Add 6 different effects and change their strength. Save the video.\
  *Should happen:* The first use never gives a black picture. The saved video looks like the preview. (P4-06)
- [ ] **T-124** · **Should** · any phone\
  Open every tile in the Effects sheet, also the Warp tab.\
  *Should happen:* The picture shows what the tile shows. (P4-06, L-47)
- [ ] **T-125** · **Should** · any phone\
  Put three heavy effects on top of each other. Try to add a fourth.\
  *Should happen:* It still plays well. The fourth is refused with a message. (P4-06, L-47)
- [ ] **T-126** · **Must** · any phone\
  Look for strong flashing: Flash, Glitch, Static, and two Glitch cuts close together. Do not test this if flashes hurt you.\
  *Should happen:* Never more than 3 flashes in one second. (P4-06, P4-08)
- [ ] **T-127** · **Should** · any phone\
  Put a filter on all clips, then another on one clip. Change Contrast on clips with different looks.\
  *Should happen:* Only the thing you change changes. (P4-07, L-19)
- [ ] **T-128** · **Should** · any phone\
  Set the same color values on the same picture in both editors. Save both.\
  *Should happen:* They look the same. (L-19, L-20, L-21)
- [ ] **T-129** · **Must** · any phone\
  Try every transition between two clips. Save a video with four of them.\
  *Should happen:* Smooth. Sound does not stop or jump. No empty edges by mistake. (P4-08, L-47)
- [ ] **T-130** · **Should** · any phone\
  Remove BG on a 10 second clip of a person, then on a 60 second clip.\
  *Should happen:* You see progress and can go on editing. The edge is steady. (P4-13)
- [ ] **T-131** · **Should** · any phone\
  Use the edge sliders and the brush on that clip. Save it.\
  *Should happen:* The saved video looks like the preview. It takes at most 3 times as long as without. (P4-13b)
- [ ] **T-132** · **Should** · any phone\
  Remove BG on a clip with nobody in it.\
  *Should happen:* A clear message. The clip is as before. (P4-13, L-54)
- [ ] **T-133** · **Should** · any phone\
  Body effects: Outline and Aura on a dancing person. Try the others.\
  *Should happen:* The line stays on the person. The saved video is the same. (L-54)

## 10. Video meme: fast jokes and automatic tools

- [ ] **T-134** · **Must** · any phone\
  Moments: put each of the eight jokes on a clip of someone talking.\
  *Should happen:* Sound and effect hit together. One Undo takes it all away. Note which ones are not funny. (L-31)
- [ ] **T-135** · **Should** · any phone\
  Moments, Replay, on a real fall.\
  *Should happen:* The last 2 seconds come again, slower and closer. No stop where it starts. (L-37)
- [ ] **T-136** · **Should** · any phone\
  Put the playhead on a fall. Add Deep boom, Drum roll and Record scratch.\
  *Should happen:* Each one hits on the fall without dragging. (L-24)
- [ ] **T-137** · **Should** · any phone\
  Turn on "+ Zoom" in the sound picker and add a sound.\
  *Should happen:* Sound and zoom land in one tap. One Undo removes both. (P4-14)
- [ ] **T-138** · **Should** · any phone\
  Pick a spot: add Zoom in and out to a clip of someone talking.\
  *Should happen:* The square finds the face in a second and the zoom goes there. With two people, Next face works. (L-30)
- [ ] **T-139** · **Should** · any phone\
  Put sunglasses on a face and tap Follow, for 10 seconds. Then a ball or a dog. Cancel once.\
  *Should happen:* The sticker stays on. Note how long it takes. (L-30)
- [ ] **T-140** · **Must** · any phone\
  Censor a walking, turning face for 10 seconds: Follow. Save it and look at every part of the video slowly.\
  *Should happen:* The face is hidden in EVERY picture. One open picture is a fail. (L-46)
- [ ] **T-141** · **Must** · any phone\
  Split that clip. Play one part backward, speed up the other, crop it, add a transition. Save.\
  *Should happen:* The face stays hidden all the time. (L-46)
- [ ] **T-142** · **Should** · any phone\
  Let the face go behind something. Then hide two faces, and a car plate.\
  *Should happen:* Memix says that it lost the face and you can fix it from there. Both squares work. (L-46)
- [ ] **T-143** · **Should** · any phone\
  Talk: put a mouth on a cat photo and record one sentence.\
  *Should happen:* The mouth moves with your voice and is shut in the pauses. The saved video is the same. (L-38)
- [ ] **T-144** · **Should** · any phone\
  Talk on a selfie video, then Follow.\
  *Should happen:* The mouth lands on the mouth and stays there. (L-38)
- [ ] **T-145** · **Should** · any phone\
  Auto cut with 6 clips and a song. Change the pace. Then start it from an empty project.\
  *Should happen:* Cuts are on the beat. One Undo. Empty: it asks for clips, then a sound, then cuts. (L-52)
- [ ] **T-146** · **Should** · any phone\
  Short clips on a real 10 minute talk.\
  *Should happen:* At least 2 of the 6 parts are worth keeping. Each becomes a draft with sound and lips together. (L-65)
- [ ] **T-147** · **Should** · any phone\
  Check the size of those drafts with a 4K video. Stop in the middle once.\
  *Should happen:* They are not three times the size of the long video. Nothing half made is left. (L-65)
- [ ] **T-148** · **Should** · any phone\
  Beats, Find beat, on a real song with a strong beat. Then a slow song and Fewer.\
  *Should happen:* The marks pass on the beat. Clip edges click onto them. (L-45)
- [ ] **T-149** · **Should** · any phone\
  Tap 40 beats by hand while the song plays (helper reads the marks).\
  *Should happen:* Your taps are not late by more than about 40 ms. Write the number down. (P4-14)
- [ ] **T-150** · **Should** · any phone\
  Eye contact: film yourself reading beside the camera.\
  *Should happen:* Your eyes look into the camera and do not shake. Blinks stay. (L-68)
- [ ] **T-151** · **Nice** · any phone\
  Eye contact with glasses, in dim light, and at 2x and backward.\
  *Should happen:* Nothing jumps. The eyes stay in their place. (L-68)
- [ ] **T-152** · **Nice** · any phone\
  Use a face censor, Steady and Eye contact together.\
  *Should happen:* All three still work. (L-68, L-58, L-46)

## 11. Camera inside Memix

> Spec: `docs/ux/specs/L-64-camera.md`.

- [ ] **T-153** · **Must** · any phone\
  Create, Record with the camera. Record with the front and the back camera.\
  *Should happen:* Right way up, sharp, lips and sound together. The front video is not mirrored. (L-64)
- [ ] **T-154** · **Should** · any phone\
  Say no to the camera. Then no only to the microphone. Then allow both in the phone's settings.\
  *Should happen:* Memix explains what to do each time. After that it works. (L-64)
- [ ] **T-155** · **Should** · any phone\
  Put in a long text to read. Tap it while it rolls.\
  *Should happen:* The words roll evenly. A tap stops them. (L-64)
- [ ] **T-156** · **Should** · any phone\
  While you record: get a phone call, press Home, lock the phone.\
  *Should happen:* The part up to there is offered. No crash. (L-64)
- [ ] **T-157** · **Should** · any phone\
  Record three clips in a row from the editor.\
  *Should happen:* They are in the right order on the timeline. (L-64)
- [ ] **T-158** · **Nice** · any phone\
  Use the light and the timer.\
  *Should happen:* Both work. (L-64)

## 12. Meme sounds and My sounds

> Details: `docs/qa/phase-3/engineer-hand-checks.md`.

- [ ] **T-159** · **Must** · the live server\
  Open Sounds. Look at Trending, Local, Global, Community, Favorites and My sounds.\
  *Should happen:* Each tab opens. An empty tab says so in a friendly way. (P3-02)
- [ ] **T-160** · **Must** · any phone\
  Play all 10 starter sounds. Listen well.\
  *Should happen:* All play, sound clean and are about as loud as each other. Each has its own drawing. You approve each one. (P1-08, L-12)
- [ ] **T-161** · **Should** · any phone\
  Play a sound you already have.\
  *Should happen:* It starts at once (under 0.3 seconds). Pause and go on work. (P3-03)
- [ ] **T-162** · **Should** · any phone\
  Turn the volume to zero and play a sound.\
  *Should happen:* Memix says "turn up your volume". (P3-03)
- [ ] **T-163** · **Should** · the live server\
  Search "bruhh" and other words with a small mistake. Search in Hindi.\
  *Should happen:* The right sound is found, if it is in the list. (P3-02, P3-12a)
- [ ] **T-164** · **Should** · any phone\
  Open a sound's details.\
  *Should happen:* You see length, wave picture, credit and license. (P3-03)
- [ ] **T-165** · **Should** · any phone\
  Tap the heart on two sounds. Use one sound. Restart Memix.\
  *Should happen:* Favorites and recently used are still there. (P3-06)
- [ ] **T-166** · **Should** · any phone\
  Tap Use on a sound in the Sounds tab and pick a video.\
  *Should happen:* The editor opens with the sound at the start. (P3-15)
- [ ] **T-167** · **Must** · any phone\
  In the video editor add a meme sound where the playhead is. Move it, trim it, change its volume.\
  *Should happen:* It is at the playhead and plays in time, in the preview and the saved video. (P1-08, P3-05)
- [ ] **T-168** · **Should** · any phone\
  Add a sound that is longer than the video.\
  *Should happen:* A message says to trim or move it. (P3-05)
- [ ] **T-169** · **Should** · any phone\
  My sounds: import an mp3, a wav and an m4a. Use the sound of a video.\
  *Should happen:* All work in the editor. A video with no sound and a file over 10 minutes give a clear message. (P3-07)
- [ ] **T-170** · **Should** · any phone\
  Rename and delete a sound in My sounds.\
  *Should happen:* It works. Drafts that use it still play it. (P3-07)
- [ ] **T-171** · **Should** · the live server\
  Report a sound.\
  *Should happen:* "Thanks". A row is in Supabase, table `reports`. (P3-10)
- [ ] **T-172** · **Should** · any phone\
  Change the region from the Local tab.\
  *Should happen:* The Local tab changes, or says there are no local sounds yet. (P3-11)
- [ ] **T-173** · **Must** · any phone\
  Voiceover: clap in the video and clap again in the recording at the same time. Save.\
  *Should happen:* Both claps are together (at most 2 pictures apart). (P3-08)
- [ ] **T-174** · **Should** · any phone\
  Say no to the microphone once. Then record with Bluetooth headphones on.\
  *Should happen:* A clear message. The phone's own microphone is used. (P3-08)
- [ ] **T-175** · **Should** · any phone\
  Audio effects: pitch, speed, fade in and out, bass, distortion and echo. Listen in the editor and in the saved video.\
  *Should happen:* Both sound the same. No cracking, also with all on. (P3-09)
- [ ] **T-176** · **Should** · any phone\
  Record one sentence and tap all 17 voices.\
  *Should happen:* Each sounds like its name and you can understand the words. The same in the saved video. (L-48, P3-09b)

## 13. Community sounds

> Community is switched on in the server since 30 Dec 2026. How to approve: `.agents/skills/backend-supabase/references/content-intake.md`, "Community sounds". On a phone that already had Memix, the tab can take up to 24 hours to show.

- [ ] **T-177** · **Must** · the live server + a second phone\
  Share a My sound with a name and the switch on. Approve it with the script. Look on a second phone.\
  *Should happen:* Nobody sees it before you approve it. After that the second phone has it in Community, with its picture. (L-22)
- [ ] **T-178** · **Should** · the live server\
  Share with the three kinds of picture: made from the name, a photo, a drawing.\
  *Should happen:* All three arrive right. (L-22)
- [ ] **T-179** · **Should** · any phone\
  Try to share a sound longer than 30 seconds.\
  *Should happen:* Only the message shows. (L-22)
- [ ] **T-180** · **Should** · any phone\
  Press Send in airplane mode. Then connect and send again.\
  *Should happen:* It says you are offline and keeps your form. (L-22)
- [ ] **T-181** · **Should** · the live server\
  Look at the files that arrived in the server's inbox (helper uses `ffprobe`).\
  *Should happen:* No title, artist or other private data in the file. (L-22)
- [ ] **T-182** · **Should** · the live server + a second phone\
  After the first real sounds, look at `sender` for two phones on two networks.\
  *Should happen:* The two values are different. If they are the same, tell Claude. (L-22)
- [ ] **T-183** · **Should** · the live server\
  Refuse one shared sound.\
  *Should happen:* It never shows in the app. (L-22)

## 14. Templates, web pictures and community templates

> Specs: `L-23-fast-memes.md` (L-23 to L-28), `L-35-browse-memes.md`, `P4-05-templates.md`.

- [ ] **T-184** · **Must** · any phone\
  In airplane mode: Templates, Photo, open one, type new words, save.\
  *Should happen:* It works without internet. The words show on the picture while you type. (L-25)
- [ ] **T-185** · **Should** · any phone\
  Swap the picture in a template for your own photo and for another character.\
  *Should happen:* It lands in the right place. (L-25)
- [ ] **T-186** · **Should** · any phone\
  Open each video template. Change the words and add your clip.\
  *Should happen:* Sound, zoom and words come at the right time. (L-25, P4-05)
- [ ] **T-187** · **Should** · any phone\
  Read the example jokes of the 29 photo and 8 video templates in your language.\
  *Should happen:* They are funny and correct. (L-25)
- [ ] **T-188** · **Should** · any phone\
  Search "spongebob", "bob esponja" and a word with a mistake. Go back.\
  *Should happen:* You find a template with our own characters. Back ends the search first. (L-28)
- [ ] **T-189** · **Must** · any phone\
  Templates, "Browse memes on Google". Tap a picture, tap "Use this picture".\
  *Should happen:* The real Google page shows. The editor opens with that picture, sharp. This was never seen on a phone before. (L-35)
- [ ] **T-190** · **Should** · any phone\
  Do it with 5 pictures from different sites, one very tall and one very wide. Tap the button with no picture open.\
  *Should happen:* Good pictures. With none open it says "No picture is open yet". (L-35)
- [ ] **T-191** · **Should** · any phone\
  On that page: search again, go back, turn the phone, tap Visit.\
  *Should happen:* Back closes the big picture first. The page stays. Visit opens your browser. (L-35)
- [ ] **T-192** · **Should** · any phone\
  Open it in airplane mode, then connect.\
  *Should happen:* "Couldn't open Google", then Try again works. (L-35)
- [ ] **T-193** · **Must** · the live server + a second phone\
  Share a photo meme as a template. Approve it. Open it on a second phone and change the words.\
  *Should happen:* The second phone gets the picture without your words, at the same place and look. (L-27)
- [ ] **T-194** · **Should** · the live server + a second phone\
  Share a video meme as a template and open it on the second phone.\
  *Should happen:* Only timing, words, meme sounds and effects are there. Never your video or your own sound. (L-27)
- [ ] **T-195** · **Should** · any phone\
  Share in airplane mode, with no name, with the switch off, and a meme without words.\
  *Should happen:* A clear message each time. The form keeps what you typed. (L-27)
- [ ] **T-196** · **Should** · the live server\
  Report a template.\
  *Should happen:* "Thanks", then "Reported. Thank you." (L-27)
- [ ] **T-197** · **Nice** · the live server\
  After real templates are in the catalog: open more than the storage limit, use poster and preview offline, stop the internet in the middle of a download.\
  *Should happen:* Old files go, opened drafts still work, and after 20 seconds "Try again" shows. (P4-05, L-10)

## 15. Stickers and GIF search

> Spec: `L-29-stickers-that-move.md`.

- [ ] **T-198** · **Must** · any phone\
  Open Stickers in both editors, in airplane mode.\
  *Should happen:* The 71 moving stickers show and move. Scrolling is smooth. (L-29)
- [ ] **T-199** · **Should** · any phone\
  Add the crying cat to a 10 second video and save it.\
  *Should happen:* It moves the same way in the gallery. (L-29, P4-12a)
- [ ] **T-200** · **Should** · any phone\
  Put "question marks" over a head, make it small, trim it.\
  *Should happen:* It stays where you put it. (L-29)
- [ ] **T-201** · **Should** · any phone\
  Add a GIF, a WebP and a PNG from your files. Try a wrong file and one over 15 MB.\
  *Should happen:* Good files land at once and are kept in My stickers. Bad files give a clear message. (P4-12a)
- [ ] **T-202** · **Should** · any phone\
  Add 5 moving stickers at the same time.\
  *Should happen:* The fifth is refused with a message. (P4-12a)
- [ ] **T-203** · **Should** · any phone\
  Delete a sticker from My stickers and tap Undo. Then use a sticker in a draft and delete it.\
  *Should happen:* Undo brings it back. The draft keeps its own copy. (P2-14)
- [ ] **T-204** · **Should** · any phone\
  Turn on "Remove animations" in the phone settings.\
  *Should happen:* The tiles stand still. (L-29)
- [ ] **T-205** · **Must** · the live server + a second phone\
  Share a GIF, a cut-out and a photo as stickers. Approve them. Find them on a second phone by name, also with a mistake.\
  *Should happen:* They show in Community and move. They work in both editors. (L-33)
- [ ] **T-206** · **Should** · the live server\
  Report a sticker (touch and hold). Try to share a GIF over 3 MB.\
  *Should happen:* The reported one is gone, also after a restart. The big one gives a message. (L-33)
- [ ] **T-207** · **Must** · the live server\
  Hide one community sound, one template and one sticker. Restart Memix.\
  *Should happen:* Each is gone from its tab, search, Home and favorites on this phone. A playing sound stops. (L-71)
- [ ] **T-208** · **Should** · the live server\
  Hide again and tap "Show again" (sound, template) or Undo (sticker).\
  *Should happen:* It comes back. (L-71)
- [ ] **T-209** · **Must** · any phone\
  Without a GIF key, open Stickers.\
  *Should happen:* There is no GIFs tab. (L-34)
- [ ] **T-210** · **Nice** · the live server\
  After you set the GIF key (`docs/runbooks/gif-search.md`): search in English, Indonesian and Spanish. Use one, go offline, open the draft, save it.\
  *Should happen:* Good results. The GIF still moves offline and in the saved video. (L-34)
- [ ] **T-211** · **Nice** · the live server\
  With the key: try ten rude words. Scroll fast. Use airplane mode.\
  *Should happen:* Nothing sexual or hateful. No stops. "Offline" and Try again work. (L-34)

## 16. Captions, translation, words and voice

- [ ] **T-212** · **Must** · any phone\
  Talk for 10 seconds on video. Captions, Auto captions: Short lines, then One word.\
  *Should happen:* The words are right and come when you say them. Needs Android 13 or newer. An older phone gets a clear message. (L-56)
- [ ] **T-213** · **Must** · any phone\
  Look which languages the sheet offers. Look for Indonesian first.\
  *Should happen:* Your language is there. If not, write down the phone. If it says it cannot, record one voiceover first and look again. (L-56)
- [ ] **T-214** · **Should** · any phone\
  Talk about something else while Memix listens to the video.\
  *Should happen:* Only the words of the video are written, never the words from the room. (L-56)
- [ ] **T-215** · **Should** · any phone\
  Do it in airplane mode with a language that is on the phone.\
  *Should happen:* It works the same. (L-56)
- [ ] **T-216** · **Should** · any phone\
  Use a 5 minute video. Tap Stop in the middle.\
  *Should happen:* Stop answers at once. Note how long the whole one takes. (L-56)
- [ ] **T-217** · **Should** · any phone\
  Translate Indonesian texts to English. Then again in airplane mode.\
  *Should happen:* The right language is found, the download ends, each line has its translation under it. (L-63)
- [ ] **T-218** · **Should** · any phone\
  Tap Stop during the download and during the translation. Try again.\
  *Should happen:* It stops, then works. (L-63)
- [ ] **T-219** · **Should** · any phone\
  Words: paste the words of a one-minute song that you may use.\
  *Should happen:* The words come with the singer. Try Hindi and Indonesian too. (L-67)
- [ ] **T-220** · **Should** · any phone\
  Leave the app while it works. Come back. Tap Stop once.\
  *Should happen:* It goes on or can be started again. No crash. (L-67)
- [ ] **T-221** · **Should** · any phone\
  Words by tapping: play and tap once for each word. Try Bluetooth headphones too.\
  *Should happen:* Words come with the voice. Write down how late Bluetooth is. (L-41)
- [ ] **T-222** · **Nice** · any phone\
  Use 50 words, then 200 words, one at a time.\
  *Should happen:* The preview does not stop. The saved video has the same times. (L-41, L-67)
- [ ] **T-223** · **Must** · any phone\
  Clean up: Only voice, on 20 seconds of talking with a song behind.\
  *Should happen:* The song is gone, the words are clear, and the first word is whole. (L-61)
- [ ] **T-224** · **Should** · any phone\
  Only music on a song with a singer. Then the same clip at 2x and backward. Save at once after the tap.\
  *Should happen:* Clean from start to end, also in the saved video. (L-61)
- [ ] **T-225** · **Should** · any phone\
  Less noise (about 60%) on a video next to a fan. Even loudness with one near and one far person.\
  *Should happen:* The voice is clear and sounds like the person. Both are easy to hear. (L-53)
- [ ] **T-226** · **Nice** · any phone\
  Clean up on a 5 minute video.\
  *Should happen:* Note the wait. The preview still plays well. (L-53)
- [ ] **T-227** · **Must** · any phone\
  Select a text while Read aloud is switched off.\
  *Should happen:* There is no Read aloud tool. (L-57)
- [ ] **T-228** · **Nice** · the live server\
  Set `read_aloud_enabled` to true for Android only (steps in the L-57 spec). Read one text, then all texts, in airplane mode. Save.\
  *Should happen:* Every word is said, at the right moment. Google's voices only. (L-57)

## 17. Video export and sharing

> Details: `docs/qa/phase-1/engineer-hand-checks.md` (P1-12, P1-13), `docs/qa/phase-5/engineer-hand-checks.md` (P5-05). Specs: `L-18-best-for-posting.md`, `L-42-thumbnail.md`.

- [ ] **T-229** · **Must** · any phone\
  Export a video with clips, texts, a meme sound, a sticker and an effect. Choose Best for posting.\
  *Should happen:* It ends. The gallery file has the same picture, sound and length as the preview. 1080p, 30 fps. (P1-12, L-18)
- [ ] **T-230** · **Should** · any phone\
  Use Custom: 480p, 720p, 2K, 4K, and 24, 30 and 60 fps, as far as your phone offers them.\
  *Should happen:* Each file plays. Your last choice is kept. (P1-12, L-18)
- [ ] **T-231** · **Should** · any phone\
  Look at the time and size that Memix says before. Compare with the real ones.\
  *Should happen:* About right. (P1-12)
- [ ] **T-232** · **Must** · any phone\
  Start an export, leave Memix, use other apps.\
  *Should happen:* It goes on. A message in the phone's top bar shows the progress. The file is saved. (P1-12)
- [ ] **T-233** · **Should** · any phone\
  First export: say no to notifications.\
  *Should happen:* The export still works. (P1-12)
- [ ] **T-234** · **Should** · any phone\
  Cancel an export. Then export again at once.\
  *Should happen:* Nothing is saved from the first one. No crash. The message in the top bar goes away. (P1-12)
- [ ] **T-235** · **Should** · any phone\
  Close Memix from the recent apps in the middle of an export. Open it again.\
  *Should happen:* "Your last export didn't finish." The draft is safe. (P1-12)
- [ ] **T-236** · **Must** · any phone\
  Fill the phone's storage and export.\
  *Should happen:* A clear message before or during the export. No crash. The draft is safe. (P1-12)
- [ ] **T-237** · **Must** · any phone\
  Look at the watermark in saved videos, wide and tall, 720p and 1080p.\
  *Should happen:* Small "Memix" top left, easy to read, not cut. (P1-13)
- [ ] **T-238** · **Should** · any phone\
  Post one private test on TikTok and one on Instagram Reels.\
  *Should happen:* You decide if the app's top bar covers the mark. (P1-13)
- [ ] **T-239** · **Should** · any phone\
  Export a clip from WhatsApp (480p), one with strong Film grain, and one at 60 fps.\
  *Should happen:* One line of advice shows each time. The export still works. (L-18)
- [ ] **T-240** · **Should** · any phone\
  Post the same clip from Memix and from CapCut in private, with the app's high-quality switch on and off.\
  *Should happen:* The Memix one is as sharp. (L-18)
- [ ] **T-241** · **Must** · any phone\
  On the Exported screen tap TikTok, Instagram, WhatsApp, Shorts, Gallery and More, one by one.\
  *Should happen:* Each app opens with the video in it. If YouTube opens but not Shorts, tell Claude: the name must change to "YouTube". (P5-05)
- [ ] **T-242** · **Should** · any phone\
  Do the same with a photo. Then remove one app and come back.\
  *Should happen:* No Shorts for a photo. The removed app has no tile. (P5-05)
- [ ] **T-243** · **Should** · any phone\
  First tap ever on Instagram, and on TikTok.\
  *Should happen:* A tip about high quality shows once. The switch names in it are the same as in the real apps, in your language. (L-18)
- [ ] **T-244** · **Should** · any phone\
  Tap "Another like this" after a video. Change one text and export.\
  *Should happen:* The first draft is unchanged. (L-26)
- [ ] **T-245** · **Should** · any phone\
  Tap "Make a thumbnail". Drag to a moment, type a title, tap a look, save.\
  *Should happen:* The picture follows. The keyboard hides nothing. It is first in the gallery. (L-42)
- [ ] **T-246** · **Should** · any phone\
  Use that thumbnail as cover in a private TikTok, Instagram and Shorts post.\
  *Should happen:* The whole title shows on your profile. (L-42)

## 18. Drafts and draft files

- [ ] **T-247** · **Must** · any phone\
  Open Drafts. Rename, copy, delete and Undo.\
  *Should happen:* The newest edit is on top. A copy is right above its original. Undo brings the draft back. (P1-14)
- [ ] **T-248** · **Should** · any phone\
  Copy a big draft (about 500 MB). Cancel once.\
  *Should happen:* You see the progress. Cancel leaves nothing behind. (P1-14)
- [ ] **T-249** · **Should** · any phone\
  Make a copy, then delete the original.\
  *Should happen:* The copy still has all pictures, videos and sounds. (P1-14, P2-12)
- [ ] **T-250** · **Should** · any phone\
  Leave a new draft without adding anything.\
  *Should happen:* It is not in Drafts. (P1-04)
- [ ] **T-251** · **Should** · any phone\
  Have 25 drafts and restart Memix.\
  *Should happen:* The list is quick and nothing is lost. (P1-14)
- [ ] **T-252** · **Must** · any phone + a second phone\
  Draft menu, "Send as a file". Send it to a second phone (WhatsApp or Drive). Open it there with "Open file".\
  *Should happen:* Everything is there: sounds, stickers, own LUT, texts. (L-70)
- [ ] **T-253** · **Should** · any phone\
  Send a draft of about 1 GB. Cancel once. Look which apps are offered.\
  *Should happen:* The bar moves, Cancel works, the phone is still usable. (L-70)
- [ ] **T-254** · **Should** · any phone\
  With "Open file", open a photo and a draft file that is only half downloaded.\
  *Should happen:* A clear message. No crash. (L-70)

## 19. Meme hub: prepare first

> **What it is.** People post a finished meme. You look at each one first. Others react, comment, answer and make their own version. No sign-up. Specs: `docs/ux/specs/L-73-meme-hub.md` and, once merged, `docs/ux/specs/L-74-meme-hub-talk-and-video.md`.
> **How it stands on 30 Dec 2026.** All three stages are on `main`, their server part is live, and **Indonesia is open for the phone test**.
> **Test it only with one country open for a short time, and close it after.** The app is not in the store yet, so only your phones see it.
>
> Do these steps in this order. The helper session can do steps 1 to 4 with you.
>
> 1. Check that L-74 and L-75 are merged in the code you build.
> 2. Done 30 Dec: the database change `20261230200000_meme_hub_talk_and_video.sql`.
> 3. Done 30 Dec: the new `hub` function. Builds from before L-74 do not work with it.
> 4. On the Mac, `.env` needs `SUPABASE_URL` and `SUPABASE_SECRET_KEY`, and `ffmpeg` must be installed.
> 5. Find out the country of each phone. It is the region of the FIRST language in the phone's settings, for example "Indonesian (Indonesia)" is `ID`. It is not the region you picked inside Memix.
> 6. Done 30 Dec for Indonesia (`ID`). For another country: `python3 scripts/media/hub_posts.py open` and its two letters. Then restart Memix twice.
> 7. To look at posts: `python3 scripts/media/hub_posts.py review`. Say yes, no with a reason (r, p, o, x), or later.
> 8. When you finish: `python3 scripts/media/hub_posts.py shut ID`, delete the test posts in the app, then `python3 scripts/media/hub_posts.py clean`.
>
> **Limits you can hit while testing:** 10 posts a day from one phone, 10 reports a day from one network (30 for "a child" and "this is me"), 30 written comments a day from one phone. Three refused posts or comments stop that phone for 30 days: test that last. The year of birth is asked only once: to be asked again, delete the app's data, which also deletes your drafts.

- [ ] **T-255** · **Must** · the live server\
  While no country is open (Indonesia is open now: do this one after step 8): look at Home, the bottom bar, the Exported screens and a draft's menu.\
  *Should happen:* Nothing of the hub shows. The bar has Drafts. "Share as a template" is there. (L-73, L-74)
- [ ] **T-256** · **Must** · the live server\
  Do steps 1 to 6.\
  *Should happen:* The two server steps give no error. The hub shows in Memix. (L-73, L-74, L-75)
- [ ] **T-257** · **Should** · the live server + a second phone\
  Open one country. Look on a phone that is set to another country.\
  *Should happen:* That phone shows nothing of the hub. (L-73)
- [ ] **T-258** · **Should** · the live server\
  Look at the first screen of the hub with no memes in it.\
  *Should happen:* "No memes yet" and "Make a meme". Home shows no hub row while there is no post. (L-73)

## 20. Meme hub: post, look and react

- [ ] **T-259** · **Must** · the live server\
  Make a photo meme and save it. Tap "Post to Memix". Give your year of birth, switch on the statement, tap Post.\
  *Should happen:* "Sent". It is in My memes as "Waiting". (L-73)
- [ ] **T-260** · **Must** · the live server + a second phone\
  Look on the second phone before you approve it.\
  *Should happen:* The post is NOT there. (L-73)
- [ ] **T-261** · **Must** · the live server + a second phone\
  Approve it with `review`. Look on the second phone.\
  *Should happen:* It is there, with a made-up name, and in the Home row "Memes from people". (L-73)
- [ ] **T-262** · **Should** · the live server\
  Post from a photo draft's menu in Drafts.\
  *Should happen:* It works the same. (L-73)
- [ ] **T-263** · **Should** · the live server\
  In the form, tap "Another name". Try to Post with the statement off.\
  *Should happen:* A new funny name. It asks you to switch the statement on. (L-73)
- [ ] **T-264** · **Must** · the live server\
  Try to post a meme with a picture from the Google page.\
  *Should happen:* "It has a picture from the web". It cannot be posted. (L-73)
- [ ] **T-265** · **Should** · the live server\
  Post in airplane mode.\
  *Should happen:* "You're offline". The form stays. After connecting it works. (L-73)
- [ ] **T-266** · **Should** · the live server\
  Answer the year with a year that is too young (first time on a phone). Then try to react and post.\
  *Should happen:* "Not yet". Looking and "Make my version" still work. (L-73)
- [ ] **T-267** · **Should** · the live server\
  Type a wrong year, for example 20 or 1800.\
  *Should happen:* It asks for a year with 4 numbers. Nothing is saved. (L-73)
- [ ] **T-268** · **Should** · the live server\
  Look at Hot, New and This week. Scroll to the end.\
  *Should happen:* Each list opens. It ends with "That's everything for now". It does not repeat. (L-73)
- [ ] **T-269** · **Should** · the live server\
  Post a very tall and a very wide meme.\
  *Should happen:* The picture is never cut. (L-73)
- [ ] **T-270** · **Should** · the live server + a second phone\
  Set the second phone's Memix to another language.\
  *Should happen:* It sees posts in its own language and in English only. Names and buttons are in its own language. (L-73)
- [ ] **T-271** · **Must** · the live server + a second phone\
  Tap Laugh on the second phone. Tap it again. Tap the picture twice.\
  *Should happen:* The number goes up by one, goes back, and goes up again. Your first phone sees it after opening the list again. (L-73)
- [ ] **T-272** · **Must** · the live server + a second phone\
  **New, L-74.** Press Laugh long. Choose love, then wow, then sad.\
  *Should happen:* Your choice shows. Only one reaction from you counts at a time. (L-74)
- [ ] **T-273** · **Should** · the live server + a second phone\
  **New, L-74.** Open a post that has different reactions.\
  *Should happen:* Its own screen shows all four with the right numbers. (L-74)
- [ ] **T-274** · **Should** · the live server\
  React in airplane mode.\
  *Should happen:* A message. The reaction goes back to how it was. (L-73, L-74)
- [ ] **T-275** · **Must** · the live server + a second phone\
  On the second phone tap "Make my version". Change the words, save and post it. Approve it.\
  *Should happen:* The picture opens without the old words. The post says "Version of a meme by ..." and is listed under the first one. (L-73)
- [ ] **T-276** · **Should** · the live server\
  Tap "Version of a meme by ..." on a card.\
  *Should happen:* The first meme opens. (L-73)
- [ ] **T-277** · **Should** · the live server + a second phone\
  In My memes switch "Others may make their own version" off.\
  *Should happen:* The second phone has no "Make my version" on that post any more. (L-73)
- [ ] **T-278** · **Should** · the live server\
  Share a post with the share button.\
  *Should happen:* The phone's share sheet opens with the picture. (L-73)
- [ ] **T-279** · **Should** · the live server\
  Go offline and open the hub. Then with an empty phone.\
  *Should happen:* The last list shows with "You're offline". Without one: "Can't load memes" and Try again. (L-73)

## 21. Meme hub: comments and answers (new, L-74)

- [ ] **T-280** · **Must** · the live server + a second phone\
  **New, L-74.** On a post, tap a ready-made reply.\
  *Should happen:* It shows at once, on both phones. (L-74)
- [ ] **T-281** · **Should** · the live server + a second phone\
  **New, L-74.** Look at that reply on a phone in another language.\
  *Should happen:* It is in that phone's language. Check all 12 replies. (L-74)
- [ ] **T-282** · **Should** · the live server\
  **New, L-74.** Tap the same ready-made reply twice on one post.\
  *Should happen:* It is there only once. (L-74)
- [ ] **T-283** · **Must** · the live server + a second phone\
  **New, L-74.** Write a comment. Look on the second phone. Then approve it with `review` and look again.\
  *Should happen:* Before: only you see it, as waiting. After: everyone sees it. (L-74)
- [ ] **T-284** · **Should** · the live server\
  **New, L-74.** Write exactly 200 characters, then try more. Use emoji and Hindi too.\
  *Should happen:* 200 is the most. No emoji is cut in half. (L-74)
- [ ] **T-285** · **Must** · the live server\
  **New, L-74.** Try comments with a web address, a mail address, an @name and a phone number (made-up ones).\
  *Should happen:* Each is refused, with a reason you understand. (L-74)
- [ ] **T-286** · **Should** · the live server\
  **New, L-74.** Write normal sentences with dots and numbers, like "so good... 2026".\
  *Should happen:* They are taken. If a harmless one is refused, write it down. (L-74)
- [ ] **T-287** · **Should** · the live server\
  **New, L-74.** Send a comment in airplane mode.\
  *Should happen:* A message. Your words stay. (L-74)
- [ ] **T-288** · **Should** · the live server\
  **New, L-74.** Refuse a comment in `review`.\
  *Should happen:* Others never see it. My memes says "not accepted" with the reason. (L-74)
- [ ] **T-289** · **Should** · the live server\
  **New, L-74.** Open My memes.\
  *Should happen:* Your own comments are there, each with its state. (L-74)
- [ ] **T-290** · **Must** · the live server + a second phone\
  **New, L-74.** Delete your own comment.\
  *Should happen:* It is gone on both phones. The number goes down. (L-74)
- [ ] **T-291** · **Must** · the live server + a second phone\
  **New, L-74.** On your own meme, remove a comment from the other phone. Try it on a meme that is not yours.\
  *Should happen:* You can on your own meme. You cannot on another person's meme. (L-74)
- [ ] **T-292** · **Should** · the live server\
  **New, L-74.** Hide a comment. Block the person who wrote one.\
  *Should happen:* They are gone on your phone, also after a restart. Undo works. (L-74)
- [ ] **T-293** · **Must** · the live server + a second phone\
  **New, L-74.** Report a written comment as "This is me".\
  *Should happen:* It is gone for everyone at once. It comes back in `review` as reported. (L-74)
- [ ] **T-294** · **Must** · the live server + a second phone\
  **New, L-74.** On a post tap "Answer with a meme". Make a photo meme and save it. In the Post form leave the answer switch on. Post and approve.\
  *Should happen:* It is listed under the first post as an answer, not as a version. (L-74)
- [ ] **T-295** · **Should** · the live server\
  **New, L-74.** Do it again, but switch the answer off in the form.\
  *Should happen:* It is a normal post. (L-74)
- [ ] **T-296** · **Should** · the live server\
  **New, L-74.** Start an answer, close Memix, and post a meme later.\
  *Should happen:* It is not an answer by mistake. (L-74)

## 22. Meme hub: Memes tab (new, L-74)

- [ ] **T-297** · **Must** · the live server\
  **New, L-74.** With the hub open, look at the bottom bar and at Home.\
  *Should happen:* The bar has Memes in the place of Drafts. Home has a Drafts row that opens the full list. (L-74)
- [ ] **T-298** · **Must** · the live server\
  **New, L-74.** Open Drafts from Home. Open, rename, copy and delete a draft. Go back.\
  *Should happen:* All works as before. Back returns to Home. (L-74, P1-14)
- [ ] **T-299** · **Should** · the live server\
  **New, L-74.** Close the country (`shut`) and restart Memix twice.\
  *Should happen:* The Drafts tab is back. The Memes tab and the Home row are gone. No draft is lost. (L-74)
- [ ] **T-300** · **Should** · any phone\
  **New, L-74.** Open the app in all five languages with the Memes tab.\
  *Should happen:* The names in the bar are whole, also with the largest text. (L-74)

## 23. Meme hub: video memes (new, L-75)

- [ ] **T-301** · **Must** · the live server + a second phone\
  **New, L-75.** Export a video meme under 30 seconds. Tap "Post to Memix" on its Exported screen. Approve it: watch it to the end with sound.\
  *Should happen:* You see progress while it gets ready. The second phone has it after you approve. (L-75)
- [ ] **T-302** · **Should** · the live server\
  **New, L-75.** Post a video from Drafts.\
  *Should happen:* It works the same. (L-75)
- [ ] **T-303** · **Must** · the live server\
  **New, L-75.** Scroll the list. Open a video post and tap it.\
  *Should happen:* Nothing plays by itself. On its own screen it plays with sound after a tap. (L-75)
- [ ] **T-304** · **Should** · the live server\
  **New, L-75.** While it plays: go back, press Home, get a call.\
  *Should happen:* The sound stops. It never plays on in the background. (L-75)
- [ ] **T-305** · **Must** · the live server\
  **New, L-75.** Try to post a video of 31 seconds or more, then one of exactly 30 seconds.\
  *Should happen:* The long one is refused with a message. The other works. (L-75)
- [ ] **T-306** · **Must** · the live server\
  **New, L-75.** Try to post a video with a picture from the Google page, or with a GIF from the GIF search.\
  *Should happen:* Refused with a message. (L-75)
- [ ] **T-307** · **Should** · the live server\
  **New, L-75.** Look at a video post.\
  *Should happen:* There is no "Make my version". Answers, comments and reactions work. (L-75)
- [ ] **T-308** · **Should** · the live server\
  **New, L-75.** Post a full 30 second video with much movement. Then a tall, a square and a wide one.\
  *Should happen:* All arrive (the limit is 8 MB), look fine and have the right shape. (L-75)
- [ ] **T-309** · **Should** · the live server\
  **New, L-75.** Play a video on slow mobile data, then in airplane mode.\
  *Should happen:* You see that it loads. Offline gives a message. No crash. (L-75)
- [ ] **T-310** · **Should** · the live server\
  **New, L-75.** Leave the form while the video gets ready.\
  *Should happen:* It stops. No copy is left in your gallery. (L-75)

## 24. Meme hub: safety, My memes and deleting

- [ ] **T-311** · **Must** · the live server + a second phone\
  Report a post as "Nudity or sex".\
  *Should happen:* It is gone for everyone at once, and on your phone for good. My memes on the other phone says it is being checked. (L-73)
- [ ] **T-312** · **Should** · the live server + a second phone\
  Report a post as "Hate" from one phone.\
  *Should happen:* It is gone only on your phone. It is hidden for all after three different people. (L-73)
- [ ] **T-313** · **Should** · the live server\
  In `review` say yes to a reported post.\
  *Should happen:* It is back for others. (L-73)
- [ ] **T-314** · **Must** · the live server\
  Hide a post. Block a person. Use Undo once.\
  *Should happen:* The post, or everything from that person, is gone. Undo brings it back. (L-73)
- [ ] **T-315** · **Must** · the live server\
  Delete one post in My memes. Look on the second phone.\
  *Should happen:* It is gone. Versions by other people stay and say "Version of a deleted meme". (L-73)
- [ ] **T-316** · **Must** · the live server\
  About Memix, "My memes on Memix", "Delete everything I posted".\
  *Should happen:* All posts, comments and reactions are gone on both phones. Your drafts stay. (L-73, L-74)
- [ ] **T-317** · **Should** · the live server\
  Close the country. Open About Memix.\
  *Should happen:* "My memes on Memix" is still there and deleting still works. (L-73)
- [ ] **T-318** · **Should** · the live server\
  Open a post that was just deleted by its maker.\
  *Should happen:* "This meme is gone". (L-73)
- [ ] **T-319** · **Should** · the live server\
  Refuse a post for each of the four reasons.\
  *Should happen:* My memes says the right reason in plain words. (L-73)
- [ ] **T-320** · **Nice** · the live server\
  Last of all, on a spare phone: get three posts or comments refused, then post again.\
  *Should happen:* "We can't take more memes right now". That phone is stopped for 30 days. (L-73, L-74)
- [ ] **T-321** · **Must** · the live server\
  Do step 8: close the country and clean up.\
  *Should happen:* The hub is gone from both phones. No test post is left on the server. (L-73)
- [ ] **T-322** · **Must** · your own account\
  Before you open it for real people: your own legal check, the new privacy policy, the store forms sent again (also with comments and video), 20 to 30 own memes posted, and time to review every day.\
  *Should happen:* All done, in the order in `docs/pm/STATUS.md`, L-73. (L-73, L-74, L-75)

## 25. About, privacy and credits

- [ ] **T-323** · **Should** · any phone\
  Open About Memix from Home.\
  *Should happen:* You see privacy, usage statistics, credits and the version. Back returns to Home. (P5-01)
- [ ] **T-324** · **Must** · any phone\
  Turn "Share usage statistics" off and on. Restart.\
  *Should happen:* The choice stays. (P5-01, P5-04)
- [ ] **T-325** · **Should** · the live server\
  Set the privacy policy address (section 34). Tap the row.\
  *Should happen:* It opens in the browser. Without an address there is no row. (P5-01, P6-04b)
- [ ] **T-326** · **Should** · any phone + USB to the Mac\
  In the Europe test, open Privacy choices. Then in airplane mode.\
  *Should happen:* Google's form opens. Offline gives a message. (P5-01)
- [ ] **T-327** · **Should** · any phone\
  Open Credits and licenses. Search, open a font and an open-source license.\
  *Should happen:* All open. No GPL or LGPL in the list. (P5-07)
- [ ] **T-328** · **Should** · the live server\
  Compare the number of credits with the number of items in the catalog that need one.\
  *Should happen:* The same number in each list. (P5-07)

## 26. Languages

- [ ] **T-329** · **Must** · any phone\
  Use Memix in English, Indonesian, Spanish, Portuguese and Hindi. Walk through Home, both editors and export.\
  *Should happen:* No English words left, nothing cut off. (P5-06a, P3-11)
- [ ] **T-330** · **Should** · any phone\
  Change the language in Memix on Android 13 or newer, and on Android 10 to 12 if you have such a phone.\
  *Should happen:* It changes at once and stays after a restart. (P3-11)
- [ ] **T-331** · **Should** · any phone\
  Look at big titles in Hindi, and type Hindi in all fonts.\
  *Should happen:* No empty boxes. Marks above and below letters are whole. (P1-17, L-44, P4-11)
- [ ] **T-332** · **Should** · any phone\
  Type Arabic or Hebrew with the Typewriter animation.\
  *Should happen:* It comes from right to left. (P4-11)
- [ ] **T-333** · **Must** · a paid reviewer\
  Give the texts and jokes to one native reader for Indonesian, Spanish, Portuguese and Hindi.\
  *Should happen:* Their changes are in and `./gradlew checkTranslations` passes. (P5-06b, L-25)
- [ ] **T-334** · **Must** · any phone\
  Read the Google name in the Translate sheet next to Google's own rules page.\
  *Should happen:* Button and result name Google the way the page asks. (L-63)

## 27. Offline and bad days

- [ ] **T-335** · **Must** · any phone\
  Airplane mode: open Memix, make a photo meme and a video meme, save both.\
  *Should happen:* Everything works. Only online lists say that you are offline. (P3-01, P1-12)
- [ ] **T-336** · **Should** · the live server\
  Airplane mode: open Sounds. Play the starter sounds and sounds you played before.\
  *Should happen:* They play. Others say to connect. (P3-04, P3-01)
- [ ] **T-337** · **Should** · the live server\
  Stop the internet in the middle of a sound download, then connect.\
  *Should happen:* It tries again or offers Try again. (P3-04)
- [ ] **T-338** · **Should** · any phone\
  Fill the phone's storage. Import a video, add a sticker, reverse a clip, copy a draft.\
  *Should happen:* A clear message each time. Nothing half made is left. (P1-02, P4-10, P4-12a)
- [ ] **T-339** · **Should** · any phone\
  Get a phone call while you edit, play and record.\
  *Should happen:* Memix stops the sound and works after the call. (P1-04, P3-08)
- [ ] **T-340** · **Should** · any phone\
  Turn the phone, change the text size and change dark mode in the middle of editing.\
  *Should happen:* You are at the same place, nothing is lost. (P1-04, P2-01)
- [ ] **T-341** · **Should** · any phone\
  Turn on battery saver and export a video.\
  *Should happen:* It ends, only slower. (P1-12)

## 28. Ads and watermark removal

> A debug or benchmark build always shows Google's test ads. Never tap real ads yourself. Details: `docs/qa/phase-5/engineer-hand-checks.md` (P5-02, P5-03).

- [ ] **T-342** · **Must** · any phone\
  Export sheet, Remove. Watch the test ad to the end. Export.\
  *Should happen:* No mark in that file. The next export has the mark again. (P5-02)
- [ ] **T-343** · **Should** · any phone\
  The same in the photo editor, with Save and with Copy.\
  *Should happen:* No mark, one time only. (P5-02)
- [ ] **T-344** · **Should** · any phone\
  Close the ad too early. Then try it offline.\
  *Should happen:* The mark stays, with a clear message. (P5-02)
- [ ] **T-345** · **Should** · any phone\
  Get the reward, cancel the export, export again.\
  *Should happen:* The reward is still there. (P5-02)
- [ ] **T-346** · **Must** · any phone + USB to the Mac\
  Make 10 exports, photos and videos mixed (reset the counter first, see P5-03).\
  *Should happen:* A full-screen ad only at 3, 6 and 9. Never at the first. (P5-03)
- [ ] **T-347** · **Must** · any phone\
  Use both editors and the export sheet for 10 minutes. Leave the screen while an ad loads.\
  *Should happen:* Never an ad in an editor or while a video exports. (P5-03)
- [ ] **T-348** · **Should** · any phone\
  Tap Remove and, at once, Export on slow internet.\
  *Should happen:* No ad comes over the Exporting screen. (P5-02)
- [ ] **T-349** · **Should** · any phone\
  Export offline when an ad is due.\
  *Should happen:* The result shows at once, with no waiting. (P5-03)
- [ ] **T-350** · **Should** · any phone\
  Make an export with a reward when a full-screen ad is due.\
  *Should happen:* No second ad right after it. (P5-02, P5-03)
- [ ] **T-351** · **Should** · the live server\
  In Remote Config set `interstitial_enabled` to false.\
  *Should happen:* After a restart no full-screen ad comes. (P5-03)
- [ ] **T-352** · **Must** · a real ad account\
  Put your real AdMob ids in `local.properties` and make a release build. Do not tap the ads.\
  *Should happen:* Real ads load. The Europe form shows in a Europe region. (P5-01, P5-02, P5-03)

## 29. Large text, screen reader and access

- [ ] **T-353** · **Must** · any phone\
  Set the phone's text to the largest size. Walk through Home, both editors and export in Spanish and Hindi.\
  *Should happen:* Nothing you need is cut off or out of reach. Lists scroll. (P0-04, P5-06a, L-72)
- [ ] **T-354** · **Should** · any phone\
  The same on a small phone or with the largest display size.\
  *Should happen:* You can still reach every button. (P5-06a, P4-14)
- [ ] **T-355** · **Must** · any phone\
  Turn on TalkBack. Make a photo meme with one text and save it.\
  *Should happen:* Every button has a name and you can finish. (P2-03, P2-08)
- [ ] **T-356** · **Should** · any phone\
  With TalkBack: make a video, add a sound, split a clip and export.\
  *Should happen:* You can do it. Changes are spoken. (P1-05, P3-05, P1-12)
- [ ] **T-357** · **Should** · any phone\
  With TalkBack: use Beats.\
  *Should happen:* You can add, find and remove marks. If this is too hard, tell Claude (L-11). (P4-14, L-11)
- [ ] **T-358** · **Should** · the live server\
  With TalkBack: read a hub post, react, comment and report.\
  *Should happen:* It reads "Meme by ... Words: ..." and the numbers. (L-73, L-74)
- [ ] **T-359** · **Should** · any phone\
  With TalkBack: Sounds, Templates, Stickers, the share forms and full screen.\
  *Should happen:* Names, switches and messages are read. (L-12, L-22, L-27, L-33, L-15)
- [ ] **T-360** · **Should** · any phone\
  Turn on "Remove animations". Use the app.\
  *Should happen:* Things appear without moving. Everything works. (L-29, P4-11)
- [ ] **T-361** · **Nice** · any phone\
  Use a keyboard with the phone. Press Tab, Enter and Escape.\
  *Should happen:* You see where you are. Escape closes sheets. (P1-06)

## 30. Speed, heat and memory

> Use the `installBenchmark` build for all numbers. How to measure and where to write: `docs/qa/phase-6/engineer-hand-checks.md`.

- [ ] **T-362** · **Must** · any phone + USB to the Mac\
  On the benchmark build do one full round: import, text, sound, Remove BG, captions, export, reopen, share.\
  *Should happen:* No crash. The debug build cannot find this kind of problem. (P1-15)
- [ ] **T-363** · **Must** · any phone + USB to the Mac\
  Measure start to Home, and opening an editor.\
  *Should happen:* Under 1.5 seconds and under 1 second. (P6-02b)
- [ ] **T-364** · **Must** · any phone + USB to the Mac\
  Export 60 seconds at 1080p, 30 fps. Measure the time.\
  *Should happen:* 60 seconds or less. (P1-12, P6-02b)
- [ ] **T-365** · **Must** · any phone\
  Play a 1080p video with 6 tracks. Scroll the timeline. Drag layers on a photo with 10 layers.\
  *Should happen:* No visible delay. (P1-04, P1-05, P2-01, P6-02b)
- [ ] **T-366** · **Should** · any phone\
  Play a video with 5 overlays, 4 moving stickers, 4 moving texts and an effect.\
  *Should happen:* It is still good to watch (30 fps). (P4-01, P4-06, P4-11, P4-12)
- [ ] **T-367** · **Should** · any phone + USB to the Mac\
  Open and close each editor, export, templates and sounds 5 times on the debug build.\
  *Should happen:* LeakCanary shows no leak. (P6-02b)
- [ ] **T-368** · **Should** · any phone\
  Edit for 20 minutes. Do Remove BG, Steady, Smooth and captions one after the other.\
  *Should happen:* The phone gets warm, not too hot. Memix does not close. (P4-13, L-58, L-59)
- [ ] **T-369** · **Should** · any phone + USB to the Mac\
  Make the speed profile on the Mac and commit it.\
  *Should happen:* Start is faster than before. The numbers are in the table. (P6-02b)
- [ ] **T-370** · **Should** · the Mac only\
  Look at the download size.\
  *Should happen:* Under 50 MB (about 42 MB on 29 Dec). (P6-02b, L-64)

## 31. iPhone

> First on the Mac: `iosApp/Config.local.xcconfig` (copy the `.example`) and `GoogleService-Info.plist`, then build and run in Xcode. Read `docs/qa/phase-7/owner-checklist-P7-08.md` first. All exact steps are in `docs/qa/phase-7/engineer-hand-checks.md`: the numbers below are its check numbers. No part of Memix has run on an iPhone yet.
>
> **These items come on top of sections 1 to 30.** After them, do the "Must" items of sections 1 to 30 again on the iPhone.

- [ ] **T-371** · **Must** · a Mac and iPhone\
  Build and run on your iPhone. Walk through every screen.\
  *Should happen:* It starts and every screen opens. Nothing is under the top island or the bottom line. (P7-02b)
- [ ] **T-372** · **Must** · a Mac and iPhone\
  Look at a video with a photo, an overlay, a filter, a mask, an effect and a transition.\
  *Should happen:* Nothing is black. The log has no "kernel was refused". (P7-04b (0, 11, 21, 30))
- [ ] **T-373** · **Must** · a Mac and iPhone\
  Export at 720p and 1080p. Look at the file in Photos.\
  *Should happen:* The Memix mark is there. Picture, sound and length are right. (P7-05b (0 to 3, 8, 10))
- [ ] **T-374** · **Should** · a Mac and iPhone\
  Open a project with an upright and a wide video. Scrub, trim, split, change speed.\
  *Should happen:* It follows in about 0.1 second. No flash of black. (P7-03b (1 to 8))
- [ ] **T-375** · **Should** · a Mac and iPhone\
  Look at the small pictures on the timeline while you scroll.\
  *Should happen:* They fill in and are the right way up. (P7-03c (9 to 11))
- [ ] **T-376** · **Should** · a Mac and iPhone\
  Compare crop, turn, Fit, Fill, backgrounds and stickers with Android.\
  *Should happen:* The same. (P7-04b (1 to 10))
- [ ] **T-377** · **Should** · a Mac and iPhone\
  Compare masks, green screen, filters and texts with Android.\
  *Should happen:* The same. Texts have their own color, not black. (P7-04b (11 to 20), L-44)
- [ ] **T-378** · **Should** · a Mac and iPhone\
  Compare all effects with Android.\
  *Should happen:* The same. (P7-04b (21 to 29), L-47)
- [ ] **T-379** · **Should** · a Mac and iPhone\
  Compare all transitions and text animations with Android.\
  *Should happen:* The same. (P7-04b (30 to 44), L-43)
- [ ] **T-380** · **Should** · a Mac and iPhone\
  Measure heavy scenes in Instruments: effect, text and look; a transition with a moving text.\
  *Should happen:* Under 16 ms for each picture. (P7-04b (19, 29, 37))
- [ ] **T-381** · **Must** · a Mac and iPhone\
  Record a voiceover, import an m4a, play a 2x clip that fades out. Then the silent switch.\
  *Should happen:* All sounds are right. You hear the preview with the silent switch on. (P7-06b (G1 to G4, 1))
- [ ] **T-382** · **Should** · a Mac and iPhone\
  Compare the mix, voices, echo, speed and waves with Android, side by side.\
  *Should happen:* They sound the same. If the pitch is worse, tell Claude (P7-06c). (P7-06b (2 to 15), L-48)
- [ ] **T-383** · **Should** · a Mac and iPhone\
  Leave Memix in the middle of an export. Close it in the middle. Fill the storage. Cancel.\
  *Should happen:* It pauses and goes on when you come back. Clear messages. (P7-05b (4 to 7, 12, 17, 20))
- [ ] **T-384** · **Should** · a Mac and iPhone\
  Export 60 seconds at 1080p30. Look for leaks.\
  *Should happen:* About 60 seconds. No leaks. (P7-05b (13 to 15))
- [ ] **T-385** · **Should** · a Mac and iPhone\
  Compare the colors of an export with and without the mark.\
  *Should happen:* The same. (P7-05b (19))
- [ ] **T-386** · **Should** · a Mac and iPhone\
  Reverse a clip.\
  *Should happen:* Lips and sound stay together. (P7-05b (9, 16))
- [ ] **T-387** · **Must** · a Mac and iPhone\
  Remove the background of an upright and a wide video, and of photos.\
  *Should happen:* The cut-out is the right way up and not stretched. (P7-07b (24 first, then all))
- [ ] **T-388** · **Should** · a Mac and iPhone\
  Pick photos and videos, also from iCloud, HEIC and HEVC. Cancel once.\
  *Should happen:* The right order. Cancel works. (P7-08b (part 1, 1 to 4))
- [ ] **T-389** · **Should** · a Mac and iPhone\
  Import sounds and stickers from Files. Paste a copied meme in Messages.\
  *Should happen:* All work. (P7-08b (part 1, 2, 10), P7-06b (12))
- [ ] **T-390** · **Should** · a Mac and iPhone\
  Say no to Photos, then save.\
  *Should happen:* Memix explains and offers Settings or Share. (P7-08b (part 1), P7-09b (15))
- [ ] **T-391** · **Must** · a Mac and iPhone\
  First start: consent form (Europe), then region, then Apple's tracking question.\
  *Should happen:* In this order, one after the other, never over an editor. Both answers work. (P7-08b (part 2, 1 to 7, 14))
- [ ] **T-392** · **Should** · a Mac and iPhone\
  Ads: 1 in 3 exports, never the first. The reward removes the mark once. Close or leave an ad.\
  *Should happen:* The same rules as Android. Memix never hangs. (P7-08b (part 2, 10, 11))
- [ ] **T-393** · **Should** · a Mac and iPhone\
  Make a test crash. Change one Remote Config value.\
  *Should happen:* The crash is readable in Crashlytics. The value arrives. (P7-08b (part 2, 8, 9))
- [ ] **T-394** · **Should** · a Mac and iPhone\
  Settings, Memix, Language: choose each of the five.\
  *Should happen:* Memix restarts in that language. The draft is kept. Permission questions are in that language. (P7-02b (1, 8))
- [ ] **T-395** · **Should** · a Mac and iPhone\
  Swipe back, turn the phone, use the largest text, feel the small vibrations, let the screen lock.\
  *Should happen:* It feels like an iPhone app. The screen stays on while you record or export. (P7-02b (2 to 7))
- [ ] **T-396** · **Should** · a Mac and iPhone\
  Save photos as JPG, PNG and GIF. Compare with Android.\
  *Should happen:* The same. (P7-09b (2 onward))
- [ ] **T-397** · **Should** · a Mac and iPhone\
  WhatsApp test, 5 minutes: the share tile, then a sticker pack. First check that the WebP picture is made (check 1).\
  *Should happen:* If it works, tell Claude to switch it on. It is off in the code now. (P7-08b (part 1, 6), P7-09b (1))
- [ ] **T-398** · **Should** · a Mac and iPhone\
  Try iPhone versions of the new tools: Camera, Auto captions, Eye contact, Steady, Smooth, Only voice, Face, Light, Short clips, draft file.\
  *Should happen:* All work. Each was only compiled for iPhone so far. (L-38 to L-70)
- [ ] **T-399** · **Should** · a Mac and iPhone\
  Translate on iOS 18 or newer. Close the system's download question.\
  *Should happen:* It leads back to the choices. (Does not work in the simulator.) (L-63)
- [ ] **T-400** · **Should** · a Mac and iPhone + a second phone\
  Send a draft file from Android to iPhone, and back.\
  *Should happen:* Everything is in its place. (L-70)
- [ ] **T-401** · **Should** · a Mac and iPhone\
  HDR and 60 fps clips from the iPhone: Steady, Smooth, Remove BG and export.\
  *Should happen:* Colors stay right. (L-58, L-59, P7-07b)
- [ ] **T-402** · **Should** · a Mac and iPhone\
  Open Memix on an iPad, if you have one.\
  *Should happen:* It works in iPhone size. (P7-02b)
- [ ] **T-403** · **Must** · a Mac and iPhone\
  Your Apple steps: enrollment, sign in Xcode, TestFlight, store page, privacy answers, review notes.\
  *Should happen:* The build is in TestFlight. Do steps M1 to M7 of `docs/pm/policy/app-store-forms.md` first. (P7-01, P7-10b)

## 32. Checks for the helper session (phone on the Mac by USB)

> These need `adb`, `ffprobe`, a screenshot next to a reference picture, or a debug hook. The helper session does them, you watch. "The list" is `docs/pm/STATUS.md`, "End-of-build QA and approval list". Reference pictures: `docs/qa/references/`.

- [ ] **T-404** · **Should** · any phone + USB to the Mac\
  Turn on Firebase DebugView with the real `google-services.json`. Walk through `docs/qa/phase-5/analytics-audit.md`, plus the hub events.\
  *Should happen:* Every event comes with its fields. Never a text, a file name or a search word. (P5-04, L-73)
- [ ] **T-405** · **Should** · any phone + USB to the Mac\
  The same in the Europe test: accept, decline, part of it, change it later. Also the US-state test.\
  *Should happen:* Nothing is sent before the answer. If the US test prints `keys=none`, tell Claude. (P5-04)
- [ ] **T-406** · **Should** · any phone + USB to the Mac\
  Make a test crash with the `memix.testCrash` hook.\
  *Should happen:* Crashlytics shows it with readable names. (P0-08, P1-15)
- [ ] **T-407** · **Should** · any phone + USB to the Mac\
  Save, kill and reopen a project with the hooks of P1-01 and P1-07.\
  *Should happen:* "identical" in the log. (P1-01, P1-07)
- [ ] **T-408** · **Should** · any phone + USB to the Mac\
  Read an exported file with `ffprobe`: length, size, fps, sound start.\
  *Should happen:* All as chosen. Sound and picture start together. (P1-03, P1-12, P1-08)
- [ ] **T-409** · **Should** · any phone + USB to the Mac\
  Compare exported pictures with the reference pictures for formats, text, photo tools, overlays, keyframes, masks, green screen, filters, effects, transitions, framing and stickers.\
  *Should happen:* They look the same. Then save the real ones as the new references. (P2-02, P2-04, P2-11, P4-01, P4-02, P4-03, P4-04, P4-06, P4-07, P4-08, P4-12, P4-16, L-19, L-47)
- [ ] **T-410** · **Should** · any phone + USB to the Mac\
  Sound comparison ("null test"): export with and without effects and transitions, compare the files.\
  *Should happen:* Preview and export are the same. A transition does not change the sound. (P3-09, P4-08)
- [ ] **T-411** · **Should** · any phone + USB to the Mac\
  Look at `MemixReverse` in the log while you reverse a 60 second clip.\
  *Should happen:* If the phone refuses "all-intra", tell Claude: the ticket comes back. (P4-10)
- [ ] **T-412** · **Should** · any phone + USB to the Mac\
  Run `overlay-check` first, then the other overlay checks: change see-through while paused, hide, sound, a phone with few decoders.\
  *Should happen:* Overlays show, with nothing covering them. (P4-01, P4-02, P4-04, P4-16)
- [ ] **T-413** · **Should** · any phone + USB to the Mac\
  Open one exported GIF in a browser and with `ffprobe`.\
  *Should happen:* 20 fps, repeats, no broken picture. (P4-12b)
- [ ] **T-414** · **Should** · any phone + USB to the Mac\
  Measure the cut-out: photo of 12 MP (middle of 5 tries), video of 10 and 60 seconds, memory, heat.\
  *Should happen:* Photo under 1.5 seconds. Write all numbers down. (P2-06, P4-13)
- [ ] **T-415** · **Should** · any phone + USB to the Mac\
  Measure the brightness of flashing effects in an exported file.\
  *Should happen:* At most 3 flashes in a second. (P4-06, P4-08)
- [ ] **T-416** · **Should** · any phone + USB to the Mac\
  Check a phone with Android 10 or 11 (an emulator is fine): start, language, blur, pixelate, filters, export.\
  *Should happen:* The same look as on a new phone. (P2-04, P2-05, P3-11, P4-06)
- [ ] **T-417** · **Should** · any phone + USB to the Mac\
  Leak and speed checks per ticket, as far as sections 1 to 30 did not cover them: the rest of parts C and "P4 device checks" of the list.\
  *Should happen:* Each has a result in the list. (P3-01 to P3-15, P4-01 to P4-16)
- [ ] **T-418** · **Should** · any phone + USB to the Mac\
  Take the screenshots that the designer still waits for (their names are in the list and in `docs/ux/reviews/`).\
  *Should happen:* Saved in the folders named there. (P4-01 to P4-16, P5-01 to P5-07, P7-02a, P7-05a, P7-08a1, P7-09a)
- [ ] **T-419** · **Nice** · any phone + USB to the Mac\
  After every update of Media3, look at Blend, Screen, again in the preview and the saved video.\
  *Should happen:* Still right. (P4-03a)

## 33. Live server and content

> Many "apply this migration" steps in older notes are done. Only the hub change of section 19 is open. The free server pauses after about a week without use: wake it in the Supabase dashboard if lists stay empty.

- [ ] **T-420** · **Must** · the live server\
  Read, write and delete checks with the app's public key: `docs/qa/phase-3/engineer-hand-checks.md`, P3-13 part B.\
  *Should happen:* Reading works. Upload, change and delete are refused. (P3-13, L-22, L-27, L-33, L-73)
- [ ] **T-421** · **Must** · your own account\
  Set `media_base_url` in Firebase Remote Config, if it is not set.\
  *Should happen:* Online sounds and pictures load without the fallback value. (P3-13, P1-15)
- [ ] **T-422** · **Should** · your own account\
  Delete the old Edge Function `upload-starters` in the Supabase dashboard.\
  *Should happen:* It is gone. (P3-13)
- [ ] **T-423** · **Should** · the live server\
  Take one sound down: set `is_active` to false. Then set it back.\
  *Should happen:* It leaves the app after the next refresh, and comes back. (P3-13)
- [ ] **T-424** · **Should** · the Mac only\
  Run the rule checks of P6-09 and read the word lists in five languages.\
  *Should happen:* A refused word is caught. You agree with the lists. (P6-09)
- [ ] **T-425** · **Must** · the live server\
  Load the real content: up to 500 sounds, 40 video and 60 photo templates, 20 sticker packs. You approve each batch.\
  *Should happen:* Each item has a source, a license, a proof and a credit. Or you decide that the launch needs fewer. (P3-12b, P4-15b)
- [ ] **T-426** · **Should** · the live server\
  After loading, open one item of each kind on the phone and look at its credit line.\
  *Should happen:* It opens, moves, plays, and shows the credit. (P4-15a, P4-15b, P5-07)
- [ ] **T-427** · **Should** · the live server\
  Change a value for one item's region or trending list. Look at the Local and Trending tabs.\
  *Should happen:* The right country sees it. (P3-01, P3-02)
- [ ] **T-428** · **Must** · your own account\
  Move the media files to Cloudflare R2: `docs/runbooks/r2-move.md`.\
  *Should happen:* `verify_media_base.py` is clean. Sounds, templates and stickers load from the new address without a new app. (P6-07b)
- [ ] **T-429** · **Should** · the Mac only + the live server\
  After the move, share a sound, a sticker and a hub post, and delete the hub post.\
  *Should happen:* They still work, and the hub file is really deleted. (P6-07b, L-22, L-33, L-73)

## 34. Your steps before the store

- [ ] **T-430** · **Must** · your own account\
  Publish the website: privacy policy, support page and `app-ads.txt` (`docs/runbooks/site.md`). Set `privacy_policy_url`.\
  *Should happen:* All three addresses open. About Memix shows the policy row. (P6-04b, L-22)
- [ ] **T-431** · **Must** · your own account\
  Fill in or send again the Play forms: Data safety, content rating, ages, ads, foreground service (`docs/pm/policy/play-forms.md`).\
  *Should happen:* Google accepts them. They also name community items, camera, and the hub if you open it. (P6-05b, L-22, L-35, L-64)
- [ ] **T-432** · **Must** · your own account\
  Have the license sentences and the sharing statements (sounds, templates, stickers, hub) read in your legal check.\
  *Should happen:* You are satisfied with them. (L-22, L-27, L-33, L-73)
- [ ] **T-433** · **Must** · a real ad account\
  AdMob: app, ad units, and the Europe message.\
  *Should happen:* The ids are in `local.properties`, never in the repo. (P5-01)
- [ ] **T-434** · **Must** · your own account\
  Build, sign and upload a build to internal testing (`/play-release`). Install it from there.\
  *Should happen:* It installs and passes the "Do these first" list. (P1-15)
- [ ] **T-435** · **Must** · your own account\
  Closed test: at least 12 testers for 14 days without a break. Then ask Google for production access.\
  *Should happen:* Access is granted. Crash-free users 99.5% or more. (P5-08)
- [ ] **T-436** · **Should** · your own account\
  Store page: 8 screenshots, texts in five languages (`docs/ux/store/screenshot-plan.md`).\
  *Should happen:* No picture shows something that is not live. (P6-03b)
- [ ] **T-437** · **Should** · your own account\
  Decide the open questions: height of the watermark, "Shorts" or "YouTube", harshness of Glitch and Static, clear pictures on black, read aloud on iPhone.\
  *Should happen:* Each decision is written down. (P1-13, P5-05, P4-06, P7-04, L-57)
- [ ] **T-438** · **Must** · your own account\
  Release in steps: 10%, 50%, 100%. Watch crashes.\
  *Should happen:* 99.5% crash-free or better at each step. (P6-01, P6-06)


---

## What is on purpose not there

Do not report these as bugs.

- **GIFs tab** and **Read aloud:** switched off until you set a value in Remote Config (T-209 and section 16).
- **Meme hub:** nothing shows until a country is open (section 19).
- **WhatsApp on iPhone** (share tile and sticker packs): off until the 5 minute test in section 31.
- **A small number of online sounds and no online templates or packs:** the content is not loaded yet (T-425).
- Auto captions need Android 13 or newer. Video background removal works for people only. Above 10x a clip has no sound.
- Not built: TalkBack for each single beat mark (L-11), locked tracks (L-02), keyboard shortcuts (L-01), big head on a moving face (L-32), and L-04 to L-09 as tickets of their own.

## Where the old open checks went

Every open point of "End-of-build QA and approval list" in `docs/pm/STATUS.md` (30 Dec 2026) is in this list:

| In the old list | Here |
| --- | --- |
| A. Phase 1 and 2 pass, 10 sounds, test crash, watermark post, first upload | Sections 1 to 8, 12, 17, 18, 32; T-160, T-362, T-434 |
| B. Phase 3 server steps | Section 33 (migrations and starter upload are done); T-421, T-425, T-432 |
| C. Phase 3 device checks | T-173, T-049, T-363, sections 12, 26, 29, 32 |
| P4-01 to P4-16 device checks and the designer's open states | Sections 6 to 10, 14, 15; the exact measurements and screenshots in section 32 |
| P4-05, P4-15 owner steps | Section 33; T-425 |
| L-10 | Last item of section 14 |
| P5-01 to P5-07 | Sections 1, 17, 25, 28, 29, 32; owner steps in section 34 |
| P5-06b reviewers | T-333 |
| P6-02b, P6-08, P6-09 | Section 30; section 1; section 33 |
| P6-03b, P6-04b, P6-05b | Section 34 |
| P6-07b (R2) | T-428 |
| P7-02b to P7-10b | Section 31 |
| L-03, L-12 to L-15, audit of 23 Dec | Sections 1, 2, 6, 12, 29 |
| L-16 to L-70 | Sections 3 to 18 |
| L-22, L-27, L-33 (sharing) | Sections 13, 14, 15 |
| L-71 (Hide this) | T-207 and the item after it |
| L-72 (tool bars) | Sections 3 and 6 |
| L-73 (hub), and the new L-74 and L-75 | Sections 19 to 24 |
| F. Fixes, phase gates, `/retro`, security review | After the tests; not a test item |

**A line that says "the rest of" in section 32 means:** the helper session opens the old list and goes through the small measurements that a person cannot see by eye.

## Find an item by ticket

Halves of a ticket (P4-06a, P4-06b) are often under the main number (P4-06). Tickets that are not here are project setup, papers, or not built.

- **P0-04:** T-353
- **P0-05:** T-002, T-011, T-015, T-018
- **P0-08:** T-406
- **P1-01:** T-001, T-407
- **P1-02:** T-019, T-020, T-021, T-091, T-093, T-338
- **P1-03:** T-408
- **P1-04:** T-021, T-079, T-091, T-092, T-250, T-339, T-340, T-365
- **P1-05:** T-079, T-080, T-092, T-356, T-365
- **P1-06:** T-081, T-361
- **P1-07:** T-040, T-041, T-084, T-085, T-407
- **P1-08:** T-160, T-167, T-408
- **P1-09:** T-083
- **P1-10:** T-033, T-106
- **P1-11:** T-086
- **P1-12:** T-229, T-230, T-231, T-232, T-233, T-234, T-235, T-236, T-335, T-341, T-356, T-364, T-408
- **P1-13:** T-068, T-237, T-238, T-437
- **P1-14:** T-247, T-248, T-249, T-251, T-298
- **P1-15:** T-362, T-406, T-421, T-434
- **P1-16:** T-082
- **P1-17:** T-331
- **P2-01:** T-036, T-037, T-038, T-040, T-340, T-365
- **P2-02:** T-027, T-028, T-029, T-030, T-039, T-409
- **P2-03:** T-033, T-034, T-039, T-355
- **P2-04:** T-042, T-043, T-409, T-416
- **P2-05:** T-048, T-049, T-416
- **P2-06:** T-050, T-052, T-414
- **P2-07:** T-041, T-050, T-051, T-052, T-053
- **P2-08:** T-068, T-069, T-070, T-071, T-355
- **P2-09:** T-075, T-076
- **P2-10:** T-077
- **P2-11:** T-034, T-409
- **P2-12:** T-038, T-086, T-249
- **P2-13:** T-036
- **P2-14:** T-053, T-203
- **P3-01:** T-335, T-336, T-427
- **P3-02:** T-159, T-163, T-427
- **P3-03:** T-161, T-162, T-164
- **P3-04:** T-336, T-337
- **P3-05:** T-167, T-168, T-356
- **P3-06:** T-165
- **P3-07:** T-169, T-170
- **P3-08:** T-173, T-174, T-339
- **P3-09:** T-175, T-410
- **P3-09b:** T-176
- **P3-10:** T-171
- **P3-11:** T-002, T-003, T-004, T-172, T-329, T-330, T-416
- **P3-12a:** T-163
- **P3-12b:** T-425
- **P3-13:** T-420, T-421, T-422, T-423
- **P3-14:** T-015, T-016
- **P3-15:** T-016, T-166
- **P4-01:** T-116, T-366, T-409, T-412
- **P4-02:** T-119, T-409, T-412
- **P4-03:** T-409
- **P4-03a:** T-120, T-419
- **P4-03b:** T-121
- **P4-04:** T-122, T-409, T-412
- **P4-05:** T-186, T-197
- **P4-06:** T-123, T-124, T-125, T-126, T-366, T-409, T-415, T-416, T-437
- **P4-07:** T-127, T-409
- **P4-08:** T-126, T-129, T-409, T-410, T-415
- **P4-09a:** T-094
- **P4-09b:** T-096
- **P4-10:** T-097, T-098, T-338, T-411
- **P4-11:** T-108, T-109, T-115, T-331, T-332, T-360, T-366
- **P4-12:** T-366, T-409
- **P4-12a:** T-199, T-201, T-202, T-338
- **P4-12b:** T-073, T-074, T-076, T-413
- **P4-13:** T-130, T-132, T-368, T-414
- **P4-13b:** T-131
- **P4-14:** T-107, T-137, T-149, T-354, T-357
- **P4-15a:** T-426
- **P4-15b:** T-425, T-426
- **P4-16:** T-099, T-409, T-412
- **P5-01:** T-004, T-005, T-006, T-007, T-323, T-324, T-325, T-326, T-352, T-433
- **P5-02:** T-342, T-343, T-344, T-345, T-348, T-350, T-352
- **P5-03:** T-346, T-347, T-349, T-350, T-351, T-352
- **P5-04:** T-324, T-404, T-405
- **P5-05:** T-241, T-242, T-437
- **P5-06a:** T-329, T-353, T-354
- **P5-06b:** T-333
- **P5-07:** T-327, T-328, T-426
- **P5-08:** T-435
- **P6-01:** T-438
- **P6-02:** T-008
- **P6-02b:** T-363, T-364, T-365, T-367, T-369, T-370
- **P6-03b:** T-436
- **P6-04b:** T-325, T-430
- **P6-05b:** T-431
- **P6-06:** T-438
- **P6-07b:** T-428, T-429
- **P6-08:** T-009, T-010
- **P6-09:** T-424
- **P7-01:** T-403
- **P7-02a:** T-418
- **P7-02b:** T-371, T-395, T-402
- **P7-03b:** T-374
- **P7-03c:** T-375
- **P7-04:** T-437
- **P7-04b:** T-376, T-377, T-378, T-379
- **P7-05a:** T-418
- **P7-05b:** T-384, T-385
- **P7-06b:** T-382, T-389
- **P7-07b:** T-401
- **P7-08b:** T-390
- **P7-09a:** T-418
- **P7-09b:** T-390, T-396, T-397
- **P7-10b:** T-403
- **L-03:** T-015, T-017
- **L-10:** T-197
- **L-11:** T-357
- **L-12:** T-160, T-359
- **L-13:** T-022, T-023, T-024, T-025
- **L-14:** T-090
- **L-15:** T-012, T-087, T-359
- **L-16:** T-055, T-056
- **L-17:** T-057
- **L-18:** T-229, T-230, T-239, T-240, T-243
- **L-19:** T-044, T-045, T-127, T-128, T-409
- **L-20:** T-046, T-128
- **L-21:** T-046, T-047, T-128
- **L-22:** T-177, T-178, T-179, T-180, T-181, T-182, T-183, T-359, T-420, T-429, T-430, T-431, T-432
- **L-23:** T-026, T-027
- **L-24:** T-136
- **L-25:** T-015, T-017, T-184, T-185, T-186, T-187, T-333
- **L-26:** T-078, T-244
- **L-27:** T-012, T-193, T-194, T-195, T-196, T-359, T-420, T-432
- **L-28:** T-188
- **L-29:** T-198, T-199, T-200, T-204, T-360
- **L-30:** T-138, T-139
- **L-31:** T-134
- **L-33:** T-205, T-206, T-359, T-420, T-429, T-432
- **L-34:** T-209, T-210, T-211
- **L-35:** T-189, T-190, T-191, T-192, T-431
- **L-36:** T-117, T-118
- **L-37:** T-135
- **L-38:** T-143, T-144
- **L-39:** T-018, T-112, T-113
- **L-40:** T-114
- **L-41:** T-221, T-222
- **L-42:** T-245, T-246
- **L-43:** T-109, T-110, T-379
- **L-44:** T-035, T-111, T-331, T-377
- **L-45:** T-148
- **L-46:** T-140, T-141, T-142, T-152
- **L-47:** T-043, T-124, T-125, T-129, T-378, T-409
- **L-48:** T-176, T-382
- **L-49:** T-095, T-121
- **L-50:** T-105
- **L-51:** T-104
- **L-52:** T-145
- **L-53:** T-225, T-226
- **L-54:** T-054, T-132, T-133
- **L-55:** T-054
- **L-56:** T-212, T-213, T-214, T-215, T-216
- **L-57:** T-227, T-228, T-437
- **L-58:** T-100, T-101, T-152, T-368, T-401
- **L-59:** T-102, T-103, T-368, T-401
- **L-60:** T-057, T-058, T-059, T-062, T-067
- **L-61:** T-223, T-224
- **L-62:** T-063, T-064, T-072
- **L-63:** T-217, T-218, T-334, T-399
- **L-64:** T-018, T-153, T-154, T-155, T-156, T-157, T-158, T-370, T-431
- **L-65:** T-146, T-147
- **L-66:** T-060, T-061, T-062, T-067
- **L-67:** T-219, T-220, T-222
- **L-68:** T-150, T-151, T-152
- **L-69:** T-065, T-066
- **L-70:** T-001, T-252, T-253, T-254, T-400
- **L-71:** T-207, T-208
- **L-72:** T-031, T-032, T-088, T-089, T-353
- **L-73:** T-255, T-256, T-257, T-258, T-259, T-260, T-261, T-262, T-263, T-264, T-265, T-266, T-267, T-268, T-269, T-270, T-271, T-274, T-275, T-276, T-277, T-278, T-279, T-311, T-312, T-313, T-314, T-315, T-316, T-317, T-318, T-319, T-320, T-321, T-322, T-358, T-404, T-420, T-429, T-432
- **L-74:** T-255, T-256, T-272, T-273, T-274, T-280, T-281, T-282, T-283, T-284, T-285, T-286, T-287, T-288, T-289, T-290, T-291, T-292, T-293, T-294, T-295, T-296, T-297, T-298, T-299, T-300, T-316, T-320, T-322, T-358
- **L-75:** T-256, T-301, T-302, T-303, T-304, T-305, T-306, T-307, T-308, T-309, T-310, T-322

## Where the papers and the app do not agree

Found while writing this list. The app is right for what exists; the papers need a small update.

1. **The meme hub has more than the papers say.** `docs/PRD.md`, the L-73 spec and the store answers in `docs/pm/policy/play-forms.md` still say no comments, photos only and no Memes tab. `CLAUDE.md` names only a photo meme as allowed to leave the phone. With L-74 and L-75 there are comments and videos. The store answers and the privacy policy must change **before** a country opens (T-322).
2. **L-74 and L-75** had no row in `docs/TICKETS.md` and no spec file yet when this list was made. The words on the buttons may differ a little from this list.
3. **Blend (P4-03a)** is built. `CLAUDE.md` and one place in `STATUS.md` still say it waits for a decision.
4. **Migrations.** `STATUS.md` part B, and the P4 and Phase 3 notes, ask you to apply them. A later line says all were applied by 30 Dec. Only the new hub one is open.
5. **How much content.** The PRD says 50 sounds in the app, 500 online, 40 video and 60 photo templates. Today there are 10 starter sounds in the app and online, and 37 templates of our own (29 photo, 8 video) in the app.
6. **The PRD says React does not record with the camera.** Since L-64 Memix has a camera, but React itself still takes a clip from the gallery.
7. **In the PRD, the Photo editor table** lists Auto captions, Words, Translate, Read aloud, Camera and Short clips. They are in the video editor.
8. **Names changed.** The tool "Filters" is now "Color", and "Make another" is now "Another like this". Many tools moved into groups (L-72), so the steps in the older `engineer-hand-checks.md` files name old places in the tool bar.
9. **`docs/qa/bugs.md` is empty** and no phase has a QA report. This does not mean there are no bugs: nobody has tested yet.

## How many

| Section | All | Must | Should | Nice |
| --- | --- | --- | --- | --- |
| 1. First start, update and app basics | 14 | 5 | 7 | 2 |
| 2. Home, Create and sharing into Memix | 11 | 4 | 7 | 0 |
| 3. Photo meme: start, text and layers | 16 | 5 | 11 | 0 |
| 4. Photo meme: picture tools | 26 | 3 | 19 | 4 |
| 5. Photo meme: save, GIF, WhatsApp and video | 11 | 3 | 8 | 0 |
| 6. Video meme: preview, timeline and clips | 15 | 4 | 11 | 0 |
| 7. Video meme: speed, frame and camera shake | 12 | 2 | 9 | 1 |
| 8. Video meme: text, chat and countdown | 10 | 2 | 7 | 1 |
| 9. Video meme: layers, masks, effects and looks | 18 | 3 | 14 | 1 |
| 10. Video meme: fast jokes and automatic tools | 19 | 3 | 14 | 2 |
| 11. Camera inside Memix | 6 | 1 | 4 | 1 |
| 12. Meme sounds and My sounds | 18 | 4 | 14 | 0 |
| 13. Community sounds | 7 | 1 | 6 | 0 |
| 14. Templates, web pictures and community templates | 14 | 3 | 10 | 1 |
| 15. Stickers and GIF search | 14 | 4 | 8 | 2 |
| 16. Captions, translation, words and voice | 17 | 4 | 10 | 3 |
| 17. Video export and sharing | 18 | 5 | 13 | 0 |
| 18. Drafts and draft files | 8 | 2 | 6 | 0 |
| 19. Meme hub: prepare first | 4 | 2 | 2 | 0 |
| 20. Meme hub: post, look and react | 21 | 7 | 14 | 0 |
| 21. Meme hub: comments and answers (new, L-74) | 17 | 7 | 10 | 0 |
| 22. Meme hub: Memes tab (new, L-74) | 4 | 2 | 2 | 0 |
| 23. Meme hub: video memes (new, L-75) | 10 | 4 | 6 | 0 |
| 24. Meme hub: safety, My memes and deleting | 12 | 6 | 5 | 1 |
| 25. About, privacy and credits | 6 | 1 | 5 | 0 |
| 26. Languages | 6 | 3 | 3 | 0 |
| 27. Offline and bad days | 7 | 1 | 6 | 0 |
| 28. Ads and watermark removal | 11 | 4 | 7 | 0 |
| 29. Large text, screen reader and access | 9 | 2 | 6 | 1 |
| 30. Speed, heat and memory | 9 | 4 | 5 | 0 |
| 31. iPhone | 33 | 7 | 26 | 0 |
| 32. Checks for the helper session (phone on the Mac by USB) | 16 | 0 | 15 | 1 |
| 33. Live server and content | 10 | 4 | 6 | 0 |
| 34. Your steps before the store | 9 | 7 | 2 | 0 |
| **All** | **438** | **119** | **298** | **21** |
