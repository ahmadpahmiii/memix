# What Memix counts, and what it answers

The full list of events and values is the table in `docs/PRD.md` → Metrics and analytics; `docs/pm/data-inventory.md` is the list for the store forms. This page says which few of them answer the questions of the first release, and how.

## From start to share

| Step | Event | Values that matter |
| --- | --- | --- |
| Started a meme | `project_create` | `editor` (`video`, `photo`), `source` (`gallery`, `template`, `copy`, `blank`, `chat`, `web`, `thumbnail`) |
| Brought in a photo or video | `project_create` with `source` = `gallery`; later ones are `tool_use` with `tool` = `add_media`, `add_overlay`, `replace_clip` or, in the photo editor, `add_photo` | `editor` |
| Chose a sound | `sound_add` | `sound_id`: the catalog's id (built in), or the word `my_sound` (imported). `tab`: where it was found |
| Timed a sound by hand | `tool_use`, `tool` = `move` or `trim`, `value` = `sound` | |
| Added a caption | `tool_use`, `tool` = `add_text` or `quick_caption` | `editor` |
| Started an export | `export_start` | `editor`, `format`, `resolution` |
| **Finished a meme** | `export_complete` | `editor`, `source`, `sounds`, `edit_s` |
| The export failed or was stopped | `export_fail`, `export_cancel` | `error_code`; `progress` |
| Went on to share | `share_target` | `target` |

The kind of tool is the `tool` value itself. There is no separate "tool category" value: a report can group the ids, so nothing more needs to be sent.

- `source` = `draft` on `export_complete` means the meme wasn't started since the app opened: a draft from another day, a copy made in Drafts, Make it a video meme, or a draft file.
- `edit_s` is the time from the start of the meme to this export, breaks included, rounded up to 30, 60, 120, 300, 600, 1800 or 3600 seconds, or `over_3600`. Not sent for `draft`.
- `share_target` says that the app was opened with the file. Whether the meme was posted there, nobody knows.

## Do people come back and make another?

The number to steer by (owner, 30 Dec 2026): **people who export two or more memes in a week.**

Firebase gives each installation a random id. It holds no name, account or phone number, and Memix adds nothing to it: no user id is set, also not for somebody who signed in with Google to post or share (L-76), and the advertising id is off for analytics. So "the same person" means "the same installation", and that is enough:

1. In Google Analytics: Explore → a new user segment → condition `export_complete`, event count 2 or more, in any 7-day period. Compare it with all users who exported. (Google describes this in "Build segments", checked 30 Dec 2026; nobody has built it in Memix's own account yet.)
2. The four-week question: a cohort exploration, first `export_complete` in, any `export_complete` back, by week.

Where it is wrong: someone who reinstalls, or uses two phones, counts as two. People who said no aren't counted at all, so compare shares, not totals.

## Privacy

- Nothing is collected before the answer to consent is known. In Europe, the UK and Switzerland that is a yes on Google's form; elsewhere it is on until someone turns off "Share usage statistics" in About. While it is off, events are dropped, not kept for later (`ConsentGate`).
- Never sent: photos, videos, sounds, file names or paths, caption words, search words, names, contacts, exact places. Every value is a fixed word, a catalog id or a number.
- Where a meme started and when is kept in memory until the app closes, never written to the phone.
- No new tool collects anything: this is Firebase Analytics, as before.

**Before the first release (owner):** the privacy policy must be online and the Data safety form filled in (P6-05b, P6-12). The new values fit what the forms already say (app interactions); compare them once with `docs/pm/data-inventory.md`.

## Checking on an emulator

Debug builds print every event, also while collection is off:

```bash
adb logcat -s MemixAnalytics
```

| Do this | Expect |
| --- | --- |
| Open a photo template, change the text, export | `project_create` … `source=template`; `export_complete` … `source=template, edit_s=60` (or its step), no `sounds` |
| New video from the gallery, one meme sound, drag the sound, export | `sound_add`; `tool_use` … `tool=move, value=sound`; `export_complete` … `source=gallery, sounds=1` |
| Drag the end of a video clip | `tool_use` … `tool=trim, value=clip` |
| On the result: Another like this, export | `project_create` … `source=copy`; `export_complete` … `source=copy` |
| Close the app, open a draft, export | `export_complete` … `source=draft`, no `edit_s` |

Known limit: all values are sent as text. Reports can group by them, but not average them.
