# L-50 · Copy look

Owner, 29 Dec 2026: step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-50/`.

**Job:** one clip looks right. The other nine should look the same, without doing it nine times.

**Done when:** one clip's colors, filter, frame and animation land on all the others in one step.

## The tool
**Copy look** in a main clip's bar (video, photo or frozen frame), right after Animate and Color. It isn't there when the video has only one main clip, or when the clip's file is missing.

## The sheet
Three switches and one button:

| Switch | What goes along |
| --- | --- |
| **Color** | The filter with its strength, and every color tool |
| **Frame** | Crop, turn, mirror, Fit or Fill, place and size |
| **Animation** | In, Out and Loop |

- What the clip has is on, the rest is off. So a clip with only a filter doesn't take the others' animations away. A plain clip starts with all three on: it makes the others plain too.
- One tap on **Copy to all clips** is enough. The sheet closes and a toast says "Look copied to 4 clips".
- One step: **Undo: Copy look**.
- With every switch off, the button closes the sheet and changes nothing.

## Rules
- **All other main clips**, never overlays: an overlay has its own place on purpose.
- **A clip that keyframes move** keeps its Fit or Fill and its moves. It does get the crop. The Frame switch says so when there is such a clip.
- **The copied clip has keyframes:** the others get the place it has at the playhead, not the moves.
- **Volume keyframes** don't stand in the way: the place changes, the volume stays.
- **A shorter clip:** In and Out get shorter together, so they fit.
- The crop is a share of the picture, so a clip of another shape is cropped by the same share.

## Not in it
- Mask, green screen, cut-out and censor squares: they belong to what is in one picture.
- Sound, speed and transitions: they aren't the look.
- Choosing which clips: all of them, or undo. Color on one clip stays one tap away.

## Accessibility
The tool says "copy this look to your other clips". The three switches are read as switches with their second line. The toast is spoken.

## Analytics
`tool_use` with tool `copy_look`, value = what went along: `color`, `frame`, `animation`, joined by `_`.

## Phone checks (nobody ran it on a phone)
1. Ten clips, a filter and an animation on the first, Copy look: the preview shows it on every clip at once, with no stutter.
2. Undo takes it off all of them.
