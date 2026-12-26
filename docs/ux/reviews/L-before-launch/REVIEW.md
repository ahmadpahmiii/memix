# Design review · L-03, L-12, L-13, L-14, L-15

Spec: `docs/ux/specs/L-before-launch-improvements.md`. Evidence: the 24 desktop pictures in this folder (real Compose code, sample data, no phone), the string resources in five languages, and the code behind each finding. 26 Dec 2026.

## Verdict: Changes requested (3 small must-fixes)

| Ticket | Verdict |
| --- | --- |
| L-03 Trending templates on Home | Approved with polish |
| L-12 Sound pictures | Changes requested: one color (M3) |
| L-13 Share to Memix | **Approved**, nothing to change |
| L-14 Grouped clip tools | Approved with polish |
| L-15 Full-screen preview | Changes requested: M1, M2 |

The work is good. All ten drawings read as their sound at 48 dp, the play badge is clear, selection is white everywhere, nothing is cut at 200%, and the new copy is sentence case and natural in the five languages, apart from one Indonesian tool name (P4).

## Must-fix

| # | Problem | Exact change |
| --- | --- | --- |
| **M1** L-15 | **The full-screen row sits under the phone's own navigation bar.** The app draws edge to edge (`MainActivity.kt:41`), the editor only pads top and sides (`VideoEditorScreen.kt:518`), and the bottom space is added by the tool bar (`EditorToolBar.kt:180`), which full screen doesn't place (`VideoEditorScreen.kt:790`). With three-button navigation (48 dp) it covers Play and Exit completely. Found in the code: the pictures have no system bars. Breaks spec L-15 ("the transport row [is] drawn: timecode, play, and Exit full screen"). | `VideoEditorScreen.kt`, `TransportRow`. Old: `.heightIn(min = MemixSize.touchTarget).drawBehind { drawBottomHairline() }`. New: `.then(if (state.fullPreview) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier.drawBehind { drawBottomHairline() }).heightIn(min = MemixSize.touchTarget)`. This also drops the hairline in full screen, where nothing is below it. |
| **M2** L-15 | **The Full screen icon is the usual "focus" icon.** Four corners around a solid center is Google's [center_focus_strong](https://raw.githubusercontent.com/google/material-design-icons/master/src/image/center_focus_strong/materialicons/24px.svg); its [fullscreen](https://raw.githubusercontent.com/google/material-design-icons/master/src/navigation/fullscreen/materialicons/24px.svg) is the four corners alone (Guidance). The button has no visible label, so the drawing must say it. Breaks "Meaning first" (DESIGN_SYSTEM, Iconography). | `ic_full_screen.xml`: delete the last path (`M9.5,9 H14.5 …`). DESIGN_SYSTEM, "Editor preview (L-15)": old "around a solid 6px center (the core)", new "no core, like `close`: a solid center reads as focus". The exit icon is right. |
| **M3** L-12 | **Whoosh is painted in `primary` blue.** While it plays, the blue badge disappears into the picture; its white lines are only 2.4:1; and the tile looks like a second blue button beside Add. Breaks spec L-12 (the playing badge is a `primary` disc). | `sound_whoosh.xml`, background. Old `#FF2BB3F3`, new `#FF24405C` (already used by Sad trombone). White on it is 10.7:1, the playing badge 4.5:1. |

## Polish

| # | Finding | Exact change |
| --- | --- | --- |
| **P1** L-14 | On a photo clip, a freeze clip and a photo overlay, **Cut out** holds only Green screen and Mask. The person icon and the name promise background removal that isn't there. | `EditorToolBar.kt`, `groups`: include the `CUT_OUT` group only when `cutOutTool` is in `tools`. Those bars then show Green screen and Mask directly, one tool longer. Add to spec L-14: "Cut out is a group only where Remove BG is in it." |
| **P2** L-12 | **Cartoon fall:** the badge covers part of the right eye. It still reads as a fall, but it breaks "keep the bottom right corner free". | `sound_cartoon_fall.xml`: move the figure (every path after the four white speed lines) 4 to the left, for example head `M11.5,34` to `M7.5,34`. Move the first speed line from `M6,4 V14` to `M3,4 V14` so the leg doesn't touch it. |
| **P3** L-12 | Two-word pictures come out small: "OH NO" is 11 dp with half the tile empty. | `scripts/media/intake_sounds.py`, `draw_picture`: work out the size for one line and for two, and keep the larger. "OH NO" goes from 44 to 60 px (11 to 15 dp); "अरे भाई" stays on two lines. |
| **P4** L-14 | Indonesian **"Bingkai"** alone usually means a decorative photo border ([Viva](https://www.viva.co.id/gaya-hidup/digilife/1448035-aplikasi-bingkai-foto), [Momsmoney](https://momsmoney.kontan.co.id/news/8-aplikasi-bingkai-foto-kekinian-untuk-android-dan-iphone-terbaru-2023)), so a new user may expect borders. | `values-id`, `tool_group_frame`. Old "Bingkai", new "Atur bingkai" (like "Atur urutan"). A native reader confirms in P5-06b. |
| **P5** L-14 | Indonesian "Latar dan masker": "Latar dan" is about 48 dp wide by my estimate, exactly the room there is, so it may take three lines at 100% and make the bar jump. No Indonesian picture to check. | `values-id`, `tool_group_cut_out`. Old "Latar dan masker", new `Latar &amp; masker` (written like `tool_quick_caption`, "Atas & bawah"). |
| **P6** L-03 | The type badge ("Preset", "Character") is our word, not the user's. Stacked on the length it covers about a quarter of the poster's height on Home, and in Hindi it sits on one line on one card and two on the next. | On Home only, draw the length badge alone: `typeLabel` optional in `TemplateCard`, left out by `HomeTrendingTemplates`. The spoken name keeps the type. The Templates tab stays as it is. |
| **P7** L-15 | Full screen and Exit are two separate buttons, so TalkBack or keyboard focus is likely lost at the swap. | `TransportRow`: put only Undo and Redo inside `if (!state.fullPreview)`, then one `IconButton` whose icon and name change, as Play and Pause do. |
| **P8** L-14 | The blue "on" look of Speed and Cut out is not spoken. The clip itself does say it, so nothing is lost, only harder to find. | Give the two group tools a state description from the existing strings `a11y_state_reversed` and `a11y_state_cutout`. |
| **P9** L-15 | On a 320 dp wide screen, Full screen's touch area is 32 dp, not 48. Our range starts at 360 dp, where it is 48. | `TransportRow`: no end padding when the side slot is under 152 dp (gives 40 dp). Fine to skip. |
| **P10** docs | DESIGN_SYSTEM, Imagery says "No stock illustrations or mascots", which now disagrees with L-12. | Add: "One exception: the small picture on a meme sound (L-12), our own drawing, a drawn word or CC0." |

## What I checked

- **Drawings at 48 dp:** Sad trombone, Record scratch, Boing, Sitcom laugh, Deep boom, Awkward crickets, Wrong buzzer and Drum roll read at once, and the badge hides nothing they need. Whoosh reads (M3 is its color). Cartoon fall reads (P2). BRUH and WOW are the clearest tiles in the list.
- **Badge:** 20 dp, blue on `surface` at 7.3:1, the same on every picture. Pause, cancel, retry and the dimmed "No longer available" state are all clear.
- **Home:** 24 dp between sections, 12 dp between cards, the third card peeks in, so the row clearly scrolls. With no templates the section is gone, with no gap.
- **Blue and white:** blue is only on the main card, links, sounds, Export and progress. Selection, handles and playhead are white.
- **Grouping:** 13 tools, as the spec says. Speed and Frame show at 360 dp, and the cut-off label shows there is more. Back is clear. "Encuadre", "Enquadrar", "Fondo y máscara", "Fundo e máscara", "फ़्रेम" and "कटआउट" are good names.
- **200% text:** Home, the Create sheet and the tool bar grow and wrap; nothing is cut.

## Where the pictures and the spec disagree

- Whoosh while playing (M3) and Cartoon fall's corner (P2).
- The spec doesn't say what Cut out holds on a photo or a freeze clip (P1).
- **In the spec, not in any picture:** a 4:5 photo template card on Home, the details sheet with a picture, the "on" look of Speed and Cut out, the disabled Full screen button, and anything in Indonesian.

## Accepted

- Trending sounds now starts about 310 dp lower on Home, below the first screen on most phones. That is the order on the design board, and Sounds stays one tap away in the bottom bar.
- Older, not from these tickets: at 320 dp and 200% in Portuguese the 9:16 pill touches Export by 1.5 dp.

## Needs a real phone

1. Full screen with **three-button navigation** and with gestures: Play and Exit fully visible and tappable (M1).
2. TalkBack: focus after entering and leaving full screen (P7), and on opening and closing a group.
3. Ask someone new to **play a clip backwards**. Watch whether they look in Speed, and whether "Speed" inside "Speed" makes them stop.
4. Play badge in sunlight and with a thumb: do people tap the picture to listen, not the name?
5. Real posters on Home: is the length badge readable, does the row scroll smoothly?
6. Share a photo, a video and several items from the gallery and WhatsApp, also with an editor open and during an export.
7. Hindi and Indonesian tool bars at 100% and 200%.

## Token changes

None.

## After the review (builder, 26 Dec 2026)

- **Fixed:** M1, M2, M3, P1 to P8 and P10. The pictures in this folder were drawn again after the fixes.
- **Left as it is:** P9 (Full screen's touch area on a 320 dp screen is 32 dp wide; 48 dp from 360 dp up).
- **Not seen:** M1's fix (the space for the phone's navigation bar) can't show in these pictures; it is on the phone list in `docs/pm/STATUS.md`.
