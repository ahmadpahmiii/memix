# What moves in a video meme, and what Memix is missing

27 Dec 2026, for L-29 to L-32 (proposals). Desk research; nobody was interviewed. Labels: **Evidence** (data or several sources), **Guidance** (help pages, tutorials), **Assumption** (our reasoning). Sketch: `2026-12-27-video-meme-animations.png`.

## Question
Owner: when people make a video meme there is animation: a zoom on the face, a hand, a crying face and more. Which ones are used, and which can't Memix do yet? "We're not just providing the sound but the sticker, the animation or characters."

## What we couldn't read
TikTok, YouTube, Know Your Meme and CapCut's own library can't be opened from this session. Everything below comes from search results about them. **No source ranks these effects by use**, so the order is our judgment, not a count. Before building the full set, spend ten minutes in CapCut on a phone (Effects → Body effects, and Stickers) and tick what is missing from the table.

## The nine things that move

| # | What | How it is used | Source | In Memix today |
| --- | --- | --- | --- | --- |
| 1 | **Zoom on the face**, fast or slow | The punch line, or the awkward silence | [Kapwing](https://www.kapwing.com/resources/how-to-edit-videos-like-a-youtuber/), [Clipchamp](https://clipchamp.com/en/video-meme-generator) (Guidance) | **Half.** Zoom punch and Slow push exist but always go to the middle of the picture, not to the face |
| 2 | **Big head** | The head swells for about a second, as a reaction to what was just said | [Moonshot](https://makemoonshot.co/blog/big-head-effect), [Filmora: it is in CapCut's "Emotions"](https://filmora.wondershare.com/tiktok/how-to-make-big-head-effect-video-tiktok.html); tutorials in [Indonesian](https://www.youtube.com/watch?v=ATSFB5JxyyE) and [Portuguese](https://www.tiktok.com/discover/como-usar-o-efeito-cabe%C3%A7%C3%A3o) (Evidence) | No |
| 3 | **Crying face** | A sad face on someone who isn't sad, or a tears sticker | [Know Your Meme](https://knowyourmeme.com/memes/sad-filter-crying-filter-tiktok), [CapCut templates](https://www.capcut.com/explore/crying-filter-effect) (Evidence) | No |
| 4 | **Hands** | Pointing at something, clapping, petting a head | [Pointing finger overlay](https://www.freevisuals.net/item/free-gacha-green-screen-overlay-index-finger), [Pet the X](https://knowyourmeme.com/memes/pet-the-x) (Evidence) | No |
| 5 | **Animals that act** | Small plays with a crying, happy or clapping cat on a green screen | [Sad Banana Cat](https://knowyourmeme.com/memes/sad-banana-cat), [memes of 2026](https://ayerhsmagazine.com/2026/11/19/memes-of-2026/) (Evidence) | Our animals exist as still template pictures; none moves, none is a sticker |
| 6 | **Explosions, laughing, thinking** | Dropped over the picture for a second | [Explosion clips](https://www.tiktok.com/discover/meme-explosion-effect-green-screen), an app with [1,000+ such clips](https://apps.apple.com/us/app/id6475052755) sorted by feeling (Evidence) | Only if the user brings the file: green screen and animated files work |
| 7 | **Things on the face** | Sunglasses that fall (thug life), an emoji that hides a face | [Thug life apps](https://apps.apple.com/us/app/-/id1220418621), [CapCut tracking](https://capcut.com/tools/motion-tracking) (Guidance) | By hand with keyframes, one by one. A creator says the face tracker in CapCut is [now paid](https://www.tiktok.com/@colinpomeroyyy/video/7241653999076707626) |
| 8 | **Freeze, replay, black and white** | Stops the moment; gray means sad, red means angry | [AIR](https://air.io/en/youtube-hacks/editing-tricks-for-fast-paced-funny-videos) (Guidance) | Yes, but each is a separate tool |
| 9 | **Shake and cuts on the beat** (*jedag jedug*) | A very large style in Indonesia | [CapCut Indonesia](https://www.capcut.com/id-id/explore/jedag-jedug-trend-2026) (Evidence) | Shake, transitions and beat marks by hand; finding the beat is the "after launch" idea |

**The gap in one line:** Memix has 30 effects, 20 transitions and 10 sounds, but **the sticker sheet is empty on the first day** and **nothing knows where the face is**.

## Concept
1. **L-29 Stickers that move.** About 50, in the app, offline, in both editors: Characters, Faces, Hands, Marks.
   - *Characters:* our cat, dog, hen, duck, frog and capybara crying, laughing, shocked, angry, clapping, pointing. They are drawn by a script, so making them move is more drawing, not new technology.
   - *Faces, hands, marks:* Google's free animated emoji (crying, laughing, pointing, clapping, explosion, skull, clown, eyes, fire). We looked for 36 and 34 exist. One is 85 to 250 KB at 256 px, so 30 of them add about 5 MB; loading a part from the catalog keeps the app small.
   - Playing animated stickers in the preview and the export already works (P4-12a).
2. **L-30 Follow the face.** Memix finds the face in the clip, on the phone. Zoom punch and Slow push go to it; a sticker can stay on it: tears, falling sunglasses, laser eyes, sweat, clown nose, or an emoji that hides someone.
   - *How:* a face finder in the library we already ship; its model is 0.2 MB (3.7 MB for the one that knows every point of the face). iOS has one built in. For a sticker it writes ordinary keyframes, so the preview, the export and undo need nothing new, and the user can correct a wrong spot by hand. The two zooms need one addition in both engines: a point to zoom to (saved in the project, so a schema step).
   - *Limits:* an item holds 50 keyframes today, about 10 seconds of a moving head; a fast turn or a hidden face loses it. Speed on a phone is not measured. Animals' faces are not found: there the user taps the spot.
3. **L-31 Meme moments.** One tap puts the whole joke at the playhead, one undo takes it away. First eight: Boom, Wait what?, So sad, Too cool, Awkward, Wrong, Fail, That's funny. Each is a list of things that exist: an effect, a sound, a sticker, a freeze, a word. They use the 10 sounds we have the rights to.
4. **L-32 Big head** and wide mouth: the picture itself is bent around the face and must follow it well at 30 pictures a second. The most work and the most risk, so after launch, together with funny faces on photos (L-17).

**Leave out**
- The famous clips themselves (banana cat, happy cat, SpongeBob exploding): they belong to someone, like the famous pictures (`2026-12-27-meme-templates.md`). The user can bring any file: green screen and animated stickers work.
- A filter that makes a real face look as if it cries: needs its own AI model, and no free one for phones was found. Comic tears tell the same joke.
- Aura glow around a person: possible later with the people cut-out.

## License of the emoji
Google's page lists the animated set under [CC BY 4.0](https://googlefonts.github.io/noto-emoji-files/) (search result; the page is blocked here), and [a package that uses it](https://pub.dev/packages/animated_emoji) says the same. That allows use in an app with ads, with a credit line; our Credits screen has the place for it. **Open and save the page as proof before the first one goes in** (`license_proof`).

## Decisions for the owner
**1. What to build before launch.** Problem: video memes need things that move, and the launch on 7 March also waits for a check on a real phone that hasn't been done for any L ticket.
- A. Everything, big head included. Closest to CapCut; the big head can cost as much time as the other three.
- **B. L-29, L-31 and L-30, in this order; big head after launch (recommended).** Seven of the nine rows are covered. The first two carry little risk; L-30 can still move behind the launch if it is slow on the phone.
- C. Only stickers (L-29). Fastest, but the zoom still misses the face.

**2. Where the moving stickers come from.** Problem: drawing 50 ourselves takes long, and famous clips aren't ours.
- A. Only our own drawings. One style, no credit line, fewer stickers.
- **B. Our animals plus Google's animated emoji (recommended).** Many at once and everybody knows them; needs a credit line, and two drawing styles stand side by side.
