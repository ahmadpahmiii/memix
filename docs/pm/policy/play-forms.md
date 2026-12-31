# Play Console answer sheets (P6-05a)

PM draft, 16 Dec 2026, for the owner to enter in Play Console (P6-05b). Sources: `docs/pm/data-inventory.md` (head 0291e26; sections cited as §) and `docs/pm/policy/privacy-policy.md` (the "policy"). Every answer below must stay true to the policy; if one changes, change the other in the same commit.

**Marks.** "(unverified)" = an answer about what a Google SDK does on its own, which needs Google's data-disclosure pages for Firebase Analytics, Crashlytics, Remote Config, Google Mobile Ads, UMP and ML Kit; those pages can't be read from the cloud session. Read them on the Mac before submitting and correct the answer if Google's page says otherwise. "Judgment" = an honest reading of Play's definitions that the owner should confirm (Play's help pages could not be read here either).

**Conservative rule used throughout:** when unsure, declare more, not less. Over-declaring costs a slightly longer label; under-declaring can get the app removed.

## First release: which answers to send

The owner decided on 30 Dec 2026 (`docs/pm/decision-log.md`) that community sharing is off, the meme hub is closed, the picture search is hidden, and our own sounds have no strong swearing. **For that build, send the sheet below with these answers instead.** They are true only while all of that holds; before any of it changes, send the forms again first.

| Question | First release | Below |
| --- | --- | --- |
| Photos and videos: Photos | **No**: nothing with a picture can be sent | 1.2 |
| Audio: voice or sound recordings, other audio | **No**: no sound can be sent | 1.2 |
| Language: profanity | **No**; crude humor stays "Yes, mild" | 2 |
| User-generated content shared with other users in the app | **No** | 2, F9 |
| Unrestricted internet or web browser | **No**, and the picture search isn't there | 2, F11 |
| The meme hub | Not in this build; leave its section out | Last section |
| Account creation, personal info, a deletion page | **None, No, not required**: the sign-in (L-76) stands only in front of posting a meme and sharing a template, and both are off | 1.1, F12 |

The optional note on a sound report still goes to us, so that answer stays as it is.

---

## 1. Data safety

### 1.1 Overview questions

| Question | Answer | Why |
| --- | --- | --- |
| Does your app collect or share any of the required user data types? | **Yes** | Firebase, AdMob and the catalog database receive data (§3.1) |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | Catalog, downloads and posters use `https` (the media base URL and Supabase URL are `https`); Google SDKs use TLS (unverified) |
| Do you provide a way for users to request that their data is deleted? | **No** while posting and sharing are off (judgment); **Yes** once either is on (L-76, F12) | Without them no accounts and no identifier we can look up (§9). On-phone data is deleted by uninstalling or clearing storage, which Play doesn't count as a deletion request. The policy offers a best-effort route for a report note; claiming "Yes" would over-promise |
| Account creation | **None** while posting and sharing are off. Once either is on: **OAuth** (Sign in with Google), with the address of the support page's "Delete your account" as the deletion URL | L-76, F12 |
| Committed to Play Families Policy | Not applicable (not designed for children; section 3) | |
| Independent security review | No | |

### 1.2 Data types: collected or shared

"Collected" = sent off the phone (to us or to a service provider). "Shared" = given to a third party for its own use; a service provider processing for us is not sharing. Processing on the phone only is neither.

| Play data type | Collected | Shared | Who | Purposes | Optional? | Ephemeral? | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **Location: Approximate location** | **Yes** | **Yes** (unverified) | Google (Analytics, AdMob) estimates it from the network address (unverified); the confirmed region (a country code) goes to the catalog database and in two analytics events | App functionality, Analytics, Advertising or marketing | No (ads and the catalog always see the network address) | No | Policy §2.1, §2.2 "Approximate location". Memix has no location permission (§4) |
| Location: Precise location | No | No | | | | | No permission |
| Personal info (name, email, user IDs, address, phone, other) | No while posting and sharing are off. **Yes** once either is on: name, email address, user IDs | No | Our database (Supabase), from the Google account somebody signs in with | App functionality; Account management; Fraud prevention, security and compliance | **Yes**: only to post a meme or share a template | No | L-76. Policy §2.1 "Signing in with Google" |
| Financial info | No | No | | | | | No purchases |
| Health and fitness | No | No | | | | | |
| Messages (emails, SMS, other in-app messages) | No | No | | | | | Judgment: a sound report is not a message to another user; declared as user-generated content below |
| **Photos and videos: Photos** | **Yes** (L-22) | No (judgment: the user shows it to others by their own action) | Catalog database: the small square picture of a sound the user shares with the community, only when they picked a photo; the picture of a photo meme the user shares as a template (L-27); a sticker the user shares (L-33) | App functionality | **Yes** | No | Policy §2.1 "Sharing a sound" |
| Photos and videos: Videos | **No** | **No** | | | | | Recorded (L-64), edited, exported and segmented on the phone (§3.2, §2.9); exports go to the user's gallery by the user's action, not to us |
| **Audio: voice or sound recordings, other audio** | **Yes** (L-22) | No (judgment, as above) | Catalog database: a sound the user shares with the community | App functionality | **Yes** | No | Policy §2.1. Every other voiceover and imported sound stays on the phone (§3.2), also while Auto captions listens to it (L-56) |
| Audio: music | No | No | | | | | The sharing statement refuses songs |
| Files and docs | No | No | | | | | |
| Calendar, Contacts | No | No | | | | | |
| **App activity: App interactions** | **Yes** | **Yes** (unverified, AdMob) | Firebase Analytics (events §2.1.2); AdMob ad interactions (unverified) | Analytics; Advertising or marketing (AdMob) | **No** (judgment: analytics can be turned off, but ad-interaction data can't be outside the consent regions, and Play takes one answer per type) | No | Policy §2.2, §3 |
| **App activity: In-app search history** | **Yes** | No | Catalog database (Supabase, our service provider) | App functionality | **Yes** (judgment: sent only when the user chooses to search online) | No (the provider's request logs may keep it; unverified) | Policy §2.1 "Searching for sounds and templates"; not in analytics |
| App activity: Installed apps | No | No | | | | | The share row checks six named apps on the phone and sends nothing (§3.3) |
| **App activity: Other user-generated content** | **Yes** | No | Catalog database (the sound report note, up to 480 characters; the name of a shared sound or template, up to 60; the words of a shared template) | App functionality (judgment: content review of the catalog; Play has no "moderation" purpose) | **Yes** (the note is optional, and reporting is optional) | No | Policy §2.1 "Reporting a sound". No identifier in the row (§2.5) |
| App activity: Other actions | No | No | | | | | Covered by App interactions |
| Web browsing history | No | No | | | | | The picture search (L-35) is Google's own page; Memix neither records nor receives what is opened there |
| **App info and performance: Crash logs** | **Yes** | No (unverified: Google as service provider) | Firebase Crashlytics | App functionality; Analytics | **No** (crash reports always on, policy §2.2) | No | Runs before the consent answer in the EEA (owner flag F2) |
| **App info and performance: Diagnostics** | **Yes** | No (unverified) | Crashlytics (device model, versions, sessions); ML Kit performance and usage metrics (unverified) | App functionality; Analytics | **No** | No | Policy §2.2 |
| App info and performance: Other app performance data | No (unverified: confirm Firebase Sessions is covered by Diagnostics) | No | | | | | |
| **Device or other IDs** | **Yes** | **Yes** (unverified, AdMob) | Firebase installation ID (Remote Config, Crashlytics, Analytics); app instance ID (Analytics); advertising ID and App Set ID (AdMob) (§5) | App functionality (Remote Config, Crashlytics); Analytics; Advertising or marketing; Fraud prevention, security and compliance (unverified, AdMob) | **No** (the installation ID is created at every start) | No | Policy §2.2; owner flag F2 |

### 1.3 What the store label will roughly say (check against Play's preview)

- **Data shared with third parties:** approximate location, app interactions, device or other IDs (all through Google's ad SDK; unverified).
- **Data collected:** approximate location, photos and audio (only a sound or a template the user shares), app activity (app interactions, in-app search history, other user-generated content), app info and performance (crash logs, diagnostics), device or other IDs.
- **Security practices:** data is encrypted in transit; you can't request that data be deleted.

---

## 2. Content rating (IARC questionnaire)

Category: **Entertainment** (judgment; the other close fit is "Photo and video" if offered).

| Question area | Answer | Reason |
| --- | --- | --- |
| Violence | No | Catalog rules; templates and stickers are meme formats, not violent content (owner to confirm against P4-15b and P3-12b content) |
| Sexuality, nudity | No | Same; the intake must refuse such items (owner flag F5) |
| Language: crude humor | **Yes, mild** | Meme sounds and templates are comedy and can include crude jokes |
| Language: profanity | **Yes, strong** (owner, 27 Dec 2026: sounds may swear; F5). "No" is true only while no swearing sound is in the catalog | Templates and stickers still refuse strong profanity |
| Controlled substances (drugs, alcohol, tobacco) | No (owner to confirm against the content) | |
| Gambling, simulated gambling | No | No gambling, no loot boxes, no purchases |
| Fear, horror | No | |
| User-generated content shared with other users **in the app** | **Yes** once Community is switched on (L-22) | Users can offer a sound with a name and a picture, a sticker (L-33), or a meme as a template (L-27); the owner approves each one before anyone sees it. No profiles, comments or messages. Owner flag F9 |
| Users can interact or communicate with each other | **No** | No chat, comments or profiles; a sound report goes only to the team |
| Shares the user's location with other users | No | |
| Digital purchases | No | Ads only |
| Unrestricted internet or web browser | No | The picture search (L-35) shows only Google's search pages with SafeSearch on; every other site opens in the system browser (F11) |
| Contains ads | (asked in the ads declaration, section 4) | |

Expected result: with strong swearing answered "Yes", probably a mature rating in many regions (for example PEGI 16 or ESRB Mature 17+; judgment, not verified); without it, a low teen-type rating (ESRB Teen, PEGI 12). Final ratings come from IARC.

---

## 3. Target audience and content

| Question | Answer | Notes |
| --- | --- | --- |
| Target age groups | **13 to 15, 16 to 17, 18 and over** (PRD: 13+) | Owner flags F1 and F5: decide again whether to keep 13 to 15 now that sounds may swear |
| Under 13 groups | Not selected | |
| Could the app unintentionally appeal to children? | **No** (judgment) | Meme humor for teens and adults; no cartoon mascots aimed at young children; the store listing (P6-03) must not use child-directed art |
| Is the store listing appealing to children | No | P6-03 checks the graphic and screenshots |
| Families policy | Not applicable (no under-13 group) | |

## 4. Ads declaration

| Question | Answer |
| --- | --- |
| Does your app contain ads? | **Yes** (interstitial after an export; optional rewarded ad for the watermark; no banners, no ads in the editors or during export) |

## 5. Advertising ID declaration

| Question | Answer |
| --- | --- |
| Does your app use advertising ID? | **Yes**: the Google Mobile Ads SDK adds the `AD_ID` permission (§4, M:86) |
| Purposes | **Advertising or marketing**; Fraud prevention, security and compliance (unverified, per Google's AdMob disclosure). Not Analytics: Firebase Analytics is told not to use the ad ID (`google_analytics_adid_collection_enabled=false`, §5) |

## 6. App access

| Question | Answer |
| --- | --- |
| Is all functionality available without special access? | **Yes** while posting and sharing are off: no login, no account, no subscription. Once either is on: **No**, posting a meme and sharing a template need a Google account; tell the reviewer so, and that any Google account works. Note for reviewers (optional field): "No login needed. Users in the EEA, UK and Switzerland first see Google's consent form; any answer continues into the app." |

## 7. Other declarations

| Form | Answer |
| --- | --- |
| Government app | No |
| News app | No |
| Financial features | No (none of the listed financial features) |
| Health apps | No |
| COVID-19 contact tracing and status | No |
| Data safety: data deletion URL | Not required while posting and sharing are off; then the support page (F12) |
| Foreground service declaration (Android 14+ types) | **Note:** the export service declares `dataSync` and `mediaProcessing` (§4). Play may ask for a short description and a video of the export notification; owner flag F7 |

---

## 8. Policy conflicts and open points for the owner

**F1. Keep ages 13 to 15 in the target audience?** *(Update 16 Dec: the maximum ad content rating is now Teen in code, P6-02a; the legal-check part stays open.)*
- *Problem:* the PRD says 13+. In some EEA countries the age of digital consent is 14 to 16, but Memix can't tell a user's age (no age gate) and tells Google's consent SDK that nobody is under that age (`setTagForUnderAgeOfConsent(false)`, §2.4). Ads are also requested with no maximum ad content rating (§2.4), so a 13-year-old can be served ads rated for adults.
- *Considerations:* 13 to 15 is a large part of a meme app's audience. Dropping it in Play doesn't stop younger teens from installing (Play targets marketing and review, not access). An age question at first launch adds a screen and friction, and an answer people can lie to. A maximum ad content rating is a one-line code change or an AdMob console setting and costs a little ad revenue.
- Built in WIP P6-02a review fixes (max ad content rating Teen in `AndroidAds`).
- **A (recommended):** keep 13+, and set the maximum ad content rating to Teen (in the AdMob console, or one `RequestConfiguration` line in code); ask the legal check (decision 2) whether the EEA under-16 consent age needs more.
- B: target 16+ only in Play and the PRD (simpler legal posture, smaller marketing audience; the app is still installable by younger users).
- C: add an age question at first launch and tag under-age users for consent and ads (most protective; a new screen and a small ticket).

**F2. Crashlytics and Remote Config run before the consent answer in the EEA, UK and Switzerland** (§10 item 3). The policy says so plainly and declares them as required. Already on decision 2 (legal check). Options if the check says no: hold Crashlytics until the answer (crashes before it are lost), or keep it with a legitimate-interest basis written in the policy.

**F3. "Users can request deletion" answered No (applied 17 Dec).** Honest, because nothing is linked to a person. If the owner prefers "Yes", the support address must actually handle requests, and the only thing we can find is a report note by date and sound.

**F4. Approximate location declared as collected and shared** (conservative; unverified for Google's side). The policy now says so (section 2.2 "Approximate location", added 16 Dec; the site must be rebuilt from the policy file). Confirm or remove after reading Google's disclosures.

**F5. Content rules behind the rating (applied 17 Dec: ticket P6-09).** There is no written rule in the intake about profanity, sexual content, drugs or violence in sounds, templates and stickers. The IARC answers above assume none beyond mild crude humor. Recommend one line in the content-intake rules (refuse sexual content, slurs and strong profanity; allow mild crude humor) before P4-15b and P3-12b load real content; otherwise answer profanity "Yes, mild".

*Update 27 Dec 2026 (owner, decision 1B): sounds may contain strong swearing; slurs and sexual content stay refused everywhere, and templates and stickers keep the full rule.* *Update 30 Dec 2026 (owner, decision 7A): not in the first release; our own sounds have no strong swearing either.*
- *Risk the owner should weigh before the first swearing sound goes live:* Play's Sexual Content and Profanity policy (support.google.com/googleplay/android-developer/answer/9878810, read through a search summary on 27 Dec 2026, not the page itself) says apps may not contain or promote profanity, and lists lewd or profane content "in the store listing or in-app" among common violations. So a swearing sound can get the app rejected or removed, not only rated higher. AdMob also restricts ads on content with a lot of profane language (support.google.com/admob/answer/10437795).
- *Before that sound goes live:* read both pages, redo this questionnaire and Apple's, and keep swearing out of the store listing and screenshots.
- *Easy way back:* a bleeped version of the sound, or `is_active = false` on its row; no app update is needed.

**F6. Sharing is outside the app.** Users can share memes they made, but only through other apps (Android's share sheet, WhatsApp sticker packs). IARC's "users share content" question was answered No on that reading. *Replaced 27 Dec 2026 by F9.*

**F7. Foreground service types. Resolved 16 Dec (P6-02a):** the export service keeps both types: `mediaProcessing` on Android 15 and newer, `dataSync` on Android 10 to 14, where `mediaProcessing` doesn't exist. Declare both in Play's foreground-service form with the wording in the manifest comment and TECHNICAL_DESIGN; Play may ask for a short video of the export notification (unverified).

**F8. Not covered by this sheet:** the `com.google.android.play:hsdp` shim that arrives with the ads SDK (§2.10, purpose unknown) and the Android AdServices permissions (Topics, attribution); both are Google's and should be covered by Google's AdMob disclosure (unverified).

**F9. Community sounds make Memix an app with user-generated content (L-22, owner, 27 Dec 2026).** The answers above are written for the feature switched on. **It is on since 30 Dec 2026** (owner; no store has the app yet), so the forms must be sent with these answers before the first release. *Changed 30 Dec 2026 (owner, decision 5A): it goes off again before the closed test build (P6-13), and these answers are needed only before it is switched back on.*
- *What Play asks of such an app* (User Generated Content policy, support.google.com/googleplay/android-developer/answer/9876937, the page itself, read 30 Dec 2026): users accept rules before they send something; the rules say what is objectionable and forbid it; the developer moderates, as is reasonable for the kind of content; and there is an in-app system for reporting and blocking "objectionable UGC and users". Apps with content anyone can see, "such as social networking apps and blogger apps", must let people report users and content, and block users. Blocking is also asked where one user can reach another (messages, tags, mentions), which Memix doesn't have. Sexual content that slips in is allowed only behind filters and an age check: approve none.
- *What Memix has:* the sharing statement with a switch before every send, approval of every sound before it shows, Report on every sound with a 72-hour target, "Hide this sound" next to it (L-71), and one switch that hides the whole tab. The rules are on the support page ("How do I share a sound with other people?").
- *Blocking: "Hide this" stands in for it (L-71, 30 Dec 2026).* Senders are anonymous, can't contact anyone, and nothing of theirs shows without approval, so there is nobody a user could block; the user can hide any sound, template or sticker another person shared on their phone instead (not Memix's own content or GIFs, which don't have the button). A reviewer may still ask to hide everything from one sender. For templates we now know which account sent which (L-76), so that could be built. Sounds and stickers still say nothing about their sender; if it is asked for those, the tab can be switched off while we decide.
- *What is left for the owner:* **before the first release**, add the sharing statement to the legal check (decision 2), publish the new privacy policy, and send the content-rating and Data safety forms with these answers; always: listen to every sound, look at every template and sticker.
- *Templates (L-27, same day):* everything above goes for them too: statement and switch, approval, Report and Hide on every template, their own two switches (`template_photo_community`, `template_video_community`). Send the forms once for all.
- *Stickers (L-33, same day):* the same again: statement and switch, approval, Report and Hide on every sticker (touch and hold), their own switch (`sticker_community`).

**F10. GIF search brings in content and a company of its own (L-34, 27 Dec 2026).** Only once `gif_search_key` is set (`docs/runbooks/gif-search.md`). Then, before the key is published: (1) Data safety → In-app search history → **Shared: Yes** (KLIPY gets the words typed in the GIFs tab, for app functionality; it isn't our service provider, it follows its own policy), and add KLIPY to Approximate location's "who" (the phone's country and network address); (2) content rating: the GIFs are chosen by a filter at its strictest step, not by us; answer the question about content from the internet accordingly, and keep the Report menu in mind for the questions about user content; (3) publish the policy with §2.3.
- *Easy way back:* switch the categories off. The app then shows no trace of the feature and the old answers are true again.

**F11. The picture search shows Google's page inside the app (L-35, 28 Dec 2026).**
- *Content rating:* the answer to "web browser" stays **No**, because only Google's search pages stay in the app (a fixed list) and a search without SafeSearch is opened again with it. The exact wording of IARC's question wasn't found on the web; **the owner reads it when filling in the form**, and if it also covers a search page inside an app, the answer is Yes. A new feature that changes an answer needs the questionnaire sent again (support.google.com/googleplay/android-developer/answer/188189).
- *Data safety:* Google's help says data collected in a web view needn't be declared when the person is browsing the open web, but must be when the app controls the page's code (answer/10787469). Google's page isn't ours, so nothing is added.
- *Copying from other services:* only pictures the person opened, one at a time, and never videos. If a reviewer objects, the two buttons to this screen can go without touching anything else.

**F12. Posting to the hub and sharing a template need a Google account (L-76, 31 Dec 2026).** Only once one of the two flags is on. Then:
- *Data safety:* account creation **OAuth**; personal info (name, email address, user IDs) collected, optional; deletion requests **Yes**.
- *Deletion:* Google asks for a way inside the app **and** on a web page (support.google.com/googleplay/android-developer/answer/13327111). In the app: About, Your account, Delete account. The page: "Delete your account" on the support page; somebody must answer those mails (`docs/runbooks/sign-in.md`).
- *App access:* tell the reviewer that any Google account works, and which screens ask for it.
- *Age:* the sign-in doesn't check it. The app's own question comes first; nobody who turns 17 after this year is asked to sign in.

## The meme hub (L-73 to L-75, 30 Dec 2026): what changes when it opens

It ships switched off. **Before the first country is opened**, send these answers and publish the new privacy policy:

- **Photos and videos:** also a photo or video meme the person posts, with the sound of the video, and a photo without its words. Optional, for app functionality.
- **Other user content:** also the words on that meme, comments the person writes, reactions and reports.
- **User or account ID, name, email address:** Yes. Posting needs a Google account (L-76, F12), and each post is linked to it for us, never for others. Reactions and comments only carry a random number made by the phone, so the person can see and delete them. Not for tracking.
- **Data deletion:** in the app: About, My memes on Memix, "Delete everything I posted"; and Your account, "Delete account" (F12).
- **People share content with each other in the app:** Yes: photo and video memes and written comments, checked by us first, and ready-made replies and reactions, which show at once. No private messages, profiles or followers.
- **Safety for user content:** a statement to agree to, a check before publishing, no links, addresses or phone numbers in comments, Report with six reasons, Hide, Block this person, a contact address. Three refused posts stop a person for 30 days.
- **Age:** looking is for everyone 13 and older; reacting, commenting and posting ask for the year of birth and open in the year the person turns 17.
