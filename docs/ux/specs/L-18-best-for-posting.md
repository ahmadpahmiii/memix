# L-18 · Best for posting

Owner, 27 Dec 2026 (1A). Research and measurements: `docs/ux/research/2026-12-27-upload-quality-and-color.md`. Changes P1-12 (export sheet) and P5-05 (share row). Copy is in the string resources, in all five languages.

## The export sheet
- **Top of the sheet:** a SegmentedChoice, **Best for posting** (on by default) and **Custom**.
- **Best for posting** is 1080p at 30 fps. It shows one line instead of the choices: "1080p · 30 fps. Made to stay sharp on Instagram and TikTok." A phone that can't do it gets the nearest setting below, and the line names that one.
- **Custom** opens Resolution and Frame rate as before, starting from what is shown. The last export's setting is still remembered: anything other than 1080p at 30 fps opens on Custom.
- **Bitrates:** 1080p is now 16 Mbps (24 at 50 or 60 fps), 2K 24 (36). 480p, 720p and 4K are unchanged. The size on the sheet follows.
- **One line of advice** under the facts line, `label` `text-secondary`, the most harmful thing only, never blocking:
  1. grain: Film grain, Static or VHS at 30% or more;
  2. a main clip stretched more than 1.6 times (a 480p clip on 1080p; a 720p clip passes);
  3. more than 30 frames a second.

## The tip before Instagram and TikTok opens
- **When:** the first tap ever on the Instagram tile, and the first on the TikTok tile with a video (TikTok's tip isn't shown for a photo). Once each, remembered on the phone.
- **What:** a Sheet, "Post it in high quality", where that app's own high-quality switch is, and one Primary button, "Open Instagram". Closing the sheet opens nothing; the next tap on the tile opens the app at once.
- **Before release:** open both apps in each language and check the switch names. They come from search summaries and may have moved.

## Sharper enlarging
A clip that has to be enlarged by 1.1 times or more is enlarged with Lanczos in the export, on Android and iOS. The preview keeps the plain stretch (a frame has no time for it), and so does a clip with a green screen, a removed background, a mask or a moved frame. Measured on a computer with one real phone clip: 5 VMAF points better for a 720p clip after an app's compression, 10 for a 480p clip. The largest enlarged picture is 4096 px.

## What we may say
"Made to stay sharp on Instagram and TikTok." Never "HD on Instagram": the app decides that, not Memix.
