# L-57 · Read aloud

Owner, 29 Dec 2026: every CapCut tool. A caption becomes a voice that says it (CapCut: Text to speech). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-57/`.

**It is built and switched off.** See "The switch".

**Jobs:** "I don't want to use my own voice." "The robot voice is half the joke." "People scroll with the sound on, so let the text speak."

**Done when:** a caption is spoken and lands as a sound at the moment it shows.

## Where
Select a caption: **Read aloud**, in its tools right after Delete, so the first four tools stay where they were (`P1-10`). Icon `read_aloud`. The tool isn't there while the switch is off.

## The sheet
From top to bottom:

1. "A voice on your phone says your text. Your words are never sent anywhere."
2. **Language.** Memix looks at the text and picks its language; when it can't tell, the phone's own language. Only languages the phone has an offline voice for are in the list.
3. **Voice.** Tap a voice and it says the start of the text. iPhone voices have names; Android gives its voices none, so they are "Voice 1", "Voice 2".
4. **Read:** This text, or All texts. Only shown when there are other texts to read.
5. **Read aloud**, then "Reading your text" with a bar and Stop. Stop leaves nothing behind.

| State | What is said |
| --- | --- |
| The phone has no voice for the text's language | "Your phone has no voice for the language of this text. You can add one in its settings." The other languages can still be picked. |
| The phone has no offline voice at all | "Your phone has no voice that works offline. Add one in its settings, then come back." |
| The voice failed | "This voice couldn't read it. Try another one." |
| The caption has no letters or digits | A message; the sheet doesn't open |
| The video ends before the voice does | "The video ends before the voice does.", with Undo |

## Where the voice lands
- **At the moment its text appears**, as a sound on one lane of its own. It is labeled Voiceover on the timeline, and every tool for sounds works on it: volume, fade, voices, move, delete.
- **Never two at once.** Texts that appear together (top and bottom) are read from top to bottom, one after the other. A text that has too little time before the next one is read faster, up to 1.5 times; what still doesn't fit pushes the next one back a little.
- **The text waits for its voice:** a caption that stands alone stays until it is read. Words that were tapped or written down keep their times.
- **A meme picture gets longer** when the voice needs more time than the picture has. A video never does: the voice is cut there, and Memix says so.
- **Reading again replaces** the old voice of that text. One Undo takes everything back. Changing the text later doesn't change the voice: read it again.
- A sentence shown in several captions (Auto captions, Tap the words) is read as one sentence. With a translation (L-63) the originals and the translations are read apart: select the one you want to hear.
- Emoji aren't read. CAPITALS are read as words, not letter by letter.

## The switch
Remote Config `read_aloud_enabled`, off by default. The terms were read on 30 Dec 2026 (`docs/ux/research/2026-12-30-voice-terms.md`):

- **Android: may go on.** Nothing of Google's forbids it for its own voices. Only Google's voices are offered; those of phone makers have terms nobody read.
- **iPhone: stays off** until Apple answers in writing. The iPhone license says nothing about its normal voices, but the Mac license keeps them for personal, non-commercial use.

To switch it on for Android only: Firebase console, Remote Config, add `read_aloud_enabled` (Boolean), default value `false`; Add new, Conditional value, a new condition "App" is the Android app, value `true`; publish. The tool is there at the next start.

Never offered, whatever the switch says: voices that need the internet (the words would leave the phone), voices of other makers than Google on Android, and Apple's Personal Voice (Apple allows it for personal use only).

## Known limits
- Which voices there are depends on the phone. An Android phone without Google's voices (some Huawei phones) has none here. Voices are added in the phone's settings, not in Memix.
- On Android two voices in the list can sound almost the same.

## Accessibility
Language and voice are single choices with their state said. Text at 200%: the list scrolls, the button stays in view.

## Analytics
`tool_use` with tool `read_aloud`, value the language and `one` or `all` (`id-ID_one`). Never the words, never the voice.

## Phone checks (nobody ran it on a phone; first set `read_aloud_enabled` to `true`)
1. Which languages and voices does the phone show? Is Indonesian there? Are any two voices the same?
2. Read a caption in airplane mode. Does it say every word, and is the last one whole?
3. A meme picture with a top and a bottom text, All texts: read one after the other, and the picture lasts long enough?
4. Emoji, CAPITALS, "3x" and a line break: does it sound natural?
5. Export it: is the voice in the video, at the right moment?
6. The same on iPhone.
