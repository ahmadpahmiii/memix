# P5-05 desktop renders for the design review

Desktop Compose renders (3x, not a phone) of the real `ShareRow` and the real `PictureScreen`, with stand-in coloured squares for the apps' own launcher icons (on a phone they come from `PackageManager`).

- `row-6-*`, `row-3-*`, `row-1-*`: six tiles, three (WhatsApp, Gallery, More) and one (More only, the real row never has fewer than two) in en, es, hi at 100% and 200% font (`*-100`, `*-200`). At 200% the grid is two columns.
- `row-photo-5-en-100`: photo export, no Shorts tile. `row-5-instagram-removed-en-100`: one app removed, the rest keep order and icons.
- `screen-360x640-content`: the Exported screen's shape at 360 x 640, drawn tall to show the whole scrolled content (the result keeps 40%); `screen-360x800-content` at 360 x 800.

Device screenshots and the toast states are taken at phase-end QA.
