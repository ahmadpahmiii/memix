# L-23 to L-28 · Fast memes and templates

Owner, 27 Dec 2026: "i approve that concept, so create it and build it". Research: `docs/ux/research/2026-12-27-how-people-make-memes.md` and `2026-12-27-meme-templates.md`. Copy is in the string resources, in all five languages.

## L-24 · The hit lands on the moment
Changes where a sound lands from the video editor's sheet (P3-05 → Where it lands, P4-14 → Sound + zoom).

- **The hit** is the first moment at half of the sound's own loudest level. It is read from the same loudness data the timeline draws.
- **Landing:** the hit is at the playhead, so the sound starts a little earlier. Zoom starts on the hit, not at the sound's start.
- **Close to the start of the video:** what would start before 0:00 is trimmed off the front of the sound. The user can drag it back out.
- **These land at their start, as before:** a sound longer than 30 s, a sound whose first loud moment comes after 5 s (music with an intro), a sound whose loudness can't be read within 1.5 s, and any sound placed with the playhead at the end of the video.
- **Not changed:** Move here still puts the *start* at the playhead, which is the way to get the old result. A sound chosen with Use in the Sounds tab still plays whole from 0:00. Drafts and undo work as before; the landing is one step.

**Phone check:** put the playhead on a fall, add Deep boom, Drum roll and Record scratch: each hits on the fall without dragging. Then the same with Zoom on.
