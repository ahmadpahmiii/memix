# Share row · P5-05

> **Draft for build, 12 Dec 2026.** Owner decision 1 of the Phase 5 kickoff is taken as recommended (A): **plain Android share intents aimed at each installed app, no SDKs and no keys; a tile hides when its app isn't installed.** Replaces the single **Share** button of `P1-12-export.md` (video) and `P2-08-photo-export.md` (photo). Questions at the end.

Read first, not repeated here: `P1-12-export.md` → Exported screen (layout, large-font scroll rule, `share_target` with `target: "more"`), `P2-08-photo-export.md` → Exported screen (photo), `design/screens/ExportDone.dc.html` (the board's "Share to" grid), `design/system/components/OptionTile/README.md` (tile look), `Toast/README.md`.

## Job
"Post it where my friends are, in the fewest taps." After an export (the PRD's last step for every job) the meme should reach TikTok, Instagram, WhatsApp or YouTube Shorts with the file already attached. **Done when** (TICKETS): each installed target opens with the file attached.

**The one blue action:** **Done** (as P1-12). The tiles are neutral (`surface-raised`), so the primary doesn't move: P1-12 chose a secondary Share button for exactly this reason.

**Tap count:** Export (1), Export video (2), a target tile (3). The same three taps as the single Share button had, but the app is already chosen.

## Entry and exit
- **Where:** the Exported screen of both editors, in the place of the Share button: `space-4` below the status pill. P1-12's order stays: title and ×, result, status pill, **share row**, footer (Make another, Done).
- **Tile tap:** opens the target app with the file attached (it leaves Memix). Coming back from the target lands on the Exported screen as it was (P1-12). The Exported screen is never closed by sharing.
- **Gallery tile:** opens the saved file in the phone's gallery app (Questions 1). **More:** the system share sheet (as P1-12's Share), the way to anything else (Telegram, Messages, email, Drive).
- **Nothing is lost:** the file is already in the gallery (P1-12); sharing doesn't change it, and no tile uploads anything from Memix (no accounts, no uploads of user media: CLAUDE.md). The target app does what it does with the file.

## Layout
Board: `design/screens/ExportDone.dc.html`. Differences: a heading in `label` `text-secondary` (the board's `title` heading costs 12 dp of the screen's tight height); tiles are `surface-raised`, not `surface`; the board's Telegram and Reels tiles become the PRD's list (Telegram is in More; Reels and Stories are Instagram's own choice screen); brand glyphs come from the phone (below), not drawn.

- **Heading** "Share to" in `label` `text-secondary`, `space-2` above the grid.
- **Grid:** 3 equal columns, `space-3` gaps; each tile at least `share-tile-height` (72 dp, new token) tall, `surface-raised`, `radius-md`. At **2 or more rows** in a 360 dp window the width of a tile is about 101 dp.
- **A tile:** the target's icon (`app-icon-size`, 32 dp, new token, clipped to `radius-sm`) centered above its name in `label` `text` (12.4:1 on `surface-raised`), `space-1` apart, `space-2` padding, content centered. Pressed: `hairline` (as Secondary buttons). No outline, no shadow.
- **Order is fixed** (the PRD's): **TikTok, Instagram, WhatsApp, Shorts, Gallery, More.** Hidden tiles leave no gap; the rest keep their order and fill from the start of the grid.
- **Large font** (200%, or any case where the longest visible label doesn't fit on one line in a column): the grid becomes **2 columns**; a label never breaks a word and is never cut; a tile grows.
- **Height:** with all six tiles the row is 24 (heading) + 2 × 72 + 12 = 180 dp (plus the `space-4` above), against the old button's 48. On 360 × 640 the Exported screen's content then exceeds the window by about 50 dp: the screen already scrolls as one (P1-12: "the result keeps at least 40% of the screen height; the screen then scrolls"), so the footer's buttons are reached by scrolling, never cut. On 360 × 800 the result keeps about 43% with no scroll (Assumption, computed; QA measures). Don't shrink a tile to fit.

**Icons.** Each target tile shows **the app's own launcher icon, read from the phone** (`PackageManager`, the same source as Android's share sheet), not a logo Memix draws or ships. Reason: it is exactly the app the user will land in (Instagram's Feed, Reels and Stories choice, TikTok, WhatsApp's chat picker), it carries the brands' own look without us redrawing a trademark, and it adds no assets (Assumption on brand rules: it is the system pattern, not marketing use; the owner may prefer neutral glyphs, Questions 2). **Fallbacks:** if an icon can't be read, the tile shows the `share` icon (24, `text-secondary`) and its name. **Gallery** reuses `photo` (24, `text-secondary`), **More** reuses `share` (24, `text-secondary`); no new icon. The icons sit on the tile at `app-icon-size` / 24 dp, so mixed sizes are centered in the same 32 dp slot.

## What is installed, what opens
A tile shows only when the target is installed **and** can take this file's type. The app asks the phone for the exact intent (`package` plus MIME type) and shows the tile only if something answers.
| Tile | Package (Assumption: verify on devices at ticket start) | Video | Photo |
| --- | --- | --- | --- |
| TikTok | `com.zhiliaoapp.musically`, and in Indonesia and some other markets `com.ss.android.ugc.trill` (either one makes the tile show) | yes | if it answers |
| Instagram | `com.instagram.android` (it shows its own Feed, Reels or Stories choice) | yes | yes |
| WhatsApp | `com.whatsapp`; `com.whatsapp.w4b` (WhatsApp Business) only when the first is missing | yes | yes |
| Shorts | the YouTube app `com.google.android.youtube` | yes, if its share-in opens the upload flow | **never** (hidden, YouTube takes video) |
| Gallery | the phone's default viewer for the saved file (`ACTION_VIEW`) | yes | yes |
| More | the system chooser, always | yes | yes |

- **Always shown:** Gallery and More. So the row never has fewer than two tiles and never lacks a way out.
- **Not installed:** the tile is **not drawn.** No placeholder, no "Install" link, no greyed tile (it would be a control that does nothing, and Memix doesn't send users to other apps' store pages). Owner decision 1A.
- **Installed since the screen opened** (user switched to the Play Store and back): the check runs again every time the Exported screen resumes, so a new tile appears with a 120 ms fade; it never moves a tile the user is about to tap (new tiles are only added when the screen resumes, never while it is in front).
- **Photo:** the same row; Shorts is hidden because YouTube doesn't answer image shares, and any other target that doesn't answer is hidden by the same test.
- **If YouTube's share-in doesn't open Shorts' upload flow** on the owner's phone (it may open a generic upload or nothing), the engineer reports it and the tile is labelled "YouTube" and described honestly, or dropped (Questions 3).

## States
| State | What shows | Copy |
| --- | --- | --- |
| All six targets available (video) | Six tiles, two rows | `share_*` |
| Some not installed | Those tiles are missing; the others keep their order | none |
| None of the four apps installed | Gallery and More only | none |
| Photo export | Shorts hidden; others as installed | none |
| Tile tapped, app opens | The target app; Memix stays on the Exported screen behind it | none |
| Target fails to open (the app was removed, a security block, an error) | A toast "Couldn't open %1$s. Try More instead."; the tile is hidden from then on until the screen resumes and the check passes again | `share_failed` |
| Gallery can't open (no viewer) | A toast that says where the file is | `share_gallery_failed` |
| Icon can't be read | The tile shows the `share` icon at 24 dp | none |
| Offline | No difference (sharing is local; the target app needs its own network) | none |
| Double tap | Taps are ignored for 1 s after a launch, so one tap can't open the app twice | none |
| Long content (200%, five languages) | Two columns, labels wrap at spaces, tiles grow; the screen scrolls | none |
| First run | Same as above; nothing is remembered about the user's preferred target | none |

## Interactions
> **L-18 (27 Dec 2026):** the first tap ever on Instagram, and on TikTok with a video, shows a tip about that app's own high-quality switch first (`L-18-best-for-posting.md`).

- **Tap a tile:** at once; no confirmation, no haptic, no sound. The press fill is `hairline` for 120 ms.
- **Long-press:** nothing (no hidden path).
- **No default or "last used" memory:** the order is the PRD's and fixed, so muscle memory works (Assumption; if the test shows people always use one app, a "last used first" order is a later proposal).
- **Share targets do the rest.** Instagram opens its Feed, Reels or Stories choice; TikTok its posting flow if the user is signed in; WhatsApp its chat picker. Memix can't and doesn't try to control them (no stickers, links or Stories extras: those need Meta's and TikTok's SDKs and keys, which owner decision 1A leaves out).

## Motion
| What | Motion | Reduce motion |
| --- | --- | --- |
| A tile pressed | 120 ms fill change (`duration-press`) | same |
| A tile appearing on resume | 120 ms fade | same |
| Leaving to the target app | the system's app transition | system |
Nothing loops (MOTION 2).

## Copy
English source; id, es, pt and hi are machine drafts until P5-06. **Budget** = longest in any language, in characters. App names (TikTok, Instagram, WhatsApp, Shorts, YouTube) are brand names and **never translate**.

| Key | English | Budget | id | es | pt | hi |
| --- | --- | --- | --- | --- | --- | --- |
| `share_heading` | Share to | 16 | Bagikan ke | Compartir en | Compartilhar em | शेयर करें |
| `share_tiktok` | TikTok | 12 | (same) | | | |
| `share_instagram` | Instagram | 12 | (same) | | | |
| `share_whatsapp` | WhatsApp | 12 | (same) | | | |
| `share_shorts` | Shorts | 12 | (same) | | | |
| `share_gallery` | Gallery | 12 | Galeri | Galería | Galeria | गैलरी |
| `share_more` | More | 10 | Lainnya | Más | Mais | और |
| `share_to_a11y` | Share to %1$s | 28 | Bagikan ke %1$s | Compartir en %1$s | Compartilhar em %1$s | %1$s पर शेयर करें |
| `share_shorts_a11y` | Share to YouTube Shorts | 32 | Bagikan ke YouTube Shorts | Compartir en YouTube Shorts | Compartilhar no YouTube Shorts | YouTube Shorts पर शेयर करें |
| `share_gallery_a11y` | Open in your gallery | 28 | Buka di galeri | Abrir en la galería | Abrir na galeria | गैलरी में खोलें |
| `share_more_a11y` | More ways to share | 28 | Cara berbagi lainnya | Más formas de compartir | Mais formas de compartilhar | शेयर करने के और तरीके |
| `share_failed` | Couldn't open %1$s. Try More instead. | 56 | %1$s tidak bisa dibuka. Coba Lainnya. | No se pudo abrir %1$s. Prueba con Más. | Não foi possível abrir %1$s. Tente Mais. | %1$s नहीं खुल सका। "और" आज़माएँ। |
| `share_gallery_failed` | Couldn't open your gallery. Your file is saved in the Memix album. | 80 | Galeri tidak bisa dibuka. Filemu tersimpan di album Memix. | No se pudo abrir la galería. Tu archivo está en el álbum Memix. | Não foi possível abrir a galeria. Seu arquivo está no álbum Memix. | गैलरी नहीं खुली। आपकी फ़ाइल Memix एल्बम में सेव है। |
| `export_share_sheet_title` | Share your meme | 40 | (as P1-12) | | | |

`export_share` ("Share") from P1-12 is retired with the button. Translator notes: "Share to" is followed by the app's name in the tile, not by a place; use the same verb as the system share sheet in your language. `share_more_a11y` and `share_gallery_a11y` must contain the visible label ("More", "Gallery") for SC 2.5.3; the Hindi and Indonesian names above do (और; galeri / गैलरी). The Gallery word is the app that shows photos on the phone (as in `export_saved`). Hindi: check "शेयर करें" doesn't read as a command on a tile; the reviewer may prefer "भेजें". Keep the toast's "Try More" word equal to `share_more` in each language.

## Accessibility
- **Group:** the heading is a heading; the tiles are a list ("Share to, 5 items") of buttons; order is the visual order. Each tile reads `share_to_a11y` ("Share to TikTok"); Shorts, Gallery and More use their own names above; each name contains its visible label (SC 2.5.3).
- **Hidden tiles don't exist** for TalkBack either, so a user is never told about a target that isn't there.
- **The toast** `share_failed` is announced politely; focus stays on the tile.
- **Focus and order:** title, ×, result, status pill, heading, tiles, Make another, Done (P1-12's order with the row in the old Share place). When a tile is tapped, focus is left alone; on return, focus is where it was.
- **Touch targets:** every tile at least 72 × 101 dp at 100% (well over 48).
- **Contrast:** label `text` on `surface-raised` 12.4:1; pressed `hairline` fill keeps `text` over 10:1; the icon is the app's own (a brand mark, no WCAG contrast requirement, SC 1.4.3 logotype exception); fallback icons `text-secondary` on `surface-raised` 5.7:1.
- **200% font:** 2 columns, wrapped labels, scroll (Layout). Reduce motion: see Motion. No gesture-only action.

## Analytics
| Event | When | Parameters |
| --- | --- | --- |
| `share_target` (PRD) | A tile is tapped **and** its intent launches | `target`: `tiktok`, `instagram`, `whatsapp`, `youtube_shorts`, `gallery` or `more` |

`more` is the same value P1-12 and P2-08 already send. The event does not fire when the launch fails (the toast shows instead). No editor parameter (the PRD lists only `target`). The event follows the consent choice (P5-01). No event for hidden tiles or for the heading.

## QA compares
Screenshots at 360 dp in `docs/ux/reviews/P5-05/`:
1. **Exported (video)** on a phone with all four apps: two rows, six tiles; on a 360 × 640 emulator, the screen scrolled to the footer.
2. **Exported (video)** on a phone with only WhatsApp: WhatsApp, Gallery, More (one row).
3. **Exported (photo):** no Shorts tile.
4. **Each tile opens with the file attached** (the Done when): TikTok, Instagram, WhatsApp, YouTube each shows the video in its composer; Gallery shows it in the gallery app; More opens the system sheet (for TikTok in Indonesia, test the `trill` package).
5. **A removed app:** uninstall one, return to Memix: its tile is gone; a failed launch gives the toast.
6. **Hindi at 200% font:** two columns, wrapped labels, the footer reachable; Spanish at 200%.
7. **TalkBack** through the row ("Share to TikTok" …) and the toast.
By note: no tile when the app is missing; one launch per tap; the interstitial (P5-03) still shows before this screen, never on it.

## Requests to the principal mobile engineer
1. **Share use case** (P1-12 request 7) extended: `ShareTarget` (`TikTok`, `Instagram`, `WhatsApp`, `YouTubeShorts`, `Gallery`, `More`), `availableTargets(mime)` and `share(target, uri)`, behind `:core:domain`, implemented in `:platform:services`. The Exported screens ask it; features never touch the package manager.
2. **Intents:** `ACTION_SEND` with `setPackage`, the saved file's content URI as `EXTRA_STREAM` and in `ClipData`, `FLAG_GRANT_READ_URI_PERMISSION`, MIME `video/mp4`, `image/jpeg` or `image/png`; Gallery is `ACTION_VIEW` with the same URI and MIME; More is `Intent.createChooser` with `export_share_sheet_title` (as today). **Re-check each app's current intent rules at ticket start** (kickoff): the package names, whether TikTok and YouTube open their posting flow from an `ACTION_SEND`, and how Instagram treats MIME.
3. **Package visibility (Android 11+):** a `<queries>` block in the manifest naming each package and the `SEND` intent for `video/*` and `image/*`; without it the installed check returns nothing and every tile would hide. Verify on Android 10, 11 and 14.
4. **Icons:** `PackageManager.getApplicationIcon` for the installed package, converted to a bitmap at `app-icon-size`, cached for the screen's life; fall back to `share`.
5. **Tokens:** `share-tile-height` and `app-icon-size` (new, `design/tokens.json`, `MemixSize.shareTileHeight`, `MemixSize.appIconSize`); everything else exists. No new color, no new icon.
6. **Recheck** on resume; ignore taps for 1 s after a launch; hide a tile after a failed launch until the next resume.
7. **Strings** in the five files; **analytics** as above; retire `export_share` after the swap.

## iOS amendment (17 Dec 2026)
On iOS the row is **WhatsApp (only if a no-SDK route passes the owner's test), Photos, More** (`UIActivityViewController`), as one row of neutral tiles; the package table, `<queries>`, app icons and Gallery tile above are Android only. Full rules, copy and the open test: `P7-ios-adaptations.md` section 4.

## Questions for the owner
Each is decided in the spec as recommended.
1. **What does the "Save" tile do, when the file is already saved?** *Problem:* the owner's 21 Oct list and the PRD name a **Save** tile, but P1-12 saves the file to the gallery before this screen shows ("Saved to your gallery · 0:08 · 1080p" is right above the row). A tile called Save would do nothing new. *Considerations:* a button that says Save and doesn't visibly do anything looks broken; opening the saved file in the gallery gives the user a real place to see it and proof it's saved, and costs one `ACTION_VIEW`; a copy to Files or Downloads is a third path nobody asked for (More already offers "Save to Drive").
   - **A. Recommended: a Gallery tile that opens the saved file in the gallery app** (the row keeps six tiles, the name is honest).
   - B. Drop the tile: five tiles, no 21 Oct "Save" (the pill already says it's saved).
   - C. Save a second copy to Files or Downloads with Android's document picker.
2. **App icons: the phone's own, or neutral glyphs?** *Problem:* the board used neutral gray line icons; using each app's real icon is clearer but puts four colourful brand icons on the screen. *Considerations:* real icons tell Instagram from WhatsApp at a glance and need no artwork or trademark use; the chrome-recedes rule says the user's meme is the most colorful thing, and four 32 dp icons below it are small. Neutral glyphs would need us to draw brand marks, which is worse.
   - **A. Recommended: the phone's own icons (32 dp), with a neutral `share` fallback.**
   - B. Text-only tiles (a name, the generic `share` glyph): fully neutral, harder to scan.
3. **YouTube Shorts may not be a true "Shorts" share.** *Problem:* Android's `ACTION_SEND` to the YouTube app is known to open its upload flow, but whether it lands in Shorts is YouTube's call and can change (Assumption; not tested this session). *Considerations:* the PRD names "YouTube Shorts"; a tile that promises Shorts and opens a normal upload would mislead.
   - **A. Recommended: build as Shorts; the engineer tests on the owner's phone; if it doesn't open Shorts, relabel the tile "YouTube" with the same package** (a string change).
   - B. Drop the tile from v1.
4. **Settled in the spec, not asked (owner decision 1A):** uninstalled targets are hidden, not shown disabled or linked to a store; no SDKs, keys or Stories extras. Photo shares hide Shorts. The order is the PRD's and fixed.

## Evidence
| Claim | Strength | Source |
| --- | --- | --- |
| On Android 11+ an app can only see other apps it declares in `<queries>` | Guidance | [Android: package visibility](https://developer.android.com/training/package-visibility) |
| `ACTION_SEND` with `setPackage` aims a share at one app; the file goes as a content URI with a read grant | Guidance | [Android: send simple data](https://developer.android.com/training/sharing/send) |
| Owner decision 1A: plain intents, no SDKs or keys, hide what isn't installed | Evidence (kickoff, 12 Dec; owner's 17 Nov working mode) | `docs/pm/proposals/2026-12-12-phase-5-kickoff.md` |
| TikTok ships under two package names by region | Assumption (product knowledge; verify on devices) | none |
| Instagram's share-in offers Feed, Reels and Stories on its own screen | Assumption (verify at ticket start) | none |
| A logotype/brand name has no contrast requirement | Guidance | [WCAG 2.2 SC 1.4.3, exceptions](https://www.w3.org/TR/WCAG22/#contrast-minimum) |
| Users scan icons faster than text for a known set of apps | Assumption (the first test checks) | none |
