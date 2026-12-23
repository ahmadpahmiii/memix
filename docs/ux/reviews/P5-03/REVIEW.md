# P5-03 · Interstitial after export: design check

Reviewer: ux-designer. Date: 13 Dec 2026. Build: WIP ebe4bd1. No new UI, so this checks placement and behavior against `docs/ux/specs/P1-12-export.md` (Interactions, "After an export"; Haptics), `docs/ux/specs/P2-08-photo-export.md`, the PRD ad rules, `docs/TECHNICAL_DESIGN.md` (Interstitial after export) and `docs/qa/phase-5/engineer-hand-checks.md` (P5-03). I read the code paths (`ExportViewModel.showResult`, `PhotoExportedViewModel.revealAfterInterstitial`, the haptic effects); I did not run it. No screenshots were supplied.

## Verdict: PASS with polish (no must-fix copy)

The ad sits in the one place P1-12 reserved, between Exporting and Exported. It follows the PRD rules: never before the first export, never in an editor, never while exporting.

## The four questions

1. **Exporting at 100% behind the ad: right.** Do not prepare the result screen behind it. The ad is a full-screen window, so nothing behind it is seen, except during its close fade. Showing Exporting at 100% keeps one coherent state (the file is saved, the result is "next"). The result then arrives after the ad as the 200 ms cross-fade P1-12 already specifies. Two things confirm it works:
   - **Haptic:** `FinishedHaptic` fires when the phase becomes Exported, so the Confirm buzz lands when the ad closes and the result is on screen. This matches "if the screen is showing". Keep it that way; do not buzz under the ad.
   - **No-ad path:** the result appears at once with no spinner, as the spec wants. The 2 s cap only matters when an ad is due but slow, and the hand checks say it is rarely a wait (the ad is preloaded).

2. **Photo empty state behind the ad: acceptable, on two conditions.** The screen behind should show only the canvas color (title and chrome are fine) and no spinner. When the ad closes the picture should arrive with the normal 200 ms fade, not pop in. If the picture needs decoding, decode it while the ad is up so it is ready at close. Check this with a screenshot at the ad's close moment in the hand check.

3. **Copy shows no ad, but counts: right.** Copy sends the person straight to a chat app. An ad there breaks the paste moment and delays the share, and there is no result screen to hang it on. The 5 Nov decision stands. The cost is that a Copy can use up the "third export" slot. The next export then shows the ad, which the hand checks cover. This is acceptable, and the PM may want to watch it in the numbers.

4. **Copy and TalkBack: no new announcement before the ad.**
   - An "Export done" spoken before the ad would talk over Google's own ad accessibility prompt. The ad takes TalkBack focus the moment it opens.
   - The existing P1-12 and P2-08 behavior already tells the person: on close, focus lands on the Exported title and the status pill is read as a live node ("Your meme is saved", "Saved to your gallery · JPG · 1080 × 1350"). The notification also says "Saved" when the app is in the background.
   - No new strings are needed, so there are no translations to supply.

## Polish (small, no re-review needed)

1. **Cancel and back in the wait window (video).** Between Done and the ad's appearance (up to 2 s), the Exporting screen still offers Cancel and a back press opens "Stop exporting?" for a file that is already saved. Treat both as a no-op from the moment the job is Done. The code already clears `stopSheetOpen` when the result is revealed, so this is a short flicker risk, not a data risk. Please check it by hand: tap Cancel as the ad opens.
2. **No other announcement while the ad is up.** Do not announce "100 percent" again or move focus under the ad. Focus should be set only after the ad closes, on the Exported title (as the specs say).
3. **Photo failure vs ad.** On a failed photo save, no ad and no empty screen; the sheet's own failure state stays. The hand checks cover "failed export does not count"; add one screenshot showing the failure state is unchanged.
4. **Reduce motion.** With reduce motion on, the result after the ad is the 120 ms fade (P1-12 Motion), the same as the no-ad path.

## Screenshots for the review folder (engineer)

Save in `docs/ux/reviews/P5-03/`: (a) video Exporting at 100% with the sample ad over it; (b) Exported right after the ad closes; (c) photo screen at the ad's close moment; (d) photo Exported with the picture; (e) offline: Exported appears at once with no spinner.

## Files changed

- Created `/home/user/memix/docs/ux/reviews/P5-03/REVIEW.md`. No spec amended; the P1-12 and P2-08 lines about the reserved place already match the build.
