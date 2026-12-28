# L-36 · React

Owner, 28 Dec 2026: "ive realized that we have to provide also for remake video or react some video, with some format like at the top of react or any place to react with video also". Research: `docs/ux/research/2026-12-28-video-meme-features.md`. Copy is in the string resources, in all five languages. Pictures: `docs/ux/reviews/L-36/`.

**Job:** "show the video and my face watching it", or "show the original and my own version of it", without placing and cropping two videos by hand.

**Done when:** from a video on the timeline, React, one pick, and both play next to each other with the sound of both; every place is one more tap; one Undo takes the reaction away and gives the video its old place back.

## The tool
**React** stands after Text on the video editor's main tool bar (icon `react`). It opens the gallery for one video **or photo**: a reaction, or your own version (a remake).

It lands like this, in one step named **Add reaction**:
- It starts where the clip under the playhead starts. A video plays for its whole length or to the end of the main video; a photo stays as long as that clip.
- The reaction fills the top half, the video the bottom half. On a wide canvas they stand side by side, reaction left.
- If the main clip goes on after the reaction, it is cut there: from then on the video is full size again.
- Both sounds play. Volume on either one is two taps away.

The reaction is selected and its **Layout** panel is open.

## The Layout panel
| Tile | What it does |
| --- | --- |
| On top, Below | Two halves on top of each other; the name is the reaction's place |
| Left, Right | Two halves side by side |
| Corner | A small window with round corners at the lower left, above the words the apps write over a video |
| Circle | The same, round |

- **Show whole pictures** (halves only): nothing is cut off; black shows around a picture of another shape.
- A tap applies at once and is one undo step (**Change layout**).
- Anywhere else: drag, pinch and turn the reaction on the video, as every overlay. No tile is chosen then; a tap on one puts it back.
- A half is filled by cutting the reaction's picture, a little above the middle, because that is where a face is in a selfie. Crop shows another part. The main video isn't cut: it runs under the reaction, so it can be dragged to show another part.

**Layout** is also a tool of every overlay (after Delete), so a layer added with Overlay can take a place too.

## When something is in the way
- **A layer that moves with keyframes** keeps its movement: Layout says "Clear this layer's keyframes first to use a layout."
- **A main clip that moves with keyframes** is left as it is.
- **A main clip in Fill** becomes Fit while it is in a half, and stays Fit in Corner and Circle. Undo gives Fill back.
- **An empty video** has no React tool.
- **Two videos at once** is more work for the phone: the existing limit on videos playing at the same time holds.

## Not in it
- Recording yourself while the video plays: camera recording is outside v1 (`docs/PRD.md`). Record first, then pick it.
- Removing the reaction's background in the same tap: Remove background is a tool of the selected reaction.

## Accessibility
Tiles are a single choice read with their names; Layout and its position arrows need no drag. The landing is spoken as "Overlay added".

## Analytics
`tool_use` with tool `add_reaction` (`value` = `video` or `photo`) and `react_layout` (`value` = `top`, `bottom`, `left`, `right`, `corner` or `circle`).

## Phone checks (nobody ran it on a phone)
1. A real selfie video on a real meme video: is the face in the top half, not cut at the eyes?
2. Play and export with both sounds: they start together and stay together to the end.
3. The slowest phone with two 1080p videos: no stutter in the preview.
4. All six places on 9:16: is the small window clear of the buttons and words in TikTok?
5. A reaction shorter than the video: the jump back to full size looks meant, not broken.
6. Undo right after landing: the video is as before.
