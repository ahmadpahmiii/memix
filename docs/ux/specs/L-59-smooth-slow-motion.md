# L-59 · Smooth slow motion

Owner, 29 Dec 2026: step 3 of `docs/ux/research/2026-12-29-capcut-all-features.md`.

**Jobs:** "my slow motion stutters", "I want that one moment to float like in a film."

**Done when:** a clip at half speed has no visible stutter, in the preview and in the saved video.

## Where
In the **Speed** panel, under the speed (or the curve) and above Sound. It shows only while some of the clip plays slower than filmed. Videos only, on the main track and on top.

## The choice
**Slow motion: Normal · Smooth**
- **Normal** (at first): each picture is shown longer, as before.
- **Smooth**: Memix draws the pictures in between. One line says so, and that it takes a moment.

## What happens on Smooth
1. One undo step. The panel stays open and the clip plays as filmed meanwhile.
2. After one second the preview says "Smoothing 40%". The user can go on editing.
3. When it is ready the preview plays the smooth version by itself.

Another speed, another curve or a longer trim makes a new one. A shorter trim, a split and the saved video use what is there, except with a speed curve.

## Rules
- Works with a speed curve and with Reverse. A clip that is both waits like a reversed one.
- Between two scenes nothing is drawn: the last picture before the cut stays.
- Slow motion filmed by the phone (120 or 240 pictures a second) has the pictures already. It plays as it is, with no wait.
- Longest clip: 60 seconds of film and 2 minutes as it plays. A longer one gets "Split this one first".
- Faster than 1x it does nothing and the choice is not shown; it comes back with a slow speed.
- Reset, Replace and a frozen frame take it off.
- If it can't be made, the clip goes back to Normal with one message.
- Nothing leaves the phone. The copies are in the app's cache, at most 1 GB, and go after a week without use.

## Known limits
- **Movement over a fine pattern** (a ball in front of a brick wall, a hand on a striped shirt) can leave specks around its edge; the faster it is, the more.
- **Something that appears or is uncovered** between two pictures is taken from one of them only.
- **A video saved at 60 pictures a second** still gets 30 new ones a second from a smooth clip.
- A removed background keeps its own 30 pictures a second, so its edge moves in small steps.
- In a transition, the bit of the clip that shows beside its trim plays as filmed.

## Quality and speed
Twelve test scenes, every second picture taken out and drawn again: 33.6 dB on average, against 28 for a repeated picture and 31 for mixing the two. Finding the movement takes about 20 ms a picture on a desktop core. Aim: a 5-second clip at half speed is ready within 20 seconds.

## Copy
| Key | English |
| --- | --- |
| `speed_slow` | Slow motion |
| `speed_mode_normal`, `speed_slow_smooth` | Normal, Smooth |
| `speed_slow_hint` | Memix draws the pictures in between. This takes a moment. |
| `smooth_preparing` | Smoothing 40% |
| `a11y_smooth_ready` | Smooth slow motion ready |
| `explain_smooth_long` | Smooth slow motion works on clips that play for up to 2 minutes. Split this one first. |
| `explain_smooth_space` | Not enough space for smooth slow motion. Free up space and try again. |
| `smooth_failed` | Couldn't smooth this clip. Try again. |

Indonesian, Spanish, Portuguese and Hindi in the string files. Pictures: `docs/ux/reviews/L-59/`.

## Accessibility
One single-choice group named Slow motion. The wait is spoken at 25, 50 and 75%, and "Smooth slow motion ready" at the end.

## Analytics
`tool_use` with tool `smooth_slow` and value `on` or `off`.

## Phone checks (nobody ran it on a phone)
1. A person walking, at 0.25x, Smooth. No stutter and no torn edges, in the preview and in the saved video. **This one first.**
2. How long a 5-second clip at half speed takes, and that the phone doesn't get hot. Go on editing meanwhile.
3. A speed curve that goes from 2x to 0.2x, and the same clip backward.
4. The sound of a smooth clip stays in step with the lips.
5. A 240 pictures-a-second clip from the phone: Smooth has no wait. An HDR clip from an iPhone has the same colors with Smooth as without.
