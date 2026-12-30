# P4-03a · Blend

Owner, 29 Dec 2026: step 3 of `docs/ux/research/2026-12-29-capcut-all-features.md`. The tool was designed on 17 Nov with the shape masks (`P4-03b-shape-masks-and-blend.md`) and waited because Android's video library seemed unable to mix one layer differently. It can (Behind the panel, below). This spec replaces the Blend part of the old one.

**Jobs:** "put this fire on my cat without the black box", "draw on my video with a photo of my drawing", "make it look like old film."

**Done when:** each blend looks like its picture in `docs/qa/references/P4-03a-blend/`, in the preview and in the saved video.

## Where
**Blend**, the fifth tool of a selected overlay (video or photo): Position · Opacity · Delete · Layout · **Blend** · Animate … Not on main clips (nothing is beneath them), captions, stickers or sounds.

## The panel
A row of eight tiles, the picked one white, and under it one line that says what the picked one is for. A tap applies at once and keeps the video playing, so the mix is seen. One tap is one undo step, "Blend".

| Tile | Line under the row | Recipe (u beneath, v the overlay, 0 to 1, per colour) |
| --- | --- | --- |
| Normal | Covers what's beneath it. | v |
| Screen | Black goes away. For fire, smoke and sparkles. | u + v − u·v |
| Multiply | White goes away. For drawings and text on paper. | u·v |
| Add | Adds its light. For glow and light leaks. | u + v, at most 1 |
| Lighten | Keeps the lighter of the two. | the larger |
| Darken | Keeps the darker of the two. | the smaller |
| Texture | Gray goes away. For paper, grain and scratches. | 2·u·v, at most 1 |
| Exclusion | Black goes away, white flips the colors beneath it. | u + v − 2·u·v |

- Screen and Multiply come first: one takes away a black background, the other a white one. That is most of what people want.
- **Opacity, masks, green screen and Remove BG count first**: where the overlay is see-through it fades towards the value that changes nothing (black for Screen, white for Multiply, middle gray for Texture).
- Animations and keyframes keep working; the blend itself is not keyed.
- While a finger moves the overlay, the picture under the finger is the plain one; the mix is back on release.
- Split and Duplicate copy the blend, Replace keeps it.
- TalkBack and VoiceOver say "Blend: Screen" after the mask in the clip's description.

**Not in it:** Overlay, Soft light, Hard light and Difference. The phone's graphics chip can't do them as a fixed blend, and Media3 lets us set only that. Texture does the job people use Overlay and Soft light for; Exclusion looks close to Difference. Blend for photo layers in the photo editor is a separate wish.

## Behind the panel
- `ClipBlend` (`:core:model`) holds five numbers per blend; both phones compute `beneath·u + above·v + product·u·v + apart·|u − v|`.
- **Android:** Media3's compositor has one fixed blend, but asks each layer for its opacity on the graphics thread right before drawing it. `LayerBlend` sets the blend there; `BlendEffect`, the overlay's last pass, fades the picture first. The preview and the export share this code.
- **iPhone:** `blend.cikernel`.
- Drafts: schema 36, `MediaClip.blend`.

## Analytics
`tool_use` with `tool: "blend"` and the blend's id as `value`.

## Phone checks (nobody ran it on a phone)
1. A video of fire or smoke on black over a clip, Screen: does the black go away in the preview, and in the saved video, too? If it stays, the order of calls inside Media3 is not what we read; tell us before anything else. **Check this again after every Media3 update.**
2. Darken and Lighten on the oldest phone you have: do they mix, or does the overlay cover the video?
3. Two overlays above each other, one Screen and one Normal, plus a caption: is only the Screen one mixed?
4. Drag the Opacity slider of a mixed overlay from 100% to 0%: does it fade away smoothly?
