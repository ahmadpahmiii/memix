# Reference renders

One image per effect, filter, transition, blend mode and mask, rendered on Android from the fixed sample project: `<spec-id>.png`. QA and the iOS port compare against these by eye.

## P4-16-framing

`make-framing-check.sh` makes the 1920 x 1080 lettered grid clip. The PNGs are the nine reference scenes (identity-fit, identity-fill, crop-square-right-fit, rotate-right-fit, flip-h-fit, all-three-fill, mixed-fit-fill, framing, overlay-crop-flip) at 540 x 960, drawn on the desktop from the planner's own numbers and `FramingMatrix` (a CPU twin, not the GPU). Pinned after the first passing device build.

## L-62-effects-on-photos

`photo.png` and `cut-out.png`: the original and the 38 photo effects at full strength, on our own drawn scene and on our own sticker with a see-through background (over blue, to show the edges). Drawn on a desktop by `StillEffect`, the code both phones run. `night_vision`, `static`, `film_grain` and `vhs` have grain, always the same.

## P4-03a-blend

`blends.png`: the eight blends over one street (180 x 320 each), with four overlays: flames on black, a drawing on white, grainy paper on gray, a soft round picture. All drawn by us on a desktop from `ClipBlend`'s numbers; the graphics chip's fixed blends give the same picture within 1 of 255 in a browser's GL, also at 50% opacity.

## L-49-masks

`figures.png`: Heart; Star with 30% softness; Triangle; Diamond turned 20 degrees; Hexagon stretched to 100% by 60%; Burst. A 30 px checkerboard in a 270 x 480 frame each, drawn on a desktop by `MaskMath`; both phones' shaders match it in a browser's GL.

## L-48-voices

The twelve voices of L-48 on `P3-09b-audio-effects/source-voice.wav`, made on a desktop by `ItemAudioChain` (the shared maths; on Android the pitch is Sonic's, so Helium, Monster, Trailer and Alien sound a little different there). `voices.png`: loudness over time and spectrum, gray is the source, blue the voice.

| Voice | Length (s) | Peak (dBFS) | Loudness against the source (dB) | Spectral centroid (Hz; source 866) |
| --- | --- | --- | --- | --- |
| `helium` | 2.50 | -2.8 | -1.4 | 1650 |
| `monster` | 2.50 | -1.4 | +1.5 | 498 |
| `trailer` | 3.07 | -2.9 | -0.9 | 667 |
| `alien` | 2.80 | -2.0 | -0.7 | 1047 |
| `ghost` | 4.00 | -2.0 | +1.2 | 874 |
| `scared` | 2.50 | -4.6 | -2.8 | 863 |
| `phone` | 2.50 | -4.8 | -1.5 | 894 |
| `walkie_talkie` | 2.50 | -1.0 | +8.5 | 969 |
| `old_radio` | 2.50 | -1.0 | +3.5 | 819 |
| `underwater` | 2.50 | -8.3 | -3.1 | 562 |
| `stadium` | 4.00 | -2.3 | +0.7 | 865 |
| `choir` | 3.22 | -4.5 | -1.0 | 860 |

## L-53-clean-up-sound

Clean up sound on a made-up recording: `P3-09b-audio-effects/source-voice.wav` three times, near, far away (10 dB quieter) and near again, with a synthetic fan behind it (air, blades at 118 Hz). Made on a desktop by the shared `SoundMeter` and `SoundCleaner`. `clean-up.png`: loudness over time and spectrum. Compare a phone's export with these by ear; all numbers in dB.

| File | Pauses | Near voice | Far voice | Peak |
| --- | --- | --- | --- | --- |
| `recorded.wav` | -38.7 | -25.9 | -34.6 | -8.5 |
| `less-noise.wav` (100%) | -59.1 | -26.2 | -37.4 | -9.1 |
| `even-loudness.wav` (100%) | -30.0 | -18.9 | -19.2 | -1.0 |

## L-69-make-hd

`make-hd.png`: Memix's own drawings with words on them. Left the small picture (saved as a JPEG) enlarged the plain way, middle what the app's own code makes of it on a desktop, right the picture it was made from.

## L-68-eye-contact

`eyes.jpg`: a drawn face, no real person, in five pictures of a ten-second video. Left as filmed, middle what the app makes of it, right the same face drawn while really looking into the camera. From the top: reading beside the camera, with the head turned to one side and to the other, a blink (left alone), a far look (left almost alone). Made with the app's own numbers and Android shader in a desktop browser's GL, not by a phone.

## L-61-voice-or-music

`P3-09b-audio-effects/source-voice.wav` three times over a small tune made for this, both equally loud. Made on a desktop by the app's `VoiceFinder` and `VoiceFilter`: `everything.wav`, `only-voice.wav`, `only-music.wav`; `spectrum.png` shows them side by side. The voice comes out 14 dB cleaner; between the words the tune goes from -22 to -53 dB. Compare a phone's export with these by ear.
| `both.wav` (70% each) | -49.0 | -21.3 | -26.7 | -1.3 |

## L-54-body-effects

`effects.png`: our own drawing of a dancer with the eight body effects at their first color and strength: Outline, Glow, Neon, Aura; Copies, Shadows, Gray behind, Dark behind. Made with the app's own Android shader in a desktop browser's GL, not by a phone; the iOS kernels, run the same way, give the same picture (at most 3 of 255 apart). Aura moves: the picture is one moment of it.

## L-47-more-looks

Drawn on a desktop from the CPU twins, not by a phone; the app's Android shaders in a browser's GL match them. `scene-a.png` and `scene-b.png` are the two pictures. `effects.png`: the plain picture, then heartbeat, zoom_steps, handheld, speed_lines, neon_edges, comic, sketch, thermal, night_vision, rainbow, double_vision, bulge, pinch, swirl, ripple, kaleidoscope, four_up, nine_up, cinema_bars at 100% and their reference times. `transitions.png`: whip_left, whip_up, split, diagonal, heart, star, checker, dots, crash_zoom, newspaper, shake_cut, tv_off at 0, 20, 35, 49, 52, 70 and 85%. `filters.png`: none, golden, rose, forest, mocha, ice, cyber, instant, horror, moonlight, summer, peach, ink.

## L-46-censor

`censor.png`: the same drawn picture without (top) and with (bottom) three censors of half its height: Blur, Pixelate, Black bar; a fourth, a small Blur, sits in the top right corner. Made with the app's own Android shaders in a desktop browser's GL, not by a phone; it matches the same sums on the CPU to within one color step.

## L-43-clip-animations

The animations of a main clip that fills a 9:16 canvas, drawn on a desktop from the engines' own `ClipMotion` (not by a phone): six moments of each, In and Out every 0.1 s of 0.5 s, Loop every 0.2 s of a 1 s cycle. The canvas color is black.

## P4-11-text-animations

`in.png`, `out.png` and `loop.png` are the 22 caption animations at their default settings, one row per animation in the Animate panel's order (the last row of In and Out is Typewriter or Erase on a Devanagari line, to show whole clusters), four columns: In at p = 0.25, 0.5, 0.75, 1; Out at q = 0, 0.25, 0.5, 0.75; Loop (Normal) at phase 0, 0.25, 0.5, 0.75. Each cell is a 1080 x 900 band of the 9:16 canvas at 1/4. Drawn on the desktop with Java2D from `TextAnimationFrame` (the same numbers the engine uses), Anton and Teko, so shapes, offsets, scale and reveal are exact but the letter shapes are not Android's: a CPU twin, not the GPU. The device frames at 1080p30 (`<id>-<t>.png` from an export, spec P4-11 -> Measured) are taken after the first passing device build and compared with these by eye.

## L-16-erase-object

Erase object on a drawn picture of our own (sky, sea, sand, a lamp post, a ball, a figure; 1200 by 1500). Made on a desktop with the app's own code and the Thick brush. `before.jpg`; `paint.jpg`, what was painted; `after.jpg`, after two erases. A phone's result is made by the same code, so it should look the same.

## L-59-smooth-slow-motion

`between.png`: our own drawn scene, a ball and a figure crossing a patterned wall. Left, two pictures of a file laid over each other; middle, the picture `SmoothEffect` draws half way between them; right, the true picture of that moment. Made with the app's own movement finder and Android shader in a desktop browser's GL, not by a phone; the iPhone kernel, run the same way, gives nearly the same picture. The specks around the ball are the known limit: movement over a fine pattern.

## L-60-faces

`funny.png`: a face we drew, then the 14 ready-made faces at full strength. `retouch.png`: the same face before and after Smooth skin 60, Bright eyes 60 and White teeth 100. Drawn on a desktop by `ImagePipeline`, the code both phones run, with the points we drew the face from. No real person's face is used for these pictures, and none should be.

## L-66-light

`lights.jpg`: a face we drew, then Soft, Window, Sunset, Scary, Stage, Neon and Police. Drawn on a desktop by `ImagePipeline`, the code both phones run. No real person's face is used for these pictures, and none should be.
