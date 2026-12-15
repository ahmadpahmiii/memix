# Memix tone and style, per language

Ticket: P5-06a. Owner: ux-designer. Companion to `GLOSSARY.md` (terms) and `known-fixes.md` (string changes). English source voice, from the design brief: sentence case, verb first, "you/your", no emoji in chrome, no exclamation marks, plain words, a little dry humour only in empty states (for example "Go make something unhinged").

## All languages

- **Sentence case.** Capitalise the first word and proper nouns only. No title case in tabs, sheets or buttons (Spanish "Mis sonidos", not "Mis Sonidos"). Hindi has no case.
- **Verb first.** Buttons and tool labels start with the action (or are one noun for a tool). Sentences tell the user what to do next.
- **No emoji** in chrome. No exclamation marks. No "please" (por favor, tolong, कृपया) in errors; the instruction itself is polite enough.
- **Imperative form.** One verb form per language (below) in every button, hint and toast. Do not mix infinitive and imperative inside one screen.
- **Errors say what to do next**, in this order: what happened (short), what to do. "Couldn't download. Tap to try again." Keep that order.
- **Numbers, units, timecodes** are never translated. Decimal separator comes from `decimal_separator`. A no-break space (` `) between number and unit, as in the English file.
- **Brand and file-type names** stay in Latin script in every language (list at the top of `GLOSSARY.md`).
- **Placeholders** (`%1$s`, `%2$d`) stay exactly as in English, and may be reordered with positional markers (`%2$d ... %1$d`) when the grammar needs it (Hindi "%2$d में से %1$d" already does).

## How to stay inside a character budget

Budgets are in the screen specs (`docs/ux/specs/*` → Copy). A budget is the longest the string may be in any language, including filled placeholders.

Typical growth against English (Assumption from the strings already in the repo; measure, don't trust): Spanish +20 to 30%, Portuguese +20 to 30%, Indonesian +15 to 25%, Hindi +0 to 15% in code points but 1.3 to 1.5 times taller per line.

1. **Shorten by choosing a shorter synonym**, not by dropping the verb. "Reemplazar" to "Cambiar" is allowed only if the glossary allows it. Otherwise ask the designer for a budget change.
2. **Drop possessives first** ("tus", "seu", "-mu", "आपका"). "Delete your sound" can be "Elimina el sonido".
3. **Drop "the" and filler** ("jadi", "então", "इसलिए") before dropping meaning.
4. **Use the standard short form** where one exists: min, s, MB; "Ver todo"; "Voltar". No invented abbreviations (never "HP", never "tdk").
5. **Never truncate with "…"** to fit. A string that cannot fit goes back to the designer with the measured width.
6. **Two-line limit** on toasts and buttons that the spec says wrap; one line on tabs, chips and tool labels. Tool labels in the bottom bar fit about 12 to 14 characters at the default font scale.
7. **Check at 200% font scale** on a 360 dp wide screen in the review renders. A string that fits at 100% and wraps at 200% in a one-line slot is a fail even if it is under budget.
8. A string that is over budget in one language is **logged in the review package** with its length and the budget, so the designer can approve it or ask for a change. Do not silently ship it.

---

## Indonesian: **kamu**

- **Why:** the audience is TikTok and Reels creators, 13 and up. Casual apps in this space (TikTok, CapCut, Instagram Indonesia) address the user as "kamu". "Anda" reads like a bank. The shipped strings already use "-mu" ("koneksimu", "Fotomu"); keep it.
- **Form:** bare verb imperative without "-lah" or "silakan": "Pilih video", "Ketuk untuk coba lagi". Possessives "-mu" attached ("videomu"); drop them where the sentence is clear without.
- **Casual words:** allowed only on the Home hero ("Bikin meme"). Buttons use the neutral "Buat". No slang in errors.
- **Loan words:** keep the ones users say (video, foto, filter, template, watermark, offline, online, preview is "pratinjau" in prose but "playhead" stays). Prefer "ponsel" to "HP", "ketuk" to "tekan".
- **Length:** Indonesian runs long on compound verbs ("Persingkat", "Sesuaikan"). Prefer the base verb over "me-"/"-kan" forms when both exist and the meaning is equal.

## Spanish, Latin America (Mexico): **tú**

- **Why:** apps aimed at young creators in Mexico (TikTok, Instagram, CapCut) use "tú". "Usted" is too formal; "vos" and "vosotros" are not Mexican. One neutral Latin American register serves the five target countries well enough, with Mexico as the tie-breaker.
- **Form:** tú imperative in sentences ("Toca", "Elige", "Conéctate"). Single-verb button and tool labels use the infinitive, as Google's es-419 UI does ("Guardar", "Agregar", "Cancelar"). Sentences that start a flow use the imperative ("Empieza con una plantilla").
- **Avoid Spain:** móvil, ordenador, vale, pulsa, coger, vídeo (accented), añadir (use "agregar"), "Dale a". Use: teléfono, toca, presiona, video, agregar.
- **Avoid slang** that is regional ("chido", "padre"). A meme app is allowed to be dry, not local.
- **Punctuation:** opening ¿ and ¡ always. No ¡ in chrome anyway.
- **Gender:** neutral nouns where there is a choice ("Elige otra" refers to a feminine "plantilla"); check agreement after each edit.

## Portuguese, Brazil: **você**

- **Why:** in Brazil "você" is the default in apps and "tu" is regional. The third-person imperative that goes with it ("Toque", "Escolha", "Conecte-se") is what Instagram, TikTok and WhatsApp use. Never mix "tu" forms.
- **Form:** imperative in sentences ("Toque para tentar de novo"). Single-verb labels use the infinitive, as Android does ("Salvar", "Cancelar", "Criar"). The Home hero is a sentence: "Faça um meme".
- **Avoid Portugal:** ecrã, telemóvel, ficheiro, partilhar, guardar (for save), utilizador, "a fazer". Use: tela, celular, arquivo, compartilhar, salvar, usuário, "fazendo".
- **Brazilian wording:** "baixar" for download, "tentar de novo", "em alta" for trending.
- **Length:** Portuguese is the longest of the five on average. Use "Desfazer", "Refazer" over longer phrases; "aparar" is shorter than "cortar as pontas".

## Hindi, Devanagari: **आप**, casual

- **Why:** "आप" is the safe register for an app (तुम is rude to strangers, तू is rude), and the casual tone comes from short sentences and everyday loan words, not from a different pronoun. Current drafts say "आप" almost everywhere; one string ("जाओ, कुछ ... बनाओ") broke that and is fixed in `known-fixes.md` H14.
- **Form:** polite imperative "-ें" (करें, चुनें, जोड़ें). Buttons and tool labels use it too. No "कृपया".
- **Words:** everyday English loan words in Devanagari beat formal Sanskrit-derived words: एक्सपोर्ट not निर्यात, फ़ोन not दूरभाष, टेम्पलेट not प्रारूप. Formal words only where users say them (क्षेत्र, भाषा, पसंदीदा, अनुपात).
- **Spelling and gender:** `GLOSSARY.md` Hindi rules (anusvara ं, nukta, gender list).
- **Punctuation:** danda "।" ends a sentence; a full stop "." only after Latin text at the end of a string ("MP3, M4A या WAV आज़माएं।" keeps the danda). Spoken a11y rows use "।" as the separator, built from a string resource (see P1-02 review).
- **Numbers:** Western digits (0 to 9), as the whole app uses.
- **Display font (headlines, Home hero, entry cards, Create sheet, Export heading, empty-state titles):** Teko Bold replaces Anton, because Anton has no Devanagari. Setup, sizes and line height are in `docs/DESIGN_SYSTEM.md` → "Hindi display face". For copy this means:
  - headlines at 40/60 sp and 28/44 sp: a Hindi headline wraps sooner than English because Devanagari conjuncts are wide; keep headlines to 14 code points on one line, two lines at most;
  - **budgets for every other Hindi string count visible letters, not code points** (P5-06a; Assumption, from the renders): vowel signs, viramas and nuktas take no width, so a Hindi string is about 0.7 of its code-point count in width. A Hindi string up to 1.3 times its budget in code points passes if the 200% render shows no clipping. Do not shorten Hindi copy only to hit a code-point count;
  - never add letter spacing; it opens the headline bar (shirorekha) between letters;
  - the whole headline is one face, Latin letters included (Teko), so "Memix" inside a Hindi headline renders in Teko, not Anton. The wordmark alone stays Anton;
  - UI text (Space Grotesk roles) falls back to the system Devanagari face (Noto Sans Devanagari on Android); line heights in the type tokens already allow the marks above and below the line, so do not shorten them to save space;
  - user captions in Hindi are drawn by Teko Bold under "Classic" and by the font's own Devanagari in the other four fonts; never promise the user that Anton will draw Hindi.
- **Test strings for renders:** a long conjunct string ("स्क्रीन के निर्देश"), a string with a candrabindu and a vocalic-r mark ("पृष्ठ ँ"), and the longest Hindi toast of each screen at 200% font scale.
