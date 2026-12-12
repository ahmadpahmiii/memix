# Phase 5 kickoff: ready checks, specs, order, owner items

**Date:** 12 Dec 2026 · **Author:** PM · **Status:** ready checks and order **applied by delegation** (owner's 17 Nov working mode; owner reviews at the end-of-build approval). The four owner decisions below are **open**; each names what is built meanwhile so nothing waits.

Context: Phase 4's buildable tickets are all provisional accepts (P4-15b owner-gated, P4-03a deferred to a device spike). Phase 5 starts on `claude/friendly-brown-km8lwu` on 12 Dec, about 8 weeks before its 8 Feb plan; launch dates unchanged (Android ≈ 7 Mar 2027).

**Update, 12 Dec:** the four decisions below were taken as recommended (A) under the 17 Nov working mode (5d607ad; owner reviews). The designer's specs (e8cfec1) make P5-01, P5-02, P5-05 and P5-07 Ready; their nine questions were decided as recommended (decision log, 12 Dec), with the crash-report rule flagged for a quick legal check.

## Ready check (12 Dec)

Rule: Ready = "Done when" checkable by hand, every Need built (Phases 0 to 4 are built, provisional), size L or smaller, a UI spec exists or is requested now, no open question blocks it. No Phase 5 spec exists in `docs/ux/specs/`; the P1-12, P1-13 and P2-08 specs hold hooks (the watermark row's Remove, the interstitial's single place between Exporting and Exported, the Share button P5-05 replaces).

| Ticket | Verdict | Spec? | Owner inputs | Note |
| --- | --- | --- | --- | --- |
| P5-01 AdMob + UMP consent (M) | **Ready once its spec lands** | **Yes, small: first-launch order (consent, then the P3-11 region sheet) and where "Privacy choices" lives** (Google requires a way to change consent when UMP says it is required, and Memix has no Settings screen); one spec with P5-07's entry point | Release only: AdMob app ID; the GDPR message in AdMob → Privacy & messaging (needs a privacy-policy URL). Debug: Google's public test IDs and UMP debug geography (EEA) | Collection stays off until consent (already so in the manifest). Verify the current UMP and Mobile Ads APIs at ticket start. Done when (form in an EEA region) is a device check: end-of-build list |
| P5-02 Rewarded ad removes the watermark (M) | **Ready once its spec lands** | **Yes:** P1-13 gives the row ("Watch a short ad to remove it from this export", Quiet "Remove" with `play`); the spec adds the states: loading, no fill, offline, closed early, done, both editors (video P1-12 and photo P2-08 sheets) | Release rewarded unit ID | `watermark_removed {editor}` (PRD). The ad is user-started on the export sheet, which the PRD allows; never during the export itself |
| P5-03 Interstitial after export (S) | **Ready, no spec** (system ad in the one place P1-12 set aside) | none | Release interstitial unit ID; Remote Config key for the cap (the app carries the default 1 per 3, never the first) | Photo and video exports count together; a photo Copy counts (P2-08 recommendation applied). Skips silently when no ad is loaded; no spinner |
| P5-04 Every PRD event, respecting consent (M) | **Ready after P5-01** (consent wiring) | none | Firebase DebugView needs the real `google-services.json`: owner's Mac, end-of-build list | Most events already fire per ticket; this is an audit of PRD → Metrics against the code plus consent mode. Decision 3 sets what happens outside the consent regions |
| P5-05 Share row (M) | **Not ready: owner decision 1, then spec** | **Yes:** six neutral tiles, installed or not, video and photo, Done stays the one primary | Depends on decision 1 (none for option A) | Replaces P1-12's Share and P2-08's Share; `share_target` per tile |
| P5-06 Final translations (M) | **Ready, scheduled last**; owner decision 2 | none | Decision 2 (who reviews) | About 1,490 strings (about 6,200 English words) in 4 languages, plus the store listing text, whose English is written in P6-03 (draft it here). Known fixes: Hindi `layers_opacity` / `tool_layer_opacity` say "transparency"; `a11y_state_speed` "गति" vs the label "स्पीड" |
| P5-07 Credits and licenses screen (S, **may be M**) | **Ready once its spec lands** | **Yes:** the screen and its entry point (shared with P5-01's Privacy choices) | none | "Every CC-BY item's credit" means the whole live catalog (sounds, templates, sticker packs), not only cached rows: a read of active CC-BY rows (RLS already allows it) in the remote data layer; open-source licenses from a build-time generator (Apache-2.0 or similar, never GPL); OFL fonts |
| L-10 Template-file trim + stall watchdog (S) | **Ready, no spec** (uses the existing retry toast) | none | none | Scheduled in Phase 5 by delegation (11 Dec); a cache migration, as `SoundFiles.sq` |
| P5-08 Closed test (M, owner) | **By the calendar: about 25 Jan 2027**, 14 days in a row, then apply for production access (about 8 Feb) | none | Testers (15 to 20, recruited early January), Play Console app, the first manual upload, a privacy-policy URL, first versions of listing, rating, Data safety | The privacy-policy URL is needed before 25 Jan (and by the UMP message), ahead of P6-04's final pages: a first version is an owner input |

**Ad IDs plan (confirmed against `docs/CREDENTIALS.md`):** debug and benchmark builds use Google's public test app and unit IDs (public, may sit in the debug source set); release reads `memix.admob.appId`, `memix.admob.rewardedId`, `memix.admob.interstitialId` from `local.properties` on the owner's Mac, CI from `ADMOB_APP_ID`, `ADMOB_REWARDED_ID`, `ADMOB_INTERSTITIAL_ID`; never in the repo. A release build with the keys missing should stop with a clear message unless a `-Pmemix.adsConfig=none` style flag is passed (as `memix.catalogConfig`), so CI's R8 check still runs; the engineer decides the exact form. Nothing in Phase 5 waits for the real IDs.

## Order (one builder at a time; specs alongside)

1. **L-10** (no spec; the builder starts while the designer writes the first spec).
2. **P5-01** consent and AdMob (after the "Consent, privacy choices and credits entry" spec).
3. **P5-04** analytics audit and consent mode (after P5-01; decision 3 sets the outside-EEA default; build the EEA path first if it is still open).
4. **P5-03** interstitial (no spec).
5. **P5-02** rewarded watermark removal (after its spec).
6. **P5-07** credits screen (after its spec).
7. **P5-05** share row (after decision 1 and its spec).
8. **P5-06** final translations, last, once every Phase 5 string exists (Phase 6 and 7 strings get the same pass when they land).

**Specs to commission now, in this order:** (1) consent, privacy choices and credits entry point (P5-01 + P5-07's way in); (2) P5-02 rewarded row states, both editors; (3) P5-07 credits screen; (4) P5-05 share row, after decision 1.

## Owner decisions (cannot be delegated: accounts, money or privacy)

**1. Share row targets (P5-05).**
- *Problem:* the PRD lists TikTok, Instagram (Reels and Stories), WhatsApp, YouTube Shorts, Save, More. Official share kits for TikTok and Instagram Stories need developer apps with keys registered in the owner's name; plain Android share intents to each app's package need none but give less control (for example no Stories sticker).
- *Considerations:* A costs nothing and needs no accounts; each app opens its own share screen with the file. B gives the most native result but means two developer accounts, app reviews and keys in `local.properties` and CI. C is the safest and fastest but drops named tiles from the PRD.
- **A (recommended):** plain share intents aimed at each installed app (Instagram opens its own Feed, Reels or Stories choice); no SDKs, no keys; a tile hides when its app is not installed. Re-check each app's current intent rules at ticket start.
- B: official TikTok Share Kit and Meta sharing with registered app IDs.
- C: WhatsApp, Save and More only for v1.

**2. Who checks the final translations (P5-06).**
- *Problem:* strings are machine drafts; P5-06 must make them final in id, es, pt and hi (about 6,200 English words each), plus the store listing.
- *Considerations:* poor Hindi or Indonesian copy hurts the two biggest target markets; a native review costs money and about a week of calendar time but no build time. Estimates only: a paid native review of a good draft is far cheaper than full professional translation (often a few hundred US dollars a language against a few thousand for all four).
- **A (recommended):** Claude makes a careful final pass with a glossary (editor terms, tone, the known Hindi fixes), then one paid native reviewer per language checks the in-app strings and the listing.
- B: a professional translation service for everything.
- C: Claude's pass only, no human review (free; risk of awkward copy at launch).

**3. Analytics outside the consent regions (P5-01, P5-04).**
- *Problem:* the PRD says analytics follow consent, but the UMP form only shows in the EEA, UK and Switzerland. What happens elsewhere (Indonesia, US, India, Brazil, Mexico) needs a rule before P5-04.
- *Considerations:* the events carry no personal data (PRD); India's and Brazil's privacy laws also exist, so the privacy policy and the Play Data safety form must say exactly what is done. This is a legal-policy choice: the owner may want a quick legal check.
- **A (recommended):** analytics on by default outside the consent regions; inside them, Firebase consent mode follows the UMP answer; the privacy policy and Data safety form state it; a "Privacy choices" row lets anyone turn analytics off.
- B: ask everyone with our own short consent screen (more opt-outs, fewer numbers; one more first-launch screen).
- C: analytics off everywhere unless the user turns them on (almost no numbers).

**4. Privacy-policy URL before the closed test.**
- *Problem:* P5-08 (from about 25 Jan) and the AdMob GDPR message both need a live privacy-policy URL, but P6-04 (privacy policy, support page, app-ads.txt) is planned for Phase 6.
- *Considerations:* a first version costs the owner about an hour (a domain or a free page host) and unblocks both; it is replaced by P6-04's final page.
- **A (recommended):** the owner publishes a first-version privacy policy by about 15 Jan (the PM drafts its text from the PRD and Data safety facts on request); P6-04 finishes it.
- B: move all of P6-04 into Phase 5 now (the same pages done once, but its app-ads.txt needs the AdMob account first).
