# L-68 · Eye contact

Owner, 29 Dec 2026: step 4 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: Eye contact). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-68/`. How the eyes look: `docs/qa/references/L-68-eye-contact/` (the face is drawn, not a real person).

**Jobs:** "I read my text beside the camera and everybody can see it", "make them stare at the viewer."

**Done when:** a person who reads beside the camera looks into it, blinks stay blinks, and nothing trembles, in the preview and in the saved video.

## Where
**Eye contact**, right after Censor, for a video clip on the main track and on top. Photos, frozen frames and missing files don't have it.

## The panel
- **Off · On**, one row. With Off, one line says what it is for.
- With On, two sliders, **Sideways** and **Up and down**, from -10 to +10. One step is about half a degree. They are for a look that lands a little beside the camera; the picture follows when a slider is let go.

## What happens on a tap
1. The first On goes through the clip once. The panel says "Looking for the eyes", with a progress bar. The button is **Cancel**; back does the same and leaves the clip as it was. The preview is paused.
2. Then the eyes look into the camera: one undo step.
3. Off and On again is at once. So is On for another clip cut from the same recording, when what was gone through covers it.

## Rules
- **One person.** The one with the largest face; the same person is followed as long as they are there.
- **Blinks** are left as they are. A **far look** (over about 15 degrees off) is turned less and less, and from 25 degrees not at all: somebody who looks away means it, and the picture would break. The same for a **turned head**.
- It goes by the file's own pictures, so it holds at any speed, backward and after a cut.
- It is done before everything else: a censor over the eyes, Steady, filters and a removed background all see the turned eyes.
- Trimmed up to 2 seconds longer: still on. Longer than that: a message says only a part has it, and opening Eye contact does the rest.
- Replace takes it off. A template made from the video doesn't carry it, and Copy look doesn't copy it.
- Longest clip: 3 minutes of the recording. A longer one gets "Split this one first".
- The places of the eyes are saved in the draft, 1.7 KB for each second. Nothing leaves the phone.

## How it works, and why this way
- **No ready-made model.** The good ones are free only for desktop graphics cards or have licenses that don't fit an app. Published research shows that moving the iris inside the eye is enough for small angles, so that is what Memix does: it moves what is between the lids, takes the upper lid along, and fills what the lids hid from the same distance around the iris.
- **Where the camera is.** Nobody tells the app where the lens was. On 751 openly licensed photos of people who look into the camera we measured where the iris sits in the eye. Sideways it depends on how far the head is turned; up and down it hardly does. That place is what the eyes are turned to. The photos were only measured; none is in the app or in this repo.

## How well (measured on a desktop)
| What | Result |
| --- | --- |
| People in the photos: how far their real look is from the place we take for the camera | typically 3 degrees, 80% within about 4.5. People start to notice at 4 to 5; the sliders are for the rest |
| A drawn person who reads beside the camera for ten seconds, with blinks and a swaying head | sideways from 4.8 degrees off to 0.1, up and down from 5.5 to 1.2; what still sways: 1.6 and 1.3 |
| The same person, looking straight into the camera already | moved 1.9 degrees sideways and 2.8 up: small, but not nothing |
| Trembling from picture to picture | 0.75 degrees sideways, 0.3 up and down |

## Known limits
- **Up and down is weaker.** The face model sees up and down moves smaller than they are: about four fifths on the photos, only a third on the drawn face. The slider makes up for it.
- **Glasses** with reflections, and hair over an eye, can bend while the eye moves.
- **A small face** (under about 60 pixels wide in a picture 960 pixels high) is not touched.
- **iPhone** finds the eyes with Apple's own finder, not with the model the numbers were measured with. If its look lands somewhere else, the constants need their own iPhone values: phone check 1.
- At the outer corner a little skin can show where white was, when the finder puts the lower lid too low (seen on the drawn face at five times the size).

## Copy
| Key | English |
| --- | --- |
| `tool_eye_contact` | Eye contact |
| `eyes_off`, `eyes_on` | Off, On |
| `eyes_hint` | For videos where you read next to the camera. One person's eyes are turned to it. |
| `eyes_sideways`, `eyes_up` | Sideways, Up and down |
| `eyes_finding` | Looking for the eyes |
| `explain_eyes_long` | Eye contact works on clips up to 3 minutes. Split this one first. |
| `explain_eyes_none` | No eyes found. The face must be near enough and turned to the camera. |
| `explain_eyes_failed` | The eyes in this video can't be turned. Nothing changed. |
| `explain_eyes_part` | Only part of this clip has eye contact now. Open Eye contact to do the rest. |
| `a11y_state_eye_contact` | Eyes on the camera |

## Accessibility
Off and On are one single-choice group named Eye contact. A clip says "Eyes on the camera" in its description. After a change the screen reader hears "Eye contact: clip 2". Closing gives focus back to the tool.

## Analytics
`tool_use` with tool `eye_contact` and value `on`, `off`, `sideways` or `up`. Never where somebody looked.

## Phone checks (nobody ran it on a phone)
1. A selfie video, reading a text beside the camera, on both phones: do the eyes look into the camera, without trembling? **On the iPhone first: Apple's finder was not measured.**
2. The same with glasses, in dim light, and with dark eyes on dark skin.
3. Blink, look away and turn the head: nothing jumps.
4. The clip at 2x, at 0.5x and backward, and the saved video next to the preview: the eyes stay in their place.
5. How long the first tap takes for a clip of a minute, and that the phone doesn't get hot. Cancel halfway works.
6. A censor over the eyes, and Steady, together with Eye contact.
