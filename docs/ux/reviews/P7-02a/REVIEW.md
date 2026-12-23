# Design review · P7-02a iOS shell (WIP f4446b6)

**Verdict: CHANGES (one small must-fix, M1).** Provisional, from code and strings only. Nothing was rendered: this is a Bash-less review session with no desktop harness, and the row is only reachable inside the Region sheet with iOS state anyway. Reviewed against `docs/ux/specs/P7-ios-adaptations.md` (sections 1.1, 1.5, 2, 7.1, 7.2, 10). Apple behavior is Unverified until the owner's iPhone pass (P7-02b).

## What passes
- **Copy (all 5 languages):** the three app strings (`region_language_settings`, `region_language_settings_a11y`, `about_open_settings_a11y`) match spec section 10 character for character, and all are inside their budgets (28, 44, 28). iOS words are used (Ajustes, Pengaturan, सेटिंग). `%1$s` is kept in the a11y string in all five.
- **InfoPlist.strings:** all three keys exist in en, id, es, pt, hi and match spec section 2 exactly. No `NSPhotoLibraryUsageDescription`, no camera key (correct: PHPicker needs none). Tone is plain and the tracking text does not pressure. Lengths are about 110 characters at most (id and hi tracking lines are the longest, under 120).
- **Tokens only:** the row uses `MemixColors.surfaceRaised/hairline/textSecondary`, `MemixShapes.radiusMd`, `MemixSize.navRowHeight`, `MemixSpacing.space2/4/6`, `MemixTheme.type.bodyStrong/label`. No raw values, no outline, no shadow, no gradient, no blue on a non-action. No new token needed (spec section 9).
- **Touch target:** `defaultMinSize(minHeight = navRowHeight)` is 56 dp (above 48 dp and Apple's 44 pt). It grows with the font instead of clipping. The whole row is the click area (the `clickable` sits before the padding).
- **Matches the sheet's other rows:** same construction as the About sheet's policy row (`AboutRow`: `focusRing`, `defaultMinSize`, `clip`, pressed color `surfaceRaised` to `hairline`, `padding(space4, space2)`, `Role.Button`, click label "Open in Settings", no chevron because it leaves the app). The heading style, the `space6` group gap and the `region_note_language` note below the row match the Android `LanguageGroup` and `GroupNote`.
- **Row content:** current language in its own script (`nativeName`, `bodyStrong`) over "Change in Settings" (`label`, `text-secondary`). Hindi नाम and the Devanagari subtitle sit in `label`/`bodyStrong`, so the line-height rules already in the type tokens apply.
- **Font cap:** `MemixTheme` caps `fontScale` at `maxFontScale` (iOS 2.0, Android unlimited), via `remember(density)`. That is spec 7.1. The cap is applied at the theme, so every screen gets it. Check: AX3 to AX5 must look the same as AX2 (QA below).
- **Swipe-back rules** (`SwipeBackLock`, called in the editors and while exporting, no-op on Android): matches spec 1.5 rules 2 and 3 (browse screens pop, editors and Exporting do not). Closing by the top-left close button is kept.

## Must-fix
**M1. The "Language" heading is not a heading for VoiceOver.** `LanguageSettingsGroup` draws the heading with a plain `Text`. The Android group and the Region group use `GroupHeading`, which adds `semantics { heading() }`. Spec 7.2 maps heading to the iOS Header trait so the Headings rotor works (the VoiceOver pass in P7-02b walks the Region sheet). Fix: make `GroupHeading` `internal` in `RegionSheet.kt` (or move it next to `LanguageSettingsGroup`) and use it for this heading. No copy change.

## Polish (not blocking)
- **P1. Duplicate spoken text.** The row speaks "Español, cambiar idioma en Ajustes, button", then the click label "Abrir en Ajustes" as the hint. It is what the spec asks for (the policy row does the same), but if VoiceOver reads the hint it says "Ajustes" twice. Leave it; the owner listens once at P7-02b, and if it is noisy the fix is to drop `onClickLabel` here only. One line, no copy change.
- **P2. Heading gap.** The spec says `space-3` under the heading; the code uses `space2`, which is what the Region tiles and the Android Language tiles use. Keep `space2` (consistency inside the sheet wins over the spec number). I will correct spec 1.1 to `space-2`.
- **P3. Compose may not map `onClickLabel` to an iOS hint.** If VoiceOver reads only "Español, cambiar idioma en Ajustes, button", that is acceptable; the content label already says where it goes.
- **P4. Hindi plist length.** About 110 characters; fine, but if the P5-06b reviewers lengthen it, keep it at or under 120 (checkTranslations already enforces that).

## Swipe-back side effect (open panel no longer closes by swipe)
Accepted for the swipe. Spec 1.5 rule 3 says an accidental edge pop in an editor is the greater harm, and every panel has a visible Done or close control (rule 1). One thing to check, **not assumed fine**: spec 1.5 rule 6 says the VoiceOver **Escape** gesture must close the top panel or sheet. If Compose routes Escape through the same back event, `SwipeBackLock` swallows it and a VoiceOver user in an editor can't escape a panel except by finding the Done button. Sheets and panels that open after the lock should win ("latest handler wins", already flagged by the engineer as unverified). QA must test Escape in both editors, with a panel open and with a sheet open. If Escape does nothing there, that is a must-fix on the next pass: the lock must apply only to the edge pan, not to Escape.

## iPhone states QA must see (save in `docs/ux/reviews/P7-02a/`)
1. First run: Region sheet with the Language row showing the phone's language, plus the `region_note_language` note when the phone is set to a language Memix lacks.
2. The row pressed (`hairline`), then tap: Settings opens on Memix's page; change language; return: the app relaunches in the new language, no toast.
3. The row in Hindi and Spanish at AX2 (the 200% layout), and at AX5 (must equal AX2: the cap works).
4. VoiceOver on the sheet: heading read as a heading (after M1), the row's label, the Continue button; Hindi too.
5. Swipe-back: pops on Credits and Drafts with the interactive animation; does nothing in the video editor, photo editor (also with a panel open) and Exporting; the close button leaves.
6. VoiceOver Escape on a sheet, on a pushed screen, and in an editor with a panel open (see above).
7. Permission dialogs: the add-only Photos text at the first export, the microphone text at the first Record tap, the tracking text, each in English and one other language. Each dialog must show the plain text from `InfoPlist.strings`, not the raw key.
