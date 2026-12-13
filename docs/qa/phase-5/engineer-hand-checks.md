# Phase 5 · hand checks for the owner

The engineers' checks for each ticket's "Done when". Nothing here has run on a device yet (cloud checkout, no emulator): QA folds these into the phase-end pass.

## P5-01 · AdMob, UMP consent, About sheet

Spec: `docs/ux/specs/P5-01-consent-privacy-and-about.md`. Design notes: `docs/TECHNICAL_DESIGN.md` -> Ads and consent. Debug and benchmark builds use Google's public test ids; the hooks below do nothing in release.

### 0. What was checked without a device

A JVM harness (not in the repo; it compiled `:core:model` and `:core:domain` and ran `ConsentGate` against fakes): 41 checks, all pass. Covered: the collection rule; a fast check outside the regions (no form, ads start once, collection on); a fast "required" (form first, the Region sheet waits past the cap until the form closes, ads only after the answer); a slow check (Region sheet rises at 3 s, form held until Continue); a form held while off Home; an offline check (settled, no ads, no form); the held `onboarding_complete` (sent once when allowed, dropped when the switch is off or consent is refused, sent at once when known from the last run); switch on/off following; a returning person's ads starting from the saved answer; the four Privacy choices paths; the About row and Region notice use cases. Built: `assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `:core:data:verifySqlDelightMigration`, `bundleRelease` with the skip flags.

### 1. EEA form on a device (Done when)

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.consentGeography eea --ez memix.consentReset true
adb logcat -s MemixAds:* MemixAnalytics:* ConsentGate:*
```
1. Home appears at once; within about a second Google's form shows over it. The Region sheet is not visible behind or over it.
2. Answer the form. The Region sheet rises (first launch) with only `region_first_hint` (no analytics line: inside a consent region). Continue.
3. Logcat: `MemixAds: MobileAds.initialize` appears only after the form is answered with consent for ads (or after "Manage" with ads allowed); never before. `MemixAnalytics: collection off` stays (P5-04 turns consent mode on).
4. Force-stop and start from the icon (no extras): the geography is kept, the form does not show again (answer saved).
5. A real phone set to an EEA region (and a network there) shows the form with no extras.
Needs the AdMob GDPR message published for the test app id, which Google's sample setup provides; if no form shows, check that the device logs `ConsentInformation` errors.

### 2. Outside the regions

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.consentGeography off --ez memix.consentReset true
```
No form. Region sheet shows both first-run lines (hint and `region_first_privacy`). `MobileAds.initialize` logs once shortly after start. About (More icon on Home): the "Share usage statistics" switch, on. Turn it off: logcat `collection off` at once; turn it on: `collection on`. Restart: the switch keeps its value. `onboarding_complete` appears in `MemixAnalytics` once after Continue.

### 3. About sheet

- EEA geography: the privacy row is "Privacy choices"; tap opens Google's privacy options form over the sheet; closing returns to the sheet. Airplane mode then tap: toast "Couldn't open privacy choices..." for 6 s; "Opening..." only if it takes over 300 ms.
- Policy row hidden until `memix.privacy.policyUrl` is set in `local.properties` (or Remote Config `privacy_policy_url`); then it opens the browser. Credits row is hidden until P5-07.
- Version line matches the build (`0.1.0 (1)` in debug).
- Home top row: at 200% font in Spanish or Portuguese the region button drops under the wordmark; the About button stays at the end of the wordmark row.
- TalkBack: button "About Memix and privacy"; switch reads "Share usage statistics, ..., switch, on".

### 4. Reset hook and offline

`--ez memix.consentReset true` clears the saved answer: the form shows again (EEA geography). First launch in airplane mode (reset first): Region sheet within 3 s, no form; with the network back, the form on the next start.

### 5. No ad request before consent

With the reset hook, EEA geography, and the form left open: `adb logcat | grep -i -E "Ads|MemixAds|doubleclick|googlesyndication"` shows no GMA activity and no `MobileAds.initialize`. Optional proxy check: route the emulator through a proxy and confirm no request to `googleads.g.doubleclick.net` or `pagead2.googlesyndication.com` until the form is answered (the form's own traffic comes from `fundingchoicesmessages.google.com`). Release builds: confirm there is no ad request on the Export sheet before P5-02 exists.

### Known limits
- Consent regions: collection stays off until P5-04 (consent mode).
- A form that takes long to load keeps the Region sheet waiting (no cap once the form is loading).
- The ads SDK adds the `AD_ID` and ad-services permissions: declare advertising ID in Play Console.

### Desktop renders
`docs/ux/reviews/P5-01/` (360 dp wide at 3x, JVM render harness, not a device): About sheet (switch on and off, Privacy choices, Opening..., failed toast, no policy, Spanish and Hindi at 200%), Home top row (en 100%, es, pt, hi at 200%), Region sheet first run with and without the analytics line (en, es, hi, pt). Not covered by renders: Google's own form, TalkBack, the real device.
