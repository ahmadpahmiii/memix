# P4-13b reference renders: video cut-out refine

CPU twin of the shader (`CutOutField.alphaOf`, same distance field, same ramp) drawn on the desktop for a synthetic head-and-shoulders mask at the model's 256 x 144 size, upscaled to 1080 x 608 over the Checkerboard (cells 12 dp at density 3). Not a phone render and not the real model's answer: it shows what each setting does and is the picture iOS has to match.

| File | Edge softness | Edge size | Steady edges |
| --- | --- | --- | --- |
| `cutout-video-soft0.png` | 0% (ramp 0.2% of the shorter side) | 0 | 50% |
| `cutout-video-soft30.png` | 30% (default) | 0 | 50% |
| `cutout-video-soft100.png` | 100% (ramp 1.5%) | 0 | 50% |
| `cutout-video-edge-minus5.png` | 30% | -5 (edge 1% in) | 50% |
| `cutout-video-edge-plus5.png` | 30% | +5 (edge 1% out) | 50% |
| `cutout-video-steady0.png` | 30% | 0 | 0% (one frame) |
| `cutout-video-steady100.png` | 30% | 0 | 100% (nine frames averaged) |

The frame-to-frame jitter of the mask is the only difference between the two Steady renders; a still can't show it, so the number is in the harness (the alpha change along the edge falls by more than 40%). The phone's reference is a frame of `cutout-refined` at the same View.
