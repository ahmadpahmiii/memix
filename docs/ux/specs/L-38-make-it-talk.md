# L-38 · Make it talk

Owner, 28 Dec 2026: decision B of `docs/ux/research/2026-12-28-video-meme-features.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-38/`.

**Job:** "my cat says this". Today that takes another app, or a mouth moved by hand picture by picture.

**Done when:** a photo of a cat says a recorded sentence, the mouth shut in the pauses, the same in the exported file.

## The tool
**Talk** (icon `talk`) stands after React on the main bar. A tap:
1. Lands a mouth at the playhead, on the biggest face when it finds one (a second mouth goes to the second face), else a little under the middle.
2. When a sound plays under the playhead, the mouth says it at once: a voice first, then a meme sound, then the video's own sound. Without one it opens and shuts by itself.
3. Opens the Talk panel and plays once.

It is one step: **Undo: Make it talk**.

## The panel
From top to bottom, each tap applies at once and plays:
- **The sounds of the video**, one chip for each, with its time. Tap one and the mouth says it. No chips while there is no sound.
- **Record** opens the Voiceover panel; the take comes back here and the mouth says it. **Meme sounds** opens the sounds sheet the same way. The new sound and the mouth that says it are one step.
- **The mouths:** Smile, Lips, Teeth, Fangs, Muzzle, Beak. All drawn by us (`content/moving-stickers/`), also a tab **Mouths** in the Stickers sheet. Their squares are light, because some mouths are only a dark line while shut.

A mouth is a sticker: drag, turn, resize, Position, Opacity, Follow (so it stays on a head that moves), Split, Duplicate, Replace. Its own bar starts with **Talk**, which opens the panel again.

## Rules
- The mouth shows for as long as the sound is heard. Trim it and it still says the right part. One that moves with keyframes keeps its own time.
- A photo at the end of the video lasts as long as what is said, up to 30 seconds: recording makes room first, and the photo then ends with the take. A video keeps its length.
- A pause is a shut mouth. Loud is wide open. Each syllable is measured against the sounds around it, so an even, quiet recording moves too.
- The mouth keeps what it learned. **Moving or changing the sound afterwards doesn't take the mouth along:** tap the sound's chip again.
- A silent sound: "That sound is too quiet to move the mouth. Try another one."
- At most four moving stickers at once, as for every moving sticker.
- Only a drawing on top. Memix never changes a real face.

## Not in it
- Mouth shapes for each letter ("oh", "ee"): the opening is what makes it funny, and it works in every language.
- The photo editor: a photo has no time. **Make it a video meme** brings the photo here.

## Accessibility
The chips and the mouths are single-choice groups with names. The landing is spoken. Everything the panel does needs no drag; **Position** moves the mouth.

## Analytics
`tool_use` with tool `talk`; the value is what it says: `voice`, `sound`, `video`, or `none` for a mouth without a sound.

## Phone checks (nobody ran it on a phone)
1. A photo of a cat, Talk, Record, one sentence. Does the mouth keep time with the voice, in the preview and in the exported file? If it is late, it is the sound's delay on that phone: say how it looks.
2. A selfie video: does the mouth land on the mouth? Then **Follow**.
3. The same on an iPhone.
