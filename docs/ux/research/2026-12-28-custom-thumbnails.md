# Custom thumbnails for videos

28 Dec 2026. The owner: "we can provide custom thumbnail, research about it then build it based on that research". Built as L-42 (`docs/ux/specs/L-42-thumbnail.md`).

**How sure this is.** Desk research. None of the pages below could be opened from this session, so everything is from search results about them, and where two disagree it says so. **Evidence** = several sources agree, **Guidance** = how-to pages, **Assumption** = our reasoning.

## What we found

1. **You can upload your own picture when you post, in all three apps** (Evidence).
   - TikTok: Edit cover, then Upload ([Kapwing](https://www.kapwing.com/resources/how-to-change-tiktok-thumbnail/), [Social Media Today](https://www.socialmediatoday.com/news/tiktok-adds-custom-thumbnail-option-clips/722350/)). [One guide](https://gridfiti.com/how-to-change-tiktok-thumbnail/) says it can't be done; it may be old, or about posting through other tools, which TikTok doesn't let send a cover.
   - Instagram: a frame or your own picture ([Buffer](https://buffer.com/resources/instagram-image-size/), [Hopper](https://www.hopperhq.com/blog/instagram-reel-size/)).
   - YouTube Shorts: from the phone only since 23 November 2026, in the YouTube Studio app ([PPC Land](https://ppc.land/youtube-lets-creators-add-shorts-thumbnails-from-their-phones/), [Uppbeat](https://uppbeat.io/blog/creator-news/you-can-now-add-custom-youtube-shorts-thumbnails-from-your-phone)). YouTube's [help page](https://support.google.com/youtube/answer/72431?hl=en) still says "on a computer", for verified accounts.
2. **1080 × 1920, but a profile shows only the middle, about 3:4** (Evidence). A title at the very top or bottom is cut off there ([Buffer](https://buffer.com/resources/instagram-image-size/), [GeeLark on TikTok](https://www.geelark.com/glossary/tiktok-grid-size/)). The guides give different safe areas; the 3:4 middle is inside nearly all of them.
3. **A cover kept inside the editor gets lost** (Guidance, forum posts). CapCut has a Cover button at the start of the video track ([Filmora](https://filmora.wondershare.com/video-editing/thumbnail-maker-with-and-without-capcut.html)). People complain that the exported file doesn't carry it to the app they post in ([one](https://www.capeditcut.com/community/capcut/cant-add-a-cover-that-works-properly/), [two](https://www.capeditcut.com/community/capcut/capcut-not-adding-my-cover-image/)); the advice there is to save the picture on its own.
4. **What works on one** (Guidance): one clear moment, a few big words (3 to 6 is what the sellers in 5 advise), strong contrast.
5. **It won't make a video go viral.** Instagram's head says covers [matter little](https://www.lindseygamble.com/blog/cover-photos-for-reels-have-minimal-impact-according-to-instagram-head-adam-mosseri) for views. The big numbers (+42% taps) come from Lovart, [a company that sells cover tools](https://www.lovart.ai/es/blog/step-by-step-reels-cover-without-photoshop), without saying how they were measured. It helps where people choose what to open: your profile, search, YouTube.

## What that means for Memix

| Finding | Choice |
| --- | --- |
| Uploading works everywhere; a hidden cover is lost | The thumbnail is its own picture in the gallery. Nothing is added to the video. |
| It is needed at the moment of posting | "Make a thumbnail" on the Exported screen, before the share row |
| A profile cuts the top and bottom | The title always lands in the 3:4 middle, and a small tile shows it at its real size on a profile |
| One moment, few big words | Pick a frame of the finished video, type a title that grows to fit, tap a look |
| Some want a designed one | Your own photo instead of a frame, and "More tools" opens it in the photo editor (stickers, cut out, colors) |

**Not built:** the cover as a first or last frame inside the video (an old trick for apps where only a frame can be chosen; every viewer would see it flash), AI-made thumbnails (no free service that is safe to ship, see `2026-12-26-capcut-interface-features-free-ai.md`), two thumbnails tested against each other (YouTube doesn't offer it for Shorts).

## To check on a phone
The words "Edit cover" in each app and language, and whether the picture shows up first in its gallery.
