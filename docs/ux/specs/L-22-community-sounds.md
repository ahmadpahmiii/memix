# L-22 · Community sounds

Owner, 27 Dec 2026: "as a user can add sound … maybe we can add sound from community, so other user can see that menu and list of sound from community, add sound and image icon or template icon placeholder if user not put that just auto create image with title of sound". Copy is in the string resources, in all five languages. Pictures: `docs/ux/reviews/L-22/`. Server and code: `docs/TECHNICAL_DESIGN.md` → Community sounds.

## Job
"I made a funny sound, let others use it" and "show me what other people made". Two rules hold it together: **nobody sees a sound before the owner has listened to it**, and **sharing is always a choice about one sound**; everything else the person makes still stays on the phone.

## Community tab
- **Where:** a tab between Global and Favorites, in the Sounds tab and in the editor's sound picker. It is one category of the catalog (`sound_community`), so rows, pictures, search, preview, favorites, download and Report work as on the other tabs. No chips.
- **Hide this sound (L-71, owner, 30 Dec 2026):** a row above Report in the details of a community sound, in the Sounds tab and in the editor's picker, with the eye with a line through it. One tap takes the sound out of every list and search on this phone, favorites and recents too, and stops it if it plays. The sheet stays open and the row says "Hidden on this phone. Show again", which undoes it. After the sheet closes there is no way back in the app. Nobody is told, and nothing is sent; a sound that breaks the rules should be reported as well. Our own sounds don't have the row
- **The switch:** the tab, the "Add your sound" row and "Share with everyone" show only while that category is on in the catalog; while it is off the server takes no sounds either. The owner switched it on on 30 Dec 2026. Switching it off again hides them on the next refresh; a sound itself is taken down by its own row (`is_active = false`).
- **First row, "Add your sound"** (Sounds tab only, hidden during a search): opens the file picker, puts the sound in My sounds and opens the share pane at once. The editor's picker only lists: someone in an edit wants to add a sound, not publish one.
- **Rows** say the length and "Community" in place of a credit; the details say "Shared by someone who uses Memix. Free to use in your memes." No names: there are no accounts, and a name field would invite personal details.
- **Empty:** "No community sounds yet", with what will come here.
- Community sounds are **not** in Global or Trending, so a sound we made always comes first; search finds them.

## Share pane
A pane of the My-sound details sheet ("Share with everyone", Secondary), like Rename. In this order:
1. **The player row** of the details, so people can hear what they are about to share.
2. **Name**, filled with the sound's name, at most 60 characters.
3. **Picture**, one row of tiles that scrolls to the sheet's edges: **made from the name** (picked to start with), **pick a photo** (the photo is cut to a square, 192 px), then the ten drawings of the starter sounds.
4. **The sharing statement** as a switch, off to start with (below).
5. **What happens next:** "We listen to every sound first, and not every sound gets in. Nobody sees who sent it."
6. **Send** (primary).

**The picture made from the name.** The name in capitals (Anton, or Teko when it has Devanagari letters) on one of four track colors, picked once per sound; never our blue, which is the color of the playing badge. It changes while the name is typed. The letters stay in the upper half, because lists put the play badge on the lower right corner: at most two lines, letters never under 9 dp in a list, and "…" when the name is still too long.

**States**
| State | What shows |
| --- | --- |
| Name empty, or the switch is off, and Send is tapped | A line under that field says what is missing, and it scrolls into view |
| Sending | Send is busy; the fields are locked; closing the sheet stops the sending |
| Sent | The sheet closes; "Sent. We'll check it before others can see it." |
| Offline, too many today, failed | A line above Send; everything typed stays |
| The photo can't be read | A line under the tiles |
| The sound is longer than 30 seconds | Only the player row and a message with the limit and this sound's length; no form |

The server answers "sent" for a sound it already has, so nobody has to understand why the same file doesn't go twice.

## The sharing statement, version 1
> **I made it, or I'm allowed to share it.** This goes for the picture too. Anyone may use the sound in their memes. No songs, no clips from movies, TV or games, and no one else's voice without their OK.

(`sound_share_agree`, `sound_share_agree_body`.) It is the license record of a community sound: it says the person has the right to share it and lets everyone use it. Each sent sound stores the version. **A change of meaning needs a new version** in three places: this heading, `COMMUNITY_TERMS_VERSION` (`:core:domain`) and `TERMS_VERSION` (`submit-sound`). Its exact words belong on the legal check (owner decision 2): it does not make a stolen clip legal, so the owner's own listening is the real gate.

## What leaves the phone
The sound (an `.m4a` whose title, artist, place and date tags are removed when it is imported), the 192 px picture, the name, and the app's language. No id of the person or the phone. The server sees the network address, as any server does, and keeps a scrambled form of it for a day, to stop one place from sending more than 20 sounds a day.

## Approval (owner)
Every sound goes through the normal intake: listen, look, approve or refuse. Refuse anything that is or contains a song, a film, show, game or cartoon clip or character, a private person's or a child's voice, sexual content or slurs. Swearing is fine (owner, 27 Dec 2026, 1B). Steps: `content-intake` skill → Community sounds.

## Accessibility
The tiles are one radio group, locked while sending: "Made from the name", "Pick a photo" or "Your photo", "Drawing 2 of 10". The statement's switch reads its title and body. Messages are read out when they show. Everything scrolls at 200% text. The sent toast is the app's normal one.

## Analytics
`sound_submit {picture: title | photo | drawing}` when the server took it; never the name or the picture. `tab: community` on `sound_preview`, `sound_add` and `sound_favorite`.

## Not in this version
Trimming in the share pane (My sounds are used whole; the server takes 30 seconds), the sound of a gallery video from the Community tab (My sounds has it, then Share), a way in the app to take a sound back (the support page says how), a sender's name, "my shared sounds" with their status, likes and rankings, and an answer to a refused sound.
