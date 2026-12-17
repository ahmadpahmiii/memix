# Memix app icon (P6-08)

Owner decision A (17 Dec 2026): a real icon replaces the placeholder "M". Chosen: **concept A, "Sound pill and playhead"**.

**Not rendered in this session** (the designer agent had no shell). Run once on any machine with Playwright, look at the PNGs, and commit them with the sources:

```bash
node design/icon/render.js     # concepts, mask previews, safe zone, monochrome, iOS 1024 PNG -> design/icon/renders/ and design/icon/ios/
node design/store/render.js    # Play 512 PNG (and the feature graphic)
file design/icon/ios/memix-icon-ios-1024.png   # must say 1024 x 1024, 8-bit/color RGB (no RGBA)
```

The render script strips the alpha channel with `sharp`, `magick` or Python PIL, whichever exists. If none does it prints the one command to run by hand.

## The three concepts

| | Idea | At 48 dp | Family fit | Verdict |
| --- | --- | --- | --- | --- |
| **A. Sound pill and playhead** (`concept-a-sound-pill.svg`) | The editor's meme-sound pill in the one blue, a waveform cut out of it, a white playhead through a slot. No text. | Strong: one big blue silhouette on near-black, 8:1 | Same three things the feature graphic shows (blue pill with waveform, white playhead, `#111111` canvas) | **Chosen** |
| B. Blue M (`concept-b-blue-m.svg`) | The placeholder's Anton "M" scaled up and made blue. | Readable | Weak: says nothing about sound or memes; an M on a dark square looks like many other apps | Rejected |
| C. Lanes (`concept-c-lanes.svg`) | The feature graphic's timeline in miniature: three lanes, the blue one in the middle, a playhead. | Weak: the gray lanes (`#3D3D3D` on `#111111`, about 1.7:1) fade to mush, so only the blue bar is left and it looks like a progress bar | Closest to the graphic | Rejected |

**Why A.**
1. **Sound first** is what Memix does better than its competitors, and the pill is the app's own sound object, so the icon shows the product, not a letter.
2. **Reads small:** one solid blue mass, the design system's "one solid core" rule. The details (bars, slot) are texture that can blur at 48 dp without losing the shape.
3. **Survives the mask and the monochrome layer** with no change (below), because it is a silhouette with real holes, not a color-dependent picture.
4. **Stands out in the grid:** most editor icons are red, pink or purple gradients; a flat sky-blue pill on black is distinct and needs no gradient.

**Letterform:** none. Concept B is the only one with a letter and it lost: a bare "M" is generic and says nothing about sound. A symbol also has no language, so one icon serves all five. The name "Memix" sits under the icon on every launcher and in the store.

**Honest weakness:** the pill and waveform can read as "audio or voice recorder" before "meme maker". The app name under the icon and the store listing carry "meme"; the playhead says "editing". I did not add a face, speech bubble or emoji: the first is a copyright and likeness risk, the second makes the shape busy at 48 dp, and the chrome never uses emoji. Tested only by reasoning, not by users.

## Geometry (units = dp on the 108 dp adaptive canvas)

| Part | Value |
| --- | --- |
| Background | solid `#111111` = `@color/memix_canvas` (already in the app; no new color resource) |
| Pill | y 39 to 69 (30 tall), x 21 to 87 (66 wide), full round ends; cut by a slot x 62 to 70 |
| Waveform | 7 rounded bars, 4 wide, 7 pitch, half-heights 4, 8, 5, 10, 6 (left) and 8, 4 (right); real holes |
| Playhead | white, x 64 to 68, y 29 to 81, with a round head (r 4.5) at y 29.5; 2 units of dark either side |
| Colors | blue `#2BB3F3`, white `#FFFFFF`, canvas `#111111`. No gradient, outline or shadow. No v1 yellow or pink. |

Contrast (WCAG formula): blue on canvas **8.0:1**, white on canvas **18.9:1**. White on blue is only 2.4:1, which is why the playhead sits in a dark slot and never touches the blue.

## Safe-zone check

Android always shows the central 72 dp and promises the central **66 dp circle** (center 54,54, radius 33) is never cropped. Measured from (54,54):

| Point | Distance | Inside 33? |
| --- | --- | --- |
| Pill left end (21,54) and right end (87,54) | 33.0 | yes, exactly on the circle |
| Pill end curves (center 36,54 or 72,54, radius 15) | at most 33.0 | yes |
| Playhead head top (66,25) | 31.4 | yes |
| Playhead bottom corners (64,81) and (68,81) | 28.8 and 29.5 | yes |

Everything is inside the circle, so the **circle, squircle and rounded-square masks cannot cut anything**; the pill's tips touch the circle on purpose (largest possible mark). `renders/safe-zone.png` draws the 72 window (red dashed square) and the 66 circle (white dashed) over the master so you can see it. Android also scales and parallax-shifts the layers by up to 18 dp on a launcher, which the 18 dp border outside the 72 window absorbs.

48 dp reality check: a launcher icon is 48 dp wide for the 72 dp window, so 1 unit is 0.67 dp. The pill is about 44 dp wide, a bar about 2.7 dp, the playhead 2.7 dp, the slot gap 1.3 dp. At mdpi (1 dp = 1 px) the bars are 3 px; that is the floor, not a problem.

## Light and dark launchers

The mark is blue and white on a `#111111` tile, so it has its own background and works on any wallpaper. On a pure black dark theme the tile edge nearly disappears; the pill still carries the shape. On light wallpaper the dark tile gives a strong, high-contrast icon. Previews: `renders/masks-concept-a-sound-pill.png`.

## Monochrome (themed icon, Android 13+)

`android/ic_launcher_monochrome.xml`: the same shapes in one color on transparent. The slot and the waveform are real holes, so the tinted version still reads as "a pill, a waveform, a playhead". The playhead is separated from the pill by 2 units of transparency on each side (0.9 dp at 48 dp: thin but visible; if QA on a themed icon finds it too thin, widen the slot to 3 per side in all copies). Preview: `renders/monochrome.png`.

## iOS

`ios/memix-icon-ios.svg` renders to `ios/memix-icon-ios-1024.png`: 1024 x 1024, opaque, full square, no rounded corners (iOS masks it). iOS has no adaptive safe zone, so the artwork is the master scaled 1.2 about the center: the pill is 73% of the width. For P7; nothing to do before.

## Play store icon

`design/store/app-icon-512.svg` now uses the same artwork scaled 1.2 (full square, no rounded corners; Play masks it). Same icon as the phone with slightly less padding.

## Files

| File | Purpose |
| --- | --- |
| `memix-icon.svg` | Master, 108 unit canvas, 1:1 with the Android drafts |
| `memix-icon-monochrome.svg` | Themed-icon layer source |
| `concept-a-sound-pill.svg`, `concept-b-blue-m.svg`, `concept-c-lanes.svg` | The three concepts |
| `android/ic_launcher_foreground.xml`, `android/ic_launcher_monochrome.xml`, `android/ic_launcher.xml` | Drafts for the engineer (below) |
| `ios/memix-icon-ios.svg` (+ `memix-icon-ios-1024.png` after rendering) | iOS 1024 source and export |
| `render.js` | Renders everything into `renders/` |

## For the engineer (P6-08)

1. Copy `android/ic_launcher_foreground.xml` over `androidApp/src/main/res/drawable/ic_launcher_foreground.xml`.
2. Copy `android/ic_launcher_monochrome.xml` to `androidApp/src/main/res/drawable/ic_launcher_monochrome.xml`.
3. Copy `android/ic_launcher.xml` over `androidApp/src/main/res/mipmap-anydpi/ic_launcher.xml` (only the `<monochrome>` line changes). The background stays `@color/memix_canvas`. If there is an `ic_launcher_round.xml`, give it the same three layers.
4. Check the manifest `android:icon` and `android:roundIcon` still point at `@mipmap/ic_launcher`.
5. Install and look at it: launcher at 48 dp, the app switcher, Settings > Apps, the share sheet; with themed icons on (Android 13+, Settings > Wallpaper and style) check the monochrome layer.
6. The VectorDrawable uses only `path` with `fillType="evenOdd"` and absolute/relative `M H V a A z`; no gradient, clip-path or group. If the studio preview shows a missing hole, check `evenOdd` first (API 24+, minSdk is 29).
7. Do not change `core/designsystem` tokens: the icon uses `primary`, white and canvas literals on purpose, as the old file did.
