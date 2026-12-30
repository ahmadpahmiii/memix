# L-45 · Find the beat

Owner, 29 Dec 2026: step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Adds to `P4-14-meme-shortcuts.md` → Beat markers. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-45/`.

**Job:** cut a video on the beat without tapping along.

**Done when:** a song with a clear beat gets its marks in one tap, no more than a frame or two off, and clips snap to them.

## The tool
**Beats** on the main bar, as before. Two new buttons in its bar:
- **Find beat**, right after the Tap beat pad. It listens to the music on the phone and puts a marker on every beat. While it listens it says "Listening…". The video can go on playing. One step: **Undo: Find beat**.
- **Fewer**, after Next: every second marker goes. The selected marker stays, or the one nearest to the playhead, so you choose which half. Tap it again for every fourth. This is also the answer when a slow song was marked at double speed.

Everything already snapped to markers (since P4-14): moving a clip, dragging its edge, scrubbing.

## What it listens to
1. Every song and other sound on the audio lanes, the longest first. Where two play at once, the longer one sets the beat.
2. Only when none of those has a beat: meme sounds, and the videos' own sound.
3. A song turned all the way down counts too: people cut to a song that the app they post in will add.

The markers found take the place of the markers during that music. Markers elsewhere stay. More than 500: every second beat is kept.

| When | What shows |
| --- | --- |
| Found | "64 beat markers added" |
| No sound at all | "Add music first, then find its beat." |
| Nothing keeps time (talk, one bang, noise) | "No steady beat in this sound. Use Tap beat instead." |
| Fewer with less than two markers | "Add beat markers first." |
| A sound is moved or cut while it listens | It listens again, so the marks land on the sound |
| The bar is closed while it listens | It stops, nothing is added |

## Not in it
- Cutting the clips by itself: that is AutoCut (L-52), which uses this.
- Telling the first beat of a bar from the others.
- Following a song that changes to a very different tempo half way: marks after the change can be off. Split the sound there and tap Find beat again.

## Accessibility
Both are plain buttons with a spoken name and what they do. The result is spoken. This is also the way to mark a beat for someone who can't tap in time.

## Analytics
`tool_use`: `beat_find` with `value` `found` (and `count`) or `none`; `beat_fewer`.

## Phone checks (nobody ran it on a phone)
1. A real song: play the video with the marks. Do the triangles pass the playhead on the beat? If all are late by the same bit, the phone's decoder adds a delay at the start; tell Claude how much.
2. How long does "Listening…" stay for a three-minute song, the first time and the second time?
3. A slow song (about 70 beats a minute): marked twice as fast? One tap on Fewer should fix it.
4. Drag a clip's edge near a mark: it clicks onto it.
