# L-37 · Replay

Owner, 28 Dec 2026: decision B of `docs/ux/research/2026-12-28-video-meme-features.md`. Copy is in the string resources, in all five languages. Screenshot: `docs/ux/reviews/L-37/sheet.png`.

**Job:** "show that fall again, slowly", without splitting, copying, slowing down and zooming by hand.

**Done when:** a fall is shown again in slow motion with one tap, and one Undo takes it away.

## The tool
**Replay** is the first tile of the **Meme moments** sheet (L-31), with the `reverse` icon in place of a sticker. The sheet's line says what it does.

A tap, with the playhead just after the moment:
1. The clip is cut at the playhead. Its last 2 seconds play again right there, at half their speed (so 4 seconds), while the picture slowly comes closer.
2. It is one step: **Undo: Replay**.
3. The sheet closes and the replay plays once. The zoom is selected, so the next tap can be **Pick a spot** (L-30), which aims it at a face.

Everything it adds is ordinary: a clip with a speed and an effect, to trim, change or delete.

## Rules
- Less than 2 seconds played: what there is, from 0.3 seconds on. Under that, and right after a cut, it takes the end of the clip before. At the very start of the video it says "Move the playhead to just after the moment, then tap Replay."
- On a photo or a held frame: "Replay needs a video. Move the playhead onto one first."
- A clip that is already faster or slower plays again at half **its** speed. A clip with a speed curve plays again at 0.5x.
- The clips after it move on. Sounds, captions and stickers further on stay where they were, as after Freeze frame.
- The clip's own sound plays slower with it. Mute is in Speed.
- Three effects there already: the replay lands without its zoom.

## Not in it
- The photo editor: there is no time in a photo.
- Choosing the length or speed first: both are one tool away on the clip that lands.

## Accessibility
The tile says "Replay, 1 of 9". The landing is spoken with its time.

## Analytics
`tool_use` with tool `replay`. Its parts log nothing of their own.

## Phone checks (nobody ran it on a phone)
1. A real fall: is half speed slow enough, and is 2 seconds the right length?
2. The slowed sound: funny or annoying? If annoying, the replay should land muted (one line in `ReplayEdits.kt`).
3. No stutter where the replay starts, in the preview and in the exported file.
