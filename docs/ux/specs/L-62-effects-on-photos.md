# L-62 · Effects on photos

Owner, 29 Dec 2026: step 3 of `docs/ux/research/2026-12-29-capcut-all-features.md`.

**Jobs:** "make my friend's face huge", "turn this photo into a comic", "make it look like a bad old TV."

**Done when:** every effect in the photo editor looks like its picture in `docs/qa/references/L-62-effects-on-photos/`, on the screen and in the saved file, also on a cut-out person.

## Where
**Effects**, after Edit photo, on the main bar and on the bar of a selected photo. From the main bar it works on the photo that Edit photo would work on.

## The panel
Six tabs (Glitch, Light, Color, Blur, Warp, Retro), a row of tiles made from the user's own photo, **None** first. Under the row:
- **Intensity**, 0 to 100%.
- One line that says what the effect does.
- For the five effects with a middle (Bulge, Pinch, Swirl, Ripple, Speed lines): a hint and the Position steps.

A tap applies at once and is one undo step. **One effect per photo**: another tile replaces the first. The panel opens on the tab of the effect the photo has.

## The ring
Bulge, Pinch, Swirl, Ripple and Speed lines show a white ring on the photo: that is their middle and size.
- It starts **on the biggest face** the phone finds, else in the middle of the photo.
- One finger moves it, two fingers size it, a tap puts it there. The photo itself doesn't move while the ring shows.
- The Position steps in the panel do the same for people who can't drag.
- Crop, turn and mirror keep the ring on the same part of the photo. Straighten doesn't move it (known limit).

## Which effects
38 of the 50 video effects, drawn at the moment that shows them best. Left out: the 9 of the Motion tab (a photo doesn't move), Flash and Light pulse (a photo would only be brighter) and Deep-fry (it has its own slider in Edit photo).

## Rules
- The effect is drawn last: after crop, colors, filter and deep-fry.
- A cut-out stays cut out. Effects that move the picture move its edge too, so a bulged person has a bulged outline, with no square and no dark rim.
- Replace keeps the effect and puts the ring back on its start.
- Community templates carry the effect with the rest of the photo's look.
- Drafts: schema 37, `ImageEdit.effect`.

## Names changed
Four names were wider than a tile and broke in the middle of a word: Kaleidoscope is **Kaleido** (all but Hindi), Indonesian "Penglihatan ganda" is "Lihat dobel", Spanish "Desenfoque" is "Borroso" as a tile (the tab keeps it), Portuguese "Redemoinho" is "Espiral" and "Quadrinhos" is "Gibi". The video editor uses the same names.

## Speed
All on the phone's main chip. A photo at the largest export size (2160 x 2700) takes 0.1 to 1.2 s per effect on a 4-core desktop; blur, glow and tilt blur are the slowest. While the slider or the ring moves, a small copy is drawn, 640 px.

## Analytics
`tool_use` with editor `photo`: `effect_add` with value = the effect's id, `effect_intensity`, `effect_spot`, `effect_delete`.

## Phone checks (nobody ran it on a phone)
1. A selfie, Effects → Warp → Bulge: the ring sits on the face. Drag it, pinch it: it follows without lag.
2. A photo with a cut-out person on another photo, Bulge and Glitch: the edge is clean.
3. Save at the largest size with Blur, then with Comic: the file looks like the screen, and the wait is under 5 s.
4. Go through all six tabs quickly: the tiles fill in, nothing stutters.
