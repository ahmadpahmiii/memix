# Data inventory (P6-04a prep)

For the PM's privacy policy and the Play Data safety form. Written 15 Dec 2026 from the code at head `4c67e21` on `claude/friendly-brown-km8lwu`, the merged release manifest and the release AboutLibraries list. Android only.

**How to read it.** "Code" means read from the repo with `file:line`. "Not run" means nothing here was executed on a device (cloud session, no emulator), so what an SDK sends on the wire is taken from its public behaviour and flagged **SDK behaviour**; the code only shows what the app turns on or off. Nothing in this file is a legal conclusion.

**Merged manifest used.** `androidApp/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml`, regenerated on 15 Dec with `./gradlew :androidApp:processReleaseMainManifest -Pmemix.adsConfig=none -Pmemix.catalogConfig=none -Pmemix.mappingUpload=none --offline`. Because of `adsConfig=none` it carries **Google's test AdMob ids** (manifest:167-174), and `catalogConfig=none` leaves the Supabase and media URLs empty (manifest:148-160). The real Play build takes the owner's ids from `local.properties`; those are not in the repo (`docs/CREDENTIALS.md`). Cited manifest lines below are `M:<line>`.

---

## 1. Summary: the five facts the policy must state

1. **Memix never uploads the user's videos, photos, voice recordings, sounds or projects, except a sound, a sticker, a meme template a meme or a comment the user posts for everyone on purpose** (27 Dec 2026; L-22: the sound, its name and a small picture; L-33: the sticker and its name; L-27: a photo without its words, or the recipe of a video, never the video; L-73: a posted photo meme, also without its words when others may make a version; L-75: a small copy of a posted video meme of at most 30 seconds; L-74: a written comment). Every other network call is a download, a catalog read, an SDK call, or the one `reports` insert (section 3.2).
2. **A sound report sends free text the user typed.** The `reports.reason` column holds `"<code>"` or `"<code>: <note>"`, with a note of up to 480 characters (`SoundReports.kt:9,24-26`). The row has no device or user identifier (`SupabaseSoundReportRemote.kt:43-47`).
3. **Sound search text is sent to Supabase.** The typed query `q` goes to the `search_sounds` function together with the region tag (`SupabaseSoundCatalogRemote.kt:109-116`). It is not sent to analytics (`docs/qa/phase-5/analytics-audit.md:58`).
4. **Crash reports and Remote Config run no matter what the user chooses.** Crashlytics has no off switch in the app and no manifest opt-out (`PlatformServices.android.kt:126`; no `firebase_crashlytics_collection_enabled` in the merged manifest). Remote Config is fetched at every start with no consent check (`App.kt:178-179`). Both use a Firebase installation ID (section 5).
5. **Analytics and ads follow Google's consent form (UMP) inside the consent regions, and the "Share usage statistics" switch covers analytics only.** The About sheet shows either "Privacy choices" or the switch, never both (`ConsentUseCases.kt:42-46`). The ad SDK uses the advertising ID (`AD_ID` permission, M:86). The app is not child-directed (target 13+, `PRD.md:182`) and has no age gate, except before the first laugh or post in the meme hub (L-73): the year of birth stays on the phone.

Items the policy writer should check before publishing are in section 9.

---

## 2. SDKs and what each one does

Versions: `gradle/libs.versions.toml` (Firebase BoM 34.19.0, play-services-ads 25.5.0, UMP 4.0.0, supabase-kt 3.8.0, Ktor 3.6.0, Coil 3.6.3, Media3 1.12.0-beta01, ML Kit subject segmentation 16.0.0-beta1, MediaPipe tasks-vision 0.10.35). The module that holds the dependency: `platform/services/build.gradle.kts:18-24` (Firebase, Ads, UMP), `core/data/build.gradle.kts:16-25` (Supabase, Ktor), `composeApp/build.gradle.kts:45-46` (Coil), `engine/video/build.gradle.kts:18-24` (Media3), `engine/segmentation/build.gradle.kts:13-16` (ML Kit, MediaPipe).

### 2.1 Firebase Analytics

| Item | Fact | Source |
| --- | --- | --- |
| Starts | Off. Collection is off and all four Google consent types start denied; Google Ads ID use by Analytics is off. | Manifest `firebase_analytics_collection_enabled=false` M:188; `google_analytics_default_allow_analytics_storage/ad_storage/ad_user_data/ad_personalization_signals=false` M:191-200; `google_analytics_adid_collection_enabled=false` M:203 (source `androidApp/src/main/AndroidManifest.xml:62-71`) |
| Turned on by | `ConsentGate` decides `analyticsCollectionAllowed(state, switch)`, then `Analytics.setCollectionEnabled`. On = grant `ANALYTICS_STORAGE` first, then collection on. Off = collection off first, then deny. | `ConsentGate.kt:167-178`, `PlatformServices.android.kt:130-140` |
| Events while off | Dropped, not queued. | `PlatformServices.android.kt:127-129`, `Analytics.kt:24-29` |
| Ad consent types | Never set by the app. The SDK follows the IAB TCF keys that Google's form writes. | `PlatformServices.android.kt:101-108` |
| Per region | See the table in 2.1.1. | `UsageStatistics.kt:18-34` |
| In-app switch | "Share usage statistics", default on, stored as `privacy.usageStatistics` in `memix_settings`. Shown only where "Privacy choices" is not shown. | `SettingsUsageStatistics.kt:15-34`, `ConsentUseCases.kt:42-46`, `AboutSheet.kt:119-126` |
| Off by switch | Analytics off at once; ads and Crashlytics unaffected. | `ConsentGate.kt:167-178` is the only reader of the switch besides the About row |
| User ID / properties | None set. No `setUserId`, `setUserProperty`, `setDefaultEventParameters` anywhere in the code (grep, 15 Dec). | code search |
| Screen tracking | The app logs no screen events. SDK default automatic events (for example `first_open`, `session_start`, `app_update`) are **SDK behaviour** and not visible in the code. | n/a |
| Parameters | Every value is a fixed list entry or a number; no typed text. Only strings are sent (`params.putString`). | `PlatformServices.android.kt:119-124`, `analytics-audit.md:46-58` |

#### 2.1.1 Consent rule per place the user is

| Where | Before the answer | After |
| --- | --- | --- |
| UMP `NOT_REQUIRED` | Nothing until the status is known | On while the switch is on (default on) |
| UMP `REQUIRED` or `UNKNOWN` | Off | Obtained and GDPR applies: on only if TCF purposes 1, 8 and 10 are all granted (`TcfChoices.kt:14-24`) and the switch is on. GDPR does not apply, or only GPP keys exist (US state message): on while the switch is on. Neither key family: off |
| Source | `UsageStatistics.kt:27-34` | same |

#### 2.1.2 Events and parameters (from `analytics-audit.md:13-32`, params from `Analytics.kt`)

| Event | Params |
| --- | --- |
| `onboarding_complete` | `language`, `region` (`Analytics.kt:129-132`) |
| `region_change` | `language`, `region` (`Analytics.kt:135-138`) |
| `project_create` | `editor`, `source`, `template_id` (template only) |
| `template_open` | `template_id`, `type` |
| `sound_preview` | `sound_id`, `tab` |
| `sound_add` | `sound_id`, `tab`, `editor` |
| `sound_search`, `template_search` (L-28) | `results`, `offline` (not the text) |
| `template_web_search` (L-28, L-35) | `results` (not the text) |
| `template_submit`, `template_report` (L-27) | `editor`; `template_id`, `reason` |
| `sticker_submit`, `sticker_report` (L-33, L-34) | `format`; `shelf`, `sticker_id`, `reason` |
| `sound_import` | `source`, `success`, `reason` on failure |
| `sound_report` | `sound_id`, `reason` (the code only, never the note, `Analytics.kt:141-145`) |
| `tool_use` | `editor`, `tool`, and where it applies `font`, `value`, `filter`, `pack_id`, `count` |
| `bg_remove` | `editor`, `success`, `duration_ms`, video: `reason`, `clip_s` |
| `sticker_import` | `success`, `format`, `reason` on failure |
| `save_sticker` | `editor` (not in the PRD table; `analytics-audit.md:42`) |
| `export_start` | video: `editor`, `format`, `resolution`, `fps`, `length_s`; photo: `editor`, `format`, `resolution`, `action`, `quality`; GIF: also `length_s` |
| `export_complete` | `editor`, `format`, `time_ms`, `size_mb`; GIF adds `resolution`, `length_s`; since P6-16 `source`, `sounds`, `edit_s` (where the meme started, how many meme sounds, the time in steps). Kept in memory only until the export, never written to the phone |
| `export_fail` | `editor`, `error_code` |
| `export_cancel` | `editor`, `progress` |
| `watermark_removed` | `editor` |
| `share_target` | `target` (one of six app names, only after a launch that worked) |

`tool_use` `blend` never fires (feature deferred). `value` on `canvas_ratio` is `custom`, never the numbers; `canvas_background` never sends the colour (`analytics-audit.md:54`).

### 2.2 Firebase Crashlytics

- **Always on.** No collection opt-out in the manifest (the merged manifest has no `firebase_crashlytics_collection_enabled`; it registers `CrashlyticsRegistrar` at M:340-343). The code states that the statistics switch "covers analytics only" (`PlatformServices.android.kt:126`; `Analytics.kt:27-28`; `Analytics.kt:24-28` "Crash reports are separate and stay on").
- **What the app adds.** Every `Logger.debug` line becomes a breadcrumb (`crashlytics.log("$tag: $message")`) and every `Logger.error` also records a non-fatal exception (`recordException(throwable ?: IllegalStateException("$tag: $message"))`) (`PlatformServices.android.kt:85-99`). No user id, no custom keys (grep).
- **What the log lines carry.** By code review the lines carry tags, exception class names, counts and sizes. Examples: `"Remote config ready, media_base_url='...'"` (`RefreshAppConfigUseCase.kt:7`), `"Project $id is unreadable: ..."` (`SqlDelightProjectRepository.kt:119`), font file names (`AndroidCaptionRenderer.kt:111,114`), waveform file names (`AudioPeaksReader.kt:76-83`). The report path logs class and status only, never the note (`SqlDelightSoundReports.kt:53-54`).
- **Not verifiable from code.** Recorded exceptions carry their own message and stack trace, and Crashlytics adds its own device and session data (**SDK behaviour**): device model, OS version, app version, crash stack, and the Firebase installation ID. Firebase Sessions (`SessionLifecycleService` M:495, `FirebaseSessionsRegistrar` M:346) ships with it.
- **Mapping upload** happens at build time, not in the app (`androidApp/build.gradle.kts:240-246`).

### 2.3 Firebase Remote Config

- Asked each time the app comes to the front, at most once an hour (P6-17), with no consent check and not tied to the switch (`UpdateGateViewModel.kt`, `RefreshAppConfigUseCase.kt`, `FirebaseAppConfig` in `PlatformServices.android.kt`).
- Keys read: `media_base_url`, `privacy_policy_url`, `interstitial_enabled`, `interstitial_every_n_exports`, `gif_search_key` (L-34), `read_aloud_enabled` (L-57, off by default), `min_version_android` (P6-17; compared with the build's own version code on the phone), `tools_off` (P6-14; which editor tools are hidden, the same for everyone) (`FirebaseAppConfig` in `PlatformServices.android.kt`). Defaults are set in code; the build values come from manifest meta-data (M:148-180).
- Sends nothing the app chose. The SDK uses the Firebase installation ID to fetch (**SDK behaviour**, see section 5).

### 2.4 AdMob (Google Mobile Ads 25.5.0) and UMP (User Messaging Platform 4.0.0)

| Item | Fact | Source |
| --- | --- | --- |
| Ad kinds | Interstitial after a video or photo export; rewarded ad on the Export sheet that removes the watermark for one export. No banners, no ads inside the editors. | `AndroidAds.kt:69,147`; `ExportInterstitial.kt:19-35`; `CLAUDE.md` rules |
| SDK start | `MobileAds.initialize` runs only once `canRequestAds` is true. Before that the manifest provider only checks the app id. | `AndroidAds.kt:21-23,47-59`, `ConsentGate.kt:162-165` |
| Consent flow | UMP `requestConsentInfoUpdate` at every start, form loaded at once and shown over Home (never over an editor). "Privacy choices" reopens it. | `AndroidAdsConsent.kt:52-79,132-136`, `ConsentGate.kt:62-72,89-105` |
| Under-age tag | `setTagForUnderAgeOfConsent(false)` on the UMP request. The comment says Google's age setting in the AdMob console covers the rest. | `AndroidAdsConsent.kt:131-135` |
| Ad request settings | `AdRequest.Builder().build()` with nothing added: no child-directed tag, no max content rating, no keywords, no test device ids, no `RequestConfiguration` anywhere in the code. | `AndroidAds.kt:69,147`; grep for `RequestConfiguration` finds nothing |
| Consent reaches ads | By itself: the SDK reads the `IABTCF_*` keys from the app's default preferences, so the request carries no consent extras. | `AndroidAds.kt:27-32` |
| Where the answer is stored | `<package>_preferences` (default SharedPreferences): `IABTCF_gdprApplies`, `IABTCF_PurposeConsents`, and `IABGPP_HDR_GppString` / `IABGPP_GppSID`. The app reads these keys only to decide on analytics. | `AndroidAdsConsent.kt:164-173,186-191` |
| Ids | Release takes `memix.admob.appId`, `.rewardedId`, `.interstitialId` from `local.properties`; debug and benchmark always use Google's public test ids. | `androidApp/build.gradle.kts:133-175`; manifest M:167-174 (test ids because of `adsConfig=none`) |
| Without consent | In a consent region with no answer, no SDK start and no ad. The rewarded row asks the SDK again and may show the form; the form closed without consent leaves no ad. | `ConsentGate.kt:112-118` |
| Interstitial rule | At most one in N exports, never the first, off when Remote Config says so; counters kept on the phone. | `ExportInterstitial.kt:35`, `SettingsInterstitialHistory.kt:18-22`, `SettingsExportPreferences.kt:70` |
| Where ads work without a form | Outside the consent regions (`NOT_REQUIRED`) `canRequestAds` is true at once, so the ad SDK starts at launch with no form and no switch. | `ConsentGate.kt:162-165`, `AndroidAdsConsent.kt:153` |
| What the ad SDK collects | Advertising ID, device and ad-interaction data, IP address (**SDK behaviour**; the permissions in section 4 show it can read the advertising ID, the AdServices ad id, attribution and Topics). | n/a |

### 2.5 Supabase (supabase-kt 3.8.0, Postgrest only)

The one client uses the publishable key from the manifest (`SupabaseClientSource.kt:21-33`, `androidApp/build.gradle.kts:82-131`). Only Postgrest is installed; no `Auth` plugin is installed (grep for `install(Auth` finds nothing). **Since L-76 (31 Dec 2026)** a person can sign in with Google before posting to the hub or sharing a template; `SupabaseAccounts.kt` does that with requests of its own, and only those two calls carry the session. Reads never do. The `auth-kt` library is on the classpath only as a dependency of the Supabase BOM (AboutLibraries list).

**Reads (GET or POST to the REST API, all with the publishable key; what the request carries):**

| Call | Sent | Source |
| --- | --- | --- |
| Sound categories | filter `kind=sound`, `is_active` | `SupabaseSoundCatalogRemote.kt:54-62` |
| Sounds list | region tag (`global` or a country code), category id, paging | `SupabaseSoundCatalogRemote.kt:67-78` |
| Trending | month, region tags | `SupabaseSoundCatalogRemote.kt:82-94` |
| Sounds by id | the ids of the user's favourites and recents | `SupabaseSoundCatalogRemote.kt:97-107`, `SoundCollections.sq:5-11` |
| **Sound search** | **the typed query `q`**, region tag, paging, to RPC `search_sounds` | `SupabaseSoundCatalogRemote.kt:109-116` |
| **Template search** (L-28) | **the typed query `q`** without filler words, region tag, to RPC `search_templates` | `SupabaseTemplateCatalogRemote.kt` |
| Template categories, templates, trending, by id | kinds, region tags, category id, paging, template ids | `SupabaseTemplateCatalogRemote.kt:38-105` |
| Credits | tables `sounds`, `templates`, `sticker_packs`, columns id, title, credit, source_url, license_type | `SupabaseCreditsRemote.kt:22-28` |

Region tag source: the confirmed region (section 7), never the phone's raw locale unless the user has not confirmed (`SoundFeedKey.kt:5`, `ObserveRegionUseCase` per `CLAUDE.md`).

**The one write: `reports`.** `SupabaseSoundReportRemote.kt:19-47`:

- Fields sent: `item_kind` (the constant `"sound"`), `item_id` (the catalog sound id), `reason`.
- `reason` is `"<code>"` (`rights`, `offensive`, `broken`, `other`) or `"<code>: <note>"` where `<note>` is what the user typed, up to 480 characters (`SoundReports.kt:9,12-26,49-61`). Server limit 500 characters (`supabase/migrations/20261007170656_catalog_schema.sql:96-102`).
- Server-added: `id` (random UUID), `status` (`open`), `created_at` (`:96-102`).
- No device identifier, no user identifier, no Firebase ID, no app version, no region goes with the row (the class has exactly three fields, `SupabaseSoundReportRemote.kt:43-47`). The table has no column for them (migration lines 96-102).
- The server (Supabase) still sees the request's network address as any web server does (**SDK behaviour**, not in the table).
- A copy stays on the phone: only the sound id and a time, in `sound_reported` (`SoundReports.sq:5-14`, `SqlDelightSoundReports.kt:61-71`). The note is not kept on the phone.
- Insert only: no read access to `reports` for the app (`supabase/migrations/20261111120000_api_role_grants.sql:4-13`). No rate limit (`SupabaseSoundReportRemote.kt:14-18`).

### 2.6 Coil 3.6.3

Fetches catalog poster images over Ktor from the media base URL, decoded at drawn size, cached to disk (`MemixImageLoader.kt:24-31`). Cache folder `template-posters` under the system temporary directory (`MemixImageLoader.kt:14,29`), capped at 64 MB (`:17`). No upload; GET only.

### 2.7 Ktor 3.6.0 (OkHttp engine)

Used by Supabase and by two direct download clients, all GET only:
- Sound files, and template files through the same class: `KtorSoundFileSource.kt:21-48` (`prepareGet(url)`).
- Waveform text files: `SupabaseSoundCatalogRemote.kt:121-129`.

URLs come from `media_base_url` (Remote Config) plus the catalog path (`FileTemplateAssets.kt:51-55`). Coil also uses Ktor (`coil-network-ktor3`, `composeApp/build.gradle.kts:46`). No request body anywhere except the Supabase `reports` insert and the `search_sounds` call.

### 2.8 Media3 1.11.1 (Transformer, ExoPlayer)

- **Network use:** only the template preview player, through `DefaultHttpDataSource` with a disk cache (`Media3TemplatePreviewPlayer.kt:36-42`; folder `template-previews`, 100 MB, `:44-48`).
- Everything else reads local files or content URIs: sound previews `Uri.fromFile` (`Media3SoundPlayer.kt:66`), the result player the exported item's location (`Media3ResultPlayer.kt:51`), editing and export read the app's copies. Export writes to the gallery (section 3).

### 2.9 ML Kit Subject Segmentation (photos) and MediaPipe Image Segmenter (people in video)

- **On device.** The photo path decodes the project's own file and runs the model locally (`MlKitSegmenter.kt:64-79`). The video path reads the clip from the app's files (`PersonVideoCutter.kt:47`) with a bundled model packed in the APK (`engine/segmentation/src/androidMain/resources/memix`; `androidApp/license-config/bundled-notices.json` lists it).
- **Model download.** The ML Kit subject model is an optional Google Play services module, downloaded on first use with a progress bar, and the app checks for a connection first (`SubjectModelInstaller.kt:26-62`, `engine/segmentation/src/androidMain/AndroidManifest.xml:3-4`). The picture is not part of that download.
- **Telemetry (SDK behaviour, not in code).** ML Kit registers `MlKitComponentDiscoveryService` and `MlKitInitProvider` (M:233-250). ML Kit's published data disclosure says its Android SDKs send API performance and usage metrics to Google. I could not fetch that page from this session (developers.google.com is not allowed), so the PM should read it before writing the Data safety answer.
- **Faces (L-30, L-60, L-66, L-68).** `MediaPipeFaceFinder` runs the bundled `face_landmarker.task` on the phone; the iPhone uses Vision. The answers are positions of a face and its parts, no identity and no template to recognize someone. `FaceEdit` in the project JSON keeps them only for a face the user changed on a photo, and `PhotoLight` for the faces in a photo the user put a light on; `Project.eyes` keeps the outlines of one person's eyes and irises for each picture of a video with Eye contact on (`MediaPipeEyeFinder`, on the iPhone Vision); the JSON never leaves the phone except in the user's own Google backup. A photo shared as a template (L-27) is the finished picture without them.

### 2.9a Speech recognition for Auto captions (L-56, 29 Dec 2026)

- **On device.** `AndroidSpeechWriter` gives a stretch of the project's own file, decoded in memory, to Android's on-device `SpeechRecognizer` (`createOnDeviceSpeechRecognizer`, never `createSpeechRecognizer`). On iOS `requiresOnDeviceRecognition` is always true. The words come back as captions in the draft.
- **Download.** The language, by the phone's speech service (Google's or its maker's), when the user taps Download and write.
- **No SDK.** ML Kit's speech recognition was taken out on 30 Dec 2026; its terms want an app for adults only.
- **Microphone permission.** Android's `SpeechRecognizer` needs `RECORD_AUDIO` even when it reads a file; asked after a sentence that says why. The microphone isn't opened by Memix.

### 2.9b Voices for Read aloud (L-57, 29 Dec 2026; switched off)

- **On device.** `AndroidVoiceReader` gives the caption's words to Google's text-to-speech app on the phone (Android may start the user's own one instead when Google's can't be reached, which should be rare) and only ever picks a voice that says it needs no network; `IosVoiceReader` uses Apple's `AVSpeechSynthesizer`. The voice comes back as a file in the draft. No SDK is added and nothing is downloaded by Memix.

### 2.10 Other SDKs on the release classpath that talk to the network

From `androidApp/build/generated/aboutLibraries/release/res/raw/aboutlibraries.json` (the file the app ships as `res/raw/aboutlibraries.json`; 265 libraries). Network-capable or data-relevant:

| Library | Why it is there | Note |
| --- | --- | --- |
| `play-services-measurement*`, `firebase-analytics`, `firebase-measurement-connector` | Firebase Analytics (2.1) | |
| `firebase-installations`, `firebase-installations-interop` | Installation ID for Remote Config, Analytics and Crashlytics | section 5 |
| `firebase-sessions` | Crashlytics session data (2.2) | `SessionLifecycleService` M:495 |
| `firebase-datatransport`, `transport-backend-cct`, `transport-runtime` | Delivery channel Firebase and ML Kit use to send their data | M:514-549 |
| `play-services-ads`, `play-services-ads-api`, `play-services-ads-identifier`, `play-services-appset` | AdMob; advertising ID and App Set ID | **SDK behaviour**: App Set ID is a Google ad identifier |
| `androidx.privacysandbox.ads:ads-adservices(-java)` | Android Privacy Sandbox calls (AdServices ad id, attribution, Topics) | permissions M:87-89 |
| `user-messaging-platform` | UMP consent form (2.4) | |
| `play-services-mlkit-subject-segmentation`, `mlkit common/vision-*` | Photo cut-out (2.9) | |
| `mediapipe tasks-vision`, `tasks-core` | Video cut-out, on device | no network use in code |
| `com.google.android.play:hsdp` | Present as a shim activity (`HsdpShimActivity`, M:289-290), arrives with the ads SDK | purpose not stated in code; PM to confirm with Google's AdMob data page |
| `supabase-kt`, `postgrest-kt`, `auth-kt` (unused), `ktor-*`, `okhttp` | Catalog and downloads (2.5, 2.7) | no `Auth` plugin installed |
| `coil3` with `coil-network-ktor3` | Posters (2.6) | |
| `androidx.work:work-runtime` | Arrives with Firebase and ads; no Memix worker | grep: no `WorkManager` use in the repo |
| `kermit` (Touchlab) | Logging library arrives with a dependency; Memix's own logger is `AndroidLogger` | not a data sink |

Debug-only: LeakCanary (`androidApp/build.gradle.kts:291`), not in the release list.

**Nothing else in the release list is an analytics, advertising, attribution or crash SDK.** No Facebook, Adjust, AppsFlyer, Sentry or similar (checked by name in the 265-entry list). No FFmpeg.

---

## 3. What leaves the phone, and what does not

### 3.1 Every network call site in the code (checked 15 Dec)

| Call | Direction | Carries user content? | Source |
| --- | --- | --- | --- |
| Supabase catalog reads | down, plus filters | Region tag; sound and template search text; ids of favourites and recents | 2.5 |
| Supabase `reports` insert | up | Sound id, reason code and the typed note; for a template its id and the reason code | 2.5 |
| Supabase Edge Function `submit-sound` (L-22, 27 Dec 2026) | up | The shared sound (`.m4a`, tags removed), its name, a 192 px PNG, the app's language, the version of the sharing statement | `KtorCommunityInbox.kt` |
| Supabase Edge Function `submit-template` (L-27, 27 Dec 2026) | up | The recipe (times, words, their look, ids of library sounds and effects), a 540 px picture of the card, for a photo the picture without its words, the name, the app's language, the version of the sharing statement | `KtorCommunityInbox.kt` |
| Supabase Edge Function `submit-sticker` (L-33, 27 Dec 2026) | up | The shared sticker (a still one drawn anew, a moving one without its metadata; at most 3 MB), its name, the app's language, the version of the sharing statement | `KtorCommunityInbox.kt` |
| Supabase Edge Function `hub` (L-73, 30 Dec 2026; only while the hub is open in the person's country, and later to see or delete their posts) | up and down | A posted photo meme (drawn anew), the same without its words, its words with their place and look, the made-up name, the app's language, the phone's country setting, the version of the sharing statement; reactions and reports (which post or comment, why); a small copy of a posted video meme and a picture out of it (L-75); comments, as the number of a ready-made reply or the written words (L-74); a report of somebody's username or photo (L-77); each with a random number the phone made | `SupabaseHub.kt` |
| Google's sign-in window (Credential Manager), then Supabase Auth `token`, `logout` and the Edge Function `account` (L-76; only before posting to the hub or sharing a template, and to delete the account) | up and down | To Google: that this app asks, and a scrambled random number. To Supabase: Google's signed proof (name, address, picture, Google's id for the account). Back: a session. `hub` (post) and `submit-template` then carry the session, and the server keeps which account sent the item (`sent_log`) | `AndroidGoogleSignIn.kt`, `SupabaseAccounts.kt`, `SupabaseHub.kt`, `KtorCommunityInbox.kt` |
| Supabase Edge Function `account`, `profile` and `save_profile` (L-77; only signed in and while the hub is open) | up and down | The username the person typed and, if they picked one, a photo (the middle square, 288 px, drawn anew). Back: what others see and what waits for the owner. A comment sent while signed in carries the session too, and a report of a person their public id | `SupabaseAccounts.kt`, `SupabaseHub.kt` |
| Supabase `hub_countries`, `hub_posts` (L-73) | down | The phone's country setting and the app's language, to ask for the right posts | `SupabaseHub.kt` |
| Supabase `rpc/community_stickers` (L-33) | up and down | The words typed in the Community tab's search; back come names and file addresses | `CommunityStickerShelf.kt` |
| KLIPY `stickers/search`, `stickers/trending` (L-34; only with a key set and the GIFs tab open) | up and down | The words typed, the app's language, the country; back come names and file addresses | `KlipyStickerShelf.kt` |
| KLIPY `stickers/share/<name>`, `stickers/report/<name>` (L-34) | up | Which GIF was used, with the words it was found with; which one was reported and why | `KlipyStickerShelf.kt` |
| Sticker file downloads (Community and KLIPY tabs) | down | No | `FileStickerDownloads.kt` |
| Sound, template and waveform downloads | down | No | `KtorSoundFileSource.kt:33-48`, `SupabaseSoundCatalogRemote.kt:121-129` |
| Coil poster fetch | down | No | `MemixImageLoader.kt:26` |
| Media3 template preview | down | No | `Media3TemplatePreviewPlayer.kt:38` |
| Remote Config fetch | both (SDK) | No | `PlatformServices.android.kt:165` |
| Firebase Analytics, Crashlytics | up (SDK) | Events in 2.1.2; crash data in 2.2 | |
| UMP, AdMob | both (SDK) | Ad and consent data | 2.4 |
| Google's picture search in the web view (L-35), only when the person opens it | both | To Google, not to us: the searched words and what the person does on the page; Google's cookies stay on an Android phone, on iOS they go with the page | `WebPage.android.kt`, `WebPage.ios.kt` |
| "Use this picture" (L-35) | down | No; the site sees the network address and the browser's name, like any site one visits | `KtorWebPictures.kt` |
| Google Play services model download | down | No | `SubjectModelInstaller.kt:26-62` |

Searches for `HttpClient`, `prepareGet`, `.post(`, `openConnection`, `URL(`, `MediaItem.fromUri` and `WebView` across `core`, `engine`, `platform`, `feature`, `composeApp` find no other call. Of the Ktor clients, only `KtorCommunityInbox` and `KlipyStickerShelf` send more than a request for a file: what this table says.

### 3.2 No user media is uploaded, except a shared sound or template

The project, clips, photos, stickers, voiceovers, imported sounds, cut-out masks and exported files never appear in any request body. Five uploads hold something of the user: a **meme posted to the hub** (L-73: `POST <supabase>/functions/v1/hub`, sent only from the Post form after its switch is on and Post is tapped; kept in `hub_posts`, first in the private bucket and after approval in the public one, until the user deletes it; a video meme the same way, L-75; and a written comment, kept in `hub_comments`, L-74), the report note, a **community sticker** (L-33: `POST <supabase>/functions/v1/submit-sticker`, sent only from the share form after its switch is on and Send is tapped; kept in `sticker_submissions` and the same private bucket), a **community template** (L-27: `POST <supabase>/functions/v1/submit-template`, sent only from the Share as a template screen after its switch is on and Send is tapped; the pictures are drawn new, so they carry no photo metadata; kept in `template_submissions` and the same private bucket), and a **community sound** (L-22): `POST <supabase>/functions/v1/submit-sound` with the publishable key, sent only from the Share pane after its switch is on and Send is tapped. The server keeps name, SHA-256 of the file, language, statement version, date and a keyed hash of network address and day (cleared by the first submission after 24 hours) in `sound_submissions`, and the two files in the private bucket `community-inbox` until the owner decides; the app can read neither. Segmentation (photo and video) runs on the phone (2.9). "No uploads of user media, no cloud rendering", with these three exceptions, is also a stated rule in `CLAUDE.md`.

### 3.3 Leaving the phone by the user's own action (not a Memix upload)

- **Gallery.** Videos are written to `Movies/Memix` (`GalleryVideoFile.kt:35,77`), pictures to the album `PhotoExportCatalog.ALBUM_PATH` (`PictureTarget.kt:56-59`), through MediaStore. Other apps with media access can then see them.
- **Share row.** `ACTION_SEND` aimed at a chosen app with the exported file's content URI and a read grant (`AndroidSharer.kt:24-26,50`). Installed targets are looked up by package name (`<queries>` M:32-83: WhatsApp, WhatsApp Business, TikTok, TikTok (Indonesia), Instagram, YouTube, and the Play Store entry at M:83 from a library).
- **Picture copy** puts a cache file behind a non-exported `FileProvider` (`app.memix.photocopies`, M:134-142; `AndroidPictureClipboard.kt:25`); the next start deletes the copies (`AndroidPhotoRenderer.kt:89`).
- **A draft as one file (L-70).** Only when the user taps Send as a file: the draft with its whole media goes into `media/outbox/`, is offered through the same non-exported `FileProvider` with a read grant to the app the user picks in the system's share sheet, and is deleted by the next one or the next start. Memix uploads nothing. A file that is opened is read through the system's picker and copied into the app.
- **WhatsApp sticker packs.** An **exported** content provider serves pack metadata and files to WhatsApp, guarded by `com.whatsapp.sticker.READ` (M:221-226, `StickerPackProvider.kt`).

---

## 4. Permissions in the merged release manifest

Source: the merged release manifest (see top). Lines are `M:<line>`. Memix removes every storage and media-read permission that a library might add (`androidApp/src/main/AndroidManifest.xml:7-12`); the merged file has none of them.

| Permission | Where it comes from | What it is for | When the user sees it |
| --- | --- | --- | --- |
| `INTERNET` (M:85) | Google Mobile Ads, Firebase, Memix | Catalog, downloads, SDK traffic | Install-time, no prompt |
| `ACCESS_NETWORK_STATE` (M:27) | Memix, ML Kit, Firebase | Offline look of the Sounds screen; check before the model download | none |
| `POST_NOTIFICATIONS` (M:17) | Memix | Export progress and done notifications | Asked once, at the first tap on "Export video" (`NotificationPermission.android.kt:21-28`, `SettingsExportPreferences.kt:66`) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PROCESSING` (M:14-16) | Memix | Export keeps running when the user leaves; service type `dataSync\|mediaProcessing` (M:228-231) | none |
| `RECORD_AUDIO` (M:22) | Memix | Voiceover tool, sound of a clip from the camera (L-64); not required to install (`uses-feature microphone required=false`, M:24-26) | Asked at the first Record tap (`PermissionAccess.android.kt`), or at Write captions for a language of the phone's own recognizer (2.9a) |
| `CAMERA` | Memix | The camera screen (L-64); not required to install (`uses-feature camera.any required=false`) | Asked when the camera screen opens |
| `com.google.android.gms.permission.AD_ID` (M:86) | Google Mobile Ads | Lets the ad SDK read the advertising ID. Memix has no `tools:node="remove"` for it. | none |
| `ACCESS_ADSERVICES_AD_ID` (M:87) | Ads / Privacy Sandbox library | Advertising ID through Android AdServices (Android 13+) | none |
| `ACCESS_ADSERVICES_ATTRIBUTION` (M:88) | same | Ad attribution | none |
| `ACCESS_ADSERVICES_TOPICS` (M:89) | same | Topics API | none |
| `WAKE_LOCK` (M:90) | Firebase, ads | SDK background work | none |
| `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE` (M:91) | Firebase Analytics | Reads the Play install referrer | none |
| `app.memix.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (M:97, signature) | AndroidX | Internal | none |

**Not in the manifest:** `READ_MEDIA_*`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, location, contacts, phone state, `QUERY_ALL_PACKAGES`. Photos and videos come from the system photo picker (Play services backport on Android 10, `ModuleDependencies` M:118-129), or `ACTION_OPEN_DOCUMENT` where it is missing, so the user's choice is the grant (`MediaPickerLauncher.android.kt:23,38-53`, `DocumentPickerLauncher.android.kt`). Imported sounds and color looks use the document picker the same way. `minSdk 29`, `targetSdk 36` (M:8-9).

**Package visibility (`<queries>`, M:32-83):** the six share-target packages above, plus the SEND intents for `video/*` and `image/*`.

**Exported components:** `MainActivity` (launcher, M:206-208), the WhatsApp sticker provider (M:221-226), and library receivers and services (Firebase, ads; M:305-318, 401, 477, 526). The export foreground service is not exported (M:228-231).

---

## 5. Identifiers

| Identifier | Who creates it | Where it goes | Source |
| --- | --- | --- | --- |
| **Firebase installation ID (FID)** | Firebase Installations (automatic) | Remote Config, Crashlytics and Analytics use it; created at the first fetch, which is at every start, before any consent answer | `App.kt:178-179`; library list `firebase-installations`. **SDK behaviour** |
| **App instance ID** | Firebase Analytics | Analytics only. Whether it is created while collection is off cannot be told from the code: the SDK starts through `FirebaseInitProvider` (M:499-504) with collection off | **SDK behaviour**, needs Google's documentation |
| **Advertising ID (GAID)** | Android / Google Play services | Read by the ad SDK once ads start, subject to the user's own Android ad-ID setting; Firebase Analytics is told not to use it (`google_analytics_adid_collection_enabled=false`, M:203) | permission M:86 |
| **App Set ID** | Google Play services | Present in the ad SDK (`play-services-appset`) | **SDK behaviour** |
| **Android ID** | Android | Read **only** by the debug and benchmark consent test hook, never in release (`ConsentDebug.kt:47`, armed only when `handChecks` is true, `MainActivity.kt:100-104`) | |
| **Created by Memix itself** | none that leaves the phone | `Uuid.random()` is used for local ids only: project, track, clip, layer, file names (`CreateVideoProjectUseCase.kt:27,32`, `MediaPaths.kt:27`, `StickerPackStore.kt:15`, `ImportMySoundUseCase.kt:52`). The report row carries the catalog sound id, not a Memix-made id (`SupabaseSoundReportRemote.kt:43-47`). | grep for `UUID`/`Uuid.random` |

No user account, e-mail, phone number, name, or login exists in the app (`CLAUDE.md`; no `Auth` plugin installed, 2.5).

---

## 6. What stays on the phone

All of it lives in the app's private storage unless marked otherwise.

### 6.1 Database `databases/memix.db` (SQLDelight; `DatabaseDriverModule.android.kt:12`, `MEMIX_DATABASE_FILE`)

| Table (file:line) | Holds |
| --- | --- |
| `project` (`Project.sq:8`) | Each draft: name, type, times, thumbnail path and the whole project as JSON, including typed captions and media paths |
| `my_sound` (`MySounds.sq:5`) | The user's imported sounds (names and file info) |
| `sound_favorite`, `sound_recent` (`SoundCollections.sq:5,11`) | Hearts and recently used library sounds (ids) |
| `sound_reported` (`SoundReports.sq:5`) | Ids of reported sounds and the time; not the note |
| `sound_file`, `sound_removed` (`SoundFiles.sq:6,16`) | Downloaded sound files and their last use (the 500 MB cache) |
| `template_file` (`TemplateFiles.sq:7`) | Downloaded template files and last use (500 MB) |
| `sound_category`, `sound`, `sound_feed_entry`, `sound_feed_page`, `sound_waveform`, `catalog_stamp` (`Catalog.sq:5-52`) | Saved copy of the sound catalog (per region feed) |
| `template_category`, `template`, `template_feed_entry`, `template_feed_page` (`Templates.sq:5-39`) | Saved copy of the template catalog |
| `credit_entry` (`Credits.sq:6`) | Saved credits text |

### 6.2 Settings `shared_prefs/memix_settings.xml` (multiplatform-settings; `SettingsModule.android.kt:11-14`)

| Key | Meaning | Source |
| --- | --- | --- |
| `region.code`, `region.firstRunDone` | Region the user confirmed, first-run flag | `SettingsRegionPreferences.kt:58-59` |
| `community.hiddenIds` | Ids of the community sounds, templates and stickers the user hid (L-71); never sent | `SettingsHiddenItems.kt` |
| `hub.key`, `hub.author`, `hub.name`, `hub.laughs`, `hub.open`, `hub.feed` | The random number, its public id, the made-up name, which posts the user reacted to and how, the switch, the list loaded last (L-73). Only the number, the name and a reaction are ever sent, by the `hub` calls | `SettingsHubMemory.kt`, `SupabaseHub.kt` |
| `account.session`, in a file of its own: `memix_account.xml` (L-76) | The signed-in session (two tokens, when it runs out), the email address of the Google account, and the person's own username and the address of their photo (L-77). Out of every backup and move to a new phone | `SupabaseAccounts.kt` |
| `hub.mayTakePartFrom` | The first year the user may laugh, post and sign in, worked out from the year of birth; never sent | `SettingsHubMemory.kt` |
| `privacy.usageStatistics` | The "Share usage statistics" switch | `SettingsUsageStatistics.kt:33` |
| `ads.interstitialLastShownAtExport`, `export.finishedCount` | Ad counters: finished exports and the count at the last interstitial | `SettingsInterstitialHistory.kt:21`, `SettingsExportPreferences.kt:70` |
| `export.lastResolution`, `export.lastFrameRate`, `export.notificationPermissionAsked`, `export.secondsPerMegapixelSecond.*`, `export.unfinished.projectId`, `export.unfinished.percent` | Last export choice, learned speed, unfinished export | `SettingsExportPreferences.kt:64-69` |
| `photoExport.lastFormat/lastQuality/lastShortSide`, `photoExport.mbPerMegapixel.*` | Last photo export choice | `SettingsPhotoExportPreferences.kt:40-43` |
| `looks.imported` | The names of the color looks the user brought in (`.cube` files; the tables are in `files/looks/`, 108 KB each, backed up) | `SettingsImportedLooks.kt` |
| `videoMeme.noteShown`, `voiceover.microphoneDenied` | One-time note and microphone-denied flags | `SettingsVideoMemeNotePreferences.kt:19`, `SettingsVoiceoverPreferences.kt:19` |

**The watermark reward is memory only.** One rewarded ad earns one watermark-free export; it is never saved in a draft or in settings and is lost when the process dies (`WatermarkReward.kt:7-9`).

### 6.3 Other preferences files

- `memix_language`, key `tag`: the app language on Android 12 and below (`LanguageOverride.kt:20-21,57`). On 13 and up the system keeps it (`AndroidAppLanguageSwitch`).
- `<package>_preferences`: the UMP form's saved answer (IAB TCF and GPP keys) (`AndroidAdsConsent.kt:166-167`).
- `memix_consent_debug`: debug and benchmark only (`ConsentDebug.kt:49`).
- Firebase, Google Ads and UMP keep their own files (**SDK behaviour**).

### 6.4 Files (`files/`)

`media/<project id>/` copies of imported photos, videos and voiceovers, freeze-frame pictures and thumbnails (`MediaPaths.kt:16,27`); `sounds/` downloaded library sounds (`SoundDownloads.kt:76`); `mysounds/` imported sounds (`MySound.kt:46`); `stickers/` (`StickerStore.kt:17`); `stickerpacks/` WhatsApp packs (`StickerPackStore.kt:12`); `templates/` downloaded template files (`TemplateAssets.kt:46`); `cache/memix-picks` clips from the camera that aren't in a draft yet, deleted after a day (L-64); `starter-sounds` the bundled pack written out (`BundledSoundLibrary.kt:120`).

### 6.5 Cache (`cache/` and the temporary directory; the system may clear it)

`cutout/` the person mask cache, per source frame (`SegmentationEngineModule.android.kt:22`, `CutOutCacheLayout.kt:12`); `template-previews/` 100 MB (`Media3TemplatePreviewPlayer.kt:44-48`); `template-posters` 64 MB (`MemixImageLoader.kt:14,17`); `photo-copies` and `photo-exports` (`AndroidPhotoRenderer.kt:121-122`); `transition-holds` (`HeldFrames.kt:96`); reversed clips and waveform caches (`AudioPeaksReader.kt:166-182`).

### 6.6 Backups

`android:allowBackup` is not set, so it keeps the Android default (on), with `dataExtractionRules` (M:105) and `fullBackupContent` (M:107). Only `files/media`, `files/sounds` and `files/mysounds` are excluded from cloud backup (`data_extraction_rules.xml:13-15`, `backup_rules.xml:5-7`). Everything else in 6.1 to 6.3 is eligible for the user's Google cloud backup and device-to-device transfer: the database (drafts, with captions and names), the settings (region, switch, counters), and the consent answer. The comment in the file says the exclusion is about the 25 MB quota, not about privacy (`data_extraction_rules.xml:2-11`).

---

## 7. Region and language

- **Region.** The phone's region setting (`systemLocale(context).country`) is read only as a suggestion for the Region sheet (`PlatformServices.android.kt:77-83`). The confirmed region is stored (`region.code`) and is what every screen reads (`CLAUDE.md`, "Region and language").
- **Language.** The app language is the system's per-app language (Android 13+ `LocaleManager`) or the stored tag on 12 and below (6.3).
- **Where they are sent:**
  - **Analytics params:** `onboarding_complete` and `region_change` carry `language` and `region` (`Analytics.kt:129-138`). The code sends the region and language the user ended with, not the phone's (`ConfirmRegionUseCase.kt:22-30`). `analytics-audit.md:56` records them as coarse settings.
  - **Supabase:** the region tag (a country code or `global`) is a filter in the sound, trending and template reads (2.5).
  - Not part of the `reports` row.
- Analytics and Firebase also infer country and language from the device and IP (**SDK behaviour**).

---

## 8. Children and age

Facts only:
- Target audience is 16 and older (owner, 31 Dec 2026; `docs/PRD.md`, Monetization and the store table; STATUS P5-08 is the closed-test step, `docs/pm/STATUS.md:76`).
- The app asks for the year of birth before the first reaction, comment or post in the hub (L-73) and before signing in (L-76). The year stays on the phone; nobody checks it. There is no age question for the rest of the app.
- Accounts exist only for posting to the hub and sharing a template (L-76), both off in the first release. Google's sign-in tells no age.
- Ads are served with `AdRequest.Builder().build()` and no child-directed or under-age tag on the ad request (`AndroidAds.kt:69,147`). The only age setting in code is `setTagForUnderAgeOfConsent(false)` on the consent request (`AndroidAdsConsent.kt:133`).
- Crash reports, Remote Config and the ad SDK run for every user regardless of age.

---

## 9. Deleting data and resetting consent

Without posting and sharing there is no account and nothing on a Memix server to delete except sound reports. **With them (L-76):** About → Your account → Delete account removes the Google account's name, address and picture, the username and photo (L-77), the memes it posted, the comments under that username and the templates that wait; what stays is in `docs/runbooks/sign-in.md`.

| What | How |
| --- | --- |
| Drafts, media copies, downloaded sounds, caches, settings, region, counters | Uninstall the app, or Android Settings, Apps, Memix, Storage, Clear storage. A single draft: delete it from the Drafts list (undo window then removal; `DeleteDraftUseCase` per `CLAUDE.md`). The app also deletes unsaved media at next start (`LeftoverMediaCleaner`) |
| Exported videos and pictures | They are in the user's gallery (`Movies/Memix`, the pictures album). Memix does not delete them; the user deletes them in the gallery (3.3) |
| Cloud backup copy | Google account backup, outside the app (6.6) |
| Analytics events already sent | No in-app deletion; the app has no user ID to request one with. Turning the switch off or answering the form stops new events (2.1). Firebase's own reset of the app instance ID happens on uninstall or clear-data (**SDK behaviour**) |
| Reports already filed | Cannot be read or removed from the app (insert-only, `20261111120000_api_role_grants.sql:4-13`); the server holds them with no user link |
| Consent answer | About, "Privacy choices" reopens Google's form (`AboutSheet.kt:112-118`, `ConsentGate.kt:89-109`). Shown only where Google says it is required (EEA, UK, Switzerland, some US states) or while the region is unknown (`ConsentState.kt:41-46`). Elsewhere the About sheet shows the "Share usage statistics" switch instead (`ConsentUseCases.kt:42-46`). Clear-data also removes the stored answer |
| Advertising ID | A system setting (Android Settings, Privacy, Ads); Memix has no control over it |

---

## 10. Gaps and risks a policy has to deal with

Facts from code and manifests. "Not run" marks anything I could not execute.

1. **Free-text report notes are uploaded and stored.** Up to 480 characters of what the user typed are in `reports.reason` (2.5), with no identifier, but the user may write personal details in it. The Report pane's strings (`feature/sounds/src/commonMain/composeResources/values/strings.xml:86-102`) say only "Details (optional)" and "We can't reply, but the team reads every report."; there is no line telling the user not to include personal details. The note is also not covered by "Share usage statistics" or by any consent.
2. **Sound search text is sent to Supabase** (2.5), tied to a region tag and the network address of the request. It is not in the analytics events.
3. **Remote Config and Crashlytics are not gated by consent or the switch** (2.2, 2.3). In the EEA this means the Firebase installation ID is created and Crashlytics data sent before the user has answered Google's form. Whether Crashlytics needs consent in the EEA is a legal call for the PM and owner; the code does nothing to hold it back.
4. **The About sheet shows the switch or "Privacy choices", not both** (`ConsentUseCases.kt:45`). Where "Privacy choices" shows (consent regions) the user cannot reach the switch, but the stored value still applies (default on). Reverse: where the switch shows, there is no form.
5. **Possible gap in US states (from reading the code, not run).** Where the form leaves only GPP keys, `analyticsCollectionAllowed` returns true when those keys exist and the switch is on (`UsageStatistics.kt:31`: `state.tcf?.let { ... } ?: state.usPrivacyMessage`). It does not read the GPP string's opt-out values, and the switch is hidden when the SDK asks for "Privacy choices". So I could not find a path where a US-state opt-out turns analytics off. Owner decision 3A is cited in the code comment (`UsageStatistics.kt:19`); check it covers this case, or whether the ad SDK's own handling of the GPP string is the whole opt-out for ads. QA should try it with `--es memix.consentGeography regulated_us`.
6. **Advertising ID is declared and used by the ad SDK** (M:86-89). The manifest also holds the Android AdServices permissions for ad id, attribution and Topics, which a reader of the permission list may not expect. `google_analytics_adid_collection_enabled=false` only stops Firebase Analytics from using the ad ID, not AdMob.
7. **Outside the consent regions ads start at launch with no form and no choice** (`ConsentGate.kt:162-165`, `AndroidAdsConsent.kt:153`); the switch does not affect them. The AdMob console's own privacy messages are the controls there (`docs/pm/STATUS.md:110`).
8. **Ads are requested with default settings.** No child-directed tag, no content rating cap, no test devices (2.4), and the app has no age gate (8). The Play "contains ads" and target-audience answers must match this.
9. **Cloud backup carries the drafts.** Projects and their JSON (captions, names) are in the user's Google backup (6.6), a point the policy may want to name.
10. **Exported media is in shared storage.** After export, other apps with media access can read the videos and photos (3.3).
11. **WhatsApp content provider is exported** (M:221-226), readable only with WhatsApp's permission.
12. **Crash breadcrumbs include file names and an id of an unreadable draft** (2.2); no typed text or paths were found, but exception messages (`recordException`) are whatever the throwing library wrote. Not run.
13. **Release ad ids not checked.** The merged manifest I read holds Google's test ids because of `-Pmemix.adsConfig=none`. The Data safety answers should be made against the real build.
14. **No privacy policy URL yet in the build.** The manifest value is empty (M:180); the About row stays hidden until Remote Config `privacy_policy_url` has a value (`docs/pm/STATUS.md:110`, `docs/CREDENTIALS.md`).
15. **ML Kit and the ad SDK send their own diagnostics** (2.9, 2.4) that the code cannot show. The Data safety form needs Google's own SDK disclosures for Firebase Analytics, Crashlytics, Remote Config, Google Mobile Ads, UMP and ML Kit; I did not have access to those pages (developers.google.com and firebase.google.com are not in this session's allowed domains).

---

## 11. Data types for the Data safety form (draft map, PM to verify against Google's SDK pages)

| Play data type | Collected by | Shared with | Purpose | Optional or gated |
| --- | --- | --- | --- | --- |
| Device or other IDs (advertising ID, Firebase installation ID, app instance ID) | AdMob; Firebase | Google | Advertising, analytics, app functionality, fraud prevention (**SDK behaviour**) | Ads gated by UMP in consent regions; FID not gated |
| App interactions (the events in 2.1.2) | Firebase Analytics | Google | Analytics | Gated by consent and the switch |
| Crash logs, diagnostics | Crashlytics | Google | App stability | Not gated |
| Approximate location (country, from IP / region setting) | Firebase, AdMob, Supabase (IP) | Google; Supabase | Analytics, ads | Not separately gated (**SDK behaviour**) |
| Other user-generated content (report note) | Memix to Supabase | Supabase (the developer's processor) | Content moderation | Optional; user types it |
| Search history (sound, template and sticker search text) | Memix to Supabase | Supabase | App functionality | Not optional when searching online |
| Search history (GIF search text, L-34, only while the tab is switched on) | Memix to KLIPY | KLIPY, under its own policy | App functionality | Not optional when searching GIFs |
| Audio: other audio, or a voice recording (a sound shared with the community, L-22) | Memix to Supabase | Everyone who uses Memix, once approved | App functionality | Optional; the user sends it |
| Photos (the small square picture of a shared sound, when it is a photo; the picture of a shared photo template, L-27; a shared sticker, L-33) | Memix to Supabase | Everyone who uses Memix, once approved | App functionality | Optional |
| Photos, videos with their sound, and words of a meme posted to the hub (L-73, L-75), written comments (L-74), and reactions and reports, tied to a random number (a user id in the stores' words) | Memix to Supabase | Everyone who uses Memix, once approved; reactions only as a number | App functionality | Optional; the user can delete all of it in the app |
| Other photos, videos and audio | Not collected (stay on device) | n/a | n/a | n/a |

---

## 12. iOS addendum (P7-10a, 22 Dec 2026)

Written from the iOS code at head `2889113`, `iosApp/iosApp/PrivacyInfo.xcprivacy`, `docs/qa/phase-7/owner-checklist-P7-08.md` and `docs/qa/phase-7/handoff-P7-08a2.md`. Nothing ran on a phone, so what an SDK sends is **SDK behaviour** (unverified; Google's and Apple's pages can't be read from the cloud session). Sections 1 to 11 are Android; the shared Kotlin code, the catalog calls (3.1), "no user media is uploaded" (3.2) and the consent rules are the same on iOS. The Apple answers are in `docs/pm/policy/app-store-forms.md`.

### 12.1 SDKs on iOS (Swift Package Manager)

Firebase 13.3.0 (Analytics through `FirebaseAnalyticsCore`, which carries no IDFA library; Crashlytics; Remote Config), Google Mobile Ads 13.13.0 and User Messaging Platform 3.1.0. Collection is off by default and follows the shared consent rules; Crashlytics and Remote Config are always on, as on Android (owner flag F2 applies equally). ML Kit does not exist on iOS: photo cut-outs and video people cut-outs use Apple's Vision, on the phone, and nothing is sent to Google (the policy sentence about ML Kit and Google Play services is Android only).

### 12.2 Permissions (Info.plist purpose strings, five languages)

| Key | Asked when | Notes |
| --- | --- | --- |
| `NSPhotoLibraryAddUsageDescription` | At the first export, add-only | No photo-read key: the picker (PHPicker) runs out of process |
| `NSMicrophoneUsageDescription` | First tap on Record (voiceover), or when the camera screen opens (L-64) | |
| `NSCameraUsageDescription` | When the camera screen opens (L-64) | Clips stay on the phone |
| `NSSpeechRecognitionUsageDescription` | First Write captions (L-56) | Always on the device; the microphone isn't used |
| `NSUserTrackingUsageDescription` | Once, after the Region sheet (decision 4A) | Reviewed in P7-10a; no pre-prompt screen |
| Notifications | Once, at the first export | Not a plist key |

No location or contacts permission.

### 12.3 Identifiers on iOS

| Identifier | Who creates it | Where it goes | Source |
| --- | --- | --- | --- |
| **IDFA** (advertising identifier) | iOS, only after the person allows tracking | Read by Google Mobile Ads for ads; **not read at all when the person declines**. Firebase Analytics does not use it (`FirebaseAnalyticsCore`, no IDFA library) | `PrivacyInfo.xcprivacy` (`NSPrivacyTracking` true); handoff P7-08a2. **SDK behaviour** |
| **IDFV** (vendor identifier) | iOS | Firebase Analytics collects it by default (unverified); follows analytics consent | Checklist section 5. **SDK behaviour** |
| **Firebase installation id** | Firebase Installations | Remote Config, Crashlytics and Analytics; created at the first fetch, before any consent answer, as on Android (5) | **SDK behaviour** |
| **App instance id** | Firebase Analytics | Analytics only | **SDK behaviour** |
| Created by Memix itself | none that leaves the phone | Local ids only, as on Android | |

No account, e-mail, phone number or name exists on iOS: signing in isn't offered there yet (L-76).

### 12.4 Required-reason APIs (the app's own code, `PrivacyInfo.xcprivacy`)

| API category | Reason code | Used for |
| --- | --- | --- |
| UserDefaults | CA92.1 | Settings and consent keys (multiplatform-settings) |
| File timestamp | C617.1 | Cache ordering by last use |
| System boot time | 35F9.1 | The monotonic clock (system uptime) |
| Disk space | E174.1 | Free-space check before a copy or an export |

The Firebase, Google Mobile Ads and UMP packages ship their own manifests. `NSPrivacyTrackingDomains` is empty on purpose (owner check before submission).

### 12.5 What stays on the iPhone, and backup

App files are under Application Support; `media`, `sounds` and `mysounds` are excluded from iCloud backup (`isExcludedFromBackup`, P7-08a1); exports and holds are in Caches (the system may clear it). No Memix data is uploaded to iCloud by the app.

### 12.6 Data types for the App Privacy label

See `docs/pm/policy/app-store-forms.md` section 2.2. The seven mismatches between the manifest, the owner checklist and the Android form (M1 to M7) are listed in its section 1.
