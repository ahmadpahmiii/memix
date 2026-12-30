---
name: content-intake
description: Add meme sounds, templates or sticker packs to the Memix catalog with complete licensing — find, verify license, normalize audio (−16 LUFS, AAC 128 kbps), waveform, upload to R2, insert the Supabase row, monthly trending, takedowns. Use when the user wants to add catalog content or build/run the intake script (P3-12).
---

# Content intake

Only content with a recorded license **and a recorded approval** enters the catalog; the database refuses to switch anything else on (what each item needs: `docs/content/publishing.md`). **Sound intake accepts three sources only** (owner, 11 Nov 2026; PRD → Content and licensing policy): CC0 or public domain, CC-BY with an in-app credit, and our own or recreated sounds. A license that bars standalone redistribution (Pixabay's content license, "free to use in videos", NC, SA, ND) does not qualify, because the app redistributes each sound as a file. The fourth kind is a **community sound** (owner, 27 Dec 2026, L-22), see below. Royalty-free-for-apps licenses and packs licensed in writing need the owner's separate approval before a sound of that kind is loaded; the script refuses them. Rejected: clips ripped from songs, films, TV, games; YouTube downloads; unknown licenses. When unsure, reject and say why. (Not legal advice; the PRD recommends an IP-lawyer review before launch.)

## Per batch of about 50 sounds (`scripts/media/intake_sounds.py`, P3-12a; the owner runs the live steps, P3-12b)

Run `python3 scripts/media/intake_sounds.py <command> content/intake/<batch>`. The commands, rules and file formats are in the script's docstring and `docs/TECHNICAL_DESIGN.md` → CMS workflow. Cloud sessions build, dry-run and fix; **only the owner's Mac holds `FREESOUND_API_KEY` and `SUPABASE_SECRET_KEY`**.

1. `init <batch>`: creates `batch.json`, `source/`, `proofs/`.
2. Source: `fetch <batch> <freesound urls or ids> --category sound_<x>` (Freesound API; refuses anything not CC0 or CC-BY; saves the HQ preview and a text license snapshot as `license_proof`), or add rows by hand for own recordings and recreations (`license_type: own`, `source_url: own:<where>`). Fill the translated titles (machine drafts are fine until P5-06; Devanagari titles are NFC-normalized by the script) and check category, regions and tags.
3. `prepare <batch> --dry-run`, then `prepare <batch>`: the license gate (refuses a missing `source_url`, `license_type`, `license_proof`, `title.en`, `credit` for CC-BY, an unknown category or a license outside CC0, CC-BY, own), trim silence → **−16 LUFS** with true peak **−1 dBTP** → **AAC 128 kbps `.m4a`** (via `scripts/audio/normalize.sh`) → 64-value waveform JSON → `duration_ms` → `review.md`, the table for the owner (title, source URL, license, proof, credit, length, loudness).
4. The owner opens each source and proof, listens to `out/`, then `approve <batch> --all` (or `--ids`, `--reject`). Editing a row afterwards voids its approval.
5. `load <batch> --dry-run`, then `load <batch>`: uploads the `.m4a` then the waveform with `upload_media.py` (`sounds/<yyyy>/<mm>/<id>.m4a`, `waveforms/<yyyy>/<mm>/<id>.json`; public Supabase Storage bucket `media` until P6-07 moves it to R2 under the same keys; keys are immutable; `Cache-Control: public, max-age=31536000`) and writes `load.sql`. Apply it in the SQL editor of project `drnhpnixnewqjfmrchrr` (or copy it to a migration). It inserts the `sounds` rows (`on conflict do nothing`).
6. Listen to the batch in the app after the next catalog refresh. Commit `batch.json`, `proofs/`, `review.md` and `load.sql` (audio in `source/` and `out/` is gitignored).

**Picture (optional, L-12):** give a row `"picture": {"text": "BRUH"}` (the script draws the word) or `{"file": "source/x.png", "license_type": "own", "source_url": "own:drawn for Memix", "license_proof": "content/intake/<batch>/proofs/x.md"}` (`own` or `CC0` only) before `prepare`. The app shows it on the sound's play button; its badge covers the bottom right corner. Never a character, film still, celebrity or existing meme image. Without a picture the app shows the plain play button. `load.sql` needs migration `20261226100000_sounds_picture.sql`.

A changed file for a loaded sound gets `"revision": 1` on its row (new id, new key). The 10 starter sounds are already live; `intake_sounds.py starters <dir>` makes a waveform-only batch for them (waveform files plus `update … set waveform_path` SQL), so no row keeps a null waveform. Batches must live inside the repo (`content/intake/<name>`); `license_proof` is an https URL or a file under `content/`.

## Community sounds (L-22; owner's Mac, about once a week while Community is on)

1. `python3 scripts/media/community_sounds.py pull content/intake/community-<yyyy-mm-dd>`: downloads the waiting sounds (at most 50) into a new batch, with a proof file each (the sharing statement its sender agreed to).
2. `intake_sounds.py prepare <batch>`, then **listen to every sound and look at every picture**. Refuse with `approve <batch> --reject <id>,<id>` (the first 8 letters are enough) anything that is or contains a song, a film, show, game or cartoon clip or character, a private person's or a child's voice, sexual content or slurs (strong swearing too: owner, 30 Dec). When in doubt, refuse. Approve the rest (`--content-ok` says you listened), `load`, run `load.sql`.
3. `community_sounds.py finish <batch>`: marks them, deletes the files from the inbox and removes refused rows from the batch. Then commit the batch, never before: until then it holds the names people sent, and the repo is public.

These rows are the only ones that may be `license_type: licensed`; the script checks that. The whole feature is behind the flag `community_sharing`, off in the first release (`docs/runbooks/community-flags.md`); with it on, one category goes off with `update public.categories set is_active = false where id = 'sound_community'`.

## Community templates (L-27; owner's Mac, about once a week while they are on)

1. `python3 scripts/media/community_templates.py pull content/intake/community-templates-<yyyy-mm-dd>`: downloads the waiting templates (at most 50) into a new batch, with a proof file each. Needs ffmpeg.
2. `intake_catalog.py check <batch>`, then **open every picture and read every word it lists**: the sender made the card, so it can hide what the template brings (a photo template has two pictures, and they must show the same meme). Refuse a famous character, a scene from a film, show or game, a person who didn't agree or a child, sexual content, slurs, or a claim about a real person. When in doubt, refuse. `approve <batch> --ids <id>,<id>` (`--reject <id>` stays, also with `--all`), `load <batch>`, run `load.sql`.
3. `community_templates.py finish <batch> --refuse-rest`: marks them, empties the inbox and removes the refused ones from the batch. Then commit the batch, never before. The pictures (`files/community-*`) are git-ignored on purpose.

To hide them: `update public.categories set is_active = false where id in ('template_photo_community', 'template_video_community')`.

## Community stickers (L-33; owner's Mac, about once a week while they are on)

1. `python3 scripts/media/community_stickers.py pull content/intake/community-stickers-<yyyy-mm-dd>`: downloads the waiting stickers (at most 50), draws each one anew as WebP (the sender's own file is never published) with a small one for the tile, and writes a proof file each. Needs Pillow (`python3 -m pip install Pillow`).
2. `intake_catalog.py check <batch>`, then **open every sticker and watch a moving one to its end**. Refuse a famous character, a scene from a film, show or game, a person who didn't agree or a child, sexual content, slurs, fast flashing. When in doubt, refuse. `approve <batch> --ids <id>,<id>`, `load <batch>`, run `load.sql`.
3. `community_stickers.py finish <batch> --refuse-rest`: marks them, empties the inbox and removes the refused ones from the batch. Then commit the batch, never before. The pictures (`files/community-*`) are git-ignored on purpose.

To hide them: `update public.categories set is_active = false where id = 'sticker_community'`.

## Templates and sticker packs (`scripts/media/intake_catalog.py`, P4-15a; the real load is P4-15b, owner-gated)

Same license gate and hand-approval as sounds; one folder `content/intake/<name>/` with `manifest.json`, `items/*.json` (one template or pack each), `files/`, `proofs/`. The item format, limits and keys are in the script's docstring and `docs/TECHNICAL_DESIGN.md` → CMS workflow.

1. Write the item JSON and put the files in `files/` and the proof in `proofs/` (https URL or a file under `content/`). All four license fields are required, credit included ("Memix" for own work). `tags` are what people type to find it, famous joke names included (at most 10; the app never shows them). Accepted: CC0, CC-BY (credit names author and source), own. Refused: royalty-free and licensed (owner approval first), YouTube, unknown.
2. `python3 scripts/media/intake_catalog.py check content/intake/<name>`: gates the license, the preset and every file, prints and writes the table (`review.md`) with `source_url`, `license_type`, `license_proof`, `credit` of each item. `--dry-run` writes nothing. Fix and repeat until it exits 0.
3. The owner opens each source and proof, looks at poster, preview and stickers, then `approve content/intake/<name> --all` (or `--ids`, `--reject`). Editing an item or a file afterwards voids it.
4. `load content/intake/<name> --dry-run`, then `load content/intake/<name>` (owner's Mac, `.env` with `SUPABASE_URL` and `SUPABASE_SECRET_KEY`): uploads, then writes `load.sql`; apply it in the SQL editor of project `drnhpnixnewqjfmrchrr`. `sql <dir>` writes the SQL alone, with no network (for a local Postgres check). Apply `20261212100000_media_bucket_allow_gif.sql` first if a pack has GIFs, and make sure the template categories exist (the manifest's `categories` list inserts them).
5. Commit the items, proofs, `approvals.json`, `review.md` and `load.sql`. A batch's `files/` stays local (gitignored; the bucket holds them; delegated 12 Dec, owner reviews); only the fixture, broken and `_template` sets keep theirs in the repo.

**Insert-only, ids and proofs.** `load.sql` is `on conflict do nothing` and `upload_media.py` skips an existing key without comparing contents, so an edited item needs a `revision` bump (new id, new keys; the old row is set inactive by hand). Ids are always derived (a hand-set `id` is refused), `month` must be `yyyy/01..12`, every key passes `upload_media.check_key` in `check`, the approval hash covers `month` and `categories`, and fixture content in a folder that is not `"fixture": true` is refused. Start a batch from `content/intake/_template/` (every example is refused until filled in), never from the fixtures. Proofs are text snapshots (URL, license text, date, author) or cropped images with no account names, emails or tabs; no browser screenshots of logged-in pages; keep a batch's files under about 20 MB, no raw originals.

A folder with `"fixture": true` (`content/intake/fixtures/`, drawn by `scripts/media/make_fixture_art.py`) is test art: `sql` works, `load` refuses it. Run it with `--extra-list scripts/media/content_rules/test-extra.txt` so its `refused-term.json` (a test-only stand-in term) is refused too. L-05 (flash check, CC-BY credit line, Report pack) is not approved and not built; a flash check goes in `RULE_HOOKS`.

## Content rule (P6-09; Play content-rating answers, flag F5)

Refuse sexual content, slurs and strong profanity, in sounds too (owner, 30 Dec 2026, for the first release; replaces "sounds may swear" of 27 Dec); mild crude humor is fine. If swearing is allowed again later: before the first swearing sound goes live, the owner redoes the Play and Apple age-rating forms (`docs/pm/policy/play-forms.md`, F5). Both scripts scan every text field (titles in all languages, tags, category names, caption labels and samples, pack names, credit, source) against the lists in `scripts/media/content_rules/<lang>.txt` (en, id, es, pt, hi; whole word, case and accent insensitive, Devanagari as written) and refuse a hit with the masked term and the field. The script cannot judge sound or pictures, so `review.md` has a checklist line per item: the owner listens and looks, then `approve ... --content-ok` (without the flag `approve` refuses, and `load`/`sql` refuse an approval that lacks it). A false positive: `approve <dir> --allow <id8>:<key> --reason "..."` (owner only; the key `lang:masked:hash6` is printed with the refusal, and the unmasked term is also accepted; recorded with the field, and part of the approval hash, so editing an allowance voids the approval). `title.en`, labels and samples in English are scanned against all five lists. Short ambiguous words (kike, dyke, cock, coño, rape) are matched as whole words only and are `--allow` candidates for names and objects. Zero-width characters and the soft hyphen are ignored; a Devanagari term matches with or without the nukta, and the anusvara and chandrabindu spellings are listed separately. `--extra-list FILE` adds a test list; `content_rules/test-extra.txt` is for the fixtures only. The lists are a conservative hand-written starter: extend them with the owner's approval, and keep each file short (the repo is public; the lists only block content).

## Monthly trending (1st of each month)

`trending` rows per launch region and `global`: 10–20 sounds and 5–10 templates each, ranked, each with its `evidence` (links and the date you looked). Only what really is going around; fewer rows are fine, and no invented numbers. What we picked ourselves is a **collection**: a category id with `_pick_`, and that id as a tag on the items (`docs/content/publishing.md`).

## Takedowns

Report or email → set `is_active = false` → record the outcome on the `reports` row → reply within 72 h.

After the R2 move (P6-07b, `docs/runbooks/r2-move.md`) add `--target r2` to `intake_sounds.py load`, `intake_catalog.py load` and `upload_media.py` (same keys, `R2_*` in `.env`, `Cache-Control: public, max-age=31536000, immutable`); `scripts/media/migrate_to_r2.py` copies what is already in Supabase Storage and `verify_media_base.py` checks a base URL.

Never commit R2 or Supabase write keys, or the Freesound key; the scripts read them from `.env` (`SUPABASE_URL`, `SUPABASE_SECRET_KEY`, `FREESOUND_API_KEY`) and never print them. The keys are on the owner's Mac only: cloud sessions build and dry-run, the owner runs the live fetch and upload.
