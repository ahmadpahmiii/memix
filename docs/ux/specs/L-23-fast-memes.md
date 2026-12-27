# L-23 to L-28 · Fast memes and templates

Owner, 27 Dec 2026: "i approve that concept, so create it and build it". Research: `docs/ux/research/2026-12-27-how-people-make-memes.md` and `2026-12-27-meme-templates.md`. Copy is in the string resources, in all five languages.

## L-23 · Start with a look, Next and caption starters
A photo meme in five taps from Home: Photo, the photo, a look, words, Done. Screenshots: `docs/ux/reviews/L-23/`.

- **Start with a look:** a row under the stage, in the place and with the motion of Make it a video meme, which waits for it. It shows for a photo nothing was done to yet: only photo layers, no format. It goes away with the first text, sticker, bubble, drawing or format, comes back with undo, and stays away for this visit once closed.
- **Tiles**, in this order: Classic, Caption bar, Bubbles, Panels, Demotivational. Each is the user's own photo in that format, with the word "Text" where the words go (`filter-tile-size` high, the photo's shape between 3:4 and 3:2, name under it in `label`). The names are the ones in the Formats panel.
- **A tap** puts the photo in the format and opens typing at its first text. Bubbles opens a bubble; Panels opens the picker for the second photo. Undo takes back the words, then the format.
- **Next:** while another text place of the format is still empty, the typing bar's button is **Next** (**Skip** while the field is empty) instead of Done. It keeps the words and types that place. The empty field names the place: Top text, Bottom text, Title, Subtitle. This is what Quick caption already did in the video editor (P4-14), now for formats.
- **Caption starters** (both editors): six ways a caption often starts, as buttons above the field while it is empty. A tap puts the words in and leaves the cursor after them. Not shown for a text that already has words or for the second text of two. The six are local jokes in each language, not translations; the native reviewer (P5-06b) checks them.

**Phone check:** Home → Photo → pick → Classic → type → Next → type → Done, counting taps and seconds; Caption bar; Bubbles; Panels and backing out of the picker; undo after each; large text size; TalkBack reads each tile's name.

## L-24 · The hit lands on the moment
Changes where a sound lands from the video editor's sheet (P3-05 → Where it lands, P4-14 → Sound + zoom).

- **The hit** is the first moment at half of the sound's own loudest level. It is read from the same loudness data the timeline draws.
- **Landing:** the hit is at the playhead, so the sound starts a little earlier. Zoom starts on the hit, not at the sound's start.
- **Close to the start of the video:** what would start before 0:00 is trimmed off the front of the sound. The user can drag it back out.
- **These land at their start, as before:** a sound longer than 30 s, a sound whose first loud moment comes after 5 s (music with an intro), a sound whose loudness can't be read within 1.5 s, and any sound placed with the playhead at the end of the video.
- **Not changed:** Move here still puts the *start* at the playhead, which is the way to get the old result. A sound chosen with Use in the Sounds tab still plays whole from 0:00. Drafts and undo work as before; the landing is one step.

**Phone check:** put the playhead on a fall, add Deep boom, Drum roll and Record scratch: each hits on the fall without dragging. Then the same with Zoom on.

## L-25 · Ready meme templates and "change this first"
Find the joke, change the words or the picture, export. Screenshots: `docs/ux/reviews/L-25/`. Source and license of the pictures: `content/ready-templates/README.md`.

- **29 photo and 8 video templates inside the app**, first on Home (the row is now called **Meme templates**) and in Templates, except under Trending. They work offline. Our own characters: a cat, a chick, a frog, a hen, a dog, a capybara, a gray cat.
- **What you see is what you get.** A card shows the finished meme with a sample joke in the phone's language. A tap opens the editor with exactly that: no screen in between, nothing to download.
- **Change this first:** a row above the tools (`QuickFillRow`) with one chip for every text and every picture of the template, in order. Close hides it for this visit. It takes the place of Start with a look and Make it a video meme.
  - **A text chip** opens typing. The field is empty with the sample as its hint, and the picture keeps the sample until the first letter. The words shrink to fit their place. Nothing typed: the sample stays. A second tap goes on from what was typed. **Next** or **Skip** goes to the next text.
  - **A picture chip** shows the choices in the same row: **Your photo**, then our characters. A tap swaps the picture and keeps its place, size and shape.
- **Photo:** the editor opens with typing already on the first text. **Video:** it opens on the preview, so the video can be played first.
- **Undo** takes back one change at a time. A template opened and left without a change leaves no draft behind once the next one is opened.
- **Known limit:** more than about 60 letters in a place made for a few words get small. The user can make the text bigger by hand.

**Phone check:** Home → a photo template → type → Next → Done → export, with a stopwatch and in airplane mode; swap a picture for a photo and for a character; a long text; a video template: play, change the words, replace the clip; undo after each; large text; TalkBack on the chips.

## L-26 · Another like this
Many people post a series: the same look with new words. Every meme someone made is now their own template.

- **Where:** the **Another like this** button on both Exported screens (it was Make another, which opened Home with the Create sheet; Done still goes Home, one tap from Create). And **Make another like this** in a draft's menu, between Rename and Duplicate.
- **What happens:** a copy of the meme opens in its editor with the "change this first" row (L-25): one chip per text and picture. The original draft stays as it was. "Monday" becomes "Monday 2"; a draft without a name stays without one.
- **Too little space:** from Drafts the "Not enough space" sheet, as for Duplicate. From the Exported screen Home opens with the Create sheet.
- **Analytics:** `project_create` with source `copy`. Duplicate still logs nothing.
- **"My templates" is the Drafts tab.** A second list of the same memes would only be one more place to look.

**Phone check:** export a photo meme → Another like this → change one text → export, with a stopwatch (goal: under 20 s); the same for a video; from a draft's menu; the first draft is unchanged; delete the first draft, the second still shows its pictures.
