# L-44 · More for words

Owner, 29 Dec 2026: CapCut step 1 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Copy is in the string resources, in all five languages. Panel: `docs/ux/reviews/L-44/panel.png`; curves, glow, alignment and the new fonts: `docs/qa/references/L-44-more-for-words/words.png` (drawn on a desktop with the same bend math, not by the phone's renderer).

**Job:** "make my words look like the video I saw": curved, glowing, spread out, in a font with a mood.

**Done when:** a caption is curved and glows, the same on the stage, in a photo and in the exported file.

## The Style panel
One panel, both editors, bubbles too. After Font, Color, Outline, Shadow and Box:

- **Font:** nine more, 14 in all: Comic, Action, Chunky, Marker, Script, Typewriter, Pixel, Horror, Gothic. Hindi words in one of them are drawn in the Hindi font closest in mood.
- **Shadow, Softness:** a fourth step, **Glow**: light all around the letters, not to one side. The first Glow on a black shadow turns light blue, because black can't glow.
- **Alignment:** Left, Center, Right. It shows with two lines or more.
- **Letter spacing:** −5% to 30%. Hidden for Hindi and other scripts whose letters join: room would break the line on top of the words.
- **Line spacing:** −30% to 80%.
- **Curve:** −100% to 100%. To the right the words bend like a rainbow, to the left like a smile.

## Rules
- The words follow the finger on a slider; letting go is one undo step. Each slider catches at 0, and a double tap on its knob goes back to 0.
- On a curve every letter keeps its shape and only turns. Hindi syllables stay whole.
- 100% is as tight as those words can go: one long line nearly closes a circle, a short or tall block stops earlier so its inner line stays readable.
- The white frame and the box go round the whole curve.
- Typewriter and Erase show curved words letter by letter too.
- A new caption takes the last style, these settings included.

## Fixed on the way
- **iOS drew every caption black.** Core Text ignores the color it is given unless the text asks for it; now it does. Found by reading the code, not on an iPhone.
- A style change on a caption with keyframes showed it at its resting place for a moment; it stays where it is now.

## Analytics
`tool_use` with tool `text_align`, `text_letter_spacing`, `text_line_spacing` or `text_curve`; `font` can be one of the nine new ids.

## Phone checks (nobody ran it on a phone)
1. A curved, glowing caption: the same on the stage, in the preview and in the exported file?
2. The same words in a photo, saved: same look?
3. Dragging Curve on a long caption: does it follow the finger?
4. Curved words with Typewriter: smooth, letter by letter?
5. Two lines aligned right, and letter spacing at 30%: does the frame fit?
6. Hindi in each new font: readable, nothing cut off?
7. iPhone: are captions in their own color?
