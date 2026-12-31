# App Store answer sheets (P7-10a)

PM draft, 22 Dec 2026, for the owner to enter in App Store Connect (P7-10b). Mirrors `docs/pm/policy/play-forms.md` and uses the same sources: `docs/pm/data-inventory.md` (Android sections and the iOS addendum, section 12) and `docs/pm/policy/privacy-policy.md`. Every answer must stay true to the policy; if one changes, change the other in the same commit. Also read together with `iosApp/iosApp/PrivacyInfo.xcprivacy` and section 5 of `docs/qa/phase-7/owner-checklist-P7-08.md`.

**Marks.** "(unverified)" = what a Google SDK does on its own; Google's data-disclosure pages and Apple's help pages could not be read from the cloud session. Read them on the Mac before submitting. "Judgment" = an honest reading of Apple's definitions for the owner to confirm. **Conservative rule, as on Android:** when unsure, declare more.

## First release: which answers to send

As on Android (`play-forms.md`, "First release"; owner, 30 Dec 2026): community sharing off, the meme hub closed, the picture search hidden, no strong swearing in our own sounds. For that build: **Audio data** and **Photos or videos** are not collected; **Other user content** is only the optional note on a sound report; **profanity or crude humor** is infrequent or mild; **user-generated content shared in the app** is No; the meme hub section is left out. Before any of it is switched on, send the answers again first.

---

## 1. Consistency check: manifest, owner checklist and these answers

Written after reading `PrivacyInfo.xcprivacy` (22 Dec head) and checklist section 5. The label below is the target. **The files below are not mine to edit; the changes needed are listed so the main session can apply them.**

| # | Where | What disagrees | Change needed |
| --- | --- | --- | --- |
| M1 | `PrivacyInfo.xcprivacy`, Device ID | Purposes are Third-party advertising and Analytics. The Firebase installation id also serves Remote Config and Crashlytics (app functionality), and the Android form declares App functionality for it | Add `NSPrivacyCollectedDataTypePurposeAppFunctionality` |
| M2 | `PrivacyInfo.xcprivacy`, Product interaction | Purposes are Analytics and App functionality. The checklist and the Android form include ad-interaction data from AdMob, which is Third-party advertising | Add `NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising` (tracking stays false, judgment) |
| M3 | `PrivacyInfo.xcprivacy`, Crash data and Performance data | Purpose is App functionality only. Android declares crash logs and diagnostics for App functionality and Analytics | Add `NSPrivacyCollectedDataTypePurposeAnalytics` to both |
| M4 | `PrivacyInfo.xcprivacy`, Coarse location | Purpose is Analytics only. The checklist says "answer as in the Android form", which is App functionality, Analytics and Advertising | Add App functionality and Third-party advertising |
| M5 | Manifest and checklist, Search history | Missing in both. The Android form declares in-app search history (the sound search text goes to the catalog database); Apple's type is Usage data, Search history | Add `NSPrivacyCollectedDataTypeSearchHistory`, not linked, not tracking, App functionality; add one bullet to checklist section 5 |
| M6 | Checklist, Device ID | Purposes listed as Third-party advertising for the tracking row, then "as listed" for the other rows. Apple shows one Device ID row | Say once: Device ID, used for tracking, purposes Third-party advertising, Analytics and App functionality (matches M1) |
| M7 | `iosApp/Info.plist` | No `ITSAppUsesNonExemptEncryption` key (section 5) | Add it as `false` |

Everything else agrees: `NSPrivacyTracking` true; tracking domains empty on purpose (owner check of Google's current guidance before submission, checklist step 5); Advertising data and Other user content rows; four required-reason APIs; nothing linked to a person.

---

## 2. App Privacy ("nutrition label")

### 2.1 Tracking

| Question | Answer | Why |
| --- | --- | --- |
| Do you or your third-party partners use data from this app to track users? | **Yes** | Google Mobile Ads reads the advertising identifier (IDFA) once the person allows tracking in the system prompt (policy section 2.2; addendum 12.3) |
| Data used to track | **Identifiers: Device ID** | The IDFA through Google Mobile Ads; nothing is used for tracking when the person declines |

### 2.2 Data collected (all "not linked to the user": on iPhone nobody can sign in yet (L-76), and there is no Memix user id)

| Apple category and type | Collected | Linked | Tracking | Purposes | Who and notes |
| --- | --- | --- | --- | --- | --- |
| **Identifiers: Device ID** | Yes | No | **Yes** | Third-party advertising, Analytics, App functionality | IDFA (after ATT), Firebase installation id and app instance id, IDFV (Firebase Analytics collects it by default; unverified). Addendum 12.3 |
| **Usage data: Product interaction** | Yes | No | No (judgment) | Analytics, App functionality, Third-party advertising | Firebase Analytics events (follow the consent choice); AdMob ad interactions (unverified) |
| **Usage data: Advertising data** | Yes | No | No (judgment) | Third-party advertising | AdMob (ads shown and interacted with; unverified) |
| **Usage data: Search history** | Yes | No | No | App functionality | The text of a sound or template search, sent to the catalog database when the person searches online; with GIF search switched on (L-34), also the words typed in the GIFs tab, sent to KLIPY. Optional. Not in analytics. As Android's "In-app search history" |
| **Diagnostics: Crash data** | Yes | No | No | App functionality, Analytics | Firebase Crashlytics, always on |
| **Diagnostics: Performance data** | Yes | No | No | App functionality, Analytics | Crashlytics sessions and device details (unverified) |
| **Location: Coarse location** | Yes | No | No | App functionality, Analytics, Third-party advertising | Google estimates it from the network address (unverified); the confirmed region (a country code) goes to the catalog and two analytics events. Memix has no location permission. Conservative, as Android |
| **User content: Other user content** | Yes | No | No | App functionality | The optional note (up to 480 characters) on a sound report; the name of a sound, sticker or template shared with the community, and the words of the template. No identifier |
| **User content: Audio data** | Yes | No | No | App functionality | Only a sound the person shares with the community (L-22). Optional |
| **User content: Photos or videos** | Yes | No | No | App functionality | Only the small square picture of a shared sound, when they picked a photo, and the picture of a photo meme they share as a template (L-27). Optional |

**Not collected:** any other photo, video or audio, contacts, name, email, phone number, precise location, purchases, health, financial info, browsing history. Memix never uploads the person's media, except a sound or a template they choose to share (policy sections 1 and 2.1). Third-party SDK data (Google) is covered by the rows above, not by extra rows.

**Judgment notes.** Apple defines "tracking" as linking data with third-party data for advertising or sharing it with data brokers. Only the IDFA path is declared as tracking; Firebase and AdMob usage and ad-interaction data are declared as collected but not tracking. If Apple's review disagrees, the safe correction is to set Product interaction and Advertising data to tracking (a longer label, no code change). Re-read Apple's current wording before submitting (unverified here).

### 2.3 Privacy policy and support URLs

Privacy policy URL: the same page as Android (`/privacy`, hosted per `docs/pm/policy/hosting-and-app-ads.md`; the new tracking paragraph is in policy section 3). Support URL: the same support page as Android. Marketing URL: optional, the site's home page.

---

## 3. Age rating

Apple's questionnaire (the 4+, 9+, 13+, 16+, 18+ scale; wording unverified, read it on the Mac).

| Question area | Answer | Reason |
| --- | --- | --- |
| Cartoon or fantasy violence, realistic violence, weapons | None | Catalog rules; memes are not violent content (owner to confirm against the loaded content, P6-09 refuse lists) |
| Sexual content or nudity | None | Intake refuses it (P6-09) |
| Profanity or crude humor | **Frequent or intense** once a swearing sound is in the catalog (owner, 27 Dec 2026: sounds may swear); **Infrequent or mild** until then | Same reading as Android's IARC answer (`play-forms.md`, F5) |
| Alcohol, tobacco, drugs | None | |
| Horror or fear themes | None | |
| Gambling and contests | None | No purchases, no loot boxes |
| Medical or health | None | |
| Unrestricted web access | **No** | The picture search (L-35) shows only Google's search pages, each search with SafeSearch on; every link to another site opens the system browser, and so do the links in Credits |
| User-generated content shared with other users in the app | **Yes** once Community is switched on (L-22, 27 Dec 2026) | A sound with a name and a picture, a sticker (L-33), or a meme as a template (L-27), approved by the owner before anyone sees it; no profiles, comments or messages. Apple's guideline 1.2 (user-generated content) applies: filter, report, contact address. See `play-forms.md`, F9 |
| Messaging or chat | **No** | A sound report goes only to the team |
| Contains ads | **Yes** | Interstitial after an export, optional rewarded ad, no banners, none in editors or during export |
| Made for Kids | **No** | Not designed for children; 16 and older (owner, 31 Dec 2026) |

Expected result: a 9+ to 13+ category from crude humor, higher with strong swearing in sounds (judgment); Apple computes the final one. Memix is for 16 and older (owner, 31 Dec 2026): Apple's scale has a 16+; when the answers give less, look in App Store Connect whether a higher one can be chosen (not verified). Ads stay at Teen at most, as on Android.

---

## 4. Export compliance (encryption)

The app uses encryption only through the operating system and the Google SDKs for HTTPS/TLS (Supabase and the media host over `https`, Google services over TLS). It implements no proprietary or non-standard cryptography and no other encryption of its own (no encrypted storage, no VPN, no messaging).

| Question | Answer |
| --- | --- |
| Does the app use encryption? | Yes, standard HTTPS only |
| Is it exempt (only encryption in Apple's operating system, or standard protocols like HTTPS)? | **Yes** |
| `ITSAppUsesNonExemptEncryption` | **NO** (`false`), so TestFlight and App Store Connect stop asking at every upload. See M7 |
| Documentation upload, French declaration | Not needed for exempt encryption (unverified: confirm in App Store Connect's flow) |

---

## 5. Review notes (paste into "App Review Information")

> Memix is a meme maker with a video editor and a photo editor, a library of licensed meme sounds, and meme templates. Everything is edited and exported on the device.
>
> **No sign-in.** There are no accounts and no login; no demo account is needed. All features work on first launch.
>
> **First launch.** In the EEA, UK and Switzerland, Google's consent form (UMP) appears first. Then a Region sheet asks for a country (any choice continues). Then, about one second later, the system App Tracking Transparency prompt appears once. Any answer, including "Ask App Not to Track", continues into the app and nothing changes in the product. Memix shows no custom screen before the prompt and never asks again; the About sheet has an "Ad tracking" row that opens iOS Settings.
>
> **Ads.** Ads appear only after consent. One interstitial may show after an export (never after the first export, at most one in three). An optional rewarded ad removes the watermark for one export. There are no banners and no ads inside the editors or during an export.
>
> **Photos.** Picking media uses the system photo picker, so no photo-library read permission is requested. Exports are saved with add-only access, asked at the first export; if it is refused, the finished file stays in the app and the screen offers Settings and Share.
>
> **Camera.** Used only on the camera screen (video editor, Camera; or Create, Record with the camera), asked when it opens. Clips stay on the device.
>
> **Microphone.** Used only while recording a voiceover or a clip, asked at the first tap on Record or when the camera screen opens.
>
> **Speech recognition.** Used only when the user taps Write captions, to write down what is said in their own video. On the device only (`requiresOnDeviceRecognition`).
>
> **Translation.** Used only when the user taps Translate, for the captions of their own video, with Apple's Translation framework, on the device.
>
> **Notifications.** Asked once, at the first export, to report progress if the app is in the background.
>
> **Uploads.** The person's photos, videos and audio never leave the device, with three exceptions: they can offer a short sound, with a name and a picture, to the Community list, a sticker of their own (a picture or an animation, with a name), and a photo meme as a template (its picture without the words; of a video meme only the timing, words and effects are sent). We check each one before anyone else can see it, every sound, sticker and template can be reported in the app, and the sender confirms first that they may share it. The app downloads the sound and template catalog (and posters) from our servers. The only text sent from the person is an optional sound, sticker or template search, an optional note on a sound report and the name of a sound, sticker or template they share, with its words.
>
> **Content.** The catalog's sounds, templates and stickers each have a recorded license (source, license type, proof, credit); a sound can be reported in the app ("Report this sound"), one that another person shared can also be hidden ("Hide this sound"), and the support page has our contact address. Credits and licenses are in the app (About, Credits).
>
> **To test without special content:** create a video project from the gallery, add a sound from Trending, export, and see the result screen; create a photo meme and save it.

Check before submitting: the catalog must hold content on review day (an empty catalog could look unfinished; owner flag from P3-12b and P4-15b). WhatsApp sticker packs are built but gated off in the first build (`WHATSAPP_PACKS_PASSED_TEST` is false); do not mention or demo them in the notes until the gate is flipped after the owner's test. **App Review risk to decide before submitting:** if the build still opens Photos through the undocumented `photos-redirect://` link (P7-08a1), mention it or remove it; Apple does not document that scheme.

---

## 6. Listing copy (reused from P6-03a; **waits on P5-06b**)

Sources: English `docs/ux/localization/store-listing-en.md`; id, es, pt, hi drafts `docs/ux/localization/store-listing-drafts.md`; screenshots `docs/ux/store/screenshot-plan.md` (the designer is adapting it for iPhone sizes; not edited here). The final translated text waits for the native reviewers (P5-06b), as on Android.

| App Store field | Limit | Source and change from Play |
| --- | --- | --- |
| Name | 30 | `Memix: Meme Video & Photo` (25) |
| Subtitle | 30 | `Meme editor with meme sounds` (28, from the PRD; the Play short description is 80 and cannot be reused) |
| Promotional text | 170 | New, one line from the first paragraph of the full description; can be changed without a new review |
| Description | 4,000 | The Play full description with: no "Play" or Android-only wording (for example the Android share sheet); the **WhatsApp sticker pack lines removed until the packs gate is flipped**; no claim beyond what iOS has built |
| Keywords | 100 | New: comma-separated, no spaces, not repeating the name; draft later from the Play tags and the five markets |
| What's new | 4,000 | One line for 1.0 |
| Support URL, privacy URL | | Section 2.3 |
| Age rating, category | | Section 3; category Photo and Video (judgment; Entertainment is the alternative) |

Re-read every line against the QA-passed iOS build and what the catalog holds that day, as the Play listing rule says. iPhone screenshots: 6.9-inch and 6.5-inch sets (sizes unverified; the designer confirms). The app icon is the P6-08 icon, 1024 x 1024 with no transparency.

---

## 7. Owner flags and open points

**A1. Apply M1 to M7** (manifest, checklist, Info.plist) before TestFlight, so the label, the manifest and the Android form say the same thing. *Recommendation: yes; it is a few lines, and a mismatch is the likeliest cause of a privacy rejection.*
**A2. `NSPrivacyTrackingDomains` stays empty** (decision log, 22 Dec). Re-check Google's guidance before submission.
**A3. Tracking definition (judgment).** Section 2.2 declares only the IDFA path as tracking.
**A4. `photos-redirect://`** (section 5 note).
**A5. Content on review day** (section 5 note).
**A6. Age rating answers** need Apple's current questionnaire read on the Mac.

## The meme hub (L-73 to L-75, 30 Dec 2026): what changes when it opens

It ships switched off. **Before the first country is opened**, send these answers and publish the new privacy policy:

- **Photos and videos:** also a photo or video meme the person posts, with the sound of the video, and a photo without its words. Optional, for app functionality.
- **Other user content:** also the words on that meme, comments the person writes, reactions and reports.
- **User or account ID:** Yes. A random number made by the phone, so the person can see and delete their posts. Linked to those posts, not to a name. Not for tracking.
- **Data deletion:** in the app: About, My memes on Memix, "Delete everything I posted".
- **People share content with each other in the app:** Yes: photo and video memes and written comments, checked by us first, and ready-made replies and reactions, which show at once. No private messages, profiles or followers.
- **Safety for user content:** a statement to agree to, a check before publishing, no links, addresses or phone numbers in comments, Report with six reasons, Hide, Block this person, a contact address. Three refused posts stop a person for 30 days.
- **Username and photo (L-77):** a signed-in person is seen by the username and photo they chose, checked by us first; they can be reported, and the person blocked. On iPhone only once signing in works there.
- **Age:** looking is for everyone 16 and older; reacting, commenting and posting ask for the year of birth and open in the year the person turns 17.
