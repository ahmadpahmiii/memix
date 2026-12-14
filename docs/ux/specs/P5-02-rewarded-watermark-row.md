# Rewarded ad on the export sheet · P5-02

> **Draft for build, 12 Dec 2026.** Adds the Remove part of the watermark row that `P1-13-watermark.md` placed (without Remove) in both export sheets: video (`P1-12-export.md`) and photo (`P2-08-photo-export.md`). Decided as recommended under the owner's 17 Nov working mode; questions at the end.

Read first, not repeated here: `P1-13-watermark.md` → Export sheet row (the container, its two lines, the "P5-02 (for its spec)" note), `P1-12-export.md` (sheet, Export video, Exporting screen), `P2-08-photo-export.md` (sheet, Saving…, Copy), `P5-01-consent-privacy-and-about.md` (consent and `canRequestAds`), `design/system/components/Button/README.md` (Quiet, busy), `Toast/README.md`.

## Job
"I'd like this one without the Memix mark, and I'm happy to watch an ad for it." A free export carries the watermark (PRD); one **completed** rewarded ad removes it from **one** export. It is the user's own tap, never a nudge, and it never blocks exporting with the watermark.

**The one blue action:** unchanged. **Export video** (video) and **Save to gallery** (photo) stay the sheet's one primary. The row's **Remove** is a Quiet button (a `primary` text label, Button README), a link-style control as on the board, so the sheet keeps one blue button.

**Tap count:** Export (1), Remove (2), the ad (about 30 s, no taps unless it asks), then Export video (3). Without the ad it's still two taps.

## Rules (PRD → Monetization and ad rules)
- **No ad inside an editor or during an export.** The only ad this spec adds starts from a tap on **Remove** in the Export sheet (the PRD names that place: "Export sheet, Remove watermark; user-initiated"). It never starts by itself, never at sheet open, never on the Exporting screen or in the Saving state, and never between editing actions.
- **Loading is not showing.** The app may ask for the ad (a silent network request) when the Export sheet opens, so it is ready on tap. Nothing is drawn for it.
- **One completed ad = one export.** "Completed" means the SDK granted the reward (the user watched to the point the ad allows closing with the reward). Closing early grants nothing.
- **One export means one file:** a video export; for photos, one **Save or one Copy** (each counts as an export, as in P2-08's interstitial rule). The reward is **spent when that export finishes successfully** (`export_complete`). A failed, cancelled or stopped export does not spend it: Try again after a failure keeps it.
- **Held until used.** After the ad the row stays "removed" if the sheet closes and reopens, in any project, until an export uses it or Memix closes. It is kept in memory only: never saved in a draft, never remembered between exports (P1-13), never in settings.
- **No stacking.** Once removed, Remove isn't offered again; there is no "watch two, get two".
- **Never blocks.** In every state below the primary button stays enabled and exports with the watermark.

## Entry and exit
- **Entry:** the Export sheet, between Frame rate and the facts line (video) or between Size and the facts line (photo), where the watermark row already is.
- **Remove tap:** Google's full-screen ad takes over the screen (its own Activity). **Back or close inside the ad** is Google's rule: before the reward point it counts as closed early.
- **Exit from the ad:** back to the same sheet at the same scroll position, with the same settings. The sheet is never closed or reset by the ad.
- **Nothing is lost:** the draft, the resolution, frame rate and every setting are untouched.

## Layout
Board: `design/screens/Export.dc.html` (the watermark row with Remove). The row's container is P1-13's: `surface-raised`, `radius-md`, `space-3` padding, full width, one value step above the sheet.

- **Title** (`body-strong`, `text`) and **line** (`label`, `text-secondary`), stacked, wrapping, never cut.
- **Button** at the row's end, vertically centered: Quiet, `play` icon (the Button's own icon size, `primary`) and the label, at least `touch-target` tall, `space-2` from the end padding. **When the text and button don't fit side by side** (long languages, 200% font), the button drops under the line, start-aligned. The row grows; nothing is cut.
- The container itself still isn't a control: no press state on the row, only on the button.
- Contrast: Quiet label `primary` on `surface-raised` 5.9:1; line `text-secondary` on `surface-raised` 5.7:1; title `text` on `surface-raised` 12.4:1.

## States
| State | What shows | Copy |
| --- | --- | --- |
| **Available** (ad ready, or loading silently) | Title "Memix watermark"; line "Watch a short ad to remove it from this export"; Quiet **Remove** with `play` | `export_watermark_title`, `watermark_ad_body`, `watermark_remove` |
| **Loading, after a tap** (the ad isn't ready yet) | The button's label reads "Loading ad…" in `text-secondary` (busy look: not dimmed art, a progress label like "Saving…"); taps ignored; the ad shows the moment it's ready. If it isn't ready in **8 s**, the No fill state | `watermark_loading` |
| **Ad showing** | Google's ad over the app. The sheet is behind it, untouched | none |
| **Done** (reward earned) | `check` (`success`, `icon-medium` 20) before the title "No watermark on this export"; line "Only this time. Your next export has it again."; no button | `watermark_done_title`, `watermark_done_body` |
| **Closed early** (no reward) | Back on the sheet: line "The ad ended early, so the watermark stays. Watch the whole ad to remove it."; **Remove** again (a new ad is requested) | `watermark_early`, `watermark_remove` |
| **No fill** (no ad available, or it failed to show) | Line "No ad is available right now. Try again in a minute, or export with the watermark."; Quiet **Try again** with `rotate_right` (reused) | `watermark_nofill`, `watermark_retry` |
| **Offline** | Line "You're offline. Connect to the internet to watch an ad, or export with the watermark."; **Try again** | `watermark_offline`, `watermark_retry` |
| **Consent not answered yet** (EEA, UK, CH; or the first check failed) | Looks like Available. **Remove runs Google's consent form first**, then the ad; closing the form without consent can't request ads, so the No fill state follows | none new |
| **Consent-limited** (the user declined personalization or storage) | **Identical to Available.** Only non-personalized (limited) ads can serve; the user sees no difference, no extra copy, no nag. Privacy choices (P5-01) explains and changes it | none |
| **Photo editor** | Same states; the body lines say "picture" where P2-08's row did | `watermark_ad_body_photo`, `watermark_done_title_photo` |
| **Saving or exporting underway** | The row is not on screen (the sheet is Saving…, or the Exporting screen has replaced it). No ad can start | none |
| **Long content (5 languages, 200%)** | Title and line wrap, button drops under the line, sheet middle scrolls | none |
| **First run** | Same as Available | none |

Notes:
- **Retry rule:** Try again requests a new ad and shows "Loading ad…" at once. At most one request per 5 s (taps inside that window keep the label and wait). The ad also reloads silently when the sheet opens again.
- **Offline vs No fill:** the app checks the connection first (instant); if online and the SDK reports "no fill" or "failed to show", it's No fill. Both lines end with "or export with the watermark" so the way forward is always visible.
- **Why 8 s:** ads typically load in 1 to 3 s; 10 s is the limit of keeping attention (Nielsen), so the wait ends before it (Guidance, NN/g response times; the exact timeout is Assumption, measured at QA).
- **Reward arrival:** the app marks the export watermark-free on the reward callback, not on the ad's close, and shows Done when the ad closes. If the user closes the ad before the reward point, the callback never fires, so the early state is the default on close.
- **An ad that expires** (a loaded ad is too old to show) is dropped and reloaded without a visible state; the next tap shows "Loading ad…".

## Interactions
- **Remove:** tap shows the ad; no haptic. After the ad: Done state appears when the sheet is back; one Confirm haptic when the reward lands and the sheet is showing (content landed).
- **Try again:** as above.
- **Export video / Save to gallery / Copy:** exports without the mark (`ExportSettings.watermark = false`); the flag is spent at success.
- **Close, scrim, back on the sheet** while Done: the sheet closes; the removal is kept (Held until used).
- **No settings change resets it:** resolution, frame rate, format and size changes don't touch the reward.

## Motion
| What | Motion | Reduce motion |
| --- | --- | --- |
| Row text and button changes between states | 120 ms cross-fade; the rows below move without animation (P1-12) | same |
| Check icon in Done | appears with the 120 ms fade | same |
Nothing loops (MOTION 2): "Loading ad…" is a static label.

## Copy
English source; id, es, pt and hi are machine drafts until P5-06. **Budget** = the longest allowed in any language, in characters. `export_watermark_title` ("Memix watermark") is P1-13's, unchanged.

| Key | English | Budget | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- | --- |
| `watermark_ad_body` | Watch a short ad to remove it from this export | 60 | Tonton iklan singkat untuk menghapusnya dari ekspor ini | Mira un anuncio corto para quitarla de esta exportación | Assista a um anúncio curto para removê-la desta exportação | इस एक्सपोर्ट से इसे हटाने के लिए एक छोटा विज्ञापन देखें |
| `watermark_ad_body_photo` | Watch a short ad to remove it from this picture | 60 | Tonton iklan singkat untuk menghapusnya dari gambar ini | Mira un anuncio corto para quitarla de esta imagen | Assista a um anúncio curto para removê-la desta imagem | इस तस्वीर से इसे हटाने के लिए एक छोटा विज्ञापन देखें |
| `watermark_remove` | Remove | 14 | Hapus | Quitar | Remover | हटाएँ |
| `watermark_remove_a11y` | Remove watermark by watching an ad | 44 | Hapus watermark dengan menonton iklan | Quitar la marca de agua viendo un anuncio | Remover a marca d'água assistindo a um anúncio | विज्ञापन देखकर वॉटरमार्क हटाएँ |
| `watermark_loading` | Loading ad… | 16 | Memuat iklan… | Cargando… | Carregando… | लोड हो रहा है… |
| `watermark_done_title` | No watermark on this export | 36 | Tanpa watermark di ekspor ini | Sin marca de agua en esta exportación | Sem marca d'água nesta exportação | इस एक्सपोर्ट पर कोई वॉटरमार्क नहीं |
| `watermark_done_title_photo` | No watermark on this picture | 36 | Tanpa watermark di gambar ini | Sin marca de agua en esta imagen | Sem marca d'água nesta imagem | इस तस्वीर पर कोई वॉटरमार्क नहीं |
| `watermark_done_body` | Only this time. Your next export has it again. | 56 | Hanya kali ini. Ekspor berikutnya memakainya lagi. | Solo esta vez. La próxima exportación la tendrá de nuevo. | Só desta vez. A próxima exportação a terá novamente. | सिर्फ़ इस बार। अगले एक्सपोर्ट में यह फिर आएगा। |
| `watermark_early` | The ad ended early, so the watermark stays. Watch the whole ad to remove it. | 90 | Iklan berhenti lebih awal, jadi watermark tetap ada. Tonton sampai habis untuk menghapusnya. | El anuncio terminó antes, así que la marca de agua sigue. Míralo completo para quitarla. | O anúncio terminou antes, então a marca d'água fica. Assista até o fim para removê-la. | विज्ञापन बीच में बंद हुआ, इसलिए वॉटरमार्क रहेगा। इसे हटाने के लिए पूरा विज्ञापन देखें। |
| `watermark_nofill` | No ad is available right now. Try again in a minute, or export with the watermark. | 90 | Belum ada iklan saat ini. Coba lagi sebentar lagi, atau ekspor dengan watermark. | Ahora no hay anuncios. Inténtalo en un minuto o exporta con la marca de agua. | Nenhum anúncio disponível agora. Tente em um minuto ou exporte com a marca d'água. | अभी कोई विज्ञापन उपलब्ध नहीं है। एक मिनट बाद फिर कोशिश करें, या वॉटरमार्क के साथ एक्सपोर्ट करें। |
| `watermark_offline` | You're offline. Connect to the internet to watch an ad, or export with the watermark. | 96 | Kamu sedang offline. Sambungkan ke internet untuk menonton iklan, atau ekspor dengan watermark. | Estás sin conexión. Conéctate a internet para ver un anuncio o exporta con la marca de agua. | Você está offline. Conecte-se à internet para assistir a um anúncio ou exporte com a marca d'água. | आप ऑफ़लाइन हैं। विज्ञापन देखने के लिए इंटरनेट से जुड़ें, या वॉटरमार्क के साथ एक्सपोर्ट करें। |
| `watermark_retry` | Try again | 18 | Coba lagi | Reintentar | Tentar de novo | फिर कोशिश करें |
| `watermark_removed_a11y` | Watermark removed from this export | 44 | Watermark dihapus dari ekspor ini | Marca de agua quitada de esta exportación | Marca d'água removida desta exportação | इस एक्सपोर्ट से वॉटरमार्क हटा दिया गया |

Translator notes: "watermark" is the word users know from other editors (see `export_watermark_title`; keep it consistent with that string in each language). "Export" is the word for making the final file; photos use the same word. "Ad" is the plain word for a short commercial video. Words must not promise more than "this export" / "this picture" (one use). `watermark_retry` reuses `editor_preview_retry`'s wording where it already exists. Hindi: check that the two-line line plus a dropped button fits at 200%.

## Accessibility
- **Row reading order:** title, line, button. Done and failure lines are polite live regions (one merged node), so a state change is spoken without taking focus; Done also announces `watermark_removed_a11y`.
- **Remove button:** name `watermark_remove_a11y` ("Remove watermark by watching an ad"; it starts with the visible "Remove", SC 2.5.3). **Try again** is named by its label. "Loading ad…" is announced politely when it appears.
- **Focus** returns to the row's button (or to the row's title in Done, where the button is gone) when the ad closes, so TalkBack doesn't land on nothing (P3-10 lesson: a removed control needs a focus target on its replacement). The Done title is the focus target.
- **Touch targets:** the button at least 48 dp; the row isn't a target.
- **Contrast:** see Layout. The `check` icon `success` on `surface-raised` is a UI part over 3:1 (about 7.4:1), next to a word.
- **200% font:** wrap and button drop, as in Layout; sheet scrolls; the Export button stays pinned.
- **Reduce motion:** see Motion. The ad's own playback is Google's.

## Analytics
| Event | When | Parameters |
| --- | --- | --- |
| `watermark_removed` (PRD) | The reward is granted, once per ad | `editor` (`video` or `photo`) |

No other events here. A reward that is later spent fires nothing more (the export's own events, `export_start` and `export_complete`, are unchanged). **Proposal for the PM, not built:** a `rewarded_result` event (earned, closed early, no fill, offline) would show where the ad flow loses people; AdMob's own fill-rate and completion reports already cover most of it, so the recommendation is **not to add it** unless those reports prove too coarse.

All events follow the user's consent choice (P5-01): if analytics are off, nothing is sent, and the ad still works.

## QA compares
Screenshots at 360 dp in `docs/ux/reviews/P5-02/`, both editors, debug test ads:
1. **Available** sheet (video), then the same in the photo editor ("this picture").
2. **Loading ad…** after a tap on a slow network, then the ad over the sheet, then **Done**.
3. **Closed early** (close the test ad at once): the early line and Remove again.
4. **No fill** (test unit that returns no fill, or a blocked ad host) and **Offline** (airplane mode): both lines, Try again.
5. **Done, then export:** the exported file has no watermark; the next export has it again. Cancel the first export: the reward is kept.
6. **EEA geography with consent unanswered:** Remove runs the consent form, then the ad. A refused-personalization run: the row looks as Available.
7. **Hindi at 200% font:** the row wrapped, the button dropped under the line, Export video reachable.
8. **No ad anywhere else:** nothing shows on open, during Exporting or Saving, or inside the editor.

## Requests to the principal mobile engineer
1. **Rewarded ad** behind an interface in `:core:domain` (load, show, result: earned, closed early, failed, no fill), implemented in `:platform:services`. Verify the Mobile Ads rewarded API at ticket start; ad units: Google's public test unit in debug and benchmark builds, `memix.admob.rewardedId` in release (kickoff → Ad IDs plan). **Preload** when the Export sheet opens, only when the SDK says ads may be requested; one loaded ad at a time; drop it when it expires.
2. **Flag:** a process-scoped `watermarkRemovedForNextExport` (memory only); `ExportSettings.watermark = false` when set; cleared on `export_complete` (video) or a successful Save or Copy (photo); untouched by failure, cancel and Stop. Never persisted, never in a draft.
3. **Row component** shared by both sheets (one composable, a `photo: Boolean` for the copy), the states above, tokens only. Strings in the five files.
4. **Analytics:** `watermark_removed {editor}` on the reward callback.
5. **Debug:** the export hook from P1-12 keeps its watermark-free override; add a way to force each state (no fill, offline, early close) for QA.

## Questions for the owner
Each is decided in the spec as recommended.
1. **Does the removal last for the next export if the sheet is closed, or only until the sheet closes?** *Problem:* a user might watch the ad, then change their mind about the edit and close the sheet. *Considerations:* losing a reward the user earned feels unfair and costs a second ad view for no gain; keeping it for one export in memory can't be farmed (one ad, one export) and ends when Memix closes.
   - **A. Recommended: kept in memory until one export uses it (or Memix closes).**
   - B. Only until the sheet closes (simpler, but it punishes a change of mind).
2. **Is a photo Copy an export that spends the reward?** *Problem:* a Copy produces a finished picture with the mark. *Considerations:* P2-08 counts Copy as an export for the interstitial, so the same rule keeps one meaning of "one export" across the app.
   - **A. Recommended: yes, Save and Copy each spend it.**
   - B. Only Save spends it (Copy then also needs a separate ad, which a user would find odd).
3. **Settled in the spec, not asked:** the ad is requested when the sheet opens (never at app start), loading is silent, a failed or cancelled export keeps the reward, and the early-close state asks for a whole new ad.

## Evidence
| Claim | Strength | Source |
| --- | --- | --- |
| Rewarded ads should be opt-in and the user told what they get before watching | Guidance | [AdMob rewarded ads policy and guidance](https://support.google.com/admob/answer/7313578) (not re-fetched this session) |
| Attention and perceived flow limits: 1 s, 10 s | Guidance | [NN/g: response times](https://www.nngroup.com/articles/response-times-3-important-limits/) |
| The PRD allows the rewarded ad on the export sheet, never during export or inside an editing flow | Evidence (PRD) | `docs/PRD.md` → Monetization and ad rules |
| An ad host that doesn't load, no fill and failed to show are three different SDK results; showing both a No fill and an Offline line is more useful than one generic error | Assumption (checked by QA with test units) | none |
| Closing early shows no reward and the SDK gives no "closed early" signal other than the missing reward callback | Guidance | [AdMob rewarded callbacks](https://developers.google.com/admob/android/rewarded) (not re-fetched this session) |
