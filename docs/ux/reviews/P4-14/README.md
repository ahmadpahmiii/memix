# P4-14 · Meme shortcuts: desktop renders

Desktop (Compose, Skia) renders of the new UI at 3x density, made with a throwaway harness (not in the repo); no emulator was available. 360 dp wide.

- `main-bar-*`: the main tool bar with Top & bottom after Text and Beats after Voiceover (100%, es and hi at 200% font).
- `beat-bar-*`: the beat bar: Close, the Tap beat pad, Previous, Next and the start of Remove (100%, id, es and hi at 200%).
- `top-*`, `bottom-*`: the Top & bottom entry bar: step 1 empty (Skip), step 1 with text (Next), step 2 (Done), and es and hi at 200%.

Not rendered here (needs the device): the picker's "+ Zoom" switch, the ruler's markers, the lines through the lanes, the landed sound and zoom. Those are in the P4-14 device checks (`docs/qa/phase-4/engineer-hand-checks.md`).
