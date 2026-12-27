# L-19 to L-21: color tools

Drawn on a desktop with the shared code every output uses (`ImagePipeline`, `ColorGradeMath`), not the phone's GPU. Compare by eye.

- `adjust.jpg`: every Adjust tool at its lowest and highest value, and Auto.
- `mix.jpg`: Hue +100, Saturation -100 and Lightness +100 for each of the eight colors; an S curve on each channel; a curve upside down; each wheel.
- `ramp.jpg`: a gray ramp and all hues under strong settings. Grays must stay gray: measured, a color mix moves a gray by at most 1 of 255.

Photos: Eileen Collins (NASA, public domain) and a coffee cup (Pikolo Espresso Bar, CC0), both from scikit-image. They are not in the app.
