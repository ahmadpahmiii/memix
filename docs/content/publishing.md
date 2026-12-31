# What a sound or a template needs before it goes live

For our own sounds, templates and sticker packs. The commands are in `.agents/skills/backend-supabase/references/content-intake.md`; this page says what must be true, and who checks it. The owner finds the content, clears its license and approves it. Nobody else can.

## The rules, and what enforces them

An item is **off when it is added**. It can only be switched on, and can only stay on, when all of this is true. The database refuses it otherwise, whoever tries: a load script, the dashboard or a later edit (`20261230230000_publishing_rules.sql`).

| Rule | Column | Refused |
| --- | --- | --- |
| We know where it comes from | `source_url`: the page, or `own:` and where we made it | empty, `todo`, `unknown`, `n/a` and the like; any YouTube address |
| We may use it | `license_type`: `CC0`, `CC-BY`, `own`, `royalty-free`, `licensed` | anything else |
| We can prove it | `license_proof`: an https address or a file under `content/` | empty, `todo`, `unknown` and the like |
| The maker is named where needed | `credit` | empty with `CC-BY` |
| A person approved it | `approved_by` (always `owner`, never a name: the app's key can read it) and `approved_at` | either one empty |
| Indonesians can read and find it | `title.id` | empty when `regions` has `ID` |
| It sits in a real category | `category_id` | a category of another kind, or a collection |

Switching an item **off always works**, whatever is missing.

**The database doesn't notice a changed file.** Whoever changes the file, the license or the source of a live item by hand must have it approved again and write the new date. The intake scripts do this by themselves.

The intake scripts check more, before anything is uploaded: only `CC0`, `CC-BY` and `own` (the other two need the owner's separate approval), the credit of every template, the files themselves (loudness, length, size), a list of refused words in five languages, and that nothing changed after the approval. They write the approval into the row.

**What no program can check, so the owner does, for each item:** listen to it or look at it from start to end; open the source and the proof; no song, film, show, game or cartoon, no famous character, no private person's voice or face without their yes, no child; no sexual content, slurs or strong swearing; a claim about a real person is out. For Indonesian words: a native speaker reads them. Translated titles are machine drafts until then.

## Categories, regions and tags

- **Category:** one per item, the drawer it lives in. Sounds `sound_*`; templates `template_photo_*` or `template_video_*`, which decides the side they show on.
- **Region:** `ID` = shown in Indonesia, also in the Sounds tab's Local list. `global` = shown everywhere, Indonesia included. Something in Indonesian only: `{ID}`. A template with words in English that works anywhere: `{global}`.
- **Tags:** the words people type to find it, Indonesian ones too, slang included. The app never shows them. Search looks through every language's title and the tags.

## Hand-picked collections

A collection is a chip such as "Buat akun meme" or "Lebaran", made by hand. It isn't "Trending", and never shows there.

1. Add it to `categories`: an id with `_pick_` in it (`sound_pick_lebaran`, `template_photo_pick_lebaran`, `template_video_pick_lebaran`), its `kind`, its `name` in five languages, and its place in `sort`. Leave `is_active` at `false`.
2. Add that id to the `tags` of each item. An item can be in many collections and keeps its own category.
3. Set the category to `is_active = true`. The chip shows after the app's next refresh (within 24 hours).

To end it: `is_active = false`. The items stay where they were. Chips can't hide themselves when empty, so check that the collection has items for the places it shows: the Sounds tab's Local list needs items with `ID`, its Global list items with `global`.

A collection needs an app version with this change (P6-18); older ones would show the chip with nothing under it.

## "Trending"

`trending` is for what is really going around, and each row says how we know: `evidence` (at least 10 characters) holds links and the date we looked. The database refuses a row without it. No numbers are made up, and our own favorites go into a collection. With no rows for the month, the app says "No trending sounds yet" and Home leaves the section out.

## When someone complains

Set `is_active = false` first, look into it after. Write the outcome on the `reports` row and answer within 72 hours.

## Where we are (30 Dec 2026)

Live: 10 sounds, no templates, no packs, no trending rows. The 37 templates inside the app don't come from this database. **The new rules are live** since 31 December 2026 (`20261230230000_publishing_rules.sql`); the 10 sounds count as approved by the owner.
