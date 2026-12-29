# L-58 · Steady video

Owner, 29 Dec 2026: step 3 of `docs/ux/research/2026-12-29-capcut-all-features.md`.

**Jobs:** "I filmed this while running and it hurts to watch", "my hand shakes when I zoom in."

**Done when:** a video filmed while walking shakes visibly less, in the preview and in the saved video, and no black edge shows.

## Where
**Steady**, in the **Frame** tools of a video clip, after Auto reframe, and in the Frame tools of a video on top, after Crop. Photos, frozen frames and missing files don't have it.

## The panel
- **Off · Light · Medium · Strong**, one row.
- One line: the picture is enlarged a little to hide its moving edges; the steadier, the more is cut off.

| Level | Evens out | Enlarges at most |
| --- | --- | --- |
| Light | quick trembling | 8% |
| Medium | walking | 20% |
| Strong | running; the camera floats | 40% |

The picture is only enlarged as much as the clip needs, by one amount for the whole clip, so it never pumps in and out. Where the shake is larger than the level can hide, less of it is taken out, the quick part first. A black edge never shows.

## What happens on a tap
1. The first level picked on a clip goes through the clip once. The panel says "Finding out how the camera moved", with a progress bar. The button is **Cancel**; back does the same and leaves the clip as it was.
2. Then the clip is steady: one undo step.
3. Another level after that is at once. So is any level for another clip cut from the same recording, when what was measured covers it.

The preview is paused while the clip is measured.

## Rules
- Only the sideways, up and down, turning and in and out shake of the whole picture is taken out. A pan stays a pan.
- It goes by the file's own pictures, so it holds at any speed, backward, in a frozen frame of a transition and after a cut.
- Crop, turn, mirror, position, filters, masks and a removed background work on the steady picture. A censor and a square that follows something stay on what they hide or follow.
- Trimmed up to 2 seconds longer: still steady. Longer than that: a message says only a part is steady, and opening Steady does the rest.
- Replace takes it off: the new video has another shake.
- Longest clip: 3 minutes of the recording. A longer one gets "Split this one first".
- A template made from the video doesn't carry it, and Copy look doesn't copy it.
- Nothing leaves the phone.

## Known limits
- **Something large that moves** and fills more than about half the picture (a person right in front of the camera) can be taken for the background. Then the shake stays, or the picture drifts a little.
- **Rolling shutter** (the jelly look of a phone filming out of a car) is not removed.
- **Very dark or plain pictures** (a white wall) have nothing to hold on to. They play as filmed.
- An Auto reframe made before Steady was switched on keeps its places; after a Strong Steady the person can sit a little further from the middle. Run Auto reframe again.
- iPhone: in a file with uneven time between its pictures, a few in a hundred can get their neighbor's numbers, which is a tiny jump.

## Speed
About 5 ms a picture on a desktop core, plus the phone's decoder. Aim: at least as fast as the clip plays. A draft grows by 400 bytes for each second measured.

## Copy
| Key | English |
| --- | --- |
| `tool_steady` | Steady |
| `steady_off`, `steady_light`, `steady_medium`, `steady_strong` | Off, Light, Medium, Strong |
| `steady_hint` | The picture is enlarged a little to hide its moving edges. The steadier, the more is cut off. |
| `steady_measuring` | Finding out how the camera moved |
| `explain_steady_long` | Steady works on clips up to 3 minutes. Split this one first. |
| `explain_steady_failed` | This video can't be steadied. Nothing changed. |
| `explain_steady_part` | Only part of this clip is steady now. Open Steady to do the rest. |
| `a11y_state_steady` | Steadied |

Indonesian, Spanish, Portuguese and Hindi in the string files. Pictures: `docs/ux/reviews/L-58/`.

## Accessibility
The levels are one single-choice group named Steady. A clip says "Steadied" in its description. After a change the screen reader hears "Steady: clip 2". Closing gives focus back to the tool, or to Frame when the tool is behind it.

## Analytics
`tool_use` with tool `steady` and value `light`, `medium`, `strong` or `off`. Never how much the camera shook.

## Phone checks (nobody ran it on a phone)
1. Film 10 seconds while walking. Medium: the shake is clearly smaller in the preview, and the saved video looks the same as the preview. **This one first: one picture off and the whole shake comes back.**
2. The same clip at 2x, at 0.5x, and backward: still steady, no trembling.
3. How long the first tap takes for a 30-second 4K clip, and that the phone doesn't get hot. Cancel halfway works.
4. An HDR or 60 fps clip from an iPhone, and a clip a chat app made (uneven pictures).
5. A censor on a face plus Steady: the square stays on the face.
