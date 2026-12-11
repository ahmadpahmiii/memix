# Design review: P4-05a (Templates tab, Template screen top)

Reviewed 11 Dec 2026 against `docs/ux/specs/P4-05-templates.md` (05a part), 22 renders, strings in 5 languages, commits 092e5ca and 2b4cfa9. Renders are desktop captures at 360 dp; no device pass yet.

**Verdict: CHANGES REQUESTED** (4 small must-fixes; the rest approved or deferred).

Looks right: heading, pinned switch and chips (selected = white), 9:16 and 4:5 cards on `surface` with `scrim` badges, `timecode` duration, two-line names, the preview band at 288 dp with 48 dp controls, the facts line, the offline line, the single blue Try again, no yellow/pink, no outlines, no gradients.

## Must fix

| # | Item | Spec line | Fix |
| --- | --- | --- | --- |
| 1 | Spanish heading breaks mid-word at 200% ("PLANTILLA / S"; Hindi heading gap below) | Long content: "no truncation"; Layout 1 | Heading: one line, auto-fit from the scaled `display-xl` down to 0.6 of it, then wrap only at spaces. Hindi: trim the empty line space under the last line (Compose `LineHeightStyle(Alignment.Top, Trim.LastLineBottom)`). Removes the 52 dp gap above the switch. |
| 2 | Type badge ellipsizes ("Pr...", "Green...") at 200% | Layout 4, Accessibility 200% | Put the type word and the duration in a wrapping row (FlowRow), type word first, up to 2 lines, never ellipsized; the duration drops under it when they do not fit. |
| 3 | Empty category chips shown (Photo side shows "Green screen" and "Reactions" over nothing) | Layout 3: "A chip with no templates for the current side is not shown" | Build the chip list from the categories that have at least one template on the current side (and the Trending rule as now). Keep `templates_category_empty` as the safety net. |
| 4 | Photo format reads "Format · 1 clip · 2 captions" | Layout facts (summary) | New plural `templates_summary_photos`, used when every media slot is a photo (any/video slot: "clips"). en "%1$d photo" / "%1$d photos"; id "%1$d foto"; es "%1$d foto" / "%1$d fotos"; pt "%1$d foto" / "%1$d fotos"; hi "%1$d फ़ोटो" (both forms). |

Items 1 and 2 are in the engineer's hands as small Compose changes; no new token.

## Decisions on your 11 flags

1. **Gone copy: replace the body.** Title "This template isn't available" stays. Body, 50 chars: en "It was removed. Pick another one in Templates." id "Template ini sudah dihapus. Pilih yang lain di Template." (keep) es "Se retiró. Elige otra en Plantillas." (keep) pt "Ele foi removido. Escolha outro em Modelos." (keep) hi "इसे हटा दिया गया है। टेम्पलेट टैब से कोई और चुनें।" ("taken down" sounds legal and is hard to translate; the Hindi "में से" was clumsy). Only en and hi change. No button: Back works; polish below.
2. Fixed in must-fix 1 (auto-fit, not a fixed size step: short headings keep full size). At 200%, "PLANTILLAS" needs about 333 dp at 80 sp against 328 dp available; auto-fit lands near 76 sp. Evidence: measured from the render.
3. Must-fix 2.
4. Must-fix 1 (Hindi trim).
5. Done: README rewritten, `design/tokens.json` `templates.tab` and `templates.templateScreen` added (valid JSON, only added keys before `usage`), spec amended, CHANGELOG row.
6. **Accepted.** The grid swaps at once; the 200 ms cross-fade is dropped (instant is calmer and cheaper in a lazy grid; reduce-motion safe).
7. **Not accepted**, must-fix 3 (visible on the Photo render).
8. **Accepted.** No pop-in; the 300 ms placeholders cover the wait.
9. **Accepted.** The cached list stays; the offline line covers the common cause.
10. **Accepted** all extras. Translations were read and are fine (pt "Modelos" consistent with the Templates tab).
11. **Confirmed.** 05a ends after the facts.

## Polish (not blocking)
- Gone state: a Primary "See templates" button would spare the top-left reach (principle 4). Proposed `templates_gone_action`: en "See templates", id "Lihat template", es "Ver plantillas", pt "Ver modelos", hi "टेम्पलेट देखें". Take it in 05b if cheap.
- Template screen top bar at 200% ellipsizes the name; fine, the full name is in the heading below.

## For the QA list
- On a phone: poster cross-fade into the preview, three loops then pause on the first frame, system animations off opens paused, preview sound toggle, TalkBack order and card labels, 360 x 640 and 360 x 800.
- Real posters over the badges (contrast 7.6:1 claim is per `scrim`; check a white poster).
- Spanish and Hindi at 200% after the fixes (heading, badges); Portuguese "Modelos" heading.
- Airplane mode with a warm cache, the Trending chip when Trending is empty (All first).
- Re-review of must-fix 1 to 4 by screenshot (`tab-es-200`, `tab-hi-200`, `tab-photo-360x640`, a photo template screen).
