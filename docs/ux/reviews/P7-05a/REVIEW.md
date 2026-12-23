# Design review · P7-05a iOS export UX

Commits 4f35e88, 5cfbe7e, 3b0255a. Code read only (nothing renders for iOS here). Spec: `docs/ux/specs/P7-ios-adaptations.md` sections 2.1, 5, 10; P1-12; P2-08.

**Verdict: Approved with polish (PASS, 3 copy fixes, no layout change).**

## Checked
| Item | Result |
| --- | --- |
| `export_saved_ios` pill | OK. `SavedTo.PHOTOS` uses the same `StatusPill` as Android, same params. Copy matches spec section 10 in 5 languages. |
| Photos refused | OK. Message (polite live region), Open settings button full width, share row More only, retry on `ON_RESUME` when `NOT_SAVED` (ViewModel line 198). Message to pill on return is a text swap; no motion needed. Button is secondary: the one blue action stays Done. |
| Notifications | OK. Paused is posted only on `DidEnterBackground` and only while running. Control Center and system dialogs only resign active, so no false "Export paused". It is taken down on return. Done and failed are posted only if the app is in the background; in the foreground the screen speaks. One identifier means a newer one replaces the older. No in-app nag when notifications are off. |
| Leaving / paused state | No paused label needed on the Exporting screen. Pauses are brief or happen off-screen; the percent simply stops and resumes, and `export_leave_ok_ios` already says it pauses. Adding a state that flickers for Control Center would be noise. QA confirms the percent resumes. |
| Permission order | Matches 2.1 (Photos add-only first, then notifications, each after the previous closes). QA confirms on device; I could not verify the sequencing in code here. |
| `IndeterminateProgressBar` | Confirmed. Uses `MemixMotion.durationIndeterminate` (960 ms, in tokens.json and DESIGN_SYSTEM.md), hairline rail, `primary` segment, `radiusFull`, reduce motion centres a static 40% segment, RTL handled, a text label is required beside it. No hardcoded values. |

## Builder choice 4 (save failure while access is allowed)
Showing "Memix can't save to Photos. Allow it in Settings" when access is already on blames the wrong thing and sends the user to a dead end. Do not add a string and do not reuse `share_photos_save_failed` (it says "Allow access", also wrong for a failure). The screen cannot tell the two cases apart cheaply, so **reword the one string so it is true for both** and keep the same button. This is a copy change only; it also fixes the key name (rename to `export_photos_not_saved`, or keep the key, engineer's choice).

## Must-fix copy (polish, before P7-05b)
1. **Reword `export_photos_denied`** (budget 100 chars):

| | Copy |
| --- | --- |
| en | Memix couldn't save to Photos. Check access in Settings, or share the video from here. |
| id | Memix tidak bisa menyimpan ke Foto. Cek akses di Pengaturan, atau bagikan video dari sini. |
| es | Memix no pudo guardar en Fotos. Revisa el acceso en Ajustes o comparte el video desde aquí. |
| pt | O Memix não conseguiu salvar em Fotos. Confira o acesso em Ajustes ou compartilhe o vídeo daqui. |
| hi | Memix फ़ोटो में सेव नहीं कर सका। सेटिंग में एक्सेस जाँचें, या यहीं से वीडियो शेयर करें। |

2. **`export_open_settings` must use the iPhone's own word** (iOS shows "Ajustes" in es and pt, not "configuración/configurações"). The es/pt strings currently contradict the message above:

| | Copy |
| --- | --- |
| en | Open settings |
| id | Buka pengaturan |
| es | Abrir Ajustes |
| pt | Abrir Ajustes |
| hi | सेटिंग खोलें |

3. **`share_photos_save_failed`** (P7-08a1, same wording family): pt "no Fotos" should be "em Fotos" (as everywhere else), hi "सेटिंग्स" should be "सेटिंग". Pt: "Não foi possível salvar em Fotos. Permita o acesso em Ajustes." Hi: "फ़ोटो में सेव नहीं हो सका। सेटिंग में अनुमति दें।"

## Not a problem
Notification strings (paused, done, failed) are in all five languages and within budget; notif_done_text_ios matches the pill's wording. Failed text "Open Memix to try again." is actionable.

## QA must see on iPhone (P7-05b)
1. Photos add-only dialog, then notification dialog, at the first Export video, with the id and hi purpose strings; export keeps running behind them and the percent is not frozen.
2. Exporting screen with `export_leave_ok_ios`, auto-lock waited out (idle timer off), Cancel button works.
3. Leave mid-export: "Export paused" notification; Control Center pull-down and a system alert do not post it; return: notification gone, percent continues.
4. Export finishing while backgrounded: "Your meme is saved / In Photos · length · resolution"; tap lands on Exported. Failed variant: "Export didn't finish".
5. Exported with the Photos pill and the row WhatsApp (if kept), Photos, More.
6. Photos refused: new message, Open settings, row More only; toggle access on in Settings, return, the pill appears.
7. Notifications refused: nothing posted, no nag.
8. Hindi and Portuguese at 200% text: the long message and the full-width button do not clip; reduce motion on.
