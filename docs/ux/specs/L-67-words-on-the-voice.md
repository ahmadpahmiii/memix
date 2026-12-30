# L-67 · Words on the voice

Owner, 29 Dec 2026: step 4 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: Auto lyrics). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-67/`.

**Jobs:** "the words of this song on my video, in time with the singer", "I have the text of what I say, put it on."

**Done when:** pasted words land on the voice.

## Why the user brings the words
- Lyrics have owners. Memix has none, looks none up and sends nothing. What somebody puts on their own video is their choice, as with any caption.
- A phone's speech recognizer hears singing badly (L-56). When the words are known, nothing has to be understood, only when each is sung. That works over music, in any language, without a download or a microphone question.

## Where
**Words** on the main bar (L-41's tool). The Auto captions sheet leads here too ("Use my own words"), above all on a phone that can't write down speech.

## The sheet
1. The field: "Paste every word that's said or sung in your video, repeats too." A line break is a new line of captions. A line like "[Chorus]" is left out. 200 words at most.
2. **Listen to** (Audio, Video, Overlay), only when there is sound in more than one. Audio comes first when a sound there plays through at least half the video: that is the song. On the audio lanes only the longest sound counts, with all its pieces (a recorded voice: all takes), so a meme sound over the song isn't mistaken for the singer.
3. **Show**: Short lines or One word, as in Auto captions.
4. **Put them on the voice.** Then the wait, with Stop. The same sound with other words takes a moment the second time, until you leave the editor.
5. **Tap along myself**: L-41's way, for when the words don't land well.
6. **Remove these words from the video**: everything this sheet put there, tapped or placed.

A video without sound shows only the tapping, as before.

## What lands
Ordinary captions on one lane, in L-41's look: one look, place and size for all, words and times one by one. A line goes away 0.2 s after its last note. They bounce and play once, so it shows at once whether they fit. One step: **Undo: Words**. Placing again replaces what was placed before and what was tapped at the same moments; other captions stay.

## When it can't
- **No voice:** "No voice heard there, only other sounds. You can still tap along yourself."
- **Too many words:** more than about 14 beats for each second of voice. "That's more than anyone can say in this time. Paste only the words in your video."
- **The sound can't be read:** try again, or tap along.

## How well (measured on a desktop)
| Sound | Words | Lines |
| --- | --- | --- |
| Ten made-up songs in the five languages, sung by a computer voice with an echo, plain and over music (616 words); the method had not seen them | typically 0.07 s off; 85% within 0.2 s, 96% within 0.4 s | 98% start within 0.3 s |
| The 25 other made-up songs the numbers were chosen on (1,575 words) | typically 0.06 s off; 91% within 0.2 s, 98% within 0.4 s | 99% start within 0.3 s |
| Three real recordings of people talking, plain and over music | typically 0.07 to 0.15 s off; 76 to 100% within 0.4 s. What was said, and when, came from a desktop speech recognizer that makes mistakes itself | not measured |
| A line left out of the pasted words | the words around the gap are wrong: 31 of 38 within 0.4 s | |
| Two lines pasted that aren't in the video | 35 of 45 within 0.4 s | |

- No real song was measured: a computer voice sings more evenly than a person. Choirs, whispering, screaming and very fast rap are not known.
- Time on the desktop: 5 s for each minute of sound, then half a second for a song of three minutes.

## Accessibility
The wait and every problem are spoken. This is the way to word-by-word captions without tapping in rhythm.

## Analytics
`tool_use` with tool `tap_words` and value `voice_lines` or `voice_words`. Never the words.

## Phone checks (nobody ran it on a phone)
1. A real song of a minute with its words pasted: do they come with the singer? How long is the wait? **This one first, on both phones.**
2. The same in Hindi and in Indonesian.
3. A song under a video that has its own sound, with a meme sound on top.
4. Leave the app during the wait and come back; Stop in the middle.
5. 200 words, one at a time: no stutter in the preview, and the same times in the exported file.
