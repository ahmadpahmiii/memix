# L-42 · Thumbnail

Owner, 28 Dec 2026: "we can provide custom thumbnail, research about it then build it based on that research". Research: `docs/ux/research/2026-12-28-custom-thumbnails.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-42/`.

**Job:** "a cover with a big title for the video I am about to post", without leaving Memix or opening the photo editor.

**Done when:** from the Exported screen, a frame of the video with a title is in the gallery as a picture in three taps and a few typed words, and the title is whole on a profile page.

## The way in
**Make a thumbnail** on the video Exported screen, between the saved line and the share row, because TikTok, Instagram and YouTube ask for the cover while you post.

## The screen
From top to bottom:

1. **Title and close.**
2. **The thumbnail**, in the shape of the video. Next to it **On your profile**: the middle 3:4 a profile page shows, a third of the screen wide, as it is there. A wide video has no such picture, and neither does a screen too low for it.
3. **The strip:** eight frames of the finished video. Tap or drag to pick the moment; it starts in the middle. The photo button next to it takes your own photo instead, which fills the whole shape. The strip then has no marker; touching it goes back to the video.
4. **The title field**, 60 characters at most. It is optional.
5. Once there is a title: the **ten text looks** of the video editor, and **Top, Middle, Bottom**.
6. **More tools** and **Save thumbnail**.

While the keyboard is open only the thumbnail and the field are shown.

**The title** is broken into lines and made as big as its place allows. It always lies inside the 3:4 middle, with more room under it than above, because the apps write the number of views there.

**More tools** opens the thumbnail as a new draft in the photo editor: move the words, add stickers, cut out a person. Closing that editor is back at the Exported screen.

## Saved
The same picture, "Saved to your gallery · JPG · 1080 × 1920", and one sentence: "When you post the video, tap Edit cover and pick this picture from your gallery." Then **Change it** or **Back to your video**. Saving again adds another picture; the first one stays.

## When it doesn't work
| What happened | What the screen says |
| --- | --- |
| The phone is full | The same text as a video export |
| iPhone: no access to Photos | Allow access in Settings, with a button that goes there |
| The photo can't be read | Try another one; the picture on screen stays |
| Anything else | Try again |

## Rules
- **Watermark:** a frame of the video already carries the mark, so it gets no second one. Your own photo gets the mark if the video went out with it.
- It isn't an export: no ad, and it doesn't count toward one.
- The file is a JPG, 1080 on its short side (1080 × 1920 for a tall video).
- No file is left behind but the picture, or the draft when More tools was tapped.

## Not in it
- The cover inside the video file. Every viewer would see it flash, and the apps ignore a hidden one.
- A thumbnail before exporting, or for a video already in the gallery. Open that video in Memix and export it, or make a photo meme.
- Moving the title by hand: More tools does that.
- The picture of a draft in the drafts list.

## Accessibility
The strip is a slider: "Moment of the video, 3.2 seconds", in steps of 0.1 s with a screen reader or the arrow keys. Each look says its name. The error texts are spoken when they come. Of the small profile picture only its label is read: it shows the same thing.

## Analytics
`tool_use` with editor `video`, tool `thumbnail`, value `frame` or `photo`, once the picture is in the gallery. `project_create` with source `thumbnail` for More tools. Never the title.

## Phone checks (nobody ran it on a phone)
1. Make one and post a private test on TikTok, Instagram and Shorts: is the button called "Edit cover" in your language, is the picture first in the gallery, and is the title whole on the profile?
2. Drag along the strip of a one-minute video: does the picture keep up?
3. Tap the title field: do the thumbnail and the field stay in sight above the keyboard?
4. iPhone: the same three, and with access to Photos refused.
