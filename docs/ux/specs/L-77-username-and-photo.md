# L-77 · A username and a photo in the meme hub

Owner, 31 Dec 2026: "if this features login is done then at meme hub should show username, so after register login or at profile we provide a username and photo profile for user so meme hub become more sense about sosial media meme". Built the same day on top of L-76. **Off with the hub** in the first release.

## What it is, and what it isn't

- Somebody who is signed in is seen in the hub by a **username** and, if they want, a **photo**. They choose both. Nothing of their Google account is ever shown or taken over: not the name, not the picture.
- Somebody who isn't signed in still reacts and comments under the made-up name ("Sleepy Koala 42"), with its first letter in the circle.
- **Not part of it:** followers, messages, a page with everything one person posted, a text about oneself. A tap on a name does nothing.

## Choosing them

A page of its own (`ProfileScreen`), `canvas`, top bar with Back and "Username and photo". It opens:

1. **right after signing in, before the form** (Post, or Share as a template), while the hub is open and the person has no username yet. While the hub is closed nobody is asked;
2. from **About → Your account** and at the top of **My memes** (`ProfileRow`), only while the hub is open.

| Part | What |
| --- | --- |
| Photo | A circle of `avatar-large-size`, Choose, Change and Remove photo. The phone's own photo picker, so no permission. The middle square of the photo is taken, 288 px, drawn new: no place, camera or date goes along |
| Username | 3 to 20 of a to z, 0 to 9 and `_`, at least one letter. The field makes capitals small, turns a space into `_` and drops the rest while typing |
| Save | The one blue button. Then the form opens, or the page closes; the row in My memes and Your account says that it waits |
| Under it | We look at both first, usually within a day |

| State | What shows |
| --- | --- |
| Too short, only digits | "Use 3 to 20 letters, numbers or _, with at least one letter." |
| Taken (also one that waits for somebody else) | "Somebody has this username. Choose another one." |
| Sounds like us (memix, admin, official, moderator, support …), or 7 digits and more (a phone number) | "You can't use this username. Choose another one." |
| A sixth change on one day | "That's enough changes for today. Try again tomorrow." |
| The owner said no | One line on top, and on the row in My memes and Your account |
| Offline, failed, a photo that doesn't open | One line above the button, read out by a screen reader |

## The owner looks first

Like everything people share, a username or photo shows for others only after the owner's yes (`hub_posts.py review`, people come first). Until then others see the ones from before, or the made-up name. Refused, they are gone from the server.

**A report** (More → Report → "Their username or photo"): the person is told apart from the meme. When three different people report the same person, the username and photo are hidden until the owner looks; after the owner's yes, the same username and photo can't be reported again; a new one can. **Block this person** covers the username too, also after they change it.

## Where they show

The circle and the name on every card, over a meme on its own, on every comment, and in "Made from …". On the Post form a row says how others see you. `Avatar` and `ProfileRow` in `:core:ui`; the circle is `avatar-size` in lists. The photo has no text for screen readers: the name next to it is read.

## Deleting

Delete account takes the username, the photo, the memes and the comments under that username with it. Reactions, and comments written while signed out, belong to the phone, not to the account: My memes deletes them. They carry the same public number as what the person sends under their username, so somebody who reads the raw data can tell that they belong together; the privacy policy says so. The username is free again for others.

## Copy

"Username" is the everyday word in Indonesian too (`l10n/allow-same-as-english.txt`). The page says plainly: don't use your real name; no other people, no children, nothing from movies, shows or games.

## Statistics

`hub_profile_save` (photo: `new` or `none`) and `hub_report` with reason `profile`, what `person`. Never the username.

## Checked, and not

Every rule on a local database (`supabase/checks/accounts.sql`, in CI); the functions, the owner's scripts and the real rules together against a stand-in for storage and sign-in; the screens drawn on a desktop in five languages and at 200% text (`docs/ux/reviews/L-77/`). **Not checked:** a phone (the photo picker, the keyboard, a screen reader), the live project, a real Google account.
