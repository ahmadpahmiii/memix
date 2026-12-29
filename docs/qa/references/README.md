# Reference renders

One image per effect, filter, transition, blend mode and mask, rendered on Android from the fixed sample project: `<spec-id>.png`. QA and the iOS port compare against these by eye.

## P4-16-framing

`make-framing-check.sh` makes the 1920 x 1080 lettered grid clip. The PNGs are the nine reference scenes (identity-fit, identity-fill, crop-square-right-fit, rotate-right-fit, flip-h-fit, all-three-fill, mixed-fit-fill, framing, overlay-crop-flip) at 540 x 960, drawn on the desktop from the planner's own numbers and `FramingMatrix` (a CPU twin, not the GPU). Pinned after the first passing device build.

## L-46-censor

`censor.png`: the same drawn picture without (top) and with (bottom) three censors of half its height: Blur, Pixelate, Black bar; a fourth, a small Blur, sits in the top right corner. Made with the app's own Android shaders in a desktop browser's GL, not by a phone; it matches the same sums on the CPU to within one color step.

## L-43-clip-animations

The animations of a main clip that fills a 9:16 canvas, drawn on a desktop from the engines' own `ClipMotion` (not by a phone): six moments of each, In and Out every 0.1 s of 0.5 s, Loop every 0.2 s of a 1 s cycle. The canvas color is black.

## P4-11-text-animations

`in.png`, `out.png` and `loop.png` are the 22 caption animations at their default settings, one row per animation in the Animate panel's order (the last row of In and Out is Typewriter or Erase on a Devanagari line, to show whole clusters), four columns: In at p = 0.25, 0.5, 0.75, 1; Out at q = 0, 0.25, 0.5, 0.75; Loop (Normal) at phase 0, 0.25, 0.5, 0.75. Each cell is a 1080 x 900 band of the 9:16 canvas at 1/4. Drawn on the desktop with Java2D from `TextAnimationFrame` (the same numbers the engine uses), Anton and Teko, so shapes, offsets, scale and reveal are exact but the letter shapes are not Android's: a CPU twin, not the GPU. The device frames at 1080p30 (`<id>-<t>.png` from an export, spec P4-11 -> Measured) are taken after the first passing device build and compared with these by eye.
