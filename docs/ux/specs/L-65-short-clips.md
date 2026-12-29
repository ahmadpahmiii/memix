# L-65 · Long video to short clips

Owner, 29 Dec 2026: step 4 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: long video to shorts). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-65/` (the pictures in them are drawn).

**Job:** "I filmed ten minutes with my friends. Somewhere in there are three funny bits. Find them for me."

**Done when:** a ten-minute video gives a few clips worth keeping.

## The tool
**Short clips**, in the video editor's main bar after Auto cut, when there is a video clip. The video has to be 30 seconds or longer.

1. "Listening…" while Memix goes through the sound. The first time takes as long as reading the sound of the file; after that it is there at once.
2. Up to six parts, in the order they come in, none overlapping. The first three are ticked.
3. A tap on a part's picture plays it in the preview above; another tap stops it. The line under the picture ticks it: when it starts, and how long it is.
4. **Make 3 drafts**: every ticked part becomes a draft of its own. "3 short clips are in your drafts."

| Choice | Values | First |
| --- | --- | --- |
| How long | 15 s, 30 s, 60 s; only those the video holds twice | 30 s, or 15 s in a video under a minute |

A part ends at a pause, so it is a little shorter or longer than that (from a good half to a quarter more).

## How it chooses
It listens; it doesn't look and it doesn't understand words. It goes by the sound of the clips, the overlays and the voiceovers, never by songs and meme sounds.

- A part **starts and ends at a pause**, so nobody is cut off in a sentence. Without any pause (a noisy party) it takes the quietest moment.
- The best parts have a **lively moment**, above all in their last third: the laugh after the joke. A quick start and little silence count too.

## What a draft gets
Everything that is on that stretch: captions, stickers, effects, sounds, the format, the looks. So setting the format and writing the captions once, before Short clips, does it for all of them. It is named after the project with a number, "Cat fail 1", and is a normal draft from then on. The video you came from stays as it is, so there is nothing to undo.

## States
| State | What it shows |
| --- | --- |
| Shorter than 30 s | "Short clips needs a video of 30 seconds or more." |
| No sound | "This video has no sound to find the best parts by." |
| Nothing of that length | "No lively part of this length. Try another length." |
| Making | "Making draft 2 of 3…", a bar and Stop. Stop and Back keep the drafts that are done. |
| No room on the phone | "Not enough space for all the drafts. Free up space and try again." The ones that were made are no longer ticked, so the next tap makes the rest. |

The panel closes by itself on an undo or a redo.

## Not in it
- Going by the picture or by what is said: a funny face without a sound isn't found.
- One video out of all the parts: tick them and cut them yourself, or open one draft and add the others.
- Changing where a part starts or ends in the panel: a draft has about three seconds more on both sides to trim into (on iPhone all of the video).
- Turning wide into tall by itself: set the format, or use Auto reframe (L-51), first.

## Accessibility
The tool says "find the best parts and make short videos". A picture is a button, "Play clip 2, from 1:12, 30 s long"; the line under it is a checkbox, "Make a draft of clip 2".

## Analytics
`tool_use` with tool `short_clips`, value `15s`, `30s` or `60s`, and `count` how many drafts were made. Never a name or a time.

## Phone checks (nobody ran it on a phone)
1. A real ten-minute video with people talking: how long does "Listening…" take, and are at least two of the six parts worth keeping?
2. Open the drafts: does the picture start at once, do sound and lips match, is the video the right way up (one filmed upright, one on its side)?
3. How big are the drafts? Three from a 10-minute 4K video should take a few hundred MB at most, not three times the video.
4. A phone that is almost full: does it say so, and is nothing half made in the drafts?
5. Stop in the middle; then make the rest.
6. iPhone: the drafts take no extra room; deleting the first project leaves them whole.
