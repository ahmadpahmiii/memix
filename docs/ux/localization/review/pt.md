# Review package: Portuguese, Brazil (pt), você

For the paid native reviewer (P5-06b). Written by Claude in P5-06a, 16 Dec 2026. Nobody who speaks pt natively has read these strings yet; your job is to make them sound right to a 13 to 25 year old who makes memes on a phone.

## What to review

- **`pt.csv`** (open in any spreadsheet): all 1602 strings of the app, one per row. Columns: `key`, `screen`, `spec` (the design spec the string comes from), `english`, `translation`, `budget` (the longest it may be, in characters, with placeholders filled in), `chars`, `note`, `renders` (folder of screenshots of that screen in `docs/ux/reviews/`; not every screen has one).
- Put your corrected text in a new column `reviewer` and a short reason in `reason`. Leave a row empty if it is fine. Please keep `%1$s`, `%1$d` and the order marks as they are; the build checks them.
- A `note` that says "Known fix: H3" refers to a decision in `docs/ux/localization/known-fixes.md`, with the reason. "Open choice" means a word we picked by reasoning and want you to confirm or replace (the table below).
- Spoken-only strings (`a11y_*`) are read by the screen reader; check that they sound natural when read aloud.

## Rules that apply (full text in `docs/ux/localization/TONE.md`)

Sentence case, verb first, one verb form per screen, no "please", no exclamation marks, no emoji. Errors say what happened, then what to do. Brand and file-type names (Memix, TikTok, WhatsApp, GIF, MP4 and so on) stay in Latin script. Credit lines in the Credits screen are legal text and are never translated.

## Chosen terms (the glossary for this language)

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

## Choices we want you to confirm

| Language | Choice | Alternative |
| --- | --- | --- |
| pt | trim = "aparar" | "ajustar" |
| pt | playhead = "cursor" | "indicador de tempo" |
| all | "Deep-fry" kept in Latin script (id, es, pt) | transliterate |

## Strings over their character budget

After the designer's budget changes (P5-06a review) these are the strings still over. Lengths count placeholders filled in (about 5 characters for a name, 2 for a number); Hindi counts 0.7 of its code points, except Teko headlines, as in TONE.md. Please suggest a shorter wording if you have one.

| Key | Screen | Characters | Budget |
| --- | --- | --- | --- |
| `pack_need_title` | WhatsApp sticker packs | 43 | 40 |

## Long-string renders

Screens with the longest strings at 200% font size are in `docs/ux/reviews/P5-06a/`.
