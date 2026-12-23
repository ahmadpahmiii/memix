# Design review · P4-12a Stickers in video

Reviewer: ux-designer, 1 Dec 2026. Against `docs/ux/specs/P4-12-stickers-in-video.md` (video part). Build: commit 6738a67 (WIP snapshot). Evidence: the desktop renders in this folder (not the phone), the references in `docs/qa/references/P4-12-stickers/`, the strings in all 5 languages, the handoff. Emulator screenshots come at phase-end QA.

Looked at closely: sheet (My stickers 640 and 800, hi 200%, pack with credit, es pack 200%, empty with packs), sticker bar (en, hi 200%), a Hindi toast. The rest (other toasts, loading/failed/offline, opacity panels) were checked by file name and README only; QA re-checks them on device.

## Verdict: CHANGES (one must-fix, then Approved with polish)

## Must-fix
1. **Import row icon alignment (flag 8).** At two or three text lines (Hindi at 200%) the `folder` icon sits bottom-aligned, beside the hint line. Spec: icon beside the label block. Fix: `Row(verticalAlignment = Alignment.CenterVertically)` so the icon centers on the whole text block at any line count. Check Hindi and Spanish at 200%.

## Polish (not blocking)
1. **No-break space before "MB"** in `stickers_import_hint` in all 5 languages (U+00A0 between `%1$d` and `MB`), so Hindi 200% doesn't leave "15" alone at a line end. The same for `stickers_import_too_big` (`%1$d MB`).
2. The Hindi toast shows a space before the danda; the strings have none, so it is the renderer's shaping. Re-check on the phone.
3. The fixture pack names are English in every language (debug only; fine).

## Builder flags: my calls
| # | Flag | Call |
| --- | --- | --- |
| 1 | Stickers draw under captions, over overlays | Accept. Captions stay readable; a sticker sits on a photo overlay. Spec amended. |
| 2 | Lane item shows the word "Sticker", not the picture | Accept for now; QA list. It breaks the spec's picture-in-item line, but a black-matted thumbnail is worse. Needs an alpha-safe path (PNG tile) in P4-12b or P4-15. Spoken name is unaffected. Spec amended. |
| 3 | Pack loading and failed states unreachable | Accept. QA checks them at P4-15. |
| 4 | Empty My stickers keeps the import row above the message | Accept; better than the spec (one entry point, same as the non-empty sheet). Spec amended. |
| 5 | Drag stand-in shows the first frame | Accept (nothing loops in chrome). |
| 6 | Ratio change doesn't re-fit stickers | Accept; size is relative to the shorter side and positions are normalized, so stickers stay in frame. QA: change ratio with a sticker in a corner and confirm it stays visible. |
| 7 | Photo editor keeps its own sheet | Accept until P4-12b; the two must look the same (QA compares). |
| 8 | Hindi icon alignment | Must-fix 1. |

## Checked and fine
- Tab row: white selected text and underline (selection is white), no blue on the sheet; scrolls at 200%.
- Import row: `surface-raised`, 56 dp min, hint `text-secondary`; grows to three lines in Hindi without clipping.
- Animated chip: top-right `scrim` with `play`, first frame only; 3 columns, two rows whole at 640.
- Credit line "By ..." under tabs for a pack, none on My stickers.
- Sticker bar: Position, Opacity, Delete whole beside Close at 360, also at Hindi 200%. Delete in the danger color as other bars.
- Strings: all copy keys match the spec's drafts in en, id, es, pt, hi, with the shipped Overlay word (Superposición, Sobreposição). `a11y_*` keys present.

## Deferrals for the QA list
- Lane picture for stickers (alpha-safe thumbnail), see flag 2.
- Pack loading and failed states, with real packs (P4-15).
- On device: tile first frames with real GIF/WebP; Hindi/Spanish 200% sheet with TalkBack order (title, tabs, import row, tiles); fifth-animated toast; import failure toasts from the real picker; sticker ordering under captions; ratio-change check; 30 fps with four animated stickers; the sync measurements in the spec's Measured section.
