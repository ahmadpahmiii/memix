# Design review · P5-02 rewarded watermark row

Reviewed 14 Dec 2026: WIP commits 0a69dc3 and 7b3ca09, `ExportWatermarkRow` in `:core:ui`, both export sheets, the five string files, and the 32 desktop renders in this folder (en, es, hi at 100%; es, hi at 200%; photo variants; six states).

Evidence limit: desktop renders, not a device. Reduce motion, TalkBack and the real ad are for QA.

## Verdict: CHANGES (two small must-fixes, then approved)

Layout, tokens, states and copy follow the spec. No outline, shadow, gradient or v1 color. One blue button per sheet holds (Remove and Try again are Quiet). The container has no press state. Rows below do not animate. Everything wraps and nothing is cut at es and hi 200%.

## Must-fix for the engineer

1. **"Loading ad…" is not announced** (spec → Accessibility: "announced politely when it appears"). The live region wraps only the text column in `RowText`. The busy button is a sibling, outside it, so TalkBack says nothing when the label turns to "Loading ad…". Fix: give the Loading button `Modifier.semantics { liveRegion = LiveRegionMode.Polite }`. Do not set a custom `contentDescription`; the label is its name.
2. **Done check icon is 16 dp, spec says 20.** Decision on builder choice 1: no new token. `icon-medium` already is 20 px (`MemixSize.iconMedium` exists in `MemixTokens.kt`), so `Icon(MemixIcons.Check, null, MemixColors.success, size = MemixSize.iconMedium)`. I widened the `icon-medium` usage in `tokens.json` and DESIGN_SYSTEM to cover this, and logged it in `docs/ux/CHANGELOG.md`. No Kotlin token to add. At 16 the check reads small next to the `body-strong` title in the render.
3. **Loading label copy overruns the budget and wraps in the button.** The machine drafts I wrote in the spec were over the 16-character budget: es "Cargando anuncio…" (17), pt "Carregando anúncio…" (19), hi "विज्ञापन लोड हो रहा है…" (22). At es 200% the label wraps to two lines inside the button and the icon floats far from it (`row-loading-es-200.png`). That is my miss, not the builder's. Replace in the string files (the row's line above already says "ad", so nothing is lost):

   | Key `watermark_loading` | New text |
   | --- | --- |
   | en | Loading ad… (unchanged) |
   | id | Memuat iklan… (unchanged) |
   | es | Cargando… |
   | pt | Carregando… |
   | hi | लोड हो रहा है… |

   The spec copy table is already updated. Expect es 200% to fit on one line; if pt or hi still wrap in the button at 200%, that is acceptable (the row grows, nothing is cut).

## Builder choices, decided

| # | Choice | Decision |
| --- | --- | --- |
| 1 | Icon 16 dp | Changed: use `icon-medium` (must-fix 2). |
| 2 | Photo sheet shortens while Saving | **Accepted.** The row must not exist during Saving (no ad can start). The sheet is anchored to the bottom, so Copy and Save to gallery stay under the thumb and only the top edge drops. QA to confirm on a device that the buttons do not jump. |
| 3 | One `watermark_removed_a11y` for both editors | **Accepted.** "export" is the word the sheet itself uses in both editors (Export title, "Your next export has it again"). Polish below. |
| 4 | Button drops under text below 60% | **Accepted.** The rule matches the spec; every wrapped render keeps the button 48 dp tall and reachable. Loading wrap is solved by must-fix 3. |
| 5 | No programmatic focus move to Done | **Accepted pending a TalkBack check.** The spec asked for focus on the Done title. A polite live region that speaks on change is a weaker but acceptable substitute, since Compose has no cheap way to move focus into a node that appeared. If, on a device, TalkBack focus lands on nothing or at the top of the sheet after the ad closes, QA reports it and the engineer adds a `focusRequester` on the Done column. |
| 6 | No interstitial right after a rewarded export; the export still counts toward the cap | **Agreed as UX.** Showing a second ad to someone who just watched one to avoid the mark would feel like a betrayal of the deal, and it is the exact moment people leave a review. Counting it keeps the PRD's "1 per 3 exports" honest. This is a monetization rule the PRD does not state (PRD line 177 describes the interstitial only). Proposal for the PM: record it in the decision log and add one sentence to the PRD ad table. Not my decision to make. |

## Optional polish

- **Done spoken text** (`RowText`): the `contentDescription` override replaces the merged text, so TalkBack never reads "Only this time. Your next export has it again.", the one line that sets expectations, and says "export" on the photo sheet where the title says "picture". Simpler and better: drop the override and let the merged node read title then line, which removes `watermark_removed_a11y` and 5 translations. Keep the string if you prefer; it is not a blocker.
- **Dropped button alignment:** under the text the Quiet button's icon starts about 12 dp right of the text edge (its own `space-2` side padding). Offset it by that padding so the glyph lines up with the text (`row-closedearly-es-200.png`, `row-offline-hi-200.png`). Cosmetic.
- **Loading button while busy** shows the gray play glyph beside "Loading…"; fine and consistent with "Saving…".

## What I checked, state by state

| State | en 100 | es / hi 100 | es / hi 200 | Photo |
| --- | --- | --- | --- | --- |
| Available | ok | ok | ok, button under text | ok ("picture") |
| Loading | ok | ok | es label wraps (must-fix 3) | ok |
| No fill / Offline | ok | ok | ok; Hindi line height clear, no clipped matras | ok |
| Closed early | ok | ok | ok (4 lines + button) | ok |
| Done | ok; check small (must-fix 2) | ok | ok | ok |

Contrast unchanged from the spec: Quiet label 5.9:1, line 5.7:1, title 12.4:1, check about 7.4:1.

## Files I changed

- `/home/user/memix/docs/ux/reviews/P5-02/REVIEW.md` (this file)
- `/home/user/memix/design/tokens.json` (`icon-medium` usage only; still valid JSON)
- `/home/user/memix/docs/DESIGN_SYSTEM.md` (the "until P5-02" Export-sheet line, `check` icon line, `icon-medium` row)
- `/home/user/memix/docs/ux/CHANGELOG.md` (one row, marked sync to design canvas)
- `/home/user/memix/docs/ux/specs/P5-02-rewarded-watermark-row.md` (loading copy es/pt/hi; icon tokens named)

## QA must see on a device

1. Available in video and photo ("picture").
2. Loading ad… on a slow network (TalkBack speaks it), then the ad, then Done with the check at 20 dp.
3. Closed early (close the test ad at once): early line and Remove again.
4. No fill and Offline (airplane mode): both lines and Try again.
5. Done then export: no watermark; next export has it; cancel keeps the reward.
6. TalkBack after the ad closes: where focus lands (builder choice 5), and what Done says.
7. Photo Saving: row gone, Copy and Save to gallery do not jump.
8. Hindi and es at 200% font: row wrapped, button under text, Export reachable.
9. No interstitial straight after a rewarded export; no ad anywhere else (open, Exporting, Saving, in the editor).
