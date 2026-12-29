# L-41 · Tap the words

Owner, 28 Dec 2026: decision B of `docs/ux/research/2026-12-28-video-meme-features.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-41/`. Since 29 Dec 2026 Memix can also put the words on the voice by itself (`L-67-words-on-the-voice.md`): then the sheet is as described there, and **Tap along myself** starts what follows here.

**Job:** "subtitles that jump word by word with the voice", without making and timing a caption for each word.

**Done when:** a sentence shows word by word in time with the voice, in every language, without internet.

## The tool
**Words** on the main bar, right after Text.

**The sheet:** one field. Paste or type what is said. Under it, how many words that is (200 at most; of a longer text the first 200 are used; it was 100 until L-67). A sign or emoji that stands alone belongs to the word before it. **Start tapping** closes the sheet. With nothing typed it puts you in the field.

**The bar** takes the place of the tools, so the video, the play button and the timeline stay in reach:
- The wide pad shows the word to tap now, and in small the ones after it. While the video is paused, a tap on it plays.
- It acts when the finger lands, with a tick.
- **Back a little:** the video goes on from 1.5 s before the last tap, and the words from there are tapped again. Dragging the timeline back and playing does the same.
- **Done** adds the words tapped so far. After the last word this happens by itself.
- **Close** or system back: nothing is added. The text stays in the sheet until you leave the editor.

## What lands
1. One caption per word, in the classic look, at the lower third. Each shows from its tap until the next word.
2. A word shows 0.08 s before its tap, because a finger comes a little after the ear. Before a pause it goes after 2.5 s; the last one after 1 s.
3. One step: **Undo: Words**. The sentence plays once.

- **One word speaks for all:** a new font, color, look, place, size or turn on one word goes to its whole sentence. Words and times are changed one by one, as on any caption.
- **Tapping the same moments again** replaces the words there. Another sentence later in the video is added on the same lane.
- **Remove these words from the video** in the sheet takes them all out, also in an old draft.
- A word too long for the picture is made smaller.

## Not in it
- Finding the words by listening (Auto captions, `L-56-auto-captions.md`, does that since 29 Dec 2026).
- Slower playback while tapping. For very fast talk, tap a part, then Back a little.
- An animation chosen for one word stays on that word.

## Accessibility
The pad says "Word 3 of 12, are", or "Tap to play, are". A double-tap with a screen reader works, but not in the rhythm of speech; a caption for each part from the Text tool is the way without rhythm. The landing is spoken.

## Analytics
`tool_use` with tool `tap_words`, value = how many words, 0 when they are all removed. Never the words.

## Phone checks (nobody ran it on a phone)
1. A real sentence at talking speed: do the words come with the voice? If they are late or early, change `EARLY_US` in `WordTapCatalog.kt`.
2. Bluetooth headphones delay the sound: how late are the words then?
3. Fifty words: no stutter in the preview, and the same times in the exported file.
