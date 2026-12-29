# L-61 · Only the voice, or only the music

Owner, 29 Dec 2026: step 3 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: Isolate voice). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-61/`. Sounds: `docs/qa/references/L-61-voice-or-music/`.

**Jobs:** "I talked while a song played in the shop. Take the song away." "I want this song without the singer, so I can sing my own joke over it."

**Done when:** the song is gone and the words are still clear.

## Where
In **Clean up** (L-53), above its two sliders: **Everything · Only voice · Only music**. It works on a video's own sound, on an overlay's, and on any added sound: a meme sound, music, a voiceover, detached audio. One line under it says what the choice does:

| Choice | Line |
| --- | --- |
| Everything | The whole sound plays. |
| Only voice | The music behind the voice goes. Works best when one person speaks or sings. |
| Only music | Speaking and singing go. A trace of a loud voice can stay. |

The choice is there at once, also while the panel says "Listening…" for the sliders.

## After a tap
- One step: **Undo: Clean up sound**. The video keeps playing.
- The phone finds the voice in this clip's part of the file. After a second a line over the video says "Finding the voice 40%", like "Reversing 40%". Until it is done all of the sound plays. The user can go on editing.
- Going from Only voice to Only music, trimming shorter, splitting and undoing don't look again. Trimming longer does.
- Exporting before it is done waits for it; the progress bar covers that time.
- **It can't be read, or no space:** the choice goes back to Everything, with one message.

## How it goes with the rest
- It comes first: Less noise, Even loudness, voices, echo, fades and volume work on what is left.
- It works at every speed and backward.
- **Use on every part of this recording** gives the choice to every part too.
- Split and Duplicate keep it. Detach audio takes it along. Replace drops it.
- The timeline's waveform shows the file as recorded.
- Drafts: schema 41, `keptSound` on a clip and on a sound.

## What to expect
- A voice over music comes out 8 to 19 dB cleaner than it was (7 mixes on a desktop, voice and music equally loud).
- **Only music** leaves a trace of someone speaking, about 13 to 19 dB softer than the voice was; of singing 23 to 40 dB softer. Under music it is hard to hear; in a pause of the music it isn't.
- Two people who talk at once are one voice. So is a choir. Laughing and shouting are mostly heard as a voice; clapping, barking and a door as music.
- A robot or chipmunk voice in a meme sound may be taken for music.

## Privacy
All on the phone. No sound leaves it, and Memix doesn't know whose voice it is. No new permission.

## Not in it
- Drums, bass and other instruments apart.
- Picking one of two people.
- "Only voice" for the whole video in one tap: it is a choice for each recording.

## Accessibility
The three choices are one group, "What plays"; the selected one is said. "Finding the voice" is spoken every 25%, then "Voice found".

## Analytics
`tool_use` with tool `clean_up_sound`, value `voice`, `music` or `everything`. Never what was heard.

## Phone checks (nobody ran it on a phone)
1. Talk while a song plays, 20 seconds. Only voice: is the song gone, are the words clear, and **is the first word whole**? (Some phones count the start of a sound a little differently; up to 0.05 s off would clip it.)
2. How long "Finding the voice" takes for one minute of sound, and whether the preview stays smooth meanwhile.
3. A song with a singer, Only music; then the same clip at 2x and backward.
4. Export at once after the tap: the saved video has only the voice, from start to end.
5. On iPhone: the same as 1 and 4. There the sound comes from a prepared file, so listen at a cut between two parts of one recording.
