# L-48 · More voices

Owner, 29 Dec 2026: step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Twelve more voices in the Voice tab of Audio effects (`P3-09-audio-effects.md`), 17 in all. Nothing else in the panel changes: one tap, one undo step, and a voice still adds to pitch, bass and echo.

**Job:** "make my voice sound like a ghost / a phone call / a monster."

**Done when:** a recorded sentence is changed by each new voice, the same in the exported file.

## The row, in order
None · Chipmunk · **Helium** · Giant · **Monster** · **Trailer** · Robot · **Alien** · **Ghost** · **Scared** · Megaphone · **Phone** · **Walkie-talkie** · **Old radio** · **Underwater** · Cave · **Stadium** · **Choir**

Alike ones sit next to each other: high, low, strange, through a machine, places.

| Voice (id) | What you hear | Made of |
| --- | --- | --- |
| Helium (`helium`) | higher than Chipmunk, thin | +11 semitones, no lows |
| Monster (`monster`) | very low and rough, as if two speak | -9 semitones, more lows, a little grit, a second voice |
| Trailer (`trailer`) | the deep voice of a film trailer | -4 semitones, more lows and highs, a small hall |
| Alien (`alien`) | high, metallic, quivering | +4 semitones, a 140 Hz buzz, a fast wobble |
| Ghost (`ghost`) | wavering, with a long echo | no lows, a slow wobble, a long echo |
| Scared (`scared`) | trembling | a fast wobble in pitch and loudness |
| Phone (`phone`) | someone on the line | only the middle, 450 Hz to 3 kHz |
| Walkie-talkie (`walkie_talkie`) | narrow and crackling | 800 Hz to 2.3 kHz, a lot of grit |
| Old radio (`old_radio`) | an old recording that isn't steady | 300 Hz to 2.6 kHz, a very slow wobble |
| Underwater (`underwater`) | dull, swaying | no highs, a slow wobble |
| Stadium (`stadium`) | a speaker over a field | long repeats, 0.34 s apart |
| Choir (`choir`) | four of you | two copies of the voice, late and slightly out of tune |

The numbers are in `VoiceRecipes.kt`. **Nobody has listened to them yet**: they were tuned by measuring, so the owner's ear decides. Changing a number changes how drafts with that voice sound, not their shape.

## Not in it
- "Low battery" (a voice that slowly sinks) and voices that follow a tune: they need to know where in the sentence they are.
- A copy of a famous person's voice. That is a real person, and it needs a server.

## Analytics
`audio_voice` as before, with the new ids as `value`.

## Phone checks (nobody heard it on a phone)
1. Record one sentence and tap through all 17: does each sound like its name, and can you still understand the words?
2. Is any of them much louder or quieter than the others? (Megaphone and Walkie-talkie are meant to be loud.)
3. Export Ghost, Monster and Choir: the same as in the editor?
4. Play from the middle of the sentence: the same sound as from the start?
5. On an iPhone: Helium, Monster, Trailer and Alien. Their pitch is made in another way there.
