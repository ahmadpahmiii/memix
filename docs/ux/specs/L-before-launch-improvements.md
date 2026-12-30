# Before-launch improvements · L-03, L-12, L-13, L-14, L-15

Owner, 26 Dec 2026 ("use your recommendation for all three and start building", plus a picture for each meme sound). Research: `docs/ux/research/2026-12-26-capcut-interface-features-free-ai.md`. Pictures of the states: `docs/ux/reviews/L-before-launch/`. Copy is in the string resources, in all five languages.

## L-03 · Trending templates on Home
- **Where:** under the entry cards, above Trending sounds. The same heading row as Trending sounds (`title` + Quiet **See all**, wraps at large font). See all opens the Templates tab.
- **What:** the first 5 templates trending for the user's region, videos first, then photo templates. TemplateCards in a sideways-scrolling row, `space-4` side padding, `space-3` apart. Every poster is `home-poster-height` (192) tall, so a video card is 108 wide and a photo card 154. The cards grow with the font size, up to 1.6 times, so a name isn't broken mid-word. The only badge is the length: the type word ("Preset") would cover a poster this small, so it is only spoken.
- **A tap** opens the Template screen (`template_open`).
- **States:** nothing is drawn, not even the heading, until there is a card: no placeholder, no error, no offline note (the Templates tab has those). The section fades in (`duration-press`). It reads the catalog only after Home's first frame.

## L-12 · A picture for each meme sound
- **Where:** every SoundRow and the details sheet. The picture replaces the play disc: `touch-target` square, `radius-md`, the picture filling it.
- **Play badge:** a `badge-size` disc at the bottom right, `space-1` from the edges: `surface` with a `primary` icon; `primary` with an `on-primary` icon while playing. It shows the same icons as the disc did (play, pause, cancel a download, try again). The whole square is the button, with the same spoken name as before; the picture itself is not read out.
- **Not playable** (not saved and offline, or no longer available): `scrim` over the picture, the badge icon in `text-muted`.
- **No picture, or it can't be loaded:** the play disc, as before. My sounds have none.
- **What may be a picture:** our own drawing, CC0, or a **drawn word** ("BRUH") from the intake script. **Never** a character, still or photo that belongs to someone else (SpongeBob, film scenes, famous people): the same rule as for the sounds. A strong swear word in a word picture is best masked by hand ("F**K"); since 27 Dec 2026 (owner) the intake accepts it unmasked too, for sounds only.
- **Keep the bottom right corner free** of anything that matters: the badge covers it. **No `primary` background:** the playing badge is `primary`.
- The 10 starter sounds have their own drawings in the app (`feature/sounds` drawables `sound_*`), so they need no upload.

## L-13 · Share to Memix (Android)
- **"Memix"** is in the phone's share sheet for photos and videos, one or many.
- **One photo:** the Create sheet with two rows only, Video meme and Photo meme, whose second lines say what happens to *your photo*. The tapped one starts with it; no picker. Closing the sheet forgets the photo.
- **A video, or several items:** a video meme starts at once with all of them, in the order shared (at most 35, with the picker's own "only 35" note).
- **An open editor** closes first, exactly as with its Close button: typed words are kept, the draft is saved, and changes that can't be saved ask first. "Keep editing" there keeps the share waiting until the user leaves the editor.
- **While a video exports or a photo is being saved** the share waits; the result is still shown when it ends, and the share goes on when the user leaves that screen. A result screen that was already open makes way at once, and so does an old import result sheet. An import that is still copying ends first.
- **Can't be read:** the import sheet's existing messages. A share without any usable address (no known app sends one) does nothing.
- iOS needs a share extension (a separate small app target): later.

## L-14 · Grouped clip tools
- The same grouping for the bars with nothing selected: `L-72-tool-bars-meme-first.md` (30 Dec 2026).
- Three groups take the place of their first tool: **Speed** (Speed, Freeze frame, Reverse), **Frame** (Crop, Fill or Fit, Position), **Cut out** (Green screen, Remove BG, Mask). A selected video goes from 19 tools to 13.
- **A tap on a group** shows its tools in the same bar (the 120 ms cross-fade) behind the leading back button, "Back to clip tools". Back, or system back, returns to the clip tools at the same scroll place; a second back clears the selection. Selecting another item closes the group.
- **Cut out needs Remove BG:** on a photo or a freeze clip, which have none, Green screen and Mask stay in the bar.
- A group with **one** tool on this item is that tool itself (an overlay's Crop).
- **On look:** Speed is active while the clip is reversed, Cut out while its background is removed; TalkBack says "Reversed" or "Background removed" after the name.
- Focus goes to the first tool of a group when it opens, and back to the group when it closes. A panel opened from a group returns to its tool.
- es, pt and id name the third group by what is in it ("Fondo y máscara", "Fundo e máscara", "Latar & masker"), because "cut" there already means Crop or Split.

## L-15 · Full-screen preview
- **Full screen** (`full_screen`) is the last button of the transport row, after Redo; the three sit without gaps so they fit at 360 dp. Disabled while there is nothing to play or a panel is open.
- In full screen only the stage and the transport row are drawn: timecode, play, and **Exit full screen** (`full_screen_exit`) in Full screen's place, with Undo and Redo gone. The row keeps clear of the phone's navigation bar. No frames, handles or gestures; a tap on the picture plays and pauses.
- The exit button, system back or Escape returns to the editor as it was: same selection, same scroll.
- Not a rotation to landscape and not a hidden status bar: a wide video keeps the phone's orientation.
