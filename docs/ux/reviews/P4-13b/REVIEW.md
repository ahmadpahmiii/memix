# P4-13b design review (11 Dec 2026)

Spec: `docs/ux/specs/P4-13-video-background-removal.md` (13b plus the 13a and 13b amendments). Evidence: the 13 desktop renders here, the refine references in `docs/qa/references/P4-13b-cutout-video/`, strings in 5 languages. Not seen (phone only): the stage with the pill, the live brush path, the cut on the checkerboard, the chip percent, the Free up space toast, the Export sheet note.

## Verdict: CHANGES (one copy fix, no layout change)

## Must-fix
1. **`cutout_video_full` breaks "errors say what to do next" and is wrong when a stroke is only cut off** (spec Copy: the cap toast; principle 5). "This clip has as many brush strokes as it can hold." gives no way out. Replace in `values*/strings.xml` of `:feature:video-editor` (request to the engineer, budget 90):
   - en: Brush limit reached for this clip. Undo a stroke to paint more.
   - id: Batas goresan klip ini tercapai. Urungkan satu goresan untuk melukis lagi.
   - es: Se alcanzó el límite de trazos de este clip. Deshaz un trazo para pintar más.
   - pt: Limite de traços deste clipe atingido. Desfaça um traço para pintar mais.
   - hi: इस क्लिप की ब्रश सीमा पूरी हो गई है। और ब्रश करने के लिए एक स्ट्रोक पूर्ववत करें।

## Calls on the builder's flags
1. **Zoom: accept for v1.** Not worth an engine-side preview crop; the sizes start at Thin and Undo is one tap. Post-launch proposal for the PM only if QA or users report imprecise edges. Spec amended (no pinch, no Fit).
2. **Tabs above View: accept.** Same as Speed, and View applies to both tabs. At 640 the first view is tabs plus View, as the spec's budget intended. Spec amended.
3. **White 50% path: accept.** It is the selection color and needs no new token. QA checks it on a light shirt and a white wall; if it vanishes, propose a darker second stroke later.
4. **Cancel full width, Secondary: accept.** 48 dp, thumb reach, never blue (Export stays the one blue action). Spanish at 200% wraps cleanly (render).
5. **True minus: accept.** QA check: TalkBack speaks "minus 3".
6. **Cancel as a new step: accept, better than the spec** (keeps edits made while it worked). Spec amended.
7. **Cap toast:** see must-fix 1.
8. **Chip percent from the first moment: accept** (the chip is output only).
9. **Softness snap at 3% with a tick: as spec.**
10. **Spoken description without the percent: accept**; the panel and banner live regions carry it (WCAG 4.1.3). Spec amended.

## Checked and fine
- Working panel: status, determinate bar, Cancel, hint all present; no spinner or looping bar. Es and Hi at 200% wrap without clipping; the Hindi lines have no fixed height.
- Edges: three sliders with defaults 30% / 0 / 50%, the center tick on Edge size, blue only on fills and Remove cut-out text (Quiet link look, as the photo). Selection is white. Privacy line at the bottom.
- Strings: all 5 languages present for every 13b key; the size words match the photo's `draw_size_*` per language; Es "Cuadros" per the 13a amendment.
- Refine references show softness, edge size and steady as specified.

## Polish (not blocking)
- At 360 dp the five brush sizes wrap to two rows with Heavy alone on the second. Acceptable (same as Draw at this width); if it looks untidy on the phone, use a 3+2 grid.
- The brush panel has no visible "Brush size" label; the tiles are self-evident, but the a11y label `cutout_video_brush_size` must be on the group.

## Deferrals for the QA list
- Pill at the stage's top, the toast pushed under it while both show, and no overlap with the status banner.
- Live brush path visible on light and dark clips; Erase and Restore both; a stroke at the 2,000-point cap shows the new toast.
- Chip percent on the timeline at clip widths near the 56 dp minimum.
- Free up space toast action opens the P1-02 flow.
- Export sheet note shown only when a cut-out exists, at 200% font in 5 languages.
- Edge size TalkBack reading; softness snap haptic.
- Edges at 640 / 800 / 915 on the phone (render matches the budget).
- Export versus preview parity numbers (spec Measured) and export time at most 3x.
