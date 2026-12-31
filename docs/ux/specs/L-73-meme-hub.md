# L-73 · The meme hub, stage 1

**Stages 2 and 3 are built too (L-74, L-75): `L-74-meme-hub-talk-and-video.md` wins wherever the two differ** (reactions instead of one laugh, comments, answers, the Memes tab, videos, the sharing statement and the analytics).

Research and reasons: `docs/ux/research/2026-12-30-meme-hub.md` (the owner took option A nine times, 30 Dec 2026). Prototype: `design/concepts/meme-hub.html`. Pictures of the built screens: `docs/ux/reviews/L-73/`.

**What it is:** people post a finished photo meme. The owner looks at each one first. Others laugh at it and make their own version. No accounts, no comments, no followers, no messages, no ads. *(Changed 31 Dec 2026: posting needs a Google account, `L-76-sign-in.md`; the rest doesn't. A signed-in person is seen by a username and photo they chose, `L-77-username-and-photo.md`; the made-up name below is for everybody else, and "Another name" is gone.)*

**It ships switched off.** The table `hub_countries` is empty, so nobody sees a row, a button or a post. Opening a country is one command (`scripts/media/hub_posts.py open ID`) and needs no app update.

## Entry and exit

| Where | What | When |
| --- | --- | --- |
| Home, above "Meme templates" | **Memes from people**: six pictures and "See all" | The hub is open in the phone's country and has a post |
| Photo Exported screen and a photo draft's menu | **Post to Memix**, in the place of "Share as a template" | The hub is open. Closed: "Share as a template" is back |
| About sheet | **My memes on Memix** | This phone posted, laughed or reported once, also while the hub is closed |

Back always goes one screen back. The editor opened by "Make my version" goes back to the meme.

## Screens

**Memes** (`HubFeedScreen`). Title, "My memes", then Hot · New · This week. One column, at most 480 wide. One request of 40 posts in the app's language and English, then "That's everything for now. Your turn?" and the blue "Make a meme".

**The card.** Made-up name and age, "Version of a meme by …" (a tap opens that meme), the picture, then laugh, versions, share and "Make mine" (short for Make my version, so it fits one line on a small phone).
- The picture is never cut. Up to 4:5 it fills the width; a taller one is shown whole on black.
- **Laugh:** a tap fills the face white, with a small bounce and a light tick. A second tap takes it back. The number shows from 1. Two taps on the picture laugh too. With reduced motion there is no bounce.
- **More:** Report, Hide, Block (Hide and Block have Undo). On your own meme: Open My memes.

**One meme** (`HubPostScreen`). The same card with the blue "Make my version", then the versions in two columns, newest first.

**Make my version.** The picture without its words opens as a new photo draft, the words in their places, ready to type over. The picture's origin (`template/hub/<post id>`) names the first meme, so a post made from it says what it is a version of.

**Post to Memix** (`PostToHubScreen`). The meme as others will see it, "Others see you as Sleepy Koala 42" with "Another name", the switch "Others may make their own version" (on), the sharing statement (off), and the blue "Post".
- A meme with a picture from the web search or a GIF can't be posted. The screen says so.
- Without the versions switch, only the finished picture leaves the phone.
- A meme without words may be posted.

**My memes** (`MyHubScreen`). Each meme with Waiting, Everyone can see it (laughs and versions), being checked again, or Not accepted with the reason. The versions switch, Delete, and "Delete everything I posted".

## Age

Looking is for everyone. Before the first laugh or post: **"What year were you born?"** Laughing and posting open in the year the person turns 17; with only the year known, that is when everyone born in it is 16. Asked once. The answer stays on the phone. Someone who is too young can still look and make versions for themselves.

## States

| State | What shows |
| --- | --- |
| Loading | Nothing for 300 ms, then quiet gray places |
| Offline | The Hot list loaded last, with a line that says so; without one, "Can't load memes" and Try again |
| Empty | "No memes yet" and "Make a meme" |
| The meme is gone, hidden or blocked | "This meme is gone" |
| A laugh or report that didn't arrive | A message; the laugh goes back |
| Too many posts | "We can't take more memes right now. Try again tomorrow." |

## The sharing statement (version 1)

> **I may share this, and it hurts nobody.** I made it or may use everything in it. No scenes or characters from movies, TV or games. No photo of someone else without their OK, and no children. Nothing sexual or hateful. Others may see it, share it and, if I allow it, make their own version.

A change of meaning needs a new number: `HUB_TERMS_VERSION` and `TERMS_VERSION` in `supabase/functions/hub`.

## Copy

English and the four translations are in `feature/hub/src/commonMain/composeResources`. The made-up names are lists of 12 adjectives and 12 animals per language. A post stores the places in the lists, so everyone reads the name in their own language. **Never change the order of the lists.** The animals are all masculine in Spanish and Portuguese, so the adjectives fit.

## Accessibility

- The words of a meme are real text: "Meme by Sleepy Koala 42. Words: …".
- Laugh is a switch with its number spoken. All targets are at least 48.
- At 200% text the main button goes under the icons, and forms scroll with their button in reach.

## Analytics

`hub_open`, `hub_post_view`, `hub_laugh`, `hub_version_start`, `hub_post_submit` {version: yes, no}, `hub_report` {reason}, `hub_block`. Never which post, whose, or any words.

## Not in stage 1

Ready-made replies, a Memes tab, video memes, an automatic check for nudity, the Memix mark on a picture shared from the hub, the age signals of the app stores.
