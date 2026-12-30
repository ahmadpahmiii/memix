# L-72 · Tool bars: memes first

Owner, 30 Dec 2026: "if you find something better UX for user create easys photo meme just do it based on skills research uiux". Pictures: `docs/ux/reviews/L-72/`. Copy is in the string resources, in all five languages.

## The problem
Every feature since L-14 added its tool to the bar shown with nothing selected. The bar shows five tools at 360 dp; the rest is behind a sideways scroll nobody is told about.

| Bar, nothing selected | Before | First five before | After | First five after |
| --- | --- | --- | --- | --- |
| Video | 24 tools | Edit, Meme sounds, Moments, Auto cut, Short clips | **15** | Edit, Meme sounds, **Text, Top & bottom, Stickers** |
| Photo | 15 tools | Formats, Text, Stickers, Add photo, Draw | **13** | Formats, Text, Stickers, Add photo, Remove BG |

In the video editor Text was 6th, Top & bottom 14th, Stickers 20th and Effects 21st. Text and Effects are the two most used tools in CapCut's own report (`docs/ux/research/2026-12-29-capcut-all-features.md`, Evidence). Caption, sound and sticker are what a meme is made of (`2026-12-27-how-people-make-memes.md`).

## Video, nothing selected
Edit · Meme sounds · Text · Top & bottom · Stickers · Moments · Effects · **Formats** · **Captions** · **Add** · Color · Voiceover · Beats · Remove BG · Speed

| Group | Icon | Tools behind it |
| --- | --- | --- |
| Formats | `formats` | React, Talk, Chat, Countdown, Auto cut, Short clips (with a video clip only) |
| Captions | `auto_captions` | Auto captions, Words, Translate |
| Add | `create` | Add media, Camera, Overlay |

- Works as the clip tools' groups do (L-14): a tap shows the group's tools in the same bar behind a back button, "Back to all tools". Back or system back returns to the same scroll place. Selecting an item closes the group.
- An empty video still shows Add media and Camera themselves. Add media is also still the tile at the end of the timeline.
- Focus goes to a group's first tool when it opens, and to the group when it closes or when a panel of one of its tools closes behind it.
- **Costs one more tap:** the twelve tools in the groups. They needed a scroll before.

## Photo, nothing selected
Formats · (the format's own tool) · Text · Stickers · Add photo · Remove BG · Crop · Face · Effects · Edit photo · Draw · Censor · **Improve** · Layers

- **Improve** (`make_hd`): Light, Erase object, Make HD. They repair a photo; they are rarely the joke.
- A selected photo has the same group and the same order: Position · Opacity · Delete · Remove BG · Crop · Face · Effects · Edit photo · Improve · Duplicate · Lock · Hide · Layers (15 tools become 13). Back there says "Back to layer tools".
- On a locked layer the group opens and its tools explain, as the others do.

## Not changed
The tools themselves, their panels, undo, analytics and drafts. The bar of a selected video clip or overlay is still long (about 18 tools); it is the next candidate, after someone has watched a person use it.

**Phone check:** pick a video → Top & bottom without scrolling; Formats → Chat → close → back; Captions → Auto captions; Add → Overlay; system back out of each group; undo until the video is empty with a group open, then back; photo → Improve → Make HD with and without the photo selected; large text; TalkBack names the groups and both back buttons.
