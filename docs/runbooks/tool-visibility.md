# Showing and hiding tools without an update (P6-14)

Memix reads one text from Firebase Remote Config: `tools_off`, tool ids separated by commas. A tool in it has no button. The code stays in the app, and a draft that already uses the tool still opens, plays and exports.

| `tools_off` | What people see |
| --- | --- |
| not set, or empty | The list inside the app: every tool under "Later" below is hidden |
| `reaction,talk` | **Only** these two are hidden. Everything else shows, "Later" tools too |
| `none` | Every tool |

The value **replaces** the list in the app, it doesn't add to it. So start from the full line below and change it. A word that is no id is skipped, so read it back after publishing.

## The release groups

**Core: always shown, no id.** Add media, edit (split, trim, delete, duplicate, reorder), replace, volume, meme sounds, text, quick caption, stickers, voiceover, crop, fit and fill, position, opacity, layer order, speed. Photo: formats, text, stickers, add photo, crop, edit photo, layers.

**Supporting: shown.** In the plan from the start. Hide one when it fails on a phone.

| Id | Tool |
| --- | --- |
| `moments` | Moments |
| `effects` | Effects, change effect, intensity |
| `filters` | Filters and adjust (video) |
| `green_screen` | Green screen |
| `video_remove_bg` | Remove BG (video, people only) |
| `mask` | Mask |
| `keyframes` | Keyframes |
| `reverse` | Reverse |
| `freeze_frame` | Freeze |
| `audio_effects` | Voice and sound effects on a clip |
| `beats` | Beats |
| `text_looks` | Looks (caption styles) |
| `animate` | Animate |
| `photo_remove_bg` | Remove BG (photo) |
| `draw` | Draw |
| `photo_censor` | Censor (photo) |

**Later: hidden from the start.** Built 27 to 30 December and never run on a phone, except the first two: they are in the plan from the start, but their preview froze, and its repair, the Media3 beta in the app since 31 December, has only run on the emulator (BUG-012; owner, 31 Dec 2026, P6-20).

| Id | Tool |
| --- | --- |
| `overlay` | Overlay: a video or photo on top of the clips. **They come back** when the beta, or Media3 1.12 stable, passes on the owner's phone: the cases of BUG-012, smoothness, live edits and an export. No new version is needed for that, only `tools_off` |
| `transitions` | Transition, as above |
| `camera` | Camera, also in the Create sheet |
| `reaction` | React, and the overlay's Layout |
| `talk` | Talk |
| `chat` | Chat story, also in the Create sheet |
| `countdown` | Countdown |
| `auto_cut` | Auto cut |
| `short_clips` | Short clips |
| `auto_captions` | Auto captions |
| `tap_words` | Tap words |
| `translate_captions` | Translate captions |
| `clean_up_sound` | Clean up sound |
| `body_effects` | Body effects |
| `blend` | Blend |
| `reframe` | Auto reframe |
| `steady` | Steady |
| `eye_contact` | Eye contact |
| `copy_look` | Copy look |
| `spot` | Spot and follow |
| `video_censor` | Censor (video) |
| `photo_effects` | Effects (photo) |
| `face` | Face |
| `light` | Light |
| `erase_object` | Erase object |
| `make_hd` | Make HD |
| `picture_search` | Google's picture search in Templates. **Not a phone question:** it stays hidden until a lawyer has cleared it |

**Two tools wait for the first two:** React puts a video on top, and Auto cut adds transitions by itself. Show them only together with `overlay` and `transitions`.

This grouping is the builder's proposal, except the first two (owner); the owner can move any tool. Two others have their own switch and aren't here: Read aloud (`read_aloud_enabled`, off) and GIF search (`gif_search_key`, off without a key).

## Showing a tool (owner)

1. Its checks passed on a phone, and the result is written down in `docs/qa/`.
2. Firebase console → Remote Config → `tools_off` (type String). Paste this line, take out the ids of the tools that passed, and add any supporting tool that must go:

   ```text
   overlay,transitions,camera,reaction,talk,chat,countdown,auto_cut,short_clips,auto_captions,tap_words,translate_captions,clean_up_sound,body_effects,blend,reframe,steady,eye_contact,copy_look,spot,video_censor,photo_effects,face,light,erase_object,make_hd,picture_search
   ```
3. **Publish changes.** Phones ask for new values when Memix comes to the front, at most once an hour. The change shows the next time an editor or the Create sheet opens, never in the middle of an edit. The Templates tab reads it when the app starts.
4. In the next release, move the tool to `SUPPORTING` in `SwitchableTool.kt` and in the table above, so a phone without the value shows it too.

**Hiding a broken tool** is the same: add its id to the full line.

To go back to the list in the app: delete `tools_off` in the console.

## Good to know

- Someone who used a tool before it was hidden keeps the result. They can move and delete it, but mostly not change it any more.
- A new version with a new tool: an older `tools_off` doesn't know its id, so the new tool would show. Add the id to the value **before** the release goes out.
- A draft file from a newer Memix can hold an effect, transition or animation this version doesn't know. The draft opens, a message says some effects won't show or export until they update, and nothing is taken out of the draft. A draft in a newer format doesn't open at all ("Update Memix, or delete it") and is kept as it is.

## Hand check on an emulator (debug or benchmark build)

Builds made on a computer show every tool, so testing isn't cut off. To see what people see, start the app with another version code. Use a high number, or the forced update stops you (`force-update.md`):

```bash
adb shell am force-stop app.memix; adb shell am start -n app.memix/.android.MainActivity --el memix.versionCode 999999
```

1. With `tools_off` not set: no "Later" tool in either editor, no empty group, no Camera or Chat story in the Create sheet, no "Find on Google" in Templates.
2. A draft made earlier with Talk and Blend: opens, plays, exports as before.
3. `tools_off` = `reaction,talk,draw`, publish, force-stop, start twice: those three are gone, the others show.
4. Airplane mode with no value ever fetched (clear the app's data first): the same as step 1.
5. TalkBack, a clip with a cut selected, `tools_off` not set: "Transition" isn't among the actions.
6. A draft made earlier with an overlay and a transition: opens, plays and exports; the overlay can still be selected, moved and deleted. "Add" in the bar opens the gallery at once, because it has one tool left.
