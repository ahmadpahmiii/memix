# Phase 5 · hand checks for the owner

The engineers' checks for each ticket's "Done when". Nothing here has run on a device yet (cloud checkout, no emulator): QA folds these into the phase-end pass.

## P5-01 · AdMob, UMP consent, About sheet

Spec: `docs/ux/specs/P5-01-consent-privacy-and-about.md`. Design notes: `docs/TECHNICAL_DESIGN.md` -> Ads and consent. Debug and benchmark builds use Google's public test ids; the hooks below do nothing in release.

### 0. What was checked without a device

A JVM harness (not in the repo; it compiled `:core:model` and `:core:domain` and ran `ConsentGate` against fakes): 53 checks, all pass. Covered (review fixes included: form load past the 3 s cap, an editor opened while the form loads, the form's screen destroyed during show, and the held event ordered after collection is on): the collection rule; a fast check outside the regions (no form, ads start once, collection on); a fast "required" (form first, the Region sheet waits past the cap until the form closes, ads only after the answer); a slow check (Region sheet rises at 3 s, form held until Continue); a form held while off Home; an offline check (settled, no ads, no form); the held `onboarding_complete` (sent once when allowed, dropped when the switch is off or consent is refused, sent at once when known from the last run); switch on/off following; a returning person's ads starting from the saved answer; the four Privacy choices paths; the About row and Region notice use cases. Built: `assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `:core:data:verifySqlDelightMigration`, `bundleRelease` with the skip flags.

### 1. EEA form on a device (Done when)

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.consentGeography eea --ez memix.consentReset true
adb logcat -s MemixAds:* MemixAnalytics:* ConsentGate:*
```
1. Home appears at once; within about a second Google's form shows over it. The Region sheet is not visible behind or over it.
2. Answer the form. The Region sheet rises (first launch) with only `region_first_hint` (no analytics line: inside a consent region). Continue.
3. Logcat: `MemixAds: MobileAds.initialize` appears only after the form is answered with consent for ads (or after "Manage" with ads allowed); never before. `MemixAnalytics: collection off` until the answer; then see P5-04 below (accept turns it on).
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
- Policy row hidden until `memix.privacy.policyUrl` is set in `local.properties` (or Remote Config `privacy_policy_url`); then it opens the browser. Credits row is there since P5-07 and opens the Credits screen (see P5-07 below).
- Version line matches the build (`0.1.0 (1)` in debug).
- Home top row: at 200% font in Spanish or Portuguese the region button drops under the wordmark; the About button stays at the end of the wordmark row.
- TalkBack: button "About Memix and privacy"; switch reads "Share usage statistics, ..., switch, on".

### 4. Reset hook and offline

`--ez memix.consentReset true` clears the saved answer: the form shows again (EEA geography). First launch in airplane mode (reset first): Region sheet within 3 s, no form; with the network back, the form on the next start.

### 5. No ad request before consent

With the reset hook, EEA geography, and the form left open: `adb logcat | grep -i -E "Ads|MemixAds|doubleclick|googlesyndication"` shows no GMA activity and no `MobileAds.initialize`. Optional proxy check: route the emulator through a proxy and confirm no request to `googleads.g.doubleclick.net` or `pagead2.googlesyndication.com` until the form is answered (the form's own traffic comes from `fundingchoicesmessages.google.com`). Release builds: confirm there is no ad request on the Export sheet before P5-02 exists.

### 6. Review additions (13 Dec)

Language switch at first run, EEA mode: reset hook + `--es memix.consentGeography eea`, then in the Region sheet (after the form) pick another language and Continue. The activity is recreated; if the form was still held it must show once on the new activity and the Region sheet must not hang or stack. Rotation (or dark-mode toggle) while the form is up: the form comes back once (reloaded) and Privacy choices in About still opens afterwards.
Throttled network (Android Studio emulator network speed "GSM" or a slow hotspot): Home first, Region sheet at 3 s, the form shows after Continue; nothing is drawn while it loads. Tap "Video meme" while the form loads: the form must not appear over the picker or the editor; it shows when Home is back.
Designer's 8 device states (`docs/ux/reviews/P5-01/REVIEW.md`, "States QA must see"): (1) `first-launch-eea` incl. throttled; (2) `first-launch-outside` with the Hindi notice; (3) `first-launch-offline`; (4) About outside (on then off), EEA, "Opening...", failed toast (check the toast shadow), bold switch title; (5) Home top row en 100%, es/pt/hi 200%, TalkBack name and focus return; (6) About hi and es at 200% scrolls, TalkBack order; (7) policy row absent without URL, present with an `https://` URL, opens the browser, failure toast; (8) 360 dp screenshots saved to `docs/ux/reviews/P5-01/`.

### Known limits
- Consent regions: analytics follows the form's answer since P5-04 (section below).
- Once the form is on screen the Region sheet waits for it with no cap; while it only loads, the 3 s cap applies.
- The ads SDK adds the `AD_ID` and ad-services permissions: declare advertising ID in Play Console.

### Desktop renders
`docs/ux/reviews/P5-01/` (360 dp wide at 3x, JVM render harness, not a device): About sheet (switch on and off, Privacy choices, Opening..., failed toast, no policy, Spanish and Hindi at 200%), Home top row (en 100%, es, pt, hi at 200%), Region sheet first run with and without the analytics line (en, es, hi, pt). Not covered by renders: Google's own form, TalkBack, the real device.

## P5-04 · Every analytics event, consent mode

Audit table (every PRD event, params, where it fires): `docs/qa/phase-5/analytics-audit.md`. Design: `docs/TECHNICAL_DESIGN.md` -> Analytics and consent mode. The application id is `app.memix` in every build type (no debug suffix).

### 0. What was checked without a device

A JVM harness (not in the repo; it compiled `:core:model` and `:core:domain` and ran the real `ConsentGate` and `analyticsCollectionAllowed` against fakes): 36 checks, all pass. Rule table (outside the regions, unknown, form pending, accepted, each purpose missing, `gdprApplies` 0, GPP only, neither key family, switch off), the gate (held `onboarding_complete` sent after accept and after outside-region resolution, dropped after decline and with the switch off, collection on before the event, withdrawal and re-grant flip collection, a returning person is on at start), and Firebase's limits over 363 event shapes. Not run on a device or against Firebase.

### 1. Set up DebugView (once per phone or emulator)

Needs the owner's real `androidApp/google-services.json` (the CI placeholder has fake values: events would go nowhere) and a debug or benchmark build.

```sh
./gradlew :androidApp:installDebug
adb shell setprop debug.firebase.analytics.app app.memix
adb logcat -s MemixAnalytics:*
```
Open Firebase console -> Analytics -> DebugView and pick the device. Turn it off afterwards with `adb shell setprop debug.firebase.analytics.app .none.`. Every event also prints in logcat as `MemixAnalytics: <name> {params}` even while collection is off; only DebugView shows what really reached Firebase. A line `MemixAnalytics: <event>: ...` with a warning level means a parameter broke a Firebase limit: report it.

### 2. Outside the consent regions: every event reaches DebugView

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.consentGeography off --ez memix.consentReset true
```
1. Logcat shows `collection on` within a second of start. Confirm the Region sheet: DebugView shows `onboarding_complete` with `language` and `region` (it was held until the region was known).
2. Walk the table in `analytics-audit.md` top to bottom, one event at a time (create a video meme from the gallery, add a sound, add text, Export, cancel one export, photo editor export, a template card tap, a sound search, report a sound, import a My sound, a sticker import, Share). Each should appear in DebugView with the params listed. Tick them off in the table.
3. Open every event's params in DebugView: no caption text, file name, path, search text or note anywhere. `value`, `font`, `filter`, `sound_id` and `template_id` hold ids or fixed words only.
4. About -> turn "Share usage statistics" off: logcat `collection off` at once; do a few edits: nothing new in DebugView. Turn it on: events resume.

### 3. EEA, UK, Switzerland: accept

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.consentGeography eea --ez memix.consentReset true
```
1. Before answering Google's form: logcat `collection off`; DebugView shows nothing new (no `first_open`, no `session_start`, no events).
2. Tap the consent button (all purposes): logcat `collection on`; the Region sheet rises, Continue: `onboarding_complete` appears in DebugView.
3. Edit something and export: events appear. Force-stop and start again (no extras): `collection on` at start, events flow, the form does not return.

### 4. EEA: decline and partial answers

Reset hook again with `eea`.
1. In the form choose "Manage options" and turn every purpose off (or use the decline button if the form has one), confirm. Logcat stays `collection off`. Region sheet Continue: no `onboarding_complete` in DebugView, ever. Edits and exports: nothing in DebugView.
2. Reset, then allow only purpose 1 (store and access) and decline the others: still off. Allow 1, 8 and 10 (measure content performance, develop and improve services): on.
3. About -> Privacy choices: change the answer from yes to no: logcat `collection off` at once and DebugView goes quiet; change it back: on again.

Withdrawal timing: with a full accept in place, open About -> Privacy choices, turn off only purpose 10 and confirm: logcat shows `collection off` within 1 s and DebugView goes quiet.

### 4b. US state message (`regulated_us`)

```sh
adb shell am start -S -n app.memix/.android.MainActivity --es memix.consentGeography regulated_us --ez memix.consentReset true
```
Logcat prints `consent status=... keys=TCF|GPP|none` after every UMP call. Record the status and keys UMP gives. Expected: a US-state message answered gives `keys=GPP` (or `TCF` with `gdprApplies=false`) and `collection on`; the About switch then turns it off and on. Open About: both rows show, "Privacy choices" then "Share usage statistics". Turn the switch off: logcat `collection off` at once; on: `collection on`. Privacy choices still opens Google's form. In the EEA geography only "Privacy choices" shows. If the log shows `keys=none` with status `Obtained`, collection stays off (fail closed): QA reports it and the owner decides. Also try `--es memix.consentGeography other`.

### 4c. Saved answer at start

With a full accept saved, force-stop, enable airplane mode and start: logcat shows `consent status=Obtained ...` and `collection on` before any network call (`loadSavedAnswer`), and events flow offline into the buffer of the SDK as normal. In the EEA after a decline the same start shows `collection off`.

### 5. Offline first launch, EEA

Airplane mode, reset hook, `eea`: the status stays unknown; nothing in DebugView. Confirm the Region sheet: `onboarding_complete` is held. Network back, restart: form shows; accept; the held event is lost with the old process (known limit), later events flow.

### 6. No personal data in params

For `tool_use` set up a caption with the text "SECRET-TEXT-123", a sound search "SECRET-SEARCH", a My sound named "SECRET-NAME" and a report note "SECRET-NOTE". Search DebugView and `adb logcat -s MemixAnalytics:*` for "SECRET": no hit.

### Known limits
- A held `onboarding_complete` is kept in memory only: a person who closes the app before answering the form never sends it.
- US-state messages (GPP keys) and `gdprApplies` 0 follow the switch. An answer with neither TCF nor GPP keys counts as no consent (fail closed); what UMP really writes for `regulated_us` is unconfirmed until step 4b runs.
- Events logged while collection is off are dropped, not queued, so the first seconds of an EEA person's first session are never seen.
- The SDK's own automatic events (`first_open`, `session_start`, `screen_view`, `user_engagement`) follow the same switch.
- Not verified against live Firebase: the "dropped, not queued" behavior and consent persistence are Google's guidance; step 3.1 is the check.

## P5-03 · Interstitial after export

Design: `docs/TECHNICAL_DESIGN.md` -> Interstitial after export. No screen spec (P1-12 reserved the place). Debug and benchmark builds use Google's public test interstitial, so the ad is a sample ad every time; the hooks do nothing in release.

### 0. What was checked without a device

A JVM harness (not in the repo; it compiled `:core:model` and `:core:domain` and ran `ExportInterstitial` against fakes for the ads layer, consent, settings and config): 52 checks, all pass. Covered: the pure rule; 12 clean exports (ads after 3, 6, 9, 12); failed and cancelled exports not counted; no ad loaded (skipped, not marked, due again on the next export); app in the background (skipped, ad kept); no consent (no load, no show); preload only when the next export would be due; config changes between exports (N 3 to 5, kill switch, N 2 (before the floor was raised to 3 on 14 Dec; now held to 3), N 300 held to 20); the counter reset; and the 10-export run below. Nothing here has run on a device or emulator yet (cloud checkout): the SDK, the full-screen ad and the screens are the owner's phone pass.

### 1. Set up

Release-like check needs the network and a debug or benchmark build (test ad unit). Consent must allow ads: outside the consent regions that is automatic.

```sh
adb shell am start -S -n app.memix/.android.MainActivity --ez memix.consentGeography off --ez memix.adCountersReset true
adb logcat -s MemixAds:*
```
Logcat lines: `interstitial: loading`, `loaded`, `due at export N, shown` or `skipped (...)`, `not due (export N, last shown at M, every 3, enabled true)`.
Use a short clip (3 to 5 s, 720p) so each export takes seconds. Between exports go back to Home (or tap Make another) and open the draft again; an editor open is not a place an ad loads.

### 2. The 10-export run (Done when)

Video exports, Share or Done after each, the ad closed with its X when it shows. Expect:

| Export | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Ad before the Exported screen | no | no | **yes** | no | no | **yes** | no | no | **yes** | no |

1. Export 1: the Exported screen appears with no ad (and the notification permission dialog, the first time).
2. Export 3: the Exporting screen stays at 100%, a sample interstitial comes up over it within about a second, and closing it shows Exported. Logcat: `interstitial: due at export 3, shown`.
3. After the ad the Exported screen works as always: the video plays, Share works, Done goes Home.
4. Count shown ads: 3 in 10 exports.

### 3. Cap rules, one by one

Run `--ez memix.adCountersReset true` before each, so counting starts at zero.
- **Mix of photo and video:** photo Save, video, photo Save: the ad comes after the third. A photo Save shows the ad between the save and the Exported screen (the screen is empty for that moment, then the picture).
- **Photo Copy:** counts, shows no ad. Copy, Copy, Save: the ad after the Save (third export). Copy as the third export: no ad; the next export, whatever it is, shows one (still due).
- **Failed export:** make one fail (a full phone, or the debug failure hooks of P1-12) as export 2 and 3; they do not count. The ad still comes after the third finished export.
- **Cancelled export:** cancel one at 40%; not counted, no ad, no interstitial on the Exporting screen's way out.
- **First export ever:** a reset phone's first export, even a lone Save, never shows an ad (try it as a photo too).
- **No ad ready (offline):** airplane mode from the Home tab, then exports 1 to 3: logcat shows `failed to load` or `nothing loaded, skipping`; the result screen opens with no wait and no spinner. Turn the network on, go Home (the tabs ask again) and export a fourth: the ad shows (due again, last shown still 0).
- **No fill:** if the network answers with no ad, the same as offline (`failed to load (3) ...`). Not reproducible with Google's test unit; the offline run covers the same code path.
- **Background during the show window:** start export 3 (an ad is due), press Home right away and wait for the notification "Saved". Back in Memix the Exported screen is there, no ad came up (logcat: `app not in front, skipping`), and the ad is kept: finish export 4 in front and it shows.
- **Background during the ad:** at the ad, press Home, reopen Memix from the recents: the ad is still up; close it; Exported appears. Rotate once with the ad up: the same.
- **Kill switch and cap from Remote Config:** in the Firebase console set `interstitial_enabled` false (publish), force-stop, start, wait a few seconds for the fetch (the app fetches and activates at start; the next read sees the new value; a release build fetches at most once an hour and a debug build each time (P6-17), so test on a debug build), and run three exports: no ad, and logcat shows `not due (... enabled false)`. Set it true again and `interstitial_every_n_exports` to 5: the ads come after export 5 and 10. Set it to 2: it is held to 3 (the 1-in-3 rule), so the ads come after exports 3, 6 and 9.
- **No ad in an editor:** while editing, in the Export sheet and on the Exporting screen of a first or second export, no ad appears. An ad never loads from an editor: logcat shows `loading` only after arriving on a tab or on a result screen.
- **Consent:** in an EEA geography (`--es memix.consentGeography eea`) before answering the form, no `loading` line; after answering (consenting or not) lines appear. A "no" still gets a limited-ads sample ad.
- **Cancel and back at the ad (video):** tap Cancel and press back as the ad opens (the job is Done): nothing happens, no "Stop exporting?" sheet.
- **TalkBack:** with the ad up there is no second "100 percent" and no focus move on Memix's screen; focus lands on the Exported title only after the ad closes.
- **Running export:** start a video export, press Home, reopen Memix: logcat shows no `loading` while it runs.
- **Memory:** after 10 exports with 3 ads, LeakCanary reports no leaked activity (the ad and the activity are released).

### Known limits
- No analytics event for interstitials: the PRD lists none (choice for the owner).
- An ad that is due but not loaded (poor connection) is skipped, never waited for, so a phone with slow fill sees fewer than 1 ad in 3 exports.
- The first export on a fresh install has no ad loaded anyway (nothing is requested before the first Home entry after consent).
- A Remote Config change applies after the next app start that completes its fetch (activation applies to the next read; release builds fetch at most once an hour, P6-17).

### 4. Screenshots for the designer (`docs/ux/reviews/P5-03/`, QA items)
(a) video Exporting at 100% with the sample ad over it; (b) video Exported right after the ad closes; (c) the photo screen at the ad's close moment (canvas only, no spinner), then the picture fading in (200 ms; 120 ms with reduce motion); (d) photo Exported with the picture; (e) offline: Exported appears at once with no spinner; (f) a failed photo save: the sheet's failure state unchanged, no ad, no empty screen.

## P5-02 · Rewarded ad on the Export sheet

Done when: a completed ad produces one watermark-free export. Spec: `docs/ux/specs/P5-02-rewarded-watermark-row.md`. Logcat tag `MemixAds`. Debug and benchmark builds serve Google's test rewarded unit.

### 0. What was checked without a device
- JVM harness (scratchpad, 37 checks, not in the repo): reward held from the tap into the job; spent only by the job that held it; failed, cancelled and Try-again exports; reward earned during a running export not spent by it; second grant does not stack; photo Copy spends it, a refused clipboard keeps it; every row state (Available, Loading, Done, Closed early, No fill, Offline); consent form first when unanswered, No fill when closed without consent; preload only after `canRequestAds`, never while a reward is held or an export runs; the 5 s retry window; one attempt at a time; no interstitial after a rewarded export and the cap unchanged; `watermark_removed {editor}` once per ad.
- Desktop renders of every state at 100% and 200% in en, es, hi (and id, pt): `docs/ux/reviews/P5-02/`.
- Not run: any ad on a device or emulator (cloud session). Everything below is for the device pass.

### 1. Set up
`adb install` a debug or benchmark build; the phone online. Open a video draft with a clip, and a photo draft. Optional: `adb shell am start -n app.memix/.MainActivity --es memix.watermarkReward clear` for a clean start.

### 2. Video: one completed ad, one export (Done when)
1. Export: the row reads "Memix watermark / Watch a short ad to remove it from this export" with a Quiet Remove (play icon); Export video is the only blue button. Logcat: `rewarded: loading`, `rewarded: loaded`; no ad is on screen.
2. Tap Remove: the test ad takes the screen. Watch it to its end, close it. Back on the same sheet, same settings: "No watermark on this export" with a check, one Confirm tick, no button. Logcat `watermark_removed` in DebugView with `editor=video`.
3. Close the sheet and open it again, then open another draft's sheet: still Done. Change resolution and frame rate: still Done.
4. Export video: the exported file has no "Memix" mark (frame check with ffprobe or a gallery look). After it: the interstitial does not come up even if one is due (choice).
5. Open the sheet again (or Try again / Export again from the result): Available, Remove offered, and the next export has the mark.

### 3. The reward is kept or spent correctly
- **Failed export keeps it:** earn it, make an export fail (full phone, or the P1-12 failure hooks), the row still says Done on the sheet, Try again exports without the mark and then spends it.
- **Cancelled export keeps it:** earn it, start an export, Cancel at 40%: back in the editor the sheet shows Done; the next export has no mark.
- **Process death loses it:** earn it, force-stop, reopen: Available again (accepted, one ad).
- **No stacking:** while Done, Remove is not offered; `--es memix.watermarkReward grant` then the sheet shows Done as well.
- **Interstitial:** do the 10-export run of P5-03 with a rewarded export in the middle: the rewarded ad is not counted, the export that used the reward counts, no interstitial follows that export, and a due one comes after the next.

### 4. Photo editor
Same states with "picture" lines. Save and Copy each spend it: earn, Copy (toast), open the sheet: Available; earn, Save: the picture in the gallery has no mark, the Exported screen opens, the next Save has it. A GIF Save is also mark-free with the reward. While Saving the row is not drawn.

### 5. Every row state
- **Loading:** slow network or just after the sheet opens, tap Remove at once: the button reads "Loading ad..." (grey, taps ignored), the ad comes up when ready, or after 8 s: No fill.
- **Closed early:** close the test ad before its reward point: the early line and Remove again; a second tap shows a new ad (within 5 s the label shows Loading and waits).
- **Offline:** airplane mode, Remove: "You're offline..." and Try again, no ad requested. Network back, Try again.
- **No fill:** block the ad host or use a network that returns no ad: "No ad is available right now..." and Try again.
- **Consent unanswered** (`--es memix.consentGeography eea` before answering): Remove shows Google's form first, then the ad; declining everything: the row looks like Available, the ad (limited) shows with no extra copy; closing the form with no answer: No fill.
- **Reopen:** a Closed early or No fill line is gone when the sheet opens again; a silent request runs.

### 5b. Ad must not come up over an export, two exports at once
- **Remove, then Export within 2 s** (slow the network so Loading lasts a few seconds): tap Remove, then Export video (or Save, Copy). The Exporting screen or Saving state shows and no ad ever appears; logcat `attempt cancelled before the ad came up`. Back on the sheet afterwards the row is Available.
- **Remove, then close the sheet or leave the editor** while it says Loading: no ad appears later over Home or another screen.
- **Remove, then consent form up, then Export** (EEA, unanswered): same.
- **Two exports at once:** earn the reward, start a video export, go back to the editor's photo draft (or the other way) and Save: only the first export is mark-free; the second has the mark. Cancel the first: the reward is back, and the next export is mark-free.

### 5c. A late ad
Throttle the network so the test ad takes more than 5 s to come up after Remove. The row says No fill. When the ad does appear, watch it to the end: logcat `watermark_removed` (DebugView, once); the row shows Done if the sheet is still open, or on the next open if it was closed; the next export is mark-free. Close a late ad before its end: nothing is granted, the row stays No fill. A reward already held does not stack.

### 6. No ad anywhere else
Nothing shows when the sheet opens, in the editor, on the Exporting screen or while a photo saves. `rewarded: loading` never appears while an export runs.

### 7b. Designer's device states (docs/ux/reviews/P5-02/REVIEW.md)
1. Available in video and photo ("picture"). 2. Loading ad on a slow network (TalkBack speaks it), then the ad, then Done with a 20 dp check. 3. Closed early. 4. No fill and Offline. 5. Done then export: no mark; the next has it; cancel keeps the reward. 6. TalkBack after the ad closes: where focus lands, and that Done reads the title and "Only this time..." line; if focus lands on nothing, add a focus requester on the Done column. 7. Photo Saving: row gone, Copy and Save do not jump. 8. es and hi at 200% font: row wrapped, button under the text and lined up with it, Export reachable. 9. No interstitial straight after a rewarded export; no ad anywhere else.

### 7. Debug hooks
`--es memix.watermarkReward grant` and `clear` (debug and benchmark only): logcat `Watermark reward debug: grant, held true`.

### 7b. Designer's device states (docs/ux/reviews/P5-07/REVIEW.md)
- D1. About sheet with the live Credits row; open Credits; Back lands on Home, About closed, focus back on the About button.
- D2. Index at 100% English and 200% Hindi (rows grown, scrolls).
- D3. TalkBack through one catalog row, its Source link, the search field (the typed text is announced: the field sets a contentDescription, confirm it doesn't hide the text) and "list, N items".
- D4. Meme sounds: loaded (title, credit, label, Source); loading over 300 ms on a throttled network at 200% (the status line is under the note and visible, the column scrolls); "Loading more credits…"; a forced page failure with Try again; offline with no saved copy; offline with a saved copy (strip); a server error with a saved copy (the "Couldn't refresh the list" strip); a live partial list that loses the network shows only the footer, never the "saved on this phone" strip.
- D5. Software list really A to Z, no GPL or LGPL entry, MediaPipe and its model present, search by name and by license; MIT and BSD rows show a "Copyright (c) ..." line on their page (protobuf: Google Inc.).
- D6. Fonts (8 rows), an OFL page and an Apache page: the copyright line and the text each appear once, selectable, scrolling, wrapping at 200%.
- D7. Search: a match, "No credits match" with Clear search, Back clears the query before leaving.
- D8. Empty section; the completeness count.
- D9. Reduce motion on: the screen push is a 120 ms fade.
- D10. A 400-row list scrolls at 60 fps (owner's phone).
- The loading bars appear at once (the spec says after 300 ms): if a fast load flashes them on a device, gate them behind a 300 ms delay.

### 8. Screenshots for the designer (`docs/ux/reviews/P5-02/`)
Device shots to replace the desktop renders: Available (video and photo), Loading, Done then the exported frame, Closed early, No fill, Offline, Hindi at 200%.

### Known limits
- The Done title is not given accessibility focus when the ad closes (the live region announces it); no programmatic focus call exists in common Compose code.
- An ad that shows later than 5 s after the tap shows No fill on the row, but is still earned if watched to the end (see 5c). The SDK cannot cancel a show, so it may appear late over what is then on screen.
- The photo sheet's row disappears while Saving, so the sheet shortens for a second or two (as the spec says).
- iOS: `IosAds` over Google Mobile Ads (P7-08a2).

## P5-07 · Credits and licenses

Nothing here has run on a device yet. Spec: `docs/ux/specs/P5-07-credits-and-licenses.md`; build notes: TECHNICAL_DESIGN -> Credits and licenses (P5-07). Needs a build with Supabase settings in `local.properties` (without them the catalog lists show the "Can't load credits" state, which is also a check).

### 1. Way in and out (TOP)
Home -> More -> About: the Credits row is there (it was hidden before). Tap it: the sheet closes and the index slides in (320 ms; with reduce motion a 120 ms fade). Back from the index lands on Home. Each section opens, back returns one level. The index fits 360 x 640 at 100% font; at 200% it scrolls.

### 2. Completeness against the catalog (the Done when)
1. In the Supabase SQL editor (owner or QA; read-only): `select count(*) from sounds where is_active and btrim(coalesce(credit,'')) <> '';` and the same for `templates` and `sticker_packs`.
2. Open each section with a connection and wait for "Loading more credits…" to go. Compare the number of rows: scroll to the end, or TalkBack announces "list, N items" on the list. The three numbers must equal the three counts.
3. Spot-check three CC-BY sounds from the Sounds tab's details sheet: the credit line there equals the line in the list, character for character (quotes, accents and emoji included).
4. Add a CC-BY test sound in the dashboard (is_active true, a credit): leave the screen and open it again with the network on: it is there with no app update. Switch it off in the dashboard: it is gone after the next open.
5. A row whose `source_url` is `own:...` or `http://...` shows no Source button; an `https://` one does, and it opens the browser. A row with a credit of only spaces is not listed.

### 3. Offline and states
- First open with the network on, then airplane mode and open again: the saved list shows with the strip "You're offline. Showing the list saved on this phone."
- Clear the app's data, airplane mode, open a section: "Can't load credits", "Connect to the internet, then try again", Try again; turn the network on and tap it: the list loads.
- Throttle the network (or `adb shell cmd netpolicy`): a first open with no saved copy shows six grey bars and "Loading credits…" after about 300 ms; with more than 500 credited rows the first page is readable with "Loading more credits…" at the end, and searching says "Searching what's loaded so far."
- Break the second page (airplane mode on after the first page appears; needs more than 500 rows, or a debug page size): footer "Couldn't load the rest of the list." and Try again.
- A catalog with no credited item in a section: "No credits needed yet".
- Rotate and return from another app: the list keeps its search text and place.

### 4. Search
- Type part of a title or part of a credit ("freesound"): the list narrows as you type, A to Z. A query with no match: "No credits match", the text you typed and Clear search. The X in the box clears. Back clears the text first (keyboard closed), then leaves.
- Fonts has no search; Open-source software has.

### 5. Fonts and software
- Fonts: 8 rows (Anton, Baloo 2, Kalam, Poppins, Rozha One, Space Grotesk, Space Mono, Teko), each "SIL Open Font License 1.1"; a tap shows the copyright line and the full OFL text, selectable (long-press).
- Open-source software: about 265 rows in a release build, each with license and version; search "mediapipe": MediaPipe Tasks Vision (Apache-2.0) and "MediaPipe selfie segmentation model" (Apache-2.0, The MediaPipe Authors (Google)). Open one Apache row: the whole Apache text. Play services rows show a sentence with the terms' address (Google publishes no text in the POM). No row says GPL or LGPL.
- Works in airplane mode with no saved copy.

### 6. Build checks (the GPL gate)
- `./gradlew :androidApp:exportLibraryDefinitionsRelease` is green. Add `implementation("org.mariadb.jdbc:mariadb-java-client:2.7.9")` (LGPL) to `:androidApp` dependencies: the task fails with "Detected usage of not allowed licenses ... LGPL-2.1". Remove it. Proved on 14 Dec 2026 on the CI path with the configuration cache on: `assembleDebug` and `bundleRelease -Pmemix.mappingUpload=none -Pmemix.catalogConfig=none -Pmemix.adsConfig=none`, each twice, the second time a cache hit ("Reusing configuration cache"): all four failed with "Detected usage of not allowed licenses! -> License: LGPL-2.1 ... org.mariadb.jdbc:mariadb-java-client" (a first release attempt hit a 429 on the jar download, which is not the gate, and was repeated). The dependency was removed afterwards. Any model file (`.tflite`, `.task`, `.bin`) under a module's `src/*/{assets,resources,composeResources}` with no manifest entry also fails the build.
- Copy a `.ttf` into `core/designsystem/src/commonMain/composeResources/font/` without a manifest entry: any build of `:androidApp` fails "Font files with no license entry". Remove it.
- The release bundle contains `assets/credits/bundled_notices.json` and `res/raw/aboutlibraries.json` (resource shrinking must keep it): open the release build's Open-source software list; it must not be empty.

### 7. TalkBack and 200% font
- Index: the title is a heading; a row reads "Meme sounds, Who made the sounds in the library, button".
- A list row reads title, credit, license in one stop; "Source: <title>" is a separate stop and opens the browser. The list says "list, N items". The strip and footer states are announced when they appear.
- 200% font, Hindi: nothing cut, Source drops under the credit line, rows grow.

### 8. Screenshots for the designer (`docs/ux/reviews/P5-07/`)
Desktop renders are in the folder; replace them with device shots: index, Meme sounds loaded, loading, offline with saved copy, offline with none, empty, search match and none, Fonts, software, a license text page (Apache-2.0 and OFL), Hindi at 200%.

### Known limits
- Search does not look at titles in other languages than the app's and English fallback.
- No page-size switch for hand tests: a second page needs more than 500 credited rows in one section.
- Google's own libraries show a link sentence in place of a license text.
- iOS: `iosLicenseNotices` (P7-08a1, Swift packages added in P7-08a2); the catalog lists work on iOS as written.


## P5-05 Share row

Build `:androidApp:installDebug` (debug logger prints `share_target` in logcat, tag MemixAnalytics). Test phone needs TikTok, Instagram, WhatsApp and YouTube; repeat the "not installed" checks after uninstalling each.

### 1. Each target with the app installed (video)
- Export a video. The Exported screen shows "Share to" and six tiles in the order TikTok, Instagram, WhatsApp, Shorts, Gallery, More, with each app's own icon.
- Tap each app tile: the app opens with the exported video attached (TikTok: its post flow; Instagram: its Feed/Reels/Story choice; WhatsApp: chat picker; YouTube: upload). Back returns to the Exported screen as it was. Logcat: one `share_target` with the matching value (`tiktok`, `instagram`, `whatsapp`, `youtube_shorts`).
- One tap opens the app once (tap twice fast: one launch).

### 2. Not installed
- Uninstall one app at a time (or use an emulator without them): its tile is absent, others keep their order and fill from the start. With none of the four, only Gallery and More show.
- With the screen open, uninstall an app from Settings and come back: the tile is gone on return. Install one while away: it appears (fade) on return.
- Android 10, 11 and 14: the tiles show on 11 and 14 (the `<queries>` block); the merged manifest has it.
- WhatsApp Business only: the WhatsApp tile opens Business.

### 3. TikTok in Indonesia
- On a phone or profile with `com.ss.android.ugc.trill` (Indonesian TikTok) and not `musically`: the TikTok tile shows and opens it with the file.

### 4. Shorts landing (decision 9A)
- Tap Shorts with the YouTube app: note where it lands (Shorts upload, a generic upload, nothing). If not Shorts, report to the owner: relabel to "YouTube" (strings `share_shorts`, `share_shorts_a11y`).

### 5. Photo
- Export a photo (JPG, then PNG, then GIF): the row has no Shorts tile; other tiles as installed; each opens with the picture.

### 6. Gallery
- Tap Gallery: the saved file opens in the phone's gallery app; logcat `share_target gallery`. On a phone with no viewer (or force-disable the gallery app): the toast "Couldn't open your gallery. Your file is saved in the Memix album." and no event.

### 7. More
- Tap More: the system share sheet titled "Share your meme"; choose Messages or Drive: the file arrives; `share_target more`. No toast on failure (nothing to try).

### 8. Failed launch
- Force a failure (disable an app after the check, with the screen open, via `adb shell pm disable-user <package>`): tap its tile: toast "Couldn't open X. Try More instead.", the tile leaves, no `share_target`. Back on the screen after a resume the tile returns if the app answers again.

### 9. Analytics value
- Logcat shows exactly one `share_target` per successful tap with `target` one of tiktok, instagram, whatsapp, youtube_shorts, gallery, more. With analytics switched off in About, nothing is sent.

### 10. Small phone, large font, TalkBack
- 360 x 640 emulator: six tiles, the result keeps about 40%, the screen scrolls to Make another and Done, nothing cut. 360 x 800: no scroll expected (QA measures).
- 200% font in Spanish and Hindi: two columns, labels not cut, footer reachable.
- TalkBack: "Share to", then each tile "Share to TikTok" ... "Open in your gallery", "More ways to share"; the toast is announced; hidden tiles are not announced.

### 11. Leak and speed
- Open and leave the Exported screen five times: LeakCanary quiet. The row appears with the result (no visible jump after reveal).

### 12. Designer's device states (REVIEW.md)
- Real icons, no share-glyph flash on app tiles while they load.
- Uninstall one app and return: the others keep their order and the right icons; a failed launch hides that tile until the next resume.
- One pass at about 130% font as well as 200%: 2 columns, labels whole, footer reachable.
- Reveal of the row after export: no visible jump of the footer.

### Known limits
- The row is empty for the first few milliseconds while the phone is asked; it is asked as soon as the file is saved, so it is normally ready before the result shows.
- A failed More launch shows no toast.
- Where Instagram, TikTok and YouTube land after the share is their choice; Memix only hands over the file.
- Screenshots are desktop renders in `docs/ux/reviews/P5-05/` (stand-in icons); device shots replace them at QA.

## P5-06a · Final translation pass

Nothing here has run on a device yet. The check that catches missing or untranslated strings runs in the build (TECHNICAL_DESIGN -> Translation check (P5-06a)); these are the look-and-fit checks only a phone can do. Set Settings -> Display -> Font size to the largest **and** Display size to the largest (the 200% case), on a 360 dp wide phone or the emulator at 360 x 640, then switch the app language from About -> Region and language (or Android 13+ per-app language) to each of id, es, pt, hi.

### 1. Strings that grew (all four languages, font 200%)
Nothing may be cut off, overlap a neighbour or push a button off the screen. Tick each screen once per language:
1. **Video editor bottom tool bar**: es "Agregar multimedia", "Acortar"; id "Persingkat", "Hapus latar", "Lepas audio", "Sesuaikan"; pt "Aparar", "Separar áudio"; hi "रिप्लेस". The bar scrolls; each label must stay on its own tile (one or two lines, never clipped).
2. **Photo editor tool bar and empty canvas card**: es "Agregar foto", "Globo"; hi `photo_empty_body` (the longest empty-canvas sentence, about 8 characters longer than before); id `photo_empty_body`.
3. **Transitions and effects tiles** (Video editor -> Transition, Effects): es "Empuje izquierda", "Barrido derecha", "Paso borroso", "Cambio pixelado"; pt "Empurrar à esquerda", "Cortina para baixo", "Mergulho no branco", "Desfoque inclinado". The pt tile names and four others are over their spec budget by 1 to 3 characters (the list is in `docs/ux/localization/review/<lang>.md`, "Strings over their character budget"); judge whether they wrap to two lines cleanly. Write down any that clip.
4. **Export screens**: Exporting, Exported and the encoder-failure screen with "Export at 720p" in hi (`export_progress_title` "एक्सपोर्ट हो रहा है" is 19 characters in a 14 character headline slot: confirm it wraps to two lines and the progress bar stays visible), es, pt, id. The share row labels, "Concluído" (pt) and "Selesai" (id) buttons.
5. **WhatsApp packs**: es "Paquetes de WhatsApp", "Preparando tu paquete · 3 de 10", "Agregar a WhatsApp"; pt "Adicionar ao WhatsApp" (1 over budget).
6. **Credits, Region sheet, About sheet**: the longest notes (`credits_note`, `region_note_outside`, `about_analytics_body`) in hi and pt.
7. **Sounds**: the tab bar (Tren, Lokal, Global, Favorit, Suaraku) in id; "Sonidos de memes" title in es.

### 1b. Tiles and bars that were not rendered on the desktop (designer's review)
At font and display size 200%, check that every label wraps to two or three lines without being clipped, and that the strip or grid stays scrollable:
1. **pt transitions strip** (Video editor -> Transition): "Empurrar à esquerda", "Empurrar para cima/baixo", "Cortina para baixo", "Cortina à direita", "Mergulho no branco/preto" (up to 19 characters; budget 20, three lines at 200%).
2. **es effects grid** (Video editor -> Effects): "Desenfoque inclinado", "Desenfoque radial", "Grano de cine", "Cambio pixelado" (budget 24, three lines at 200%).
3. **id Censor panel** (Photo editor -> Censor): "Persegi panjang", "Balok hitam", "Piksel", "Buram" (budget 16; tiles widen and wrap).
4. **pt and id sticker pack bottom bar**, at 100% **and** 200%: pt "Adicionar ao WhatsApp" (21, budget 22), id "Tambahkan ke WhatsApp" (21, budget 22), the "Preparando seu pacote" progress line, and the Done button ("Concluído" / "Selesai").
5. **hi Exporting heading**: "एक्सपोर्ट जारी" must stay on one line at 200% (the old text wrapped to two).
6. Fill the canvas image toast with a real ratio: delete the background image file in a draft and open it; "%1$s" shows "9:16", not a name.

### 2. Reading check (any one language, 5 minutes)
Open the editor in es: look for the words the read-through changed ("Agregar", "paquete", "globo", "Configuración", "audífonos"): none of "añadir", "pack", "bocadillo", "ajustes", "móvil", "vídeo" should show anywhere. In pt: "Espelhar" for flip, "Inverter" only for Reverse, "cursor" everywhere for the playhead. In id: no "HP", "Reset", "timeline".

### 3. Screenshots for the designer
Take one screenshot per tick above at 200% (360 x 640) into `docs/ux/reviews/P5-06a/device/<lang>-<screen>.png`. Desktop renders of the export screens and of the longest shared strings, for en, id, es, pt and hi at 100% and 200%, are in `docs/ux/reviews/P5-06a/`.

### Known limits
- Hindi budgets are counted in code points, the safe upper bound; a conjunct-heavy line is taller than its count suggests, which is what the 200% check is for.
- The renders are stand-ins built from the real layout pieces and the real string resources; the full editor screens were not rendered on the desktop.

### Sound report note hint (P5-04 follow-up)
Details (optional) in a sound's Report pane: under the field the line "Don't include personal details." (check id, es, pt, hi). TalkBack on the field reads the label then the hint, and does not read the line a second time.
