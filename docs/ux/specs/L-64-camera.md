# L-64 · Camera and teleprompter

Owner, 29 Dec 2026: step 4 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: camera with a teleprompter). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-64/` (the person in them is drawn, not real).

**Jobs:** "I want to say my joke to the camera without learning it by heart." "I need one reaction shot in the middle of this edit, now."

**Done when:** a clip recorded while reading lands on the timeline.

## Ways in
| From | Where the clip goes |
| --- | --- |
| Video editor, main bar, **Camera** (right after Add media; also on an empty timeline) | After the clip the playhead was on, through the same import as Add media, with its Undo |
| Create sheet, **Record with the camera** | A new video meme with this clip |

## The screen
| Part | What it does |
| --- | --- |
| Picture | The front camera first: most clips are of the person who holds the phone. Upright on phones. |
| Close | Leaves. With a clip nobody used yet it asks first: "Throw this clip away?" |
| Light | Only on a camera that has one. |
| Timer | Off, 3 s, 10 s. The number counts down in the middle; the stop button ends it. |
| **Words to read** | Opens the sheet below. |
| Record | A white ring with a red disc; a white disc with a red square while it records. The clock stands above it. |
| Switch camera | Only with two cameras. |

While it records there is only the stop button, the clock and the words. The screen stays on.

## The words
- They sit at the top, next to the front camera, so the eyes stay near the lens. They wait there and roll once the recording runs.
- A tap on them pauses, another lets them go on. A drag moves them back or ahead.
- The sheet: a field for up to 10,000 characters, "Takes about 0:17 to read", **Speed** from 80 to 220 words a minute (130 to start with), **Text size** Small, Medium, Large. The words, speed and size are kept for the next time, on the phone.
- The words are never in the video.

## After the recording
The clip plays on the same screen: **Use this clip** or **Record again**, which throws the first one away. When the phone ran out of space, the clip up to there is kept and a line says so. A call or leaving the app ends the recording the same way: the clip up to there is offered.

## Permissions
| Case | What happens |
| --- | --- |
| First time | The system asks for the camera, then for the microphone |
| No camera | "Memix can't use your camera", with **Open settings** |
| No microphone | It records without sound and says so, with **Open settings** |
| Another app has the camera | "Another app is using the camera. Close it, then come back." |

## Where the clip is
In the app's own cache until it is used, then in the draft. It isn't put in the gallery. Clips nobody used are deleted: right away when they are thrown away, otherwise after a day.

## Not in it
- Photos: the phone's camera app takes them, Add media brings them in.
- Filters and effects while recording: the editor has them, and there they can still be changed.
- Pinch to zoom on iPhone (Android has it), a grid, slow motion.
- Turning the screen: the words are for a phone held upright. A clip filmed with the phone on its side is saved the right way up.
- Saving the clip to the gallery.

## Accessibility
Every button has a name; the record button says what it does next (start, stop). The countdown is read out. The words on the screen are a button that says "Pause the words" or "Let the words go on". With large text there are fewer lines, so the record button stays on the screen.

## Analytics
`tool_use` with tool `camera`, value `clip`, when a clip goes into an open project; `add_media` follows as for every added clip. Never the words, never anything about the clip.

## Phone checks (nobody ran it on a phone)
1. Front and back camera: is the clip the right way up, sharp, and does the sound match the lips? Is a mirrored preview saved unmirrored?
2. Read a long text: do the words roll evenly, and does a tap pause them?
3. A phone call, the home button and the lock button during a recording: is the clip up to there offered?
4. Say no to the camera, and once only to the microphone; then allow both in the settings and come back.
5. Record three clips in a row from the editor and look at the order on the timeline.
6. iPhone: all of the above; the recorder of the iPhone has never run.
