package app.memix.core.data.project

import kotlinx.serialization.json.JsonObject

/**
 * One step of the migration chain: takes project JSON saved at [fromVersion] and returns it in the
 * shape of version [fromVersion] + 1. [ProjectJsonMigrator] writes the new schemaVersion itself.
 */
internal class ProjectMigration(val fromVersion: Int, val migrate: (JsonObject) -> JsonObject)

/**
 * Every change to the saved shape of Project adds one step here and bumps Project.CURRENT_SCHEMA_VERSION
 * (CLAUDE.md rule 6); then open a draft saved before the change to check it. For example, renaming
 * Project.name to title in version 2 would add:
 *
 *     ProjectMigration(fromVersion = 1) { json -> JsonObject(json - "name" + ("title" to json.getValue("name"))) }
 */
internal val projectMigrations: List<ProjectMigration> = listOf(
    // 1 → 2 (P1-02): MediaRef gained durationUs, pixelSize and hasAudio, measured at import. All three are optional
    // with null defaults, so version-1 JSON decodes as it is and the step only moves the version on. Media in a
    // version-1 draft keeps null for them; the editor reads them from the copy when it opens such a draft.
    ProjectMigration(fromVersion = 1) { json -> json },
    // 2 → 3 (P2-01): Layer gained locked, hidden and opacity. Each has a default (unlocked, shown, 1.0) and the
    // codec writes defaults, so version-2 JSON decodes as it is: a layer saved before this step looks the same.
    ProjectMigration(fromVersion = 2) { json -> json },
    // 3 → 4 (P2-12): CanvasBackground gained the "image" subtype. A new subtype leaves every saved "color" and "blur"
    // background as it was, so version-3 JSON decodes as it is and the step only moves the version on.
    ProjectMigration(fromVersion = 3) { json -> json },
    // 4 → 5 (P2-02): PhotoScene gained the nullable "format" (null is plain) and Layer the "bubble_layer" subtype. Version-4 JSON
    // has no "format", which decodes as null, and no bubble, so it decodes as it is and opens plain, looking as saved.
    ProjectMigration(fromVersion = 4) { json -> json },
    // 5 → 6 (P2-11): CaptionStyle gained the nullable "shadow" and "box" (null is off). CaptionStyle is shared, so video and
    // photo drafts both pass here; version-5 JSON has neither field, which decodes as null, so a caption saved before looks
    // as saved and the step only moves the version on.
    ProjectMigration(fromVersion = 5) { json -> json },
    // 6 → 7 (P2-04): ImageLayer gained the nullable "edit" (crop, turn, flip, straighten, adjustments, filter, deep-fry). Version-6
    // JSON has none, which decodes as null (a layer with no edit), so a picture saved before looks as saved.
    ProjectMigration(fromVersion = 6) { json -> json },
    // 7 → 8 (P2-05a): the new layer kind "drawing_layer". A draft saved before has none, so its JSON decodes as it is and the step
    // only moves the version on. The censor half (P2-05b) is committed later and bumps to 9 the same way, so each version names one shape.
    ProjectMigration(fromVersion = 7) { json -> json },
    // 8 → 9 (P2-05b): the new layer kind "censor_layer". A draft saved before has none, so its JSON decodes as it is.
    ProjectMigration(fromVersion = 8) { json -> json },
    // 9 → 10 (P2-07): ImageLayer gained the nullable "cutOut" (mask file, refine strokes, softness). Version-9 JSON has none, which
    // decodes as null (the whole picture), so a draft saved before opens as saved and the step only moves the version on.
    ProjectMigration(fromVersion = 9) { json -> json },
    // 10 → 11 (P3-07): MediaOrigin gained the "my_sound" subtype (a sound from My sounds, with the name it had when it was added). A new
    // subtype leaves every saved origin as it was, so version-10 JSON decodes as it is and the step only moves the version on.
    ProjectMigration(fromVersion = 10) { json -> json },
    // 11 → 12 (P3-08): MediaOrigin gained the "recording" subtype (a voiceover take). Again a new subtype only, so version-11 JSON decodes as it is.
    ProjectMigration(fromVersion = 11) { json -> json },
    // 12 → 13 (P3-09a): AudioClip gained "effects" (fades, pitch, speed and the P3-09b voice, bass, distortion and echo fields), all with
    // defaults that mean off. Version-12 JSON has no "effects", which decodes as the defaults: a sound saved before plays as saved, at
    // speed 1 so its length is unchanged. The step only moves the version on.
    ProjectMigration(fromVersion = 12) { json -> json },
    // 13 → 14 (P4-01a): MediaClip gained "transform" (center, scale, turn), "opacity" (overlay tracks) and "edit" (P4-16's crop, turns and mirrors, inert until then). All have
    // defaults (centered, scale 1, 0°, fully opaque, no edit) and the codec writes defaults, so version-13 JSON decodes as it is; a main clip
    // ignores both, and an overlay track saved before (only the debug hand-check projects had one) draws as a full-canvas Fit overlay.
    ProjectMigration(fromVersion = 13) { json -> json },
    // 14 → 15 (P4-02a): MediaClip, AudioClip, TextItem and StickerItem gained "keyframes" (a list, empty by default). Version-14 JSON has no
    // "keyframes", which decodes as none: an item saved before moves as it did. The step only moves the version on.
    ProjectMigration(fromVersion = 14) { json -> json },
    // 15 → 16 (P4-04): MediaClip gained the nullable "chromaKey" (color, strength, softness; null is off). Version-15 JSON has none, which
    // decodes as null: a clip saved before is unkeyed and looks as saved. The step only moves the version on.
    ProjectMigration(fromVersion = 15) { json -> json },
    // 16 → 17 (P4-03b): MediaClip gained the nullable "mask" (shape, center, size, turn, softness, invert, corner roundness; null is none). Version-16
    // JSON has none, which decodes as null: a clip saved before is unmasked and looks as saved. The step only moves the version on.
    ProjectMigration(fromVersion = 16) { json -> json },
    // 17 → 18 (P4-07): a clip's "edit" now carries a look: its "adjust" (six adjustments) and "filter" are read by both engines. The fields
    // were already part of ImageEdit since P2-04 and nothing wrote them on a clip, so version-17 JSON decodes as it is: a clip saved before is
    // unfiltered and looks as saved. The step only moves the version on; the bump keeps an older build from opening a draft whose look it
    // would draw without (see Project.needsNewerApp).
    ProjectMigration(fromVersion = 17) { json -> json },
    // 18 → 19 (P4-06a): EffectItem is now (effectId, intensity) on an "effect" lane: the video effects. No build before this one could place an effect (only the
    // debug hand-check projects carried one, in a shape that no draft saved), so version-18 JSON has no effect items and decodes as it is. The step only
    // moves the version on; the bump keeps an older build from opening a draft whose effects it would drop on the next save. P4-06b adds no bump:
    // the 30 effect ids are data.
    ProjectMigration(fromVersion = 18) { json -> json },
    // 19 → 20 (P4-08): MediaClip gained the nullable "transitionOut" (id, durationUs; null is a plain cut). Version-19 JSON has none, which decodes as
    // null: a draft saved before has plain cuts and looks as saved. The step only moves the version on; the bump keeps an older build from opening a
    // draft whose transitions it would drop on the next save.
    ProjectMigration(fromVersion = 19) { json -> json },
    // 20 → 21 (P4-09a): MediaClip gained "speed" (1), "speedCurve" (null), "soundMode" (keep), "reversed" (false) and "freeze" (null): the speed tool and the
    // fields P4-09b (curves) and P4-10 (reverse, freeze frame) use, so those two add no bump. Version-20 JSON has none of them, which decodes as the
    // defaults: a draft saved before plays at 1x as saved. The step only moves the version on; the bump keeps an older build from opening a draft whose
    // speed it would drop on the next save.
    ProjectMigration(fromVersion = 20) { json -> json },
    // 21 → 22 (P4-11): TextItem gained "animIn", "animOut", "animLoop" (nullable; null is none) and "loopOffsetUs" (0). Version-21 JSON has none of them, which
    // decodes as unanimated: a caption saved before looks and plays as saved. The step only moves the version on; the bump keeps an older build from opening
    // a draft whose animations it would drop on the next save.
    ProjectMigration(fromVersion = 21) { json -> json },
    // 22 → 23 (P4-12a): StickerItem gained "opacity" (1) and "trimInUs" (0), and MediaRef the nullable "animation" (frame count, loop length). Version-22 JSON has none of
    // them, which decodes as a fully solid sticker at its first frame: a sticker saved before looks as saved (none could be placed in a video before this ticket). The step
    // only moves the version on; the bump keeps an older build from opening a draft whose opacity and loop phase it would drop on the next save.
    ProjectMigration(fromVersion = 22) { json -> json },
    // 23 → 24 (P4-13a): MediaClip gained the nullable "cutOut" (softness, edge size, steady edges, brush strokes, model version; null is none). Version-23 JSON has none, which
    // decodes as null: a clip saved before has its background and looks as saved. The step only moves the version on; the bump keeps an older build from opening a draft whose
    // cut-out settings it would drop on the next save.
    ProjectMigration(fromVersion = 23) { json -> json },
    // 24 → 25 (P4-14): Project gained "beatMarkersUs" (a sorted list of times, empty by default). Version-24 JSON has none, which decodes as no markers: a draft saved
    // before looks and snaps as saved. The step only moves the version on; the bump keeps an older build from opening a draft whose markers it would drop on the next save.
    ProjectMigration(fromVersion = 24) { json -> json },

    // 25 → 26 (L-19): ImageAdjust gained "grade" (tone, tint, vibrance, fade, color mix, curves, wheels), all off by default. Version-25 JSON reads as it is.
    ProjectMigration(fromVersion = 25) { json -> json },

    // 26 → 27 (L-30): EffectItem gained the nullable "spot" (where a Motion effect happens; null is the whole picture). Version-26 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 26) { json -> json },

    // 27 → 28 (L-38): StickerItem gained the nullable "mouth" (the sound a mouth says). Version-27 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 27) { json -> json },

    // 28 → 29 (L-43): MediaClip and StickerItem gained the nullable "animation" (how it arrives, leaves and moves). Version-28 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 28) { json -> json },

    // 29 → 30 (L-44): CaptionStyle gained "align", "letterSpacing", "lineSpacing" and "curve", each with the old look as its default, and the shadow edge "glow". Version-29 JSON reads as it is.
    ProjectMigration(fromVersion = 29) { json -> json },

    // 30 → 31 (L-46): MediaClip gained "censors" (the squares that hide something in its picture). Version-30 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 30) { json -> json },

    // 31 → 32 (L-48): the voice of AudioEffects can be one of twelve more, which an older build can't read. Version-31 JSON reads as it is.
    ProjectMigration(fromVersion = 31) { json -> json },

    // 32 → 33 (L-49): a mask can be one of six more shapes and a clip can play at up to 100x, which an older build can't read or would slow down. Version-32 JSON reads as it is.
    ProjectMigration(fromVersion = 32) { json -> json },

    // 33 → 34 (L-54, L-55): VideoCutOut gained "body" and "keepsBackground", CutOut gained "body" (what is drawn around the person). Version-33 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 33) { json -> json },

    // 34 → 35 (L-53): MediaClip and AudioClip gained the nullable "cleanUp" (less noise, even loudness and what was heard in the file). Version-34 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 34) { json -> json },

    // 35 → 36 (P4-03a): MediaClip gained "blend" (how an overlay mixes with what is beneath it), "normal" by default. Version-35 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 35) { json -> json },

    // 36 → 37 (L-62): ImageEdit gained the nullable "effect" (a video effect on a photo). Version-36 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 36) { json -> json },

    // 37 → 38 (L-58): MediaClip gained the nullable "steady" (played without the camera's shake) and Project "shakes" (the measured shake). Version-37 JSON has neither and reads as it is.
    ProjectMigration(fromVersion = 37) { json -> json },

    // 38 → 39 (L-59): MediaClip gained "smoothSlow" (pictures drawn in between where it plays slowly), off by default. Version-38 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 38) { json -> json },

    // 39 → 40 (L-17, L-60): ImageEdit gained "faces" (the changed faces of a photo, with their lines). Version-39 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 39) { json -> json },

    // 40 → 41 (L-61): MediaClip and AudioClip gained the nullable "keptSound" (only the voice or only the rest plays). Version-40 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 40) { json -> json },

    // 41 → 42 (L-66): ImageEdit gained the nullable "light" (new light on a photo). Version-41 JSON has none and reads as it is.
    ProjectMigration(fromVersion = 41) { json -> json },

    // 42 → 43 (L-68): MediaClip gained the nullable "eyeContact" (the person looks at the camera) and Project "eyes" (the measured eyes). Version-42 JSON has neither and reads as it is.
    ProjectMigration(fromVersion = 42) { json -> json },
)
