# Design review: P5-06a, final translation pass (Claude)

Reviewer: ux-designer. 16 Dec 2026. Commit under review: 0328eb0 on `claude/friendly-brown-km8lwu`. I could not pull (no shell in this session); I reviewed the files as they were in the working tree, which carry the I17 to I25, E10 to E19, P6 to P18 and H22 tables and the review packages.

**Verdict: CHANGES (small).** Nine strings change, listed in "String changes". Nothing blocks the native review (P5-06b) once they are in. Everything else is accepted, and the glossary now says so.

## 1. New entries and term choices

Evidence is **Assumption** (our reasoning, platform wording from memory of Android and WhatsApp UIs) unless marked; each language's native reviewer still confirms in P5-06b.

### Indonesian
| Entry | Verdict | Why |
| --- | --- | --- |
| I17 "ponsel" for HP | Accepted | Matches the glossary rule; neutral and formal enough |
| I18 "Tambahkan" in `sound_add_zoom` | Accepted, with a rule | Both forms are right. Rule now in the glossary: "tambah" for a label with an object ("Tambah teks"), "tambahkan" when a destination follows ("Tambahkan ke video") |
| I19 "Tren" for trending chip | Accepted | One word with the Sounds tab |
| I20 "Nyalakan audio asli" | Accepted | "Bunyikan" means "make it ring" |
| I21 "atur ulang" | Accepted | Glossary term. It shares "atur" with "atur urutan"; the second word separates them |
| I22 "Kehalusan" for easing | Accepted, NR to confirm | Understandable to the audience, and es "Suavizado" and pt "Suavização" make the same move. Adobe's formal word is "pelonggaran" |
| I23, I24 | Accepted | |
| I25 shortenings | Accepted. `edit_quick_caption` "Teks atas dan bawah" is a noun phrase | Edit names are read after "Urungkan:", so a noun works; the verb-first rule is waived there |
| **New: I26** | **Change** | "Balik horizontal" (flip), "Dibalik" (flipped) and "Terbalik" (reversed) sound alike when TalkBack reads a clip. Same problem the pass fixed in pt (P16). Store listing already says "cerminkan" |
| **New: I27** | **Change** | "Tambah ke WhatsApp" is not good Indonesian once a destination follows. The shortening was only to fit 20; the button has room for 22 |

### Spanish (Mexico)
| Entry | Verdict | Why |
| --- | --- | --- |
| "globo" (E14) | Accepted | Mexican word; "globo de diálogo" in sentences. "Bocadillo" is Spain's |
| "configuración" (E16) | Accepted | Android es-419 label |
| "audífonos" | Accepted | Mexican word |
| "revisa" | Accepted | |
| "Empuje" / "Barrido" | Accepted | Noun form fits a tile; "Empuje izquierda" is terse but clear next to its picture. Not worth growing the tile |
| E17 "Resplandor" | Accepted | Standard word; frees "Brillo" for brightness |
| E18 "Fuga de sol" | Accepted | "Fuga de luz" is the usual light-leak term; "sol" keeps the sun |
| E11 "descabellado" | Accepted | "Bien loco" is in fact common in Mexico; the safer word is fine and not stiff |
| E12, E13, E15 | Accepted | |
| E19 shortenings | Accepted | "Hazlo un meme de video" is natural |

### Portuguese (Brazil)
| Entry | Verdict | Why |
| --- | --- | --- |
| P16 "Inverter" reverse, "Espelhar" flip | Accepted | CapCut and Photos pt-BR use "espelhar" for flip |
| P12 "Concluído" | Accepted | Android's Done word |
| P15 "cursor" | Accepted, NR | The alternative "indicador de tempo" is long |
| P14 "Resplendor" | Accepted, NR | Correct but literary; "Brilho suave" is the fallback |
| "Fade in / Fade out / Fades" | Accepted | Loan words every Brazilian editor uses; allow-listed |
| P6 to P11, P13, P18 | Accepted | |
| P17 `format_slot_hint` "Toque para inserir texto" | **Change (P19)** | "inserir" next to "Adicionar foto": one verb. Budget raised so the natural sentence fits |
| P17 `make_video_title` "Vire um meme de vídeo" | **Change (P20)** | Reads as "become a meme". "Faça um meme de vídeo" |
| P17 `pack_need_title` "Precisa de 3 figurinhas…" | Accepted, polish | Dropped subject is colloquial. Optional: "Você precisa de 3 figurinhas para um pacote" (43; this is a centered title that wraps) |

### Hindi
| Entry | Verdict | Why |
| --- | --- | --- |
| H22 shortenings | Accepted, except three (H23) | "जुड़ रहा है" reads as "connecting"; `pack_emojis_help` changed the meaning ("people get your stickers" instead of "people find them"); the title needs a real fix (below) |

**Hindi budgets.** The code-point count overstates width: vowel signs, viramas and nuktas have none, so a Hindi string is about 0.7 of its count. Only Teko headlines stay in code points. This is in `TONE.md` and `GLOSSARY.md`. It is the reason four of the Hindi over-budget items pass untouched. Do not shorten more Hindi to hit a code-point number.

## 2. Strings that could not fit

For each, the layout is checked against the spec. "Raise" means I changed the budget in the spec; the engineer regenerates the CSV budgets from the specs.

| Key | Lang | Length / budget | Resolution |
| --- | --- | --- | --- |
| `fx_name_tilt_blur` | es "Desenfoque inclinado" | 20 / 16 | **Raise to 24.** Effects tile is 104 dp, about 16 characters a line, two lines at 100%, three at 200% (P4-06 States). "Desenfoque / inclinado" fits. No string change |
| `fx_name_radial_blur` | es | 17 / 16 | Same |
| `fx_name_tilt_blur` | pt "Desfoque inclinado" | 18 / 16 | Same |
| `position_tail_left` | es "Mover cola a la izquierda" | 25 / 24 | **Accept.** Spoken only (a11y), budget is advisory |
| `tr_push_*`, `tr_wipe_*`, `tr_dip_*` | pt | up to 19 / 16 | **Raise to 20** when no word is over 11 (tile names wrap, three lines at 200%, strip grows: P4-08 States). Longest word is "esquerda" or "Empurrar" (8). No string change |
| `pack_add` | pt "Adicionar ao WhatsApp" | 21 / 20 | **Raise to 22** (button is two thirds of the bar, about 24 characters; full width when stacked). No change |
| `censor_rect` | id "Persegi panjang" | 15 / 12 | **Raise to 16.** Tiles widen and labels wrap at 200% (P2-05). The standard word; "Persegi" alone means square |
| `credits_software` | id "Perangkat lunak sumber terbuka" | 30 / 28 | **Raise to 32.** Full-width row; wraps at 200% |
| `export_progress_title` | hi "एक्सपोर्ट हो रहा है" | 19 / 14 | **New copy: "एक्सपोर्ट जारी"** (14). It wrapped to two lines and pushed the frame down at 200% (render `exporting-hi-200.png`). Pairs with "एक्सपोर्ट पूरा" |
| `export_start` | hi "वीडियो एक्सपोर्ट करें" | 21 / 20 | **Raise to 22** (full-width button). No change |
| `export_try_lower` | hi | 24 / 20 | **Raise to 26** (full-width button; render `export-failed-encoder-hi-200.png` shows it on one line). No change |
| `pack_update` | hi | 23 / 22 | **Raise to 24.** No change |
| `packs_undo` | hi "पूर्ववत करें" | 12 / 10 | **Raise to 12.** Every other Undo is 12; the spec said "reuse the common label" |
| `photo_export_copying` | hi "कॉपी हो रहा है…" | 15 / 14 | **Raise to 16.** Same width as "सेव हो रहा है…" |
| `fx_seconds`, `transition_dur_value` | hi "सेकंड" | 11 / 10 and 8 | Hindi budget 12 for the readouts. No change |
| `sounds_region_choose` | all | 15 to 18 / 14 | **Not over budget.** The CSV took the 14 of `sounds_region_change`; the real budget is 30 (P3-02 line 164, now annotated). Engineer: fix the CSV generator's multi-key row |

## 3. Renders (viewed at 200%)

I opened `exporting-hi-200`, `export-failed-encoder-{hi,id,pt}-200` and `long-core-strings-{id,es,pt,hi}-200`. I did not open the 100% renders; the 200% case is the harder one.

- **Hindi Exporting heading wraps to two lines** and pushes the frame down; the bar and Cancel stay visible. Fixed by the new title. The failure heading "एक्सपोर्ट नहीं हुआ" also takes two lines at 200%; two lines is the allowed maximum, and the screen scrolls, so no change.
- id, es, pt, hi: nothing clipped, buttons full width, long bodies wrap cleanly. "Ekspor 720p" and "Exportar em 720p" fit one line.
- Both the id and the pt long-strings renders show "Canvas" inside "Ketuk Canvas di atas". That is the harness filling `%1$s`; in the app `%1$s` is the ratio ("9:16", spec P2-12). Not a bug, but the next render should fill a ratio.
- The pt render still says "Adicionar de arquivos", from before P18 ("Adicionar dos arquivos"). It wraps to two lines either way. Re-render pt after these changes.
- Not rendered and so unverified: transition tiles, effect tiles, censor tiles, pack buttons. The budgets above rest on the spec layouts. Add these to the device check list (`docs/qa/phase-5/engineer-hand-checks.md`): pt transitions strip at 200%, es effects grid at 200%, id Censor panel at 200%, pt and id pack bottom bar at 100% and 200%.

## 4. Store listing

Checked `store-listing-drafts.md` against the glossary after this pass.

- id: two words did not match the app ("blur", "pikselasi"); now "buram", "piksel". "Cerminkan" now matches the in-app flip once I26 is applied. "Hapus latar belakang" stays long on purpose (search term); the app label is "Hapus latar".
- es: matches (agrega, video, teléfono, acorta, "globos de diálogo", sonidos de memes).
- pt: matches (espelhe, apare, "Em alta", balões, figurinhas, "o Memix"). Uses "adicione", consistent with P19.
- hi: matches (ओपेसिटी, साउंड, सेव करें, ग्लोबल/लोकल, बबल, ब्लर).
- Titles and short descriptions are unchanged. Lengths unchanged.

## String changes for the engineer

Only `values-<lang>` files. After the change, rerun the key and placeholder coverage check and regenerate `review/<lang>.csv`.

| Key | Lang | File | New value |
| --- | --- | --- | --- |
| `crop_flip_h` | id | core/ui | Cerminkan horizontal |
| `crop_flip_v` | id | core/ui | Cerminkan vertikal |
| `a11y_state_flipped` | id | video-editor | Dicerminkan |
| `pack_add` | id | sticker-pack | Tambahkan ke WhatsApp |
| `pack_not_added` | id | sticker-pack | Belum ada di WhatsApp. Ketuk Tambahkan ke WhatsApp saat kamu siap. |
| `format_slot_hint` | pt | photo-editor | Toque para adicionar texto |
| `format_slot_bubble_hint` | pt | photo-editor | Toque para adicionar um balão |
| `a11y_format_slot`, `a11y_format_slot_bubble` | pt | photo-editor | same sentences with "adicionar" instead of any "inserir" |
| `make_video_title` | pt | photo-editor | Faça um meme de vídeo |
| `export_progress_title` | hi | export | एक्सपोर्ट जारी |
| `stickers_import_working` | hi | core/ui | जोड़ रहे हैं… |
| `pack_emojis_help` | hi | sticker-pack | इमोजी से लोग WhatsApp में आपके स्टिकर ढूंढ पाते हैं। |

**Budget changes** (already made in the specs, so the CSV generator picks them up): `fx_name_tilt_blur` and `fx_name_radial_blur` 24; every `tr_*` 20 (hi `transition_dur_value` 12); `pack_add` 22; `pack_update` 24; `packs_undo` 12; `censor_rect` 16; `credits_software` 32; `export_start` 22; `export_try_lower` 26; `photo_export_copying` 16; `format_slot_hint` 28; `format_slot_bubble_hint` 30. `sounds_region_choose` is 30.

## Files I changed

- `/home/user/memix/docs/ux/localization/REVIEW-P5-06a.md` (this file)
- `/home/user/memix/docs/ux/localization/GLOSSARY.md` (accepted terms, Hindi budget rule)
- `/home/user/memix/docs/ux/localization/TONE.md` (Hindi budgets count visible letters)
- `/home/user/memix/docs/ux/localization/known-fixes.md` (I26, I27, P19, P20, H23)
- `/home/user/memix/docs/ux/localization/store-listing-drafts.md` (id words, reviewer note)
- Specs, budgets only: `P1-12-export.md`, `P2-02-meme-formats.md`, `P2-05-draw-and-censor.md`, `P2-08-photo-export.md`, `P2-09-whatsapp-sticker-pack.md`, `P3-02-sounds-library.md`, `P4-06-video-effects.md`, `P4-08-transitions.md`, `P5-07-credits-and-licenses.md` (all under `/home/user/memix/docs/ux/specs/`)
