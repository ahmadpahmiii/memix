# L-30 · Pick a spot

Owner, 27 Dec 2026: "allow that animation is animated at some object, for example animation zoom in zoom out in fast at people head so user just drop square placeholder which object we should add animation", and "allow user can drag and drop some confuse stickers or gif then drag it at above head person". Research: `docs/ux/research/2026-12-27-video-meme-animations.md`. Copy is in the string resources, in all five languages. Screenshot: `docs/ux/reviews/L-30/panel.png`.

**Job:** "zoom fast at his face, there", and "keep the sunglasses on him while he moves".

**Done when:** on a talking head the square lands on the face, the zoom goes there, and a pair of sunglasses stays on for 10 seconds without a keyframe by hand.

## Two tools, one square
| Tool | Where | What Done does |
| --- | --- | --- |
| **Pick a spot** (icon `spot`) | first on the bar of an effect of the Motion tab (Zoom punch, Zoom in and out, Slow push, Shake, Wobble, Bounce) | the effect happens at the square |
| **Follow** (same icon) | the bar of a sticker (GIFs and animations too) and of a caption | Memix looks through the clip and moves the item along with what is in the square |

Since L-46 the same square is also the **Censor** tool of a clip (`L-46-censor-that-follows.md`).

A new Motion effect, **Zoom in and out** (`zoom_pulse`), zooms in and out three times a second for as long as the item is.

## The square
- It opens in the middle at 40% of the picture's shorter side, or where the effect's spot already is. The rest of the picture is dimmed, the frame is white as every selection. Every effect that is picked for shows nothing meanwhile, so the square lands on the plain picture.
- Memix looks for faces in that frame, on the phone. The square moves to the biggest one, unless the user has moved it by then. **Next face** goes round the others.
- A tap puts it there; one finger anywhere moves it; the corner handle or two fingers size it (10% to 100%). Size and Move buttons in the panel do the same without dragging.
- Done plays the effect once and brings the playhead back to its start. **Whole picture** takes the spot off. Back leaves everything as it was.

## What an effect does with it
At full strength a zoom brings the square to the middle and makes it fill 60% of the shorter side, between 1.25 and 3 times. Shake, Wobble and Bounce go closer like that and then move. Near a border the square ends as close to the middle as it can without showing an edge. Intensity scales all of it.

## Following
- It starts at the frame on screen and looks ten times a second, forward to the end of the item (or of the clip under it) and back to its start. The panel shows how far it is; its button is then **Cancel**.
- The item keeps its own place on what it follows: question marks above a head stay above it, and grow when the head comes closer. It becomes ordinary keyframes (50 at most), in the place of the item's old ones, and is one Undo.
- On a face the face finder leads; anything else is found by what it looks like.
- **Out of sight** for half a second: the following stops there and a toast says so. **A plain wall** or **a photo or held frame**: nothing changes and a toast says why.

## Known limits
- Faces far away, in profile or very dark are often not found; the user drops the square.
- A thing that is covered or turns a lot is lost, or drifts. On three public test videos of faces, the square stayed within a quarter of a head of the right place in 92% of the pictures.
- Only the main clip under the item is looked at, not an overlay video, and only up to the next cut.
- Following may be slow on a phone: every picture is read on its own, an estimated 0.1 to 0.2 s each on Android, so 10 seconds of video could take 10 to 20. Not measured. If it is that slow, the reading should go through the clip in one pass, as the person cut-out does.
- The effect's square stands still: it doesn't follow. A zoom is short.
- A shared template (L-27) keeps the effect but not its spot: the next person's face is somewhere else.
- Only the head growing while the rest stands still is L-32, after launch.

## Accessibility
The square is for fingers only; the Size and Move buttons do the same and are spoken. A face found, and the end of the following, are announced. The progress bar has its percent.

## Analytics
`tool_use` with tool `effect_spot` (value `face`, `square` or `whole`) and `follow` (value `face` or `square`). Never where the square is.

## Phone checks (nobody ran it on a phone)
1. Someone talking to the camera: add Zoom in and out, tap Pick a spot. The square is on the face within a second; Done zooms there.
2. The same with two people: Next face goes to the other one.
3. Sunglasses on the face, Follow, 10 seconds: how long it takes, and whether they stay on. Then question marks above the head.
4. Follow a hand, a ball, a dog. Then Cancel halfway, and Undo after a whole one.
5. A spot close to a corner, exported: no edge shows, and the file is what the preview showed.
6. The zoom's look at 100%: funny or sickening? The owner's call.
