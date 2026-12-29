# Moving stickers (L-29)

The 77 stickers that ship inside the app and work without internet, in six tabs: Characters, Faces, Mouths, Confused, Hands, Marks. A mouth (L-38) has 8 pictures; 0 to 4 go from shut to wide open, which is how it follows a sound, and 5 to 7 only close it again when it plays by itself.

| File | What |
| --- | --- |
| `stickers.mjs` | Our own stickers: the cast of `content/ready-templates/art.mjs` crying, laughing, waving; hands; marks; things that go on a face or above a head. `draw(t)` gives the picture at `t`, 0 to 1 through the loop |
| `packs.mjs` | The tabs, their names in en, id, es, pt and hi, and the list of Google's animated emoji |
| `encode.py` | Turns the drawn frames and the emoji into small animated WebP files |
| `build.mjs` | Runs it all and writes the files with `manifest.json` to `platform/services/src/commonMain/composeResources/files/moving-stickers/` |

**Build:** `NODE_PATH=$(npm root -g) node content/moving-stickers/build.mjs` (about 25 seconds; needs Playwright with Chromium, python3 with Pillow, and internet for the emoji). Commit the output with the source.

## License

- **Our own (39 files):** original drawings made for Memix on 27 and 28 Dec 2026: `license_type` own, no outside source.
- **Emoji (38 files, the `emoji` list in `packs.mjs`):** Google's animated Noto emoji, `license_type` CC-BY, `credit` "Google (Noto Emoji), CC BY 4.0".
  - `source_url`: `https://fonts.gstatic.com/s/e/notoemoji/latest/<code>/512.webp`, shown on <https://googlefonts.github.io/noto-emoji-files/>
  - `license_proof`: `content/licenses/noto-animated-emoji.pdf`, that page printed on 27 Dec 2026 (its part "Documentation", which the site folds away), under "Can I use these animated assets commercially: for a video, for broadcast, apps, etc.?": "Animated Noto Emoji is licensed under CC BY 4.0. See the full license for all details."
  - Changed by us: scaled to 256 px, fewer frames, saved again (the license asks to say so).
  - Where the credit shows: under the tabs in the Stickers sheet, and in Settings → Credits → Open-source software with the full license.

## Rules

- A sticker's name is permanent: drafts and the usage numbers use it.
- No famous character, and no real person.
- Calm enough for WCAG 2.3.1: nothing flashes more than three times a second over a large area. `speed-lines` changes three times a second for that reason.
- A loop never starts from an empty picture: its first picture is what a still place shows (`encode.py` turns such a loop round).
- Keep a file under about 250 KB: the sheet moves up to 15 of them at once.
