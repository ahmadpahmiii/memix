# Ready templates (L-25)

The 29 photo and 8 video meme templates that ship inside the app. They work without internet and open with sample words already in place.

| File | What |
| --- | --- |
| `art.mjs` | The characters (cat, chick, frog, hen, dog, capybara, gray cat), drawn in code as vector shapes |
| `scenes.mjs` | The full pictures some templates need (two buttons, the exit, the boat…) |
| `templates.mjs` | Every template: its joke format, title, sample words in en, id, es, pt and hi, hidden search words, places for words and pictures |
| `build.mjs` | Draws the pictures and writes them with `manifest.json` to `platform/services/src/commonMain/composeResources/files/ready-templates/` |

**Build:** `NODE_PATH=$(npm root -g) node content/ready-templates/build.mjs` (needs Playwright with Chromium). Commit the output with the source.

`chat` in `scenes.mjs` is not a template: it is the backdrop of a chat story without a video (L-39), named in the manifest under `chat`.

## License

- Every picture is an original drawing made for Memix on 27 Dec 2026: `license_type` own, no outside source, no credit needed.
- A template may use the **idea** of a famous meme (two choices, someone looking back, four steps getting stranger), because an idea or a layout belongs to nobody. It never copies the famous picture, its characters or its exact words.
- `find` holds the famous names people type ("spongebob", "bob esponja", "drake"), in every app language that has its own, without accents. They are used by the search only (L-28) and are never shown. `build.mjs` adds the animal in the picture.

## Rules

- The key of a template is permanent: drafts and analytics use it.
- The sample words are first drafts by the builder. A native reader checks them with the rest of the copy (P5-06b), above all Hindi, Spanish and Portuguese.
- After a change, draw all templates in the five languages and look at them: long words, and words over a face.
