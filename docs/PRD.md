# Memix — Product Requirements

Source of truth: this file (owner, 8 Oct 2026). The "Memix — Product Requirements" Claude Doc (https://claude.ai/code/artifact/c81028c0-e543-4488-ace3-100bdcbb9e10) is the original plan, kept for reference only; changes aren't synced back to it.

## Summary

Memix is the fastest way to make a meme, photo or video, with the perfect sound. The goal is **5,000 daily active users (DAU) by month 3 after the Android launch**, planned for early March 2027.

- **What it is:** one app with two separate editors (a video meme editor and a photo meme editor), a large regional meme-sound library, and ready-made templates.
- **The gap:** general editors such as CapCut are built for every kind of video, so finding and timing meme sounds is slow. Most meme makers are photo-only and template-only. Creators end up using two or three apps for one meme.
- **The bet:** a big, legal, local meme-sound library, one-tap sound placement and meme-native templates, inside an editor as capable as the common mobile editors.
- **How it's built:** Kotlin Multiplatform with Compose Multiplatform for shared UI and logic. Native video engines: Media3 on Android, AVFoundation on iOS. Android ships first, iOS follows from the same codebase.
- **Money:** ads only. Every editing feature is free, including background removal.
- **Everyday edits too, memes first** (owner, 31 Dec 2026): cropping a photo, fixing its color, trimming a video, adding a title and saving must work well, because that brings people back between memes. Home, the store page and the name stay about memes, and no tool is added only for everyday editing.

## Target users and use cases

The primary user is a TikTok or Reels creator, 16 or older, anywhere in the world. The secondary user makes quick memes for group chats.

**First market: Indonesia** (owner, 30 Dec 2026), and in it people who post memes several times a week, on a meme page or their own account. Other countries follow one at a time, when crashes and repeat use look good. All five languages stay in the app.

| Job to be done | Example | Editor |
| --- | --- | --- |
| React to a clip with a meme sound | Drop a boom hit on the exact frame of a fail | Video |
| Make a classic photo meme | Top and bottom caption on a photo | Photo |
| Turn a photo into a video meme | Still photo + zoom punch + sound, exported as MP4 | Photo, then Video |
| Use a green screen meme | A meme template layered over the user's own clip | Video |
| Make a cut-out sticker | Remove a friend's background, export as a WhatsApp sticker | Photo |
| Make a comparison meme | A 2 to 4 panel layout with captions | Photo |

Users bring their own photos and videos from the gallery. Recording inside the app is not part of v1.

## Product principles

These six rules settle trade-offs when a decision isn't covered elsewhere in this doc.

1. **Sound first.** Any sound is at most two taps from the timeline, and lands at the playhead.
2. **Fast path, deep tools.** A basic meme takes under a minute. Pro tools sit one level down, never in the way.
3. **Neutral chrome, one blue.** Every screen uses untinted dark grays, as Adobe's editors do, so the user's colors aren't shifted. One sky-blue accent marks the main action and meme sounds; white marks selection, as in CapCut. The user's meme is always the most colorful thing on screen.
4. **Free core.** Every editing feature is free, including background removal. Ads only remove the watermark or appear after an export.
5. **Legal by default.** Every catalog sound, template, sticker and font has a recorded license.
6. **On the phone.** Editing, background removal and export run on the device. No cloud rendering, and no account needed to make, save or send a meme.

## App structure

Every path ends in one of two separate editors: the Video editor or the Photo editor. A photo project can move to the Video editor in one tap with **Make it a video meme**, keeping its layers.

Bottom navigation has five items: **Home · Templates · Create (+) · Sounds · Drafts**.

| Screen | Purpose | What's on it |
| --- | --- | --- |
| Home | Start fast | Two big entry cards (Video meme, Photo meme), trending templates, trending sounds for the user's region |
| Create (+) | Pick an editor | Sheet with Video meme (gallery picker, videos and photos, multi-select) and Photo meme (gallery picker or a blank layout) |
| Templates | Browse formats | Video / Photo switch, category chips, preview grid |
| Sounds | Find sounds | Search; Trending, Local, Global, Favorites and My sounds tabs; categories; tap to preview |
| Drafts | Resume work | Projects saved on this phone, type badge, last edited |
| Video editor | Edit video memes | Preview, multi-track timeline, tool bar |
| Photo editor | Edit photo memes | Canvas with layers, format bar, tool bar |
| Export | Save and share | Format, quality, watermark option, share targets |

First launch: ad consent (EEA, UK and Switzerland only), then one screen that confirms language and region (prefilled from the phone), then Home. No sign-up.

## Video editor

The video editor ships the core toolset of common mobile editors in v1, plus meme shortcuts. Layout from top to bottom: preview canvas, play controls with timecode, multi-track timeline, tool bar.

| Area | v1 features |
| --- | --- |
| Media | Import videos and photos from the gallery (multi-select), add more at any time, replace a clip |
| Basic edits | Split, trim, delete, duplicate, reorder, crop, rotate, flip, freeze frame, reverse |
| Speed | Constant 0.1× to 100× (L-49; no sound above 10×); speed curves with presets (ramp, bullet, flash) and a custom curve |
| Canvas | Ratios 9:16, 1:1, 4:5, 3:4, 16:9 and custom; fit or fill (for all clips, or per clip: P4-16); background color, blur or image (image: P2-12, owner 21 Oct 2026) |
| Layers | Unlimited video and photo overlays (picture-in-picture), opacity, blends (Screen, Multiply, Add, Lighten, Darken, Texture, Exclusion; P4-03a), shape masks (rectangle, circle, linear, mirror and since L-49 heart, star, triangle, diamond, hexagon, burst), green screen keying (pick color, strength, edge softness) |
| Keyframes | Position, scale, rotation, opacity and volume, with easing |
| Copy look | One clip's color, frame and animation on every other clip, in one step (L-50) |
| Auto reframe | A wide clip fills a tall frame and moves so that the person stays in it, from cut to cut (L-51) |
| Eye contact | One person in a video looks into the camera instead of a little beside it; on the phone, up to 3 minutes (L-68) |
| Steady video | Takes the camera's shake out of a clip, in three strengths; measured on the phone, up to 3 minutes (L-58) |
| Smooth slow motion | Draws the pictures in between, so a slow clip doesn't stutter; also with a speed curve or backward; made once on the phone, up to 2 minutes as it plays (L-59) |
| Faces on photos | 14 funny faces, sliders for each part of a face, and retouch (smooth skin, bright eyes, white teeth), for everyone or one face; found and drawn on the phone (L-17, L-60) |
| Auto cut | Clips and a song become a video cut on the beat in one step: pace, transition and the sound of the clips can be changed after (L-52) |
| Body effects | An outline, glow, neon line, flames, copies or shadows around a person in a video, or a gray or dark background behind them; the first four also around any cut-out in a photo (L-54, L-55) |
| Clean up sound | Only the voice or only the music (L-61), less of a steady noise behind a voice (a fan, hiss, a hum) and even loudness, on a video's own sound and on any added sound (L-53) |
| Text | Meme fonts including Anton, outline, shadow, background box, in / out / loop animations, text presets |
| Stickers | Static and animated (GIF, WebP) from catalog packs or the user's own files |
| Effects | 50 (L-47), placed on the timeline with intensity: zoom punch, shake, glitch, flash, RGB split, VHS, blur, deep-fry, bulge, comic and more |
| Color | 32 filters and the user's own `.cube` looks; Auto, brightness, contrast, highlights, shadows, whites, blacks, saturation, vibrance, warmth, tint, fade, sharpen, vignette; color mix (change one color), curve, color wheels; hold to compare. The same in the photo editor (L-19 to L-21, owner 27 Dec 2026) |
| Transitions | 32 between clips (L-47) |
| Audio | Multi-track; original audio volume, mute or detach; meme sounds; imported audio; voiceover from the microphone; volume, fade in/out, pitch, speed, echo, bass boost / distortion, 17 voice-changer presets (L-48); waveforms on the timeline |
| Meme shortcuts | **Sound + zoom** (drop a sound with a synced zoom punch), quick top/bottom caption, beat markers (tapped by hand, or found in the music since L-45) |
| Censor (L-46) | Blur, pixelate or black bar over a face, a plate or anything else in a clip; it follows what it hides |
| Background removal | People in video, free (see Background removal) |
| Project | Undo / redo (100 steps), auto-save on every change, drafts |

Each track type has its own color on the timeline: video gray, text orange, sticker and image gold, meme sound Memix blue, audio green, effect violet. The beat is found on the phone (L-45), and captions are written from the sound where the phone knows the language (L-56).

## Photo editor

The photo editor is a separate editor tuned for still images. It shares the text, sticker and filter engine with the video editor, so styles look the same in both. Layout from top to bottom: top bar, canvas with layers, format bar, tool bar.

| Area | v1 features |
| --- | --- |
| Meme formats | Classic (top and bottom text), Caption bar (white bar above the image), Panels (2 to 6 cells; grid, side by side or stacked; draggable dividers), Demotivational frame, Speech bubbles |
| Image tools | Crop, rotate, flip, straighten; the same color tools as the video editor (Color, above); 32 filters; deep-fry; 38 effects, one per photo, some of them placed on the face (L-62) |
| Layers | Text, stickers, images, cut-outs, drawings; reorder, lock, hide, opacity |
| Draw | Brush sizes and colors, eraser |
| Censor | Blur, pixelate, black bar |
| Background removal | People, pets and objects, free; refine brush; save the cut-out as a sticker |
| Auto captions | The phone writes down what is said in the video, in short lines or word by word; only in the languages the phone knows, never sent anywhere, free (L-56) |
| Words on the voice | The user pastes the words of a song or a speech and Memix puts each on its moment, in short lines or word by word, in any language; no lyrics are looked up; on the phone, free (L-67) |
| Translate | The phone translates every text on the video, under the original or in its place; never sent anywhere, free (L-63) |
| Read aloud | A voice of the phone says a caption, or all of them, and it lands as a sound when the caption appears; offline, never sent anywhere, free; built and switched off: it may go on for Android, on iPhone it waits for Apple's answer about its voices (L-57) |
| Camera | Record a clip inside Memix, with a timer, the light, and words that roll by next to the lens; the clip lands on the timeline (L-64) |
| Light on photos | Seven ready-made lights (soft, window, sunset, scary, stage, neon, police) and lamps to drag around a face, with color, strength and darkness; on the phone, free (L-66) |
| Short clips | Memix listens through a long video, offers up to six lively parts and makes a draft of each one ticked; on the phone, free (L-65) |
| Erase object | Paint over a thing in a photo and it is gone, the place filled with the photo around it; offline, free (L-16) |
| Make HD | A small, blurry or often saved photo gets two or four times the size, with sharp words and outlines; it invents nothing; offline, free (L-69) |
| Canvas | Ratios and custom size, background color or image (image: P2-12, owner 21 Oct 2026) |
| Project | Undo / redo, auto-save, drafts; a draft as one file to keep anywhere or open on another phone, Android to iPhone too (L-70) |
| Make it a video meme | Opens the photo in the Video editor as a clip with its layers, then opens the sound picker |

Exports are PNG, JPG (quality slider), GIF (when a layer is animated), copy to clipboard, and WhatsApp sticker packs. Sticker packs follow WhatsApp's published sticker spec (size, file type and count limits), checked during implementation.

## Background removal

Background removal is free and runs on the phone in both editors. Photos support any prominent subject (people, pets, objects). Videos support **people only in v1**, because the on-device subject model for Android handles still images only.

| Editor | Removes | Android (v1) | iOS (later) |
| --- | --- | --- | --- |
| Photo | People, pets, objects | [ML Kit Subject Segmentation](https://developers.google.com/ml-kit/vision/subject-segmentation/android) (beta, still images only, model downloaded through Google Play services) | [Vision foreground instance mask](https://developer.apple.com/documentation/vision/vngenerateforegroundinstancemaskrequest) (iOS 17+) |
| Video | People | [MediaPipe Image Segmenter](https://developers.google.cn/mediapipe/solutions/vision/image_segmenter) with a person model in video mode | [Vision person segmentation](https://developer.apple.com/documentation/vision/applying-matte-effects-to-people-in-images-and-video) (iOS 15+), one sequence handler per clip for steady masks |

How it works for the user:

- One tap on **Remove background** on a selected photo, clip or layer.
- The result shows over a checkerboard, with a refine brush (erase, restore) and an edge-softness slider.
- Video shows a progress bar, previews at reduced resolution, and renders at full resolution on export.
- The first use on Android may show "Preparing…" while Google Play services downloads the model.

The ML Kit API is in beta and may change, so it sits behind our own interface. If its model is unavailable on a phone, the user sees a calm "can't remove the background right now" state with a retry; a MediaPipe fallback for photos is reconsidered when MediaPipe arrives for video (P4-13) (owner's delegation, 5 Nov 2026).

## Sound library

The sound library is the main reason to choose Memix: **100 licensed sounds at launch, at least 40 of them Indonesian and 20 of those our own recordings; 500 by month 6** (owner, 30 Dec 2026; was 500 at launch), served from the backend so the list changes without an app update.

- **Tabs:** Trending (monthly, per region plus global), Local (the phone's region), Global, Favorites, My sounds.
- **Regions:** the phone's region picks the Local tab. Launch with a trending list for Indonesia (owner, 30 Dec 2026); the United States, India, Brazil and Mexico (owner, 14 Oct 2026) get theirs when they open. More countries, such as the Philippines and Spain, are added later in the catalog with no app change.
- **Categories:** Reactions, Impacts and hits, Fails, Suspense, Cartoon, Voice lines (recreated), Animals, Gaming, Local, Trending.
- **Search:** by name, tag and category, tolerant of typos.
- **Preview:** tap to play, with waveform and duration. Sound details show the source credit.
- **Add:** tap + to place the sound at the playhead on the meme sound track; then drag, trim, set volume and apply audio effects. In the library, a row's blue Use block starts a new video meme with that sound at 0:00 (photo picker, then the editor; P3-15, owner 11 Nov 2026).
- **Favorites and recently used:** stored on the phone.
- **My sounds:** import an audio file or extract audio from a gallery video. These stay on the phone unless the user shares one (Community sounds).
- **Community sounds** (owner, 27 Dec 2026, L-22): the user offers one of their My sounds, up to 30 seconds, with a name and a picture (made from the name, a photo or a drawing). The owner listens to each one first; approved sounds show in a Community tab for everyone, with no name of the sender. **Off in the first release**, and so are community templates and stickers (owner, 30 Dec 2026; the list that turns them on again is P6-13).
- **Offline:** a starter pack of 50 sounds ships inside the app; every other sound is cached after its first download.
- **Audio spec:** AAC (.m4a), 128 kbps, loudness-normalized to −16 LUFS with peaks at −1 dBTP, so sounds don't jump in volume.
- **Report:** every sound has a Report option that sends a takedown request to the team.

Prefer CC0 sounds. A CC-BY sound is accepted only when an in-app credit satisfies its license. The starter sounds bundled in phase 1 are free to use (CC0 or equivalent), and the owner approves each license before it ships (8 Oct 2026).

## Templates

Templates give users a finished meme structure to fill. **v1 launches with 47 of our own: the 37 inside the app and 10 Indonesian ones** (owner, 30 Dec 2026; was 40 video and 60 photo templates and 20 sticker packs, which now come after launch), with new trending templates added monthly from the CMS.

| Type | What the user does | Contents |
| --- | --- | --- |
| Green screen, overlay | The template plays on top; its green area shows the user's photo or video | Template video, slot position |
| Green screen, cut-out | A meme character keyed out of green is placed over the user's clip | Template video, key settings |
| Video preset | Fill 1 to 3 media slots and 1 or 2 captions | Sound cues at exact times, effects, text styles |
| Photo format | Fill photo and caption slots in a layout | Layout, text styles |
| Photo template | Caption a ready image | Licensed or self-made image, or an original illustrated version of a famous format |

The flow is: pick a template, fill its slots, preview, then open the result in the matching editor with everything still editable. Each template is a set of media files plus a JSON preset (slots, timings, sound cues, effects, text styles). Users can also import their own green screen videos and key them in the Video editor. The licensing policy below applies to every template asset.

**Ready templates (L-25, 27 Dec 2026):** 29 photo and 8 video templates with our own characters ship inside the app, work offline and open straight in the editor with a sample joke in place; one row of chips changes the words or the pictures. They use the idea of a famous meme, never its picture or character.

**Find a template (L-28, owner, 27 Dec 2026):** a search box over photo and video templates, with counts per side and category chips as filters. It knows the names in five languages and the famous names of the jokes, forgives a typing mistake and works offline for the app's own templates. For a picture Memix may not ship, there is the picture search (L-35).

**Browse memes on the web (L-35, owner, 28 Dec 2026):** Google's picture search as a screen inside Memix, opened from the Templates tab or with the words of a template search. **Use this picture** takes the picture that is open into the photo editor as a new draft. Every search has SafeSearch on, every other site opens in the phone's browser, and only pictures can be taken, never videos. The person is told that the picture belongs to its maker. **Hidden in the first release** until a lawyer has cleared it (owner, 30 Dec 2026; P6-14).

**Community templates (L-27, owner, 27 Dec 2026):** the user offers a finished meme as a template. A photo goes out without its words; of a video only the recipe goes out (times, words, library sounds, effects), never the video. The owner looks at each one first; approved ones show in Templates under Community for everyone, with no name of the sender.

**Community stickers (L-33, owner, 27 Dec 2026):** the user offers a GIF, picture or animation of their own with a name. The owner looks at each one first; approved ones show in the Stickers sheet of both editors under Community, with search, and with no name of the sender.

**The meme hub, stage 1 (L-73, owner, 30 Dec 2026):** the user posts a finished photo meme. The owner looks at each one first. Others laugh at it and make their own version, which says what it is a version of. A row on Home opens it. No accounts: a phone makes a random number and shows a made-up name. No comments, followers, messages or ads. Looking is for everyone; laughing and posting open in the year the person turns 17. It ships switched off and opens country by country without an app update. Spec: `docs/ux/specs/L-73-meme-hub.md`.

**The meme hub, stages 2 and 3 (L-74 and L-75, owner, 30 Dec 2026: "allow people comment and react"):** four reactions (laugh, love, wow, sad); comments, either one of twelve ready-made replies, which show at once, or the person's own words, which the owner reads first; answers with a meme; a Memes tab in the place of Drafts while the hub is open; and video memes up to 30 seconds. This replaces "no comments" and "photo memes only" above. Still no accounts, followers, messages or ads. Spec: `docs/ux/specs/L-74-meme-hub-talk-and-video.md`.

**Signing in with Google (L-76, owner, 31 Dec 2026):** posting a meme to the hub and sharing a meme as a template need a Google account; nothing else does. The question for the year of birth comes first, and nobody who is too young gets to the sign-in. The server writes down which account sent what, for the owner only, so that a report can be followed up; a block follows the account to a new phone. The account can be deleted in the app and by mail. Google's sign-in tells no age, so our question stays the only check. This replaces "no accounts" in the two paragraphs above, for posting only. Spec: `docs/ux/specs/L-76-sign-in.md`.

**A username and a photo in the hub (L-77, owner, 31 Dec 2026):** a signed-in person chooses a username, and a photo if they want, right after signing in or later in Your account and My memes. Others see them on that person's memes and comments, once the owner has looked at them; until then, and for whoever isn't signed in, the made-up name shows. Never anything of the Google account. They can be reported, and three reports hide them. No followers, messages or pages about a person. Spec: `docs/ux/specs/L-77-username-and-photo.md`.

**The hub is closed in the first release** (owner, 30 Dec 2026), with no more hub code until its gate is passed: section 7 of `docs/pm/proposals/2026-12-30-strategy-and-launch-plan.md`. Comments are looked at again then.

**Meme moments (L-31, owner, 27 Dec 2026):** eight whole jokes in the video editor (Boom, Wait what?, So sad, Too cool, Awkward, Wrong, Fail, That's funny). One tap puts the effect, the sound, the sticker and, for three of them, a held picture at the playhead; one Undo takes it away. Works offline. A ninth tile, **Replay (L-37, owner, 28 Dec 2026)**, plays the last two seconds again, slower and closer.

**Make it talk (L-38, owner, 28 Dec 2026):** a mouth, drawn by us, on a cat, a photo or anything in the video. It opens with the loudness of a recorded voice, a meme sound or the video's own sound, and stays shut in the pauses. It lands on a face when it finds one. Works offline, in every language. A real face is never changed.

**Tap the words (L-41, owner, 28 Dec 2026):** the user pastes what is said, plays the video and taps once per word; each word shows at its moment, and one word's look is the whole sentence's. Not auto-captions (those are L-56): nothing listens. Works offline, in every language. Since 29 Dec 2026 (L-67) Memix also finds each word's moment by itself.

**Thumbnail (L-42, owner, 28 Dec 2026):** on the Exported screen of a video, "Make a thumbnail": pick a frame or your own photo, type a title, tap one of the ten text looks, save. It becomes a picture in the gallery that the user picks as the cover while posting. The title always lies in the part a profile page shows. "More tools" opens it in the photo editor. No ad, and it isn't counted as an export.

**Countdown (L-40, owner, 28 Dec 2026):** three to five clips become a numbered top 5 in one tap: a title, and a list at the side whose numbers get their names as the clips play. Names are optional. It can be updated after the clips change. Works offline, in every language.

**Chat story (L-39, owner, 28 Dec 2026):** the user types a conversation, or pastes one; the bubbles pop up one by one with a sound, over a video or on our own backdrop (a row in the Create sheet). Our own bubbles, never the look of a real messenger. Works offline, in every language.

**Pick a spot (L-30, owner, 27 Dec 2026):** the user drops a square on a face or any object, and Memix proposes one on a face it finds. A zoom, shake or other Motion effect then happens there; a sticker, GIF or caption can follow it through the clip. A new effect zooms in and out fast. All of it on the phone; nothing about a face is stored or sent.

**React and remake (L-36, owner, 28 Dec 2026):** one tap puts a second video or a photo next to the video: a reaction, or the user's own version of it. It sits on top, below, left, right, in a corner, in a circle, or wherever the user drags it; both are heard. It comes from the gallery; Memix does not record with the camera.

**GIF search (L-34, owner, 27 Dec 2026):** the Stickers sheet of both editors searches the GIF service KLIPY for moving stickers, straight from the phone, with its strictest content filter. Hidden until KLIPY has agreed in writing to its stickers in exported videos and the owner has set the key (Remote Config `gif_search_key`).

## Export and sharing

Exports have **no length limit**: video is encoded straight to the output file, so length is limited only by free storage and time.

| Output | Options |
| --- | --- |
| Video | MP4 (H.264, or HEVC when the device supports it); 480p, 720p, 1080p, 2K, 4K; 24, 30 or 60 fps; any ratio. 4K60 only where the phone's encoder supports it |
| Photo | PNG, JPG (quality slider), GIF, copy to clipboard |
| Stickers | WhatsApp sticker pack |

- **Before export:** show the estimated file size and time, and check free space.
- **During export:** it keeps running in the background with a progress notification, and can be cancelled. On Android 13 and newer, Memix asks for notification permission once, at the first tap on Export video; the export starts at once, whatever the answer (owner, 21 Oct 2026).
- **Watermark:** a small "Memix" text mark (no logo), top-left with a 3% margin, on every free export. The margin is 3% of the output's shorter side, measured to the mark's drawn ink. Top-left avoids the buttons TikTok and Reels place on the right and bottom; the owner posts one private test at phase-end QA to see whether TikTok's top bar covers it, and decides then whether the top margin stays at 3% or becomes about 13% (22 Oct 2026).
- **Remove watermark:** one rewarded ad removes it from that one export.
- **After export:** a share row with TikTok, Instagram, WhatsApp, YouTube Shorts, Gallery and More (system share sheet), in that order; an app's tile shows only when that app is installed and takes the file, a photo hides Shorts, Gallery opens the already saved file, and each app decides where the file lands (Instagram offers its own Feed, Reels or Stories choice). Plain Android share intents, no SDKs or keys, nothing uploaded by Memix (P5-05; owner decision 1A and spec decisions 7A to 9A, delegated, 12 Dec 2026; the Shorts tile is relabelled "YouTube" if it doesn't land in Shorts). Files also save to a "Memix" album. Before P5-05 the Exported screen had one Share button (owner, 21 Oct 2026).

Direct sharing uses Android share intents aimed at each app. TikTok's own share SDK can come later if intents prove too limited.

## Monetization and ad rules

v1 earns from AdMob ads only. There are no subscriptions or in-app purchases, and no ad ever interrupts editing.

| Ad | Where | Rule |
| --- | --- | --- |
| Rewarded | Export sheet, "Remove watermark" | User-initiated; one completed ad removes the watermark from the next successful export (a failed, cancelled or stopped export keeps the reward; a photo Save or Copy spends it; held in memory, so closing Memix loses it; P5-02, PM 14 Dec 2026) |
| Interstitial | After an export finishes | At most 1 per 3 exports (photo and video counted together); never before the user's first export; never inside an editor or during export; never right after an export that used a rewarded ad, which still counts toward the cap (P5-02, PM 14 Dec 2026) |
| Banner / native | None | Not used in v1 |

- The interstitial frequency is set in Firebase Remote Config, so it can change without an app update.
- Users in the EEA, UK and Switzerland see a consent form first through Google's UMP SDK. Google requires a certified consent platform there; without one, only limited ads serve ([AdMob consent requirements](https://support.google.com/admob/answer/13554116?hl=en)).
- The app is not child-directed (target audience 16 and older; owner, 31 Dec 2026).
- A one-time "Remove ads" purchase is reconsidered once the app reaches 5,000 DAU.

## Content and licensing policy

Only content with a recorded license enters the catalog. Platforms fingerprint audio in uploads and can mute or remove a match ([how Instagram's system works](https://www.theippress.com/?p=8138)). Apple can also reject an app under guideline 5.2.1 until the developer shows proof of the right to use third-party content ([example rejection](https://developer.apple.com/forums/thread/734904)).

| Accepted | Not accepted |
| --- | --- |
| CC0 / public domain | Clips ripped from songs, films, TV shows or games |
| CC-BY, when an in-app credit meets the license | Downloads from YouTube ([YouTube terms](https://grandavehousing.calpoly.edu/news/youtube-tos-can-you-download) generally forbid downloading without permission) |
| Royalty-free licenses that allow distribution inside an app | Anything with an unknown license |
| Our own recordings and recreations |  |
| Packs licensed in writing |  |
| Community sounds, templates and stickers, when the sender confirmed they may share it **and** the owner checked and approved it (owner, 27 Dec 2026) |  |

- **Sound intake rule (owner, 11 Nov 2026):** the sound intake script (P3-12a) accepts only three sources: CC0 or public domain, CC-BY with an in-app credit, and our own or recreated sounds. A license that bars standalone redistribution (for example "free to use in videos" terms) does not qualify, because a catalog sound is a file the app redistributes on its own. The owner approves the rule once and reviews a table of about 50 sounds per batch (title, source URL, license, proof, credit); the script refuses any row with a missing field. The other rows of the table above (royalty-free for apps, packs licensed in writing) need the owner's separate approval before a sound of that kind is loaded. Applies to P3-12a and P3-12b.
- **Every catalog item records:** source URL, license type, license proof (link or screenshot), credit text, who added it, and when.
- **Swearing (owner, 30 Dec 2026):** no strong swearing in our own sounds in the first release; Google Play doesn't allow profanity. This replaces "sounds may swear" of 27 Dec.
- **Takedowns:** a Report button in the app plus a support email. Setting `is_active = false` in the CMS hides the item on the next catalog refresh. Each request is logged, with a 72-hour response target.
- **User imports:** stay on the user's phone and need no moderation, unless the user shares a sound, a template or a sticker, or posts a meme.
- **Community sounds, templates, stickers and posts of the meme hub are the only user content others can see** (owner, 27 Dec 2026, L-22, L-27 and L-33, and 30 Dec 2026, L-73; replaces "no community feed in v1"). Nothing shows before the owner approves it, every sound, template and sticker has Report and can be hidden on the phone (L-71), and the owner can switch each one off without an app update. All of them are off in the first release (owner, 30 Dec 2026). The sharing statements are in `docs/ux/specs/L-22-community-sounds.md`, `docs/ux/specs/L-23-fast-memes.md` (L-27) and `docs/ux/specs/L-29-stickers-that-move.md` (L-33); they go on the legal check.
- **Posts of the meme hub (L-73):** a report for nudity, a child or "this is me" hides the post for everyone at once, any other report after three people; the owner then decides. The user can hide a post and block its maker. Three refused posts stop a person for 30 days. The person can delete one post or everything.
- **Comments in the meme hub (L-74):** the same reports, hiding and blocking as posts. Written comments wait for the owner, and links, @names, email addresses and phone numbers are refused. The maker of a meme can delete comments under it; the writer can delete their own.
- **Fonts and stickers:** fonts must be OFL or licensed for app embedding; stickers follow the same rule as sounds.

This isn't legal advice. A one-hour review with an IP lawyer before launch is recommended.

## Platform, performance and quality

**Smooth editing (owner, 1 Jan 2027).** A creator can scrub to a moment, place a meme sound and save with the timing they saw. Prefer shared Compose on Android and iOS whenever it delivers equivalent results. A specific iOS interaction can use Swift, and a measured compute bottleneck can justify Rust. Compare simpler options on the same device, include integration costs and preserve one shared project model. The [execution plan](pm/proposals/2027-01-01-smooth-editing.md) defines how to make that decision and how to fall back.

Android 10 and up ships first. iOS 17 and up follows from the same codebase; iOS 17 is the floor because photo background removal needs it. **iOS ships for iPhone only, in portrait** (iPad runs the iPhone app in compatibility mode; scope decision taken as recommended under the owner's 17 Dec standing instruction, P7 iOS adaptations note).

| Target | Value |
| --- | --- |
| Cold start to Home | under 1.5 s |
| Open an editor | under 1 s |
| Preview playback, 1080p, 6 tracks | 30 fps minimum; 60 fps where the phone allows |
| Scrub response | under 100 ms per frame update |
| Export, 60 s at 1080p30 | 60 s or less (about real time) |
| Memory leaks | none in the editors or export (LeakCanary on Android debug builds; Xcode Instruments Leaks on iOS) |
| Crash-free users | 99.5% or more |
| Download size | under 50 MB (ML models downloaded on demand) |

- **Where it's measured:** no named reference phone (owner, 8 Oct 2026). The bar is no visible lag and no memory leaks on Android and iOS; the numbers above are the yardstick, measured on the owner's own phone with a release-type build. LeakCanary is a debug-only tool, not a test. Older phones still run every feature, just slower.
- **Stack:** Kotlin Multiplatform; Compose Multiplatform for shared UI; native video engines (Media3 on Android, AVFoundation on iOS); no FFmpeg.
- **Offline:** everything except catalog browsing and downloads works offline.
- **Accessibility:** touch targets of 48 dp or more, WCAG AA contrast, screen-reader labels on every tool.
- **Languages at launch:** English, Indonesian, Spanish, Portuguese, Hindi. Dark theme only.

## Metrics and analytics

The north-star metric is **DAU, with a target of 5,000 by month 3 after the Android launch**, measured in Firebase Analytics. Supporting targets: exports per DAU of 1.5 or more, day-1 retention of 35%, day-7 retention of 15%, and 99.5% crash-free users. These targets are starting assumptions to revisit after the first month of data.

**The number to steer by is people who export two or more memes in a week** (owner, 30 Dec 2026), because repeat making carries both the product and the ads. First guess: 25% of a week's users; the closed test replaces it. If fewer than 10% of the first week's users export again in week four, ask them why before building more.

| Event | Fires when | Parameters |
| --- | --- | --- |
| `onboarding_complete` | Language and region confirmed: the first confirm of the Region sheet at first launch (P3-11, owner 11 Nov 2026) | language, region |
| `project_create` | A project starts | editor (video, photo), source (blank, template, gallery, copy, web, chat, thumbnail); `gallery` for picked media, `chat` for a chat story without a video (L-39), `thumbnail` for a video's thumbnail opened in the photo editor (L-42), `copy` for Another like this (L-26), `web` for a picture taken from the picture search (L-35), `blank` only for the photo editor's blank layout. Duplicating a draft doesn't fire it (PM, 20 Oct 2026); template_id (the catalog id) when source is template (P4-05, PM 18 Nov 2026) |
| `template_open` | A template opens (a card tap opens the Template screen, P4-05) | template\_id, type (`video_preset`, `video_overlay`, `video_cutout`, `photo_format`, `photo_template`) |
| `sound_preview` | A sound plays in the library | sound\_id (the constant `my_sound` for an imported sound), tab (`trending`, `local`, `global`, `favorites`, `recent`, `my_sounds`, `community`, `search`, `home`) |
| `sound_add` | A sound lands on a timeline | sound\_id (the constant `my_sound` for an imported sound), tab (same values as `sound_preview`; `home` from P3-14's Home row), editor |
| `tool_use` | A tool is applied | editor, tool; font (font id: anton, poppins, baloo2, kalam, rozha, and since L-44 comic, bangers, titan, brush, pacifico, courier, pixel, creepster, pirata) when tool is add_text or text_font; filter (filter id) when tool is filter (P2-04, owner's delegation 2 Nov 2026); tool `moment` is a meme moment that landed, value = its id (`boom`, `wait_what`, `so_sad`, `too_cool`, `awkward`, `wrong`, `fail`, `funny`; L-31); `replay` (L-37); `talk` with value `voice`, `sound`, `video` or `none` (L-38); `chat` with value = the number of messages, never their words (L-39); `countdown` with value = the number of clips (L-40); `body_effect` with value = the effect's id (none in a photo) and `body_effect_off` (L-54); `copy_look` with value = what went along: `color`, `frame`, `animation`, joined by `_` (L-50); `reframe` with value `face` or `square` when a clip fills the frame and follows someone, never where it is (L-51); `tap_words` with value = the number of words, 0 when they are all removed (L-41, or `voice_lines` / `voice_words` when Memix put them on the voice, L-67); `thumbnail` with value `frame` or `photo` when a finished video's thumbnail is saved to the gallery (L-42), never its title; `censor_blur`, `censor_pixelate` and `censor_bar` also when a clip's square is added (value `face` or `square`) or its look changes (L-46), never where it is; `add_reaction` with value `video` or `photo` and `react_layout` with value `top`, `bottom`, `left`, `right`, `corner` or `circle` (L-36); tools `effect_spot` and `follow` are a picked spot, value = `face`, `square` or, for an effect, `whole` (L-30); tool `make_video` is sent by the photo editor when Make it a video meme starts (P2-10, PM 9 Nov 2026; other tool ids live in `EditorTool` and `docs/pm/decision-log.md`, for example `delete_sticker`, `make_pack`, `add_to_whatsapp`, `add_cell_photo`, `censor_*`, `format_*`; the full list is in `docs/qa/phase-5/analytics-audit.md`, PM 13 Dec 2026); `move` and `trim` in the video editor with value = what was moved: `sound` (a meme sound), `clip`, `overlay`, `text`, `sticker`, `audio` or `effect` (P6-16); value when tool is a canvas tool (owner, 21 Oct 2026): `canvas_ratio` → 9:16, 1:1, 4:5, 3:4, 16:9 or custom (never the custom numbers), `canvas_fit` → fit or fill, `canvas_background` → blur, color or image (never the color itself or anything about the picture; Remove sends `color`; `image` comes with P2-12, PM clarification 27 Oct 2026); audio tools (P3-08, P3-09; PM 11 Nov 2026, owner's delegation): `voiceover` (once per take that lands), `audio_fade_in`, `audio_fade_out`, `audio_pitch`, `audio_speed`, `audio_bass`, `audio_distortion`, `audio_echo`, `audio_echo_length`, `audio_voice` with value = the preset id (17 since L-48: `chipmunk`, `helium`, `giant`, `monster`, `trailer`, `robot`, `alien`, `ghost`, `scared`, `megaphone`, `phone`, `walkie_talkie`, `old_radio`, `underwater`, `cave`, `stadium`, `choir`, and `none`), `audio_reset` (one event per Reset); video overlay tools (P4-01b, PM 17 Nov 2026, owner's delegation; `editor: "video"`, once per committed undo step, never while dragging, no `value`): `add_overlay` (once per pick that lands), `transform_overlay` (a stage gesture releases), `position_overlay` (one Position panel step), `overlay_opacity` (slider released), `overlay_order` (Bring forward or Send back); clip framing tools (P4-16, same rules): `crop_clip`, `rotate_clip`, `flip_clip` (the Crop screen's Done, once for each part that changed; an overlay's Crop uses the same ids), `clip_fill`, `clip_fit` (Fill or Fit on one clip; the Canvas panel keeps `canvas_fit`), `transform_clip` (a stage gesture on a main clip), `position_clip` (one Position step), `reset_position_clip`; text (P4-11): `text_look` with value = the look id, `text_animation` with value = the animation id or `in_none`, `out_none`, `loop_none`, `text_animation_length` (value `in` or `out`), `text_animation_speed` (value `slow`, `normal` or `fast`), `text_animation_clear`, `clip_animation` (the same panel on a clip, an overlay or a sticker, L-43; value = the animation id, `length_in`, `length_out`, `speed_slow`, `speed_normal`, `speed_fast` or `clear`); `text_align`, `text_letter_spacing`, `text_line_spacing`, `text_curve` (L-44, both editors; a slider counts once, when it is let go); stickers in video (P4-12): `add_sticker` gains value `mine`, `pack`, `file`, `gifs` (L-34) or `community` (L-33) and `pack_id` when `pack`, `replace_sticker`, `transform_sticker`, `position_sticker`, `sticker_opacity`; background removal in video (P4-13): `remove_bg`, `cutout_adjust` (value `softness`, `edge_size` or `steady`), `cutout_brush`, `clear_cutout`; shortcuts (P4-14): `sound_zoom`, `quick_caption` (value `both`, `top` or `bottom`, plus font), `beat_marker` (value `tap` or `paused`, plus count), `beat_remove`, `beat_clear` (PM 18 Nov 2026, owner's delegation), `beat_find` (L-45; value `found` with `count`, or `none`), `beat_fewer` (L-45); green screen (P4-04): `green_screen` (keying turned on, a swatch or pick, a slider release), `green_screen_off`; keyframes (P4-02b): `keyframe_add`, `keyframe_remove`, `keyframe_move`, `keyframe_easing`, `keyframe_clear`; masks and blend (P4-03): `mask` with value = `none`, `rectangle`, `circle`, `linear`, `mirror`, `heart`, `star`, `triangle`, `diamond`, `hexagon` or `burst`, `mask_adjust`, `blend` with value = the mode id (PM 17 Nov 2026, owner's delegation; the key color is never sent); effects (P4-06): `effect_add` and `effect_change` with value = the effect id, `effect_intensity`, `effect_delete`; transitions (P4-08): `transition` with value = the transition id, `transition_remove`, `transition_duration`; speed (P4-09): `speed` with value = the rounded multiplier, `speed_sound` with value `keep` or `mute`, `speed_curve` with value = the preset id or `custom`, `speed_reset`; `reverse` with value `on` or `off`, `freeze_frame` (P4-10; PM 17 Nov 2026, owner's delegation); the color tools send one event per tool that changed (`adjust_<tool>`, `color_mix`, `color_curve`, `color_wheels`) and Auto sends only `adjust_auto`; the user's own look is logged as filter `imported`, never its name (L-19 to L-21); `auto_cut` with value = `<pace>_<transition id or none>`, once more for every other choice in its panel (L-52); `clean_up_sound` with value `noise`, `loudness`, `voice`, `music`, `everything` (L-61) or `every` (every part of the recording got the setting), never what was heard (L-53); `erase_object` on Apply, never what was erased (L-16); `auto_captions`, value the language tag and `lines` or `words` (`id-ID_lines`) or `remove`, never what was said (L-56); `translate_captions`, value the two languages and `under` or `instead` (`id_en_under`) or `remove`, never the words (L-63); `read_aloud`, value the language and `one` or `all` (`id-ID_one`), never the words (L-57); the blend id when tool is blend (P4-03a); in the photo editor `effect_add` with value = the effect id, `effect_intensity`, `effect_spot` and `effect_delete` (L-62); `steady` with value `light`, `medium`, `strong` or `off` (L-58); `eye_contact` with value `on`, `off`, `sideways` or `up` (L-68); `make_hd` on Apply (L-69); `smooth_slow` with value `on` or `off` (L-59); photo editor `face` with value = the ready-made face, `none`, the slider or `reset` (L-60); photo editor `light` with value = the ready-made light, `none`, `strength`, `dark`, `color`, `move` or `reach` (L-66); `short_clips` with value = how long they should be (`15s`, `30s`, `60s`) and count = the drafts made (L-65); `camera` with value `clip` when a clip of Memix's own camera goes into an open project (L-64) |
| `bg_remove` | Background removal finishes | editor (photo or video), success, duration\_ms; for video only, on failure, reason (`cancelled`, `no_person`, `unavailable`, `offline`, `memory`, `storage`, `thermal`); for video clip\_s (whole seconds of source; PM 18 Nov 2026, P4-13) |
| `save_sticker` | A photo cut-out is saved to My stickers (P2-07, PM 5 Nov 2026; added to this table 13 Dec 2026) | editor |
| `export_start` | The user starts an export (Export video in the export sheet, PM 20 Oct 2026) | editor, format, resolution, fps, length\_s; for a photo: editor, format (png, jpg), resolution (shorter side), action (save, copy), quality (jpg only) (P2-08, delegation 5 Nov 2026); a photo GIF (P4-12b, PM 18 Nov 2026): editor photo, format `gif`, resolution (480 or 720), length\_s |
| `export_complete` | The file is saved | editor, format, time\_ms, size\_mb (a photo GIF, P4-12b: format `gif`, resolution 480 or 720, length\_s); since P6-16 also source (as in `project_create`, or `draft` when the meme wasn't started since the app opened), sounds (how many meme sounds; video only) and edit\_s (seconds from its start to this export, rounded up to 30, 60, 120, 300, 600, 1800, 3600, or `over_3600`; not for `draft`) |
| `sticker_import` | A sticker file import ends (P4-12a, PM 18 Nov 2026) | success, format (`gif`, `webp`, `png`), reason on failure (`unsupported`, `too_big`, `too_long`, `unreadable`, `storage`); never a file name or path |
| `export_fail` | Export errors | editor, error\_code |
| `export_cancel` | The user cancels a running export (owner, 21 Oct 2026) | editor, progress (percent done, 0–100) |
| `watermark_removed` | A rewarded ad completes | editor |
| `share_target` | A share target opens with the file (logged only when the launch works; P5-05, PM 15 Dec 2026) | target (`tiktok`, `instagram`, `whatsapp`, `youtube_shorts`, `gallery`, `more`; the sticker pack screen sends `whatsapp`) |
| `sound_report` | A sound is reported (once, on a successful insert) | sound\_id, reason (`rights`, `offensive`, `broken`, `other`; never the note) (PM, 11 Nov 2026) |
| `region_change` | The Region sheet is saved with a different language or region after first launch (P3-11, PM 11 Nov 2026, owner's delegation); not for opening it | language, region |
| `sound_import` | An import from My sounds finishes (P3-07, PM 11 Nov 2026, owner's delegation) | source (`file`, `video`), success, reason (failure only: `unsupported`, `no_audio`, `too_long`, `unreadable`, `denied`, `storage`); never a file name, path, length or size |
| `sound_submit` | The server took a sound the user offered to the community (L-22, 27 Dec 2026) | picture (`title`, `photo`, `drawing`); never the name, the sound or the picture |
| `template_search` | A template search completes, after the 300 ms pause and for two characters or more (L-28, 27 Dec 2026) | results (count), offline; never the query text |
| `template_web_search` | The picture search is opened (L-28, L-35) | results (how many templates Memix had for the words); never the query text |
| `template_submit` | The server took a meme the user offered as a template (L-27, 27 Dec 2026) | editor (video, photo); never the name, the words or the picture |
| `hub_open`, `hub_post_view`, `hub_version_start`, `hub_answer_start`, `hub_video_play`, `hub_block` | The meme hub (L-73 to L-75, 30 Dec 2026): opened, one meme opened, a tap on Make my version or Answer with a meme, a video played, a person blocked | none; never which post, whose, or any words |
| `hub_react` | The server took a reaction (L-74; was `hub_laugh`) | kind (`laugh`, `love`, `wow`, `sad`) |
| `hub_comment` | The server took a comment (L-74) | kind (`ready`, `words`); never which reply or what words |
| `hub_post_submit` | The server took a meme for the hub (L-73, L-75) | kind (`photo`, `video`), from (`version`, `answer`, `none`) |
| `hub_report` | A post or comment is reported (L-73, L-74), or somebody's username or photo (L-77) | reason (`sexual`, `child`, `me`, `hate`, `rights`, `other`; `profile` for a person), what (`post`, `comment`, `person`) |
| `hub_profile_save` | The server took a username, with a new photo or without (L-77) | photo (`new`, `none`); never the username |
| `template_report` | A template is reported (once, on a successful insert; L-27) | template\_id, reason (`rights`, `offensive`, `broken`, `other`) |
| `sticker_submit` | The server took a sticker the user offered to the community (L-33, 27 Dec 2026) | format (`gif`, `webp`, `png`); never the name or the picture |
| `sticker_report` | An online sticker is reported (once, when the server took it; L-33, L-34) | shelf (`community`: to us, `gifs`: to KLIPY), sticker\_id, reason (`rights`, `offensive`, `broken`, `other`) |
| `sound_search` | A sound search completes, after the 300 ms pause and for two characters or more | results (count), offline (true when it searched saved sounds only); never the query text (PM, 11 Nov 2026) |

Events carry no personal data, and analytics follow the user's consent choice (P5-04, owner decision 3A applied 12 Dec 2026): outside the EEA, UK and Switzerland they are on by default and the About sheet's switch turns them off; inside those regions they start only after consent (TCF purposes 1, 8 and 10); a US-state privacy message follows the switch; nothing is queued before the answer, and `onboarding_complete` is held until collection is on and dropped on a decline.

## Legal, store compliance and listing

The store title becomes **"Memix: Meme Video & Photo" (25 characters)**. "Memix - Meme Video & Photo Editor" is 33 characters, and both stores cap titles at 30; Apple also cuts titles at about 26 in search results ([AppTweak](https://apptweak.com/en/aso-blog/app-name-guidelines-and-best-practices)).

| Item | Decision |
| --- | --- |
| Store title | Memix: Meme Video & Photo |
| Short description / iOS subtitle | Meme editor with meme sounds (28 characters) |
| Name check | "Memix" was used by an earlier meme app from IRL. Search WIPO Global Brand Database and the local trademark office before announcing; buy the domain |
| Privacy policy and support | Hosted on the app's domain, linked from both stores and the app |
| AdMob | Publish app-ads.txt on the same domain |
| Play Console | Target audience 16 and older (groups 16 to 17, 18 and over), "contains ads", Data safety form (advertising ID, analytics, crash data), content rating questionnaire |
| Play testing gate | The developer account is personal (owner, 8 Oct 2026), so Google's closed test applies before production access: currently at least 12 testers opted in for 14 days in a row, then an application that Google reviews ([Google Play help](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en-GB); re-check when P5-08 starts). Ticket P5-08 starts it around 25 Jan 2027 with 15–20 testers the owner recruits. Internal testing is still used. (Corrects the 7 Oct entry, which said the rule didn't apply.) |
| Consent | Google UMP for EEA, UK and Switzerland; Apple's tracking prompt (ATT) on iOS later |
| Credits screen | Open-source licenses, font licenses, sound credits |

Store listings are localized in all five launch languages; the brand name stays untranslated.

## Release plan

Android launches around **7 March 2027** and iOS around **2 May 2027**, if the full v1 scope holds. On 29 December 2026 the owner accepted a later launch to add CapCut's tools (L-43 to L-70), so both dates move; new ones are set once the phone checks have started.

| Phase | Weeks | Dates | Scope |
| --- | --- | --- | --- |
| P0 | 1 | Oct 12 – Oct 18, 2026 | Foundation |
| P1 | 2–5 | Oct 19 – Nov 15 | Core + video editor (first internal build) |
| P2 | 6–8 | Nov 16 – Dec 6 | Photo editor + photo background removal |
| P3 | 9–11 | Dec 7 – Dec 27 | Sounds and audio |
| P4 | 12–17 | Dec 28 – Feb 7, 2027 | Pro video tools + video background removal |
| P5 | 18–19 | Feb 8 – Feb 21 | Ads, analytics, sharing, languages |
| P6 | 20–21 | Feb 22 – Mar 7 | Android QA and release → **Android launch ≈ Mar 7, 2027** |
| P7 | 22–29 | Mar 8 – May 2 | iOS → **iOS launch ≈ May 2, 2027** |

Each phase ends with a build in internal testing and a manual QA pass, so problems surface early. The owner sets up Play signing and the Play Console and builds, signs and uploads each internal-testing build by hand; no signing key or Play credential goes into the repo or CI, and nothing uploads from CI (owner, 21 Oct 2026). Until the owner's first upload, phases close without it and QA uses debug builds. What each phase delivers:

- **0 · Foundation (1 week):** KMP project, CI, design system in Compose, Supabase set up. Media storage moved (8 Oct 2026): Supabase Storage in phase 3, Cloudflare R2 before launch.
- **1 · Core + video editor (4 weeks):** project model, timeline, Android engine preview and export, meme sounds on the timeline, text, watermark. First internal test build.
- **2 · Photo editor (3 weeks):** meme formats, image tools, layers, photo background removal, PNG / JPG / GIF / WhatsApp stickers, Make it a video meme.
- **3 · Sounds and audio (3 weeks):** full library with search, tabs, favorites, offline pack and imports; voiceover; audio effects.
- **4 · Pro video tools (6 weeks):** overlays, keyframes, masks, blend modes, green screen and templates, transitions, effects, filters, text animation, speed curves, video background removal. The late-December holidays fall here.
- **5 · Ads, analytics, sharing, languages (2 weeks).** The closed test for production access (P5-08) starts around 25 Jan 2027, during phase 4, and production access must be granted before phase 6's rollout.
- **6 · Android QA and release (2 weeks):** device testing, store listing, production rollout.
- **7 · iOS (8 weeks):** AVFoundation engine, iOS platform pieces, TestFlight, App Review.

## Not in v1, risks and decisions

**Not in v1:** accounts and login (except a Google sign-in before posting to the hub or sharing a template, L-76), pages about a person, followers and messages (the meme hub has reactions and checked comments, L-74, and a username with a photo, L-77), cloud rendering, subscriptions and purchases, AI generation, desktop and web, tablet-optimized layouts, and background removal of non-people subjects in video.

**In since 29 Dec 2026 (owner: every CapCut tool that can run on the phone; the launch may move):** find the beat, auto-captions, read aloud, camera with teleprompter and the rest of L-43 to L-70 in `docs/TICKETS.md`. Captions and read aloud ship only for the languages where they work, and read aloud only where its terms are clear (Android with Google's voices; iPhone waits for Apple). AI generation through a paid server stays out (owner, 30 Dec 2026, option A of `docs/pm/proposals/2026-12-29-paid-ai-tools.md`).

| Risk | Impact | Mitigation |
| --- | --- | --- |
| Full scope for one developer | Dates slip | Every phase ships to internal testing; a cut list is ready (speed curves, blend modes, transition count) |
| Sound licensing | Muted posts, takedowns, store removal | License rule and CMS fields, takedown flow, lawyer review |
| Two native video engines | iOS later, engine bugs | One shared engine spec, reference renders compared during QA, Android first |
| Video background removal quality | Rough edges | People only in v1, refine brush, low-res preview |
| ML Kit subject segmentation is beta | API changes | Behind our own interface; a calm unavailable state with a retry, MediaPipe fallback reconsidered at P4-13 |
| Name conflict | Costly rename later | Trademark search before launch |
| File download costs | Bill grows with users | Supabase Storage while only the team downloads, Cloudflare R2 (free egress) before launch, on-device caching |
| Supabase Free limits | Backend restricted when over quota | Monitor usage, move to Pro at about 1,500 DAU |
| Closed test before production (personal Play account) | Launch slips about 3 weeks if testers drop below 12 or Google refuses the application | Recruit 15–20 testers; start around 25 Jan 2027 (P5-08) so one rerun still fits before 7 Mar; the owner's Play Console app and first manual upload before then (owner, 21 Oct 2026) |

**Open items**

- [x] Pick the launch countries for trending lists: Indonesia first (owner, 30 Dec 2026), then United States, India, Brazil, Mexico, one per app language (owner, 14 Oct 2026). The Philippines and Spain can come later as new `trending` rows, with no app change
- [ ] Trademark search for "Memix" and buy the domain
- [x] Confirm watermark position: top-left, 3% margin (owner, 8 Oct 2026)
- [ ] Verify WhatsApp sticker spec during the photo export ticket
- [ ] Book the IP lawyer review before launch

**Decision log (all decided 7 Oct 2026)**

| Decision | Choice |
| --- | --- |
| App stack | Kotlin Multiplatform, Compose Multiplatform shared UI, native video engines, no FFmpeg |
| Platform order | Android first, iOS after the Android launch |
| Editors | Two separate editors: video and photo |
| Background removal | Free in both editors |
| Accounts | None in v1 |
| Backend | Supabase (Free, then Pro at about 1,500 DAU) + Cloudflare R2 for files; Supabase dashboard as the first CMS. Revised 8 Oct: files on Supabase Storage until P6, then R2 before launch |
| Crash and analytics | Firebase Crashlytics and Analytics |
| Money | Ads only; rewarded ad removes the watermark; capped interstitial after export |
| Watermark | Small "Memix" text, no logo; top-left, 3% margin (confirmed 8 Oct) |
| Look | Dark only; neutral Adobe Spectrum grays in CapCut's layout, sky-blue accent #2BB3F3, white selection (revised 7 Oct after the first draft's yellow and pink) |
| Name | Memix |
| Goal | 5,000 DAU by month 3 after launch |
| Languages | English, Indonesian, Spanish, Portuguese, Hindi; Hindi gets an OFL Devanagari display face in Anton's place (8 Oct) |
| Testing | No automated tests; manual QA at the end of each phase by the QA agent, with device-only checks done by the owner. One exception since 30 Dec: two checks in CI (old drafts still open; edits and undo keep a draft valid; P6-15) |

How it's built: [TECHNICAL_DESIGN.md](TECHNICAL_DESIGN.md) · What to build, phase by phase: [TICKETS.md](TICKETS.md) · Look and feel: [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md)
