# How people make video memes, and seven ideas for Memix

28 Dec 2026. Question of the owner: "how people create video meme? give me an idea to create new features". Follows `2026-12-27-video-meme-animations.md` (what moves) and `2026-12-27-how-people-make-memes.md` (speed). Nothing here is approved or scheduled.

**How sure this is.** Desk research. TikTok, YouTube, CapCut, Virlo and Know Your Meme can't be opened from this session, so everything is from search results about them, and most of those pages belong to companies that sell an editor. No source ranks what people do by use. **Evidence** = numbers or several sources, **Guidance** = how-to pages, **Assumption** = our reasoning.

## How a video meme is made

| Step | What people do | Memix today |
| --- | --- | --- |
| 1. Clip | Their own video, a photo, or a known clip with the background removed ([Kapwing](https://kapwing.com/resources/how-to-make-green-screen-memes), [Clipchamp](https://clipchamp.com/en/blog/how-to-make-green-screen-meme-easy)) (Guidance) | Good: share to Memix, green screen, people cut-out |
| 2. Setup | One line of text that says who or when: "POV:", "When you" ([Filmora](https://filmora.wondershare.com/meme-maker/edit.html)) (Guidance) | Good: caption starters, top and bottom text |
| 3. Hit | A sound, a zoom or a stop exactly on the funny moment | Good: meme moments, the hit lands on the moment, pick a spot |
| 4. **Voice** | A read-aloud voice, a funny voice, or their own voice over an animal ([Know Your Meme on read-aloud](https://knowyourmeme.com/editorials/meme-insider/how-tiktoks-new-text-to-speech-feature-became-a-meme-star), [voice effects](https://knowyourmeme.com/memes/tiktok-voice-changer), [dubbed animals](https://speechify.com/blog/dubbed-animal-videos/)) (Evidence) | **Half:** recording and five voices, but nothing shows that somebody speaks |
| 5. **Several clips** | Two videos at once, a chat, a countdown | **By hand only** |
| 6. Again | The same recipe with a new clip | Good: another like this, templates |

**The gap:** the voice, and formats made of more than one clip.

## Seven ideas

| # | Idea | What the user does | Why | What we have already | Size |
| --- | --- | --- | --- | --- | --- |
| 1 | **Make it talk** | Puts a mouth on a cat, a photo or a shoe, then speaks or picks a meme sound; the mouth moves with the loudness | Talking-pet apps live from this one joke; one asks [$6.99 a week](https://apps.apple.com/us/app/-/id6479892860), and reviews complain about [paying after two tries](https://apps.apple.com/us/app/id1427290424) (Evidence) | Recording, voices, loudness of a sound, moving stickers, follow a face | M |
| 2 | **Chat story** | Types a conversation; the bubbles pop up one by one with a sound, alone or over a video | [TextingStory](https://apps.apple.com/us/app/id1083676922) says 20 million users (its own number); many copies exist (Evidence) | Text animations, meme sounds, templates | M |
| 3 | **React** | Picks two videos and a layout: top and bottom, or a circle in the corner | Virlo's own data: split screen has a median of [7,240 views](https://virlo.ai/tiktok-formats/split-screen), a talking head [5,249](https://virlo.ai/tiktok-formats/talking-head) (Evidence, one company) | Overlays, crop, circle mask: only the one-tap layout is missing | S |
| 4 | **Replay** | One tap: the last two seconds run again, slower and closer | Usual in fail videos (Assumption, no source found) | Duplicate, speed, zoom on a spot | S |
| 5 | **Countdown** | Picks 3 to 5 clips; Memix numbers them from 5 to 1 and fills the list on the side | [Ranking templates](https://www.nemovideo.com/es-ES/templates/ranking-reveal-capcut-template), [4 to 6 seconds per clip](https://fluxnote.io/guides/youtube-shorts-listicle-format-2026) (Guidance) | Templates with places for clips, text | M |
| 6 | **Tap the words** | Pastes the words, plays the video and taps once per word; each word shows at its moment | Videos exported from Kapwing with subtitles went from [38% to 51%](https://www.kapwing.com/resources/how-many-people-use-subtitles-in-2026-2/) in two years (Evidence, one company). Works in every language, offline, without a speech model | Captions, beat marks work the same way | M |
| 7 | **Read it aloud** | Types a line; the phone's own voice says it | The best-known meme voice is a read-aloud voice (Evidence) | Android can write speech [to a file](https://developer.android.com/reference/android/speech/tts/TextToSpeech); free | S to M |

## What to watch
- **1:** the mouth is our own drawing on top, not a changed face, so it stays clearly a joke. A person's face works too; that is like any sticker on a face.
- **2:** our own bubble look, never a copy of WhatsApp or iMessage, and no real phone numbers: at least one app of this kind is [advertised for tricking friends](https://apps.apple.com/app/id350199908).
- **3:** the PRD leaves camera recording out of v1, so the reaction comes from the gallery.
- **7:** the PRD leaves read-aloud out of v1. We found nothing that says a phone's voice may be used in videos people publish; TikTok was [sued by the woman behind its voice](https://knowyourmeme.com/news/tiktok-replaces-text-to-speech-voice-after-lawsuit-from-original-voice-actor). Ask or read the terms first. Whether every phone has the voices for our five languages offline isn't known either.

Already on the list for after the launch: find the beat, big head (L-32), object eraser (L-16), funny faces on photos (L-17).

## Decision for the owner
**Problem:** the app has many tools, but no feature people would tell a friend about, and the ticket list still shows the phone check open for everything built since 26 December. The launch is on 7 March.
- **A. Make it talk, React and Replay before the launch; the rest later (recommended).** One feature to show in the store video, two small ones from parts that exist. Costs one medium and two small tickets, and three more things to try on a phone.
- B. All of 1 to 6 before the launch. More to show, but four medium tickets and much more to check in ten weeks.
- C. Nothing new; only phone checks until the launch. Safest for the date.
