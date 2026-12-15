# Review package: Hindi (hi), Devanagari, आप

For the paid native reviewer (P5-06b). Written by Claude in P5-06a, 16 Dec 2026. Nobody who speaks hi natively has read these strings yet; your job is to make them sound right to a 13 to 25 year old who makes memes on a phone.

## What to review

- **`hi.csv`** (open in any spreadsheet): all 1600 strings of the app, one per row. Columns: `key`, `screen`, `spec` (the design spec the string comes from), `english`, `translation`, `budget` (the longest it may be, in characters, with placeholders filled in), `chars`, `note`, `renders` (folder of screenshots of that screen in `docs/ux/reviews/`; not every screen has one).
- Put your corrected text in a new column `reviewer` and a short reason in `reason`. Leave a row empty if it is fine. Please keep `%1$s`, `%1$d` and the order marks as they are; the build checks them.
- A `note` that says "Known fix: H3" refers to a decision in `docs/ux/localization/known-fixes.md`, with the reason. "Open choice" means a word we picked by reasoning and want you to confirm or replace (the table below).
- Spoken-only strings (`a11y_*`) are read by the screen reader; check that they sound natural when read aloud.

## Rules that apply (full text in `docs/ux/localization/TONE.md`)

Sentence case, verb first, one verb form per screen, no "please", no exclamation marks, no emoji. Errors say what happened, then what to do. Brand and file-type names (Memix, TikTok, WhatsApp, GIF, MP4 and so on) stay in Latin script. Credit lines in the Credits screen are legal text and are never translated.

## Chosen terms (the glossary for this language)

Rules specific to Hindi:
- **Loan words are written in Devanagari** when people say them in English (एक्सपोर्ट, ट्रिम, स्प्लिट, टेम्पलेट). Latin script stays only for brand names, file types and "fps/px/MB".
- **Spelling:** nasal sign ं (anusvara), never ँ, in running UI text: करें, हटाएं, बाएं, यहां, जांचें, आंकड़े, ऊंचाई. Nukta kept where the sound needs it (फ़ोन, फ़ाइल, फ़ोटो, ज़ूम, ज़्यादा) and dropped in "आखिरी", "खराब", "खत्म".
- **Gender:** साउंड, कटआउट, ऑडियो, ट्रैक, इफ़ेक्ट, फ़िल्टर, वीडियो, एडिटर are masculine. लेयर, क्लिप, फ़ोटो, तस्वीर, स्पीड, फ़ाइल, लाइब्रेरी, रिपोर्ट are feminine. Check every verb and adjective around them.
- **"Tap"** is टैप करें. Never दबाएं (press).

| English term | Chosen translation | Note |
| --- | --- | --- |
| meme | मीम | |
| meme sound | मीम साउंड | |
| sound (a library item) | साउंड | Masculine. The library item, not a human voice |
| voice (a person speaking, voice effects) | आवाज़ | Only for voiceover and voice effects, never for a library sound |
| audio | ऑडियो | "मूल ऑडियो" = original audio |
| voiceover | वॉइसओवर | |
| template | टेम्पलेट | |
| sticker | स्टिकर | |
| sticker pack | स्टिकर पैक | |
| caption | कैप्शन | |
| text | टेक्स्ट | |
| layer | लेयर | Feminine: "आपकी जोड़ी गई लेयर" |
| overlay | ओवरले | |
| clip | क्लिप | Feminine |
| timeline | टाइमलाइन | |
| track | ट्रैक | Also for "lane". Never "लेयर" for a track |
| playhead | प्लेहेड | |
| keyframe | कीफ़्रेम | |
| effect | इफ़ेक्ट | |
| filter | फ़िल्टर | |
| transition | ट्रांज़िशन | |
| export | एक्सपोर्ट | Verb: एक्सपोर्ट करें |
| watermark | वॉटरमार्क | |
| draft | ड्राफ़्ट | |
| project | प्रोजेक्ट | |
| trim | ट्रिम | |
| split | स्प्लिट | Never "बाँटें" |
| detach audio | ऑडियो अलग करें | |
| crop | क्रॉप | |
| speed | स्पीड | Never "गति" (see `known-fixes.md` H2). Feminine |
| reverse | उल्टा | |
| freeze frame | फ़्रेम रोकें | |
| green screen | ग्रीन स्क्रीन | |
| remove background | बैकग्राउंड हटाएं | |
| cut-out | कटआउट | One word, no hyphen |
| mask | मास्क | |
| blend (reserved) | ब्लेंड | "ब्लेंड मोड" |
| region | क्षेत्र | |
| trending | ट्रेंडिंग | |
| local | लोकल | Not "स्थानीय". Family: ट्रेंडिंग, लोकल, ग्लोबल |
| global | ग्लोबल | Not "वैश्विक" |
| credits | क्रेडिट | |
| license | लाइसेंस | |
| privacy | प्राइवेसी | "प्राइवेसी विकल्प" = privacy choices |
| usage statistics | उपयोग के आंकड़े | "उपयोग" is fine in this noun phrase |
| anonymous | अनाम | Not "गुमनाम" (reads as "missing, unknown person") |
| share (send a meme out) | शेयर करें | |
| share (usage data with us) | साझा करें | Different meaning, different word |
| gallery | गैलरी | |
| undo / redo | पूर्ववत करें / फिर से करें | |
| replace | रिप्लेस | Not "बदलें": that word is taken by "टेक्स्ट बदलें" and "क्रम बदलें" |
| change / edit | बदलें | |
| reorder | क्रम बदलें | |
| delete / remove | हटाएं | One verb |
| erase (brush) | मिटाएं | |
| save | सेव करें | Never "सहेजें" |
| import | इंपोर्ट | Anusvara spelling |
| try again | फिर कोशिश करें | One phrase everywhere. Never "फिर से" or "दोबारा" |
| adjust | एडजस्ट | |
| reset | रीसेट | |
| look | लुक | |
| style | स्टाइल | |
| opacity | ओपेसिटी | Never "पारदर्शिता" (that is transparency, the opposite). NR: "अपारदर्शिता" is the formal term |
| position | जगह | Not "स्थिति" (status). "जगह खाली करें" (free space) is a different sentence |
| size | साइज़ | |
| shape | आकार | Size and shape had one word before; now two |
| canvas | कैनवास | |
| ratio | अनुपात | |
| background | बैकग्राउंड | |
| blur | ब्लर | |
| favorite | पसंदीदा | |
| report | रिपोर्ट | Feminine |
| offline | ऑफ़लाइन | |
| phone | फ़ोन | With nukta |
| photo | फ़ोटो | Feminine |
| image / picture | तस्वीर | Gallery picture used as a background or sticker |
| connection | कनेक्शन | "कनेक्शन जांचें" |
| deep-fry | डीप-फ्राई | Transliterated everywhere |

### Terms added by the P5-06a read-through (not yet in `GLOSSARY.md`)

- all glossary terms are applied; "आवाज़" stays only for a human voice
- undo = पूर्ववत करें on every screen

## Choices we want you to confirm

| Language | Choice | Alternative |
| --- | --- | --- |
| hi | opacity = "ओपेसिटी" | "अपारदर्शिता" |
| hi | replace = "रिप्लेस" | "बदलें" |
| hi | "आवाज़" kept only for a human voice | reviewer may prefer "ऑडियो" for imported items |
| all | "Deep-fry" kept in Latin script (id, es, pt) | transliterate |

## Strings over their character budget

These were shortened as far as a natural phrase allowed. The designer decides whether to approve each or to give it a bigger slot; please suggest a shorter wording if you have one. Lengths count placeholders filled in (about 5 characters for a name, 2 for a number).

| Key | Screen | Characters | Budget |
| --- | --- | --- | --- |
| `export_progress_title` | Export and result screens | 19 | 14 |
| `export_try_lower` | Export and result screens | 23 | 20 |
| `packs_undo` | WhatsApp sticker packs | 12 | 10 |
| `pack_update` | WhatsApp sticker packs | 23 | 22 |
| `sounds_region_choose` | Sounds | 18 | 14 |
| `export_start` | Video editor | 21 | 20 |
| `fx_seconds` | Video editor | 10 | 10 |
| `transition_dur_value` | Video editor | 10 | 8 |
| `photo_export_copying` | Photo editor | 15 | 14 |

## Long-string renders

Screens with the longest strings at 200% font size are in `docs/ux/reviews/P5-06a/`.
