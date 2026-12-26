# CapCut-style interface, new features, free AI editing · 26 Dec 2026

## Question and why now
The owner asked three things: what to take from CapCut's interface, which features to add, and whether AI photo editing (background removal, "change something", Nano Banana) can be free. Nothing here is in scope until the owner picks it. Every Phase 3 to 7 ticket still waits for its device check, and Android launches about 7 Mar 2027.

Labels: **Evidence** (docs, data, our own code), **Guidance** (expert advice), **Assumption** (our reasoning, to be tested). Sizes are S, M, L as in `docs/TICKETS.md`.

**How it was read:** `ai.google.dev`, `bfl.ai`, `huggingface.co` and Google's developer pages are blocked from the cloud session, so their facts (and Cloudflare's per-image rate) come from search results, not from the pages themselves. Cloudflare's daily allowance, the MI-GAN license files and the Memix code were read directly. Reread the live terms and prices before building anything.

## 1. Free AI editing

### Nano Banana isn't free for apps, and Memix may not be allowed to use it
- **No free image output in the API.** The free tier says "Not available" for the Nano Banana models. Paid: about $0.034 (2 Lite) to $0.067 (2) per 1K image. [Pricing](https://ai.google.dev/gemini-api/docs/pricing) (Evidence)
- **18+ only.** The terms bar apps "directed towards or likely to be accessed by" people under 18. Memix's audience is 13+ (PRD). [Terms](https://ai.google.dev/gemini-api/terms) (Evidence)
- A user's own free key doesn't help: the same two rules apply. (Assumption)
- A key inside the app can be pulled out and used by anyone, so any cloud AI needs a small server in between. (Guidance)

### Cloud services compared

| Service | Free | After that | Problem for Memix |
| --- | --- | --- | --- |
| Nano Banana (Gemini API) | None for images | $0.034 to $0.067 per image | 18+ rule |
| Cloudflare Workers AI, FLUX.2 klein 4B ([model](https://developers.cloudflare.com/workers-ai/models/flux-2-klein-4b/), [pricing](https://developers.cloudflare.com/workers-ai/platform/pricing/)) | 10,000 Neurons a day for the whole account: about 90 edits at 1024 x 1024 (our math) | about $0.0012 per edit | Input photo under 512 x 512. The [FLUX terms](https://bfl.ai/legal/developer-terms-of-service) ban photos of people under 18, or of anyone without their consent |
| [Hugging Face](https://huggingface.co/docs/inference-providers/pricing.md) | None on the current page | Buy credits | Not free |
| remove.bg, Photoroom ([comparison](https://wetheflywheel.com/en/guides/best-free-ai-image-editing-tools/)) | Tens of images a month | Paid | Worse than what we have |

Any of these also breaks three of our own rules (no uploads of user media, no cloud rendering, principle 6 "On the phone"), changes the Play Data safety form, and needs an in-app way to report bad results ([Play AI policy](https://support.google.com/googleplay/android-developer/answer/14094294?hl=en)).

### On the phone: free, no key, no upload

| Feature | How | Status |
| --- | --- | --- |
| Background removal: people, pets, objects in photos; people in video | ML Kit, MediaPipe, Apple Vision | **Already built** |
| **Object eraser:** paint over a thing and it disappears | [MI-GAN](https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT): 16 MB, about 6 ms on a Pixel 8a by its own card. [Code](https://github.com/Picsart-AI-Research/MI-GAN/blob/main/LICENSE) and [weights](https://github.com/Picsart-AI-Research/MI-GAN/blob/main/LICENSE-WEIGHTS) are both MIT | Best new pick |
| **Funny faces:** big eyes, big mouth, bulge | [MediaPipe Face Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker), in the library we already ship | Good second |
| **Tap to cut out** one object | [MediaPipe Interactive Segmenter](https://developers.google.com/edge/mediapipe/solutions/vision/interactive_segmenter), 32 MB, 0.2 s on a Pixel 10 | Later |
| Anime or cartoon filter | AnimeGAN is [non-commercial](https://github.com/TachibanaYoshino/AnimeGANv3) | Skip |

Eraser limits: it works at 512 px, so a large erased area looks soft. It was trained on Places2, a dataset offered for research use; the authors still release the weights as MIT. The bigger model, LaMa, has the same question [open and unanswered](https://github.com/advimman/lama/issues/376), so skip it. Real AI "change this into that" can't run well on normal phones today (Assumption).

## 2. CapCut interface

**Memix already has the CapCut skeleton** (Evidence, code and specs): centered playhead, thumbnails on the main track, original-sound switch at its head, Add media at its end, a tool bar that switches when a clip is selected, effect tiles that show the user's own frame.

**What's different:**

| Gap | Evidence | Change | Size |
| --- | --- | --- | --- |
| A video clip's tool bar has up to **19 tools**; about 4.5 fit on a 360 dp screen | `EditorToolBar.kt`, P1-06 spec | Group them, 19 down to 13: **Frame** (Crop, Fill or Fit, Position), **Cut out** (Remove BG, Green screen, Mask), **Speed** (Speed, Freeze, Reverse). Costs one more tap for those nine | M |
| No full-screen preview | No spec or code for it | A button in the transport row that hides the tools and timeline | S |
| Every lane always shows, up to 7 kinds stacked | P1-05 spec | Fold text, sticker and effect lanes into one thin row until tapped, as CapCut does (Assumption: product knowledge) | M |

**Don't copy:** CapCut's look, paid tools shown inside the editor, and tools that move. In one analysis about 26% of its substantial negative Play reviews are about features locked behind Pro ([Unstar](https://unstar.app/blog/capcut-everything-is-pro-now-cant-export-reviews-2026)); a small Indonesian study rates it well for efficiency and ease of learning ([study](https://www.researchgate.net/publication/393498698_Evaluasi_Usability_Aplikasi_CapCut_Mobile_Menggunakan_Metode_Nielsen's_Usability_Attributes_NAU)). "Everything free, nothing locked" is our best answer to CapCut, so say it on the store page. No official source describes CapCut's phone layout; a 30-minute side-by-side on the owner's phone would settle the assumptions.

## 3. Features, ranked

| # | Feature | Why | Watch out | Size |
| --- | --- | --- | --- | --- |
| 1 | **Share to Memix:** send a photo or video from the gallery or WhatsApp straight into the editor | Memes start from something you received. Today Memix isn't in the phone's share list (Evidence: manifest) | Copy the file in, check its type | S |
| 2 | **Trending templates on Home** (L-03) | Already in the PRD; no ticket builds it | Needs licensed templates (P4-15b) | S |
| 3 | **Object eraser** in the photo editor | Free AI people understand at once; reuses the cut-out brush | 16 MB download on first use | M |
| 4 | **Find the beat** automatically | [Edits added beat markers](https://hypebeast.com/2026/6/instagram-edits-app-adds-beat-markers-and-ai-tools) in June 2026. We have manual ones; this fills them in | "Beat-sync" is outside v1 in the PRD | M |
| 5 | **Funny faces** | Very meme, no upload | Video needs a speed check on the phone | M |
| 6 | **Auto captions** | [Edits has them in 15 languages](https://www.socialmediatoday.com/news/edits-app-gets-auto-translated-bilingual-captions/824421/) | See below | L |
| 7 | **Read my text aloud** | The robot voice is a staple of [brainrot memes](https://www.capcut.com/resource/brainrot-meme) | May system voices be used in shared videos? Not confirmed. Outside v1 | M |
| 8 | **Save my own template** | Repeat makers | Only worth it once people return | M |

**Auto captions aren't ready for our languages.** Google's free [on-device speech tool](https://developers.google.com/ml-kit/genai/speech-recognition/android) needs Android 12, lists Hindi, Spanish and Portuguese as beta and doesn't list Indonesian, our first market. Whisper gets about 1 word in 3 wrong in Indonesian and is unusable in Hindi at the size that fits a phone (base, 142 MB); the next size up is 466 MB ([paper, Fleurs table](https://arxiv.org/html/2212.04356)).

**Skip:** face swap (consent and abuse), AI image generation (section 1), community feed (needs moderation).

## Recommendations
- **Before launch, only after the device checks pass:** Share to Memix, trending templates, full-screen preview, grouped clip tools. The tool bar is cheapest to change before people learn it.
- **First update after launch:** object eraser, then find the beat and funny faces.
- **Later:** auto captions, read aloud, own templates, folded lanes.

These are scope changes: the product manager writes the tickets once the owner answers.

## Decisions for the owner

**1. AI editing**
Problem: Nano Banana costs money for every image and its terms don't fit a 13+ app.
- **A. On the phone only (recommended):** object eraser first, funny faces next. Free forever, private, no key. Can't invent new things in a picture.
- **B. Cloudflare "change something":** about 90 free edits a day for all users together, then about $1.20 per 1,000. Needs a server, a consent screen, a report button, a change to our "no uploads" rule, and the photo-consent terms are hard to meet with memes.
- **C. Nano Banana:** best quality, about $34 to $67 per 1,000 images. Needs an 18+ app.

**2. New features**
Problem: many good ideas, about ten weeks to launch, and the device checks aren't done.
- **A. Two small ones before launch (Share to Memix, trending templates), the rest after (recommended).**
- **B. Add the object eraser before launch too:** a stronger store page, more risk to the date.
- **C. Nothing new before launch.**

**3. Interface**
Problem: the clip tool bar is long and there's no full-screen preview.
- **A. Group the clip tools and add full-screen preview, keep our own look (recommended).**
- **B. Copy CapCut's look closely:** familiar, but it undoes the approved design system and looks like a clone.
- **C. Leave it until real users complain.**
