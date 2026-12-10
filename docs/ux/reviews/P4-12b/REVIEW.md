# Design review · P4-12b (photo animated stickers, Pause/Play, GIF export, shared Stickers sheet)

Against: `docs/ux/specs/P4-12-stickers-in-video.md`, "Photo editor changes (P4-12b)". Evidence: 13 desktop renders in this folder, strings in 5 languages, code of `PhotoExportSheet`. Not seen on a device.

**Verdict: CHANGES (one copy fix, Hindi). Everything else approved or deferred to QA.**

## Must fix
1. **Hindi unit word is wrong.** `photo_export_gif_seconds` in `values-hi` is `%1$s से`; "से" means "from/with", not seconds, and reads as nonsense in "GIF · 480 × 600 · 1.2 से". Change to `%1$s सेकंड` (matches `photo_export_gif_cut`, which already says "सेकंड"). Spec line broken: Copy, "Use the shipped word of the unit in each language".
   Other languages are fine: en `%1$s s`, id `%1$s dtk` (standard abbreviation of detik), es `%1$s s`, pt `%1$s s`. Request to engineer: edit `feature/photo-editor/.../values-hi/strings.xml:247` only.

## Builder flags
1. **256 vs 255:** resolved. `design/tokens.json` and `design/system/tokens.json` now have `paletteEntries: 256`, `maxRealColors: 255` and a note; the old `colors` key is gone (no Kotlin reads it; grep clean). "Up to 256 colors" stays: it names the GIF limit and "up to" is true. Logged in `docs/ux/CHANGELOG.md`.
2. **`photo_export_gif_seconds`:** approved except Hindi (above). Check on device that en, id, es, pt print the decimal mark of the language (1,2 s), as P2-08 sizes do.
3. **Live region at 25%:** approved. Code quantizes to quarters before the string is built, so TalkBack hears 0, 25, 50, 75 only, not every tick.
4. **Not rendered:** accepted, on the QA list.
5. **Pause/Play 48 dp disc at the stage's bottom-end corner:** matches spec. The render is on pure black so the `scrim` disc is invisible; judge contrast of the white icon over a bright photo at QA.
6. **GIF segment, facts, notices, hint:** match the spec. Segment shows only for moving visible stickers; 480 default; no Copy; Save is the whole row; big notice informational; saving label plus determinate bar in blue.

## Polish (not blocking)
- The JPG first-frame hint sits under Quality, between the slider and Size, not directly under the Format group as the spec says. It reads fine there; **spec amended to "under the Format/Quality block"**.
- With GIF selected there is a roughly 100 dp empty band above and below the "Up to 256 colors" line (the quality slot keeps the slider's height). Acceptable (avoids layout jump); tighten if QA finds it looks empty.
- Saving label ("Making GIF… 40%", disabled text on `surface-raised`) looks near 4:1. It is the P2-08 busy look; QA to measure, and if under 4.5:1 raise to `text-secondary` in all busy buttons, not just this one.
- Spanish at 200% (`export-gif-es-200.png`): the watermark card is cut off at the pinned button row (render is a static frame). QA: confirm the sheet body scrolls to the facts line and the card at 200% in es, pt and hi.

## Deferred to the QA list
- Real stage with a moving sticker: Pause/Play position, no overlap with open panels, starts paused when system animations are off, 4-at-once limit explanation.
- Photo Stickers sheet after the move to the shared sheet: packs row, WhatsApp packs, empty state with Remove background / Add photo, Add from your files row.
- Exported GIF screen: loops, tap to pause/play, TalkBack action "Pause"/"Play", status pill "Saved to your gallery · GIF · 480 × 600", Share with `image/gif`.
- Real-phone checks from the spec's Measured list: 20 fps / 5 cs / loop 0, cut at 10 s, watermark on every frame, 720 px estimate within 40%, cancel deletes the partial file with the "Export stopped." toast.
- Decimal mark and unit word in the facts line, per language.

## Amendments made
- `design/tokens.json`, `design/system/tokens.json`: gifExport palette keys (above).
- Spec: hint placement wording (below).
