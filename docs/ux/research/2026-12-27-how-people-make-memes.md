# How people make memes, and how Memix can make it faster · 27 Dec 2026

## Question and why now
The owner asked: how do people make memes, which features make that easier, and what can Memix add that others don't? Nothing here is in scope until the owner picks it. Android launches about 7 Mar 2027, and the phone checks of everything built since Phase 1 are still open.

Labels: **Evidence** (data, studies, our own app), **Guidance** (expert advice), **Assumption** (our reasoning, to be tested). Sizes are S, M, L as in `docs/TICKETS.md`.

**How it was read:** study pages (`arxiv.org`) are blocked from the cloud session, so their results come from search excerpts, not from the papers. Many meme "statistics" online come from marketing blogs without a source; those are marked weak or left out. Our own app was measured directly. No real user was asked.

![Concept](2026-12-27-fast-meme-concept.png)

## 1. How a meme is made

| Step | What people do | Where time is lost | Memix today |
| --- | --- | --- | --- |
| 1. Trigger | See something funny, receive a photo, or see a format others use | Getting the photo into an app | Good: Share to Memix (L-13) |
| 2. Idea | Fit their own situation into a known format | The words | **Nothing helps** |
| 3. Look | Caption on the photo, white bar, side by side | Finding the format, resizing text | Good tools, **too many taps** |
| 4. Sound (video) | Put a sound on the exact moment | Nudging it until the hit is on time | **The hit often lands late** |
| 5. Post | Send to a chat, or post | Watermark, ads, a paywall at export | Good: no ads while editing, one ad removes the mark |
| 6. Again | The same joke with a new photo, or the next post | Building the look again | **Duplicate a draft and rebuild** |

## 2. What we found

**People adapt formats more than they invent**
- A 2026 study labelled 6.6 million Reddit memes with only 6,584 templates; the wording of a long-lived template hardly changes over ten years ([MemesOverTime](https://aclanthology.org/2026.findings-emnlp.2082/)). (Evidence, abstract only)
- Fixed openers such as "POV", "When you" and "Nobody: / Me:" are taught as [fill-in-the-blank captions](https://relatably.com/guides/meme-caption-ideas). (Guidance, English only)
- One guide says 67% of new Imgflip memes in 2025 had the caption above the picture ([hakaru.io](https://hakaru.io/guides/meme-generator-guide)). (Weak: not found on Imgflip itself)

**Help with words lowers the effort, but doesn't make the joke better**
- In a [study at IUI 2025](https://arxiv.org/abs/2501.11433v2), people with an AI helper made more caption ideas and reported less effort. Their memes weren't rated better, and the [funniest ones were made by people alone](https://techxplore.com/news/2025-06-ai-churns-funnier-memes-people.html). (Evidence, small)
- So a light push is worth building, an AI joke writer isn't. AI writers are also cloud services, with the 18+ and cost problems of `2026-12-26-capcut-interface-features-free-ai.md`.

**Short text travels further**
- Image memes with long text were re-shared less in a [study of 100 memes](https://www.researchgate.net/publication/351150698_Dissecting_the_Meme_Magic_Understanding_Indicators_of_Virality_in_Image_Memes) from one forum. (Evidence, narrow)

**Sound: the loud part has to hit the moment**
- "Line up the loudest point, not the start of the sound file. Many sounds start with a short silence or a rise" ([editing guide](https://vidova.ai/blog/add-memes-and-sound-effects-to-a-video)). The same guide pairs each sound with a picture change: a boom with a zoom. (Guidance)
- **We measured our 10 starter sounds** (first moment at half of full loudness). Memix puts the *start* of the file at the playhead, and Sound + zoom starts its zoom there too. Half of them hit 0.3 s or more late. (Evidence)

| Sound | Late by | Sound | Late by |
| --- | --- | --- | --- |
| Drum roll | 3.82 s | Crickets | 0.20 s |
| Sitcom laugh | 0.81 s | Cartoon fall | 0.12 s |
| Record scratch | 0.64 s | Boing | 0.05 s |
| Deep boom | 0.61 s | Whoosh | 0.04 s |
| Sad trombone | 0.33 s | Wrong buzzer | 0 s |

**What people complain about in other meme apps** ([Meme Generator](https://play.google.com/store/apps/details?id=com.zombodroid.MemeGenerator&hl=en_US), [Meme Maker](https://apps.apple.com/us/app/meme-maker-memes-creator/id1619971765?see-all=reviews&platform=ipad), [Mematic](https://justuseapp.com/en/app/491076730/mematic-the-meme-maker/reviews), [CapCut](https://unstar.app/blog/capcut-everything-is-pro-now-cant-export-reviews-2026)) (Evidence, single reviews)
- Ads: a 40-second ad round before every export; ads that cover the text while typing.
- Text: resizing is "a nightmare".
- Paywall: CapCut asks for Pro at export, after the work is done.
- Memix's rules already answer the ads and the paywall. Say it on the store page.

**Who makes memes** isn't well known: small student surveys say 15% to 60% make their own. No good number exists for our five countries. (Evidence, weak)

## 3. Where Memix is slow (our own specs, counted)

| Job | Taps now | With the concept |
| --- | --- | --- |
| Photo, top and bottom text (Formats) | 9 | **5** |
| Photo, top and bottom text (plain Text tool) | 7 | **5** |
| Photo, white caption bar | 7 | **4** |
| Sound with the hit on the moment | 2, then drag | **2** |

Counted from Home until the words are on the picture (`P2-02`), and from the timeline (`P1-06`). The video editor already types top and bottom in one go (P4-14); the photo editor doesn't.

**The bigger gap is content, not features.** The repo holds 10 real sounds and only test templates. The plan is 500 sounds, 40 video and 60 photo templates by launch. An empty Templates tab makes every meme slow.

## 4. The concept: from photo to meme in five taps

1. **Start with a look.** After picking a photo, a row under it shows the photo in each format: Classic, Caption bar, Poster, Bubble, Panels. A tap opens typing at once, and Next goes to the second text. Closing the row leaves the plain editor. It reuses Formats and the video editor's two-step typing. **M**
2. **Caption starters.** A row above the keyboard while the text is empty: "When you", "POV:", "Nobody:", "Me:". A tap types it. Short lists per language, written with native speakers, because jokes don't translate. No AI, works offline. **S**
3. **The hit lands on the moment.** A sound is placed so its first loud moment is at the playhead; Sound + zoom puts the zoom there too. Too close to the start of the video: the quiet part is cut. The app already reads the loudness for the waveform, so catalog, imported and community sounds all work. A sound that is loud from the start lands as today. **S to M**
4. **Formats we make ourselves.** About 20 layouts with ready words in five languages: Expectation and reality, Me and also me, Starter pack, Nobody, Before and after, Ranking. The user's own photos fill them, so there is nothing to license. The template system already reads them; this is content work. **M**
5. **Make another like this.** After saving: the same look with a new photo and new words. For series, and for pages that post every day. **S**

**Later:** search in Templates (needed once there are about 50), my own saved templates, a weekly "meme of the week" on Home (one sound, one format and one caption idea; the owner's weekly work), find the beat (already proposed).

**Skip:** AI that writes jokes, face swap, a social feed. **Never fill the tab with film stills and famous faces:** [Google Play's rules](https://support.google.com/googleplay/android-developer/answer/9888072) say an edited copy can still break copyright, and our own license rule forbids it.

## 5. What makes Memix different

| Others | Memix with this concept |
| --- | --- |
| Meme apps: photo only, ads at every step | Photo and video, no ads while you edit |
| CapCut: can do everything, asks for Pro at export | Made for memes, everything free |
| Sound starts at the playhead | The **hit** lands at the playhead |
| Sounds for everyone | Sounds and words from your country |

One line for the store: **"Photo to meme in five taps. The sound hits right on time."** Use it only after a phone check proves it.

## 6. Test before trusting it
Five people, one task each way: "make a meme from this photo with two texts" and "put the boom on the fall". Measure the time and the taps. The concept is right if the photo meme takes under 30 seconds and nobody drags the sound afterwards.

## 7. Decisions for the owner

**1. Faster memes before launch?**
Problem: the most common photo meme takes 7 to 9 taps, and half of our sounds hit late.
- **A. Build 1, 2 and 3 before launch (recommended).** They are small, reuse what exists, and are the core of "the fastest way to make a meme". Costs three more things to check on a phone.
- **B. Build all five before launch.** Adds "Make another". More to check, more risk to 7 March.
- **C. Nothing before launch.** Safest for the date; the app then isn't faster than others.

**2. Templates**
Problem: there are no real templates yet, and famous ones belong to other people.
- **A. Claude makes 20 own formats, the owner approves each (recommended).** Free, legal, in five languages. They look simpler than famous memes.
- **B. The owner finds and licenses templates.** Richer, but slow and costs money.
- **C. Hide the Templates tab until there is content.** Honest, but takes away a main reason to open the app.
