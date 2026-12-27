# Runbook: move media from Supabase Storage to Cloudflare R2 (P6-07b)

Owner steps. The scripts are built and checked in P6-07a. Nothing here needs an app update: the app reads `media_base_url` from Remote Config and builds every file address as `media_base_url + "/" + file_path`, and the files keep their keys.

Before you start: Python 3.9 or newer on your Mac, `.env` with `SUPABASE_URL` and `SUPABASE_SECRET_KEY` (see `docs/CREDENTIALS.md`), decision 1 (the domain) made, and every file in `supabase/migrations/` applied (the scripts read `sounds.picture_path`, added on 26 Dec 2026). Never paste a key into chat, a commit or a pull request.

## 1. Create the bucket
Cloudflare dashboard, R2 Object Storage, Create bucket. Name it for example `memix-media`, location automatic (or the hint nearest your listeners), storage class Standard. Put the name in `.env` as `R2_BUCKET`, and your account id (R2 overview page, 32 characters) as `R2_ACCOUNT_ID`.

## 2. Connect the custom domain
Bucket, Settings, Custom Domains, Connect domain: `media.<domain>`. The domain's DNS must be on Cloudflare (the zone is added to your account first); the dashboard creates the DNS record and the certificate. **This depends on owner decision 1 (which domain).** Until it is decided, the bucket's `r2.dev` address works for the copy and a check, but Cloudflare rate-limits it and says it is for testing: do not point the app at it. Leave the `r2.dev` address disabled afterwards. Note the address in `.env` as `R2_PUBLIC_BASE_URL=https://media.<domain>` (a reminder only; no script reads it).

Cache: the files carry `Cache-Control: public, max-age=31536000, immutable` themselves. Cloudflare's edge cache honours it for the custom domain; no Cache Rule is needed. (Cloudflare caching behaviour is from memory and not re-fetched here: step 6 checks it with a header, so you see the real answer.)

## 3. CORS
Not needed. The app is native (Ktor, Coil, Media3 download over HTTPS with no browser origin), and CORS only affects browsers. Skip it unless the website (P6-04) ever loads these files from a page, then allow GET and HEAD from that site's origin only.

## 4. Create a scoped API token
R2, Manage API tokens, Create API token, permission Object Read & Write, **only this bucket**, no TTL or a long one. Copy the Access Key ID and Secret Access Key into `.env` as `R2_ACCESS_KEY_ID` and `R2_SECRET_ACCESS_KEY`. They are shown once. Never use the Cloudflare account API key.

## 5. Dry run, copy, verify
From the repo root:

1. `python3 scripts/media/migrate_to_r2.py --save-listing listing.json` reads the Storage bucket and every catalog row (secret key; read-only, writes only the file).
2. `python3 scripts/media/migrate_to_r2.py --dry-run --listing listing.json` makes no network call. Check the counts: every catalog key should be "to copy", **missing must be 0** (a missing key is a row pointing at a file that is not in the bucket; fix or deactivate the row first), orphans are bucket files no row uses (left alone unless you add `--include-orphans`).
3. `python3 scripts/media/migrate_to_r2.py` does the copy: same keys, same Content-Type, `Cache-Control: public, max-age=31536000, immutable`, each file checked by size, MD5 (ETag) and a HEAD afterwards. A key already in R2 is checked by size only; a file with the same size and other content is only caught by `--deep` (next step). It is safe to stop and run again: keys already in R2 are skipped, and a key present with different content is reported and never overwritten. The report is `r2-migration-report.json` (gitignored). Exit 0 means no missing, mismatch or failure.
4. `python3 scripts/media/migrate_to_r2.py --deep` re-downloads both sides (R2 and Supabase Storage) for every key and compares SHA-256; stored metadata is ignored. Add `--fix-headers` to a run if the report lists header drift: it rewrites those keys only when the bytes match. Run it once at the end.
5. `python3 scripts/media/verify_media_base.py https://media.<domain> --listing listing.json --all` fetches the public address (HEAD) for every catalog key and checks status 200, Content-Type, `max-age=31536000` plus `immutable`, Content-Length, range support and that a made-up key answers 404. It must say "All checks pass." before step 6.

If new content is loaded while you work, make a new listing and run step 3 again.

## 6. Switch Remote Config
Firebase console, Remote Config, `media_base_url` = `https://media.<domain>` (no trailing slash needed; the app trims one), Publish. Installed builds pick the value up the next time they fetch and activate Remote Config (Firebase's default minimum fetch interval is 12 hours; the code in `PlatformServices.android.kt` sets no shorter one), so expect most active users within a day or two, and users who open the app rarely later. A build with an empty Remote Config value falls back to `memix.media.baseUrl` from `local.properties` baked into the build: **that is the Supabase address in every build made so far, so keep Supabase Storage until those builds have faded** (step 8). New release builds should be made with `memix.media.baseUrl` set to the R2 address.

Check on a phone: open the app with a network, load a sound, a template and a sticker pack not yet on the phone, and watch that they load (Cloudflare dashboard, R2 bucket metrics, or the custom-domain analytics, show the requests).

## 7. Watch, and roll back
For the first days watch: Cloudflare R2 metrics (requests, 4xx) and the domain's traffic; Crashlytics non-fatals for download failures; the Supabase Storage egress graph, which should fall towards zero. **Roll back** by setting `media_base_url` back to `https://<project-ref>.supabase.co/storage/v1/object/public/media` and publishing: no app change, no data change. The files in Supabase Storage are untouched by the copy.

New catalog content after the switch goes to R2: `python3 scripts/media/intake_sounds.py load <batch> --target r2` and `intake_catalog.py load <dir> --target r2`, or `upload_media.py --target r2 <file> <key>`. During the overlap, upload to both targets, or the rollback address will lack the new files.

## 8. Keep Supabase Storage for N days
Suggested N = 60 days after the switch (delegated, owner may change), and not before staged rollout reaches 100% plus one more app release cycle, so builds with the old fallback address have faded. Then: check the Supabase Storage egress is near zero for a week, empty the `media` bucket (the dashboard, or leave the files; the 1 GB Free storage is not a cost) and record the date in `docs/pm/STATUS.md`. Also remove `memix.media.baseUrl` from the CI and release notes if it still names Supabase.

## What happens in the app when the base changes (read from the code, 15 Dec 2026)
The address is never stored in the database or in a file name; every download builds it from the current `media_base_url`.

| Cache | Key | Effect of a new base address |
| --- | --- | --- |
| Downloaded sounds (`FileSoundDownloads`, 500 MB LRU, `SoundPaths.fileOf(id, filePath)`) | sound id plus file extension | **Kept.** No re-download. |
| Sound pictures (Coil disk cache, L-12) | the full address | Loaded again, a few KB each. |
| Waveforms (SQLDelight `selectWaveform`, compared by `waveform_path`) | the catalog path | **Kept.** |
| Template files (`FileTemplateAssets`, `TemplateAssetPaths.fileOf(template.id, assetPath)`) | template id plus path | **Kept.** |
| Catalog rows (SQLDelight) | ids and paths only | **Kept.** Templates' `posterUrl` and `previewUrl` are rebuilt from the current base each time a row is read (`withMediaUrls`). |
| Posters (Coil 3 disk cache `template-posters`, 64 MB, in the temp folder) | Coil's default key, **the full URL** | **Posters seen before are fetched once more** from the new address (about 60 KB each, at most 64 MB in total). The old entries age out of the LRU. Offline, a poster seen only under the old address shows its placeholder until it is online once. |
| Template previews (Media3 `SimpleCache` `template-previews`, 100 MB) | ExoPlayer's default key, **the full URL** (no custom cache key is set) | **Previews played before are downloaded again** (up to 2 MB each, at most 100 MB) from the new address, and the old entries are evicted by LRU. |

User impact: no loss of anything saved (drafts and exported videos never depend on a catalog URL); sound and template downloads are not repeated; the one-time re-download is at most about 164 MB in the worst case (full poster and preview caches), normally a few MB because only items the user actually looked at are in those caches. If you want to avoid even that, a later app change could set a path-only key in Coil (`memoryCacheKey`/`diskCacheKey`) and Media3 (`setCustomCacheKey`); it is not needed for this move and would not help the first switch anyway, because installed builds already use the URL keys.

## Cost notes (unverified: Cloudflare's pricing page could not be fetched from the build session)
From memory, to confirm on the Cloudflare pricing page before you rely on it: R2 charges no egress fee; Standard storage is billed per GB-month after a monthly free allowance (about 10 GB), Class A operations (writes, list) and Class B operations (reads, HEAD) are billed per million after free allowances (about 1 and 10 million a month). The catalog is a few hundred MB, so the copy (one write and a few reads per file) and normal traffic should sit inside the free allowances. Re-check after the first month in the usage note in `docs/pm/`. Custom domains on a Cloudflare zone cost nothing extra on the Free plan. The one real cost is the domain name itself.
