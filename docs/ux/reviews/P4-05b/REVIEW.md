# Design review · P4-05b Templates: slot area, Open in editor, arrival toast

Reviewed: commits e185f62 and 1657dd3; spec `docs/ux/specs/P4-05-templates.md` (05b); desktop renders in this folder (en, es, hi at 100% and 200%); `TemplateSlots.kt`, `OpenBar.kt`, strings in 5 languages.

**Verdict: Changes requested** (one must-fix, the rest is polish).

## Must fix

1. **The busy button reads "Getting the template… 40%%"** (`open-getting-40.png`). The resource has `%1$d%%` in all five languages, and Compose resources print `%%` as written (the video-editor strings file already notes this: use a single `%`). Breaks spec line "Getting the template… 40%" and shows a visible typo on the one button the user waits on. Change `templates_getting` to a single `%` in every language:
   - en: `Getting the template… %1$d%`
   - id: `Mengambil template… %1$d%`
   - es: `Obteniendo la plantilla… %1$d%`
   - pt: `Baixando o modelo… %1$d%`
   - hi: `टेम्पलेट ला रहे हैं… %1$d%`

   Check the renders again after the change. (If the rendering differs on the Android device, the single `%` still holds: Compose resources do no escaping.)

## Builder's choices, judged

- **72 dp `pack-row-height` for slot rows: accepted.** The row is a thumbnail, a name and a second line, the same shape as the packs row; a second token would hold the same value. I widened the token's usage text (tokens.json, DESIGN_SYSTEM.md) so the reuse is documented. Kotlin name unchanged.
- **Standard button height (48 dp) instead of 56: accepted.** Every Primary button in the app is 48 dp; one odd 56 dp button would look wrong next to the rest. Still meets the 48 dp target and sits at the thumb. The spec is amended.
- **Caption maximum 100, counter from 80: matches the spec** (counter reads "93/100" through `text_entry_count`). Counter is `caption` `text-muted`, end aligned: fine.
- **Duration chip at fixed font scale: accepted** (a badge on a fixed 56 dp picture; `0:05` is clean at 200% in `area-hi-200.png`). The row text around it still scales, so large-font users lose nothing. The chip text is a decorative duplicate of the row's spoken label only if the label includes the length; see polish 3.
- **Arrival toast "Press play to see your meme. Everything is editable.": approved,** verb first, says what to do and that nothing is locked. Translations read naturally (es "Dale a reproducir" is informal tú, consistent with the app; pt "Toque em reproduzir" is fine).

## What passes

- Slot area follows the spec: heading, 72 dp `surface` rows with `radius-lg`, 56 dp `radius-sm` thumbnail, `create` on empty, "Tap to change" on filled, chevron, notes in `label` `text-secondary` under the row, one note at a time.
- Failed pick keeps the row empty with the note (`slots-pick-failed.png`); long-clip note wraps cleanly.
- Pinned bar: `canvas`, hairline top, `space-4` padding, busy look is `surface-raised` with `text-secondary` label and a determinate bar. The failed line sits above the button and wraps to two lines. Opening state is inert and grey, as specified.
- No outlines, no gradients, no v1 colors; blue is used only for the one main action. Selection colors are not involved.
- 200% font: es title wraps to three lines and the summary to two; Hindi rows and notes wrap without clipping and Devanagari line height is fine; the pinned button stays on screen with its label intact. At 200% the slots start under the fold, as the spec budget accepts.
- Accessibility: rows are one button with a spoken label (name, position, state); caption fields speak count and limit; the failed line is a polite live region; "Template ready" is announced when the download finishes; progress carries a state description.
- Copy for `templates_open_failed`, `templates_storage_full`, `templates_slot_failed` in all 5 languages is correct, says what happened and what to do, and fits the budgets. `templates_slot_failed` matches the spec word for word.

## Optional polish

1. `templates_storage_full` en "Free some and try again." reads as if "some" is missing its noun. Suggested (all five):
   - en: `Not enough space. Free up some space and try again.`
   - id: `Ruang tidak cukup. Kosongkan sedikit ruang lalu coba lagi.`
   - es: `No hay espacio suficiente. Libera espacio e inténtalo de nuevo.`
   - pt: `Sem espaço suficiente. Libere espaço e tente de novo.`
   - hi: `जगह कम है। कुछ जगह खाली करें और फिर कोशिश करें।` (keep)
2. In `area-hi-200.png` the danda in the note ("होंगे ।") renders with a gap before it; the strings have no space, so it is the fallback font. Check on the device; if it shows there, it is a font-fallback request to the engineer for the Hindi body face.
3. The thumbnail's duration chip is invisible to TalkBack when the row label is replaced; make sure the filled row's spoken label includes the length ("Your reaction, filled, 0:05"), or the chip's information is lost. Low risk.
4. Hindi hint uses "दबाएं"; the rest of the app uses "दबाएँ" in places. Pick one at the P5 native read.

## Files changed by this review

- `/home/user/memix/docs/ux/reviews/P4-05b/REVIEW.md` (this file)
- `/home/user/memix/design/tokens.json` (usage of `pack-row-height`)
- `/home/user/memix/docs/DESIGN_SYSTEM.md` (same row)
- `/home/user/memix/docs/ux/specs/P4-05-templates.md` (bottom bar button height 48 dp)

Token usage text only; no value changed, so no Kotlin change and no CHANGELOG entry of substance. Sync to design canvas: none needed.
