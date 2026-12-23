# Photo Exported screen on iOS · P7-09a

> **Short design note, 21 Dec 2026.** Closes a gap found while building P7-09a (iOS photo engine): the photo Exported screen on iOS still uses Android wording ("Saved to your gallery") and has no Photos-refused or save-failed state. This note mirrors the **video** Exported screen on iOS and changes nothing else. Read with `P7-ios-adaptations.md` (sections 2.1, 4, 10), `P2-08-photo-export.md` (Exported screen, photo) and `docs/ux/reviews/P7-05a/REVIEW.md`. No Mac or iPhone was available to the designer; Apple behavior is from Apple's documentation, not a device (**Unverified**, QA checks it at P7-09b).

## Job
Same as P2-08: get the finished picture out in seconds. On iOS "out" means Photos, a chat, or More. **The one blue action stays Done**; every new button here is Secondary.

## Entry and exit
Unchanged (P2-08). The photo is rendered to a file inside Memix first, then saved with add-only access (`creationRequestForAssetFromImage`, no album, spec P7-ios-adaptations section 4). The Exported screen shows after the **render** succeeds, and its state follows the **save** result. Nothing is lost in any state: the file exists inside Memix, and Make another, Done and the close button work in all of them.

## What changes on iOS (the rest is P2-08)

### 1. Saved: the photo pill
- Same `StatusPill` (`success`, `check`, `on-track` text) as the video's. Text: **"Saved to Photos · JPG · 1080 × 1350"**: format, then the pixel size (the photo's counterpart of the video's length and resolution; the file size stays on the sheet's facts line, as on Android).
- **Reuse `export_saved_ios`** with `%1$s` = "JPG" or "PNG" and `%2$s` = "1080 × 1350". The pattern "Saved to Photos · %1$s · %2$s" fits both; no new key. "JPG", "PNG" and the dimensions never translate.
- The sheet's primary button also says "gallery" on Android. On iOS it reads **"Save to Photos"** (new `photo_export_save_ios`), the same verb and place as the pill. Copy, the sheet's other labels and every sheet state are unchanged.

### 2. Photos refused (access is off)
- **When:** `PHAuthorizationStatus` is `denied` or `restricted` for add-only access. Same trigger as the video's `SavedTo.NOT_SAVED` on refusal.
- **Shows:** the picture (no play disc, as P2-08), **no pill**; in the pill's place `export_photos_denied_photo` in `body` `text-secondary`, a polite live region; below it a full-width **Secondary "Open settings"** (reuse `export_open_settings`); then the share row (below); then the footer (Make another, Done).
- **Open settings** opens Memix's page in iOS Settings (`UIApplication.openSettingsURLString`). **Recovery:** on return (`ON_RESUME`), if access is now allowed the screen saves the file at once; the message and button are swapped for the normal pill in place (text swap, no motion, no toast), the Photos tile joins the share row, and the pill text is announced politely. If access is still off, nothing changes and nothing is announced. This is the same logic as the video (`ON_RESUME` while `NOT_SAVED`).
- **Why a photo variant:** `export_photos_denied` says "share the video"; a picture is not a video. The photo message says what is true here (access is off) and points to the setting; the video one is deliberately wider because it also covers a failed save (P7-05a review).
- `restricted` (Screen Time or a profile): Settings cannot lift it. The same state is shown (Assumption: rare, and the share row still works); QA does not need a separate shot.

### 3. Save failed (access is allowed)
- **When:** access is `authorized` or `limited` but `performChanges` returns an error (disk full, Photos library busy or damaged).
- **Shows:** the picture, **no pill**, `export_photos_failed_photo` in `body` `text-secondary` (polite live region), a full-width **Secondary "Try again"** (reuse `export_try_again`), the share row, the footer. **No Settings button**: Settings can't fix it, and sending the user there is the dead end the P7-05a review ruled out.
- **Try again** saves the **same file again** (no re-render, no sheet). On success: the pill replaces the message and button as in section 2. On a second failure: the same state, the button works again; no counter, no escalation. If the failure is a full disk, the message still tells the user the picture is safe, and More can send it out of Memix.
- The picture file is kept until the user leaves the screen with Done or the close button; leaving does not delete a file that is only in Memix's folder (the engineer keeps P1-12's rule: it is the same file the share row sends).

### 4. Share row in each state
Same row, position and 1 s tap guard as `P5-05-share-row.md` and P7-ios-adaptations section 4; "Share to" heading stays.

| State | Row | Why |
| --- | --- | --- |
| Saved | WhatsApp (if its test passed), **Photos**, **More** | The file is in Photos, so the Photos tile has something to open |
| Photos refused | **More only** | Nothing is in Photos; More shares the file from Memix |
| Save failed | **More only** | Same; the Photos tile returns with the pill after a successful retry |

- More sends the picture file (`image/jpeg` or `image/png`) through `UIActivityViewController`. WhatsApp is shown only in Saved if the owner's P7-08b test kept it; in the refused and failed states it is hidden too, to keep the row honest (one tile, no gap).
- No new notice strings: `share_photos_save_failed` (the share row's own Photos-tile notice) is unchanged and is not used on this screen.

### 5. Footer, title, close
Unchanged in every state: "EXPORTED" title, close button "Back to editor", Make another (Secondary), Done (Primary). Make another and Done are never blocked by a refused or failed save.

## Motion
Nothing new. Message to pill is an instant text swap (120 ms fade only if the swap changes layout height; with Reduce Motion it is the same fade). No haptic for the refused or failed state; the **success** haptic (`.success`) fires once when the pill first shows, including after a recovery.

## Copy
English source; id, es, pt, hi are machine drafts until P5-06b (add these to the reviewers' list). iPhone words: "Foto" (id), "Fotos" (es, pt), "Ajustes" (es, pt), "Pengaturan" (id), "फ़ोटो" and "सेटिंग" (hi). Sentence case, verb first where an action, no emoji. Budget = longest allowed in any language, in characters (Hindi counted in code points).

| Key | en | id | es | pt | hi | Budget |
| --- | --- | --- | --- | --- | --- | --- |
| `export_photos_denied_photo` | Memix couldn't save to Photos. Allow access in Settings, or share the picture from here. | Memix tidak bisa menyimpan ke Foto. Izinkan akses di Pengaturan, atau bagikan gambar dari sini. | Memix no pudo guardar en Fotos. Permite el acceso en Ajustes o comparte la imagen desde aquí. | O Memix não conseguiu salvar em Fotos. Permita o acesso em Ajustes ou compartilhe a imagem daqui. | Memix फ़ोटो में सेव नहीं कर सका। सेटिंग में अनुमति दें, या यहीं से तस्वीर शेयर करें। | 100 |
| `export_photos_failed_photo` | Couldn't save to Photos. Your picture is safe here. Try again, or share it. | Gagal menyimpan ke Foto. Gambarmu aman di sini. Coba lagi, atau bagikan. | No se pudo guardar en Fotos. Tu imagen está a salvo aquí. Inténtalo de nuevo o compártela. | Não foi possível salvar em Fotos. Sua imagem está segura aqui. Tente de novo ou compartilhe. | फ़ोटो में सेव नहीं हो सका। आपकी तस्वीर यहाँ सुरक्षित है। फिर कोशिश करें, या शेयर करें। | 100 |
| `photo_export_save_ios` | Save to Photos | Simpan ke Foto | Guardar en Fotos | Salvar em Fotos | फ़ोटो में सेव करें | 20 |

Character counts (longest per row): denied 97 (pt); failed 92 (es); save button 18 (es). All within budget.

**Reused unchanged on iOS photo:** `export_saved_ios` (the pill), `export_open_settings` (Open settings / Buka pengaturan / Abrir Ajustes / Abrir Ajustes / सेटिंग खोलें), `export_try_again` (Try again / Coba lagi / Reintentar / Tentar de novo / फिर कोशिश करें), `export_done_title`, `export_make_another`, `export_done`, `export_back_to_editor`, `share_*`. **Not shown on iOS photo:** `photo_export_saved`, `photo_export_save`, `export_photos_denied` (video only).

**Translator notes:** "Photos" is Apple's app name (iOS shows Foto, Fotos, Fotos, फ़ोटो): use the iPhone's word, never "galeria" or "gallery". "Settings" is Ajustes in es and pt (not "Configuración" or "Configurações"). "Picture" is the user's meme image, not the Photos app. `%1$s` and `%2$s` in the pill are "JPG" and "1080 × 1350".

**Tokens and components:** no new token, no new component, no new icon. Reuses `StatusPill`, `body` `text-secondary`, the Secondary Button and the share row. Contrast is as P2-08 (`text-secondary` on `canvas`).

## Accessibility
- Focus order: title, close, picture, status (pill or message), button (Open settings or Try again) when present, share row, Make another, Done.
- The message and the pill are one merged polite live region; the swap on recovery is announced once.
- The button names its action (visible label = accessible name). The picture stays a non-control with `photo_export_result_a11y`.
- 200% (AX2): the message wraps to at most four lines in Hindi and Portuguese; the button stays full width; the picture keeps at least 40% of the screen height, then the screen scrolls (P1-12). Check Devanagari line height on both messages.

## Analytics
No new event. A save that fails after a good render reports `export_fail` with the same `error_code` the video uses for the same condition (the engineer reports which; the PM adds a value only if none fits). `share_target` values unchanged.

## QA compares (iPhone, into `docs/ux/reviews/P7-09a/`)
1. **Saved:** the pill "Saved to Photos · JPG · 1080 × 1350" and the row Photos plus More (WhatsApp if kept); the sheet's "Save to Photos" button beforehand.
2. **Refused:** Settings, Memix, Photos set to None, then export: the message, Open settings, row More only. Turn access on in Settings and return: the pill appears, the Photos tile joins the row.
3. **Save failed:** access on, then fill the phone's storage (or the debug hook that forces an error): the failed message, Try again, no Settings button, row More only. Free space and tap Try again: the pill.
4. **Hindi and Portuguese at AX2:** the refused state (longest message plus full-width button) with nothing clipped and the footer reachable.
5. **VoiceOver:** the refused state read in order; the live announcement when the pill appears after the Settings round trip.
6. **Reduce Motion on:** the message-to-pill swap.

## Requests to the principal mobile engineer
1. Strings: the 3 keys above in the five `strings.xml` files; pick the `_ios` photo keys on iOS with the existing platform flag; `checkTranslations` must pass.
2. Map the iOS photo save result to the three states (Saved, refused when `denied` or `restricted`, failed otherwise) and reuse the video's `ON_RESUME` recovery for refused only; "Try again" re-saves the kept file.
3. Hide the Photos tile (and WhatsApp) unless Saved. No new composable beyond what the video Exported screen already has.
