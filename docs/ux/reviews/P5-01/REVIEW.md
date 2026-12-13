# Design review · P5-01 consent, About sheet, Home more button, Region analytics line

Reviewer: ux-designer · 13 Dec 2026 · Build: WIP 4c69c54, e4552b7, 019eb77 · Spec: `docs/ux/specs/P5-01-consent-privacy-and-about.md`
Evidence: desktop renders in this folder (not device screenshots) plus code in `feature/home`, `feature/onboarding`, `core/designsystem` (Toggle), `core/domain/consent`, and the strings. Google's own form was not rendered.

## Verdict: CHANGES (3 small must-fixes; layout and structure are approved)

What is right: sheet structure, tokens only (no hex, no outlines, no shadows added), no new blue (only the switch track), group heading marked as a heading, 48 dp More button with the spec's a11y name, rows grow and wrap at 200% in es and hi with nothing cut, chevron only where the row opens something inside Memix, toast, "Opening…" live region, Home top row reflow is all-or-nothing as specified, Region notice sits under the hint at the specified size and style.

## Must-fix (engineer)

1. **Switch row title weight does not match the other rows.** `about-outside-on.png`: "Share usage statistics" is regular weight (`Toggle` draws the label in `body`); "Privacy policy", "Privacy choices" and "Credits and licenses" are `bodyStrong`. Breaks spec Layout: "title in `body-strong` `text`" for every row. Fix: in `Toggle.kt`, when `supportingText != null` draw the label in `MemixTheme.type.bodyStrong` (the plain one-line Toggle used elsewhere stays `body`).2. **Google's form must not show over an editor, and its load must be capped.** Code: `ConsentGate.awaitSettled` waits with no cap once the phase is `FormShowing`, and `FormShowing` is set before `showFormIfRequired()` starts loading. A slow load keeps the Region sheet away for as long as the load lasts, and if the person taps "Video meme" meanwhile, the form can come up over the editor (spec rule: never inside an editor). Fix: split load from show (`loadConsentForm`, then `show` only while `formAllowed` is true; verify the current UMP API names first). Set `FormShowing` only when `show` is called. If the form is not loaded within the 3 s cap, the Region sheet rises, and the loaded form is shown after Continue (spec rule 4). Answer to your question 4: **no visible waiting state.** Home is complete and usable behind; a spinner would be a looping motion (MOTION 2) and extra chrome for a rare slow case; capping is the cure, not decorating the wait. Spec amended (Entry and exit, rule 3).
3. **Hindi `region_first_privacy`.** Replace in `feature/onboarding/.../values-hi/strings.xml`:
   `Memix गुमनाम उपयोग के आँकड़े इकट्ठा करता है। इन्हें बंद करने के लिए “Memix के बारे में” खोलें।`
   The quoted text equals hi `about_title` exactly. All other languages stay as built (checked against the spec table; no copy changes in en, id, es, pt).

Builder choices:
- **1. Custom top-row layout: accepted.** `home-top-row-es-200`, `-pt-200`, `-hi-200`: region button drops under the wordmark, About stays at the end of the wordmark row, wordmark and More never move. Matches the spec.
- **2. Credits and policy rows hidden: accepted for now, with two release gates for the PM.** (a) The Credits row must appear when P5-07 lands (open-source and sound licenses are a licensing duty, not a nicety). (b) A non-empty `privacy_policy_url` is required before P5-08 and before the AdMob GDPR message and Play Data safety form are submitted: Play requires an in-app policy link for apps that collect data. Hiding is right for a dev build; shipping without the row is a release blocker.
- **3. Hindi copy: fixed above.**
- **4. No cap while the form loads: see must-fix 2.**

## Optional polish
- **Toast reads as a fourth row.** `about-failed-toast.png`: the toast is the same `surface-raised` as the rows, 12 dp under them, with no visible lift on the desktop render. On device confirm `shadow-float` shows; if the toast still merges with the rows, anchor it above the version line with `space-4` more clearance. Not a blocker.
- **Region button is inset 8 dp from the wordmark when dropped** (`home-top-row-es-200`: globe at x ≈ 77 px, wordmark at 50). The padding gives the target its size; offset the dropped button by `-space-2` so the globe lines up with the wordmark. Hit area stays 48 dp.
- **Country names in the Region sheet stay English** in es and hi (`region-first-notice-es-200`, `-hi-200`) while Home's button shows the localized name (hi: "संयुक्त राज्य"). Pre-existing from P3-11, not this ticket; raise at P5-06 (localization).
- **Hindi wording for the native reviewer (P5-06):** "गुमनाम" for "anonymous" can read as "unnamed/missing"; "अनाम" is the usual term in privacy settings. Not changed now.
- At 200% in es the switch label wraps to three lines with generous leading; acceptable, no clip.

## Files changed by me
- `docs/ux/specs/P5-01-consent-privacy-and-about.md` (hi copy row and translator note; rule 3 amendment on the form-load cap)
- `docs/ux/reviews/P5-01/REVIEW.md` (this file)
No token change; `design/tokens.json` and `docs/DESIGN_SYSTEM.md` untouched.

## States QA must see on a device
1. `first-launch-eea` (debug geography EEA): Home behind Google's form, then the Region sheet; never stacked. Also with a throttled network: Region sheet at 3 s, form after Continue; tap "Video meme" while the form loads: the form must not appear over the editor.
2. `first-launch-outside`: Region sheet with both lines (hint and analytics); Hindi copy reads correctly.
3. `first-launch-offline` (airplane mode): Region sheet within 3 s.
4. About: outside (switch on, then off), EEA ("Privacy choices"), "Opening…", failed toast (check the toast shadow), switch row title now bold.
5. Home top row: en 100%; es, pt, hi at 200%; TalkBack reads "About Memix and privacy" and focus returns to the button after the sheet closes.
6. About in hi and es at 200%: sheet scrolls under the pinned title, nothing cut; TalkBack order: title, close, Privacy heading, row, policy, version.
7. Policy row absent with no URL; present with a URL; opens the browser; the failure toast with no browser.
