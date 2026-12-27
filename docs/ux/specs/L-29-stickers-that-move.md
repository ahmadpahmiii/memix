# Stickers that move, from us, from users and from the internet (L-29, L-33, L-34)

Owner, 27 Dec 2026: "build the stickers, meme moments and face follow after merge, make it dynamic for community to add their own gift, picts or characters or animation", "allow user can drag and drop some confuse stickers or gif then drag it at above head person", "get safe public api for gif like at instagram story". Builds on `P4-12-stickers-in-video.md` (the sheet, landing, limits), which stays true where this file says nothing. Research: `docs/ux/research/2026-12-27-video-meme-animations.md`.

## L-29 · The stickers that come with the app

**Job:** "put a crying cat on the punchline", on a new phone, without internet.

**Done when:** a crying cat moves in the sheet, in the preview and in the exported file; question marks can be dragged above a head; both editors have the same stickers; nothing needs internet.

### What is in it
71 stickers in five tabs after **My stickers**: **Characters** (our cat, dog, frog, duck, hen, chick and capybara crying, laughing, clapping, panicking), **Faces** (faces, and things that go on a face: tears, sunglasses, laser eyes, sweat, a clown nose), **Confused** (question marks, dizzy stars, a scribble, thinking dots, a spiral, a loading ring: all drawn to sit above a head), **Hands** (petting, slapping, pointing, clapping), **Marks** (boom, arrow, circle, speed lines, 100, siren). How they are made and their license: `content/moving-stickers/README.md`.

### What changes in the sheet
- **A pack's stickers move on their tiles.** This changes the rule "nothing loops in the chrome" (MOTION 2) for these tiles only: they are the content being chosen, and a still picture doesn't say what a moving sticker does. They stand still while the list scrolls, and always when the phone's "remove animations" setting is on. **My stickers** stay on their first frame with the play chip: a user's own GIF can be 15 MB, and several at once would fill the memory.
- The play chip shows only where a moving sticker stands still for that reason.
- The credit line under the tabs is "By Google (Noto Emoji), CC BY 4.0" on the tabs that hold an emoji.
- With no stickers of their own yet, the user sees **Characters** first.
- A tap lands the sticker as before: at the playhead, moving, selected; drag it anywhere, pinch and turn it. In the photo editor it moves on the canvas and in a GIF export.
- The two debug fixture packs left the sheet; their files stay for the debug scenes.

### Copy
The tabs' names come from the packs' manifest: Characters / Karakter / Personajes / Personagens / कैरेक्टर · Faces / Wajah / Caras / Rostos / चेहरे · Confused / Bingung / Confusión / Confusão / कन्फ्यूज़ · Hands / Tangan / Manos / Mãos / हाथ · Marks / Tanda / Marcas / Marcas / निशान.

### Phone checks (nobody ran it on a phone)
1. Open Stickers in both editors: the tiles move, the sheet scrolls without a hitch, and the phone doesn't get warm after a minute on a tab.
2. Add the crying cat to a 10 second video, export, play it in the gallery: it moves the same way.
3. Drag "question marks" above a head, pinch it smaller, then trim it: it stays where it was put.
4. Turn on "Remove animations" in the phone's settings: the tiles stand still.
5. In airplane mode everything above still works.

## L-33 · Stickers from other people

**Job:** "I want the one everybody uses", and "I drew a cat, let others use it".

**Done when:** a sticker sent from one phone shows in another one's Community tab after the owner approved it, moves there, and lands in a project like any other.

### The Community tab
- It stands after **My stickers**, before the packs, and exists only while the owner has it switched on. The phone remembers the switch, so the tab is there at once and without internet.
- From top to bottom: the **search field** (results update 0.35 s after the last letter, a spelling mistake is fine), **Share yours**, the line "Touch and hold a sticker to report it.", the stickers, newest first. More load at the end of the list.
- The tiles move like a pack's. The name the sender gave is spoken by a screen reader and is what the search reads; it isn't written under the tile.
- A tap downloads the full file and lands it, as before. Without internet the toast says so.
- **Instead of the list:** "Searching…"; nothing shared yet; no sticker for the words; offline and failure, both with **Try again**. While a new search runs, the last results stay.

### Sharing one
- **Where:** **Share yours** (pick a GIF, WebP or PNG; it is kept in My stickers too) and **Share with everyone** in the long-press menu of My stickers.
- **The form** takes the sheet's place, with a back arrow: the sticker as it moves, a name (at most 60 characters), the statement's switch, what happens next, **Send**. Send says what is missing and goes there. Offline, limit and failure keep the form. When it is sent the sheet comes back with "Sent. We'll check it before others can see it."
- A moving file over 3 MB can't be shared; the form says so and shows no Send.

### Reporting one
Touch and hold a community sticker → **Report this sticker** → one of four reasons, which sends it. The sticker is then gone from this phone's list. A screen reader gets the four reasons as actions of the tile.

### The sharing statement, version 1
> **I made it, or I'm allowed to share it.** Anyone may use it in their memes. No characters or scenes from movies, TV or games, and no picture of someone else without their OK.

(`stickers_share_agree`, `stickers_share_agree_body`.) It is the license record of a community sticker. **A change of meaning needs a new version** in three places: this heading, `STICKER_TERMS_VERSION` (`:core:domain`) and `TERMS_VERSION` (`submit-sticker`). It goes on the legal check with the ones for sounds and templates.

### What leaves the phone
The sticker, its name, the app's language. A still one is drawn anew at 512 px, a moving one loses everything that isn't a picture or its timing (comments, EXIF, XMP, color profile), so no place, phone or name goes along. No id of the person or the phone. The server sees the network address and keeps a scrambled form of it for a day (20 stickers a day from one place, 60 waiting).

### Approval (owner)
Look at every sticker, a moving one to its end. Refuse a famous character, a scene from a film, show or game, a person who didn't agree or a child, sexual content, slurs, fast flashing. Steps: `content-intake` skill → Community stickers.

### Analytics
`add_sticker` with value `community`; `sticker_submit {format}` when the server took one; `sticker_report {sticker_id, reason}`. Never the name, the words typed or the picture.

### Phone checks (after the owner's steps in `docs/pm/STATUS.md`)
1. With the switch off there is no Community tab and no "Share with everyone".
2. Share a GIF, a cut-out and a photo; run the script to the end; find them on a second phone by a word of their name, also with a typing mistake; they move, and land in both editors.
3. Airplane mode: the tab stays, says offline, and Try again works after connecting. In the form, Send says offline and keeps what was typed.
4. Report one: it is gone from the list, also after a restart.
5. A GIF over 3 MB: the form says so.
6. Scroll the tab fast: no hitch, and the phone doesn't get warm.
7. TalkBack reads names, the switch and the messages, and offers the four reasons.
