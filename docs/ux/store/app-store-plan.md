# App Store screenshot and icon plan (P7-10a, iPhone only)

Owner: ux-designer. Drafted 22 Dec 2026. Builds on `docs/ux/store/screenshot-plan.md` (the Play plan, P6-03a), `design/store/`, `design/icon/` and `docs/ux/specs/P7-ios-adaptations.md`. Listing text and its "what may be claimed" rules: `docs/ux/localization/store-listing-en.md`. iPhone only, portrait only (P7 note 1.2); no iPad shots because the app is not universal.

## Decisions for owner review

1. **One capture on one simulator, two sizes rendered from it.** Capture on an iPhone 17 Pro Max (1320 x 2868). The band script renders that size and also 1206 x 2622 from the same raws (same aspect, 2.17:1). Evidence: none, design call (Assumption).
2. **English UI in the raws, captions in five languages** (as Play decision 2). Eight captures, 8 x 5 x 2 = 80 framed images, all built by script.
3. **App preview video: no for v1** (section 5).
4. **No device frame, same as Play.** Apple's guidance allows frames; ours adds noise and dates quickly (Assumption).

## 1. Screenshot sizes

**Checked live:** I read Apple's page `https://developer.apple.com/help/app-store-connect/reference/screenshot-specifications` on 22 Dec 2026 through a page-to-text fetch, twice. The tool summarizes the page, so re-read the page (or the upload screen in App Store Connect, which shows which sets are required) before upload. Treat as **Guidance, read from the live page via a summarizer**.

What the page says (portrait pixels, iPhone):

| Group on the page | Sizes accepted | Status | If you skip it |
| --- | --- | --- | --- |
| Dynamic Island, large (iPhone 14 Pro Max to 18 Pro Max, Air; the "6.9 inch" and "6.7 inch" class) | 1320 x 2868, 1290 x 2796, 1260 x 2736 | Not marked required by itself | Scaled from Face ID large |
| Face ID, large (iPhone 11 Pro Max, 12 Pro Max, 13 Pro Max, 14 Plus; "6.5 inch") | 1284 x 2778, 1242 x 2688 | **Required if no Dynamic Island large set is given** | Scaled from Dynamic Island large |
| Dynamic Island, medium (iPhone 14 Pro to 18 Pro; "6.3 / 6.1 inch") | 1206 x 2622, 1179 x 2556 | The page's iPhone intro line says "at least one screenshot" for this group | Scaled from Face ID large |
| Face ID, medium (iPhone X to 14; "5.8 inch") | 1170 x 2532, 1125 x 2436, 1080 x 2340 | Optional | Scaled from Dynamic Island medium |
| Home Button 5.5", 4.7", 4", 3.5" | 1242 x 2208; 750 x 1334; 640 x 1096 or 1136; 640 x 920 or 960 | Optional | Scaled down the chain |
| iPhone Duo (two displays) | 1398 x 2034 outer, 2007 x 2853 inner | Optional now; the page says required from **April 2027** for apps built with the **iOS 27.1 SDK or later** | Not stated |

Common rules from the page: 1 to **10** screenshots per size; `.jpeg`, `.jpg`, `.png`; **no alpha or transparency**; if the UI is consistent across devices, provide only the highest required resolution and App Store Connect scales it down. Content must follow App Review Guidelines.

**Plan:**
- **Primary set: 1320 x 2868** (the "6.9 inch" class). The 6.5" and 5.5" sets are **not needed**: they are fallbacks Apple scales for us. Do **not** also upload 1284 x 2778 or 1242 x 2208.
- **Second set: 1206 x 2622** ("6.3 inch"), rendered from the same raws. The page's wording about the medium group ("at least one") is ambiguous in the summary I got. A native 1206 x 2622 set costs one extra script run and avoids a scaled medium display. **If App Connect shows the medium group as optional with the 1320 set in, drop it.**
- **Count:** 8 per set, as Play. The first three are what the store page shows without a tap; sound first (shot 1).
- **iPhone Duo:** not needed. The April 2027 rule falls just before the 2 May 2027 iOS launch, and applies only to apps built with the iOS 27.1 SDK or later: **check which SDK the launch build uses, and re-read this page before submission** (flag for the PM).
- **Unverified** (the page was summarized): the exact model lists and whether the medium group is a hard requirement. Everything else is as read.

## 2. The eight shots on iPhone

Same eight shots, order and sample content as `screenshot-plan.md`; shot numbers, captions (all five languages) and gates (2 and 7 need live licensed content) are **unchanged**. This table only adds what differs on iOS. Chrome is not re-drawn: layouts, tokens and tiles are identical (P7 note, intro).

**Important difference in reaching them:** the Android debug scenes (`memix.openEditor preview-check`, `cutout-done`, `photo-format-classic`, `memix.openTemplates list`) are **intent extras read by the Android activity only**; I found no iOS equivalent in `iosApp/`. **Every iPhone shot is built by hand through the normal flow** (Create, pick media from Photos, edit). Slower, but it is also what the store should show. If the engineer wants hooks later, that is a P7-10b convenience, not a requirement.

| # | Screen and state | Caption key | iOS differences |
| --- | --- | --- | --- |
| 1 | Video editor, caption on preview, blue meme-sound clip at the white playhead, no panel | `store_caption_1` (en "Drop the sound where it lands") | No Android navigation bar; the dark home-indicator inset sits under the tool bar (P7 1.4). Light status bar content over `canvas` |
| 2 | Sounds library, Trending, one row playing. **Gate: licensed catalog** | `store_caption_2` | Pushed screen: shows the iOS back arrow icon as built (same `arrow_back`, P7 1.5). Nothing else differs |
| 3 | Editor, effect lane, Effects panel open | `store_caption_3` | Same. Keep the panel's bottom padding visible (it includes the home-indicator inset) |
| 4 | Editor, caption selected (white), style row, one sticker | `store_caption_4` | Same. Keyboard must be closed |
| 5 | Photo editor, classic top/bottom caption | `store_caption_5` | Same |
| 6 | Editor, background removed from a person, over a color | `store_caption_6` | Uses Vision on iOS; the result must look as good as Android's. If the iOS cut-out edge is visibly worse (P7-07b), do not use this shot until it matches |
| 7 | Templates tab, Video side, poster grid. **Gate: licensed templates** | `store_caption_7` | Same |
| 8 | Result screen after a real export, watermark visible, share row | `store_caption_8` | **Three differences below** |

**Shot 8 on iOS (the one that changes):**
- **Status pill:** "Saved to Photos · 0:08 · 1080p" (`export_saved_ios`), not "Saved to gallery". This is true only if the Photos add-only permission was granted: tap Allow on the first export.
- **Share row:** heading "Share to"; tiles **Photos** and **More**, plus **WhatsApp only if the P7-08b test passed** (P7 section 4). Not six tiles; there are no TikTok, Instagram or Shorts tiles on iOS. A row with two or three tiles is correct; do not edit extra tiles in. **Caption 8 "Export and share" stays true** (More opens the share sheet). The store text must not claim direct TikTok or Instagram buttons on iOS.
- **No "Test Ad" label, no ATT dialog, no notification dialog** in the frame. Answer both system dialogs before the capture (the Photos dialog appears at the first export, then notifications).

**The Ad tracking row:** it lives in the About sheet, which is **not** one of the eight shots, so it never appears in a store image. Nothing to capture. Keep it out on purpose: a screenshot of a privacy row says nothing a store image should. The row still matters for review notes (P7-10a, PM).

**Absence of Android system bars:** raws are the simulator's own screenshot, which has only the iOS status bar and the home indicator. Do not crop them. No navigation bar, no gesture pill from Android, no Android demo-mode clock. (Play's `wm size` and demo-mode steps do not apply.)

**Not shown on purpose** (adds to the Play list): any real brand logo in the Share sheet (do not open the system share sheet for a screenshot: it lists the owner's installed apps), the Photos app itself, Apple device or Apple logo art.

## 3. Caption bands at the new sizes

The Play band (1080 x 1920, band 300 px, raw at 82%, corners 24, 64 px margins) is defined in pixels. For iPhone I define it as fractions of the canvas width **W**, so one rule covers both sizes. Tokens only: fill `canvas` `#111111`, caption `text` `#F2F2F2`, Anton (Teko for Hindi), up to two lines, centered, no outline, shadow or gradient; the blue is not used.

| Part | Rule | 1320 x 2868 | 1206 x 2622 |
| --- | --- | --- | --- |
| Canvas | `canvas` fill, no alpha | 1320 x 2868 | 1206 x 2622 |
| Side margin | 0.06 x W | 79 px | 72 px |
| Raw width | 0.82 x W (raw is the same size as the canvas, scaled) | 1082 px | 989 px |
| Raw height | follows the raw's own aspect | 2351 px | 2149 px |
| Corner radius | 0.0222 x W, the iPhone-like round; same ratio as Play's 24 px on 1080 | 29 px | 27 px |
| Bottom margin | 0.042 x W | 55 px | 51 px |
| Band height | the rest: H minus raw height minus bottom margin | **462 px** | **422 px** |
| Caption size | fit two lines of the longest string (22 characters per line budget); start at 0.075 x W and shrink to fit | about 99 px | about 90 px |

The band is about 16% of the height, the same share as Play's 300 of 1920. Caption legibility on a phone store page is the point: the text must read at about 25% of the full size, so the 22-character, two-line budget is unchanged.

**Can `design/store/render.js` produce them? No.** It only renders two fixed SVGs (feature graphic and Play icon) with Playwright. **It has no caption-band code at all.** The Play framed set was "built by me from your raws" in `screenshot-plan.md`, and no script for it exists in the repo (checked `design/store/`). So this is not a size change but a **new script**:

- New `design/store/frame.js` (Playwright, same as `render.js`; Anton and Teko loaded by relative path from `core/designsystem/.../font/`, as the README says), taking `raw-NN.png`, a locale and the caption text, writing PNG at a size from a list.
- Input: raws in `docs/ux/store/raw/ios/raw-01.png` to `raw-08.png` (so Play's raws stay apart), captions from the table in `screenshot-plan.md` (move them to `design/store/captions.json`, five languages).
- Sizes list: `[1320x2868, 1206x2622]` for iPhone; the Play 1080 x 1920 stays one more entry. Dimensions are the only per-size input; every number above is a ratio.
- **No alpha:** flatten onto `canvas` and write as RGB (sharp, `magick -alpha off`, or PIL, as `design/icon/render.js` already does); verify with `file`.
- Outputs under `design/store/ios/<locale>/<size>/NN.png`.
- The raw is placed by scaling, not cropping; if a raw is not exactly 1320 x 2868 the script must stop with an error, not stretch it.
- Hindi: Teko, line-height from the Devanagari rule in DESIGN_SYSTEM; check each hi caption does not clip in two lines.

This is a designer-owned script (`design/`), so I can write it when the raws exist. **It is not trivial enough to include here**: it needs the font paths, the locale JSON and a flatten step, and I cannot run it in this session (no shell). Nothing for the engineer.

## 4. The 1024 x 1024 App Store icon

**Source:** `design/icon/ios/memix-icon-ios.svg` (concept A, master scaled 1.2 about the center on `#111111`, full square, no rounded corners) and its render `design/icon/ios/memix-icon-ios-1024.png`. I opened both PNGs: they look identical (blue pill with waveform, white playhead on `#111111`, full bleed, square corners). Apple adds the rounded mask itself.

**Requirements (Guidance, from my memory of Apple's icon rules; this session did not fetch the icon page):** 1024 x 1024, PNG, sRGB or Display P3, **no alpha**, no pre-rounded corners, no layers, no text added by the store. Unverified; the App Store Connect upload check and Xcode's asset-catalog warnings confirm them.

**What exists in the project today** (`iosApp/iosApp/Assets.xcassets/`):
- `AppIcon.appiconset/Contents.json`: one entry, `1024x1024`, `idiom universal`, `platform ios`, filename `AppIcon.png`. This is the current single-size form Xcode 14 and later accept (Xcode generates every size).
- `AppIcon.appiconset/AppIcon.png`: present; visually the same artwork as `memix-icon-ios-1024.png`, so P6-08's icon has already been copied in.
- `project.pbxproj` has `ASSETCATALOG_COMPILER_APPICON_NAME = AppIcon` in both Debug and Release.
- `LaunchBackground.colorset` and the catalog root `Contents.json` exist.

**What is missing:**
1. **Alpha verified (22 Dec, orchestrator):** `file` on `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon.png` reports `PNG image data, 1024 x 1024, 8-bit/color RGB, non-interlaced` (PNG colour type 2, no alpha). Nothing to replace. If the icon is ever re-rendered, repeat the check; `node design/icon/render.js` strips alpha.
2. **No dark and tinted variants.** iOS 18 and later can show a dark and a tinted icon. Without them Xcode just shows the one icon (it does not fail the build). Memix is already dark: the full icon on `#111111` works as the dark appearance as is. A tinted variant would need a monochrome 1024 (grayscale, transparent not allowed there) — **proposal, not v1**: ship the single icon; add the two variants later if the home-screen look under tint matters.
3. **Same file is the store icon.** App Store Connect takes the 1024 icon from the build's asset catalog; **no separate upload**. So the catalog entry is the whole job; there is nothing else to add to the repo for the store icon.
4. **Check on the Mac:** build, look at the icon on the simulator home screen (rounded by iOS) at normal and small sizes, and in Settings, Spotlight and the TestFlight listing.

Contrast and one-blue check (from `design/icon/README.md`): blue on canvas 8.0:1, white on canvas 18.9:1; no gradient, outline, shadow or v1 colors. Honest weakness unchanged: it can read as an audio recorder before a meme maker; the app name and screenshots carry "meme".

## 5. App preview video

**Recommendation: no for v1** (Assumption; no study cited).
- **Cost:** a preview is 15 to 30 s, up to 3 per device size, with its own size and device rules, five locales of captions (or no captions), and a re-capture whenever the UI changes. A screen recording of a video editor needs real media and licensed sound; we have licensed content only through the catalog gates.
- **Risk:** App Review rejects previews that show things not in the build. With iOS features still at "provisional accept" (the P7 b halves are the owner's), the build may change after the recording.
- **Benefit is small:** the first three screenshots carry the page; previews autoplay muted, and our strongest hook is sound, which a muted preview cannot show.
- **Revisit** after launch if installs per page view lag (a Product Page Optimization test is the way to measure it).

If the owner wants one anyway: one 15 to 20 s video, shot 1 flow (add a sound at the playhead, play), screen recording on the 17 Pro Max simulator (`xcrun simctl io booted recordVideo --codec h264 out.mov`), no voice, no music except a licensed catalog sound the owner can prove.

## 6. The owner's capture steps on the Mac

Needs: Xcode with the iOS 17 or later simulator runtimes, the app built for the simulator, the original media files (same fixtures as `screenshot-plan.md` section 0). All commands from Apple's `simctl`; names of device types depend on the installed Xcode (**unverified**: list them first).

### 0. Pick the simulators

```bash
xcrun simctl list devicetypes | grep -i iphone     # find the exact names
xcrun simctl list runtimes
```
- **Main:** iPhone 17 Pro Max (1320 x 2868). If your Xcode names it differently, use any "Pro Max" of the same generation: 1320 x 2868, or 1290 x 2796 (the 15/14 Pro Max size, also accepted; then edit the size list in `frame.js`).
- **Second set** needs no second capture: the script renders 1206 x 2622 from the same raws.

### 1. Install the app and set a clean simulator

```bash
xcrun simctl boot "iPhone 17 Pro Max"
open -a Simulator
xcrun simctl ui booted appearance dark          # the app is dark only; keeps system dialogs dark
xcrun simctl status_bar booted override --time "9:41" --dataNetwork wifi --wifiMode active --wifiBars 3 --cellularMode active --cellularBars 4 --operatorName "" --batteryState charged --batteryLevel 100
```
At the end: `xcrun simctl status_bar booted clear`. Bundle id: `app.memix`. Install the debug build from Xcode (Run on that simulator), or `xcrun simctl install booted <path to Memix.app>`.

### 2. Media

Drag your fixture videos and photos onto the Simulator window; they land in Photos and the Memix picker (PHPicker) finds them. Fixtures: original only, same rules as the Play plan (no copyrighted memes, brands, music or people without written consent).

### 3. Language per locale

The raws use the **English UI** (decision 2), so nothing to switch. If the owner later wants translated raws (id, es, pt, hi), per language:
```bash
xcrun simctl terminate booted app.memix
xcrun simctl launch booted app.memix -AppleLanguages "(id)" -AppleLocale id_ID
```
Use `es` / `es_ES`, `pt` / `pt_BR`, `hi` / `hi_IN`. This starts the app in that language once; it is the supported-by-Foundation launch argument and is **unverified** for this app's Compose resources (P7 note 1.1: they must follow the per-app language; the engineer verifies it). Fallback: Settings, Memix, Language on the simulator, which relaunches the app.

### 4. Capture

Build each shot by hand (section 2). Then:
```bash
xcrun simctl io booted screenshot --type=png raw-01.png
```
Check each raw: 1320 x 2868, no keyboard, no toast, no system dialog, no "Test Ad", no notification, no other person's face, status bar shows 9:41 and full battery. Name `raw-01.png` to `raw-08.png` (skip numbers noted in a text file) and put them in `docs/ux/store/raw/ios/`. Flatten if you can: `magick raw-01.png -background '#111111' -alpha remove -alpha off raw-01.png`; otherwise send them as they are.

### 5. Hand back

Ask me for the framed set (script in section 3). Upload both sets to App Store Connect, 1320 x 2868 first; look at the order, and check that no set shows "required" in red.

## What QA and the PM check

Each shot matches the shipped iOS build (shot 8's pill and share row exactly as iOS shows them; no TikTok or Instagram tile), no caption claims more than the listing text, no copyrighted content, no real person without consent, the five caption sets reviewed by the native reviewers (P5-06b), no alpha in any file, icon `file` check done.

## Requests (nothing blocks the plan)

**Engineer (P7-10b, at the Mac):**
1. Verify `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon.png` is 1024 x 1024 RGB with no alpha (`file`); if it is RGBA, replace it with the output of `node design/icon/render.js`. The `Contents.json` entry is already correct; no other asset is needed for v1.
2. Optional, not required: iOS debug scene hooks like Android's `memix.openEditor`, so the shots are quicker to set up.

**Designer (me, when the raws arrive):** write `design/store/frame.js` and `design/store/captions.json` (section 3). `render.js` itself needs no change.

**PM:** re-check the iPhone Duo rule (April 2027, iOS 27.1 SDK) when the SDK is bumped; the store listing text must not promise TikTok or Instagram buttons on iOS.
