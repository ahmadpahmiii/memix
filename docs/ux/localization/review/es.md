# Review package: Spanish, Mexico (es), tú

For the paid native reviewer (P5-06b). Written by Claude in P5-06a, 16 Dec 2026. Nobody who speaks es natively has read these strings yet; your job is to make them sound right to a 13 to 25 year old who makes memes on a phone.

## What to review

- **`es.csv`** (open in any spreadsheet): all 1609 strings of the app, one per row. Columns: `key`, `screen`, `spec` (the design spec the string comes from), `english`, `translation`, `budget` (the longest it may be, in characters, with placeholders filled in), `chars`, `note`, `renders` (folder of screenshots of that screen in `docs/ux/reviews/`; not every screen has one).
- Put your corrected text in a new column `reviewer` and a short reason in `reason`. Leave a row empty if it is fine. Please keep `%1$s`, `%1$d` and the order marks as they are; the build checks them.
- A `note` that says "Known fix: H3" refers to a decision in `docs/ux/localization/known-fixes.md`, with the reason. "Open choice" means a word we picked by reasoning and want you to confirm or replace (the table below).
- Spoken-only strings (`a11y_*`) are read by the screen reader; check that they sound natural when read aloud.

## Rules that apply (full text in `docs/ux/localization/TONE.md`)

Sentence case, verb first, one verb form per screen, no "please", no exclamation marks, no emoji. Errors say what happened, then what to do. Brand and file-type names (Memix, TikTok, WhatsApp, GIF, MP4 and so on) stay in Latin script. Credit lines in the Credits screen are legal text and are never translated.

## Chosen terms (the glossary for this language)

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

## Choices we want you to confirm

| Language | Choice | Alternative |
| --- | --- | --- |
| es | trim = "acortar" | "ajustar duración" |
| es | slot = "hueco" | "espacio" |
| es | cut-out = "recorte" (same noun as a crop) | "silueta" |
| all | "Deep-fry" kept in Latin script (id, es, pt) | transliterate |

## Strings over their character budget

After the designer's budget changes (P5-06a review) these are the strings still over. Lengths count placeholders filled in (about 5 characters for a name, 2 for a number); Hindi counts 0.7 of its code points, except Teko headlines, as in TONE.md. Please suggest a shorter wording if you have one.

| Key | Screen | Characters | Budget |
| --- | --- | --- | --- |
| `keyframe_added` | Video editor | 30 | 30 |

## Long-string renders

Screens with the longest strings at 200% font size are in `docs/ux/reviews/P5-06a/`.
