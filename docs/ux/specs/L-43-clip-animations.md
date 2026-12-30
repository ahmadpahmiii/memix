# L-43 · Clip animations

Owner, 29 Dec 2026: CapCut step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Copy is in the string resources, in all five languages. Screenshot: `docs/ux/reviews/L-43/panel.png`; every animation at six moments: `docs/qa/references/L-43-clip-animations/`.

**Job:** "make this clip pop in and shake", as CapCut's In, Out and Combo do.

**Done when:** a clip pops in and shakes with two taps, the same in the exported file.

## The tool
**Animate** (the caption's tool and panel, P4-11) is now also on a main clip, a photo, a held frame, an overlay and a sticker. One In, one Out and one Loop at once, each with its length or speed. A tap plays it once on the stage. Undo takes one step back.

Typewriter and Erase show letters one by one, so only a caption has them.

**New for everything, captions too:** Zoom (in and out), Spin (in and out) and a Spin loop. 27 animations instead of 22.

## How a big picture moves
- **A main clip slides in from the edge of the canvas**, whole and without fading. A caption, an overlay and a sticker slide a short way and fade, as captions did.
- **A loop never shows an edge.** The clip is drawn a little larger (up to 12%) while it wobbles, shakes, bounces or floats. Spin is the exception: the canvas color shows in the corners, as in CapCut.
- **With a blurred background** the clip and its blur move as one picture, over black.
- **At a cut with a transition the transition plays**, not the clip's Out or the next clip's In. The panel says so: "The transition at this cut plays instead."

## Rules
- Split: the left part keeps the In, the right part the Out, and the loop goes on without a jump.
- Freeze frame at the start of a clip takes its In, at the end its Out. The held frame doesn't loop.
- Replay (L-37): the clip comes in once and leaves once, around the replay.
- Keyframes and place stay as they are; the animation is added on top.
- Too short for one more: "Too short for more animation. Make it longer first."
- **Blink** on a main clip or a big overlay counts as flashes. More than three a second together with other flashes is refused, as with the Flash effect.

## Fixed on the way
A loop set to Slow showed Normal as chosen.

## Accessibility
The clip says its animations when read aloud, as a caption does. A sticker wears the small Animate mark on the timeline; a clip doesn't, its pictures are the label.

## Analytics
`tool_use` with tool `clip_animation` and `value`: the animation id or `in_none`, `out_none`, `loop_none`; `length_in`, `length_out`; `speed_slow`, `speed_normal`, `speed_fast`; `clear`. Captions keep their own tools.

## Phone checks (nobody ran it on a phone)
1. A clip with Pop and Shake: smooth at 30 fps in the preview, the same in the exported file?
2. Slide in with a blurred background: does the whole picture slide, with no flash of the wrong frame?
3. A loop on a clip that has its own place or size: right place?
4. Overlay and sticker with Spin: centered, no cut corners?
5. A clip with Out before a transition: the transition plays clean.
