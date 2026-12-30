# CapCut's photo and video tools, compared with Memix

> **Decided by the owner, 29 Dec 2026:** build all of it ("i have no problem about delay launch, so all three or all features on capcut we should have it"). That is option B below and more: steps 1 to 3 (L-43 to L-63, with L-16, L-17 and P4-03a), then a step 4 with the tools this note leaves out but that can still run on the phone (L-64 to L-68). What needs a paid server or an account is a separate decision, because it changes "free, on the phone, no upload".

29 December 2026. Owner: "research about all features in capcut, we have to provide all features of editing photo or video capcut so we can compete them."

**Short answer.** We compared 50 groups of tools. Memix has 15 in full and 9 in a thinner form; 26 are missing. Of those 26, 18 can run free on the phone, a few of them only if a test goes well. The other 8 need a paid server or accounts, or work badly on a phone, and we recommend leaving them out.

## How sure this is

- CapCut publishes no full feature list, and its pages can't be opened from this session. This list comes from search results: CapCut's own articles and help pages, the store listings, tutorials and reviews.
- **?** in the CapCut column means no source confirmed it for the phone app: product knowledge (Assumption). Twenty minutes in the app on the owner's phone would settle those rows.
- The Memix column was read from the code on 29 Dec, commit c980fa65. Nothing built since Phase 3 has been checked on a real phone yet.

## What people use most

CapCut's own 2025 report ([newsroom](https://www.capcut.com/newsroom/revealing-the-creative-trends-on-capcut-in-2025), Evidence):

| CapCut's most used | Memix |
| --- | --- |
| Text | Yes, but thin: five caption fonts, no alignment, spacing or curve |
| Effects | Yes: 31 |
| Extract audio | Yes: from a video in My sounds, or Detach audio on a clip |
| Overlay | Yes |
| Auto captions (first of the AI tools) | **No.** Tap the words does it by hand |
| AutoCut | **No** |
| Voice filter | Yes, but few: five voices plus pitch, bass, echo, distortion |
| Text-to-speech | **No** (since 29 Dec: L-57, switched off until the voice terms are settled) |

So three of CapCut's eight most used tools are missing, and two are thin.

## Every tool

**Free on the phone?** "Yes" means no server, no account, no key. Sizes are the ticket sizes (S, M, L). **Step** is the build order below.

### Cutting and moving

| CapCut | Memix | Free on the phone? | Size | Step |
| --- | --- | --- | --- | --- |
| Split, trim, delete, copy, reorder, undo | Have | | | |
| Overlay: video or photo on top, several at once | Have | | | |
| Speed 0.1x to 100x, with curves ([App Store](https://apps.apple.com/us/app/capcut-photo-video-editor/id1500855883?platform=mac)) | Partly: 0.1x to 10x, with curves | Yes | S | 1 |
| Freeze, reverse | Have (reverse up to 60 s) | | | |
| Keyframes with easing ([guide](https://www.capcut.com/resource/how-to-use-ease-out-in-capcut-keyframes)) | Have | | | |
| Transitions | Partly: 20, fewer than CapCut | Yes | M | 1 |
| Clip animations: In, Out, Combo ([guide](https://www.technobezz.com/how-to-add-animations-in-capcut)) | **Missing.** Only words and stickers animate | Yes | M | 1 |
| Copy one clip's look to the others ? | Partly: filters only | Yes | S | 1 |
| Crop, rotate, flip, shape of the video, blurred background | Have | | | |
| Auto reframe: keeps the person in the picture. **Paid only** ([CapCut help](https://www.capcut.com/help/why-do-i-have-to-pay-for-auto-reframe)) | **Missing** | Yes: our face finder and follow tool do the hard part | M | 2 |
| Stabilize | **Built 29 Dec** (L-58) | Yes, our own code; needs a phone test | L | 3 |
| Smooth slow motion | **Built 29 Dec** (L-59) | Yes, our own code; needs a phone test | L | 3 |

### Picture

| CapCut | Memix | Free on the phone? | Size | Step |
| --- | --- | --- | --- | --- |
| Filters, updated weekly | Partly: 20, plus any .cube file | Yes | S | 1 |
| Adjust, color mix, curves, wheels | Have | | | |
| Effects, "hundreds" ([Google Play](https://play.google.com/store/apps/details?id=com.lemon.lvoverseas&hl=en)) | Partly: 31, plus meme moments | Yes | M | 1 |
| Body effects: glow or outline around a person ([guide](https://photography.tutsplus.com/tutorials/a-complete-guide-to-body-effects-in-capcut--cms-108858)) | **Missing** | Yes: uses our people cut-out | M | 2 |
| Green screen | Have | | | |
| Masks, with heart, star and a pen ([Filmora](https://filmora.wondershare.com/video-editing/capcut-mask.html)) | Partly: rectangle, circle, line, mirror | Yes | S | 1 |
| Blend modes (confirmed on the computer, ? on the phone) | **Built 29 Dec** (P4-03a; seven of them) | Yes | L | 3 |
| Remove background | Have: people in video, anything in photos | | | |
| Outline around a cut-out ? | **Missing** | Yes | S | 2 |
| Things that follow an object | Have, free (Pick a spot) | | | |
| Blur a face or plate that moves. **Paid**, reviews say | **Missing** in video; photos have Censor | Yes: Censor plus our follow tool | M | 1 |
| Retouch: smooth skin, reshape, makeup ([guide](https://photography.tutsplus.com/tutorials/how-to-retouch-faces-in-capcut-the-complete-guide--cms-108852)) | **Built 29 Dec** for photos, with funny faces (L-60, L-17); no makeup | Yes; videos are L-32 | L | 3 |
| Relight. **Paid**, reviews say | **Built 29 Dec** for photos (L-66) | Yes, on a built-in head shape; what the photo's own light did stays | L | Built 29 Dec |
| Eye contact ([review](https://filmora.wondershare.com/video-editor-review/capcut-eye-contact-review.html)) | **Built 29 Dec** (L-68) | Yes, for looks a little beside the camera: the iris is moved, no model needed | L | Built 29 Dec |

### Words

| CapCut | Memix | Free on the phone? | Size | Step |
| --- | --- | --- | --- | --- |
| Text styles, with curved text ([guide](https://www.capcut.com/resource/create-curved-text)) | Partly: see above | Yes | M | 1 |
| Text animations and text templates | Have: 22 animations, 10 looks | | | |
| Auto captions ([page](https://capcut.com/tools/auto-caption-app)) | **Missing** | Maybe: see "Three that need a test" | L | 2 |
| Captions in a second language | **Built** (L-63), about 7 MB more to download with the app | Yes, after auto captions (ML Kit translation) | M | 3 |
| Auto lyrics ([help](https://www.capcut.com/sv-se/help/entrance-to-auto-lyrics)) | **Built 29 Dec** with the user's own words (L-67) | Yes: the words are pasted, only their moments are found; nothing is looked up | L | Built 29 Dec |
| Text-to-speech | **Built 29 Dec, switched off** (L-57) | Yes, with the phone's own voices; the terms are the open question | M | 2 |

### Sound

| CapCut | Memix | Free on the phone? | Size | Step |
| --- | --- | --- | --- | --- |
| Sound library, own files, extract audio, voiceover, fades | Have | | | |
| Voice filters ([page](https://www.capcut.com/tools/voice-filters)) | Partly: five voices | Yes | S | 1 |
| Auto beats: marks on the beat ([guide](https://www.capcut.com/resource/music-editor-app)) | **Missing**; marks by hand only | Yes, our own code | M | 1 |
| Reduce noise, even loudness | **Missing** | Yes: [RNNoise](https://klibs.io/project/Enaium/rnnoise-kmp) or our own; license to check | M | 2 |
| Keep only the voice, or only the music ? | **Built** (L-61), 7 MB more to download with the app | Yes | L | 3 |
| Music library | Partly: meme sounds only | Needs licensed music (owner) | M | Leave out for now |

### Photos

| CapCut | Memix | Free on the phone? | Size | Step |
| --- | --- | --- | --- | --- |
| Crop, adjust, filters, text, stickers, layers, draw, blur, collage ([page](https://www.capcut.com/resource/mobile-photo-editor)) | Have, and meme formats, bubbles, deep fry | | | |
| Remove background | Have | | | |
| Object eraser ([page](https://www.capcut.com/tools/ai-photo-editing)) | **Missing** (L-16) | Yes: [16 MB, free license](https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT) | L | 2 |
| Effects on photos ([guide](https://www.capcut.com/resource/how-to-add-capcut-overlays) shows the tab in its Effects menu) | **Built 29 Dec** (L-62; 38) | Yes, redrawn for photos | M | 3 |
| Upscale, repair | **Built 29 Dec** (L-69, photos) | Yes: a small network of our own, no invented detail | L | Built 29 Dec |
| Make a photo wider with AI, AI styles | **Missing** | No: paid server | | Leave out (owner, 30 Dec; `docs/pm/proposals/2026-12-29-paid-ai-tools.md`) |

### Making it easier, and saving

| CapCut | Memix | Free on the phone? | Size | Step |
| --- | --- | --- | --- | --- |
| Templates | Have: ready, own and community | | | |
| AutoCut: pick clips, get a finished cut | **Missing** | Yes, on top of the beat finder | M | 2 |
| Long video to short clips ? | Yes, by sound (L-65) | Yes, by sound; what is said needs a server | L | Built 29 Dec |
| Camera and teleprompter ? | Yes (L-64) | Yes | L | Built 29 Dec |
| Save in 4K and 60 fps. **4K is paid** ([Vidpros](https://vidpros.com/capcut-pro-vs-free/)) | Have, free | | | |
| AI video, AI pictures, avatars, dubbing | **Missing** | No: paid server | | Leave out |
| Cloud drafts | **Another way since 29 Dec** (L-70) | A draft as one file for Drive, a chat or another phone; no account, no sync | M | Built 29 Dec |
| Teams | **Missing** | No: accounts and a server | | Leave out |

## Where Memix already wins

- **Nothing is locked.** CapCut's most repeated complaint is free tools that became paid ([Unstar](https://unstar.app/blog/capcut-everything-is-pro-now-cant-export-reviews-2026), [reviews roundup](https://checkthat.ai/brands/capcut/reviews)). CapCut's prices: $9.99 a month for Standard and $19.99 for Pro in the US, checked by the source on 3 Nov 2026 ([BIGVU](https://bigvu.tv/blog/capcut-free-vs-pro-what-2026s-restructure-gives-you/)).
- **Paid there, free here:** 4K today; after steps 1 and 2 also a blur that follows a face, and auto reframe.
- **Memes:** a sound library made for memes, meme moments, Make it talk, Chat story, Countdown, React, WhatsApp sticker packs. We found no CapCut tool made for these, but we didn't open the app to look.

## Three that need a test first

1. **Auto captions.** Better news than on 26 Dec, but still not settled.
   - From Android 13, the phone's own speech recognizer can read a sound file ([EXTRA_AUDIO_SOURCE](https://developer.android.com/reference/android/speech/RecognizerIntent)) and return a time for each word. It's free and adds nothing to the app. One project got the word times only in the last partial result ([Xlythe](https://github.com/Xlythe/CameraView/pull/232)).
   - Nobody confirms Indonesian or Hindi on the phone. Google's newer ML Kit speech tool lists Hindi as beta and is still an alpha ([ML Kit](https://developers.google.com/ml-kit/genai/speech-recognition/android)); the languages we could see didn't include Indonesian.
   - Open models that know all five languages are too big: Qwen3-ASR is about 1 GB and wants 6 GB of memory ([VocaHQ](https://github.com/VocaHQ/vocaphone/pull/354)).
   - **Test:** a small check on the owner's phone that says which of our five languages it can write down. The tool then shows only where it works; Tap the words stays for the rest.
2. **Read aloud.** The phone's voices can save to a file, but we found no Google page that allows those voices in published videos ([one blog calls it risky](https://freetts.org/tts-licensing-commercial-use-matrix)). A free voice model with all five languages exists ([Supertonic 3](https://huggingface.co/Supertone/supertonic-3)), but it's a 404 MB download and its makers stopped working on it. **Built 29 Dec (L-57), switched off. Terms read 30 Dec: `docs/ux/research/2026-12-30-voice-terms.md`.**
3. **Blend modes, steady video and smooth slow motion** depend on how fast a real phone is. They can't be judged on this computer.

## Build order

**Step 1: what people notice in the first five minutes** (8 tickets)

| Ticket | What |
| --- | --- |
| L-43 | Clip animations: In, Out and Combo for clips and overlays |
| L-44 | More for words: more fonts, alignment, spacing, curve, glow |
| L-45 | Find the beat: marks on the music by itself, and clips that snap to them |
| L-46 | Blur that follows a face, a plate or anything else in a video |
| L-47 | More effects, transitions and filters |
| L-48 | More voices |
| L-49 | Heart, star and other masks; speed up to 100x |
| L-50 | Copy a look to other clips |

**Step 2: CapCut's paid and AI tools, free** (8 tickets): auto reframe, AutoCut, object eraser (L-16), clean up sound, body effects, outline around a cut-out, auto captions and read aloud (both after their test).

**Step 3: heavy tools, one at a time after a phone test** (7 tickets): steady video, smooth slow motion, blend modes, retouch with funny faces (L-17), voice or music only, effects on photos, captions in a second language.

**Leave out:** everything that needs a paid server or accounts (AI pictures and video, avatars, dubbing, widening, cloud, teams). These break "free, on the phone, no upload". (Relight, eye contact, auto lyrics, long video to shorts, camera and teleprompter stood here too, because they were expected to work badly on a phone; the owner wanted them, and they were built on 29 Dec as L-64 to L-68.)

## Decision for the owner

**Problem.** Memix lacks tools CapCut users expect. Launch is 7 March, and nothing built since Phase 3 has been checked on a real phone.

| Option | Gives | Costs |
| --- | --- | --- |
| **A. Steps 1 and 2 before launch, step 3 after (recommended)** | CapCut's eight most used tools (captions and read aloud only if their tests pass), plus several of its paid ones for free | 16 tickets. Phone checks must run alongside, or problems pile up |
| B. All three steps before launch | Nearly everything CapCut does without a server | 23 tickets; the last 7 are the riskiest and could move the launch |
| C. A plus AI pictures through a paid server | AI making too | Money for every picture, user photos leave the phone, 18+ rules on Google's version (research 26 Dec) |

A means three things leave the PRD's "Not in v1" list: auto-captions, text-to-speech and beat-sync. The first two only if their test passes. L-16 moves from after launch to before.

**The biggest risk isn't a missing tool.** CapCut's tools work on the phones people own. Ours are checked by building, by drawing the screens on a computer and by reading the code. One hour with the app on a real phone is worth more than any ticket above.
