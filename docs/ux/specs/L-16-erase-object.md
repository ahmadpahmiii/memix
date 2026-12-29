# L-16 · Erase object

Owner, 29 Dec 2026: step 2 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: AI remove). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-16/`. Before and after: `docs/qa/references/L-16-erase-object/`.

**Job:** the photo is perfect for the meme, but there is a lamp post in it, or a logo, or someone's elbow. I want it gone.

**Done when:** an object painted over is gone and the background is filled in, offline.

## The tool
**Erase object** in the photo editor: right after Remove BG in the main bar (for the main photo; only when there is a photo) and in the bar of a selected photo. A locked photo and one whose file is missing say so, as Remove BG does.

## The screen
A full screen over the editor, built like the cut-out screen and with its motion: Close, the title, Undo and Redo on top; the photo; one line of help; the five brush sizes; one button.

1. **Paint.** One finger paints; the paint is a see-through sky blue sheet over the photo. Two fingers zoom and move; **Fit** shows the whole photo again.
2. **Erase.** The one button. "Erasing…" stands over the photo meanwhile, and brush and buttons wait. The paint is gone and so is what was under it.
3. Paint and erase as often as needed. When nothing is painted and something was erased, the button is **Apply**: the photo in the meme is the new one.

| State | What is said |
| --- | --- |
| Erase with nothing painted | "Paint over something first." |
| Nearly the whole photo is painted | "That's too much of the picture. Leave some of it around the paint." The paint stays |
| No space for the finished photo | "Couldn't save the picture. Free up some space, then tap Apply again." Nothing is lost |

**Undo and Redo** go through strokes and erases. Undoing an erase brings its paint back too, so a little more can be painted and tried again. Close, back and Escape leave without a change. Apply is one step in the editor: **Undo: Erase object**.

## How it goes with the rest
- Crop, colors, cut-out, place, size and turn of the photo stay as they were.
- The photo in the gallery is never changed; the draft has its own copy.
- A photo with see-through parts keeps them.

## What it can and can't do
- Good: things on sky, sea, sand, grass, walls, wood, fur, a blurred room; posts, wires, signs, logos, people further away.
- The place is filled with pieces of the photo itself, so it can't draw what it has never seen: the other half of a face, the rest of a cup. Paint over the whole thing, its shadow too, and stay clear of the things next to it: paint that touches a person can make their edge grow into the place.
- The first try isn't right? Undo and paint a little differently, or paint over what is left and erase again.
- A very big place (more than about a third of the photo wide) comes out a little softer than the rest.

## Not in it
- Finding the object from one tap (CapCut's quick selection), erasing in a video.
- A model. Memix fills with its own maths, so there is nothing to download, on any phone.

## Accessibility
Undo, Redo and Close have names, the brush sizes are announced as selected, the lines over the photo are spoken. Painting itself needs a finger and an eye, like the cut-out screen's brush.

## Analytics
`tool_use` with tool `erase_object` on Apply. Never what was erased.

## Phone checks (nobody ran it on a phone)
1. A post or a sign in a holiday photo, painted with Medium: is it gone, and how long does "Erasing…" stay? (A desktop takes half a second to two seconds. More than about six on your phone: tell Claude.)
2. A big thing, about a third of the photo: does the app stay calm, and is the place acceptable?
3. Zoom in with two fingers and erase a small logo or a spot on a face.
4. Erase, Apply, then Undo and Redo in the editor; close the draft and open it again; export.
