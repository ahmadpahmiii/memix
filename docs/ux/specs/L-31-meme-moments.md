# L-31 · Meme moments

Owner, 27 Dec 2026: "yes, build the stickers, meme moments and face follow after merge". Research: `docs/ux/research/2026-12-27-video-meme-animations.md`. Copy is in the string resources, in all five languages. Screenshot: `docs/ux/reviews/L-31/sheet.png`.

**Job:** "right here he says something dumb: do the freeze, the scratch and the question marks", without knowing how to build it.

**Done when:** "Wait, what?" is one tap in the sheet and one Undo; it works in airplane mode; everything it adds is an ordinary item that can be moved, trimmed or deleted.

## The tool
**Moments** stands right after Meme sounds on the video editor's main tool bar (icon `moments`). It opens a sheet: one line that says what a tap does, then a grid of tiles built like the Effects sheet's. A tile is the moment's sticker, moving, with its name under it.

| Moment | Holds the picture | Effects | Sound | Sticker |
| --- | --- | --- | --- | --- |
| Boom | | Zoom punch, Shake | Deep boom | an explosion, big, in the middle |
| Wait, what? | 2 s | Slow push | Record scratch | question marks, above the middle |
| So sad | | Black and white, Slow push | Sad trombone | crying cat, bottom right |
| Too cool | 2 s | Zoom punch | Whoosh | sunglasses, where a face often is |
| Awkward | | Slow push | Awkward crickets | staring cat, bottom right |
| Wrong | | Shake | Wrong buzzer | thumb down, big, in the middle |
| Fail | 2 s | Black and white | Cartoon fall | skull, big, in the middle |
| That's funny | | Bounce | Sitcom laugh | laughing cat, bottom right |

All of it comes with the app. The list is `MemeMomentCatalog`. **Replay** (L-37) is the first tile, before Boom; its rules are in `docs/ux/specs/L-37-replay.md`.

## A tap
1. Everything starts at the playhead, and the sound's hit (L-24) falls on it. Close to the end of the video the moment starts earlier so it fits, like an effect.
2. It is one step: **Undo: Add meme moment** takes all of it away.
3. The sheet closes and the moment plays once, from 0.8 s before it. The playhead then stands on its start, with the sticker selected, so the next touch drags it onto a head. A tap on the stage stops the playing.

## When something is in the way
- **A photo clip** is still already, so it isn't held.
- **The stacking rules** (three effects at once, four moving stickers at once) leave out the part that doesn't fit. The rest lands and a toast says so. The same when the frame can't be read.
- **No room on the phone:** nothing lands and the usual toast says why. Closing the sheet during the short wait cancels it.
- **An empty video** has no Moments tool.

## Known limits
- Holding the picture moves the clips after it by 2 s, as Freeze frame does. Sounds, captions and stickers further on stay where they were.
- No words are added: a caption would need a language and a font choice. The user adds one with Text.
- The photo editor has no moments: there is no time in a photo.

## Accessibility
Tiles say "Boom, 2 of 9". The landing is spoken with its time. With animations turned off the tiles stand still.

## Analytics
`tool_use` with tool `moment` and `value` = the moment's id. Its parts log nothing of their own.

## Phone checks (nobody ran it on a phone)
1. Each of the eight on a clip of someone talking: the sound hits exactly when the effect starts, and the look is funny, not just busy. Say which one isn't.
2. "Wait, what?" in the middle of a clip, then Undo once: the video is as before.
3. After a moment, drag its sticker onto a head without tapping it first.
4. The time from the tap to the playing on the slowest phone, "Fail" on a 4K clip above all.
5. Export with three moments: the file plays what the preview showed.
