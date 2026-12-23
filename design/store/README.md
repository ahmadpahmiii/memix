# Store art (P6-03a)

Sources are SVG; `render.js` exports them. The exports were **not rendered in this session** (no shell was available to the designer agent), so run the one command below once on any machine with Playwright, look at the result, and commit the exports with the sources.

```bash
node design/store/render.js
```

Writes `feature-graphic-1024x500.png`, `feature-graphic-1024x500.jpg` and `app-icon-512.png` next to the sources. Check: `file design/store/*.png design/store/*.jpg` should say 1024 x 500 and 512 x 512. Upload the **JPG** for the feature graphic if `file` shows the PNG as "RGBA" (Chromium can write an alpha channel even when every pixel is opaque; Play wants no alpha). Fonts load by relative path from `core/designsystem/src/commonMain/composeResources/font/anton_regular.ttf`, so run from a checkout, not a copy.

## Feature graphic

`feature-graphic.svg`, 1024 x 500.

- **One image for all five languages.** The only text is the wordmark "MEMIX" in Anton, which the design system writes the same in every language. No tagline: a tagline would need five versions, five reviews (P5-06b) and Devanagari in Teko, for a graphic Play often crops or covers.
- **What it shows:** the editor's own language, the timeline. Six lanes in the editor's track colors (video gray, text orange, effect purple, audio green, meme sound blue, sticker yellow) run off both edges, a white playhead, the wordmark in the middle, and one blue meme-sound pill with a waveform under it. It says "sound on a timeline" without a screenshot, and without a meme (no copyrighted content, no faces, nothing that reads as aimed at children).
- **v2 check:** canvas `#111111`, lanes `#1B1B1B`, text `#F2F2F2`, one blue `#2BB3F3`, white playhead. No gradient, outline or shadow. No v1 yellow or pink. The sticker lane's `#D8AE31` is the design system's sticker track color, used only as a timeline lane, as in the editor.
- **Works without its text:** delete the wordmark and the pill and what is left is still a recognizable timeline with a playhead. Nothing else carries meaning.
- **Safe centre:** keep everything that matters inside **x 150 to 874, y 90 to 410** (the middle 70% by 64%). The wordmark (about x 330 to 695, y 150 to 270) and the pill (x 372 to 652, y 296 to 332) sit inside it. The lanes are decoration and may be cropped. The playhead (x 799) is inside the safe centre but is decoration too. **Unverified here:** Play's exact overlay and crop rules (a play button over the center when a promo video is set; cropping on some surfaces). The margins above come from design guidance I remember, not from the live Play help page, which this session cannot reach. Re-check before upload.
- **Play rules, from memory (unverified):** 1024 x 500, PNG (24-bit, no alpha) or JPEG, up to 15 MB. No "best", "free", prices or store badges in the art.

## App icon

**Updated for P6-08 (17 Dec 2026):** `app-icon-512.svg` is now the real Memix icon, concept A "sound pill and playhead" (see `design/icon/README.md`), the master scaled 1.2 about the centre on `#111111`. The paragraphs below describe the old placeholder "M" and the 512 export; the export steps still hold. Re-run `node design/store/render.js` and look at `app-icon-512.png`.

(History: until P6-08 the file was redrawn 1:1 from the placeholder adaptive icon, a white-gray "M".)

- **There was no 512 px PNG anywhere in the repo.** The launcher icon is vector only (adaptive-icon XML plus one vector drawable; no `mipmap-*` PNGs, no `playstore` icon). `render.js` makes `app-icon-512.png`, 512 x 512, full square with no rounded corners and no shadow (Play masks it itself). Size is far below the 1 MB limit.
- **It meets the requirement technically** (512 x 512, 32-bit PNG allowed, under 1,024 KB; from memory, unverified against the live page).
- **Design flag for the owner:** the source file says "Placeholder until a Memix logo exists". The store icon is the most seen asset in the listing, and today it is a gray "M" on near-black with no blue and no sign it is a meme tool. It is acceptable to pass review. It is weak as a store icon next to colorful competitors. This is a decision for the owner, not something I changed: a real icon (the blue `#2BB3F3` as a solid mass, per the design system's "one solid core") would be a small separate ticket, and it must change the adaptive icon in the app and this file together so the store and the phone match.
