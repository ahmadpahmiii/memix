# P4-11 desktop renders

Rendered on the desktop (Compose `ImageComposeScene`, density 3, the real `ToolBarRegion`, `AnimatePanel` and `LooksSheet`), not on a phone: the bar (en, es at 200%, hi at 200%, with Animate in its active look), the Animate panel (In, Out, Loop, Shake with its hint, es and hi at 200%) and the Looks sheet (360 x 640, 360 x 800, es and hi at 200%). The look tiles draw the frame with a Skia stand-in for the engine's caption renderer (no shadow blur accuracy), so type shapes differ slightly from the phone; emulator screenshots are taken at phase-end QA.
