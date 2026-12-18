# Design review · P7-08a1 (iOS share row and pickers)

Reviewer: ux-designer · 18 Dec 2026 · Commits da020d8, 74c45c9 · Code read only; no iPhone available, so nothing here is seen on a device.
Specs: `docs/ux/specs/P7-ios-adaptations.md` (sections 2, 4, 10), P5-05 share row.

## Verdict: CHANGES (one must-fix, no new copy needed)

## Checked and fine
- **Order and tiles.** The iOS set is WhatsApp (off, constant `WHATSAPP_ROUTE_PASSED_TEST = false`), Photos, More. This matches spec section 4. The row hides gaps (P5-05).
- **Glyph.** `TileIcon` falls to `MemixIcons.Photo` for `PHOTOS` and `MemixIcons.Share` for others, in `textSecondary`. IosSharer gives no icon bytes. This matches the spec ("photo" icon for Photos, "share" for WhatsApp and More).
- **Label and a11y.** Visible label "Photos" and description "Open Photos". The description contains the visible name (WCAG 2.5.3). `PhotosFailed` is wired to a toast, and the tile stays after a failure (the file is saved).
- **Photos refused.** `galleryTile()` returns null when `PhotosSaver.isRefused()`, so the row is More only. The spec says the same (2.1, `export_photos_denied` with Open settings stays on the Exported screen). Confirm in QA that the denied message is visible and the row is not empty.
- **Analytics.** PHOTOS logs `share_target = gallery`, as the spec says.
- **Copy, 3 strings x 5 languages.** The shipped strings equal the spec table (section 10) word for word.
  - Budgets: label 12, a11y 28, toast 70. All are within budget; the longest is the Portuguese toast at 58 characters.
  - Glossary: "Photos" follows the name of Apple's own app in each language (Foto, Fotos, Fotos, फ़ोटो).
  - No problems with Hindi line height; the label is one word.

## Must-fix
**1. iCloud-only video: dead air after the picker closes (breaks Principle 5, "no dead ends", and the 300 ms loading rule of the screen-spec template).**
`StagedPicks` runs in the picker callback. For an iCloud-only video, the system downloads the file there, and this can take tens of seconds. In that time the user sees the screen they came from, unchanged, with no sign anything is happening. They tap Create again, and the picker opens again.

Fix (design, engineer builds):
- Show the existing import screen as soon as the picker closes, before the download starts. Use "Adding your media" (`import_title`) with an **indeterminate** bar and the existing **Cancel** (`import_cancel`). Show "%1$d of %2$d" (`import_count`) once the item count is known; the picker returns it at once.
- The determinate percent and time-left lines (`import_percent`, `import_time_left_*`) appear only when the copy phase starts. Do not fake a percent for the download. The download has no progress API on this path, so a fake percent would stall.
- Cancel stops the wait and discards the staged files. It lands back where the user started, with nothing added.
- A pick that fails to download keeps the existing path: `import_reason_unreadable` ("Couldn't be read. If it's in the cloud, check your connection.") on the partial-result screen. That string already names the cloud case, so it is the right error.
- Reduce motion: the indeterminate bar becomes a static bar with the count, as on the other screens.
- **Don't use a toast or a separate spinner.** The import screen exists for this. A toast would not stay visible for a long wait, and it has no Cancel.

**New copy: none.** All strings above exist in the 5 languages.

Nothing else blocks.

## Polish (not blocking)
- The row heading `share_heading` ("Share to") over two tiles (Photos, More) reads fine. No change.
- With WhatsApp off, a Hindi tester at AX2 will see 2 tiles in 2 columns. This is the existing P5-05 behavior and is acceptable.

## iPhone states QA must see (P7-08b, save in `docs/ux/reviews/P7-08a1/`)
1. Exported, Photos allowed: row = Photos, More (no WhatsApp). Photos tile with the `photo` glyph, label "Photos".
2. Exported, Photos refused: row = More only, plus the `export_photos_denied` message with Open settings.
3. Photos tile tapped: the Photos app opens with the video first in Recents. Tapped twice quickly: opens once. Photos failure toast `share_photos_failed`, forced if possible, in id and hi.
4. VoiceOver on the Photos tile: reads "Open Photos"; in Hindi "फ़ोटो खोलें".
5. Picker closes with an iCloud-only video: the import screen shows at once, with an indeterminate bar and Cancel; the wait ends in the normal progress or the "Couldn't be read" result. Also Cancel during the wait.
6. Picker order check: pick 3 in a chosen order; they land in that order. Cancel the picker: no screen change, no error.
7. Share row at AX2 in Hindi: two columns, nothing clipped.
