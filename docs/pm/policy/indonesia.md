# Indonesia Legal & Compliance Questions (P6-12)

**Status:** Drafted by PM for owner review and submission to Indonesian legal counsel · **Date:** 1 January 2027
**Related ticket:** `P6-12` (`docs/TICKETS.md`) · **Play forms:** [play-forms.md](play-forms.md) (flags F1, F2, F9, F11) · **Research sources:** [2026-12-30-market-and-rules.md](../../ux/research/2026-12-30-market-and-rules.md)

> **Not legal advice.** This brief states the verified technical facts of Memix's **first Android release in Indonesia** so Indonesian legal counsel can provide written answers, dates, and required actions. Record counsel answers in Section 3 below without personal names or legal fee details.

---

## 1. Facts of Memix (First Release in Indonesia)

### What IS in the first release
- **Product:** Mobile photo and video meme editor (Android 10+ first; iOS later). Free editing, no subscriptions, no in-app purchases.
- **Target audience (owner decision, 31 Dec 2026):** **16 and older** (Play Console target age groups `16–17` and `18+`). No whole-app age gate or ID verification is shown in the first release.
- **Local-only creation:** All photo/video editing, background removal, effects, and rendering happen locally on the user's device. User photos, videos, captions, and drafts are **never uploaded** to Memix servers.
- **No user accounts:** No login, sign-up, profiles, followers, private messages, or social feed are reachable in the first release.
- **Catalog & reporting:** The app reads a curated catalog of licensed sounds and templates from Supabase (read-only public key) and downloads audio/template media files. Users can optionally submit a catalog sound takedown report (reason + optional free-text note up to 480 chars, no user account or personal identifier attached).
- **Advertising & analytics:**
  - **AdMob (Google Mobile Ads SDK):** Optional rewarded video ad to remove the "Memix" watermark on one export; interstitial ad after export (never on first export, at most 1 per 3 finished exports; no banners, no editor/export-time ads). Uses Android `AD_ID` for advertising. Maximum ad content rating set to Teen (`setTagForUnderAgeOfConsent(false)`).
  - **Firebase Analytics, Crashlytics & Remote Config:** In Indonesia (outside EEA/UK/Switzerland), usage statistics (Analytics) are **on by default** with an opt-out toggle in the About sheet (`Share usage statistics`), and Analytics is configured not to collect the Advertising ID (`google_analytics_adid_collection_enabled=false`). Crashlytics and Remote Config run on startup to report crashes and read kill switches (`tools_off`, `min_version_android`, `interstitial_*`). No user media, typed captions, search text, or file paths are sent to Analytics.
- **Open-source license:** Repository is licensed under **GPL-3.0** with an additional linking permission ([`GPL-EXCEPTION.md`](../../../GPL-EXCEPTION.md)) covering Google's closed SDKs (ML Kit, AdMob, Firebase, Google Identity) and app-store distribution.

### What is OFF (disabled on both server and client) in the first release
- **Community sharing (`community_sharing = false` on Supabase):** Users cannot upload or view community sounds, templates, or stickers.
- **Meme Hub (`meme_hub = false` on Supabase):** No public meme feed, posting, reactions, comments, usernames, or profile photos.
- **Google Sign-In (`L-76`):** Only reachable behind Meme Hub posting and template sharing, so unreachable while both flags are off. (When later enabled, an in-app year-of-birth prompt checking age ≥16 precedes Google Sign-In, because Google OAuth does not return user age.)
- **Web picture search (`L-35`, hidden via `tools_off`):** Google Image Search WebView is disabled in the first release until cleared by counsel.
- **GIF search (`L-34`, off without `gif_search_key`):** KLIPY GIF search is disabled.

---

## 2. Questions for Indonesian Legal Counsel

### Q0 · Closed Test Boundary (Ask First — Determines Schedule)
- Can Memix run a **private Google Play Closed Test** (`P5-08`) with ~15–20 invited Indonesian testers (age 16+, community/hub flags off) **while** PSE registration and PP TUNAS steps are being completed, or must registration/self-assessment finish before any closed test in Indonesia?

### Q1 · PSE Lingkup Privat Registration (`Permenkominfo 5/2020` as amended by `10/2021`)
- Does an offline-first mobile editor with a read-only online sound/template catalog, Firebase telemetry, and AdMob ads (no accounts, no user-generated feed) require **PSE Lingkup Privat** registration via OSS before public launch in Indonesia?
- Can an **individual (orang perseorangan)** register as PSE, or is a legal entity (e.g., PT / PT Perorangan) required? Which KBLI / business classification and PSE category apply (a) for the first release without UGC, and (b) later if community sharing / Meme Hub are enabled?

### Q2 · Child Protection / PP TUNAS (`PP 17/2025` & `Permenkomdigi 9/2026`)
- With the app positioned for **16+** (Play Console `16–17` and `18+`, no child-directed art) and **no social feed, accounts, or UGC** in the first release, does Memix still fall under "likely to be used by children" requiring a PP TUNAS risk self-assessment and submission to Komdigi?
- Does selecting `16–17` and `18+` in Play Console satisfy Indonesian minimum-age expectations for the first release (noting Play only hard-blocks minors for `18+` apps), or is an explicit in-app age check required even without accounts/UGC?
- Looking ahead to a future phase (separate gate): if the Meme Hub or community sharing is enabled later, would a meme feed with reactions/moderated comments be classified as high-risk "social media", and is an in-app year-of-birth question sufficient or is stronger age assurance required?

### Q3 · Personal Data Protection (`UU 27/2022` UU PDP & `PP 33/2026`)
- Under UU PDP for Indonesian users aged **16–17** (and noting minors under 18 may still install from Play):
  1. Is **default-on Firebase Analytics** (with an in-app opt-out switch in About) permissible in Indonesia, or must Analytics be **opt-in** until explicit consent (or parental consent for under-18s)?
  2. Are **Crashlytics** and **Remote Config** running before consent acceptable on a legitimate-interest / app-functionality basis if clearly disclosed in the privacy policy (relates to `play-forms.md` flag **F2**)?
  3. Are standard **AdMob** ads (with Android `AD_ID` and Teen max ad content rating) compliant for 16–17-year-old Indonesian users without parental consent, or should non-personalized / restricted ads apply?

### Q4 · Copyright, Web Picture Search (`L-35`) & Catalog Licensing
- Our catalog accepts only CC0/public-domain sounds, CC-BY with in-app attribution, and original/recreated recordings, with a 72-hour takedown process (`docs/content/publishing.md`). Are there Indonesia-specific copyright or takedown timelines (e.g., under UU Hak Cipta / Permenkominfo 5/2020 notice-and-takedown rules) we must add to our support page or workflow?
- Is the currently hidden **Google Image Search WebView (`L-35`)** ("Use this picture" importing an image from Google Search into the local editor with an ownership notice) legally acceptable to enable later, or should it remain permanently disabled?

### Q5 · Open-Source License Exception (`GPL-EXCEPTION.md`)
- Please review the wording of [`GPL-EXCEPTION.md`](../../../GPL-EXCEPTION.md) (GPL-3.0 Section 7 additional permission for Google closed SDKs: ML Kit, AdMob, Firebase, Google Identity, and Play Store / App Store distribution) and confirm whether any wording adjustment is needed before public release or external contributor PRs (`decision-log.md`, 31 Dec 2026).

---

## 3. Counsel Answers & Disposition Log (To Be Filled After Review)

*Owner records written answers, dates, and concrete actions here without names or fee amounts. Closing Q1–Q3 also closes flags **F1** and **F2** in [play-forms.md](play-forms.md).*

| Question | Answer Summary | Date | Required Action | Status |
| --- | --- | --- | --- | --- |
| **Q0** Closed-test boundary | *Pending counsel* | — | — | Open |
| **Q1** PSE registration | *Pending counsel* | — | — | Open |
| **Q2** PP TUNAS & 16+ age | *Pending counsel* | — | — | Open |
| **Q3** UU PDP (analytics, Crashlytics, AdMob) | *Pending counsel* | — | — | Open |
| **Q4** Takedown SLA & `L-35` web search | *Pending counsel* | — | — | Open |
| **Q5** `GPL-EXCEPTION.md` wording | *Pending counsel* | — | — | Open |
