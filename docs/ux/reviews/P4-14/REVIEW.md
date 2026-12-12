# Design review · P4-14 Meme shortcuts

Reviewed 12 Dec 2026: commits eb985bf, 7fe5df4, c44544f against `docs/ux/specs/P4-14-meme-shortcuts.md`, desktop renders in this folder, and the code for the unrendered parts. Evidence is the renders plus code reading; nothing here was seen on a device.

## Verdict: Changes requested (two small must-fixes, both quick)

The design is faithful to the spec. The main bar, beat bar, entry bar, strings in five languages and marker drawing all match. The must-fixes are one accessibility gap (silent success for screen-reader users) and the hardcoded sizes.

## What matches the spec
- **Main bar** (`main-bar-*`): Top & bottom after Text, Beats after Voiceover. The `caption_bars` icon (frame with two bars) reads clearly and differs from Text. Labels wrap to two lines as planned.
- **Beat bar** (`beat-bar-*`): Close, divider, the 120 dp pad (`surface-raised`, `radius-md`, icon over label), Previous, Next, Remove partly visible. Pad label is `text` on `surface-raised`. The `beats` icon matches the spec drawing. Spanish "Marcar", id "Ketuk beat" and Hindi "बीट टैप करें" all fit, with no clipping at 200% (Hindi line height is fine).
- **Pad behaviour** (`BeatBar.kt`): the tap acts on touch-down, with a SegmentTick and a 120 ms brighten. Enter and a screen-reader click both add a marker. It has a focus ring.
- **Ruler markers** (`TimelinePainter.kt`): a down triangle on the baseline, 8 by 6 in `text-secondary`, 12 by 9 in white when selected, only visible ones drawn. The lines through the lanes draw only while the beat bar is open. The 48 dp target on the ruler is wired.
- **Picker switch** (`PickerZoomSwitch.kt`): chip look, white with `on-primary` when on, `Role.Switch`, spoken name contains the visible "Zoom" (SC 2.5.3). It drops under the title from font scale 1.5 and is hidden with an empty project. This matches the spec.
- **Strings**: all P4-14 keys exist in en, id, es, pt, hi and match the spec drafts. The extra `beat_close_a11y` and `*_unnamed` keys are fine.
- **Top & bottom** entry bar: Skip, Next and Done, placeholders per step. Spanish "Siguiente" fits at 200% (`top-text-es-200.png`); Hindi at 200% is fine.

## Builder choices
1. **Hint as a toast: accepted.** It is simpler, and the stage has no free slot. Condition: it should stay about 4 s. `BEAT_HINT_MS` exists in `MemeShortcutCatalog` but nothing reads it, so the hint probably uses the default toast time. Polish P1.
2. **Back closes the bar first; opening pauses: accepted.** Pausing is right, because the hint says to press Play and a video running on open would drift the first taps. Written into the spec.
3. **Zoom-skipped after the spoken line: accepted.** The sentence starts "Sound added." and TalkBack also says the landing line, so it hears "added" twice. Harmless; leave it.
4. **No IME action key on the multi-line field: accepted.** A meme often wants a line break, and the button sits next to the field. Written into the spec as replacing the action-key rule.
5. **Switch drops at 1.5x and hides when empty: accepted** (it is the spec).
6. **Known limits:**
   - **No marker nodes and no "N markers added": the announcement is a must-fix, the nodes are not.** With the pad, Previous, Next, Remove and the playhead's "Add beat marker here" action, every function has a non-visual route. But a screen-reader user who double-taps the pad hears nothing, and a too-close tap is ignored silently. They cannot tell what happened. See must-fix 1.
   - **Markers closer than 6 dp overlap: accepted.** They read as a run of triangles, which is what the spec intended.
   - **No dimming past the end: accepted as polish.**
7. **Main-bar order: accepted** (it is the spec). Check at QA that Add media is still reachable at 200% font, where the scroll is longer.

## Must-fixes for the engineer
1. **Say what the pad did.** A beat marker is added with no spoken feedback (spec Accessibility: "A tap-along session ends with a polite 'N beat markers added'").
   - Add a **spoken-only** polite message (`showToast(..., spokenOnly = true)`) after a paused add: `a11y_beat_added_at`.
   - Add one at the end of a run (`endRun` when `runCount > 0`) using the existing `a11y_beats_added` (%1$d). The string is in the spec but is not in the resource files.
   - `a11y_beat_added_at`, with %1$s the spoken time as P1-04:

   | Lang | `a11y_beat_added_at` | `a11y_beats_added` |
   | --- | --- | --- |
   | en | Beat marker added at %1$s | %1$d beat markers added |
   | id | Penanda beat ditambahkan di %1$s | %1$d penanda beat ditambahkan |
   | es | Marca de ritmo añadida en %1$s | %1$d marcas de ritmo añadidas |
   | pt | Marca de batida adicionada em %1$s | %1$d marcas de batida adicionadas |
   | hi | बीट मार्कर %1$s पर जुड़ा | %1$d बीट मार्कर जुड़े |

   If the run holds exactly 1 marker, use `a11y_beat_added_at` in the run's end too. Do not say "1 beat markers".
2. **Remove the hardcoded sizes** (the design-token rule: no literals in screens). I added three tokens, `chip-height` (36), `beat-pad-width` (120) and `beat-pad-height` (56), to `design/tokens.json`, `design/system/tokens.json` and DESIGN_SYSTEM. Please add `MemixSize.chipHeight`, `beatPadWidth` and `beatPadHeight`, then use them in:
   - `PickerZoomSwitch.kt` line 56 (`36.dp`),
   - `BeatBar.kt` lines 136 and 137,
   - `core/designsystem/.../component/Chip.kt` line 40 (`36.dp`), which has the same literal.

## Optional polish
- Wire `BEAT_HINT_MS` (4 s) to the hint toast, or delete the unused constant.
- Dim the part of the lanes past the end of the video where markers sit (the `scrim` wash, spec States).
- Clear all uses `Delete` in the default tool tint; the spec wanted `text-secondary` and it looks the same as the others in the render, so no change is needed. Only check it is not `danger`.
- The step-2 label change in the entry bar has no live region. Check with TalkBack that the field name is spoken on Next; if not, announce `quick_caption_bottom_hint` once.
- Marker nodes (`a11y_beat_marker`, actions Select and Remove) as a follow-up ticket for the PM; not blocking.

## Files I changed
- `/home/user/memix/design/tokens.json` and `/home/user/memix/design/system/tokens.json` (three size tokens)
- `/home/user/memix/docs/DESIGN_SYSTEM.md` (three token rows)
- `/home/user/memix/docs/ux/CHANGELOG.md` (the log row, marked sync to design canvas)
- `/home/user/memix/docs/ux/specs/P4-14-meme-shortcuts.md` (an "Amendments from the design review" section)
- This file.

## Unrendered states QA must see on a device
1. **Picker:** the "+ Zoom" switch off and on at 360 dp; Spanish and Hindi at 200% (the switch under the title); TalkBack reads "Add a zoom punch with each sound, switch, on". The state is kept after the sheet closes and reopens, and is off after the editor is reopened.
2. **Landing:** sound and zoom both bonk, one Undo removes both, the Effects lane slides in, the spoken line is "{name} and zoom added at {time}".
3. **Refusal:** with three overlapping effects, the sound alone and the message, with no double announcement that sounds wrong.
4. **Ruler markers:** normal, selected (larger and white), at the default zoom and zoomed out with 60 markers; the lines through the lanes only while the beat bar is open; a tap on a triangle selects it.
5. **Beat bar on the phone:** a tap-along at 120 BPM, with the first-visit hint (how long it stays), Back closing the bar, play paused on open, and the snap of a dragged sound to a marker.
6. **Top & bottom:** the landed pair on two text lanes with the bottom selected; Classic caps keyboard; the field name spoken at step 2.
7. **TalkBack:** the pad's double-tap and the spoken confirmation after must-fix 1.
8. **Main bar at 200% font:** Add media still reachable.

Owner decision needed: none.
