# L-66 · Light: relight a photo

Owner, 29 Dec 2026: step 4 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: Relight, paid there). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-66/` (the people in them are drawn).

**Jobs:** "make my friend look like the villain", "neon, like in a music video", "my face is too dark on the window side."

**Done when:** a soft light is moved around a face.

## Where
**Light**, after Face, on the main bar and on the bar of a selected photo. From the main bar it works on the photo that Edit photo would work on. Photos only.

## The panel
1. **Tiles** made of the user's own photo, close to the biggest face: None, Soft, Window, Sunset, Scary (from below, in the dark), Stage (from above, in the dark), Neon (pink and light blue) and Police (red and blue). A tap applies at once; the lamps stand around the biggest face.
2. **Strength**: how bright the light is.
3. **Dark around it**: how dark it gets where the light doesn't reach.
4. **Light 1 / Light 2**, only for Neon and Police: which lamp the rows under it change.
5. **Color**: the nine colors of the palette (black gives no light).
6. "Drag the light on the photo. Two fingers make it reach further." Then Size (how far it reaches), Move and Center, for who can't drag.

Compare (hold) shows the photo without the light. None takes it off, so there is no Reset.

## On the photo
A dot in the color of each lamp. Drag anywhere to move it, tap to put it there, pinch to make it reach further. With two lamps a touch on a dot picks that one; the picked one has the thick white ring. A lamp may stand a quarter of the photo beside it; past the edge of the screen its dot waits at the edge.

## What it can and can't do
Memix knows where the face is (L-60), not how deep the photo is. The light falls on an egg with a nose, eye sockets, cheeks, lips and a chin, put where the face is, on a round body under it, and on a flat wall everywhere else. So a cheek, the nose and the neck get light and shade in the right places.

- It adds light; the light and shade that are already in the photo stay. A photo in flat, even light works best.
- A hand, glasses or a hat cast no shadow.
- **No face found:** "No face found, so the light falls on the photo as if it were flat." It is still a colored lamp on the photo.

## Rules
- One undo step for each tile, color and release, named Light.
- The light comes after Retouch and before the face is pulled into a funny shape, so it bends along; then the colors, filter and effect.
- Crop, turn, mirror, straighten and Erase object keep it in place.
- Replace and "Make another like this" start without it: another picture has another face.
- Drafts: schema 42, `ImageEdit.light`.

## Speed
On the desktop: 20 ms for a preview of 540 x 675, 70 to 220 ms for a file of 2160 x 2700.

## Accessibility
The dots on the photo are hidden from screen readers; the panel does all of it: tiles and lamps are radio buttons, Move is four buttons that repeat while held.

## Analytics
`tool_use` with editor `photo`, tool `light` and value = the ready-made light (`soft`, `window`, `sunset`, `scary`, `stage`, `neon`, `police`), `none`, `strength`, `dark`, `color`, `move` or `reach`. Never where a lamp stands.

## Phone checks (nobody ran it on a phone)
1. A selfie, Light: the tiles fill in with your own face within 2 seconds. Tap Scary, then drag the lamp all around the face: does it follow the finger without lag, and does it look like a lamp? **This one first, on both phones.**
2. Soft, Window and Stage on light and on dark skin, on a face that looks to the side, and on somebody with long hair or a beard: is there an edge or a ring anywhere?
3. A group photo with Neon: both lamps can be picked and moved.
4. Crop, turn and mirror a lit photo, then save it: the file looks like the screen.
5. A photo with no person: the sentence shows and the light still works.
