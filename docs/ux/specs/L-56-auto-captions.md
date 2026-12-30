# L-56 · Auto captions

Owner, 29 Dec 2026: step 2 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-56/`.

**Job:** most people watch without sound. I said something funny; I want the words on the video without typing them.

**Done when:** a spoken sentence becomes captions, word by word or a few words at a time, offline.

## The tool
**Auto captions** on the main bar, right before Words. With only photos and silent clips: "There is no sound to listen to in this video."

## The sheet
| Part | What it does |
| --- | --- |
| Hint | "Memix listens to your video and writes the words on it. It all happens on your phone, the sound is never sent anywhere." |
| Spoken language | Only the languages this phone can write down, the user's own first. One that isn't on the phone yet makes the button **Download and write**; it is downloaded once. |
| Listen to | Video, Overlay, Audio; only shown when there is more than one. A recorded voiceover is picked first. |
| Show | **Short lines** (a few words, up to 18 characters, never over a breath or the end of a sentence) or **One word**. |
| Use my own words | Opens Words (L-41, L-67): for a language the phone doesn't know, and for a song. |
| Remove auto captions | When there are some. Tapped words stay. |

**Write captions** listens, with a bar and **Stop**. A tap beside the sheet doesn't stop it; Stop and back do, and lead back to the choices. What is chosen stays for this visit.

Android asks for the microphone, though only the file is read. The sheet says so before it asks. iPhone asks once whether the app may recognize speech.

## What lands
- Ordinary captions on one text lane, in the look of Tap the words, one undo step: **Undo: Auto captions**. Style, place and animation of one are those of all; the words of each can be changed on its own.
- A caption goes away when the pause after it begins.
- "12 captions added. Tap one to change its words." The playhead moves to the first.
- Writing again for the same place replaces its captions. Those of another place stay, unless they are in the way.
- At most 200 captions: "The first 200 captions are on the video. One video can't hold more."
- Full stops and commas at the end of a caption are left out; ? and ! stay.

## When it doesn't work
| Case | What the sheet says |
| --- | --- |
| The phone can't write down speech at all (also every phone with Android 12 or older) | "This phone can't write down speech by itself. You can tap the words along with the voice.", with a button there |
| Permission refused | "Memix needs this permission to write captions. Turn it on in Settings, then come back.", with Open settings |
| The language didn't arrive | "The language isn't on your phone yet. Check your connection and try again in a minute." (On Android 13 the phone downloads it when it likes.) |
| The phone's recognizer failed | "Your phone couldn't write this down. Try again, or tap the words." One bad piece in the middle is left out, not the whole video. |
| No words | "No words heard. Is this the right language?" |

## How it listens
The sound is cut into pieces at its pauses (at most 15 seconds each), so silence is skipped and the bar is honest. Sped-up, slowed and trimmed clips keep their timing. A clip that plays backwards, is muted, or whose sound is on its own track is not listened to.

- **Android:** the phone's own on-device recognizer, Android 13 and newer. Never the recognizer that sends sound to a server. Google's ML Kit speech recognition isn't used (it was, until 30 Dec 2026): its terms don't allow it in an app that people under 18 are likely to use, and Memix is for 13 and older (`docs/ux/research/2026-12-30-voice-terms.md`).
- **iPhone:** Apple's recognizer, only with "on this device" required.
- Some recognizers don't say when each word was said; then the words are spread over the piece by their length.
- Some Android recognizers may open the microphone instead of reading the file. Memix stops such a one after about 6 seconds, throws away what it heard and doesn't ask it again.

## Not in it
- A second language under the first (L-63), and the words of a song (L-67, from pasted words): a recognizer hears singing badly.
- Two languages in one sentence, and who is talking.
- Blanking out swear words.

## Accessibility
The tool says "write down what is said". The bar is spoken with its percent, a problem is read out by itself, and the result is announced.

## Analytics
`tool_use` with tool `auto_captions`, value the language's tag and `lines` or `words` (`id-ID_lines`), or `remove`. Never what was said.

## Phone checks (nobody ran it on a phone)
1. Which languages the sheet lists on your phone. **Indonesian above all**. They come from the phone's own recognizer, and whether that one reads a file differs by phone. If the sheet says that the phone can't, record a voiceover once (so Memix may use the microphone) and look again.
2. Talk for 10 seconds, Write captions, Short lines and One word: are the words right, and does each show when it is said?
3. In airplane mode, with a language that is already downloaded: it must work the same.
4. A 5 minute video: how long it listens, and whether Stop answers at once.
5. Indonesian: does the phone show its microphone dot, and does it write down the video and not the room? Talk about something else while it listens. If it says that the phone couldn't write this down, although the language is on the phone, note which phone it is.
