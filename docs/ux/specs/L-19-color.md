# L-19, L-20, L-21 · Color

Owner, 27 Dec 2026 (2B: every color tool before launch). Research: `docs/ux/research/2026-12-27-upload-quality-and-color.md`. Replaces the Adjust tab of P2-04 and P4-07 in **both** editors; the rest of those specs stands. Copy is in the string resources, in all five languages. Pictures: `docs/ux/reviews/L-19/`.

## Job
"Make the colors look the way I want", with Premiere's tools and one thumb: one tool on screen at a time, the picture always visible, nothing to learn before the first good result (Auto, or a filter).

## The panel
- **Name:** the video editor's tool is now **Color**. From the main bar a second line under the title says "All clips" (a screen reader hears "Color, all clips"). The photo editor keeps Edit photo.
- **Tabs** (`Tabs`, scrolls sideways): Filters, Adjust, Color mix, Curve, Color wheels; the photo editor adds Deep-fry. A tab with something set on it has a dot, so a change you can't see isn't forgotten.
- **Header:** hold-to-compare, Reset (the open tab only), Done.
- **Hold to compare** (`compare` icon, 48 dp): while held, the picture is shown without its color edits. A screen reader gets a switch, "Show the original colors", with on and off spoken. An edit, Done or Back ends it. It changes nothing in the project.
- **Undo:** each slider, point or wheel release is one "Adjust" step; Auto is one step; a filter tile is one "Filter" step.

## Adjust (L-19)
- **One slider** for the picked tool, and the tools as chips under it: Brightness, Contrast, Highlights, Shadows, Whites, Blacks, Saturation, Vibrance, Warmth, Tint, Fade, Sharpen, Vignette. A chip whose tool is set shows its value ("Highlights -40") while another is picked.
- Ranges: -100 to 100, except Fade, Sharpen and Vignette, 0 to 100. The slider snaps to 0.
- **Auto** (Secondary button, first in the row; busy until the picture has been read): stretches a flat picture, lifts dark shadows or calms bright parts, wakes up dull colors, takes out a slight color cast. It sets Highlights, Shadows, Whites, Blacks, Vibrance, Warmth and Tint and leaves the rest. On all clips it reads the clip the filter tiles show (the one under the playhead when the panel opened) and sets every clip the same.

## Color mix (L-20)
Eight color swatches (red, orange, yellow, green, light blue, blue, purple, pink), then Hue, Saturation and Lightness for the picked one. Hue goes as far as the neighbouring color (60 degrees). Grays don't change.

## Curve (L-20)
Chips All, Red, Green, Blue and a curve (`curve-graph-height`, so chips and curve fit the panel of a 360 × 800 phone) with five white points, from dark (left) to bright (right). A finger anywhere in a point's column moves that point up or down; a double tap puts it back. Five fixed points instead of free ones: no point to hit, add or lose on a small screen, and each has a name for a screen reader (Blacks, Shadows, Midtones, Highlights, Whites).

## Color wheels (L-21)
Chips Shadows, Midtones, Highlights, one wheel at a time: drag toward a color, double tap for the middle, and a Brightness slider beside it. A screen reader hears the nearest color and how far ("Blue 43%") and gets "More red", "More green", "More blue" and "Reset"; the arrow keys move it too. The ring of color is content, like a swatch, not a gradient in the chrome.

## Add a LUT (L-21)
- **Where:** the last tile on the Filters strip, "Add a LUT". It opens the phone's file picker; a 3D `.cube` file (2 to 65 points a side, the kind Premiere, Resolve and look shops write) becomes a tile right after None, named after its file, and is put on at once with an Intensity slider.
- **A file that isn't one:** a toast, "Memix can't read that file. Pick a 3D LUT file (.cube)."
- **Remove this LUT** (Quiet button, shown while the user's own LUT is on) takes it off the strip and off what the panel is acting on. Other drafts that use it keep it.
- The LUT is saved on the phone only. The word is LUT, as in CapCut, because "look" already names the text styles. Nothing is uploaded.

## What isn't in it
Picking a color by tapping the picture, histogram and scopes, color per keyframe, 1D `.cube` files.

## Accessibility
Every slider, point and wheel has a name, a value and keyboard steps of 10. The chips and swatches are single-choice groups. All targets are 48 dp or more; a curve column is as tall as the curve.
