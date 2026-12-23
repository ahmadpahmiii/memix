# Design review · P5-05 Share row (commit 54c8c03)

**Verdict: CHANGES requested** (two small, cheap code fixes; everything else passes). Reviewed against `docs/ux/specs/P5-05-share-row.md`, `docs/DESIGN_SYSTEM.md`, `design/tokens.json`, the 21 desktop renders, `ShareRow.kt`, `ShareRowController.kt` and the five `strings.xml` files. Evidence is desktop renders with stand-in icons, so device behaviour (real icons, intents, toast, scroll) is not yet seen: see "QA must see".

## What passes
- Layout: heading in `label` `text-secondary`, 3 equal columns, `space-3` gaps, `surface-raised`, `radius-md`, 72 dp minimum, icon slot 32 dp, `space-1`/`space-2`, fixed order, no outline, no shadow, no new colors. Tokens `share-tile-height` and `app-icon-size` exist in `tokens.json`, `DESIGN_SYSTEM.md` and `MemixSize`. No hardcoded values found in the two files.
- Done stays the only blue; tiles are neutral (render 360x640 confirms).
- 200%: two columns, labels whole, tiles grow, no clipping in en, es or hi. Devanagari "गैलरी", "और" and the heading are not clipped.
- Strings: all 10 keys in en, id, es, pt, hi match the spec table exactly; brand names untranslated; the Gallery and More descriptions contain the visible label (SC 2.5.3); the toast's "More" word equals `share_more` in each language.
- Semantics: heading, list (`collectionInfo`), merged button per tile with the spec description, visible label cleared from the tree. Tap lockout 1 s, refresh on resume, hide-after-failure all as specified.
- Height: the 360x640 render's content ends at about 650 dp, so the footer is reached by a very short scroll (spec predicted about 50 dp over; better than planned). 360x800 needs no scroll.

## Builder choices
1. **Row empty until the first check answers: accepted.** Gallery and More always answer, so the row is never empty afterwards, and later resumes keep the old tiles until the new answer replaces them (no collapse). Risk is a one-time jump of about 190 dp on reveal, pushing the footer down. QA to confirm it is not visible; if it is, reserve a one-tile-row height (heading + 72 dp) while pending. Optional, not required now.
2. **No toast when More fails: accepted.** The system chooser failing is not something a toast can fix, and "Try More" would loop. Fine.
3. **Failed app tile hidden until next resume, Gallery stays: accepted** (spec). Gallery's toast says where the file is.
4. **2 columns when a label doesn't fit: accepted.** It uses the real intrinsic width, so it also triggers at about 130% font where "Instagram" no longer fits in a 3-column tile. That is the intended spec behaviour ("any case where the longest label doesn't fit"). QA to see the 130% case once.
5. **"Shorts" label: accepted** until the owner's phone proves it. Do not relabel before the device test. If the YouTube share does not land in the upload/Shorts flow: change only `share_shorts` and `share_shorts_a11y` (see below).
6. **No haptic: accepted** (spec).

## Must-fix (engineer)
1. **Key tiles by target** in `ShareRow`: `for (tile in row.tiles) key(tile.target) { ShareTile(...) }`. Today tiles keep state by position. Removing a tile (failed launch, app uninstalled) makes the tiles after it briefly show the previous tile's icon (`produceState` keeps its old value while the new PNG decodes), and a tile that appears on resume does not fade in; instead the last tile in the list fades (spec Motion: "a tile appearing on resume: 120 ms fade"; spec "never moves a tile the user is about to tap").
2. **No fallback glyph while an icon is decoding.** In `TileIcon`, when `tile.iconPng != null` and the bitmap is not ready yet, draw an empty 32 dp slot; show the `share` glyph only when `iconPng == null` or the decode failed. Today every app tile flashes the grey share glyph for a few frames before its real icon pops in, which looks like a glitch on the most-used screen after export. Gallery keeps `photo`, More keeps `share`.

## Optional polish
- Hindi heading `share_heading` "शेयर करें" is a bare imperative with no "to". If the reviewer for P5-06 agrees, "यहाँ शेयर करें" reads as "Share here" (tiles follow). Leave as is until P5-06; not a blocker (the spec already flagged it).
- Reserve the row height while pending (choice 1) only if QA sees the jump.
- Confirm the toast announces politely (the Toast component carries a live region; QA verifies with TalkBack).

## Copy changes
None required. If the Shorts relabel is needed after the device test, send this to the engineer (brand names are not translated):

| Key | en | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- |
| `share_shorts` | YouTube | YouTube | YouTube | YouTube | YouTube |
| `share_shorts_a11y` | Share to YouTube | Bagikan ke YouTube | Compartir en YouTube | Compartilhar no YouTube | YouTube पर शेयर करें |

## Files I changed
- `/home/user/memix/docs/ux/reviews/P5-05/REVIEW.md` (this file) only. Tokens, DESIGN_SYSTEM and spec unchanged; no token change, so no CHANGELOG entry.

## QA must see (device, real icons)
1. Video export on a phone with all four apps: 2 rows, 6 tiles, real icons, no share-glyph flash on app tiles; on 360x640 the screen scrolls to the footer; on a tall screen no scroll.
2. Only WhatsApp installed: WhatsApp, Gallery, More in one row.
3. Photo export: no Shorts tile.
4. Each tile opens the target with the file attached (TikTok incl. the `trill` package in Indonesia, Instagram, WhatsApp, YouTube Shorts check, Gallery, More chooser); one launch per tap; return lands on the same Exported screen.
5. Uninstall one app, come back: its tile is gone with the others in order and keeping the right icons; a failed launch shows the toast and hides that tile until resume.
6. Hindi at 200% and Spanish at 200%, plus one pass at about 130% font: 2 columns, labels whole, footer reachable.
7. TalkBack through the row ("Share to TikTok", "Share to YouTube Shorts", "Open in your gallery", "More ways to share"), and the toast announcement.
8. The reveal of the row after export: no visible jump of the footer.
