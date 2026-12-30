# L-69 · Make HD

Owner, 29 Dec 2026: every CapCut tool that can run on the phone (`docs/ux/research/2026-12-29-capcut-all-features.md`: upscale, repair). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-69/`. Before and after: `docs/qa/references/L-69-make-hd/`.

**Job:** this meme has been sent around so often that it is tiny and full of squares. I want to use it again without it looking like that.

**Done when:** a small, blurry picture comes out bigger and visibly sharper, offline, and Undo brings the old one back.

## The tool
**Make HD** in the photo editor: right after Erase object, in the main bar (for the main photo) and in the bar of a selected photo. A locked photo and one whose file is missing say so, as Erase object does.

A photo longer than 1280 pixels isn't opened: "This photo is big enough already. Make HD is for small pictures." A post is 1080 wide; more pixels would only cost time.

## The screen
A full screen over the editor, with the frame of Erase object. There is nothing to set: it starts at once.

1. **Working.** The old picture, "Making it sharper" and a bar that really moves. Close or back stops it.
2. **Done.** The new picture, its size before and now ("320 × 240 is now 1280 × 960"), and **Compare**: hold it to see the old one. Two fingers zoom, to look closely.
3. **Apply** puts it in the meme.

| State | What is said |
| --- | --- |
| It couldn't be done | "This picture can't be made sharper. Nothing changed." The screen closes |
| No space for the new picture | "Couldn't save the picture. Free up some space, then tap Apply again." Nothing is lost |

One step in the editor: **Undo: Make HD**.

## How much bigger
- Up to 640 pixels on the long side: four times as wide and high. Up to 1280: twice. So the new picture is at most 2560 long.
- Crop, colors, cut-out, place, size and turn of the photo stay as they were. See-through parts stay see-through.
- The photo in the gallery is never changed.

## What it can and can't do
- **Good:** words, outlines, drawings, cartoon faces, screenshots, the little squares and the fringes a JPEG leaves around letters.
- **A little:** photos. Edges get crisper; hair, leaves and cloth stay soft.
- **It invents nothing.** A face of ten pixels stays a face of ten pixels, only smoother. That is on purpose: the big tools that paint in a new face sometimes paint in another person.

## How well (on pictures it had never seen)
| Picture, made four times smaller and saved as a JPEG | Plain enlarging | Make HD |
| --- | --- | --- |
| Words on 40 photos, in a typeface it doesn't know | 16.5 | 21.0, better on all 40 |
| A drawing with outlines and words | 23.0 | 29.0 |
| A chat screenshot | 25.8 | 28.8 |
| 40 photos without words | 25.4 | 25.3: no closer, but a little crisper, because it also sharpens |

The numbers are PSNR in dB: how close it is to the real big picture, higher is better. Three dB are easy to see.

## Not in it
- Videos: a second of video is 30 pictures, and each takes seconds.
- Making a photo wider by inventing what is beside it, restyling a photo ("AI styles"): these need a server, see `docs/pm/proposals/2026-12-29-paid-ai-tools.md`.

## Accessibility
The bar and its progress are announced, the title is a heading, Compare has a name ("Show the old picture").

## Analytics
`tool_use` with tool `make_hd` on Apply. Never the picture or its size.

## Phone checks (nobody ran it on a phone)
1. A small meme from a chat (about 500 pixels): how long does the bar take? (3 to 4 seconds on a desktop. More than about 15 seconds on your phone: tell Claude.)
2. A picture just under 1280 pixels, on the oldest phone you have (15 seconds on a desktop): the app stays calm and the phone usable. If it takes more than about 40, the limit should come down.
3. Compare, then zoom in on the letters. Is it better everywhere, or does something look worse?
4. A sticker with a see-through background: no dark line around it.
5. Apply, Undo, Redo, close the draft, open it again, export.
