# The first release: what is in it, how it is switched, what must be true

Android, Indonesia first (owner, 30 Dec 2026). One page; each part links to its details. How to build, sign and upload: `/play-release`.

## What people get

"Shown" means the code shows it. **It doesn't mean it was tested on a phone:** nothing was, as of 30 Dec 2026.

| Feature | First release | Decided by |
| --- | --- | --- |
| Photo meme: formats, text, stickers, layers, crop, edit photo, save PNG, JPG, GIF | Shown | In the app |
| Video meme: clips, cuts, text, stickers, voiceover, speed, save MP4 | Shown | In the app |
| Meme sounds: library, search, favorites, My sounds, timing on the timeline | Shown; 10 sounds live, 100 wanted (P3-12b1) | Database |
| The 37 templates inside the app | Shown; two readers check them first (P4-15b1) | In the app |
| Templates and sticker packs from the catalog | Nothing there yet | Database |
| 16 supporting tools: effects, filters, keyframes, draw and so on | Shown, each can be hidden | `tools_off` |
| Layers (a video or photo on top) and transitions | **Hidden** until their repaired preview passes on a phone (BUG-012, P6-20) | `tools_off` |
| 24 tools of late December: React, Talk, Chat story, Auto captions, Face, Make HD and so on | **Hidden** until their phone checks pass | `tools_off` |
| Google's picture search in Templates | **Hidden** until a lawyer has cleared it | `tools_off` |
| Read aloud | Hidden | `read_aloud_enabled` |
| GIF search in stickers | Hidden without a key | `gif_search_key` |
| Sharing sounds, templates and stickers with everyone | **Off, also on the server** | `community_sharing` |
| Meme hub: posts, videos, reactions, comments | **Off, also on the server** | `meme_hub` |
| Signing in with Google (L-76), username and photo (L-77) | Nobody meets them: they stand only in front of posting to the hub and sharing a template | `community_sharing`, `meme_hub` |
| Update screen for old versions | Off until the number is set | `min_version_android` |
| Ads after an export, watermark removed by a rewarded ad | As approved before; nothing new | `interstitial_enabled`, `interstitial_every_n_exports` |
| iPhone | Not in this release | |

The full list of tools and their ids: `tool-visibility.md`.

## Every switch, in one place

| Switch | Where | Value for the release | Without a value | Details |
| --- | --- | --- | --- | --- |
| `community_sharing`, `meme_hub` | Database, table `feature_flags` | `false` | off | `community-flags.md` |
| `tools_off` | Firebase Remote Config | not set | the list inside the app: 27 hidden | `tool-visibility.md` |
| `min_version_android` | Remote Config | not set at first; the new version's code after each later release | everyone may go on | `force-update.md` |
| `media_base_url` | Remote Config | the address of the media bucket | the one in the build | `r2-move.md` |
| `privacy_policy_url` | Remote Config | the published page | the one in the build | `site.md` |
| `read_aloud_enabled`, `gif_search_key` | Remote Config | not set | off | `gif-search.md` |
| `interstitial_enabled`, `interstitial_every_n_exports` | Remote Config | not set | the approved rule: at most 1 per 3 exports, never on the first | PRD |

**Two kinds, on purpose.** A Remote Config value only changes what the app shows. Whatever must really be closed is closed by the database, because anyone can call the server without the app.

## Known limits

- **Not tested on a phone.** The emulator run of 30 Dec looked at 35 of 438 checks (`docs/qa/full-app-2026-12-30/report.md`).
- **Layers and transitions are hidden** (owner, 31 Dec 2026): their preview froze; the Media3 beta repairs that on the emulator, and no phone has tried it yet (BUG-012). To bring them back once it passed: `tool-visibility.md`. An old draft that has them still plays them, a little brighter than the saved file (BUG-019). No template with a video or photo on top of the clips goes live until they are back; none is live today.
- **Hidden tools stay in old drafts.** They play and export, but mostly can't be changed.
- **A draft from a newer Memix** can hold an effect this version doesn't know. The app says so and keeps it, but doesn't show or export it. A draft in a newer format doesn't open and is kept.
- **Changes arrive late:** a phone asks Remote Config for new values at most once an hour, and the catalog every 6 to 24 hours. Without internet the last known value holds.
- **The files of approved community items** can be opened by someone who saved the exact address, also with the flags off. There were none on 30 Dec.
- **Trending is empty** until someone fills it for the month; Home then leaves the row out.
- **Old drafts:** CI opens drafts of all 43 saved formats, but looks only at what is saved, not at how it is drawn. Drafts of formats 1 to 18 are without effects there, because no version that people could use saved effects in that shape.

## What CI checks on every pull request

| Check | What breaks it |
| --- | --- |
| Android build and lint | Code that doesn't build, lint errors, a missing or broken translation, a release build that R8 can't make |
| Two automatic checks (P6-15), in the same job | A draft of an older version that doesn't open any more or loses something; an edit, undo or redo that leaves a damaged draft; a database step on the phone that doesn't lead to today's shape |
| Database checks (P6-13, P6-18) | A migration that doesn't apply; anything of sharing or the hub that can be read or sent while off; an item that can go live without a license and an approval |
| iOS framework compile | Shared code that an iPhone build can't use |
| Secret scan | A key or password in any commit |

Not checked by CI: how anything looks, sounds or feels, speed, the saved files, and whether the app starts. Two of the three serious faults of 30 Dec were crashes because a part of the app wasn't registered at start (BUG-001, BUG-002). No check here sees that yet; a third one that does was tried on 30 Dec with all open changes merged (312 parts, all there) and waits for the owner's yes.

## Before the release goes out

**On the server and in the consoles (owner)**

- [ ] The three migrations are applied, in this order: `20261230220000_feature_flags.sql`, `20261230230000_publishing_rules.sql`, `20261231090000_accounts.sql`. Then the five functions are deployed and `upload-starters` is deleted (`community-flags.md`). *Done on 31 Dec 2026, except deleting `upload-starters`.*
- [ ] **Both flags are off again.** They are on since 31 Dec 2026 for the owner's test: `update public.feature_flags set is_on = false;`
- [ ] The check commands in `community-flags.md` answer as written there.
- [ ] Remote Config has the values of the table above, and nothing else.
- [ ] The privacy policy is online **without** the parts on sharing with the community, searching community stickers, posting memes, reactions and comments, **signing in, the username and photo, and "Your account"**; the support page without "Community", "Share yours" and "Delete your account". The support page doesn't promise a hidden tool.
- [ ] The Play forms are sent with the answers of "First release" in `docs/pm/policy/play-forms.md`.
- [ ] The lawyer's answers for Indonesia are in (P6-12).

**On a phone, with the build from Play's internal track**

- [ ] The 28 "Do these first" checks of `docs/qa/2026-12-30-full-app-test-list.md` pass (P6-01a), then the core "Must" checks on two phones (P6-01b).
- [ ] A fresh install: no Community tab or chip, no Memes tab, no "Share with everyone", no "Post", no tool from the hidden list (`community-flags.md`, `tool-visibility.md`).
- [ ] A draft made with a hidden tool before it was hidden opens, plays and exports.
- [ ] Update over the version before: every draft is there and opens.
- [ ] Two builds on the internal track: with `min_version_android` at the newer one's code, the older one shows the update screen and the button leads to the update (`force-update.md`).
- [ ] The events of `docs/analytics.md` show up, and stop after "Share usage statistics" is turned off.

**Content**

- [ ] Every live item has its license and approval (the database makes sure), and a person has listened to it or looked at it (`docs/content/publishing.md`).
- [ ] The 37 templates in the app were read by an Indonesian and an English reader.

## If something goes wrong after release

| What | Do |
| --- | --- |
| One tool is broken | Add its id to the full line in `tools_off` |
| A sound or template must go | `is_active = false` on its row |
| The whole version is bad | Stop the rollout in Play Console. Upload the fix; when phones can get it, set `min_version_android` |
| People are stuck on the update screen | Set `min_version_android` to `0` |
| Something of sharing or the hub shows | Both rows of `feature_flags` to `false`, then look into it |
