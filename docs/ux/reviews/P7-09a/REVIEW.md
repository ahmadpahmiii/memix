# Design review · P7-09a photo Exported screen on iOS

Commit 2fa7a08. Code read only (no device, no screenshots). Spec: `docs/ux/specs/P7-09-photo-exported-ios.md`.
Files read: `PhotoExportedScreen.kt`, `PhotoExportedViewModel.kt`, `PictureScreen` and `StatusPill` in `ExportScreen.kt`, the three strings in five languages, `ExportPhotoUseCase`, `PhotoExportSheet.kt` (button label), handoff and hand-check 15.

**Verdict: PASS (approved with polish).** No layout or copy change is required. Two small fixes below; one preference on the analytics value.

## Checked
| Spec item | Result |
| --- | --- |
| Saved: pill "Saved to Photos · JPG · 1080 × 1350" | OK. `SavedTo.PHOTOS` uses `export_saved_ios` with `picture.format.label` and `"${widthPx} × ${heightPx}"`: format, then pixel size, as specified. Same `StatusPill` (polite live region, `success` look) as the video. |
| Refused: message, full-width Secondary Open settings, no pill | OK. `StatusMessage` is `MemixTheme.type.body` in `textSecondary`, polite live region with merged descendants. Button is the default (Secondary) variant, `fillMaxWidth()`, label `export_open_settings`, action `onOpenSettings`. Done stays the only Primary. |
| Save failed: message, Secondary Try again, no Settings button | OK. `export_photos_failed_photo` and `export_try_again`, full width, `busy = state.saving` (the Button's `surface-raised` busy look, no new motion). No Settings anywhere in this branch. |
| Recovery | OK. `ON_RESUME` saves again only while `NOT_SAVED`; success calls `markSaved()` which swaps in `PHOTOS` in place (text swap, no animation) and lifts `moreOnly`, so the Photos tile joins the row. A failed save waits for Try again (Settings cannot fix it). Try again re-saves the same kept file, with no render, and a second failure leaves the state with the button working again. All as specified. |
| Share row | OK. `shareRow.moreOnly = !savedTo.isInPhotosOrGallery()` gives More only in refused and failed (it also hides WhatsApp, as I specified), and the full row returns after `markSaved()`. Android is always `GALLERY`, so its row is unchanged. |
| Order | OK. Title, close, picture, status, button, share row, Make another, Done: the composition order in `PictureScreen`'s rest column. Gaps are the shared `space4`. |
| Tokens only | OK. The new code uses `MemixColors.textSecondary`, `MemixTheme.type.body`, `MemixSpacing`, `Button` and `StatusPill`. No raw color, dp, sp or font. |
| Motion and Reduce Motion | OK. The message-to-pill swap has no animation. The only fade is the existing reveal after an interstitial, which already drops to the press duration under reduce motion. |
| Haptic | OK. `saved` is true only for `GALLERY` or `PHOTOS`, so a refused or failed screen has no success haptic, and a recovery fires one once when the pill first shows. Android: the same single Confirm as before. |
| Android unchanged | OK. `RenderedPhoto.savedTo` defaults to `GALLERY`; the sheet's button is `photo_export_save` unless `savesToPhotos` (true only on iOS); no new state is reachable on Android. |
| Copy | OK. The three keys match my spec exactly in en, id, es, pt, hi (read in the five `strings.xml` files). Lengths within the 100 and 20 budgets. "Fotos" and "Ajustes" are used as agreed. |
| QA list | OK. Hand check 15 (a to f) covers every state I listed, including Hindi and Portuguese at AX2, VoiceOver order and Reduce Motion. |

## Polish (small, not blocking)
1. **A save error after access returns shows the wrong message.** In `PhotoExportedViewModel.refreshAfterResume`, if the user turns access on in Settings but the save then fails for another reason (full disk), `saveToGallery` returns false and the screen stays in `NOT_SAVED`: "Allow access in Settings" with an Open settings button, while access is already on. This is the same dead end the P7-05a review ruled out, now reachable by a rarer path. Fix: when the resume re-save returns false and add-only access is now authorized or limited, set `savedTo = SAVE_FAILED` (message `export_photos_failed_photo` and Try again). If `saveToGallery` cannot tell the two apart, accept it as is and add a line to hand check 15(b): "turn access on with the phone nearly full: the screen should show the failed message, not the refused one". Copy is unchanged either way.
2. **Stale doc comment.** The KDoc on `PhotoExportedScreen` still says `"Saved to your gallery · JPG · 1080 × 1350"` and "Share". Change it to say the pill reads "Saved to your gallery" on Android and "Saved to Photos" on iOS, and that the iOS refused and failed states follow `docs/ux/specs/P7-09-photo-exported-ios.md`.

## For QA at P7-09b (not a code fix)
The pill and the message are two different composables that replace each other; whether VoiceOver and TalkBack announce a **newly appearing** live region (not only a changed one) is an assumption. Hand check 15(b) already says "announced once"; if it is silent, the engineer posts the announcement explicitly with the pill text (as the share row and P7-ios-adaptations 7.2 allow).

## Analytics: `export_fail` `error_code` for a failed save
**Preference: yes, a distinct value, `save_failed`**, instead of `unknown`. Reasons: (1) the cause is known, so `unknown` hides it and mixes it into the genuine render failures the team watches; (2) Android has no such case, so a dedicated value never pollutes Android numbers; (3) it is the only way to see how often Photos itself fails after a good render, which is the figure that would justify retry or storage-help work later. Keep the refused state out of `export_fail`: it is the user's choice, not an error. If the PM wants to see how many users refuse, a separate decision is needed, and I would not add it by default (the PRD avoids events that measure privacy choices). **The PM owns this**: it adds a value to the PRD's `error_code` list; until decided, `unknown` is acceptable, and the engineer's one-line change is `ExportError.SAVE_FAILED.eventValue` in `ExportPhotoUseCase` line 135.

## Verdict summary
**PASS.** Apply polish items 1 and 2 before P7-09b; they do not need a re-review. QA screenshots are still owed on a device, into `docs/ux/reviews/P7-09a/`, per hand check 15.
