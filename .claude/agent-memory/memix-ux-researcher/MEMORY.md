# memix-ux-researcher memory

Lessons for this project only, newest first. Keep under ~150 lines; prune stale items. Focus: how to get evidence here, what was already answered, findings that turned out wrong.

- 2026-12-31 · First audit (from code, saved screenshots and QA records; no emulator). Lessons:
  - **Store build and debug build differ a lot.** Read `SwitchableTool.kt` before counting tools: the store photo bar has 10 tools, the debug bar 13.
  - **Check the saved file, not only the screen.** The biggest everyday problem (a cropped photo keeps the old canvas and gets white bars) was visible in a design-review picture (`docs/ux/reviews/P2-04/80-editor-cropped-1x1.png`) and passed every check, because the spec asks for it.
  - **A label can be right for a screen reader and missing for everyone else** (the "+" on a sound row outside the editor). Check both.
  - **Sources that open from a cloud session:** `play.google.com` listings with `hl=en&gl=US` and `hl=in&gl=ID` (version, date, rating, three reviews each; Indonesian ones are far more recent). Vendor help centers and review sites were blocked; search summaries of them are second-hand, so label them.
  - The three reviews on a listing are picked by Google. They show what people complain about, never how many do.
