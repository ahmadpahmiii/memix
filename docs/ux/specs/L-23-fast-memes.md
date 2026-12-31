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

## L-27 · Community templates
A finished meme becomes a template for everyone. This is how the app gets many templates without us drawing them. Screenshots: `docs/ux/reviews/L-27/`. Switched on by the owner on 30 Dec 2026 (two community categories); while they are off the app shows nothing of it.

- **Where:** **Share as a template** on both Exported screens (only when the meme has words) and in a draft's menu.
- **What others get**
  - **Photo:** the picture without its words, as one new JPEG (1080 px on the short side, smaller only when the file is too big), and the words as fields with the same place, size, turn and look. Stickers, drawings and see-through words are part of the picture.
  - **Video:** only the recipe: how long each of the first eight clips is, the words with their times and look, the library meme sounds, the effects. **No frame and no sound of the user's own leaves the phone**: own sounds, voiceovers, pictures over the clip and transitions are left out. The card shows one of our characters in place of the clips.
- **The screen:** the card exactly as it will look, what others get in one or two lines (for a photo also that they see what is under the words), for a video **All the words others get** as a list (the card shows only the ones on screen at the end; a long chat or tapped words send more), a name (at most 60 characters), the statement's switch, what happens next, and **Send**. Send says what is missing and goes there. Offline, limit and failure keep the form. Sent and "No words to change" are full screens with Done.
- **First, since 31 Dec 2026:** the year of birth, then a Google account (`L-76-sign-in.md`).
- **Then:** nobody sees it before the owner looked at it and approved it. It then shows in Templates like any other, under **Community**, with the line "Shared by someone who uses Memix". It has no preview video: the card is all there is.
- **Report:** every catalog template has **Report this template** at the end of its screen; one tap on a reason sends it. After that the row says "Reported. Thank you."
- **Hide this template (L-71):** above Report, only for a template another person shared. It works as "Hide this sound" (`L-22-community-sounds.md`): out of the Templates tab, its search and Home on this phone; "Hidden on this phone. Show again" takes it back while the screen is open. Memes already made with it stay.
- **A meme sound of the library** in such a template is downloaded when the template opens, at most 15 seconds; without a connection the template opens without it.
- **The blue button** of the Template screen now stays clear of Android's navigation buttons.

### The sharing statement, version 1
> **I made it, or I'm allowed to share it.** This goes for the picture and the words. Anyone may use them in their memes. No characters or scenes from movies, TV or games, and no photo of someone else without their OK.

(`templates_share_agree`, `templates_share_agree_body`.) It is the license record of a community template. **A change of meaning needs a new version** in three places: this heading, `TEMPLATE_TERMS_VERSION` (`:core:domain`) and `TERMS_VERSION` (`submit-template`). It goes on the legal check with the one for sounds. It doesn't make someone else's character legal, so the owner's own look at each template is the real gate.

### What leaves the phone
Photo: the card picture, the picture without words, the words, the name, the app's language. Video: the card picture (our character, their words), the recipe, the name, the app's language. No id of the person or the phone. The server sees the network address and keeps a scrambled form of it for a day (20 templates a day from one place, 100 waiting).

### Approval (owner)
Open both pictures (the card is the sender's and can hide what the template brings) and read the words. Refuse a famous character, a scene from a film, show or game, someone who didn't agree or a child, sexual content, slurs, and anything that says something about a real person. Strong swearing is refused by the script (templates keep the P6-09 rule). Steps: `content-intake` skill → Community templates.

### Analytics
`template_submit {editor}` when the server took it; `template_report {template_id, reason}`. Never the name, the words or the picture.

**Phone check** (after the owner's steps): share a photo meme and a video meme, run the script to the end, open both on a second phone and change the words; the photo has the words in the same place and look; the video's sound plays on time; airplane mode keeps the form; report a template; with three navigation buttons the blue buttons of both screens are free; TalkBack reads the switch and the messages.

## L-28 · Find a template
Owner: "the experience when i want to create meme is googling template then edit the title". So the googling happens in Memix, and where Memix has no picture it hands over to Google and takes the picture back. Screenshots: `docs/ux/reviews/L-28/`.

- **A search box** on the Templates tab, between the heading and the Photo/Video switch. It scrolls away with the heading, so the grid keeps its room.
- **What it finds, both sides at once:** a template's name in all five languages, its category, the animal in it, and the famous names people know the joke by ("spongebob", "bob esponja", "drake"). Those names are hidden words: they never show on the screen. Words like "meme" and "template" are ignored, one wrong or missing letter is fine, accents don't matter.
- **How fast:** the app's own templates answer while typing, without internet. 300 ms after the last letter the catalog is asked too.
- **Filters:** the switch says how many there are on each side ("Photo · 4", "Video · 0") and moves by itself to the side that has some, until the person taps a side. Under it one chip per category that is among the results, when there are at least two.
- **A famous character we may not ship** (SpongeBob, Spider-Man…) finds the same joke with our own characters. No picture of those characters is in the app or the catalog (decision log, 27 Dec 2026).
- **Find on Google:** always after the results, and as the main button when nothing fits. It opens Google's picture search with the typed words plus "meme template", since 28 Dec 2026 inside Memix, where one button takes the open picture into the photo editor: `docs/ux/specs/L-35-browse-memes.md`.
- **Back** or the box's Clear ends the search; the side, chip and list from before are there again.
- **Offline:** the app's own and the saved templates, with the line "You're offline. Showing what's saved."
- **Also changed:** the tab opens on **Photo**, now the first of the two (29 of the 37 templates are photos, and most searches are for a picture). The type badge ("Photo", "Preset") is gone from the cards of our own templates, where it covered words of the joke; TalkBack still says the type.

### Analytics
`template_search {results, offline}` when a search settles; `template_web_search {results}` when the picture search opens, with how many templates Memix had. Never the words. Many `template_web_search` with 0 results means: draw more templates.

**Phone check:** type "spongebob", "bob esponja" and a word with a typing mistake; the picture search has its own check (L-35); the end of the list can be scrolled out from under the keyboard; Back ends the search first; airplane mode; TalkBack says the number of results once.
