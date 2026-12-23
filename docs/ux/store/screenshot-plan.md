# Play screenshot plan and capture runbook (P6-03a, for the owner in P6-03b)

Owner: ux-designer. Drafted 15 Dec 2026. Feature graphic and icon: `design/store/README.md`. Listing text: `docs/ux/localization/store-listing-en.md` (its "what may be claimed" rules apply to every caption below).

## Decisions for owner review

1. **No device frame.** Raw screen, rounded corners, under a caption band (below). Frames add noise, date quickly and cost a frame per device. **Evidence:** none; this is a design call (Assumption).
2. **Capture once in the English app, caption in five languages.** Eight raw captures, then eight captions x five languages = 40 framed images, built by me from your raws. The alternative (switch the phone to each language and capture 8 shots each, 40 captures) shows translated chrome and converts better in id, es, pt and hi, but costs you four more sessions. Recommendation: A now (English UI everywhere), do B for hi and id after launch if installs there lag.
3. **Phones only; no tablet screenshots** (see Tablets).
4. **Two shots are gated on live catalog content** (2 and 7). If sounds or templates are not live that day, drop them and ship 6 (see Gates).

## Play requirements

**None of these could be checked against the live Play Console help (support.google.com is outside this session's network).** From my memory of the policy; re-read before upload.

| Item | Rule as I know it | Status |
| --- | --- | --- |
| Count | Phone screenshots: 2 minimum, 8 maximum | Unverified |
| Format | PNG (24-bit, no alpha) or JPEG | Unverified |
| Size per side | At least 320 px, at most 3,840 px; the longer side no more than 2x the shorter | Unverified |
| Per file | Up to 8 MB | Unverified |
| Orientation | 9:16 portrait or 16:9 landscape; portrait for Memix | Unverified |
| Promotion | Large-screen and some featuring surfaces ask for at least 4 screenshots at 1080 px or more; 1080 x 1920 meets it | Unverified |
| Content | Must show real app use, no misleading claims, no ranking claims, no price or "free" banners, no device-brand logos or store badges | Unverified |

**Our size: 1080 x 1920 (9:16).** Phones taller than 2:1 (a 1080 x 2400 screen is 2.22:1) would break the "longer side at most 2x the shorter" rule, so capture at 1080 x 1920 with the `wm size` step below.

## The eight shots

Sound first: shot 1 is the sound on the timeline, because the first two or three are all most people see.

| # | Screen and state | Reach it | Sample content (original only) | Caption (en) |
| --- | --- | --- | --- | --- |
| 1 | Video editor. A caption on the preview; a blue meme-sound clip on the sound lane, its start at the white playhead; no panel open | `preview-check` scene, then add a sound at the playhead (Sounds, tap a sound, Add) | Fixture clip A (below); caption in the clip, "WHEN THE WIFI COMES BACK" | Drop the sound where it lands |
| 2 | Sounds library, Trending tab, three or four rows visible, one playing | In the editor from shot 1: Add a meme sound pill. **Gate: licensed catalog loaded** | The live catalog; no fixture | Meme sounds, ready to add |
| 3 | Video editor, an effect on its lane (zoom punch or shake), the Effects panel open | `preview-check`, Effects tool, add Zoom punch at the playhead | Clip A, caption "ME: ONE MORE EPISODE" | Zoom punch, shake, glitch |
| 4 | Video editor, caption selected (white outline) with the text style row, one sticker on the preview | `preview-check`, Text tool, then Stickers | Clip B; stickers are the app's own catalog stickers or your own cut-out (shot 6) | Meme text and stickers |
| 5 | Photo editor, classic top and bottom caption on a photo | `photo-format-classic` scene | Fixture photo (below), captions "ME" and "ALSO ME" | Classic photo memes |
| 6 | Video editor, background removed from a person, over a color | `cutout-done` scene | Fixture clip C (a person who gave written consent) | Remove the background from people |
| 7 | Templates tab, Video side, poster grid with real posters. **Gate: licensed templates live** | `--es memix.openTemplates list` | The live catalog | Start from a template |
| 8 | Result screen after a real export: preview with the "Memix" watermark visible, Share to row (TikTok, Instagram, WhatsApp, Shorts, Gallery, More) | Export from shot 1's project (free export, no ad watched) | Shot 1's project | Export and share |

Why the watermark stays in shot 8: it is a free export, and showing it is the honest picture. A listing that hid it and then shipped it would be the misleading kind. (Judgment; Play's wording unverified.)

**Not shown on purpose:** blend modes (not built), iOS, any count of sounds or templates, any ranking claim, any real brand logo, any recognizable meme template, any person without consent.

### Captions in five languages

Terms follow `docs/ux/localization/GLOSSARY.md` and the store drafts. **Machine drafts: the P5-06b native reviewers confirm them with the store text.** Budget: two lines of at most 22 characters each on the band; Hindi in Teko.

| # | en | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- |
| 1 | Drop the sound where it lands | Taruh suara tepat di momennya | Pon el sonido justo donde pega | Coloque o som onde o meme pega | साउंड वहीं लगाएं जहां जमे |
| 2 | Meme sounds, ready to add | Suara meme siap pakai | Sonidos de memes al instante | Sons de memes na hora | मीम साउंड, तुरंत जोड़ें |
| 3 | Zoom punch, shake, glitch | Zoom punch, getar, glitch | Zoom de impacto, vibración, glitch | Zoom de impacto, tremor, glitch | ज़ूम पंच, कंपन, ग्लिच |
| 4 | Meme text and stickers | Teks meme dan stiker | Texto de meme y stickers | Texto de meme e figurinhas | मीम टेक्स्ट और स्टिकर |
| 5 | Classic photo memes | Meme foto klasik | Memes de foto clásicos | Memes de foto clássicos | क्लासिक फ़ोटो मीम |
| 6 | Remove the background from people | Hapus latar belakang orang | Quita el fondo de personas | Remova o fundo de pessoas | लोगों का बैकग्राउंड हटाएं |
| 7 | Start from a template | Mulai dari template | Empieza con una plantilla | Comece com um modelo | टेम्पलेट से शुरू करें |
| 8 | Export and share | Ekspor dan bagikan | Exporta y comparte | Exporte e compartilhe | एक्सपोर्ट और शेयर |

Notes for translators: no exclamation marks, sentence case, no emoji. Shot 1 is a figure of speech ("where it lands"); the reviewer may replace it with their own natural phrase about timing a sound. Shot 3 lists effect names as the app shows them. Shot 6 says "people" because video background removal is people only.

### The caption band (what I build from your raws)

Canvas 1080 x 1920, color `canvas` `#111111`. Top band 1080 x 300: caption in `text` `#F2F2F2`, Anton (Teko for Hindi), up to two lines, centered, with 64 px side margins. Below it the raw screenshot scaled to 82% (886 x 1575), centered, corners 24 px, 45 px bottom margin. No outline, shadow or gradient, one blue only if a caption word needs emphasis (I will not use it). I make these when the raws arrive.

## Tablets

**Phones only.** The PRD lists "tablet-optimized layouts" under "Not in v1". Play lists 7-inch and 10-inch tablet screenshots as optional (from memory, unverified), so leave both empty. Risk to flag (Guidance, unverified here): Android 16 ignores orientation locks on large screens, and Play's large-screen quality rules may rank a phone-only app lower on tablets and Chromebooks. If the owner wants tablet screenshots later, they need a tablet layout first; that is a scope proposal for the PM, not part of this ticket.

## Capture runbook

Needs: the Android Studio emulator or a phone with USB debugging, the debug build, `adb` on your path, the original media files below. Package `app.memix`, activity `app.memix/.android.MainActivity`.

### 0. Fixtures (original only)

Make or shoot these yourself. No copyrighted memes, logos, brand names, music or recognizable strangers.

- **Clip A:** 8 to 15 s, 1080 x 1920, 30 fps, with sound. A simple reaction (a pet, a kettle boiling, you looking at a laptop). Save as `clip-1080p.mp4`.
- **Clip B:** 5 to 10 s, same format. Save as `clip-a.mp4`; a second one as `clip-b.mp4`.
- **Clip C (shot 6):** 5 s of one person from the waist up, clear of busy background, who has agreed in writing to be in the store listing. Needs the clip file the `cutout-done` scene reads. Open the scene once; if it shows nothing, read `docs/qa/phase-4/engineer-hand-checks.md` for P4-13 and the file name it names, then push your clip under that name.
- **Photo:** one 3:4 photo of your own (pet, object, plant), saved as `photo.png`, and a second as `photo-4x3.png`. The photo scenes make their own generated pictures on first use (`writeDebugPhotos`): for shot 5, open `photo-format-classic` once to see what it uses; if it is a generated test picture, instead import your photo through Create, Photo meme, and pick Classic.
- **Honest limit:** the scenes were built for QA, not for the store. Some carry captions such as "CHECK" and test patterns that must be deleted or replaced in the app before the screenshot. I have not run them on a device; **unverified**: which scenes use your replaced files and which use generated pictures. If a scene shows a test pattern, build that shot by hand through the normal flow (Create, pick your media). That is slower but always works.

### 1. Install and push

```bash
./gradlew :androidApp:installDebug
adb shell run-as app.memix mkdir -p files/debug-media
for f in clip-1080p.mp4 clip-a.mp4 clip-b.mp4 photo.png photo-4x3.png; do
  adb push "$f" /data/local/tmp/ && adb shell run-as app.memix cp /data/local/tmp/$f files/debug-media/$f
done
adb shell run-as app.memix ls -l files/debug-media
```

If `cp` is refused: `adb shell "cat /data/local/tmp/$f | run-as app.memix sh -c 'cat > files/debug-media/$f'"` (from `docs/qa/phase-1/engineer-hand-checks.md`).

### 2. Set the screen and the status bar

```bash
adb shell wm size 1080x1920
adb shell wm density 420
# a clean status bar (demo mode); skip if the device refuses
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
```

At the end: `adb shell wm size reset; adb shell wm density reset; adb shell am broadcast -a com.android.systemui.demo -e command exit`. Dark system theme on (the app is dark only). Use the English language setting. Turn off gesture hints.

### 3. Shot by shot

Open a scene (replace `<scene>`):

```bash
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openEditor <scene>
adb shell am start -S -n app.memix/.android.MainActivity --es memix.openTemplates list
```

Capture:

```bash
adb exec-out screencap -p > raw-01.png
```

1. **Shot 1.** `--es memix.openEditor preview-check`. Delete any "CHECK" or test captions. Add a caption "WHEN THE WIFI COMES BACK" (Text tool, a meme font). Move the playhead to a funny moment. Open Add a meme sound, tap a sound, Add: its blue clip starts at the playhead. Close panels, select nothing, capture.
2. **Shot 2.** Same project, open Sounds, Trending tab, start one preview, capture while it plays. **Skip if the catalog is empty or only has fixtures.**
3. **Shot 3.** `preview-check` again. Effects tool, Zoom punch, add at the playhead; pick a frame where the zoom shows. Capture with the effect lane visible.
4. **Shot 4.** `preview-check`. Text tool, add a caption, select it (white outline, the style row open), add one sticker. Capture.
5. **Shot 5.** `photo-format-classic` (or Create, Photo meme, Classic). Captions "ME" and "ALSO ME". Nothing selected. Capture.
6. **Shot 6.** `cutout-done`. Wait for the cut to finish (no progress card), pick a plain color behind. Capture.
7. **Shot 7.** `--es memix.openTemplates list`, Video side, poster grid. **Skip if posters are plain rectangles (fixtures).** Capture.
8. **Shot 8.** Export shot 1's project, wait for the result screen, capture with the Share row visible. Do not tap "Remove" on the watermark.

### 4. Check each raw, then hand over

- 1080 x 1920, no keyboard, no toast, no test text, no "Test Ad" label, no notification, status bar clean, no one else's face.
- Flatten alpha: `convert raw-01.png -background '#111111' -alpha remove -alpha off raw-01-flat.png`. If you have no ImageMagick, send the raws as they are; I flatten them.
- Put the raws in `docs/ux/store/raw/` (`raw-01.png` to `raw-08.png`, skipped numbers noted in a text file) and ask me for the framed set.

### Gates

| If | Then |
| --- | --- |
| No licensed sounds loaded (P3-12b) | Drop shot 2 and caption 1 stays only if sounds can still be added (own audio import). Ship 7 shots. The "Sounds first" section and the license line of the listing text need the same cut: tell the PM |
| No licensed templates (P4-15b) | Drop shot 7; remove "templates" from the short description and the first paragraph of the full text |
| Both missing | Ship 6; the listing text needs the same cuts |

## What QA / PM checks

Each shot's UI matches the build you ship (no unbuilt features), no caption claims more than the listing text, no copyrighted content, no real person without consent, the five caption sets reviewed by the native reviewers.
