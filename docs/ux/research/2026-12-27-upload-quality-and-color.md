# Sharp uploads, and Premiere-style color with CapCut-style controls · 27 Dec 2026

## Question and why now
The owner asked two things: (1) memes often turn blurry on Instagram and TikTok, so can Memix make them stay HD there and sell that as a reason to use it; (2) can Memix have Adobe Premiere's color tools with an editing feel like CapCut's phone app, for video and photo. Nothing here is in scope until the owner picks it.

Labels: **Evidence** (docs, our code, our measurement), **Guidance** (expert advice), **Assumption** (our reasoning, to be tested). Sizes are S, M, L as in `docs/TICKETS.md`.

**How it was read:** only Google's [Best practices for sharing video](https://developer.android.com/media/optimize/sharing) was read in full. The Meta, Instagram, TikTok, WhatsApp, Adobe and CapCut pages are blocked from the cloud session, so their facts come from search summaries of those pages. Open them before building.

## 1. Why uploads go blurry

| Cause | Who controls it | Evidence |
| --- | --- | --- |
| **The app compresses every video again** and we can't switch that off | Instagram, TikTok | Google: the received video "is often inferior to the original because of processing that's performed by the sharing app" |
| **The user's own switch is off.** Instagram: Settings → Media quality → "Upload at highest quality" ([help page](https://help.instagram.com/1038071743007909)). TikTok: More options → "Allow high-quality uploads" (blogs only, not TikTok's own page) | The user | Search summary |
| **Few views, lower quality.** Instagram keeps its best version for videos that get watched | Instagram | Its head said so in 2024 ([TechCrunch](https://techcrunch.com/2024/10/27/instagram-is-lowering-video-quality-for-unpopular-videos)) |
| **The file doesn't fit:** too small, stretched, wrong shape, 60 fps, very grainy | **Memix** | Measured below |
| **WhatsApp** sends 480p, or 720p with HD on | WhatsApp, the user | 2023 articles ([TechCrunch](https://techcrunch.com/2023/08/25/whatsapp-rolls-out-support-for-hd-video)); Status not confirmed |

**What the apps accept** (Evidence, search summaries): Instagram's [publishing interface](https://developers.facebook.com/documentation/instagram-platform/instagram-graph-api/reference/ig-user/media) takes H.264 or HEVC, 23 to 60 fps, at most 1920 pixels wide and 25 Mbps. TikTok's [takes](https://developers.tiktok.com/docs/en/content-posting-api-media-transfer-guide) H.264 (recommended), 23 to 60 fps, 360 to 4096 pixels a side. Instagram [photos](https://help.instagram.com/1631821640426723/) are cut down to 1080 pixels wide. Those are the rules for posting by software; the phone apps may differ.

### Our test: which export settings survive
A real 4K phone clip (2 s, Google's public test video) with a caption, made into a Memix-like export, then compressed a second time the way an app might (3.5 Mbps at 1080p, or 1.5 Mbps at 720p). Score: VMAF, 0 to 100 against the perfect edit; about 6 points is the smallest difference most people notice (Guidance). The method was checked: a video scores 99.8 against itself.

| Memix export | The file itself | After a 1080p upload | After a 720p upload |
| --- | --- | --- | --- |
| 720p, 5 Mbps | 92.7 | 86.5 | 78.0 |
| 1080p30, 4 Mbps | 92.0 | 87.3 | 74.4 |
| **1080p30, 8 Mbps (today)** | 97.3 | **93.1** | 79.2 |
| 1080p30, 12 Mbps | 98.5 | 94.4 | 80.5 |
| **1080p30, 16 Mbps** | 99.0 | **94.9** | 80.8 |
| 1080p30, 25 Mbps | 99.4 | 95.3 | 81.4 |
| 4K30, 40 Mbps | 99.4 | 95.5 | 81.8 |
| *No loss at all before the upload* | 100 | *95.5* | *81.4* |
| 1080p60, 12 Mbps | 96.0 | 90.3 | 74.2 |
| Heavy grain, 1080p30, 8 Mbps | 80.0 | 71.7 | 67.2 |
| Heavy grain, 1080p30, 16 Mbps | 86.5 | 74.8 | 70.1 |

What it says:
- **Memix's default is already close to the best possible.** 16 Mbps instead of 8 adds about 2 points (3 with grain): real, but most people won't see it. It costs a file twice as big (about 2 MB a second).
- **4K doesn't help** and the file is five times bigger. **720p visibly hurts. 60 fps costs about 3 points,** because the app spreads the same data over twice the frames.
- **Grain and noise effects cost about 20 points.** That is the biggest thing an editor can warn about.
- **Whether the app keeps 1080p or 720p matters most (about 14 points),** and that is the user's switch, their connection and Instagram's view rule.

Limits: one clip, a desktop encoder in place of the phone's and the apps' own, and the second-pass rates are our guess (the apps don't publish theirs). A real check needs the owner to post the same clip both ways.

### What we can honestly promise
Not "HD on Instagram": nobody outside Instagram can. We can say **"Made to stay sharp on Instagram and TikTok"**, because Memix sends the right file and tells people about the switch. A false claim in the store listing is also a policy risk (Assumption).

**Already right** (Evidence, code): 1080 x 1920 sizes, H.264 first, High profile with B-frames (Media3's defaults, as Google advises), HDR turned into normal color so it doesn't look washed out, photos at 1080 wide.

**To build, "Best for posting"** (S to M):
1. One choice at the top of the export sheet, on by default: 1080p, 30 fps, 16 Mbps. "Custom" keeps today's options.
2. A short tip on the Exported screen the first time someone taps Instagram or TikTok: where the high-quality switch is.
3. One quiet line before export when something will hurt: a low-resolution clip stretched to full screen, 60 fps, or heavy grain, with what to do.
4. Sharper resizing of small clips with Media3's `LanczosResample` (already in our library version). Judge by eye on the phone; Google warns that upscaling "tries to create detail that is not present".

**Skip:** tricks that claim to dodge the compression, AI upscaling on the phone (slow, hot; Assumption), 4K as the default.

## 2. Premiere's color tools, on a phone

**What Premiere has now.** In version 27 Adobe retired the Lumetri Color panel (the effect still works) for a new [Color Mode](https://helpx.adobe.com/premiere/desktop/correct-color/color-mode-fundamentals/lumetri-color.html) built around Adjust, Style and LUTs, with an Auto button. On the phone, Adobe itself keeps it small: Temperature, Tint, Vibrance and Saturation sliders, plus Shadows, Midtones and Highlights ([help page](https://helpx.adobe.com/premiere/mobile/color-adjustments/color-grading-mobile-footage.html)). (Search summaries)

| Premiere tool | In plain words | Memix today | Proposal |
| --- | --- | --- | --- |
| Basic: brightness, contrast, saturation, temperature | Fix a dark or dull picture | **Has it** (Warmth is temperature) | Keep |
| Basic: highlights, shadows, whites, blacks | Fix only the bright or only the dark parts | No | **Step 1** |
| Basic: tint, vibrance, faded film | Remove green or pink; boost dull colors only | No | **Step 1** |
| Auto | One tap fixes it | No | **Step 1** |
| Looks | Filters | **Has 20**, with strength | Keep |
| Sharpen, vignette | | **Has both** | Keep |
| HSL | Change one color: red shirt to blue | No | **Step 2** |
| Curves | Draw the contrast yourself | No | **Step 2** |
| Color wheels | Tint the dark, middle and bright parts | No | **Step 3** |
| Import a look (.cube file) | Use a look bought or made elsewhere | No | **Step 3** |
| Color match, scopes, log and HDR | Film work | No | Skip: not a meme need |

**It's cheaper than it looks (Evidence, code).** Every tool in steps 1 to 3 changes a pixel by its color alone, so all of them can be mixed into one color table. Memix's filters already run on such a table (`Lut`, 33 x 33 x 33) in the photo editor, on Android video and on iOS. So it is one shared piece of math and no new graphics code, and playback costs the same as one filter. To check on the phone: building the table while a finger drags, and banding from steep curves. Drafts need a new format version with a migration.

**How it should feel** ([sketch](2026-12-27-color-and-export-sketch.png); our own look, our own tokens):
- **One big slider, with a row of round tools under it**, as CapCut does, instead of a growing stack of sliders. The tool shows its number once changed. (CapCut's layout: product knowledge, Assumption)
- **Hold the picture to see before.** Lightroom's trick; useful for every tool.
- **Tap a color in the picture** to pick it in Color mix, as [Lightroom's phone app](https://helpx.adobe.com/lightroom/mobile/adjust-light-and-color/adjust-colors.html) lets you do.
- **Four tabs: Filters, Adjust, Color mix, Curve**, the same in both editors. The tool is renamed from Filters to Color.
- Double tap a slider to reset it; "use on all clips" stays as it is.
- **All of it free.** Guides call HSL and curves CapCut's advanced or paid tools (not confirmed by CapCut), so free is a reason to switch.

## Recommendations
- **Before launch:** "Best for posting" (small, supports the store page).
- **Color step 1 before launch only if the phone checks go well;** steps 2 and 3 in the first updates. Nothing since Phase 3 has been checked on a phone, and launch is about ten weeks away.

## Decisions for the owner

**1. Sharp uploads**
Problem: apps compress every upload, and Memix can't stop that.
- **A. "Best for posting" plus the switch tip and the warnings (recommended).** S to M. Honest, and a good store line.
- **B. Only raise the bitrate.** One line of code, but almost nobody sees the difference.
- **C. Leave it.** Memix's files are already good; users keep blaming the editor for blur.

**2. Color tools**
Problem: Memix has 6 sliders and 20 filters; Premiere has far more, and most people never open it.
- **A. In three steps, step 1 first (recommended).** Step 1 is M: highlights, shadows, whites, blacks, tint, vibrance, fade, Auto, hold to compare, the new layout. Step 2 is M to L (color mix, curve), step 3 is M (wheels, .cube import).
- **B. Everything before launch.** A stronger app on day one; about three more tickets that nobody has checked on a phone, and a real risk to 7 March.
- **C. After launch only.** Safest date; launches with basic color.

## Open questions
- Post the same 10 s clip from Memix and from CapCut to a private Instagram and TikTok account, with the switch on and off. That answers more than any article.
- Does Instagram treat a Story shared from another app differently from one picked in the gallery? Not found.
