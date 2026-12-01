# Reference renders

One image per effect, filter, transition, blend mode and mask, rendered on Android from the fixed sample project: `<spec-id>.png`. QA and the iOS port compare against these by eye.

## P4-16-framing

`make-framing-check.sh` makes the 1920 x 1080 lettered grid clip. The PNGs are the nine reference scenes (identity-fit, identity-fill, crop-square-right-fit, rotate-right-fit, flip-h-fit, all-three-fill, mixed-fit-fill, framing, overlay-crop-flip) at 540 x 960, drawn on the desktop from the planner's own numbers and `FramingMatrix` (a CPU twin, not the GPU). Pinned after the first passing device build.
