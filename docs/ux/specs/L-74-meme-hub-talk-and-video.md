# L-74 and L-75 · The meme hub: reactions, comments, answers and video

Stages 2 and 3 of the hub, on top of `L-73-meme-hub.md`, which still holds for everything not said here. Owner, 30 Dec 2026: "just create it for all stage until done, merge it to main, allow people comment and react". Pictures of the built screens: `docs/ux/reviews/L-74/`.

**What changed from the first plan:** stage 1 said no free text (decision 2A) and no videos. Now people may write their own comments and post videos. The rule that nobody sees something before the owner approves it stays for memes and for written comments.

## Reactions (L-74)

Four: **Laugh, Love, Wow, Sad.** One per person and meme.

- **On a card:** a tap laughs. A second tap takes back whatever was chosen. A long press opens "Choose a reaction" with the four; screen readers get it as an action. The number counts all four.
- **On the post's own screen:** all four next to each other, each with its number.
- Chosen is a white, filled face, with the small bounce and the light tick of stage 1.

## Comments (L-74)

A section under the post, newest first.

- **Twelve ready-made replies** in a row that scrolls sideways ("This is me", "Too real", "Who did this?" …). A tap sends it and everyone sees it at once, each reader in their own language. A comment stores the place in the list (`hub_replies`): **never change the order**.
- **Own words**, up to 200 characters. The owner reads them first (`hub_posts.py review`). Until then only the writer sees them, with "Only you see this until we've checked it."
- Links, @names, email addresses and phone numbers are refused, on the phone and again on the server.
- The writer goes by the same name as on their memes: the username once they have one (L-77), else the made-up name.
- **More:** Report, Hide, Block (Hide and Block have Undo). Own comment: Delete. The maker of a meme can delete any comment under it.
- Looking is for everyone. Reacting and commenting ask the birth year once, as laughing did.

## Answer with a meme (L-74)

"Answer with a meme" on the post's screen opens Create. The Post form then has the switch "Post it as an answer to Sleepy Koala 42" (on). Answers have their own part under the comments; a card says "Answer to a meme by …". A meme made with "Make my version" is a version, not an answer. The choice is forgotten when the app closes.

## The Memes tab (L-74)

While the hub is open in the phone's country, **Memes** has the place of **Drafts** in the bottom bar. **Your drafts** is then the first row on Home: the last eight, and "See all" for the whole list with "Open a file". With the hub closed Memes isn't there and Drafts keeps its place; since P6-21 Home shows the same row then too, but only when there is a draft (`P1-14-drafts.md` → On Home). The hub's sheets sit over the bottom bar.

## Video memes (L-75)

- **Posting:** "Post to Memix" on a video's Exported screen and in a video draft's menu. At most 30 seconds; a longer one gets "Your video is too long". The phone makes a small copy (720p, about 7 MB for 30 seconds) and shows how far it is.
- **Nothing plays by itself.** Lists show a picture out of the video with a play mark. On the post's screen a tap plays it with sound, another tap pauses. It stops when the screen is left, and after three times.
- Others can't make a version of a video, so "Answer with a meme" is its blue button.
- The owner's script makes every video anew before anyone else gets the file.

## My memes

Each meme also says its reactions, comments and answers. Below them **My comments**: what each says, whether it waits, is seen or was not accepted, and Delete. "Delete everything I posted" takes comments and reactions along.

## The sharing statement (version 2)

Version 1, and now also: music, songs of artists, and videos of other people. `HUB_TERMS_VERSION` and `TERMS_VERSION` in `supabase/functions/hub` are 2.

## States

| State | What shows |
| --- | --- |
| No comments | "Nobody said anything yet." |
| Comments can't be read | "Can't load the comments right now." The rest of the screen works |
| A comment with a link, @name, address or number | A line under the field; the words stay |
| A comment that didn't arrive | A message; the words stay |
| 100 ready-made replies or 30 written comments a day | "That's enough comments for today. Come back tomorrow." |
| A video that can't be loaded | The picture, "Can't play the video", and a tap tries again |

## Analytics

`hub_react` {kind} (was `hub_laugh`), `hub_comment` {kind: ready, words}, `hub_answer_start`, `hub_video_play`, `hub_post_submit` {kind: photo, video; from: version, answer, none}, `hub_report` {reason, what: post, comment}. Never the words.

## Not built, on purpose

Accounts, followers and messages (no accounts, CLAUDE.md). An automatic check for nudity: a person looks at everything anyway. More languages: the hub already speaks all five.
