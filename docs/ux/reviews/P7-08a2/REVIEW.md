# Design review · P7-08a2 (iOS "Ad tracking" About row and tracking-prompt timing)

Reviewer: ux-designer. Method: from the code only (commits 20f2264..efc326b, no screenshots; the iOS build runs on the owner's Mac at P7-08b). Specs: `P7-ios-adaptations.md` sections 3 and 8, `P5-01-consent-privacy-and-about.md`.

## Verdict: PASS (with two optional polish items)

No spec line is broken. Nothing blocks the commit.

## Checked

| Check | Result |
| --- | --- |
| Row is last in the Privacy group | Pass. `AboutSheet.kt` draws `PrivacyRow` (Choices, Switch or both), then `AdTrackingRow`, then the policy row, Credits and the version line. This is the spec's order (section 8). |
| iOS only | Pass. It is drawn only when `state.showsAdTracking` is true, set from `info.showsAdTracking`. `NoTrackingPermission.isApplicable` is false on Android, so Android is unchanged. |
| Opens iOS Settings | Pass. Tap sends `OpenAdTrackingSettings`, which calls `OpenAdTrackingSettingsUseCase` and `TrackingPermission.openSettings()`. If it returns false, the toast is `about_link_failed` (section 8: "Failing to open Settings"). |
| Always shown, does not read the ATT status | Pass. The row is not tied to the permission state. |
| Row look | Pass. It uses `AboutRow`: `navRowHeight` minimum, `surfaceRaised` with `hairline` pressed, `radiusMd`, `bodyStrong` title, `label` `textSecondary` subtitle, `focusRing`. There is no chevron (`opensInside = false`), as the spec says for a row that leaves the app. |
| Tokens only | Pass. The new code uses only `MemixColors`, `MemixSpacing`, `MemixShapes`, `MemixSize` and `MemixTheme.type`. I found no hex, dp, sp or font literals. |
| Accessibility label | Pass. `onClickLabel = about_open_settings_a11y` and `Role.Button`, so TalkBack/VoiceOver reads "Ad tracking, Allow or stop it in iOS Settings, button, Open in Settings", as section 8 specifies. The target is at least 56 dp. |
| Copy, five languages | Pass. All three keys match the spec table (section 11) character for character in en, id, es, pt and hi. The device words are right: "Ajustes" in es and pt, "Pengaturan" in id, "सेटिंग" in hi. Lengths: title 18 to 24 against a budget of 24 (es "Seguimiento de anuncios" is 23); body 32 to 46 against a budget of 46; the a11y label is short. Sentence case and "you" tone hold. The title is a noun phrase, like the other About row titles, so verb-first applies to the actions: "Allow or stop it", "Open in Settings". |
| No new token, icon or string beyond the three | Pass. |
| Prompt order | Pass. `AskTrackingPermissionUseCase` returns at once when the platform has no such permission or the answer is decided. It waits for `ConsentPhase.Settled` (the consent form is done or not needed), then returns while `firstRun` is still true (the Region sheet has not been confirmed). It then waits 0.8 s and asks. `App.kt` runs it only when `consentFormAllowed` is true: Home tab, and no sheet, no Region sheet and no About sheet. Closing the Region sheet makes `consentFormAllowed` true, so the effect restarts. `firstRun` is already false then, because `ConfirmRegionUseCase` calls `preferences.confirm` first. The 0.8 s covers the sheet's 200 ms exit. A sheet rising during the delay cancels the ask. The prompt cannot appear in an editor or during an export, because those are not Home. |
| Asked once, nothing around it | Pass. There is no custom screen, no toast and no event for the answer. After a decline `isDecided` is true, so nothing is asked or shown again. |

## Builder decision 3 (retry in the same run, spec says "next cold start")

**Acceptable. I recommend keeping the build and amending the spec line, not the code.**

- Retrying happens only while the status is still "never asked". That means the app was not in front, or the system declined to show the dialog. After any real answer, including a decline, nothing runs again.
- Every retry has the same safety rules as the first ask. It runs only on a free Home, after a full 0.8 s of quiet, and it is cancelled if a sheet or another tab appears. It cannot land in an editor or an export, so the spec's intent is kept: one system alert, on a quiet Home, never stacked.
- It is better for the user than waiting for the next cold start. An app left in the background and resumed in a later session would otherwise never ask, which costs ad value for no benefit.
- The one visible cost is that the alert can appear 0.8 s after the user closes the About sheet. That is still an idle Home, so it is acceptable.
- Spec edit (mine, `P7-ios-adaptations.md` section 3, "Later launches" and QA item 9): replace "tried once more at the next cold start" with "tried again each time Home is free, with the same 0.8 s and active-app rules, until the person has answered". I will make that edit with this review's follow-up. It does not change the build.

## Polish (optional, can wait for the P7-08b device pass)

1. **Row pops in after the sheet rises.** `showsAdTracking` is filled in by `open()` after `getAboutInfo()`, the same way as the policy row and the version line, so on iOS the row may appear a frame later and shift the rows below it. On the sheet's 200 ms rise this is usually unnoticeable. Check it in the P7-08b screen recording. If it flickers, the fix is to compute `showsAdTracking` in the ViewModel's initial state, because it is a constant for the platform: `AboutUiState(showsAdTracking = trackingPermission.isApplicable)`. No copy or layout change.
2. **Tell QA about the Settings round trip.** P7-08b should check that after the user flips Allow Tracking in iOS Settings and returns, Home shows no toast or dialog (section 3: no nag). This is a device check, not a code change.

## Requests to the principal mobile engineer

None required. Polish item 1 is optional.
