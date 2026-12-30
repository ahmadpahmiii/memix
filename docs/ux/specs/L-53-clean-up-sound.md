# L-53 · Clean up sound

Owner, 29 Dec 2026: step 2 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: Reduce noise and Normalize loudness). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-53/`. Sounds: `docs/qa/references/L-53-clean-up-sound/`.

**Job:** I talked next to a fan, and one friend stood far away. I want people to hear us both.

**Done when:** a voice recorded next to a fan is clear.

## The tool
**Clean up**: beside Detach audio on a video clip or a video overlay, beside Audio effects on a sound (a meme sound, music, a voiceover, detached audio). It works on the clip's own sound, so nothing has to be detached first.

A clip with no sound, or whose sound is on its own track, says so, as Volume does. A clip whose file is missing doesn't have the tool; a sound whose file is missing says so.

## The panel
Since L-61 the panel starts with Everything, Only voice or Only music (`L-61-only-the-voice.md`). Below it: "Listening…" while Memix hears the file once (a sound on the timeline was heard already, so there it is instant). Then two sliders, both at 0% until something is saved:

| Slider | What it does |
| --- | --- |
| Less noise, 0 to 100% | Takes away what is there all the time: a fan, an air conditioner, hiss, a hum, far traffic. At 100% it is 24 dB quieter. "For a steady sound behind a voice, like a fan. Music and sudden noises stay." |
| Even loudness, 0 to 100% | Brings quiet and loud words toward one loudness, that of Memix's own meme sounds. It waits in the pauses, so the room doesn't swell between two words, and nothing gets louder than -1 dB. "Quiet words get louder, loud ones softer." |

The video keeps playing. A change is heard when the slider is let go, and is one step: **Undo: Clean up sound**.

**Use on every part of this recording** shows when the same recording is on the timeline in several parts (a clip that was cut) and they are not all cleaned up alike. One tap, one step; then: "Every part of this recording is cleaned up the same way now."

A file shorter than about half a second, or silent: "This sound is too short or too quiet to clean up."

## How it goes with the rest
- It comes first; voice, echo, fades and volume work on the cleaned sound.
- Split and Duplicate keep it. Detach audio takes it along. Replace drops it: the noise was in the old file.
- The timeline's waveform shows the file as recorded.

## Not in it
- Barking, a passing motorbike, music behind a voice: those are not there all the time. For music, use Only voice above the sliders (L-61).
- Echo of a room and wind on the microphone.
- A button that sets both sliders at once.

## Accessibility
The tool says "take away noise and even out the loudness". The sliders step by 5% and are spoken with their name and percent. A saved change is announced with the clip's name.

## Analytics
`tool_use` with tool `clean_up_sound`, value `noise`, `loudness` or `every`. Never what was heard.

## Phone checks (nobody ran it on a phone)
1. Talk next to a fan for 10 seconds, open Clean up, set Less noise to about 60%: is the voice clear, and does it still sound like you?
2. The same video with one person close and one far away, Even loudness at 60%: are both easy to hear, and is the pause between them calm?
3. A 5 minute video: how long "Listening…" takes, and whether the preview plays smoothly with both sliders up.
4. On iPhone: lips and voice together (cleaning makes the sound about 20 ms later there).
