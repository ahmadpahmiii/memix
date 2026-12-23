# Design review · P5-07 Credits and licenses

Reviewer: ux-designer · 14 Dec 2026 · Build: WIP commits cc3e274, 0181afc, d49d1f9 on `claude/friendly-brown-km8lwu`
Evidence: 31 desktop renders in this folder, `:feature:credits` code, the five `strings.xml` files, `LicenseNotices`/`NoticeBook`, `CreditRows`, `App.kt` wiring. No device pass yet; items marked "device" need one.

## Verdict: CHANGES REQUESTED (3 must-fixes, all small)

The screens match the spec closely: tokens only, no outlines, no new blue, white/blue roles respected, legal text never translated, https-only links, Source is its own labelled target, Hindi at 200% wraps cleanly with no clipped matras. Three things break the spec or tell the reader something untrue.

## Must-fixes (for the engineer)

### M1. The offline strip can claim a saved copy that isn't one
Breaks spec States "Offline, a saved copy exists" and the honesty rule (`credits_offline_stale` says "saved on this phone").
`CreditsListViewModel.render` sets `offlineStrip = entries != null && offline`. With no saved copy, the first live page(s) are on screen when the connection drops: the strip then says "Showing the list saved on this phone" about a half-loaded live list, next to the "Couldn't load the rest" footer.
- Fix: `offlineStrip = input.fromSavedCopy && offline`. A live partial list that loses the network shows only the page-failed footer.
- Related gap (same fix, same place): a **server error** while a saved copy is showing is silent, so the reader thinks the legal list is current. Add a second strip when `fromSavedCopy` and the failure is not Offline. New string `credits_stale_other` (budget 70, `label`, same strip, polite live region):

| Key | en | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- |
| `credits_stale_other` | Couldn't refresh the list. Showing the one saved on this phone. | Daftar tidak bisa diperbarui. Menampilkan yang tersimpan di ponsel ini. | No se pudo actualizar la lista. Se muestra la guardada en este teléfono. | Não foi possível atualizar a lista. Mostrando a salva neste celular. | सूची अपडेट नहीं हो सकी। इस फ़ोन में सेव सूची दिख रही है। |

### M2. "Loading credits…" is clipped at large font and never reachable
Breaks spec Accessibility → 200% font ("nothing is cut") and States → Loading. In `sounds-loading-hi-200.png` the status line sits under six fixed-height bars and is cut by the screen edge; `LoadingBody` is a plain `Column`, so it can't scroll either.
- Fix: put the `credits_loading` line (keep the polite live region) **directly under the note and above the bars**, and make the loading column scrollable (`verticalScroll`). The bars stay six.
- Also in the spec, missing in the build: the search field is shown (disabled or inert) during loading. Not required for this fix; see P3.

### M3. License page: confirm the text is shown once
`license-ofl-en-100.png` (Anton) shows the PREAMBLE section twice. `Anton-OFL.txt` contains it once, so the render fixture may be at fault, but there is also a real risk in code: `GenerateBundledNoticesTask.fontNotice` sets `licenseText` to the **whole file**, whose first line is the copyright line, and `LicenseTextScreen` draws `copyright` and then `licenseText`. On device the copyright line would appear twice at the top.
- Fix: draw `licenseText` only (the copyright already opens it), or strip the copyright line from `licenseText` in the generator. Then re-save `license-ofl-en-100.png` from the same data the app uses and check the preamble appears once. For `assets`/libraries (Apache page) confirm the same: "The MediaPipe Authors" then the license, no repeat.

## Builder choices

1. **License-type label on every row: Approved.** It gives "royalty-free" and "licensed" rows their basis, which the credit text alone doesn't, and it sits in a quieter style (`label`, `text-muted`, about 6:1 on `canvas`) under the untranslated legal line, so the two can't be mistaken. Unknown codes show raw, which is honest. Copy check in all five languages: accurate and natural (id "Bebas royalti", "Berlisensi untuk Memix"; es "Libre de regalías", "Con licencia para Memix"; pt "Livre de royalties", "Licenciado para o Memix", matching the spec's "o Memix"; hi "रॉयल्टी-मुक्त", "CC BY, क्रेडिट ज़रूरी" using the word the spec fixed). All fit the 40-character budget I add below. No changes required. Two polish notes: (a) "CC0, public domain" is the shorthand CC itself uses for CC0, fine; "CC0, credit not required" would parallel "CC BY, credit required" better if the owner wants to avoid the legal nuance (id "CC0, tanpa kredit"; es "CC0, sin crédito obligatorio"; pt "CC0, crédito não obrigatório"; hi "CC0, क्रेडिट ज़रूरी नहीं"). (b) Search doesn't match the label text, so "royalty" finds nothing; fine, the spec scoped search to title and credit.
2. **Note scrolls away, search stays pinned: Approved.** At 200% the es note alone takes about a quarter of the screen (`sounds-es-200.png`, `sounds-offline-saved-es-200.png`); pinning it would leave a thin list. The search stays one tap from the top and the strips scroll with the list. The spec is amended (see below).
3. **Retry restarts from page 1: Approved.** Rows are keyed by id and the list holds its place, so nothing jumps; the cost is a few repeated requests. Keep it. If page 1 fails again with no rows, the full error block shows, which is right.
4. **Google SDK and ML Kit entries show a sentence plus the terms address: Approved for v1 with one polish.** Those terms are proprietary and ask for no redistributed text; one honest sentence and the address is common practice. Polish: the address is plain selectable text, not a link, so a reader on a phone with no copy tool can't open it. If cheap, make https addresses inside a license text tappable (blue, same `LocalUriHandler`); otherwise leave. The index title says "Open-source software" while it also lists Google's proprietary SDKs: acceptable, no change.

## Also checked

| Item | Result |
| --- | --- |
| Catalog credit lines verbatim, never translated | Pass. `CreditRow.toEntry` only trims outer spaces; the row draws `row.credit` as stored. Only the title follows the app language. |
| https-only source links | Pass at the source (`httpsLinkOrNull`; `own:` and `http:` give no button). Polish: the saved copy re-reads `sourceUrl` without that check; apply `httpsLinkOrNull` once more in `CreditEntry.toRow` as a safety net. |
| About sheet's Credits row, Back to Home | Code is right (sheet dismissed, then push; Back pops to Home). No screenshot of the About sheet with the row in this folder; device item D1. |
| TalkBack | Row is one merged node (title, credit, label); Source is a separate "Source: {title}" node starting with the visible word (SC 2.5.3); title is a heading; `collectionInfo` and polite live regions are present. Device item D3 for the search field (it sets `contentDescription` on the field: confirm TalkBack still announces the typed text). |
| 200% Hindi | Pass. Title, note, intro, rows wrap; Source drops under the line, right-aligned; Devanagari lines are not clipped (`index-hi-200`, `sounds-hi-200`, `fonts-hi-200`). The search icon stays 20 dp while the hint grows; fine. |
| Software list order | `sounds`-style A to Z is implemented (`NoticeBook` sorts case-insensitively), but `software-en-100.png` shows "supabase-kt" before "protobuf-javalite". Treat as a fixture order; device item D5 confirms the real list. |
| Tokens, v1 colors | No raw hex or dp in `:feature:credits`; no outlines, shadows or gradients; no blue except Source and Try again links. |
| Contrast | `text-muted` #949494 label line on `canvas` about 6:1; `text-secondary` credit 5.7:1 or more; `primary` links 7.9:1. All pass. |

## Optional polish
- **P1.** Fonts rows show only "SIL Open Font License 1.1"; the spec also asked for the copyright line on the row. The license page carries it, so I amend the spec (below) rather than ask for a change.
- **P2.** Software rows: the first row touches the search field (add `space-2` gap above the list). The generic names ("Activity", "Coil") are ambiguous; if the plugin gives a group id, show it as the `label` line start ("androidx.activity").
- **P3.** Loading shows no search field (spec lists it). Acceptable, nothing to search yet; spec amended to match.
- **P4.** The offline strip has no Try again. Reopening the screen retries, which is enough.
- **P5.** Loading placeholder appears immediately; the spec said after 300 ms. A fast load will flash six bars. Gate it with a 300 ms delay if it flickers on a device.

## Spec amendments (done)
`docs/ux/specs/P5-07-credits-and-licenses.md` now records: the license-type label and its five strings; the note scrolling while search stays pinned; Retry restarting from page 1; the stale-copy strip for non-offline errors; fonts rows without the copyright line; no search field while loading; Google SDK entries as a sentence plus terms address.

## Budgets for the new copy
`credits_license_*` 40 characters in any language, `credits_stale_other` 70.

## States QA must see on a device
D1. About sheet with the live Credits row; open Credits; Back lands on Home, About closed, focus back on the About button.
D2. Index at 100% English and at 200% Hindi (rows grown, scrolls).
D3. TalkBack through one catalog row, its Source link, the search field (typed text announced), and "list, N items".
D4. Meme sounds: loaded (title, credit, label, Source), loading over 300 ms on a throttled network at 200% (status line visible, M2), "Loading more credits…", a forced page failure with Try again, and the **offline with no saved copy** and **offline with a saved copy** strips (M1: no strip on a live partial list; the non-offline strip after a server error).
D5. Software list: really A to Z; no GPL or LGPL entry; MediaPipe and its model notice present; search by name and by license.
D6. Fonts (8 rows) and an OFL page and an Apache page: text shown once, selectable, scrolls, 200% wraps (M3).
D7. Search: a match, "No credits match" with Clear search, and back clears the query before leaving.
D8. Empty section (test catalog with no credit-required item) and the completeness count (active rows with a credit in Supabase equals the three lists' totals).
D9. Reduce motion on: screen push is a 120 ms fade.
D10. 400-row list scrolls at 60 fps (owner's phone).

## Handback
Re-review after M1 to M3: send three new renders (offline-saved with strip only on a saved copy, loading at 200%, Anton license page). Everything else is approved.
