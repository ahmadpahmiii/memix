# L-51 · Auto reframe

Owner, 29 Dec 2026: step 2 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-51/`.

**Job:** a wide video goes into a tall frame. The person walks about, so a fixed crop loses them.

**Done when:** a person who walks across a wide video stays in a 9:16 frame.

## The tool
**Auto reframe**, the last one in a main video clip's **Frame** group (Crop, Fill or Fit, Position, Auto reframe). A photo and a frozen frame don't have it: nothing walks there. A clip with the shape of the frame gets a message: nothing of it is cut off.

## The panel
The Pick a spot panel (L-30), with its square, Size and Move rows:

1. The stage shows the **whole picture** of the clip, still, whatever its Fit, place, keyframes and animation are.
2. The square goes on the biggest face by itself. **Next face** when there are more. No face: the square starts in the middle and the text says what it is for.
3. **Keep in frame** starts. A bar shows how far it is, and the button is **Cancel** then.
4. The clip fills the frame, moves along, and plays once.

Cancel, Back, a tap on something else and Undo all show the clip as it was.

One step: **Undo: Auto reframe**.

## How the frame moves
- It **stands still** while the person is within a tenth of the frame from the middle. After that it goes along, softly.
- At a **cut** inside the clip it jumps at the same frame. It never glides into the next shot.
- Each new shot is about its **biggest face**. Without a face it shows the middle.
- When the person can't be seen for a moment, the frame waits. After more than half a second it takes the biggest face there is.
- It **never shows an edge** of the clip.
- A person who stays put gives one place and **no keyframes**.
- The moves are ordinary keyframes, at most 50: every one can be moved or deleted. Volume keyframes keep what they do.

## Not in it
- Zooming in and out: the frame only moves.
- Several clips at once: one clip, one tap on the face.
- Doing it again by itself after the ratio changes: run it again.
- A clip with more than 50 cuts: the frame stays put after the 50th.

## Accessibility
The tool says "keep someone in the frame while the clip moves". Size and Move do everything the drag does. "Placed on a face" and "The frame follows it now" are spoken.

## Analytics
`tool_use` with tool `reframe`, value `face` or `square`, never where it is.

## Phone checks (nobody ran it on a phone)
1. A wide one-minute video of someone walking: how long "Keep in frame" takes, and whether the frame moves calmly.
2. A wide video with cuts: the frame jumps exactly at the cut, not a frame early or late.
3. Open Auto reframe on a filled clip and tap somewhere else on the timeline: the clip looks as before.
4. A group photo or video with small faces far away: Censor and Pick a spot find them too now.
