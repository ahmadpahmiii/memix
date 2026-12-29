# L-40 · Countdown

Owner, 28 Dec 2026: decision B of `docs/ux/research/2026-12-28-video-meme-features.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-40/` (plain colors stand in for the clips).

**Job:** "my top 5 fails", without typing a list, timing it and placing eleven captions by hand.

**Done when:** five clips become a numbered top 5 in one step.

## The tool
**Countdown** on the main bar, after Chat.
- With 3 to 5 clips on the main track, the sheet opens.
- With fewer, the gallery opens first (up to 5). The picked clips go at the end as **Add media**, then the sheet opens. Still fewer than 3: "A countdown needs 3 to 5 clips. Add more first."
- With more than 5: "A countdown takes 3 to 5 clips. Delete some first."

## The sheet
- The first clip gets the highest number and the last one is number 1. To change who wins, move the clips on the timeline.
- **Title:** "Top 5" is filled in already. Empty means no title. At most 40 characters.
- **A row for each clip:** its number, its first picture and a field for its name. Names are optional, at most 24 characters.
- Nothing has to be typed: **Add countdown** works at once.

## What lands
1. The title at the top, for the whole video.
2. The list at the left, 1 at the top. Every number shows from the start, in white.
3. When a clip starts, its number turns yellow and its name pops in beside it. Both stay, so the list is full on the last clip.
4. One step: **Undo: Countdown**. The start plays once, up to the second number.

Long names and wide canvases make the whole list smaller. Everything stays between 10% and 80% of the height.

**Change it afterwards, at any time:** the sheet reads the countdown back from the video, also in an old draft. After trimming, moving or deleting clips, **Update countdown** sets the list to the new times. Each name stays with its clip. Looks and places changed by hand go back to the standard ones.

## Not in it
- Trimming the clips: which seconds are the good ones is the user's joke. Clips of 4 to 6 seconds work best.
- A sound with each number: Meme sounds is one tap away.
- More than five clips: each needs a lane on the timeline.
- The list doesn't follow by itself when a clip is trimmed; Update countdown does it.

## Accessibility
Each field says "What is number 5?". The numbers and pictures beside them are not read twice. The landing is spoken: "Countdown from 5 added".

## Analytics
`tool_use` with tool `countdown`, value = how many clips. Never the names.

## Phone checks (nobody ran it on a phone)
1. New video, one clip, Countdown: does the gallery open, and the sheet after it?
2. The pictures of five long clips appear within about a second.
3. Six captions at once: no stutter in the preview.
