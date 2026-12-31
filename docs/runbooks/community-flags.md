# Community sharing and the meme hub: off, and how to turn them on (P6-13)

Part of the release checklist: `first-release.md`.

Both are built and stay in the code. Both ship **off** (owner, 30 Dec 2026, decisions 1A and 5A). Two flags in the database decide, in the table `feature_flags`:

| Flag | What it covers | First release |
| --- | --- | --- |
| `community_sharing` | Community tabs of Sounds, Templates and Stickers; "Share with everyone"; "Share as a template" | off |
| `meme_hub` | The Memes tab: posts, videos, reactions, comments | off |

**Why in the database and not in Firebase.** A flag in Firebase only hides buttons: anyone can call the server without the app. The database is what every request ends at, so the flag holds for the app, for an old version of the app, and for someone who writes their own. The app needs no flag of its own: it shows these parts only when the database lets it see them.

## What "off" does

| Someone tries to | Answer while off | Where it is decided |
| --- | --- | --- |
| See the Community tabs, "Share", the Memes tab | They aren't there | The app can't read the categories or the countries (row level security) |
| Read or search community sounds, templates, stickers, posts or comments with the app's key | Nothing comes back, also for items approved earlier | Row level security |
| Send a sound, template or sticker | 403 `off`, nothing stored | The Edge Function; if it is an older one, a trigger on the three `*_submissions` tables |
| Post, react or comment | 403 `off`, nothing stored | The Edge Function; if it is an older one, `hub_is_open` |
| Choose or change a username or photo (L-77) | 403 `off`, nothing stored | The Edge Function |
| See and delete what they posted, delete their account (L-76), or report something | Still works | On purpose: people must always be able to take their things back |

A flag that is missing, or a database that doesn't answer, counts as off. The finer switches still count when a flag is on: the four community categories (`categories.is_active`) and the hub's countries (`hub_countries`).

**What it doesn't do.** The picture or sound file of an *approved* item lies in the public bucket `media`: someone who saved its exact address could still open it. Today there is none (no approved item, checked 30 Dec 2026). Before turning a flag off later, delete the files of items that must be gone.

## Applying it

**Done on the live project on 31 Dec 2026** (steps 1 and 2; step 3 is still open), and both flags turned on for the owner's own test: turn them off before the app is in a store. For another project, or to do it again:

These change the project. Keep the order. The first migration alone already closes everything.

1. Apply the migration `supabase/migrations/20261230220000_feature_flags.sql`. It adds a table, two functions and three triggers and changes five read rules and `hub_is_open`. It deletes nothing.
   **Then `20261230230000_publishing_rules.sql` and `20261231090000_accounts.sql`, in this order** (`docs/content/publishing.md`, `sign-in.md`). The functions of step 2 need the last one: without it `submit-template` and `hub` can't take anything, also with the flags on.
2. Deploy the five functions, because they share `_shared/inbox.ts`:
   ```bash
   supabase functions deploy submit-sound submit-template submit-sticker hub account
   ```
3. Delete the old function `upload-starters` in the dashboard. It does nothing any more (it answers 410).

From step 1 on, **the owner's own hub and sharing tests stop too**. Finish them first, or test on a separate project (below).

## Checking it

**Before applying, on any computer with Postgres 16:** `supabase/checks/run.sh`. It builds an empty database from all migrations, fills it with approved community items, opens every finer switch, and checks that nothing can be read or sent. CI runs it on every pull request.

**After applying, on the live project** (reads only; the URL and the publishable key are in `local.properties`):

```bash
U=https://<project>.supabase.co; K=<publishable key>
for q in "categories?id=like.*_community&select=id" "hub_countries?select=country" "hub_posts?select=id" "hub_comments?select=id" "sounds?category_id=eq.sound_community&select=id" "feature_flags?select=id,is_on"; do echo "$q → $(curl -s "$U/rest/v1/$q" -H "apikey: $K")"; done
curl -s -w " %{http_code}\n" -X POST "$U/functions/v1/submit-sound" -H "apikey: $K"
```

Wanted: `[]` for the first five, both flags `false`, and `{"result":"off"} 403` for the last line. (An older function answers 400 there: step 2 is missing.)

**On a phone or emulator, with the app's data cleared:** Sounds has no Community tab, Stickers no Community tab, Templates no Community chip, Drafts and the result screens no "Share as a template" or "Post", and the bottom bar shows Drafts, not Memes. A phone that saw them before hides them the next time it loads with internet.

## Testing community features while they are off

Use a **separate Supabase project**, never the live one. Make a free project, apply the migrations, deploy the functions, turn its flags on, and put its URL and publishable key into `local.properties` for a debug build. Outside users have no way to it, and nothing they see changes.

## Turning one on

Not before all of this is true:

- [ ] The owner decided it, and the closed test has run.
- [ ] P6-12 (the lawyer's answers for the country) and the law check of L-73.
- [ ] The store forms are sent again with the answers for shared content (`docs/pm/policy/play-forms.md` F9 and "First release: which answers to send"; `app-store-forms.md`).
- [ ] The published privacy policy and support page describe it, with signing in and deleting an account.
- [ ] While the hub is open, `python3 scripts/media/hub_posts.py clean` runs once a week: it takes away pictures that a failed delete left behind.
- [ ] Signing in with Google works: every step and check of `sign-in.md`, on this project (L-76). Without it nobody can post a meme or share a template.
- [ ] Someone looks at new items every day (`community_sounds.py`, `community_templates.py`, `community_stickers.py`, `hub_posts.py review`, which starts with usernames and photos, L-77).
- [ ] For the hub: the country and the age are checked by the server too. Today the phone says which country it is in, and anyone can claim another; and the age is what the person types. Google's sign-in doesn't tell it (`docs/ux/specs/L-76-sign-in.md`).
- [ ] Its checks in `docs/qa/2026-12-30-full-app-test-list.md` passed on a phone.

Then, in the SQL editor of the live project:

```sql
update public.feature_flags set is_on = true where id = 'community_sharing';
update public.feature_flags set is_on = true where id = 'meme_hub';
```

Off again: the same line with `false`. It works at once for everything new; a phone hides the tabs the next time it loads.
