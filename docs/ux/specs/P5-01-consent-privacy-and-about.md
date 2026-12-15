# Consent, Privacy choices and the About sheet · P5-01

> **Draft for build, 12 Dec 2026.** Written under the owner's 17 Nov working mode: the four Phase 5 kickoff decisions are taken as recommended (A): analytics on by default outside the consent regions with an off switch, consent mode following the UMP answer inside them, and a first-version privacy policy the owner publishes. Questions at the end carry a recommendation each and the spec is built on them.

Read first, not repeated here: `P3-11-region-sheet.md` (the first-launch sheet and the only existing "settings-like" surface), `P0-05-navigation-and-browse-screens.md` (Home's top row), `design/system/components/Sheet/README.md`, `Toggle/README.md`, `Toast/README.md`, `IconButton/README.md`. P5-07's screen is `P5-07-credits-and-licenses.md`; this spec only gives it its way in.

**Everything inside Google's consent form (UMP) and its "Privacy options" form is Google's UI** and is not designed here: its text, buttons and look are set in the AdMob console (Privacy & messaging). This spec covers what surrounds it: when it appears, what the app shows before, during and after, what happens when it fails, and where the user can open it again.

## Job
"Memix asks me once, in my own region's way, and I can change my mind later." Google requires, for users in the EEA, UK and Switzerland, a certified consent form at first use and a way to change the answer ([Google: privacy options entry point](https://developers.google.com/admob/android/privacy), Guidance, not re-fetched this session: the host was blocked, so the engineer re-reads the current UMP API at ticket start). The PRD adds that analytics follow the user's choice (PRD → Metrics). Memix has no Settings screen, and none is added: the smallest place that fits is **one sheet behind one icon button on Home**, which also carries the Credits entry (P5-07) and the privacy-policy link (PRD: "linked from … the app").

**The one blue action:** none of its own. On Home the blue stays on the Create block and the hero card; the About sheet has no primary button. The Toggle's "on" track is the only blue inside it.

**Tap count:** first launch, nothing to change: **1** (Continue on the Region sheet; the UMP form adds its own buttons only in the three regions). Turn analytics off: Home's About button (1), the switch (2). Change consent in the EEA: About (1), Privacy choices (2), then Google's form. Reach Credits: About (1), Credits and licenses (2).

## Entry and exit

### First launch: the order (checked against how it works today)
Today (P3-11): Home loads and the **blocking Region sheet** rises over it at once; there is no consent step yet, and `firebase_analytics_collection_enabled` is `false` in the manifest, so nothing is collected. P5-01 inserts consent in front, with these rules:

1. **Cold start, any launch:** Home composes at once (no splash wait, no blank screen). Beside it the app asks the consent SDK for the current status (`requestConsentInfoUpdate`). Nothing is shown for this check.
2. **Status says a form is required** (EEA, UK, Switzerland, status `REQUIRED`): Google's form shows **over Home** as soon as the status arrives (`loadAndShowConsentFormIfRequired`). The Region sheet **waits**: two overlays never stack.
3. **Not required** (everywhere else), **or the form is closed**, **or the check fails or takes longer than 3 seconds:** the Region sheet rises, first launch only, exactly as P3-11 specifies. The 3 s cap is the longest a first-time user looks at an empty Home. When the check is faster, as it is on a normal connection (under 1 s, Assumption, measured at QA), the user doesn't notice a wait.
   **Amended at design review (13 Dec 2026):** the 3 s cap covers loading Google's form too, not only the status check. The Region sheet waits without a cap only once the form is on screen (then it is the user's turn). A form still loading at 3 s is kept and shown after Continue (rule 4). No spinner or waiting copy: Home is complete and usable behind, and nothing loops (MOTION 2).
4. **If the check finished after the cap and says "required"**, the form is **held** until the Region sheet is confirmed (Continue), then shown over Home. Never over the Region sheet, never inside an editor, never during an export.
5. **Later launches:** the same check runs at cold start; the form shows only if the SDK says it is needed again (consent expired, policy changed). It shows over Home, and only while the user is still on Home; if they've already opened an editor it waits for the next time Home shows.
6. **Back or dismissal of Google's form:** Google's own rules apply; in the EEA the form does not let the user skip the question. Memix does nothing special.

**Why this order:** the PRD and P3-11 say consent first, then region. The Region sheet's answers don't depend on consent, so the wait is only to avoid two stacked overlays; the 3 s cap keeps a slow or missing network from holding up a first-time user (Nielsen's 1 s and 10 s response limits: nothing to show under 1 s, a short static wait is acceptable up to a few seconds, Guidance).

**What the SDK needs before ads:** no ad request, not even the preload on the Export sheet (P5-02), runs until the SDK says ads may be requested (`canRequestAds`). Until then P5-02's row asks for consent on tap and P5-03's interstitial is skipped silently.

### The About sheet (new)
- **Opens from:** Home's top row, a new **IconButton** at the end (`more`, 24 dp icon in a 48 dp target, tint `text-secondary`, pressed `surface-raised`). Home only: every consent requirement is met by an always-reachable entry, and Home is where the app starts. Not on Templates, Sounds or Drafts (a second place would be a second thing to keep in step).
- **Closes:** grabber, close button, scrim tap, drag down, back, Escape. Standard sheet. Focus returns to the About button.
- **Exits:** Credits and licenses closes the sheet (200 ms) and pushes the Credits screen (320 ms); back from Credits returns to Home with focus on the About button (the sheet does not reopen; sheets never stack, and a screen is not a pane). Privacy policy opens the phone's browser. Privacy choices (consent regions) opens Google's form over the sheet; closing it returns to the sheet.
- **Kept:** the analytics switch, on the phone only (multiplatform-settings), across restarts and updates; never in a draft. Not kept: the consent answer, which belongs to the SDK.

## Layout

### Home's top row
Board: `design/screens/Main.dc.html`. Differences: after the region button (P3-11) comes the About IconButton. Row from the start: "Memix" wordmark (Anton, `wordmark`), flexible space, region button, About button. At 360 dp the pieces need about 105 (wordmark) + 140 (globe, name, chevron for "United States") + 48 + gutters 32 = 325 dp.
- **When they don't fit in one row** (a long region name such as "Estados Unidos" in Spanish or Portuguese, or 200% font): the region button drops to its **own row under the wordmark**, start-aligned, and the About button stays at the end of the wordmark row. All-or-nothing, as P2-08's top bar does, never a piece-by-piece reshuffle. The wordmark and the About button never move or shrink.
- The About button's accessible name is "About Memix and privacy" (`home_about_a11y`); there is no visible label, so no label-in-name rule applies (SC 2.5.3).

### About sheet
Sheet (`surface`, `radius-lg` top corners, `shadow-sheet`, over `scrim`, padding `space-4`, grabber and close button). `Modifier.coveredByModal` behind it. Title "About Memix" in `title`.

From the top, rows are `nav-row-height` (56 dp, grows with text): `surface-raised`, `radius-md`, `space-3` apart, icon-less (no new icons; the title and subtitle carry them), title in `body-strong` `text`, subtitle in `label` `text-secondary`, `chevron_right` (24, `text-secondary`) at the end where the row opens something inside Memix. Pressed: `hairline`.

1. **Privacy group**, a `label` `text-secondary` heading "Privacy", then one row whose form depends on the region:
   - **Consent regions** (the SDK says a privacy options entry is required, **or the status is still unknown**): a navigation row **"Privacy choices"**, subtitle "Change your ads and data consent", `chevron_right`. Tap opens Google's form.
   - **Everywhere else:** a **Toggle row** (Toggle README: the whole row is the target, on = `primary` track with `on-primary` thumb, on by default): title "Share usage statistics", subtitle "Anonymous. Helps us fix and improve Memix. No account or personal details." The subtitle wraps; nothing is cut.
   - **Why unknown shows the button:** a first launch offline in the EEA can't know yet. Showing an analytics switch that looks like the whole story would be wrong there; the button tries the consent flow and says so if it can't (States).
2. **Privacy policy**: a row, subtitle none (one line, `touch-target` tall), trailing `chevron_right` is **not** used (it leaves the app; the click label says "Open in your browser"). **Shown only when a policy URL exists** (`privacy_policy_url`, below). No dead row.
3. **Credits and licenses**: a navigation row, subtitle "Sounds, fonts and open-source software", `chevron_right`.
4. **Version line** at the bottom, `timecode` `text-muted` (4.6:1 or more on `surface`), centered: "Version 1.0.0 (123)". Plain text.

No Region row: Region and language already has its own button on Home (P3-11) and keeping one way to each thing avoids two screens that must stay in step.

Height at 100% font on 360 × 640: title row 56 + group heading 24 + rows (about 72 for the toggle, 56, 56) + three gaps 36 + version 32 + padding ≈ 330 dp: fits without scrolling. At 200% the middle scrolls under the pinned title (Sheet long-content rule).

## States
| State | What shows | Copy |
| --- | --- | --- |
| Not required (outside the three regions) | Toggle row, on | `about_analytics_title`, `about_analytics_body` |
| Switch turned off | Track `hairline`, thumb `text-secondary` (Toggle off look); collection is disabled at once; no toast, TalkBack reads "Share usage statistics, off" | none |
| Required (consent region) | Navigation row "Privacy choices" | `about_privacy_choices`, `about_privacy_choices_body` |
| Required, form loading (over 300 ms) | The row's subtitle reads "Opening…" in `text-secondary`; the row ignores taps until Google's form shows or fails (no looping bar: MOTION 2) | `about_privacy_opening` |
| Required, form can't open (offline, SDK error) | Subtitle returns; a toast, 6 s, with no action: "Couldn't open privacy choices. Check your connection and try again." | `about_privacy_failed` |
| Status unknown (first launch offline, never answered) | The same navigation row as "Required" | as Required |
| Form closed | Back on the sheet, focus on the row. No toast, no announcement (Google's form is the confirmation) | none |
| Policy row, URL known | One-line row | `about_privacy_policy` |
| Policy row, no URL | Row not drawn | none |
| Policy link can't open (no browser) | Toast "Couldn't open the link." | `about_link_failed` |
| First launch, consent check failed or timed out | Nothing shown; the Region sheet rises after 3 s at most; the check runs again at the next start and when the user taps Remove (P5-02) or Privacy choices | none |
| Analytics before the status is known | Off (manifest default). When the status arrives: not required, switch on → collection on; required → consent mode follows the answer | none |
| Offline | Everything works except opening Google's form; the switch and Credits' static sections need no network | `about_privacy_failed` |
| Long content (5 languages, 200% font) | Titles and subtitles wrap; rows grow; the sheet's middle scrolls with the title pinned | none |
| First run | The Region sheet carries one extra line outside the consent regions (below); About shows nothing special | `region_first_privacy` |

### One line added to the Region sheet's first run (P3-11), outside the consent regions only
`region_first_privacy`: "Memix collects anonymous usage statistics. You can turn this off under About Memix." In `body` `text-secondary`, directly under `region_first_hint`. Inside the three regions Google's form has just said the same in the law's own words, so the line isn't shown there. It costs about 44 dp; the sheet still fits 360 × 640 at 100% font (about 484 of 576 dp). Reason: a quiet, visible notice at the moment the first-run step already asks the user to look, instead of a policy-only disclosure (Guidance: India's DPDP Act and Brazil's LGPD both expect notice; **not legal advice, the owner's quick legal check from the kickoff covers it**). Dropping the line is one string and one condition.

## Interactions
- **About button:** opens the sheet. No long-press, no gesture-only path. No haptic.
- **Switch row:** tap anywhere on the row toggles; 120 ms thumb travel; no confirm step (Toggle README). Turning off stops collection at once; data already sent is not recalled (the privacy policy says so).
- **Privacy choices row:** tap shows "Opening…" and calls the SDK's privacy options form; Google's form takes over the screen.
- **Credits row, policy row:** as in Entry and exit.
- **Selection is white, primary is blue:** nothing here is selected; the only blue is the switch's on track.

## Motion
| What | Motion | Reduce motion |
| --- | --- | --- |
| Sheet open and close | 200 ms slide over a fading scrim (`duration-sheet`) | 120 ms fade |
| Toggle thumb | 120 ms (`duration-press`) | fade |
| Credits screen push | 320 ms (`duration-screen`) | 120 ms fade |
| Home top row reflow at large font | none (decided at layout time) | same |
Nothing loops (MOTION 2).

## Copy
English source; id, es, pt and hi are machine drafts until P5-06 (Claude pass plus a native reviewer, owner decision 2). **Budget** = the longest allowed in any of the five languages, in characters. Tone: sentence case, "you", no emoji, no exclamation marks.

| Key | English | Budget | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- | --- |
| `home_about_a11y` | About Memix and privacy | 32 | Tentang Memix dan privasi | Acerca de Memix y privacidad | Sobre o Memix e privacidade | Memix के बारे में और प्राइवेसी |
| `about_title` | About Memix | 24 | Tentang Memix | Acerca de Memix | Sobre o Memix | Memix के बारे में |
| `about_group_privacy` | Privacy | 16 | Privasi | Privacidad | Privacidade | प्राइवेसी |
| `about_privacy_choices` | Privacy choices | 24 | Pilihan privasi | Opciones de privacidad | Opções de privacidade | प्राइवेसी विकल्प |
| `about_privacy_choices_body` | Change your ads and data consent | 46 | Ubah persetujuan iklan dan data | Cambia tu consentimiento de anuncios y datos | Altere seu consentimento de anúncios e dados | विज्ञापन और डेटा की सहमति बदलें |
| `about_privacy_opening` | Opening… | 16 | Membuka… | Abriendo… | Abrindo… | खुल रहा है… |
| `about_privacy_failed` | Couldn't open privacy choices. Check your connection and try again. | 90 | Pilihan privasi tidak bisa dibuka. Periksa koneksimu, lalu coba lagi. | No se pudieron abrir las opciones de privacidad. Revisa tu conexión e inténtalo de nuevo. | Não foi possível abrir as opções de privacidade. Verifique a conexão e tente de novo. | प्राइवेसी विकल्प नहीं खुल सके। कनेक्शन जाँचें और फिर कोशिश करें। |
| `about_analytics_title` | Share usage statistics | 32 | Bagikan statistik penggunaan | Compartir estadísticas de uso | Compartilhar estatísticas de uso | उपयोग के आँकड़े साझा करें |
| `about_analytics_body` | Anonymous. Helps us fix and improve Memix. No account or personal details. | 90 | Anonim. Membantu kami memperbaiki dan meningkatkan Memix. Tanpa akun atau data pribadi. | Anónimas. Nos ayudan a corregir y mejorar Memix. Sin cuenta ni datos personales. | Anônimas. Ajudam a corrigir e melhorar o Memix. Sem conta nem dados pessoais. | गुमनाम। Memix को ठीक करने और बेहतर बनाने में मदद करते हैं। कोई खाता या निजी जानकारी नहीं। |
| `about_privacy_policy` | Privacy policy | 24 | Kebijakan privasi | Política de privacidad | Política de privacidade | प्राइवेसी पॉलिसी |
| `about_open_browser_a11y` | Open in your browser | 28 | Buka di browser | Abrir en el navegador | Abrir no navegador | ब्राउज़र में खोलें |
| `about_link_failed` | Couldn't open the link. | 36 | Tautan tidak bisa dibuka. | No se pudo abrir el enlace. | Não foi possível abrir o link. | लिंक नहीं खुल सका। |
| `about_credits` | Credits and licenses | 24 | Kredit dan lisensi | Créditos y licencias | Créditos e licenças | क्रेडिट और लाइसेंस |
| `about_credits_body` | Sounds, fonts and open-source software | 50 | Suara, font, dan perangkat lunak sumber terbuka | Sonidos, fuentes y software de código abierto | Sons, fontes e software de código aberto | साउंड, फ़ॉन्ट और ओपन-सोर्स सॉफ़्टवेयर |
| `about_version` | Version %1$s | 24 | Versi %1$s | Versión %1$s | Versão %1$s | वर्ज़न %1$s |
| `region_first_privacy` | Memix collects anonymous usage statistics. You can turn this off under About Memix. | 100 | Memix mengumpulkan statistik penggunaan anonim. Kamu bisa mematikannya di Tentang Memix. | Memix recopila estadísticas de uso anónimas. Puedes desactivarlas en Acerca de Memix. | O Memix coleta estatísticas de uso anônimas. Você pode desativar em Sobre o Memix. | Memix गुमनाम उपयोग के आँकड़े इकट्ठा करता है। इन्हें बंद करने के लिए “Memix के बारे में” खोलें। |

Translator notes: "Privacy choices" is the common name for the setting that reopens a consent form; use the same term the target language's Google apps use. `about_title` in the `region_first_privacy` line must match `about_title` exactly in each language (hi: fixed at design review, 13 Dec 2026: the title is quoted and the verb is "खोलें" so no second "में" follows "के बारे में"; a reviewer may rephrase but the quoted title must still match the sheet's title). "Memix" never translates. `about_version` takes "1.0.0 (123)". Hindi: check line height at 200% in the two-line subtitles. The Google form's own text is set in AdMob and translated there (set all five languages in the console).

## Accessibility
- **About button:** name `home_about_a11y`, role button. Focus returns to it after the sheet or the Credits screen closes.
- **Sheet:** the title is the pane title and takes focus on open; the screen behind leaves TalkBack and keyboard focus (`coveredByModal`). Order: title, close, Privacy heading (a heading), the privacy row, policy, credits, version.
- **Navigation rows** read "Privacy choices, Change your ads and data consent, button". **The switch row** reads "Share usage statistics, Anonymous. Helps us…, switch, on" and announces "off" or "on" when toggled (the Toggle's own state; no extra live region). The policy row's click label is `about_open_browser_a11y`, so TalkBack says "double-tap to open in your browser".
- **"Opening…"** is a polite live region on the row; a failure toast is announced politely. Google's form is Google's accessibility; TalkBack focus returns to the row afterward.
- **Touch targets:** the About button 48, every row at least 56, the switch row the whole row.
- **Contrast:** title `text` on `surface-raised` 12.4:1; subtitle `text-secondary` on `surface-raised` 5.7:1; heading `text-secondary` on `surface` 5.7:1 or more; version `text-muted` on `surface` 4.6:1 or more; switch on-thumb `on-primary` on `primary` 7.9:1, off-thumb `text-secondary` against `hairline` 4.7:1 (3:1 needed for a UI part).
- **200% font:** top row reflows as in Layout; rows wrap; the sheet scrolls; the Primary-less sheet has nothing pinned but the title.
- **Reduce motion:** see Motion. No gesture-only action.

## Analytics
- **No new event.** The PRD's table has none for consent or the switch, and an event announcing "analytics turned off" would itself be a measurement of the choice.
- `onboarding_complete` (P3-11) fires at the first confirm as before. **If the consent status is not yet known at that moment** (the 3 s cap passed), the engineer **holds the one event** and sends it when the status resolves and allows it, so a first-time user in a consent region isn't dropped from the funnel's first step. If the answer is "no", it is discarded. Only this event is held.
- **Collection rule (P5-04 builds it):** collection is on only when (the SDK allows analytics, or the user is outside the consent regions) **and** the switch is not turned off. A stored "off" wins everywhere, so a traveler who turned it off in one country stays off.

## QA compares
Screenshots at 360 dp wide in `docs/ux/reviews/P5-01/`:
1. `first-launch-eea`: debug geography EEA, test device id set: Home behind Google's form, then the Region sheet after it closes (no stacked overlays).
2. `first-launch-outside`: no debug geography: no form, the Region sheet with both first-run lines (`region_first_hint`, `region_first_privacy`).
3. `first-launch-offline`: airplane mode: the Region sheet within 3 s; later, with the network back, the form on the next start (EEA geography).
4. `about-outside` (switch on, then off) and `about-eea` (the Privacy choices row), plus `about-opening` (the "Opening…" subtitle) and the failed toast.
5. `home-top-row`: 100% English; 200% Spanish and Portuguese ("Estados Unidos") where the region button drops under the wordmark; Hindi at 200%.
6. `about-hi-200`: Hindi at 200%, the sheet scrolls, nothing cut.
By note: TalkBack through the sheet; after turning the switch off, DebugView (owner's Mac) shows no events; with consent refused in the EEA only limited ads serve and analytics stay off.

## Requests to the principal mobile engineer
1. **SDKs:** Google Mobile Ads (AdMob) and the User Messaging Platform; **verify both current APIs at ticket start** (`requestConsentInfoUpdate`, `loadAndShowConsentFormIfRequired`, `canRequestAds`, `privacyOptionsRequirementStatus`, `showPrivacyOptionsForm`). Debug builds use Google's public test app ID and test ad units and `ConsentDebugSettings` with the EEA geography and the test device hash; release reads the real IDs (kickoff → Ad IDs plan). The AdMob app ID goes in the manifest `meta-data` as that plan says.
2. **Order:** the first-launch rules above, as one small coordinator (`ConsentGate`) in `:platform:services` behind an interface in `:core:domain`; the Region sheet's first-run `visible` waits for `consentGate.settled` (3 s cap).
3. **About sheet and Home button:** new sheet in the feature that owns Home; the About `IconButton` reuses `more`; rows use `nav-row-height`; Toggle component exists. No new token, no new icon.
4. **Consent mode:** inside the three regions set Firebase consent from the UMP answer (`FirebaseAnalytics.setConsent`: analytics storage, ad storage, ad user data, ad personalization, per the current docs); outside, collection follows the switch. `setAnalyticsCollectionEnabled` flips only when the rule above changes.
5. **Remote Config:** `privacy_policy_url` (string). A build-time constant is the fallback; the row is hidden while both are empty. The owner's first version is needed before P5-08 (about 25 Jan 2027) and by the AdMob GDPR message.
6. **Version line:** from the build's `versionName` and `versionCode`.
7. **Strings** in the five `strings.xml` files; `region_first_privacy` is shown only when the status is not required.
8. **Hold `onboarding_complete`** as in Analytics.

## Questions for the owner
Each is decided in the spec as recommended, so the build can go on.
1. **Where does "Privacy choices" live?** *Problem:* Google requires a way to change consent; the app has no Settings screen. *Considerations:* A costs one icon button and one sheet and doubles as the home of Credits and the policy link; B puts it inside the Region sheet, whose job is region and language and whose first-run version is blocking; C builds a full Settings screen (more time, and almost nothing else to put in it in v1).
   - **A. Recommended: an About sheet behind a button on Home.**
   - B. A row in the Region and language sheet, renamed "Settings".
   - C. A full Settings screen.
2. **Do crash reports stay on when the switch is off?** *Problem:* the switch says "usage statistics"; Crashlytics is separate and the Data safety form lists "crash data". *Considerations:* crash reports carry no account or personal details but are not "usage statistics"; switching them off too makes the 99.5% crash-free target blind for those users. The policy and the Data safety form must say whichever is chosen. This is a privacy-policy decision: a quick legal check is worth it.
   - **A. Recommended: the switch covers analytics only; crash reports stay on, and the policy says so.**
   - B. The switch also stops crash reports (stronger promise, less data about problems).
3. **A one-line notice on the Region sheet's first run, outside the consent regions** (`region_first_privacy`). *Problem:* with analytics on by default there, a user could never learn that unless they read the policy. *Considerations:* one extra line at a step every user already sees, vs. nothing visible until someone opens About; the legal check from the kickoff may want it.
   - **A. Recommended: show the line (built in).**
   - B. No line; the policy and the switch are the only disclosure.
4. **Settled in the spec, not asked:** the About button is on Home only; the form waits at most 3 s on first launch; the analytics event `onboarding_complete` is held, not dropped; the policy row is hidden until a URL exists.

## Build amendment (P5-04, engineer, 15 Dec 2026)

A US-state message (status Obtained, GPP keys, privacy options form required) has no GDPR purposes, so analytics follow the switch. The About sheet then shows both rows: "Privacy choices" (Google's form) and "Share usage statistics" (the existing Toggle), in that order, so the switch is not hidden. Inside GDPR the single "Privacy choices" row stays. No new string, token or icon.

## Evidence
| Claim | Strength | Source |
| --- | --- | --- |
| EEA, UK and Swiss users need a certified consent form and a way to change the answer; the form is shown with the UMP SDK, and a privacy options entry point is required when the SDK says so | Guidance (not re-fetched this session) | [AdMob privacy and messaging](https://developers.google.com/admob/android/privacy), [AdMob consent requirements](https://support.google.com/admob/answer/13554116?hl=en) |
| Response-time limits: about 1 s keeps the flow of thought, 10 s keeps attention; a short static wait is acceptable | Guidance | [NN/g: response times](https://www.nngroup.com/articles/response-times-3-important-limits/) |
| An unlabelled icon button must have a name; a visible label must be part of the accessible name | Guidance | [WCAG 2.2 SC 2.5.3](https://www.w3.org/WAI/WCAG22/Understanding/label-in-name.html) |
| Memix has no Settings screen and the one first-run sheet is the only existing place for a setting | Evidence (repo) | `P3-11-region-sheet.md` |
| Notice duties in India and Brazil | Assumption (not checked; legal check recommended) | none |
