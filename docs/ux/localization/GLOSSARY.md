# Memix localization glossary

Ticket: P5-06a (final translation pass, Claude). Owner: ux-designer. Written 15 Dec 2026.
Status: **designer's proposal for the Claude pass; each language's native reviewer confirms it in P5-06b.** Evidence strength: **Guidance** where a platform or a competitor's wording is cited, **Assumption** where it is our reasoning (marked "NR" = native reviewer to confirm).

How this was built: all five `values*/strings.xml` sets under the repo were read for Hindi in full (about 1,560 strings). For id, es and pt, the product terms were audited by search across every file and the shared screens (home, onboarding, app shell, templates, credits, core UI) were read line by line; a full line-by-line read of id, es and pt in the large files (video editor, photo editor, sounds, export) is still part of the P5-06a build pass. The fixes found so far are in `known-fixes.md`.

## Rules that apply to every language

- **Never translated:** Memix, TikTok, Instagram, WhatsApp, YouTube, Shorts, Google, GIF, WebP, PNG, JPG, MP4, MP3, M4A, WAV, CC0, CC BY, fps, px, MB, kB, ratios such as 9:16, the "×" in speeds, and credit/source host names.
- **One English term = one translation.** If a word below has two rows, the second names a different English concept, not a synonym.
- **Buttons and tool labels**: one verb or noun, sentence case, no full stop. **Hints and toasts**: full sentences, one full stop, no exclamation marks.
- **Gender and number** are fixed per term below (matters for Hindi and the Romance languages, which inflect verbs and adjectives around the noun).
- Terms marked **reserved** are not built yet (P4-03a blend modes, deferred); the word is chosen now so it does not drift later.
- Tone, formality and character budgets: `TONE.md`. Exact string changes: `known-fixes.md`.

---

## Indonesian (id) — kamu, informal-polite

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

---

## Spanish, Latin American (es, Mexico) — tú

| English term | Chosen translation | Note |
| --- | --- | --- |
| meme | meme | Plural "memes" |
| meme sound | sonido de meme | Plural "sonidos de memes" |
| sound (a library item) | sonido | |
| audio | audio | "Audio original" |
| voiceover | voz en off | |
| template | plantilla | |
| sticker | sticker | WhatsApp's own word in es-MX. Plural "stickers" |
| sticker pack | paquete de stickers | WhatsApp Latin America wording. Not "pack" |
| caption / text | texto | |
| layer (photo editor) | capa | |
| overlay | superposición | |
| clip | clip | Masculine |
| timeline | línea de tiempo | |
| track | pista | Also for "lane". Never "capa" for a track |
| playhead | cabezal | |
| keyframe | fotograma clave | |
| effect | efecto | |
| filter | filtro | |
| transition | transición | |
| export | exportar | |
| watermark | marca de agua | |
| draft | borrador | |
| project | proyecto | |
| trim | acortar | Not "recortar" (that is crop). NR confirm |
| split | dividir | |
| detach audio | separar audio | |
| crop | recortar | |
| speed | velocidad | |
| reverse | invertir | |
| freeze frame | congelar fotograma | |
| green screen | pantalla verde | |
| remove background | quitar fondo | |
| cut-out | recorte | NR: shares the word with crop's noun; context (background panel) separates them |
| mask | máscara | |
| blend (reserved) | fusión | "Modo de fusión" |
| region | región | |
| trending | tendencias | |
| local | local | |
| global | global | |
| credits | créditos | |
| license | licencia | |
| privacy choices | opciones de privacidad | |
| usage statistics | estadísticas de uso | |
| share | compartir | |
| gallery | galería | |
| undo / redo | deshacer / rehacer | |
| replace | reemplazar | |
| delete | eliminar | |
| remove | quitar | |
| erase (brush) | borrar | Also "Borrar búsqueda" (clear search) |
| save | guardar | |
| add | agregar | Not "añadir" (Spain). See `known-fixes.md` E1 |
| try again | reintentar (button), inténtalo de nuevo (sentence) | |
| adjust | ajustar | |
| reset | restablecer | |
| reorder | reordenar | |
| look | look | Loan word |
| style | estilo | |
| opacity | opacidad | |
| position | posición | |
| size | tamaño | |
| canvas | lienzo | |
| ratio | proporción | |
| background (canvas) | fondo | |
| blur | desenfoque | |
| favorite | favorito | |
| report | reportar | Mexican usage; pt uses "denunciar" |
| import | importar | |
| video | video | No accent in Mexico: "video", never "vídeo" |
| phone | teléfono | Never "móvil" (Spain) |
| tap | toca | Never "pulsa". "Mantén presionado" for long press |
| deep-fry | Deep-fry | Kept in Latin script |
| speech bubble | globo | P5-06a. Not "bocadillo" (Spain). Plural "globos"; in a sentence "globo de diálogo" is fine |
| settings | configuración | Android es-419 word; never "ajustes" |
| headphones | audífonos | Never "auriculares" |
| check (verb) | revisa | Never "comprueba" |
| glow (effect) | resplandor | Brightness stays "brillo". Spelled with "a": never "resplendor" |
| sun leak (effect) | fuga de sol | Light leak is "fuga de luz" |
| push / wipe (transitions) | empuje / barrido | Tile names, noun form: "Empuje izquierda", "Barrido derecha" |
| censor (the layer) | censura | Feminine: "una censura", never "un censurador" |
| dismiss (toast) | cerrar | One word; never "descartar" |
| easing | suavizado | |

---

## Portuguese, Brazil (pt) — você

| English term | Chosen translation | Note |
| --- | --- | --- |
| meme | meme | |
| meme sound | som de meme | Plural "sons de memes" |
| sound (a library item) | som | |
| audio | áudio | |
| voiceover | narração | |
| template | modelo | Matches CapCut pt-BR |
| sticker | figurinha | WhatsApp pt-BR word. Never "sticker" in running text |
| sticker pack | pacote de figurinhas | |
| caption | legenda | Home entry card only |
| text (tool) | texto | |
| layer (photo editor) | camada | |
| overlay | sobreposição | |
| clip | clipe | |
| timeline | linha do tempo | |
| track | faixa | Also for "lane". Never "camada" for a track |
| playhead | cursor | NR: Adobe pt-BR uses "indicador de tempo atual" |
| keyframe | quadro-chave | |
| effect | efeito | |
| filter | filtro | |
| transition | transição | |
| export | exportar | |
| watermark | marca d'água | |
| draft | rascunho | |
| project | projeto | |
| trim | aparar | Not "cortar" (that is crop) |
| split | dividir | |
| detach audio | separar áudio | |
| crop | cortar | Android convention |
| speed | velocidade | |
| reverse | inverter | |
| freeze frame | congelar quadro | |
| green screen | tela verde | Note: "tela" is also the canvas |
| remove background | remover fundo | |
| cut-out | recorte | |
| mask | máscara | |
| blend (reserved) | mesclagem | "Modo de mesclagem" |
| region | região | |
| trending | em alta | |
| local | local | |
| global | global | |
| credits | créditos | |
| license | licença | |
| privacy choices | opções de privacidade | |
| usage statistics | estatísticas de uso | |
| share | compartilhar | Never "partilhar" (Portugal) |
| gallery | galeria | |
| undo / redo | desfazer / refazer | |
| replace | substituir | |
| delete | excluir | |
| remove | remover | |
| erase (brush) | apagar | |
| save | salvar | Never "guardar" (Portugal) |
| try again | tentar de novo | |
| adjust | ajustar | |
| reset | redefinir | |
| reorder | reordenar | |
| look | look | Loan word |
| style | estilo | |
| opacity | opacidade | |
| position | posição | |
| size | tamanho | |
| canvas | tela | Collides with "tela verde"; context separates them |
| ratio | proporção | |
| background (canvas) | fundo | |
| blur | desfoque | |
| favorite | favorito | |
| report | denunciar | Android and WhatsApp pt-BR |
| import | importar | |
| phone | celular | Never "telemóvel" |
| file | arquivo | Never "ficheiro" |
| tap | toque | |
| deep-fry | Deep-fry | Kept in Latin script |
| flip (mirror a picture) | espelhar | P5-06a. Reverse stays "inverter". Transition "Flip" is "Virar" |
| done | concluído | Every screen (Android's word). Not "pronto", "concluir" |
| glow (effect) | resplendor | Brightness stays "brilho". NR: "brilho suave" is the alternative |
| playhead | cursor | Everywhere, including spoken strings: never "posição atual" |
| search | pesquisar | Never "buscar" |
| the app | o Memix | Masculine: "pelo Memix", "no Memix" |
| offline | offline | One word |
| pet | pet | Never "bicho" |
| dismiss (toast) | fechar | One word; never "dispensar" |
| fade in / fade out / fades | Fade in / Fade out / Fades | Loan words kept in Latin script (allow-listed) |
| easing | suavização | |
| add (a label) | adicionar | Never "inserir" (one verb: see P19) |
| typewriter (text animation) | digitação | |

---

## Hindi (hi), Devanagari — आप, casual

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
| exporting (a title) | एक्सपोर्ट जारी | P5-06a. Pairs with "एक्सपोर्ट पूरा" (exported). Teko headline: 14 code points, one line |
| adding (progress) | जोड़ रहे हैं… | Never "जुड़ रहा है" (reads "connecting") |

**Hindi budgets.** A character budget in the specs counts what a reader sees (letters with their marks, about 0.7 of the code points). Only Teko headlines are counted in code points (14), because Teko's conjuncts are wide. See `TONE.md`.
