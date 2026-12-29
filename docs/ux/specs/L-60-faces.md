# L-60 and L-17 · Faces: funny, reshape, retouch

Owner, 29 Dec 2026: step 3 of `docs/ux/research/2026-12-29-capcut-all-features.md`. Photos first; faces in videos are L-32.

**Jobs:** "give my friend a tiny head", "make me look like an alien", "I have a spot on my nose today."

**Done when:** a slider changes a face, offline, as one undo step (L-17). The skin is smoother and the eyes, mouth and hair stay sharp (L-60).

## Where
**Face**, after Effects, on the main bar and on the bar of a selected photo. From the main bar it works on the photo that Edit photo would work on.

## The panel
The phone looks for faces when the panel opens ("Looking for faces…"). Three tabs stay under the title:
- **Funny:** a row of tiles made of the user's own face. None, then 14 ready-made faces: Big eyes, Big head, Tiny head, Big mouth, Big nose, Long face, Flat face, Big brain, Big jaw, Alien, Baby, Tiny face, Big smile, Sad. A tap applies at once; an Intensity slider shows under the row.
- **Reshape:** one slider, -100 to 100, for the chip that is picked: Head, Width, Length, Forehead, Jaw, Eyes, Nose, Mouth, Smile.
- **Retouch:** Smooth skin, Bright eyes and White teeth, 0 to 100, all in view. "White teeth needs an open mouth."

The header has Compare (hold to see the photo without any of it) and Reset, which acts on the open tab: a funny face and Reshape are the same shape, so they go together; Retouch goes alone.

## More than one face
- A white line shows around every face. A tap on a face picks it; a tap on it again, or beside the faces, picks everyone.
- Chips under the tab do the same: Everyone, Face 1, Face 2.
- Everyone is picked at first. A change to everyone sets only the part that was moved, so what each face has of its own stays.

## No face
"No face found. It works best when the face looks at the camera. For anything else, try Bulge in Effects." So a cat or a drawing has a way on too.

## Rules
- One undo step for each tile and each release of a slider, named Face.
- Faces are drawn first, before crop, colors, filter and effect. Crop, turn, mirror, straighten and Erase object keep them right.
- Replace and "Make another like this" start without them: another picture has other faces.
- A photo shared as a template carries the finished picture, not where the faces are.
- The shape bends the photo around the face too, softly, up to a face's width away. Near the edge of the photo the background stretches to fill the room a smaller head leaves.
- Drafts: schema 40, `ImageEdit.faces`.

## Privacy
Where a face, its eyes, nose and mouth are is worked out on the phone. It is saved in the draft only for a face the user changed, and never sent. Memix doesn't know whose face it is. The policy says so (section 1, Faces).

## Left out
- **Makeup** (lipstick, blush, lashes): CapCut has it. It needs a drawn style for each look and skin color; a ticket of its own if users ask.
- **Slimmer body, longer legs:** not a face.
- **Hats and glasses that sit on a face:** stickers with Follow do this in videos.

## Known limits
- A face from the side, behind a hand or very small may not be found. At most the 12 biggest faces.
- A shrunk head pulls a neighbor's head along when they touch.
- White teeth works on teeth that show; braces stay.

## Speed
At 1080 pixels on a desktop core: a shape 2 to 60 ms, Smooth skin 90 to 170 ms.

## Analytics
`tool_use` with editor `photo`, tool `face` and value = the ready-made face (`big_eyes`), `none`, the slider (`jaw`, `smooth`) or `reset`.

## Phone checks (nobody ran it on a phone)
1. A selfie, Face: the tiles fill in with your own face within 2 seconds. Tap Alien, then move Intensity: no lag. **This one first, on both phones.**
2. A group photo: every face gets a line, a tap picks one, and only that one changes.
3. Smooth skin at 100%: no gray or plastic look, on light and on dark skin; the hair, brows and lips stay sharp.
4. Crop, turn and mirror a changed photo, then save it: the file looks like the screen.
5. A photo with no person: the sentence shows, not an error.
