# Review package: Indonesian (id), kamu

For the paid native reviewer (P5-06b). Written by Claude in P5-06a, 16 Dec 2026. Nobody who speaks id natively has read these strings yet; your job is to make them sound right to a 13 to 25 year old who makes memes on a phone.

## What to review

- **`id.csv`** (open in any spreadsheet): all 1601 strings of the app, one per row. Columns: `key`, `screen`, `spec` (the design spec the string comes from), `english`, `translation`, `budget` (the longest it may be, in characters, with placeholders filled in), `chars`, `note`, `renders` (folder of screenshots of that screen in `docs/ux/reviews/`; not every screen has one).
- Put your corrected text in a new column `reviewer` and a short reason in `reason`. Leave a row empty if it is fine. Please keep `%1$s`, `%1$d` and the order marks as they are; the build checks them.
- A `note` that says "Known fix: H3" refers to a decision in `docs/ux/localization/known-fixes.md`, with the reason. "Open choice" means a word we picked by reasoning and want you to confirm or replace (the table below).
- Spoken-only strings (`a11y_*`) are read by the screen reader; check that they sound natural when read aloud.

## Rules that apply (full text in `docs/ux/localization/TONE.md`)

Sentence case, verb first, one verb form per screen, no "please", no exclamation marks, no emoji. Errors say what happened, then what to do. Brand and file-type names (Memix, TikTok, WhatsApp, GIF, MP4 and so on) stay in Latin script. Credit lines in the Credits screen are legal text and are never translated.

## Chosen terms (the glossary for this language)

| English term | Chosen translation | Note |
| --- | --- | --- |
| meme | meme | Lowercase, never "meme-meme" |
| meme sound | suara meme | Track name, tool name, screen title |
| sound (a library item) | suara | One "suara"; never "bunyi" or "lagu" |
| audio (a track, a file, original audio) | audio | "Audio asli" = original audio |
| voiceover | rekam suara | Tool label. NR: "pengisi suara" is the formal term |
| template | template | Not "templat" (KBBI form). CapCut and Canva Indonesia use "template" |
| sticker | stiker | |
| sticker pack | paket stiker | |
| caption / text | teks | Meme captions are just "teks" in the editors |
| layer (photo editor) | lapisan | |
| overlay (video picture-in-picture) | overlay | Loan word; different object from a layer |
| clip | klip | |
| timeline | linimasa | |
| track (a timeline row) | trek | Also for "lane". Never "lapisan" for a track |
| playhead | playhead | Loan word. NR: no common Indonesian term |
| keyframe | keyframe | |
| effect | efek | |
| filter | filter | |
| transition | transisi | |
| export | ekspor | Verb and noun |
| watermark | watermark | Matches Instagram and TikTok Indonesia UI |
| draft | draf | |
| project | proyek | |
| trim (shorten a clip's ends) | persingkat | Different from crop. NR confirm; fallback "potong ujung" |
| split | pisahkan | |
| detach audio | lepas audio | Not "pisahkan audio" (that is split) |
| crop | pangkas | Android convention (Google Photos) |
| speed | kecepatan | |
| reverse | balik | |
| freeze frame | bekukan frame | |
| green screen | layar hijau | |
| remove background | hapus latar | Not "hapus BG" |
| cut-out (the result of background removal) | potongan | "Potong" the verb is only for cut-out, never trim |
| mask | masker | |
| blend (reserved) | campur | "Mode campur" |
| region | wilayah | Not "daerah", "kawasan" |
| trending | tren | |
| local | lokal | |
| global | global | |
| credits | kredit | |
| license | lisensi | |
| privacy choices | pilihan privasi | |
| usage statistics | statistik penggunaan | |
| share (send to an app) | bagikan | "Bagikan ke" heading |
| share (data with us) | bagikan | Same verb |
| gallery | galeri | |
| undo / redo | urungkan / ulangi | |
| replace | ganti | |
| delete | hapus | One verb for delete and remove |
| remove | hapus | |
| erase (brush) | hapus | Context shows it is the brush |
| save | simpan | |
| try again | coba lagi | |
| adjust (brightness etc.) | sesuaikan | Not "atur" |
| reset | atur ulang | |
| reorder | atur urutan | |
| look (text look preset) | tampilan | Not "gaya" (that is Style) |
| style | gaya | |
| opacity | opasitas | |
| position | posisi | |
| size | ukuran | |
| canvas | kanvas | |
| ratio | rasio | |
| background (canvas) | latar | |
| blur | buram | |
| favorite | favorit | |
| report | laporkan | |
| import | impor | |
| offline | offline | |
| phone | ponsel | Never "HP" |
| tap | ketuk | Never "tekan" or "klik" |
| deep-fry | Deep-fry | Meme term, kept in Latin script in id, es and pt |
| easing (keyframes) | kehalusan | P5-06a. NR: "pelonggaran" is Adobe's formal term |
| sound on / off | nyalakan / matikan | Never "bunyikan" (makes it ring) |
| add | tambah (label with a direct object: "Tambah teks"); tambahkan (with a destination: "Tambahkan ke WhatsApp", "Ditambahkan ke WhatsApp") | P5-06a. Both forms are right; the rule picks one per pattern |
| flip (mirror a picture) | cerminkan | P5-06a, **new** (I26). Spoken state "dicerminkan". "Balik" stays reverse only; "Cermin" is the Mirror effect and mask |
| open-source software | perangkat lunak sumber terbuka | One phrase in Credits and About |

## Choices we want you to confirm

| Language | Choice | Alternative |
| --- | --- | --- |
| id | trim = "persingkat" | "potong ujung" |
| id | playhead = "playhead" | "penanda waktu" |
| id | voiceover = "rekam suara" | "pengisi suara" |
| all | "Deep-fry" kept in Latin script (id, es, pt) | transliterate |

## Strings over their character budget

After the designer's budget changes (P5-06a review) these are the strings still over. Lengths count placeholders filled in (about 5 characters for a name, 2 for a number); Hindi counts 0.7 of its code points, except Teko headlines, as in TONE.md. Please suggest a shorter wording if you have one.

| Key | Screen | Characters | Budget |
| --- | --- | --- | --- |
| `transition_dur_value` | Video editor | 8 | 8 |

## Long-string renders

Screens with the longest strings at 200% font size are in `docs/ux/reviews/P5-06a/`.
