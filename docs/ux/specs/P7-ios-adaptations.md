# iOS adaptations · P7-02a (and the P7-08a1 share row, P7-08a2 prompts)

> **Draft for build, 17 Dec 2026.** One note for the whole iOS port, not per-screen specs: it lists only what **changes on iOS** against the Android specs. Everything not mentioned is identical (layouts, tokens, tiles, copy, analytics). Owner decisions 2A (manual signing), 3A (share row) and 4A (tracking prompt asked once, no pre-screen) are taken as written in `docs/pm/proposals/2026-12-16-phase-7-kickoff.md`. Questions at the end carry a recommendation each and the note is built on them.
>
> **No Mac or iPhone was available to the designer.** Apple behavior below is from Apple's documentation as known to the designer, not from a device. Every claim marked **Unverified** is checked by the engineer at ticket start or by the owner at P7-02b / P7-08b, and reported back here.

Read first, not repeated: `P5-05-share-row.md`, `P5-01-consent-privacy-and-about.md`, `P1-12-export.md`, `P3-11-region-sheet.md`, `P3-08-voiceover.md`, `P1-06-clip-edits-and-audio.md` (haptics), `DESIGN_SYSTEM.md` → Motion.

## 1. App shell

### 1.1 Language
- **Apple's rule:** a language other than the system's is chosen in **Settings → Memix → Language**, which iOS shows when the app declares several localizations (`CFBundleLocalizations`: `en, id, es, pt, hi`; **Unverified:** that the single `pt` folder matches `pt-BR` phones, and that Compose Multiplatform resources follow the per-app language without extra code). The HIG discourages an in-app language picker (Guidance), and the system pieces Memix shows (the photo picker, the share sheet, permission dialogs, the keyboard) follow the **system or per-app language, not an in-app override**, so an in-app switch would leave a half-translated screen.
- **Decision (Question 1, recommended A):** on iOS the **Language group of the Region sheet is one row, not the tile row.** Everything else in P3-11 stays (Region tiles, notes, Continue and Save, `onboarding_complete`).
  - The row: `surface-raised`, `radius-md`, `nav-row-height`, `space-3` under the heading "Language". Title: the **current language in its own script** (English, Bahasa Indonesia, Español, Português, हिन्दी) in `body-strong` `text`. Subtitle: "Change in Settings" (`region_language_settings`) in `label` `text-secondary`. No chevron (it leaves the app: the click label is `about_open_settings_a11y`, as the About sheet's policy row does).
  - Tap: opens `UIApplication.openSettingsURLString` (Memix's page in Settings). iOS then **relaunches the app** when the language changes (**Unverified:** observed behavior; the draft is autosaved 500 ms after the last change, so nothing is lost). On return the app is simply in the new language: no toast, no reload animation, no event.
  - **First run:** the row is shown with the language iOS already picked. The note `region_note_language` ("Memix isn't in {language} yet, so English is selected") stays valid: iOS falls back to English by itself, and the note names the phone's first language.
  - **The app's "language button"** is Home's region button (P3-11): on iOS it opens the same sheet, and the Language row is the way to the Settings page. No other control changes language.
- `region_change` does **not** fire for a Settings change (no Save happened). `onboarding_complete.language` reports the language the app is running in.
- The P3-11 row "iOS until P7-02: Language group left out" is replaced by this section.

### 1.2 Orientation, device
- **Portrait only, iPhone only** (Question 4): `UISupportedInterfaceOrientations` = portrait; target family iPhone (iPad then runs it in compatibility mode; PRD: no tablet layouts in v1). Everything in Memix, not only the editors, is designed for portrait; landscape is not offered anywhere, including the result players (no full-screen player in v1).
- No rotation animation or "rotate your phone" state exists.

### 1.3 Idle timer (auto-lock)
- The screen must not lock while Memix is doing work that **pauses when the app leaves the foreground** (auto-lock counts as leaving). `isIdleTimerDisabled = true` on:
  - the **Exporting** screen (the whole export; see section 5),
  - **voiceover recording** (countdown to stop),
  - **preview playback** in the editors and the Exported player, only while playing.
- Back to `false` when that state ends, the screen is left, or the app goes to the background (set in `onDisappear` and on `didEnterBackground`; a leaked `true` keeps the phone awake forever, so QA checks it by waiting out the auto-lock after each).
- Editing with a paused preview does **not** hold the screen awake: the user's own auto-lock applies, and autosave has already run.

### 1.4 Safe areas and the home indicator
All values come from the system insets; **no new token** (an inset is not a design value).
- **Top:** the top bar (close, ratio pill, Export; Home's wordmark row) starts **below** the status bar / Dynamic Island inset. Only `canvas`/`stage` backgrounds extend behind it.
- **Bottom:** the **tool bar, Primary buttons (Export video, Continue, Save, Done), the share row and sheets add the bottom inset** (about 34 pt on Face ID phones) to their own padding; their fill (`surface`, `canvas`) runs under the home indicator to the screen edge. A button is never placed in the inset. The Primary stays inside thumb reach: the inset moves it up, never the other way.
- **Sheets** (standard and blocking) rise to the screen edge; content padding = `space-4` + bottom inset; the grabber/close rule is unchanged.
- **Sides:** no side insets in portrait on iPhone.
- **Keyboard** (caption and name fields): content is lifted by the keyboard height (`imePadding`), the bottom inset is **not** added on top while the keyboard is up.
- **Edge gestures on iOS:** a drag that starts within the **bottom ~20 pt** can trigger the home swipe and a drag from the **left edge** can trigger swipe-back (1.5). Timeline and trim-handle drags that begin there may be eaten by the system: keep **no draggable control in the bottom inset** and keep the first trim handle at least `space-4` from the screen edge (it is, by the editor's gutters; QA tries a trim at the left edge at P7-02b).

### 1.5 Back: swipe-back vs the Android back gesture
Android's back (button or gesture) closes the top layer: sheet, panel, then screen. iOS has **no back key**: the left-edge swipe pops a pushed screen, a downward drag closes a sheet, and VoiceOver users have a two-finger scrub (Escape). Rules:
1. **Every layer has a visible way out** (close button, back chevron, Done, scrim tap). Nothing may close **only** by the back key. This is already true in the specs; the engineer checks every `BackHandler` has a control.
2. **Pushed browse screens** (Sounds, Templates, Drafts, Credits): edge swipe-back **on**, with the platform's own interactive pop animation. The back button keeps the Android icon (`arrow_back`); one icon set across platforms (a chevron would be a second asset for no gain).
3. **The editors and the Exporting screen: edge swipe-back off.** Timeline scrolling, trims and reorder drags use horizontal drags that start anywhere, including at the edge, and an accidental pop during an export is costly. Leaving is the top-left close button.
4. **Editor exit has no confirmation** (as Android: autosave on every change, P1-04). The only two confirmations stay the same: **Leave anyway** when a save is failing (P1-04) and, on Android only, "Stop exporting?" (P1-12). **On iOS "Stop exporting?" is not built:** the Exporting screen has no back gesture, and **Cancel** is an explicit button (P1-12: deliberate tap, nothing but time lost).
5. **Sheets** close by drag down, scrim tap and their close button, as specified; the **blocking** Region sheet has none of these (Continue only; there is no back key to map).
6. **Accessibility escape:** the VoiceOver Escape gesture (`accessibilityPerformEscape`) does what Android back does for that layer: closes the sheet or panel, pops the screen, and on the first-run sheet runs Continue.
7. Unsaved-state sheet and toasts: unchanged.

### 1.6 Status bar
- Dark app: **light status bar content** on every screen (`UIStatusBarStyle.lightContent`; `UIViewControllerBasedStatusBarAppearance` off or one style in the hosting controller). The bar is **never hidden**; time, battery and the Dynamic Island stay visible, and `canvas` shows behind them.
- Over a `scrim` (sheets) the bar keeps its style; nothing dims it separately.

### 1.7 What does not change
Touch targets stay **48 dp** (Apple's minimum is 44 pt; larger is fine), `radius-*`, `shadow-*`, the five-language rules and the Hindi display face. Fonts are bundled resources: nothing is added to `UIAppFonts`.

## 2. Permissions and Info.plist purpose strings

`InfoPlist.strings` goes in `en.lproj, id.lproj, es.lproj, pt.lproj, hi.lproj`. **Apple's rule:** a purpose string must say, in plain words, **what Memix does with the access**; vague text ("to improve your experience") is a common App Review rejection (Guidance). Never name a permission Memix doesn't use: an unused string invites a review question.

| Access | Key | Needed? | Why |
| --- | --- | --- | --- |
| Save to Photos | `NSPhotoLibraryAddUsageDescription` | **Yes** | The export is written with **add-only** authorization (`PHAccessLevel.addOnly`). Asked at the first save, see 2.1 |
| Read the library | `NSPhotoLibraryUsageDescription` | **No: do not add it** | **PHPicker** runs out of process and needs no permission (the same promise as Android's photo picker, P1-02). Memix reads only what the user picks |
| Microphone | `NSMicrophoneUsageDescription` | **Yes** | Voiceover (P3-08). Asked on the first **Record** tap through `AVAudioApplication`, never before |
| Tracking | `NSUserTrackingUsageDescription` | **Yes** (AdMob) | The ATT prompt, section 3 |
| Camera | none | **No** | Camera recording is not in v1 |
| Notifications | no plist key | n/a | The system's own dialog, no custom text; asked as on Android (2.1) |

### Purpose strings (copy)
Budget: **120 characters** in any language (the dialog shows about four lines; HIG keeps these short). Tone: plain, "Memix" first, no promise Apple can't verify. The PM's P7-10a drafts the App Store tracking paragraph and **should reuse the tracking line below** so the two never disagree.

| Key | English | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- |
| `NSPhotoLibraryAddUsageDescription` | Memix saves your finished memes and videos to your Photos. | Memix menyimpan meme dan video jadimu ke Foto. | Memix guarda tus memes y videos terminados en Fotos. | O Memix salva seus memes e vídeos prontos em Fotos. | Memix आपके तैयार मीम और वीडियो को फ़ोटो में सेव करता है। |
| `NSMicrophoneUsageDescription` | Memix uses the microphone only while you record a voiceover. | Memix memakai mikrofon hanya saat kamu merekam voiceover. | Memix usa el micrófono solo mientras grabas una voz en off. | O Memix usa o microfone só enquanto você grava uma narração. | Memix माइक का इस्तेमाल सिर्फ़ तब करता है जब आप वॉइसओवर रिकॉर्ड करते हैं। |
| `NSUserTrackingUsageDescription` (reworded 22 Dec, P7-10a: names the advertising ID) | Memix uses your advertising ID to show ads that fit you better. Memix works the same if you say no. | Memix memakai ID iklanmu untuk menampilkan iklan yang lebih cocok. Memix tetap berfungsi sama jika kamu menolak. | Memix usa tu ID de publicidad para mostrarte anuncios más afines. Memix funciona igual si dices que no. | O Memix usa seu ID de publicidade para mostrar anúncios mais relevantes. O Memix funciona igual se você recusar. | Memix आपकी विज्ञापन आईडी से आपको ज़्यादा काम के विज्ञापन दिखाता है। मना करने पर भी Memix पहले जैसा ही चलता है। |

Translator notes: "Photos" is **the name of Apple's app** (iOS shows Foto, Fotos, Fotos, फ़ोटो): use the name the target language's iPhone uses. "Voiceover" here means the user's own recorded narration (use the same word as `voiceover_*`), not the VoiceOver screen reader. The tracking text must not offer a reward or pressure the user (Apple's rule: the string explains, it doesn't incentivize).

### `checkTranslations` (request, P7-02a)
Extend it to read each `*.lproj/InfoPlist.strings`: all three keys present in all five languages, none empty, no key outside the list above, ≤ 120 characters. The PM asked for this; the engineer builds it.

### 2.1 When each is asked (in context, never at launch)
- **Photos (add-only):** at the **first Export video**, right after the Exporting screen shows, before the notification question. The export already runs behind the dialog. Asking at the end is not an option: if the user left the app, a dialog can't show and the save would fail.
- **Notifications:** at the first Export video too (owner, 21 Oct), **after** the Photos dialog closes: two system dialogs in a row, the one the feature needs first. Asked once; never again whatever the answer.
- **Microphone:** first tap on Record in Voiceover. After a refusal iOS never asks again: use P3-08's denied state (explanation and **Open settings**, which opens Memix's Settings page).
- **Photos denied** (the user said No): the export still finishes to a file inside Memix. The Exported screen shows: the result (playable), **no** status pill; in its place `export_photos_denied` in `body` `text-secondary` and a **Secondary "Open settings"** button (reuse `voiceover_open_settings`); the share row shows **More only** (the Photos tile is hidden). Nothing is lost: More sends the file. Coming back from Settings with access on: the screen saves the file at once and shows the normal pill. This is the one new error state iOS adds.

## 3. Tracking prompt (ATT), decision 4A

**Rule:** the prompt is a **system alert on a quiet Home**. It never shows over, under or between Memix's own overlays, and Memix never shows a custom screen before it.

First-launch order on iOS (extends P5-01's list; each step waits for the previous one to **close**):
1. Home composes at once; the UMP status check runs in the background (P5-01 rules 1 to 4, 3 s cap).
2. **UMP form** over Home, only where required (EEA, UK, Switzerland).
3. **Region sheet** (blocking, first run): rises when the form closes, or at the 3 s cap, as P5-01.
4. **ATT prompt:** **0.8 s after the Region sheet has closed** (the sheet's 200 ms exit plus a beat, so the dialog doesn't land on a moving screen), and only when `applicationState == .active` and the status is `notDetermined`. Shown by `ATTrackingManager.requestTrackingAuthorization`.
5. No ad request runs before step 4 has an answer (P5-02's Remove row and P5-03's interstitial keep their "consent first" rule).

- **EEA, UK and Switzerland use the same order:** UMP, Region sheet, then ATT. One rule for all regions, so the first run has at most **three** prompts and never two at once. (**Unverified:** Google's current iOS guidance for the order of ATT and the UMP form; the engineer reads it at P7-08a2. If Google requires ATT first, step 2 and 4 swap and **nothing else changes**.)
- **Later launches:** the prompt is never shown again by Memix; iOS itself doesn't re-ask once answered. If the status is still `notDetermined` (the user left before it showed, or the app was not active), it is tried again each time Home is free (same 0.8 s and active-app rules; amended at P7-08a2 review, 22 Dec 2026, was "next cold start") until the person has answered, and **only while the user is still on Home**, never in an editor or during an export.
- **Decline (or "Ask App not to Track", or tracking disabled device-wide):** nothing changes in the product. No toast, no second prompt, no pre-screen, no nag; ads load without the advertising identifier. The only trace is the About sheet's "Ad tracking" row (section 8), which the user can use to change their mind in iOS Settings.
- **Allow:** nothing visible either.
- **Analytics:** no event for the ATT answer (as P5-01: an event announcing a privacy choice would measure the choice).
- **Accessibility and motion:** a system dialog; nothing for Memix to do, and focus returns to Home's top.

## 4. Share row on iOS (decision 3A)

Amends `P5-05-share-row.md`. Same position, heading, tile look (`surface-raised`, `radius-md`, 72 dp, 3 equal columns), motion, `share_target` event and 1 s tap guard. **No Android package list applies.** The tiles are:

| Order | Tile | What it opens | Shown when |
| --- | --- | --- | --- |
| 1 | **WhatsApp** (conditional, see below) | WhatsApp's chat picker with the file | the app is installed **and** the test below passed |
| 2 | **Photos** (`photo` icon 24, `text-secondary`; replaces Gallery) | the Photos app | the file was saved to Photos |
| 3 | **More** (`share` icon) | the system share sheet (`UIActivityViewController`) | always |

- Order keeps Android's relationship (apps, then the place the file lives, then More): WhatsApp, Photos, More. With one to three tiles the row is **one row**, left to right; a hidden tile leaves no gap (P5-05). Photos and More always exist when the file is saved; More alone when Photos was denied (2.1).
- The tile icons are **neutral glyphs**, not the apps' own icons: iOS gives no API to read another app's icon. The WhatsApp tile uses the `share` icon at 24 dp in `text-secondary` and the word "WhatsApp" (P5-05's own fallback tile). No new icon, and no brand glyph drawn by us (P5-05 reasoning).
- **More** presents `UIActivityViewController` with the exported **file URL** (`video/mp4`, or the JPEG/PNG for photos), as a system sheet over the Exported screen. It lists whatever the user has installed (Instagram, TikTok, Messages, AirDrop, Save to Files, Telegram). It is the iOS answer to P5-05's TikTok, Instagram and Shorts tiles, which iOS can't open directly without SDKs (decision 3A, not 1A reversed). **Heading "Share to" stays** (it reads right above a row ending in More). Closing the sheet returns to the Exported screen as it was. `share_target` with `target: "more"` fires when the sheet is shown.
- **Photos tile:** opens the Photos app via the system URL `photos-redirect://` (**Unverified:** that it still opens the app on the current iOS; there is **no supported link to one asset**, so it opens Photos where the user left it, usually Recents, where the new video is first). If it can't open: toast `share_photos_failed`. The status pill on the same screen already says "Saved to Photos", so the tile is a convenience, not the proof. `share_target` `target: "gallery"` (the existing value: the event table has no `photos`; one value for "the phone's own file place").
- **Photos save behaviour:** the export is saved with `PHAssetChangeRequest.creationRequestForAssetFromVideo` (photos: `...FromImage`) under add-only access, **before** the Exported state shows (as Android). **No "Memix" album on iOS** (Question 2): putting an asset in a named album needs the app to find that album again, which is a read the add-only permission doesn't give (**Unverified**); the file lands in Recents, and Photos' own search finds it. The pill reads "Saved to Photos · 0:08 · 1080p".
- **WhatsApp without an SDK: unverified, and the tile ships only if it passes.**
  - What is known: `whatsapp://send?text=` takes **text only** (Guidance, WhatsApp's long-standing URL scheme); there is **no URL parameter for a file**. Community posts describe handing WhatsApp a copy of the file with a **WhatsApp-specific type** (`net.whatsapp.movie`, extension `.wam`) through `UIDocumentInteractionController.presentOpenInMenu`, but I found **no current official WhatsApp page**, and one report says it opens WhatsApp without attaching the video (Evidence: forum posts only, weak). Apple's own warning: `.mov` files failed to send as documents on some devices.
  - **Test (owner at P7-08b, five minutes):** with WhatsApp installed, tap the tile on a 15 s export. **Pass:** WhatsApp's chat picker opens with the video attached and playable. **Fail:** it opens empty, shows a document, or the video is sent as a file.
  - **On fail the tile is dropped** and the row is Photos and More (decision 3A's "if it works"). This is a build constant, one line; no Remote Config flag.
  - Installed check: `canOpenURL("whatsapp://")` needs `whatsapp` in `LSApplicationQueriesSchemes`. A tile never shows for a missing app (P5-05, owner decision 1A).
- **Never-installed and failures** follow P5-05: a failed launch gives the toast and hides the tile until the screen resumes.

## 5. Export in the background

Android keeps exporting in a foreground service with a progress notification. **iOS has no foreground service**, and iOS gives a backgrounded app only a short grace period (`beginBackgroundTask`, about 30 s, **Unverified**: the system decides and reports it as `backgroundTimeRemaining`). **GPU work from a backgrounded app is refused** (Unverified: it matters because the P7-04 compositor renders on the GPU). So iOS is built on one honest rule, whatever the engineer finds:

> **Memix exports while it is open, pauses when you leave, and continues when you come back.**

- **Exporting screen:** same layout as P1-12, with one line changed: `export_leave_ok_ios` replaces `export_leave_ok` ("You can leave Memix. Your video keeps exporting…" would be false). The idle timer is off (1.3), so the screen doesn't lock mid-export.
- **When the user leaves** (Home, app switcher, call, or lock):
  1. The engine **pauses at the next frame boundary** (cooperative: stops feeding frames) and holds the open `AVAssetWriter` as long as iOS lets it; the grace period (`beginBackgroundTask`, ended in its expiration handler) is used only to reach that clean point, and to finish the export if the engineer finds it can run without the GPU.
  2. If notifications are allowed, **one local notification** is posted (not a progress bar: iOS has none): **"Export paused" / "Open Memix to keep exporting."** If the export finishes inside the grace period instead, the notification is **"Your meme is saved" / "In Photos · 0:08 · 1080p"**. Tap: opens Memix on the Exporting or Exported screen.
  3. If the user comes back, the export continues from where it paused; progress is current; no toast, no extra tap.
- **If iOS suspends and then ends the app** (memory, a long time away): same as Android's process death. The partial file is deleted; the next start shows the persistent toast `export_last_stopped` ("Your last export didn't finish. Nothing was saved.") with **Open draft**. `export_fail` `error_code` `process_death` fires at that start.
- **If the export is interrupted while the app is open** (a call, the audio session, a system error): the failure state with `export_fail_system_ios` ("Export was interrupted…"), **Try again** primary, Back to editor. `error_code`: `system_stopped`.
- **Cancel:** the button only (no notification action, no Stop sheet, 1.5 rule 4). Everything else in the Android failure table is unchanged.
- Notification channels do not exist on iOS: one category, **allowed or not**. Not allowed: nothing is posted; the user still sees the current state on return; **no in-app nag**, as Android.
- **Not decided here:** how much of an export fits in the grace period. If P7-05b measures that a 60 s 1080p30 export can finish in the background (GPU or not), the notification "saved" case becomes common and the copy above already covers it. The design does not depend on it.

New strings: `export_leave_ok_ios`, `export_fail_system_ios`, `notif_paused_title`, `notif_paused_text`, `notif_done_text_ios` (section 10).

## 6. Haptics

Android uses three tokens and says **"rare"** (P1-06). iOS has the same three ideas; the system settings (Sounds & Haptics → System Haptics) are respected by the generators themselves. Call `prepare()` on the generator when a gesture begins, so the tick isn't late.

| Android token (Compose `HapticFeedbackType`) | When (unchanged, P1-06) | iOS |
| --- | --- | --- |
| `Confirm` | A meme sound lands; an export finishes with the screen showing | `UINotificationFeedbackGenerator` `.success` |
| `LongPress` | Long-press lifts an item or opens reorder or the ruler's zoom menu | `UIImpactFeedbackGenerator` `.medium` |
| `SegmentTick` | A snap engages; a trim hits its limit; the volume slider snaps to 100% | `UISelectionFeedbackGenerator` `.selectionChanged()` |
| anything else | none | none |

- **No haptics while recording** a voiceover (iOS also mutes them during recording unless the audio session allows it; leave it default, no tick in the take).
- **Assumption to check at P7-02b:** `.success` may feel heavier than Android's Confirm when a sound lands many times in one meme. If it does, that one use becomes `.impact(.light)`; one constant, no spec change.
- **Unverified:** that Compose's `LocalHapticFeedback` calls these generators on iOS. If not, an `expect/actual` wrapper in `:platform:services` does, behind the existing haptics interface.

## 7. Fonts, Dynamic Type and VoiceOver

### 7.1 Font scale
Android's rule is "works at 200%" (WCAG 1.4.4). iOS's Dynamic Type has seven standard sizes and five **accessibility** sizes. Body text is 17 pt at the default (Large); the ratios below are of that (Guidance, Apple's type scale):

| iOS content size | Body pt | × default | Memix treats it as |
| --- | --- | --- | --- |
| xSmall … Large (default) | 14 … 17 | 0.82 … 1.0 | 100% layout |
| xLarge … xxxLarge | 19 … 23 | 1.12 … 1.35 | 100% layout, wraps as needed |
| **AX1** | 28 | 1.65 | between 100% and 200% |
| **AX2** | 33 | **1.94** | **the 200% layout: every "at 200%" rule and QA check applies here** |
| AX3 to AX5 | 40, 47, 53 | 2.35 … 3.1 | **capped at 2.0** (Question 3) |

- The app reads the system's content size category as `fontScale` and **caps it at 2.0**, the largest value any Memix layout is checked at. Above AX2 text stops growing; no layout is verified beyond 200%, and a guessed one would clip buttons (P1-12's rule that a bottom button must never be cut).
- All "200%" rules (two columns, wrapped tiles, stacked footers, scrolling sheets, the Home top row's drop) hold at **AX2**. QA's 200% screenshots on iPhone are taken at **AX2** with Larger Accessibility Sizes on.
- **Bold Text** (Settings → Accessibility → Display): not mapped in v1 (Assumption: our type is already medium to heavy). **Increase Contrast** is not needed: every text pair passes AA already.
- **Reduce Motion:** the fade is **real** on iOS (DESIGN_SYSTEM → Motion); every movement becomes the 120 ms fade, as each spec's Motion table says. **Prefer Cross-Fade Transitions** is covered by the same rule. **Reduce Transparency:** no blur is used.
- Hindi: Teko display face and Devanagari line height rules are unchanged; check at AX2.

### 7.2 VoiceOver ↔ TalkBack
The specs' accessibility sections are written in TalkBack terms. On iOS they map as follows; **no spec text changes** and no label is rewritten.

| Android / TalkBack | iOS / VoiceOver |
| --- | --- |
| `contentDescription`, name | `accessibilityLabel` (label-in-name SC 2.5.3 matters equally for Voice Control) |
| `stateDescription` ("selected", "on") | `accessibilityValue` + `isSelected` trait; the same rule: only "selected" in the state text |
| Role: button, switch, heading | Button, switch (value on/off), **Header** trait (the Headings rotor then works) |
| Pane title, focus lands on the title when a sheet opens | Post `UIAccessibility.screenChanged` with the title as the argument |
| Focus returns to the opener on close | Post `layoutChanged` with the opener |
| Polite live region | `UIAccessibility.post(.announcement, …)` (**Unverified:** that Compose's live-region semantics do this on iOS; if not, the engineer posts it) |
| `clickLabel` ("open in your browser") | `accessibilityHint` (VoiceOver says "double-tap to …" after a pause) |
| Slider with `setProgress` actions | **Adjustable** trait: swipe up and down changes the value |
| Custom accessibility actions (trim, move clip) | `accessibilityCustomActions` (the Actions rotor) |
| Back / Escape | **Escape** (two-finger scrub): section 1.5 rule 6 |
| Hidden behind a modal (`coveredByModal`) | `accessibilityViewIsModal` on the sheet |
| Reading order = visual order | Same; the engineer verifies the order the specs list |

- **Magic Tap** (two-finger double-tap) toggles play and pause in the editors and the Exported player. Small and free; a proposal inside the design, not scope.
- Touch targets: 48 dp already exceeds Apple's 44 pt. Voice Control, Switch Control and Full Keyboard Access need no extra work beyond names that contain the visible label.
- **QA at P7-02b:** one VoiceOver pass through Home, the Region sheet, the editor's tool bar, the Exported share row and About, in English and Hindi, and the Escape gesture on one sheet and one pushed screen.

## 8. About sheet on iOS (P5-01 amended)

Same sheet, rows and states. Differences:
- **Privacy group:** the UMP rows are the same (Google's UMP SDK covers iOS: "Privacy choices" where the SDK says it is required; the US-state row plus the analytics switch as P5-01's build amendment).
- **New row, iOS only: "Ad tracking"** (`about_ad_tracking`), placed **last in the Privacy group**, after Privacy choices or Share usage statistics. A row like the policy row: `nav-row-height`, `surface-raised`, **no chevron** (it leaves the app; click label `about_open_settings_a11y`, "Open in Settings"), subtitle `about_ad_tracking_body` ("Allow or stop it in iOS Settings"). Tap: opens Memix's page in iOS Settings, where **Allow Tracking** lives. The row is **always shown**, whether the user allowed, declined or was never asked, and it **doesn't read the ATT status** (fewer states; the page shows the truth).
- It is the one place in the app that mentions the ATT setting.
- Row order on iOS: Privacy group (Privacy choices or the switch, then Ad tracking), Privacy policy, Credits and licenses, version.
- Version line: `CFBundleShortVersionString (CFBundleVersion)`, as `about_version`.
- Height: one 56 dp row more; at 360 × 640 equivalent the sheet still fits at 100% (about 390 dp) and scrolls at AX2 under the pinned title.
- **Accessibility:** reads "Ad tracking, Allow or stop it in iOS Settings, button, Open in Settings".
- Failing to open Settings (nearly impossible): `about_link_failed`.

## 9. Design system: iOS-specific tokens

**None.** Safe areas and Dynamic Type are system inputs; the 48 dp target, the 2.0 font cap and the 0.8 s ATT delay are rules in this note, not design tokens. `design/tokens.json` and `docs/DESIGN_SYSTEM.md` are **unchanged except** one pointer line in Compose implementation notes. No new icon: Photos reuses `photo`, WhatsApp and More reuse `share`.

## 10. Copy (new strings: 15 app strings plus 3 plist strings = 18, each in five languages)

English source; id, es, pt, hi are machine drafts until the P5-06b reviewers see them (add these to their list). **Budget** = longest allowed in any language, in characters. App strings go in the five `strings.xml` files; the engineer picks the `_ios` key on iOS (a platform flag in the string lookup, `expect/actual`). iOS names Apple's Settings differently: **iOS says "Ajustes" in Spanish and Portuguese**, "Pengaturan" in Indonesian, "सेटिंग" in Hindi. The strings below use those words; Portuguese differs from the Android copy ("Configurações" in `voiceover_denied`), and the P5-06b reviewers choose the final word per platform. Apple's apps are named Foto, Fotos, Fotos, फ़ोटो; "iOS" never translates.

| Key | English | Budget | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- | --- |
| `region_language_settings` | Change in Settings | 28 | Ubah di Pengaturan | Cambiar en Ajustes | Mudar em Ajustes | सेटिंग में बदलें |
| `region_language_settings_a11y` | %1$s, change language in Settings | 44 | %1$s, ubah bahasa di Pengaturan | %1$s, cambiar idioma en Ajustes | %1$s, mudar idioma em Ajustes | %1$s, सेटिंग में भाषा बदलें |
| `about_ad_tracking` | Ad tracking | 24 | Pelacakan iklan | Seguimiento de anuncios | Rastreamento de anúncios | विज्ञापन ट्रैकिंग |
| `about_ad_tracking_body` | Allow or stop it in iOS Settings | 46 | Izinkan atau hentikan di Pengaturan iOS | Permítelo o detenlo en Ajustes de iOS | Permita ou pare em Ajustes do iOS | iOS सेटिंग में चालू या बंद करें |
| `about_open_settings_a11y` | Open in Settings | 28 | Buka di Pengaturan | Abrir en Ajustes | Abrir em Ajustes | सेटिंग में खोलें |
| `share_photos` | Photos | 12 | Foto | Fotos | Fotos | फ़ोटो |
| `share_photos_a11y` | Open Photos | 28 | Buka Foto | Abrir Fotos | Abrir Fotos | फ़ोटो खोलें |
| `share_photos_failed` | Couldn't open Photos. Your file is saved there. | 70 | Foto tidak bisa dibuka. Filemu tersimpan di sana. | No se pudo abrir Fotos. Tu archivo está guardado allí. | Não foi possível abrir Fotos. Seu arquivo está salvo lá. | फ़ोटो नहीं खुला। आपकी फ़ाइल वहीं सेव है। |
| `export_saved_ios` | Saved to Photos · %1$s · %2$s | 50 | Tersimpan di Foto · %1$s · %2$s | Guardado en Fotos · %1$s · %2$s | Salvo em Fotos · %1$s · %2$s | फ़ोटो में सेव हुआ · %1$s · %2$s |
| `export_photos_denied` | Memix can't save to Photos. Allow it in Settings, or share the video from here. | 100 | Memix tidak bisa menyimpan ke Foto. Izinkan di Pengaturan, atau bagikan video dari sini. | Memix no puede guardar en Fotos. Permítelo en Ajustes o comparte el video desde aquí. | O Memix não pode salvar em Fotos. Permita em Ajustes ou compartilhe o vídeo daqui. | Memix फ़ोटो में सेव नहीं कर सकता। सेटिंग में अनुमति दें, या यहीं से वीडियो शेयर करें। |
| `export_leave_ok_ios` | Keep Memix open while it exports. If you leave, it pauses until you come back. | 100 | Biarkan Memix terbuka saat ekspor. Jika kamu keluar, ekspor berhenti sementara sampai kamu kembali. | Mantén Memix abierto mientras exporta. Si sales, se pausa hasta que vuelvas. | Mantenha o Memix aberto durante a exportação. Se você sair, ela pausa até você voltar. | एक्सपोर्ट के दौरान Memix खुला रखें। बाहर जाने पर वह रुक जाता है और लौटने पर फिर चलता है। |
| `export_fail_system_ios` | Export was interrupted. Your draft is safe. Try again. | 80 | Ekspor terhenti. Draftmu aman. Coba lagi. | La exportación se interrumpió. Tu borrador está a salvo. Inténtalo de nuevo. | A exportação foi interrompida. Seu rascunho está seguro. Tente de novo. | एक्सपोर्ट बीच में रुक गया। आपका ड्राफ़्ट सुरक्षित है। फिर कोशिश करें। |
| `notif_paused_title` | Export paused | 40 | Ekspor dijeda | Exportación en pausa | Exportação pausada | एक्सपोर्ट रुका है |
| `notif_paused_text` | Open Memix to keep exporting. | 40 | Buka Memix untuk melanjutkan. | Abre Memix para continuar. | Abra o Memix para continuar. | जारी रखने के लिए Memix खोलें। |
| `notif_done_text_ios` | In Photos · %1$s · %2$s | 40 | Di Foto · %1$s · %2$s | En Fotos · %1$s · %2$s | Em Fotos · %1$s · %2$s | फ़ोटो में · %1$s · %2$s |

Reused unchanged on iOS: `share_heading`, `share_more`, `share_more_a11y`, `share_whatsapp`, `share_to_a11y`, `share_failed`, `voiceover_denied`, `voiceover_open_settings` (the shared "Open settings" button of `export_photos_denied` too: the engineer may rename it to one shared key), `notif_done_title`, `notif_failed_*`, `export_last_stopped`, `export_open_draft`, all Region and About strings. **Not shown on iOS:** `share_gallery*`, `export_saved`, `export_leave_ok`, `export_fail_system`, `export_stop_*`, `notif_exporting_*`, `notif_stopped_*`, `notif_channel_exports`, `export_share_sheet_title`. The Hindi `export_photos_denied` and `export_leave_ok_ios` are two lines at AX2: check the Devanagari line height.

## 11. Analytics
No new event. `share_target` keeps its values (`more`, `gallery` for the Photos tile, `whatsapp`). `export_fail` keeps its `error_code`s (`system_stopped` for an interruption, `process_death` for a next-start finding). Events follow the consent choice and, on iOS, the ATT answer **does not** gate Firebase analytics (it gates the advertising identifier only; Unverified: Google's consent-mode wiring on iOS, P7-08a2).

## 12. QA compares (P7-02b and P7-08b, on the owner's iPhone, in `docs/ux/reviews/P7-02a/`)
1. Home and an editor on a Face ID phone: top bar below the island, tool bar and Primary above the home indicator, light status bar; a trim drag at the left edge works.
2. **Region sheet, Language row** (English, then Español after switching in Settings and returning); Hindi at **AX2**.
3. **First run order:** UMP (test EEA), Region sheet, then ATT 0.8 s after it closes; never two at once; then decline: nothing changes, About shows "Ad tracking".
4. **Permission dialogs:** Photos (add-only) then Notifications at the first Export video; Microphone at Record; each shows the translated purpose string in at least id and hi.
5. **Exporting:** idle timer off (wait out auto-lock); leave the app mid-export: the "Export paused" notification; return: it continues; kill from the switcher: the next-start toast.
6. **Exported:** pill "Saved to Photos"; the share row with Photos and More (and WhatsApp if it passed); the system share sheet open; Photos denied state with Open settings.
7. **VoiceOver** pass and Escape on a sheet; haptics on the three events (and whether `.success` is too heavy on a sound landing).
8. **Idle-timer leak check:** after cancel, after a finished export, after a recording.

## 13. Requests to the principal mobile engineer
1. **Info.plist:** `CFBundleLocalizations` (`en, id, es, pt, hi`), portrait only, iPhone only, `UIStatusBarStyle` light, `LSApplicationQueriesSchemes` (`whatsapp`, only if the tile survives), and **only** the three purpose keys above. **Do not add** `NSPhotoLibraryUsageDescription` or `NSCameraUsageDescription`. (AdMob's `GADApplicationIdentifier` and SKAdNetwork items belong to P7-08a2.)
2. **`InfoPlist.strings`** in the five `*.lproj`; extend `checkTranslations` (section 2).
3. **Language row** on iOS; Compose resources follow the per-app language (verify first, report if not); `fontScale` read from the content size category and capped at 2.0.
4. **Idle timer** on the three screens in 1.3, reset in `onDisappear` and on background.
5. **Edge swipe-back** on pushed browse screens only; off in editors and Exporting; every `BackHandler` has a visible control; Escape mapped.
6. **Share:** the iOS `ShareTarget` set `WhatsApp?`, `Photos` (`photos-redirect://`), `More` (`UIActivityViewController` with the file URL); the `share_target` mapping as in section 4. WhatsApp behind a constant until the owner's test.
7. **Photos save:** add-only, no album; the denied state; a re-save when access returns.
8. **Export:** cooperative pause at `willResignActive`/background, `beginBackgroundTask` for the clean stop, the local notifications of section 5, the Cancel-only exit, `process_death` and `system_stopped` codes. Report what P7-05b measures about background GPU use and the grace time.
9. **ATT:** the order and the 0.8 s delay of section 3, `applicationState == .active`, one retry at a later Home start.
10. **Haptics:** the section 6 mapping behind the haptics interface.
11. **VoiceOver** semantic mapping (section 7.2): labels, values, header trait, announcements, `accessibilityViewIsModal`, Escape, Magic Tap.
12. **Strings:** the 15 app strings in the five `strings.xml` files with the `_ios` selection; `checkTranslations` must pass.

## 14. Questions for the owner
Each is decided in the note as recommended, so the build can go on.
1. **How does the language change on iOS?** *Problem:* Android switches language inside the app; iOS is built around Settings → Memix → Language, and iPhone system screens (photo picker, share sheet, permission dialogs) follow the system language, not an in-app one. *Considerations:* a Settings row follows Apple's rule, keeps every screen in one language and needs no workaround, but costs one extra hop for someone whose phone is English and who reads Hindi (the P3-11 assumption). An in-app switch is one tap, but needs an unofficial language override, leaves system dialogs in the phone's language, and risks a half-translated app.
   - **A. Recommended: a Language row that opens iOS Settings (this note).**
   - B. Keep the five tiles with a stored in-app override (as Android 10 to 12).
   - C. No Language control on iOS; the language is the phone's.
2. **Save to Photos: add-only, or full access and a "Memix" album?** *Problem:* Android saves into a "Memix" album. On iOS a custom album needs the app to find it again, which needs read access to the whole library. *Considerations:* add-only shows a short, low-fear dialog, and fits "no permission to read your library" (the PHPicker promise); full access shows a scarier dialog for a small convenience.
   - **A. Recommended: add-only, files land in Recents, no album.**
   - B. Full access and a Memix album.
3. **Cap text growth at 200% on iOS?** *Problem:* iOS accessibility sizes go to about 310%; every Memix layout is designed and checked to 200%. *Considerations:* above 200% buttons would clip in screens nobody has checked, which is worse for those users than text that stops at 200%; WCAG asks for 200%.
   - **A. Recommended: cap at 2.0.**
   - B. No cap (needs a design and QA pass at AX3 to AX5 in five languages; not planned).
4. **iPhone only at launch?** *Problem:* the PRD has no tablet layouts. *Considerations:* an iPhone-only app still installs on iPad in compatibility mode; a universal app needs iPad layouts, rotation and reviews we haven't planned.
   - **A. Recommended: iPhone only.**
   - B. Universal (a new ticket and a PM scope proposal).

**Settled in the note, not asked:** the share row order (WhatsApp, Photos, More), the ATT order (after the Region sheet, in every region), no swipe-back in editors, no "Stop exporting?" sheet on iOS, the export pauses when Memix is left, no new token or icon.

## Evidence
| Claim | Strength | Source |
| --- | --- | --- |
| iOS 13+ shows a per-app Language setting for apps with several localizations; Apple's guidance is to use it | Guidance (from Apple's docs, not re-fetched this session) | [Apple: Localizing your app, per-app language](https://developer.apple.com/documentation/xcode/localization), HIG "Settings" |
| Add-only photo access (`PHAccessLevel.addOnly`) saves without reading; PHPicker needs no library permission | Guidance (not re-fetched) | [PhotoKit: PHPhotoLibrary authorization](https://developer.apple.com/documentation/photokit/phphotolibrary), [PHPickerViewController](https://developer.apple.com/documentation/photokit/phpickerviewcontroller) |
| Purpose strings must explain what the app does with the access; ATT's string explains, it doesn't incentivize | Guidance | [Apple: Requesting access to protected resources](https://developer.apple.com/documentation/uikit/protecting_the_user_s_privacy/requesting_access_to_protected_resources), [App Tracking Transparency](https://developer.apple.com/documentation/apptrackingtransparency) |
| ATT's request is shown only when the app is active; it is a system alert | Guidance (not re-fetched) | [ATTrackingManager](https://developer.apple.com/documentation/apptrackingtransparency/attrackingmanager) |
| WhatsApp's URL scheme carries text only; a video hand-off uses a WhatsApp-specific type through document interaction, reported to work for some and to open empty for others | **Weak** (forum posts only; no official page found) | [Apple Developer Forums: share audio to WhatsApp](https://developer.apple.com/forums/thread/96272), [forum: Whatsapp share](https://developer.apple.com/forums/thread/106925) |
| Dynamic Type body sizes (17 pt default; AX1 28, AX2 33, AX3 40, AX4 47, AX5 53) | Guidance (from Apple's type-size table, not re-fetched) | [HIG: Typography, Dynamic Type sizes](https://developer.apple.com/design/human-interface-guidelines/typography) |
| A backgrounded app gets only a short task window; GPU work from the background is refused | Guidance, **Unverified for this engine** | [UIApplication.beginBackgroundTask](https://developer.apple.com/documentation/uikit/uiapplication/1623031-beginbackgroundtask), [Metal in the background](https://developer.apple.com/documentation/metal) |
| Haptic generators: notification for outcomes, impact for physical feel, selection for choices | Guidance | [HIG: Playing haptics](https://developer.apple.com/design/human-interface-guidelines/playing-haptics) |
| The system's own edge swipe pops a screen; custom edge drags can conflict | Guidance | [HIG: Gestures](https://developer.apple.com/design/human-interface-guidelines/gestures) |
| Owner decisions 2A, 3A, 4A | Evidence (repo) | `docs/pm/proposals/2026-12-16-phase-7-kickoff.md` |
