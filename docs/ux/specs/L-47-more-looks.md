# L-47 · More effects, transitions and filters

Owner, 29 Dec 2026: step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md`. 19 effects, 12 transitions and 12 filters on top of what was there: **50 effects, 32 transitions, 32 filters**. Everything else (how they are placed, tuned, replaced and undone) is as in `P4-06-video-effects.md`, `P4-08-transitions.md` and `P2-04-image-tools.md`.

**Job:** "I saw that look in a meme, where is it?"

**Done when:** each new one looks the same on the stage and in the exported file, and has a reference picture (`docs/qa/references/L-47-more-looks/`).

## Effects
The sheet has a seventh tab, **Warp**, between Blur and Retro: the ones that bend or repeat the picture. **Fisheye and Mirror moved there from Retro.** Their ids and how they look didn't change.

| Tab | New | What it does | Starts at |
| --- | --- | --- | --- |
| Motion | Heartbeat (`heartbeat`) | two quick thumps, then rest | 2 s, 70% |
| | Zoom steps (`zoom_steps`) | closer in three hard steps, no gliding | 1.5 s, 80% |
| | Handheld (`handheld`) | a slow drift, as if someone holds the phone | 3 s, 70% |
| Light | Speed lines (`speed_lines`) | white manga lines from the edges to the middle | 1.5 s, 90% |
| | Neon edges (`neon_edges`) | only the outlines, glowing on black | 2 s, 100% |
| Color | Comic (`comic`) | printed dots and few colors | 2 s, 100% |
| | Pencil (`sketch`) | a pencil drawing on paper | 2 s, 100% |
| | Heat camera (`thermal`) | dark is violet, bright is yellow | 2 s, 100% |
| | Night vision (`night_vision`) | green, with lines and dark corners | 2 s, 100% |
| | Rainbow (`rainbow`) | the colors go round | 2 s, 100% |
| Blur | Double vision (`double_vision`) | two pictures that sway apart | 2 s, 70% |
| Warp | Bulge (`bulge`), Pinch (`pinch`), Swirl (`swirl`) | the big head, the tiny head, the drain | 2 s, 80%, 80%, 60% |
| | Ripple (`ripple`) | rings of water | 2 s, 60% |
| | Kaleido (`kaleidoscope`; called Kaleidoscope until L-62: the word was wider than its tile) | six mirrored slices that turn | 3 s, 100% |
| | Four screens (`four_up`), Nine screens (`nine_up`) | the picture 4 or 9 times | 2 s, 100% |
| Retro | Cinema bars (`cinema_bars`) | the black bars slide in | 3 s, 100% |

**Pick a spot (L-30)** also works on Bulge, Pinch, Swirl, Ripple and Speed lines: drop the square on a face and its nose grows, or the lines point at it, and it follows. That is the big-head meme in three taps.

## Transitions
| Group | New | What it does | Starts at |
| --- | --- | --- | --- |
| Push | Whip left (`whip_left`), Whip up (`whip_up`) | a fast smeared pan | 0.5 s |
| | Split (`split`) | the picture opens like two doors | 0.5 s |
| Wipe | Diagonal (`diagonal`) | a slanted edge crosses | 0.5 s |
| | Heart (`heart`), Star (`star`) | the next clip grows out of a shape (the star turns) | 0.8 s |
| | Checkers (`checker`), Dots (`dots`) | squares fill up, dots grow from the left | 0.5 s |
| Zoom and turn | Crash zoom (`crash_zoom`) | dives in, comes out of the next clip | 0.5 s |
| | Newspaper (`newspaper`) | the next clip spins in, as in an old film | 1 s |
| | Shake cut (`shake_cut`) | a hard cut with a thump | 0.5 s |
| Graphic | TV off (`tv_off`) | an old TV: line, dot, dark, and on again | 0.7 s |

The tiles of Heart, Star, TV off and **Flip** are drawn before the middle of the change. At the middle a flipping picture is edge-on, so its tile was plain black until now.

## Filters
At the end of the strip, in the photo and the video editor: Golden, Rose, Forest, Mocha, Ice, Cyber, Instant, Horror, Moonlight, Summer, Peach, Ink. Made by our own script like the first 20, so nobody's license is involved. The first 20 didn't change by a byte.

## Safety
Nothing new flashes the whole picture. Speed lines jump 8 times a second but light up about 4% of the picture at most, far below the 25% of WCAG 2.3.1. TV off brightens only its shrinking line; its frame goes dark and back once.

## Not in it
- Search or favorites in the Effects sheet: seven tabs still open to a grid without much scrolling.
- The still effects on photos: L-62 (`L-62-effects-on-photos.md`).
- Effects that need a cut-out of the body: L-54.
- CapCut has thousands of looks, many of them copies of each other. More can be added without an app-wide change; which ones get used (`tool_use`, `value` = id) should decide.

## Analytics
`tool_use` as before, with the new ids as `value` (effects, transitions) and `filter` (filters).

## Phone checks (nobody ran it on a phone)
1. Every new tile in the Effects sheet, the Transition strip and the Filters strip: does the stage show what the tile shows?
2. Export one clip with Comic, Pencil, Ripple, Kaleidoscope and Speed lines after each other: the file looks like the stage.
3. Bulge with a square on a walking face: the head stays big, no hard ring around it.
4. Whip left, Heart, Newspaper and TV off between two clips: smooth, and no black or empty edge except in TV off and Newspaper's own corners.
5. Three of the heavy ones at once (Pencil, Double vision, Comic) over a 1080p clip: does the preview still play smoothly?
6. On an iPhone, all of the above: the drawing has only been compiled for iOS so far.
