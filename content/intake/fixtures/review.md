# Review table: fixtures

5 items pass, 0 refused. FIXTURES: original test art, never uploaded to the live bucket.
Accepted licenses: CC0, CC-BY with a credit, own (owner rule, 11 Nov 2026). Open each source and proof, look at the poster, preview and stickers, then approve with `python3 scripts/media/intake_catalog.py approve content/intake/fixtures --all` (or `--ids`, `--reject`).

| # | Type | id | Title (en) | source_url | license_type | license_proof | credit | Files | Status |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | sticker_pack | a092ef72 | Fixture motion | own:memix/fixtures/fixture-motion | own | content/intake/fixtures/proofs/original-work.md | Memix | 7 files, 44.1 KB | approved |
| 2 | sticker_pack | a79309f3 | Fixture reactions | own:memix/fixtures/fixture-reactions | own | content/intake/fixtures/proofs/original-work.md | Memix | 9 files, 7.7 KB | approved |
| 3 | video_overlay | 39f96520 | Fixture: green screen frame | own:memix/fixtures/green-screen | own | content/intake/fixtures/proofs/original-work.md | Memix | 3 files, 8.9 KB | approved |
| 4 | photo_format | 547b2af7 | Fixture: a poster with two captions | own:memix/fixtures/photo-poster | own | content/intake/fixtures/proofs/original-work.md | Memix | 2 files, 4.8 KB | approved |
| 5 | video_preset | 80803187 | Fixture: two clips and a caption | own:memix/fixtures/two-clips | own | content/intake/fixtures/proofs/original-work.md | Memix | 2 files, 5.1 KB | approved |

## Content rule checklist (owner, by eye)

Sexual content, slurs and strong profanity are refused; mild crude humor is OK. The script scanned the text only. Look at the poster, preview and every sticker, then approve with `--content-ok`.

- [x] a092ef72 Fixture motion: no sexual content, slurs or strong profanity in the poster, preview or stickers; mild crude humor is OK
- [x] a79309f3 Fixture reactions: no sexual content, slurs or strong profanity in the poster, preview or stickers; mild crude humor is OK
- [x] 39f96520 Fixture: green screen frame: no sexual content, slurs or strong profanity in the poster, preview or stickers; mild crude humor is OK
- [x] 547b2af7 Fixture: a poster with two captions: no sexual content, slurs or strong profanity in the poster, preview or stickers; mild crude humor is OK
- [x] 80803187 Fixture: two clips and a caption: no sexual content, slurs or strong profanity in the poster, preview or stickers; mild crude humor is OK
