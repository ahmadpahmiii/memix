# Credits and licenses · P5-07

> **Draft for build, 12 Dec 2026.** Decided as recommended under the owner's 17 Nov working mode; questions at the end. The way in is the About sheet (`P5-01-consent-privacy-and-about.md`).

Read first, not repeated here: `P5-01-consent-privacy-and-about.md` (entry), `P3-02-sounds-library.md` (search field, placeholder rows, offline strip), `P3-03-sound-preview-and-details.md` (a sound's own credit line), `P2-09-whatsapp-sticker-pack.md` (a pushed screen with a back arrow), PRD → Content and licensing policy and Legal (credits screen: "open-source licenses, font licenses, sound credits"), `docs/TECHNICAL_DESIGN.md` (catalog columns `source_url`, `license_type`, `license_proof`, `credit`).

## Job
"Show who made what Memix uses, completely and honestly." It is a legal and goodwill screen, not a feature: CC-BY needs a visible credit, OFL and Apache need their notices, and the owner has to be able to point at the list (PRD: "A CC-BY sound is accepted only when an in-app credit satisfies its license"). Few people open it; the people who do (a creator, a reviewer, a store reviewer) need to find a name fast and trust the list is complete.

**Done when** (TICKETS): every CC-BY item's credit is listed. **That means the whole live catalog** (every active sound, template and sticker pack whose license asks for a credit), not only rows already cached on this phone.

**The one blue action:** none. The only blue is links ("Source", "Try again" Quiet buttons).

## Entry and exit
- **In:** About sheet → "Credits and licenses" (P5-01). No other way in (a sound's details sheet already shows that sound's own credit, P3-03). No deep link.
- **Structure:** an **index screen** with five section rows, then one **list screen** per section, then, for software and fonts only, one **license text page**. A pushed screen each (320 ms), `arrow_back` at the start of every top bar, back returns one level, and from the index back returns to Home (focus on the About button).
- **Why a split, not one long list:** the catalog sections can be hundreds of rows and need the network; fonts and software are fixed and always work offline. Separate screens let each have its own loading, offline and search state, and "Fonts" is never blocked by a bad connection (Assumption; QA times the first open).
- **Kept:** each catalog list's last copy on the phone (below). Nothing else; scroll position isn't restored after leaving.

## Layout
Board: none. Built from the design system: a full screen on `canvas`, top bar with `arrow_back` (IconButton, 48) and the title in `title-l`, status-bar inset, bottom inset. Rows use `surface` blocks only where noted.

### Index screen
- Title "Credits and licenses".
- **Intro** in `body` `text-secondary`, `space-4` gutters: "Memix uses sounds, templates, fonts and software that other people made and shared. Thank you."
- **Five navigation rows** (`nav-row-height`, `surface-raised`, `radius-md`, `space-3` apart, title `body-strong`, subtitle `label` `text-secondary`, `chevron_right`):
  1. **Meme sounds**: "Who made the sounds in the library"
  2. **Templates**: "Who made the templates"
  3. **Sticker packs**: "Who made the sticker packs"
  4. **Fonts**: "Typefaces used in Memix and in captions"
  5. **Open-source software**: "Libraries Memix is built with"
- Fits 360 × 640 without scrolling at 100% font; scrolls at 200%.
- The rows are always enabled. Rows 1 to 3 need data; if there isn't any they say so on their own screen (States), not here.

### Catalog list screens (Meme sounds, Templates, Sticker packs)
From the top, under the top bar:
1. **Note** (`label` `text-secondary`, wraps): "Only items that ask for a credit are listed. Free-to-use items and Memix's own need none."
2. **Search field** (the Sounds library's field, `search` icon, hint "Find a credit"), pinned under the note; filters the loaded list by title or credit text as the user types (no network, instant).
3. **List** (lazy), sorted A to Z by title (the title in the app's language, falling back to English), `space-2` row padding, a `hairline` divider (1 px, decorative) between rows. Each row:
   - **Title** in `body-strong` `text`, wraps.
   - **Credit line** in `label` `text-secondary`, wraps, never cut: the stored credit text exactly as the catalog has it, for example "Boom by user, Freesound (CC BY 4.0, edited)". It is legal text: **never translated, never shortened**.
   - **Source**: a Quiet button (`label`, `primary`, at least `touch-target` tall) at the row's end, shown when the item has a `source_url`; opens the page in the browser. At large font it drops under the credit line.
   - The row itself isn't a button (no press state): the credit is for reading.
4. **Footer** row only while more pages are loading or one failed (States).

### Fonts screen (static)
Note: none. List rows (no search; there are 8): the font's name in `body-strong`, "SIL Open Font License 1.1" and the copyright line in `label` `text-secondary`; `chevron_right`; a tap opens the license text page. Fonts: Anton, Space Grotesk, Space Mono, Teko, Poppins, Baloo 2, Kalam, Rozha One (`design/tokens.json` → `type.fonts` and `caption`; the generator reads the same list, so a new font can't be forgotten).

### Open-source software screen (static)
Search field "Find a library"; then rows sorted A to Z: library name in `body-strong`, license short name ("Apache-2.0", "MIT") and version in `label` `text-secondary`, `chevron_right`; a tap opens the license text page. The list includes MediaPipe (Apache-2.0) and the bundled model's notice, and every Kotlin, Compose, Media3, Coil, Koin, Ktor, SQLDelight and Supabase library the build ships. **Only licenses that allow shipping in a closed-source app appear: never GPL or LGPL** (the generator fails the build on those: a build-time rule, below).

### License text page
Top bar: back arrow and the library's or font's name as the title (`title`, wraps up to the available height, never cut). Under it a scrolling `body` `text` block: the copyright lines, then the full license text, with line breaks kept and long lines wrapped. Text is selectable. One text, not translated.

## States
| State | What shows | Copy |
| --- | --- | --- |
| Index, default | Intro and five rows | `credits_*` |
| Catalog list, first open, loading (over 300 ms) | The note, the search field, six static placeholder rows (`surface-raised` bars, no shimmer, MOTION 2), and a status line "Loading credits…" | `credits_loading` |
| Catalog list, ready | Rows A to Z | none |
| Catalog list, more pages loading | The first page is readable and scrolls; a **static** footer row "Loading more credits…" at the end; search covers what's loaded and the strip below says so | `credits_loading_more`, `credits_search_partial` |
| A later page failed | Footer: "Couldn't load the rest of the list." with a Quiet **Try again** | `credits_page_failed`, `credits_retry` |
| Offline, a saved copy exists | The saved list, with a `surface-raised` strip above it: "You're offline. Showing the list saved on this phone." | `credits_offline_stale` |
| Offline or error, no saved copy | Centered block on `canvas`: title "Can't load credits", body "Connect to the internet, then try again.", Secondary **Try again** | `credits_error_title`, `credits_error_offline`, `credits_retry` |
| Server error, no saved copy | Same block, body "Something went wrong. Try again in a moment." | `credits_error_other` |
| Empty (the live catalog has no item that needs a credit in this section) | Title "No credits needed yet", body "Everything here is free to use without a credit." | `credits_empty_title`, `credits_empty_body` |
| Search, no match | "No credits match" with the query and a Secondary **Clear search** | `credits_search_none`, `credits_clear_search` |
| Fonts, software | Always available offline; no loading or error | none |
| License text page | Text; scrolls; never loading (bundled) | none |
| A row with no source link | No Source button; the credit line stands alone | none |
| Long content (long titles, 5 languages, 200%) | Titles and credit lines wrap; Source drops under the line; the index rows grow | none |
| First run | Nothing special | none |

**Stale copy:** the saved list carries the time it was fetched. The screen refreshes it each time it opens when online (the old rows show at once, the new ones replace them with a 120 ms fade; nothing jumps under the finger because rows are keyed by id and the scroll holds). Offline shows the saved copy with the strip; the strip has no clock because the exact time doesn't help the reader.

## Interactions
- **Rows:** tap opens. **Source:** opens the browser; no confirmation. **Search:** as a Sounds-library field: the keyboard opens on tap; the clear button resets; back clears first, then leaves (P3-02's rule).
- **Copy:** the text in the license page is selectable (long-press, system); the credit lines aren't (the Source link and the catalog row are enough).
- **No haptics.** Selection is white and primary is blue: nothing here is selected.

## Motion
| What | Motion | Reduce motion |
| --- | --- | --- |
| Screen push and pop | 320 ms (`duration-screen`) | 120 ms fade |
| List refresh after load | 120 ms cross-fade of changed rows | same |
| Search filter | immediate | same |
Nothing loops: the "Loading credits…" placeholder is static (MOTION 2).

## Copy
English source; id, es, pt and hi are machine drafts until P5-06. **Budget** = the longest in any language, in characters. Licensed text (credit lines, license texts, library and font names) is not translated.

| Key | English | Budget | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- | --- |
| `credits_title` | Credits and licenses | 28 | Kredit dan lisensi | Créditos y licencias | Créditos e licenças | क्रेडिट और लाइसेंस |
| `credits_intro` | Memix uses sounds, templates, fonts and software that other people made and shared. Thank you. | 110 | Memix memakai suara, templat, font, dan perangkat lunak buatan orang lain yang dibagikan secara terbuka. Terima kasih. | Memix usa sonidos, plantillas, fuentes y software que otras personas crearon y compartieron. Gracias. | O Memix usa sons, modelos, fontes e software que outras pessoas criaram e compartilharam. Obrigado. | Memix में वे साउंड, टेम्पलेट, फ़ॉन्ट और सॉफ़्टवेयर इस्तेमाल हुए हैं जिन्हें दूसरों ने बनाया और साझा किया। धन्यवाद। |
| `credits_sounds` | Meme sounds | 24 | Suara meme | Sonidos meme | Sons de meme | मीम साउंड |
| `credits_sounds_body` | Who made the sounds in the library | 46 | Pembuat suara di pustaka | Quién creó los sonidos de la biblioteca | Quem criou os sons da biblioteca | लाइब्रेरी के साउंड किसने बनाए |
| `credits_templates` | Templates | 20 | Templat | Plantillas | Modelos | टेम्पलेट |
| `credits_templates_body` | Who made the templates | 46 | Pembuat templat | Quién creó las plantillas | Quem criou os modelos | टेम्पलेट किसने बनाए |
| `credits_stickers` | Sticker packs | 24 | Paket stiker | Paquetes de stickers | Pacotes de figurinhas | स्टिकर पैक |
| `credits_stickers_body` | Who made the sticker packs | 46 | Pembuat paket stiker | Quién creó los paquetes de stickers | Quem criou os pacotes de figurinhas | स्टिकर पैक किसने बनाए |
| `credits_fonts` | Fonts | 16 | Font | Fuentes | Fontes | फ़ॉन्ट |
| `credits_fonts_body` | Typefaces used in Memix and in captions | 46 | Jenis huruf di Memix dan teks meme | Fuentes de Memix y de los textos | Fontes do Memix e das legendas | Memix और कैप्शन के फ़ॉन्ट |
| `credits_software` | Open-source software | 32 (P5-06a: full-width row, wraps at 200%) | Perangkat lunak sumber terbuka | Software de código abierto | Software de código aberto | ओपन-सोर्स सॉफ़्टवेयर |
| `credits_software_body` | Libraries Memix is built with | 46 | Pustaka yang dipakai Memix | Bibliotecas con las que se creó Memix | Bibliotecas usadas no Memix | Memix में इस्तेमाल लाइब्रेरी |
| `credits_note` | Only items that ask for a credit are listed. Free-to-use items and Memix's own need none. | 100 | Hanya item yang meminta kredit yang tercantum. Item bebas pakai dan milik Memix tidak perlu. | Solo se listan los elementos que piden crédito. Los de uso libre y los propios de Memix no lo necesitan. | Só aparecem os itens que pedem crédito. Os de uso livre e os do próprio Memix não precisam. | सिर्फ़ वही आइटम दिखते हैं जिनमें क्रेडिट देना ज़रूरी है। मुफ़्त उपयोग वाले और Memix के अपने आइटम को इसकी ज़रूरत नहीं। |
| `credits_search_hint` | Find a credit | 24 | Cari kredit | Buscar un crédito | Buscar um crédito | क्रेडिट खोजें |
| `credits_search_hint_software` | Find a library | 24 | Cari pustaka | Buscar una biblioteca | Buscar uma biblioteca | लाइब्रेरी खोजें |
| `credits_loading` | Loading credits… | 24 | Memuat kredit… | Cargando créditos… | Carregando créditos… | क्रेडिट लोड हो रहे हैं… |
| `credits_loading_more` | Loading more credits… | 28 | Memuat kredit lainnya… | Cargando más créditos… | Carregando mais créditos… | और क्रेडिट लोड हो रहे हैं… |
| `credits_search_partial` | Searching what's loaded so far. | 40 | Mencari di yang sudah dimuat. | Buscando en lo cargado hasta ahora. | Buscando no que já foi carregado. | अब तक लोड हुए आइटम में खोज रहे हैं। |
| `credits_page_failed` | Couldn't load the rest of the list. | 44 | Sisa daftar tidak bisa dimuat. | No se pudo cargar el resto de la lista. | Não foi possível carregar o resto da lista. | बाकी सूची लोड नहीं हो सकी। |
| `credits_offline_stale` | You're offline. Showing the list saved on this phone. | 70 | Kamu sedang offline. Menampilkan daftar yang tersimpan di ponsel ini. | Estás sin conexión. Se muestra la lista guardada en este teléfono. | Você está offline. Mostrando a lista salva neste celular. | आप ऑफ़लाइन हैं। इस फ़ोन में सेव सूची दिख रही है। |
| `credits_error_title` | Can't load credits | 28 | Kredit tidak bisa dimuat | No se pueden cargar los créditos | Não foi possível carregar os créditos | क्रेडिट लोड नहीं हो सके |
| `credits_error_offline` | Connect to the internet, then try again. | 56 | Sambungkan ke internet, lalu coba lagi. | Conéctate a internet e inténtalo de nuevo. | Conecte-se à internet e tente de novo. | इंटरनेट से जुड़ें, फिर कोशिश करें। |
| `credits_error_other` | Something went wrong. Try again in a moment. | 56 | Terjadi masalah. Coba lagi sebentar lagi. | Algo salió mal. Inténtalo de nuevo en un momento. | Algo deu errado. Tente de novo em instantes. | कुछ गड़बड़ हुई। थोड़ी देर में फिर कोशिश करें। |
| `credits_retry` | Try again | 18 | Coba lagi | Reintentar | Tentar de novo | फिर कोशिश करें |
| `credits_empty_title` | No credits needed yet | 28 | Belum ada kredit | Aún no hay créditos | Ainda não há créditos | अभी कोई क्रेडिट नहीं |
| `credits_empty_body` | Everything here is free to use without a credit. | 60 | Semua di sini bebas dipakai tanpa kredit. | Todo lo de aquí es de uso libre sin crédito. | Tudo aqui é de uso livre, sem crédito. | यहाँ सब कुछ बिना क्रेडिट के मुफ़्त उपयोग के लिए है। |
| `credits_search_none` | No credits match | 28 | Tidak ada kredit yang cocok | Ningún crédito coincide | Nenhum crédito corresponde | कोई क्रेडिट मेल नहीं खाता |
| `credits_clear_search` | Clear search | 20 | Hapus pencarian | Borrar búsqueda | Limpar busca | खोज साफ़ करें |
| `credits_source` | Source | 14 | Sumber | Fuente | Fonte | स्रोत |
| `credits_source_a11y` | Source: %1$s | 60 | Sumber: %1$s | Fuente: %1$s | Fonte: %1$s | स्रोत: %1$s |
| `credits_license_name` | %1$s · %2$s | 24 | (same) | | | |

`credits_license_name` is "Apache-2.0 · 1.9.0": license short name and version; not translated.

Translator notes: use the words the app already uses for "sounds", "templates" and "sticker packs" (`nav_templates`, the Sounds tabs, the Stickers sheet): the section names must match what the user sees elsewhere. "Credit" is the attribution a creator is owed, not money. Hindi: "क्रेडिट" is the word creators use for attribution. The credit lines, license texts and library names are never translated.

## Accessibility
- **Index:** the title is a heading; each row reads "Meme sounds, Who made the sounds in the library, button". Back arrow named "Back" (the existing string).
- **List rows:** one merged node per row: "Boom. Boom by user, Freesound, CC BY 4.0, edited." with the Source button a separate node named `credits_source_a11y` ("Source: Boom"; it begins with the visible "Source", SC 2.5.3). Search field named by its hint. **Long list:** TalkBack reads what is on screen and scrolls with the system's two-finger scroll or the list's scroll action; the list exposes its item count (`collectionInfo`) so "list, 412 items" is spoken. Search is the shortcut for a screen-reader user.
- **Status changes** ("Loading credits…", the offline strip, errors, "Searching what's loaded") are polite live regions.
- **License text page:** the title is a heading; the text is one scrollable node (long texts: swipe-friendly, selectable; TalkBack reads it in chunks).
- **Touch targets:** rows and buttons 48 dp or more; the Source link is its own 48 dp target.
- **Contrast:** title `text` on `canvas` 16.9:1 or more; credit line `text-secondary` on `canvas` 5.7:1 or more; Source and Try again `primary` on `canvas` 7.9:1; strip and rows `text` on `surface-raised` 12.4:1; `hairline` dividers are decoration.
- **200% font:** nothing is cut: titles and credit lines wrap, Source drops under the line, the index rows grow, the placeholder rows stay six. The license page text wraps and scrolls.
- **Reduce motion:** see Motion.

## Analytics
None. The PRD lists no event for this screen, and counting who reads legal text adds nothing.

## QA compares
Screenshots at 360 dp in `docs/ux/reviews/P5-07/`:
1. **Index**, English; and Hindi at 200% (rows grown, intro wrapped).
2. **Meme sounds list**, loaded: title, credit line and Source; the note and the search field above.
3. **Loading** (throttled network, after 300 ms): the placeholder rows and the status line; **more pages loading** footer.
4. **Offline with a saved copy** (the strip), **offline with none** (the error block), and **empty** (a test catalog with no credit-required item).
5. **Search:** a match, and "No credits match".
6. **Fonts**, **software** and a **license text page** (Apache-2.0 and OFL).
7. **Completeness check (the Done when):** the number of active catalog rows with a non-empty credit in Supabase equals the number of rows in the three lists (owner or QA compares by SQL count; the three counts go in the review). A newly added CC-BY test sound appears after a refresh without an app update.
8. **Build check:** the open-source list contains no GPL or LGPL entry; MediaPipe's Apache notice is present; the five font files each have an entry.
By note: a long list scrolls at 60 fps on the owner's phone (400 rows); TalkBack through one row and the Source link.

## Where the list comes from: the UX needs, the choice is the engineer's
The user-visible requirements, whichever way the data arrives:
1. **Complete:** the live catalog, not what happens to be cached. A new CC-BY item shows up without an app update.
2. **Fast first paint:** something readable within about 1 s on a normal connection, a saved copy at once when there is one.
3. **Works offline from the last copy;** says so (the strip); never an empty screen when a copy exists.
4. **A long list stays smooth** (lazy list, rows keyed by id).
5. **Static things stay static:** fonts and software never wait for the network.

Two shapes meet these:
- **A. A dedicated catalog read** (recommended by UX because it is always current): active rows with a non-empty credit from the sounds, templates and sticker-pack tables, only `id, title, credit, source_url, license_type`, ordered by title, fetched in pages of about 200 and kept in a small local table with a "fetched at"; the screen shows the saved copy and replaces it when the fetch ends. A page failure uses the footer states above; with one request, there is no footer.
- **B. A generated file** written by the content intake script into the media storage (the same place as the catalog media, behind `media_base_url`), refreshed whenever a row is added, taken down or changed, fetched as one file and cached. One request, no paging, and the same cache and offline states. **This is the cheapest if the script already runs at every catalog change; an app build can never be the generator for catalog content (it would go stale the day it ships).**
- **Open-source software and fonts:** a **build-time generator** (Gradle task) that writes the library list and license texts into the app from the dependency graph, and fails the build on a GPL or LGPL license; fonts come from the same list as the design system's font table. Never a hand-kept file.

## Build amendments (design review, 14 Dec 2026)
Decided after seeing the build; see `docs/ux/reviews/P5-07/REVIEW.md`.
- **License-type label (added):** every catalog row ends with a third line in `label` `text-muted`, the stored `license_type` in words: `credits_license_cc0` "CC0, public domain", `credits_license_cc_by` "CC BY, credit required", `credits_license_royalty_free` "Royalty-free", `credits_license_own` "Made by Memix", `credits_license_licensed` "Licensed to Memix" (translations in `strings.xml`, budget 40). A code the app doesn't know is shown as stored. It is chrome, so it is translated; the credit line above it never is.
- **Note scrolls, search stays pinned:** the note scrolls away with the list; the search field is a sticky header under the top bar. At 200% a pinned note would take about a quarter of the screen.
- **Retry restarts from page 1** (rows keyed by id, so nothing jumps).
- **Stale copy:** the offline strip shows only when the rows on screen are the saved copy. A server error while a saved copy shows gets a second strip, `credits_stale_other` "Couldn't refresh the list. Showing the one saved on this phone." (budget 70).
- **Loading:** note, status line `credits_loading` right under it, then six bars; no search field until rows exist.
- **Fonts rows** show the name and "SIL Open Font License 1.1"; the copyright line is on the license page, which opens with it (shown once).
- **Google SDK and ML Kit entries** have a one-sentence license text plus the terms address (their terms are proprietary and ask for no redistributed text).

## Questions for the owner
Each is decided in the spec as recommended.
1. **Which catalog items are listed?** *Problem:* the ticket says every CC-BY credit; the catalog also holds CC0 and Memix's own items that need none, and "royalty-free" or "licensed" rows may carry a credit by contract. *Considerations:* listing everything makes a very long list and implies a credit is owed where it isn't; listing only credit-required items is what the licenses ask and keeps the list short enough to scan; a row with a non-empty credit is the simple test, because the intake script refuses CC-BY rows without one.
   - **A. Recommended: list every active item with a non-empty credit (CC-BY, and any other license that asked for one), with the note.**
   - B. List only `license_type = CC-BY`.
   - C. List every item, with the license name on each row (longest list, no judgment needed).
2. **Is the split into an index and list screens right, or one long screen?** *Problem:* 400+ rows in one scroll are hard to navigate, and fonts and software would wait for the network. *Considerations:* the split costs one extra tap and a few more strings; one screen is the least to build but mixes offline and online content and has no search for libraries.
   - **A. Recommended: index plus a screen per section (built as above).**
   - B. One long screen with sticky section headers and one search.
3. **Settled in the spec, not asked:** no analytics event; the credit lines are never translated; the screen is reached only from About; the data source (query or generated file) is the engineer's choice under the five requirements above, with a recommendation of A only because it is current by design. If the engineer picks B, tell the designer and the paging footer states are removed.

## Requests to the principal mobile engineer
1. **Screens:** the index, a shared list screen (catalog or static; the search field, the strips and the states above), a license text page. Tokens only: `nav-row-height`, `touch-target`, `surface`, `surface-raised`, `hairline`, `text-*`, `primary`, `space-*`, `radius-md`. No new token, no new icon.
2. **Data:** one of A or B above, behind a use case; the repository stays in `:core:data`; `:feature:*` calls the use case only (architecture rule 2).
3. **Generator:** the Gradle task for software and fonts (an Apache-2.0 or MIT plugin or a small script; never a GPL tool), writing a resource the screen reads; the build fails on GPL, LGPL or an unknown license. Include MediaPipe, the bundled model's notice and the OFL texts from `core/designsystem/licenses/`.
4. **Strings** in the five files; the legal texts stay in their language of origin.
5. **List performance:** lazy list with stable keys and `collectionInfo`; search filters in memory off the main thread for lists over a few hundred rows.

## Evidence
| Claim | Strength | Source |
| --- | --- | --- |
| CC-BY requires attribution (credit, link, license, mention of changes) wherever the work is used | Guidance | [Creative Commons: best practices for attribution](https://wiki.creativecommons.org/wiki/Best_practices_for_attribution) |
| Apache-2.0 requires giving recipients a copy of the license and keeping notices; SIL OFL requires its notice with the font | Guidance | [Apache-2.0 §4](https://www.apache.org/licenses/LICENSE-2.0), [SIL OFL FAQ](https://openfontlicense.org/ofl-faq/) |
| The PRD requires an in-app credit for every CC-BY sound and a credits screen with open-source licenses, fonts and sound credits | Evidence (PRD) | `docs/PRD.md` → Content and licensing policy; Legal |
| A split into an index and short lists beats one 400-row scroll for finding one name | Assumption (checked by the first test: find the credit of one sound in under 20 s) | none |
| Screen readers expose list size through collection information | Guidance | [Android: accessibility, lists](https://developer.android.com/guide/topics/ui/accessibility/principles) |
