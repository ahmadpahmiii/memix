# L-49 · More masks and speed up to 100x

Owner, 29 Dec 2026: step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Two small additions to tools that exist: the Mask panel (`P4-03b-shape-masks-and-blend.md`) and the Speed panel (`P4-09-speed.md`). Everything not named here stays as in those specs.

**Jobs:** "put my cat in a heart" and "show the whole cleaning in one second."

**Done when:** a clip is cut to a heart; a minute runs in under a second.

## Masks
The Shape row: None · Rectangle · Circle · Linear · Mirror · **Heart** · **Star** · **Triangle** · **Diamond** · **Hexagon** · **Burst**

- **Burst** is the 14-point star of a price tag or a comic "POW".
- The new six come after the four people know, so nothing moves. On a 360 dp phone the row shows four and a half tiles, which says there is more.
- They behave like Circle: one tap puts the shape in the middle, 70% of the clip's shorter side and not stretched. The four side handles stretch it, the corner handle sizes and turns it, two fingers pinch and turn. Edge softness and Invert work. Rounded corners stays Rectangle's.
- On the stage the outline is the shape itself, two-tone as before. The handles sit on the box around it, so on a Triangle the two side handles float beside its tip.
- The tile's picture and the outline on the stage come from the same points the phone's drawing uses, so they can't differ.

**Not in it:** a mask you draw yourself, a mask in the shape of a word, more than one mask on a clip, a mask that moves by itself. The research list asks for shapes only.

## Speed
| | Before | Now |
| --- | --- | --- |
| Range | 0.1x to 10x | **0.1x to 100x** |
| Tiles | 0.25 · 0.5 · 1 · 2 · 4 · 8 | and **20 · 50 · 100**; the picked tile scrolls into view |
| Slider | 1x in the middle, 10x at the right | 1x stays in the middle, **100x at the right** (the right half runs twice as fast) |
| Curve | 0.1x to 10x | the same |

- **Sound above 10x is off.** At that speed it is only a hiss, and phones refuse to stretch it that far. With Keep picked, the line under the choice says "Above 10× the clip plays without sound."
- **A clip never gets shorter than 0.1 seconds**, the same limit as trimming. The thumb stops there and a toast says why. So 100x needs a clip of 10 seconds or more.
- The Curve tab of a clip faster than 10x shows a flat line at 10x. Nothing changes until a point moves.

## Copy (en; id, es, pt, hi in the string files)
| Key | Text |
| --- | --- |
| `mask_heart` … `mask_burst` | Heart, Star, Triangle, Diamond, Hexagon, Burst |
| `speed_audio_silent` | Above 10× the clip plays without sound. |
| `explain_speed_too_short` | That would make the clip shorter than 0.1 seconds. Try a slower speed. |

## Analytics
`mask` and `speed` as before, with the new shape ids and speeds as `value`.

## Phone checks (nobody ran it on a phone)
1. Put a Heart on a clip, move it, stretch it with a side handle, turn it. Does the outline sit on the edge of the picture?
2. Edge softness at 100% on a Star, and Invert on a Burst: smooth, no lines or specks?
3. A filmed minute at 100x: does the preview keep up, or does it jump? How long does the export take? (The phone still has to read every frame of that minute.)
4. The same clip at 20x with music under it: silent clip, music fine?
5. A 5-second clip, tile 100: it stops at 50x and says why?
