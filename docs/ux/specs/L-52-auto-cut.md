# L-52 · Auto cut

Owner, 29 Dec 2026: step 2 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut calls it AutoCut). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-52/`.

**Job:** I have six clips and a song. I want a finished video, not half an hour of trimming.

**Done when:** six clips and a song become a video cut on the beat in one step.

## The tool
**Auto cut**, in the main bar after Moments. It asks only for what is missing:

1. Fewer than two clips: the photo and video picker opens, and Auto cut goes on once they have landed. Still fewer than two: "Auto cut needs at least 2 clips."
2. No song: the Sounds sheet opens. Any sound added there is the song. A sound of 5 seconds or more that is already on the timeline counts as one (the longest that keeps time); the user's own recordings never do.
3. "Listening…" while Memix looks for the beat (L-45).
4. The clips are cut and the video plays from the start.

## What it does
- Every main clip is used **once, in the order it is in**.
- Every cut is **on a beat**. The pace says about how long a clip plays; the cut goes to the nearest beat.
- A clip keeps its **middle**: half comes off at each end.
- A clip that is too short for its beats ends on an earlier beat. One shorter than a beat plays whole, and the next clip finds the beat again.
- The song starts with the video and ends with it. A song that would go on fades out for a second. A song that is too short just ends.
- No steady beat in the song: all clips are about equally long, and the panel says so.

It is ordinary clips, transitions and a trimmed sound: everything can be changed by hand afterwards. Captions, stickers and effects stay at their time.

## The panel
"6 clips in 8.2 s, cut on the beat."

| Choice | Values | First |
| --- | --- | --- |
| Pace | Slow (about 3 s a clip), Normal (1.6 s), Fast (0.8 s) | Normal |
| Between clips | None, Zoom through, Whip left, Push up, Dissolve (0.3 s each) | Zoom through |
| Sound of the clips | on, off; only when a clip has sound | off |

Every choice cuts again **from the clips as they were before Auto cut**, and plays. So trying all of them costs nothing, and it stays one step: **Undo: Auto cut** brings everything back.

Done and Back keep the cut. The panel closes by itself on an undo, on any other edit, and when a clip is tapped.

Pressing Auto cut again later starts from the clips as they are then; a clip gets longer again if its file has more.

## Not in it
- Finding the best moment of a long clip: it takes the middle. Trim or split first to choose.
- One clip used more than once, and several songs.
- Changing the order: Reorder first.

## Accessibility
The tool says "cut your clips to the beat of a song". Pace is one group, each choice in the row is a button with its state, and "Auto cut" is announced when it lands.

## Analytics
`tool_use` with tool `auto_cut`, value `<pace>_<transition id or none>`. Each other choice counts again. Never the song's name.

## Phone checks (nobody ran it on a phone)
1. Six clips from the camera and a song: how long "Listening…" takes, and whether the cuts are felt on the beat.
2. Fast with Zoom through on an older phone: does the preview keep up with a cut every 0.8 s?
3. Start with an empty project, press Auto cut: the picker, then the Sounds sheet, then the cut, without getting lost on the way.
