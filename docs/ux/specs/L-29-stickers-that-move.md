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
