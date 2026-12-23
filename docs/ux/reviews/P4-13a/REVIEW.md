# Design review · P4-13a (video background removal for people)

Reviewer: ux-designer, 10 Dec 2026. Against the 13a part of `docs/ux/specs/P4-13-video-background-removal.md`. Evidence: the 24 desktop renders, the README, the five `values*/strings.xml` and `ToolPanel.kt`. No phone or emulator evidence exists yet, so the stage, the bars and the clip chip are judged at phase-end QA.

## Verdict: Approved with polish (one must-fix, below)

The panel, the status text, the View choice, the four failure cards and the copy all match the spec; all five languages are present. Layout, tokens (white selection, blue only on Quiet text and the failure card's one Primary) and 200% behavior look right in every render except the one below.

## Must-fix (1)

**1. Spanish "Listo" splits into "List/o" at 200% (`ready-es-200.png`).** It breaks Spec "Long content: title-row buttons wrap" and Principle 6 (works at 200% font scale). It is a shared-component bug, so fix it in `ToolPanel`, not in the panel.

Cause: in `ToolPanel.kt` (the `headerActions != null` branch) the actions are one `Row` inside the `FlowRow`. The `FlowRow` wraps that `Row` as a whole, but the `Row` can't wrap, so Done gets only the width Remove cut-out leaves.

Fix (request to the principal mobile engineer, `core/designsystem/.../ToolPanel.kt`):
- Make the inner `Row` a `FlowRow(horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically)`. Remove cut-out and Done then wrap onto separate lines when they don't fit.
- Give the Button label `maxLines = 1` and `softWrap = false`, so a word never splits mid-word (it should reflow to another line, not break inside the word).
- Re-render `ready-es-200.png`. Done must read whole. The Green screen panel's Turn off gets the same fix.

No copy change is needed (id, es, pt, hi are fine).

## Builder choices

| # | Decision | Why |
| --- | --- | --- |
| 2 | Pill and banner on the Toast: **accept for 13a** | The spec's banner is already "Toast look". The pill is `surface-raised`, which is what the Toast uses. Remaining gap: the pill should sit at the stage's top, not share the bottom slot. Deferred (QA list, check on a phone; a real pill is polish at 13b). |
| 3 | "Tablero": **change to "Cuadros"** | "Tablero" means "board" and doesn't say "transparency". "Cuadros" is plain, short, and is what editors show. Copy: es `Cuadros`. Keep id "Papan catur", pt "Xadrez", hi "चेकरबोर्ड". Polish item, a one-word string change (`cutout_video_view_checkerboard`, es). |
| 4 | No Cancel in 13a: **accept** | The spec puts Cancel in 13b. Undo cancels. |
| 5 | Model bundled, so OFFLINE and Preparing never show: **accept** | Better than the spec. The offline and preparing strings stay as dead copy until the model is ever downloaded. |
| 6 | Threshold-and-ramp edge: **accept for 13a** | The distance ramp (Edge softness) is 13b. Check the edge on a hair shot at QA. |
| 7 | Critical heat fails the job: **accept** | A failure with the "can't remove right now" card (Try again) is a way out. Log `bg_remove` `reason: thermal`. Spec amended. |
| 8 | Full phone shows a plain toast: **accept**, defer the action | The copy already says "Free up space and try again". The system action is a 13b/QA-list item. |
| 9 | Clip chip is icon only: **accept** | The percent shows in the panel and the stage banner. Per spec the chip shows the percent while processing; moved to 13b. Spec amended. |
| 10 | Checkerboard view draws an overlay as a full-frame Fit main clip: **accept** | It is an inspection view ("Showing this clip only"). Spec amended. QA: check a cropped or framed overlay shows sensibly. |

## Other observations (polish, no action now)
- `ready-360x640.png` shows no visible "View" label above the choice. The spec lists the label; keep it as the accessibility label at least (check TalkBack at QA).
- Hindi (`working-40-hi-200.png`, card renders) has comfortable Devanagari line height, no clipping, and a11y copy is fine.
- Quiet "Remove cut-out" is blue text; that matches the photo panel and the one-blue rule (it is not the one Primary).

## Deferrals for the QA list
1. Stage on the checkerboard: wall at least 98% transparent, person at least 98% opaque (Measured, `cutout-video-check`).
2. The tool in the three bars, its active look, absent on photo clips; Spanish at 200%.
3. Clip chip (icon) at 56 dp and wider, and its position next to the retime chip, duration badge and keyframe badge.
4. Pill position and banner at 360 x 640 over the real stage; the banner fades in only after 1 s with the panel closed.
5. Toasts over the stage: main-clip hint, 70 s refusal, full phone, export busy.
6. Heat: the pause and resume path, and the critical-heat fail card.
7. Edge quality on hair, a 60 fps clip, a person leaving the shot (0.3 s hold), 30 fps preview on the owner's phone.
8. TalkBack: focus order, live-region cadence (at most every 25%), the "View" label.
9. Re-render `ready-es-200.png` after the ToolPanel fix; Hindi at 200% on the same panel.
