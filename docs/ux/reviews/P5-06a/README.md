# P5-06a renders (desktop, Compose + the real tokens and string resources)

Made 16 Dec 2026, re-rendered after the design review fixes (pt "Adicionar dos arquivos", the canvas toast filled with "9:16") with a throwaway JVM harness (not in the repo) at 360 dp wide, density 2, font scale 1.0 and 2.0, for en, id, es, pt and hi.

- `export-failed-encoder-<lang>-<100|200>.png`: the failure screen of Export (real `PictureScreen`, `Title`, `Button` and the real `export_fail_*` strings). Checks the Hindi two-line headline.
- `exporting-<lang>-<100|200>.png`: the Exporting screen layout with `export_progress_title`. Re-rendered after the design review: hi "एक्सपोर्ट जारी" is one line at 200%.
- `long-core-strings-<lang>-<100|200>.png`: the strings of `:core:ui` that grew or are longest (Replace, Add text, Adjust, unsaved changes, sticker import, watermark notes), as tool titles and body text.

These are stand-ins: the editor tool bars, the transition tiles and the sticker-pack screens were not rendered on the desktop (their modules need the phone's media stack). Device checks for them: `docs/qa/phase-5/engineer-hand-checks.md` -> P5-06a.
Found: nothing clipped in these renders at 200% in any language; the only non-fit is the known over-budget list in `docs/ux/localization/review/<lang>.md`.
