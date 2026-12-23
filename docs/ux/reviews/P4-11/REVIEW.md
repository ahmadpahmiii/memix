# P4-11 design review: text animations and Looks

Reviewed 1 Dec 2026, commit 8839cd9 (WIP), against `docs/ux/specs/P4-11-text-animations-and-looks.md`. Evidence: 15 desktop renders (Looks tiles use a stand-in font renderer, no phone), the references, strings x5, the two icons, the handoff. No emulator screenshots exist yet.

## Verdict: Approved with polish (PASS). No must-fix.
Real-device checks stay open (list below).

## Builder choices
| # | Decision |
| --- | --- |
| 1 | `textAnimation` was already in both token files (written with the spec). Added `inPlusOutCut`, `lookFadeFit`, `shakeFirstSlotAtRest`, an LTR note on `reveal`; CHANGELOG row written. JSON not machine-parsed here (no shell): parse both files. |
| 2 | Icons approved. `animate` (hollow ring, flat arc, solid core 2 px clear) reads as "from here to there", clearly unlike `effects` (core with three horizontal trails) and `looks` (three bars, fat middle one). The flatter arc is fine; keep it. |
| 3 | Same-share cut accepted; spec amended. |
| 4 | Accepted; amended. |
| 5 | Accepted; keeps every loop starting at rest. |
| 6 | Accepted (LTR languages only); amended. |
| 7 | `tool_animate_click_on` accepted; hi स्पीड accepted (matches `tool_speed`, as the spec note says). |
| 8 | Accepted; `caption_bars`, `beats` stay with P4-14. |
| 9 | Accepted as the spec's floor size (P4-09 precedent). |

## Findings vs spec
- **Tab dot** (blue, on In/Out/Loop with an animation): not in the spec. Good glanceability; kept, spec amended. State is also spoken.
- **Looks sheet height:** built sheet is about 88% of the window at 640 (spec said up to 70%). The Sheet component has no 70% mode. Accepted, spec amended. Owner may veto at QA.
- **Looks grid:** 3 columns, names in `caption`, white ring on the current look, badge only on animated looks, plain tile for Classic: match. Hindi at 200% names wrap cleanly; Spanish 200% Animate panel: Clear and Done wrap under the title, Speed choice wraps to two rows: match.
- **Strings:** all `anim_`/`look_` keys present in 5 languages with placeholders intact; budgets met. Hindi hint uses "है।" (no stray space; the render gap is a font artifact).
- **Bar:** Looks is the half-visible fifth tool at 360 dp as specified. The render shows no active Animate state (it is past the visible edge): check on device.

## Deferrals for the QA list
1. **Hindi caption in Anton looks (Classic, Shout, Alert):** the stand-in render shows empty boxes for the Devanagari part of "जब BUILD PASS हो". The real renderer must fall back to the Devanagari face (Teko) as P1-10 does. If the phone shows boxes, that is a **blocking bug**.
2. Looks sheet on a phone at 640 and 800: tile pictures, badge contrast over real frames, ring on the current look, Hindi at 200%.
3. Animate panel at 640 (Duration under the fold), 800, 915; the too-short toast; Shake hint; Clear with nothing set.
4. The active Animate tool in the bar (Spanish at 200%).
5. Timeline cue and cue with keyframe badge.
6. Spec "Measured" list: preview vs export match, determinism, Typewriter/Erase on mixed scripts, Blink flash plot, 30 fps with four animated captions, LeakCanary.
7. TalkBack: tile and tab spoken names, caption description with `a11y_text_anim_state`.
8. Real-user check (owner): do Looks vs Animate make sense as two tools? Two taps for a pop-in caption; ask 3 people to make one.

## Polish (optional, not blocking)
- None required. If the stage looks too hidden behind the Looks sheet on a 640 phone, cap it with a new Sheet option (engineer request), not a new look.
