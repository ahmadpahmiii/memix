# L-46 · A censor that follows

Owner, 29 Dec 2026: step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md` ("blur that follows a face, a plate or anything else in a video"). Uses the square of `L-30-pick-a-spot.md` and the look of the photo editor's censor (`P2-05-draw-and-censor.md`). Copy is in the string resources, in all five languages. Screenshot: `docs/ux/reviews/L-46/panel.png`. Reference render: `docs/qa/references/L-46-censor/`.

**Job:** "hide that kid's face", "hide my plate", in a video where they move.

**Done when:** a square dropped on a walking face hides it to the end of the clip.

## The tool
**Censor** (icon `censor`, the photo editor's word and picture) on the bar of every clip with a picture: a video, a photo, a held frame, and the same as overlays. It belongs to the clip, not to the Effects lane, so cutting, moving, speeding up, playing backward, cropping, zooming or adding a transition later never uncovers what it hides. The blurred background made from the clip is covered too.

## The panel
| Part | What it does |
| --- | --- |
| The square on the stage | as in L-30: Memix puts it on the biggest face that still shows; tap, drag, corner handle, two fingers, or the Size and Move buttons |
| Blur, Pixelate, Black bar | how it hides. For a square that is there already the change shows at once |
| Square 1, Square 2, New square | once the clip has one. Up to five in a clip |
| **Follow** (the panel's main button) | looks through the clip, forward and back, and keeps the square on what is in it. The panel shows how far it is; **Cancel** stops |
| **Keep it still** | the square stays in one place for the whole clip: for a sign, a screen, or something plain that can't be followed |
| **Delete** | the chosen square goes, and what it hid shows again |

On a photo or a held frame there is nothing to follow: the main button is **Done**.

A new square grows by a tenth when it starts to follow, because a head turns faster than Memix looks (ten times a second).

## When it loses it
The square stays where it last was, the playhead goes there, and a toast says "Lost it here. If you still see it, open Censor and put the square back on it." Doing that follows again **from the playhead on** and keeps everything before it. With the playhead before the first place Memix knew, it does the part before instead.

## After it
The clip plays once, and a toast asks to watch it before sharing. That is on purpose: on the test videos of L-30 the square was off by more than a quarter of a head in 8% of the pictures. No tool like this is right every time.

Each step is one Undo ("Undo: Censor").

## Not in it
- A strength slider and an ellipse: both strengths are the photo editor's middle one, at which a face can't be recognized.
- Hiding a voice.
- The small pictures on the timeline and the draft's cover still show the face. They stay on the phone. The exported file and the thumbnail made from it are covered.
- Finding every face at once: one square per face.
- When a trim is pulled out over a part that was never followed, the square stands at its nearest known place there. Follow again from there.

A shared template (L-27) never has the clip, so nothing hidden is in it.

## Accessibility
The square is for fingers only; Size and Move do the same and are spoken. A clip with a censor is read as "Something is hidden". A face found, the end of the following and a lost one are announced.

## Analytics
`tool_use`: `censor_blur`, `censor_pixelate` or `censor_bar` when a square is added (`value` `face` or `square`) or its look changes; the photo editor's ids. Never where it is or what it hides.

## Phone checks (nobody ran it on a phone)
1. Someone walking and turning, ten seconds: Censor, Follow. How long does it take, and is the face hidden in every picture? Step through the exported file.
2. A car's plate, filmed walking past it.
3. Cut the clip in two, play one half backward, speed the other up, crop it, add a transition between them: the face is hidden all the way.
4. Let the face go behind something for two seconds: the toast, then the fix from there.
5. Two people: a second square.
6. A video filmed upright (turned by the phone) and one filmed sideways, both exported.
7. An overlay video, small and turned.
8. Does the preview still play smoothly with five squares?
