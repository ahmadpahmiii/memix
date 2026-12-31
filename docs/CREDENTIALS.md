# Credentials and local config

Every key, password, token and private config file Memix uses from P0 to the iOS launch (P7), where it lives, and how CI gets it. **None of these values are committed to git**, including the ones that are public by design (they ship inside the app). The one identifier in the repo is the Supabase project ref `drnhpnixnewqjfmrchrr` (in `.mcp.json` and this file): it names the project but grants no access without a key or a sign-in.

Guards:
- `.gitignore` covers every file below.
- `scripts/check-secrets.sh` blocks a commit that contains a key, token, private key or one of these files. It runs as the pre-commit hook (`.githooks/pre-commit`) and in CI. Turn the hook on once per clone: `git config core.hooksPath .githooks`.
- Before any pull request, `scripts/check-secrets.sh --range origin/main` also scans every commit on the branch (a key deleted in a later commit is still public), and the `security-reviewer` agent reviews the diff. `.claude/hooks/pr_security_gate.py` blocks the pull request until both pass for the pushed commit; CI repeats the history scan on every pull request.
- Never `git add -f` an ignored file. If a secret ever reaches GitHub, rotate it first, then clean history.
- Back up every **Secret** in a password manager; local files can be lost.

Columns: **Secret** = gives write or admin access, keep private. **Public** = ships inside the app or is visible anyway, kept out of git by the rule above.

## Local files (never committed)

| File | Holds | Used by |
| --- | --- | --- |
| `local.properties` | `sdk.dir`; the app config values marked `local.properties` below | Gradle on this machine |
| `.env` | Every value marked `.env` below; template in `.env.example` | Scripts, Supabase and Cloudflare tooling |
| `androidApp/google-services.json` | Firebase Android config | Gradle google-services plugin |
| `iosApp/iosApp/GoogleService-Info.plist` | Firebase iOS config (P7-08a2). Gitignored; without it the app runs with Firebase off | Xcode build (copied into the app by the target's folder) |
| `iosApp/Config.local.xcconfig` | The iOS twin of the `memix.*` values in `local.properties`: AdMob app id and the two ad unit ids, Supabase URL and publishable key, the media base URL and privacy policy URL fallbacks (P7-08a2). Gitignored; template `iosApp/Config.local.xcconfig.example`, defaults in the committed `iosApp/Config.xcconfig` | Xcode build, through Info.plist build settings |
| The upload keystore (`.jks`) and its passwords | Android upload key (P1-15); only on the owner's Mac | Manual release signing by the owner |

Keep the keystore outside the repo folder (for example `~/keys/memix-upload.jks`). The owner signs and uploads release builds by hand (owner, 21 Oct 2026), so the keystore and its passwords never go into the repo, CI or a chat.

## Inventory

| Credential | Kind | Ticket | Local | CI (GitHub Actions secret) | In the app? |
| --- | --- | --- | --- | --- | --- |
| Supabase project URL (`https://<project-ref>.supabase.co`) | Public | P0-06, P3-01 | `local.properties` → `memix.supabase.url` | `SUPABASE_URL` | Not in CI: CI builds cache-only on purpose (`-Pmemix.catalogConfig=none`) |
| Supabase publishable key (`sb_publishable_…`, formerly "anon") | Public; RLS lets it only read active rows and insert reports | P0-06, P3-01 | `local.properties` → `memix.supabase.publishableKey` | `SUPABASE_PUBLISHABLE_KEY` | Not in CI: as above. The build refuses a key that is not `sb_publishable_…` (or an anon JWT), so a secret or `service_role` key cannot be built into the app; the release variant refuses to build with the URL or key empty unless `-Pmemix.catalogConfig=none` |
| Supabase project URL, for scripts | Public | P3-13 | `.env` → `SUPABASE_URL` (same value as above) | Not in CI | n/a |
| Supabase secret key (`sb_secret_…`, formerly "service_role") | **Secret**; bypasses RLS. **Owner only:** this checkout and cloud sessions never hold it; the owner puts it in `.env` on the Mac and runs the uploads | P3-13 upload script, P3-12 intake script (`load`), L-22 `community_sounds.py`, L-73 `hub_posts.py`, L-76 `accounts.py`. The Edge Functions `submit-sound`, `submit-template`, `submit-sticker`, `hub` and `account` get their own copy from Supabase (`SUPABASE_SECRET_KEYS`, set by the platform); nothing to configure | `.env` → `SUPABASE_SECRET_KEY` | Not in CI | **Never** |
| Supabase database password | **Secret** | Migrations via CLI, if used | `.env` → `SUPABASE_DB_PASSWORD` | Not in CI | **Never** |
| Supabase personal access token | **Secret** | Supabase CLI or MCP without OAuth | `.env` → `SUPABASE_ACCESS_TOKEN` | Not in CI | **Never** |
| Cloudflare account ID | Identifier | P0-07 | `.env` → `R2_ACCOUNT_ID` | Not in CI | No |
| R2 access key ID and secret access key (S3 API token, Object Read & Write on the media bucket only) | **Secret** | P0-07, P3-12, P6-07 | `.env` → `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_BUCKET` (the bucket name is not secret). Used by `scripts/media/migrate_to_r2.py` and `--target r2` of the upload and intake scripts; never printed. Create it only in `docs/runbooks/r2-move.md` step 4 | Not in CI | **Never**: the app downloads public URLs |
| R2 public address of the media bucket (`https://media.<domain>`) | Public | P6-07 | `.env` → `R2_PUBLIC_BASE_URL` (a note only, no script reads it; `verify_media_base.py` takes the address as an argument); the app reads Remote Config → `media_base_url` | Not in CI | Read at runtime |
| Cloudflare API token (Wrangler, Pages) | **Secret** | P6-04 website | `.env` → `CLOUDFLARE_API_TOKEN` | `CLOUDFLARE_API_TOKEN` only if CI deploys the site | **Never** |
| Media base URL: `https://<project-ref>.supabase.co/storage/v1/object/public/media` until P6-07, then `https://media.<domain>` | Public | P3-13, P6-07 | Firebase Remote Config → `media_base_url` (wins); fallback `local.properties` → `memix.media.baseUrl` | Not needed | Read at runtime |
| KLIPY key (GIF search) | Public: it reaches every phone. It can only search, report and count uses; a misused one is replaced in KLIPY's panel | L-34 | Firebase Remote Config → `gif_search_key`; empty hides the GIFs tab (`docs/runbooks/gif-search.md`) | Not needed | Read at runtime |
| Firebase Android config (`google-services.json`) | Public; its API key is restricted to `app.memix` | P0-08 | `androidApp/google-services.json` | CI builds copy the committed placeholder `androidApp/google-services.ci.json` (fake values). Release builds are made on the owner's Mac with the real local file, so CI needs no secret for it. **DebugView (P5-04) needs the real file too:** with the CI placeholder, analytics events go to a project that does not exist, so the analytics hand checks run only on a build made with the owner's real `google-services.json` (`docs/qa/phase-5/engineer-hand-checks.md` -> P5-04) | Yes, compiled in |
| Firebase iOS config (`GoogleService-Info.plist`) | Public; restricted to the bundle ID | P7-08a2 | `iosApp/iosApp/GoogleService-Info.plist` (gitignored) | **Not needed by CI**: CI builds the iOS app with no plist, and the app then starts with Firebase off (`NativeServices.install` checks for the file), the iOS counterpart of Android's `google-services.ci.json`, with nothing to copy. Only if CI ever builds a signed app: the base64 of the file in `GOOGLE_SERVICE_INFO_PLIST`, written to `iosApp/iosApp/` before the build. Crashlytics symbol upload and DebugView need the real file (`docs/qa/phase-7/owner-checklist-P7-08.md`) | Yes, compiled in |
| AdMob iOS app ID and ad unit IDs (`MEMIX_ADMOB_APP_ID`, `MEMIX_ADMOB_REWARDED_ID`, `MEMIX_ADMOB_INTERSTITIAL_ID`) | Public. **Debug builds always use Google's public test IDs** (set in the project's Debug build settings, which win over the xcconfig, not secrets), so a development phone never touches the real units | P7-08a2 | `iosApp/Config.local.xcconfig` (gitignored). A Release build stops in its "Check ad config" phase when an ID is empty or Google's test ID, unless built with `MEMIX_ADS_CONFIG=none` (never uploaded) | Not in CI: CI builds Debug, which needs none. If CI ever builds an upload build, add `ADMOB_APP_ID`, `ADMOB_REWARDED_ID`, `ADMOB_INTERSTITIAL_ID` as secrets and write them to `iosApp/Config.local.xcconfig` first | Yes, compiled in (Info.plist) |
| Supabase URL and publishable key for iOS (`MEMIX_SUPABASE_URL`, `MEMIX_SUPABASE_PUBLISHABLE_KEY`) | Public (same two values as the Android rows above); a secret or `service_role` key never goes here | P7-08a2 | `iosApp/Config.local.xcconfig` | Not in CI | Read at runtime from Info.plist |
| Android upload keystore, store password, key alias, key password | **Secret** | P1-15 | Keystore outside the repo, on the owner's Mac only | Not in CI (manual signing, owner 21 Oct 2026) | No (only the signature) |
| Google Play service account JSON | Not used: the owner uploads in Play Console by hand (owner, 21 Oct 2026) | — | — | — | **Never** |
| AdMob app ID (`ca-app-pub-…~…`) and ad unit IDs (`ca-app-pub-…/…`) | Public. **Debug and benchmark builds always use Google's public test IDs** (in `androidApp/build.gradle.kts`, not secrets), whatever `local.properties` holds, so a test phone never touches the real ad units | P5-01 to P5-03 | `local.properties` → `memix.admob.appId`, `memix.admob.rewardedId`, `memix.admob.interstitialId` (release only). The release build stops with a clear message when `memix.admob.appId` is missing or is Google's test ID, unless `-Pmemix.adsConfig=none` (CI's setting, never uploaded; the flag forces Google's test IDs into the bundle even when `local.properties` holds real ones). A malformed ID fails every variant: the ad SDK stops the app at launch on one. The interstitial unit ID (`memix.admob.interstitialId`) is required by the release build since P5-03 (missing, or Google's test unit, stops it with a message, unless `-Pmemix.adsConfig=none`); the rewarded unit ID (`memix.admob.rewardedId`) is required the same way since P5-02 | Not in CI: CI builds with `-Pmemix.adsConfig=none` and uploads nothing. If CI ever builds an upload bundle, add `ADMOB_APP_ID`, `ADMOB_REWARDED_ID`, `ADMOB_INTERSTITIAL_ID` as secrets and write them to `local.properties` first | Yes, compiled in (manifest meta-data) |
| Google Web client ID (`….apps.googleusercontent.com`) for signing in | Public. Its client **secret** is **secret** and our code never uses it: at most it goes into the Supabase dashboard's own field (`sign-in.md`) | L-76 | `local.properties` → `memix.google.webClientId`; the same value in the Supabase dashboard (Google provider). The build refuses a value that doesn't end like that. Empty: the app's sign-in says it doesn't work yet (`docs/runbooks/sign-in.md`) | Not in CI | Yes, in the manifest |
| Privacy policy URL | Public | P5-01, P5-08 | Firebase Remote Config → `privacy_policy_url` (wins); fallback `local.properties` → `memix.privacy.policyUrl`. Empty until the owner publishes one: the About sheet then leaves the row out | Not needed | Read at runtime |
| Apple distribution certificate (`.p12`) and its password | **Secret** | P7-01 | Keychain on the Mac | `IOS_CERT_P12_BASE64`, `IOS_CERT_PASSWORD` | No |
| Apple provisioning profile | **Secret** | P7-01 | `~/Library/MobileDevice/Provisioning Profiles` | `IOS_PROVISIONING_PROFILE_BASE64` | No |
| App Store Connect API key (`AuthKey_<id>.p8`, key ID, issuer ID) | **Secret** | P7-01, P7-10 | Outside the repo | `ASC_KEY_P8_BASE64`, `ASC_KEY_ID`, `ASC_ISSUER_ID` | **Never** |
| Freesound API key (finding CC0 and CC-BY sounds) | **Secret**; owner only, never in a cloud session. Used by `intake_sounds.py fetch` (sent in a header, never printed); the other steps and every `--dry-run` need no key | P3-12a, P3-12b | `.env` → `FREESOUND_API_KEY` | Not in CI | **Never** |

## Not stored anywhere in the project

- **MCP sign-ins (Supabase, Cloudflare):** OAuth tokens held by Claude Code. `.mcp.json` only holds the server URL and project ref.
- **GitHub:** the `gh` CLI keeps its token in the macOS keychain.
- **Account logins** (Supabase, Cloudflare, Firebase, Google Play Console, AdMob, Apple Developer, domain registrar): password manager only, with two-factor sign-in on.

## Adding a new one

1. Add a row above (kind, ticket, local place, CI secret name, in the app or not).
2. Add its file or variable to `.gitignore` or `.env.example`.
3. If it has a recognizable format, add the pattern to `scripts/check-secrets.sh`.
