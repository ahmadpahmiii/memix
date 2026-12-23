# P4-12 sticker references

Drawn by the same code the debug scenes use (`composeApp/.../debug/StickerCheckFixture.kt`), on the desktop. Nothing here ran on a GPU or phone.

- `loop-check-frames.png`: the 12 frames of `sticker-loop-check` (100 ms each, number burned in).
- `fixtures-sheet.png`: the eight still fixtures, then four frames of each moving fixture.

Expected frame for `sticker-loop-check` placed at 0.5 s (scene `sticker-loop-check`, item scale 200%): frame = floor(((t - 0.5) mod 1.2) / 0.1).

| t (s) | 0.5 | 0.55 | 1.0 | 1.65 | 1.7 | 3.2 | 5.9 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| frame | 0 | 0 | 5 | 11 | 0 | 3 | 6 |

Preview (paused, stepped) and the 1080p30 export must show the same number at each time; after trimming the start by 0.3 s the number at 1.0 s is unchanged; after Move +1 s the same numbers appear 1 s later; after Split at 2.0 s the right piece continues with no repeat or skip.
