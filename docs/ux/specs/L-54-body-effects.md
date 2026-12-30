# L-54 and L-55 · Body effects

Owner, 29 Dec 2026: step 2 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut has "Stroke" on a cut-out and "Body effects" on a clip). One tool for both. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-54/`, references: `docs/qa/references/L-54-body-effects/`.

**Job:** make a person stand out: a white edge like a sticker, a glow, fire, five of them.

**Done when:** a cut-out person gets a white edge like a sticker (L-55), and the effect follows the person's shape as they move (L-54).

## The effects

| Tile | What it draws | First color | Photo | Video |
| --- | --- | --- | --- | --- |
| Outline | a line right around the shape, like a sticker | white | yes | yes |
| Glow | soft light around it | light blue | yes | yes |
| Neon | a thin bright line a little away from it, and a glow | pink | yes | yes |
| Aura | flames that climb and move | orange | yes, still | yes |
| Copies | two copies of the person on each side, the outer ones fainter | none | no | yes |
| Shadows | the same as flat shapes in one color | purple | no | yes |
| Gray behind | the background loses its color | none | no | yes, while the background is there |
| Dark behind | the background gets dark | none | no | yes, while the background is there |

Each has a **Strength** (thickness, reach or amount; 50% first, Gray behind 100%). Those with a color show the app's color row. A color the user picked stays when another effect is picked; one nobody touched changes to the new effect's own.

One effect per clip or picture.

## Video: the Body effects tool
Last in the clip bar's **Cut-out** group, next to Remove BG, for a main video clip and a video overlay (not for photos: they have it on their cut-out screen).

1. The tap adds a white outline at once and looks for the person, the same work as Remove BG: "Finding the person… 37%", Cancel, "You can keep editing". Frames not done yet show the clip as it was.
2. The clip **keeps its background**. If Remove BG is on, too, the effect is drawn around the person without one, and Gray and Dark behind are not offered.
3. When the person was found before (Remove BG, or an earlier body effect), nothing has to be done again.
4. **Remove** in the panel's header takes the effect away. Remove BG and body effects are switched on and off separately.

The limits are those of Remove BG: people only, clips up to 60 seconds, one clip at a time, Export waits. The edges set in Remove BG (softness, size, steady, brush) also shape the effect.

The texts that said "Removing the background" while the work runs now say "Finding the person", because both tools use them (P4-13 spec → Copy).

## Photo: a row on the cut-out screen
**Body effects** under Edge softness: None, Outline, Glow, Neon, Aura; then Color and Strength. It works on whatever was cut out: a person, a pet, a thing. Undo and Redo on that screen cover it, Apply puts it in the photo, and **Save as sticker** keeps it, so a cut-out friend becomes a real sticker with a white edge.

The light is drawn inside the picture's own frame. Someone who touches the edge of the photo has no line along that edge.

## Not in it
- Effects that need arms or legs one by one (wings, a trail from the hands): Memix knows the shape, not the joints.
- Two effects at once, and keyframes on the strength.
- Drawing over words or stickers behind the person.

## Accessibility
The tool says what it does and whether it is on; a clip with an effect says "Body effects" in the timeline. Tiles are one group of choices with their names; colors have names; the slider says its percent.

## Analytics
`tool_use` with tool `body_effect`, value = the effect's id (`outline`, `glow`, `neon`, `aura`, `copies`, `shadows`, `gray_behind`, `dark_behind`); `body_effect_off` when it is removed. In a photo `body_effect` without a value, together with `remove_bg`. `bg_remove` is only sent when a background really goes.

## Phone checks (nobody ran it on a phone)
1. Someone dancing, 10 seconds, Outline and Aura: does the line stay on the person, and is the preview smooth?
2. The same clip exported: does it look like the preview, and how much longer does it take?
3. A clip with nobody in it: the message, and the clip is as before.
4. A photo of a pet: cut out, Outline, Save as sticker, use the sticker.
