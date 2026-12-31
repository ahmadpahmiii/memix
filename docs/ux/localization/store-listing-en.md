# Google Play listing, English source (P5-06a)

Ticket: P5-06a (the English text); P6-03 owns the final listing, screenshots and feature graphic. Owner: ux-designer. Drafted 15 Dec 2026. The id, es, pt and hi drafts are in `store-listing-drafts.md`.

## What this text may claim

Every feature below is **built** on `claude/friendly-brown-km8lwu` (provisional accepts in `docs/pm/STATUS.md`, Phases 1 to 5). **Not claimed on purpose:**

- blend modes (P4-03a is deferred);
- any number of sounds, templates or sticker packs (the catalog is owner-gated content: P3-12b and P4-15b; the PRD's "500 sounds, 40 + 60 templates" is a launch target, not a built fact);
- iOS, auto-captions, beat-sync, cloud features, accounts, "no ads";
- **anything hidden in the first release** (`docs/runbooks/tool-visibility.md`). Since 31 Dec 2026 that includes layers and transitions (P6-20): **before submitting, in all five languages, take out the line "Stack videos and photos on top of each other…" and "and 32 transitions"** (about 20 in the other languages). Shape masks, opacity and the green screen stay in the app for the clips themselves and may get a line of their own;
- speed, quality or "fast" comparisons ("under a minute" is a design target, not tested).

Before submitting in P6-03, re-read each line against the QA-passed build and against what the catalog holds that day. Lines marked **[CONTENT]** depend on loaded catalog content and must be removed or reworded if the content is not live.

## Title (limit 30)

`Memix: Meme Video & Photo`: **25 characters.** (The brief said 30; 30 is the store cap, and the PRD's 25 is the real count. Five characters of room are left.)

## Short description (limit 80)

`Make meme videos and photo memes with meme sounds, stickers and templates.`

**74 characters.** [CONTENT] for "templates" until templates are loaded. The PRD's 28-character line, "Meme editor with meme sounds", is kept for the future iOS subtitle (limit 30).

## Full description (limit 4,000)

About **3,150 characters** (hand count; paste into the Play Console counter and recount). Plain text: Play does not render bold, so the headings are single lines and the lists use hyphens.

```
Make video and photo memes, and drop in the sound that makes them land.

Memix is a meme maker with two editors: one for video and one for photos. Pick photos and videos from your gallery, or start from a template. Add text, stickers and effects, place a sound exactly where you want it, and export. No account needed, and your media is edited on your phone.

Sounds first

- Browse Trending, Local, Global, Favorites and My sounds. Trending follows your region.
- Tap a sound to preview it, then add it at the playhead on your timeline.
- Add a sound together with a matching zoom punch in one tap.
- Import your own audio, or pull the audio out of a video. Imports stay on your phone.
- Record a voiceover, then adjust volume, fades, pitch, echo and bass, or try a voice-changer preset.
- Every sound in the library has a recorded license, and credits are listed in the app.

Video editor

- Split, trim, crop, rotate, flip, reorder, freeze a frame and reverse.
- Speed from 0.1x to 10x, with speed curves.
- Stack videos and photos on top of each other, change their opacity, use shape masks and key out a green screen.
- Move things over time with keyframes.
- Add text in meme fonts, with outlines, shadows, boxes, ready-made looks and animations.
- Add stickers, including animated GIF and WebP stickers.
- 50 effects (zoom punch, shake, glitch, flash, VHS, deep-fry, big head and more), 32 filters and 32 transitions.
- Remove the background from people in a video.
- Add top and bottom text quickly, and mark beats on the timeline.
- Choose 9:16, 1:1, 4:5, 3:4, 16:9 or a custom canvas, with a color, blur or picture behind your clips.
- Undo and redo. Your project is saved as you edit.

Photo editor

- Classic top and bottom text, caption bar, panels, demotivational frames and speech bubbles.
- Crop, straighten, filters, brightness, contrast, saturation, warmth, sharpen, vignette and deep-fry.
- Draw, layer text, stickers and pictures, and censor with blur, pixelate or a black bar.
- Remove the background from people, pets and objects, then save the cut-out as a sticker.
- Make a WhatsApp sticker pack from your own stickers.
- Turn a photo into a video in one tap.

Export and share

- Save video as MP4, up to 4K on phones that support it.
- Save photos as PNG, JPG or GIF, or copy them to paste into a chat.
- Share to TikTok, Instagram, WhatsApp or YouTube Shorts from the result screen, or use the share sheet for any other app.
- Exports keep running in the background, and you can cancel any time.

Privacy and ads

- No account. Memix doesn't upload your photos, videos or imported sounds.
- Memix is free and has ads. They can appear after an export, never while you edit.
- Free exports carry a small "Memix" watermark. Watch a short ad to remove it from one export.
- In some regions you are asked for ad consent. You can change your choice under About Memix.

Available in English, Bahasa Indonesia, Español, Português and Hindi.

Memix isn't affiliated with TikTok, Instagram, WhatsApp or YouTube.
```

Honesty check, line by line against the PRD and STATUS:

| Claim | Built? |
| --- | --- |
| Trending, Local, Global, Favorites, My sounds tabs; region trending | P3-02, P3-06, P3-07, P3-11 |
| Add at the playhead; sound plus zoom in one tap | P3-05, P4-14 |
| Voiceover, volume, fades, pitch, echo, bass, voice presets | P3-08, P3-09a/b |
| Recorded license per sound, credits in app | content rule + P3-03, credits screen. [CONTENT] |
| Split, trim, crop, rotate, flip, reorder, freeze, reverse | P1-06, P4-10, P4-16 |
| Speed 0.1x to 10x, curves | P4-09a/b |
| Overlays, opacity, shape masks, green screen | P4-01, P4-03b, P4-04 (blend modes not claimed) |
| Keyframes, text fonts, looks, animations, stickers incl. animated | P4-02, P1-10, P4-11, P4-12 |
| 50 effects, 32 filters, 32 transitions | P4-06, P4-07, P4-08, L-47 |
| People background removal in video; people, pets and objects in photo; cut-out as sticker | P4-13, P2-06, P2-07 |
| Top and bottom text, beat markers | P4-14 (manual markers; auto beat-sync is not claimed) |
| Ratios, color, blur or picture behind clips | P1-11, P2-12, P4-16 |
| Photo formats, draw, censor, WhatsApp packs, photo to video | P2-02, P2-05, P2-09, P2-10 |
| MP4 up to 4K on supporting phones; PNG, JPG, GIF, clipboard | P1-12, P2-08, P4-12b |
| Share tiles | P5-05 |
| Background export, cancel | P1-12 |
| Ads, watermark, rewarded removal, consent | P5-01 to P5-03, P5-02 |
| No account, no upload | PRD principle 6, P3-07 |

## P6-03a re-check, 15 Dec 2026 (against what was built since P5-06a)

Result: **no English text changed.** Each addition since P5-06a was read against the text:

| Built since P5-06a | Text says | Verdict |
| --- | --- | --- |
| Share row on the result screen (P5-05): TikTok, Instagram, WhatsApp, Shorts, Gallery, More | "Share to TikTok, Instagram, WhatsApp or YouTube Shorts from the result screen, or use the share sheet for any other app" | True. The row also has Gallery; not claimed, not needed |
| Credits screen (About Memix, "Credits and licenses") | "credits are listed in the app" | True. It lists only items that ask for a credit (its own note says so), and the sounds list depends on loaded content. Stays marked [CONTENT] |
| Rewarded watermark removal (P5-02) | "Watch a short ad to remove it from one export" | True: the reward holds for one export |
| Consent (P5-01, UMP) and the About "Privacy choices" row (shown when Google says an entry point is required) | "In some regions you are asked for ad consent. You can change your choice under About Memix." | True. It says "some regions" because the row shows only where required. The row's own name is "Privacy choices"; the text does not need it |
| Maximum ad content rating Teen (P6-05a F1, `AndroidAds`) | nothing | Not claimed and should not be: it is an ad setting, not a user feature. The listing says "free and has ads", which stays true |
| Interstitial after an export, never in the editors (P5-03) | "They can appear after an export, never while you edit" | True |

Still open for the day of submission: the [CONTENT] lines (sounds, license line, "templates" in the short description), the Play metadata policy points below, and the P5-06b native review of the four other languages. Screenshot captions are in `docs/ux/store/screenshot-plan.md` and follow this file's claim rules.

## Play metadata policy: what this text follows, and what I could not verify

**Could not verify from here.** The Play Console help site (`support.google.com`) is outside this session's allowed network domains, so I could not re-read the current Metadata policy. The points below are from my knowledge of that policy (**Guidance, not freshly checked**). Re-check each in P6-03 against the live policy page, and when the owner has Play Console access.

| Point | How the text complies | Verified |
| --- | --- | --- |
| Title up to 30 characters | 25 characters | Limit is stated in the PRD from a store guide; policy page not re-read |
| Short description up to 80 characters, full up to 4,000 | 74 and about 3,150 | Same |
| No emoji, emoticons or repeated special characters in title, short or full description | None used; hyphen lists only | From memory |
| No ALL-CAPS words unless a brand | Sentence-case headings, "MP4", "GIF", "PNG", "JPG", "VHS" are format names; "Memix" is the brand | From memory |
| No ranking or performance claims ("best", "#1", "top", "number one") and no promotions in the title or icon | None anywhere in the listing | From memory |
| No keyword stuffing or repeated unrelated keywords | "meme" appears often because the product is a meme maker; kept to natural sentences. Policy sets no number; **I could not check a threshold**. If the console flags it, cut "meme" from bullets first | Not verifiable here |
| No misleading claims | Only built features; no counts; ads and watermark disclosed | Checked against the repo |
| No unattributed user testimonials | None | n/a |
| Other brands | TikTok, Instagram, WhatsApp, YouTube are named only to say where you can share, plus a non-affiliation line. Play's impersonation rules concern implying affiliation | From memory; the non-affiliation line is a precaution, not a stated requirement |
| App name must match the in-app name | In-app name "Memix" | Policy detail not re-read |
| Disclosure of ads | The description says it has ads; the Play Console "contains ads" declaration is separate (PRD, Legal row) | Console form is the owner's |
| Localized listings | Each language is written natively, not as a keyword list | See drafts |

Items for the owner at P6-03, not for this ticket: screenshots and feature graphic text must follow the same no-claims rule; the localized titles in the drafts need a yes or no (below).
