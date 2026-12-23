package app.memix.debug

import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.SaveProjectUseCase
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.Layer
import app.memix.core.model.project.PhotoScene
import app.memix.core.model.project.StickerLayer
import app.memix.core.model.project.BoxCorners
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.Canvas
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ChromaKeyCatalog
import app.memix.core.model.project.CanvasRatio
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.CropRect
import app.memix.core.model.project.CutOutCatalog
import app.memix.core.model.project.Stroke
import app.memix.core.model.project.StrokeMode
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.mirroredAcross
import app.memix.core.model.project.turnedRight
import app.memix.core.model.project.MaskCatalog
import app.memix.core.model.project.MaskShape
import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.Easing
import app.memix.core.model.project.FilterRef
import app.memix.core.model.project.ImageAdjust
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ItemLook
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.SpeedPoint
import app.memix.core.model.project.SpeedPreset
import app.memix.core.model.project.SpeedSound
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.Track
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.VideoCutOut
import app.memix.core.model.project.Transform
import app.memix.core.model.project.Transition
import app.memix.core.model.project.VideoTimeline
import kotlin.uuid.Uuid
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Saves one of the editor's hand-check projects as a draft and returns its id, so the app can open it in the editor
 * (`adb shell am start ... --es memix.openEditor <name>`, debug and benchmark builds; steps in
 * docs/qa/phase-1/engineer-hand-checks.md → P1-04). Null for an unknown name or a failed save, both logged under
 * [EditorCheckProjects.TAG].
 */
internal suspend fun openDebugEditorProject(name: String): DebugEditor? = EditorCheckProjects().save(name)

/** The editor to open for a hand-check project: its kind, and whether it is a blank canvas made in memory (`photo-empty`). */
internal class DebugEditor(val projectId: String, val type: ProjectType, val blank: Boolean = false)

/**
 * The projects, all built from the test files pushed into `files/debug-media/` for P1-03 plus `clip-1080p.mp4`.
 * Their media carry no measured lengths, like drafts from before schema 2, so opening them also checks that the
 * editor measures the files itself.
 */
internal class EditorCheckProjects : KoinComponent {
    private val saveProject: SaveProjectUseCase by inject()
    private val logger: Logger by inject()

    suspend fun save(name: String): DebugEditor? {
        if (name == PhotoCheckProjects.EMPTY) return DebugEditor(Uuid.random().toString(), ProjectType.PHOTO, blank = true)
        // The photo scenes' pictures are generated on first use.
        if (name in PhotoCheckProjects.NAMES || name == CANVAS_IMAGE_CHECK || name == GREENSCREEN_MAIN || name == MASK_MAIN || name == TRANSITIONS_PHOTOS || name in FILTER_SCENES) writeDebugPhotos()
        // The green screen scenes' pictures are drawn on first use (ChromaCheckFixture).
        if (name == GREENSCREEN_CHECK || name == GREENSCREEN_MAIN) writeChromaCheckPictures()
        // The mask scenes' grid picture is drawn on first use (MaskCheckFixture).
        if (name == MASK_CHECK || name == MASK_MAIN || name == TRANSITIONS_PHOTOS || name in FILTER_SCENES || name in STICKER_SCENES) writeMaskCheckPicture()
        // The sticker scenes' pictures (animated GIF and WebP, stills) are drawn on first use (StickerCheckFixture).
        if (name in STICKER_SCENES) stickerMedia = StickerFixtureFiles.sceneMedia()
        val project = build(name)
        if (project == null) {
            logger.error(TAG, "Unknown memix.openEditor '$name'. Use ${NAMES.joinToString()}.")
            return null
        }
        return when (val saved = saveProject(project)) {
            is Outcome.Success -> {
                logger.debug(TAG, "openEditor: saved ${project.id}, opening it")
                DebugEditor(project.id, project.type)
            }
            is Outcome.Failure -> {
                logger.error(TAG, "openEditor: saving $name failed with ${saved.error}")
                null
            }
        }
    }

    // Loaded by save() for the sticker scenes.
    private var stickerMedia: StickerSceneMedia? = null

    private fun build(name: String): Project? = PhotoCheckProjects.build(name) ?: when (name) {
        STICKER_CHECK -> stickerMedia?.let(::stickerCheck)
        STICKER_LOOP_CHECK -> stickerMedia?.let(::stickerLoopCheck)
        PHOTO_GIF_CHECK -> stickerMedia?.let(::photoGifCheck)
        EXPORT_CHECK -> ExportCheckProject.build()
        PREVIEW_CHECK -> previewCheck()
        PREVIEW_ERROR -> previewError()
        MISSING_MEDIA -> missingMedia()
        EMPTY -> project(EMPTY, mainClips = emptyList())
        TIMELINE_CHECK -> timelineCheck()
        TIMELINE_TRACKS -> timelineTracks()
        HOUR_LONG -> hourLong()
        SOUND_SYNC -> soundSync()
        TEXT_CHECK -> textCheck()
        TEXT_SHADOW_CHECK -> textShadowCheck()
        CANVAS_CHECK -> canvasCheck()
        CANVAS_IMAGE_CHECK -> canvasImageCheck()
        OVERLAY_CHECK -> overlayCheck()
        OVERLAY_PERF -> overlayPerf()
        KEYFRAME_CHECK -> keyframeCheck()
        GREENSCREEN_CHECK -> greenScreenCheck()
        GREENSCREEN_MAIN -> greenScreenMain()
        MASK_CHECK -> maskCheck()
        MASK_MAIN -> maskMain()
        FILTERS_CHECK -> filtersCheck(withLooks = false)
        FILTERS_MIXED -> filtersCheck(withLooks = true)
        EFFECTS_CHECK -> effectsCheck(EFFECTS_CHECK, emptyList())
        STACK_TWO -> effectsCheck(STACK_TWO, stackedEffects(zoomFirst = true))
        STACK_TWO_REVERSE -> effectsCheck(STACK_TWO_REVERSE, stackedEffects(zoomFirst = false))
        TRANSITIONS_CHECK -> transitionsCheck(TRANSITIONS_CHECK, withSpareMedia = true)
        TRANSITIONS_HOLD -> transitionsCheck(TRANSITIONS_HOLD, withSpareMedia = false)
        TRANSITIONS_PHOTOS -> transitionsPhotos()
        TRANSITIONS_SET -> transitionsSet()
        SPEED_CHECK -> speedCheck()
        REVERSE_CHECK -> reverseCheck()
        REVERSE_PLAIN -> reversePlain()
        REVERSE_LONG -> reverseLong()
        SPEED_PLAIN -> speedPlain()
        SPEED_OVERLAY -> speedOverlay()
        SPEED_CURVE_CHECK -> speedCurveCheck()
        FRAMING_CHECK -> framingCheck()
        TEXT_ANIM_CHECK -> textAnimCheck()
        SHORTCUTS_CHECK -> shortcutsCheck()
        CUTOUT_CHECK -> cutOutCheck(CUTOUT_CHECK, cutOutClip, cutOut = null)
        CUTOUT_DONE -> cutOutCheck(CUTOUT_DONE, cutOutClip, cutOut = VideoCutOut())
        CUTOUT_LEAVES -> cutOutCheck(CUTOUT_LEAVES, cutOutLeavesClip, cutOut = null)
        CUTOUT_EMPTY -> cutOutCheck(CUTOUT_EMPTY, cutOutEmptyClip, cutOut = null)
        CUTOUT_LONG -> project(CUTOUT_LONG, mainClips = listOf(MediaClip("cutout-long-a", startUs = 0, source = reverseLongClip, trimInUs = 0, trimOutUs = 61_000_000)))
        CUTOUT_OVERLAY -> cutOutOverlay()
        CUTOUT_REFINED -> cutOutCheck(CUTOUT_REFINED, cutOutClip, cutOut = refinedCutOut)
        CUTOUT_FRAMED -> cutOutFramed()
        else -> null
    }

    /**
     * The P1-08 sync check: 12 s of photos (silent, so only the sounds are heard) and the 2 kHz test tone, whose sound
     * starts 0.5 s into `sound.m4a`, placed so the tone starts at 1.0 s, 6.0 s, 8.0 s (start trimmed further in) and
     * 11.8 s (runs past the end at 12 s, so the last 0.3 s is washed and silent). The preview logs where each is heard
     * (`MemixPreview`, "Sound onset"); the steps are in engineer-hand-checks.md → P1-08.
     */
    private fun soundSync() = project(
        SOUND_SYNC,
        mainClips = (0 until SOUND_SYNC_PHOTOS).map { index ->
            MediaClip("sync-photo-$index", startUs = index * 3_000_000L, source = photo, trimInUs = 0, trimOutUs = 3_000_000)
        },
        extraTracks = listOf(
            Track(
                "sync-sounds",
                TrackKind.MEME_SOUND,
                listOf(
                    AudioClip("sync-start", startUs = 1_000_000, source = sound, trimInUs = 500_000, trimOutUs = 1_000_000),
                    AudioClip("sync-middle", startUs = 6_000_000, source = sound, trimInUs = 500_000, trimOutUs = 1_000_000),
                    AudioClip("sync-trimmed", startUs = 8_000_000, source = sound, trimInUs = 700_000, trimOutUs = 1_000_000),
                    AudioClip("sync-past-end", startUs = 11_800_000, source = sound, trimInUs = 500_000, trimOutUs = 1_000_000),
                ),
            ),
        ),
    )

    /**
     * The P1-04 frame-rate check: 30 s of a 1080 × 1920, 30 fps video on six tracks. Only the main video and the
     * two sound tracks render in P1; text, sticker and effect tracks are skipped with a log line until their tickets.
     */
    private fun previewCheck() = project(
        PREVIEW_CHECK,
        mainClips = listOf(
            MediaClip("check-1080p-first", startUs = 0, source = clip1080p, trimInUs = 0, trimOutUs = 15_000_000),
            MediaClip("check-1080p-second", startUs = 15_000_000, source = clip1080p, trimInUs = 15_000_000, trimOutUs = 30_000_000),
        ),
        extraTracks = listOf(
            Track(
                "check-sounds",
                TrackKind.MEME_SOUND,
                listOf(3_500_000L, 12_000_000L, 24_000_000L).mapIndexed { index, startUs ->
                    AudioClip("check-beep-$index", startUs, source = sound, trimInUs = 500_000, trimOutUs = 1_000_000)
                },
            ),
            Track(
                "check-audio",
                TrackKind.AUDIO,
                listOf(AudioClip("check-a-audio", startUs = 5_000_000, source = clipA, trimInUs = 2_000_000, trimOutUs = 5_000_000)),
            ),
            Track("check-text", TrackKind.TEXT, listOf(TextItem("check-caption", startUs = 0, durationUs = 5_000_000, "Preview check", CAPTION))),
            Track("check-sticker", TrackKind.STICKER, listOf(StickerItem("check-photo", startUs = 10_000_000, durationUs = 2_000_000, photo))),
            Track(
                "check-effect",
                TrackKind.EFFECT,
                listOf(EffectItem("check-zoom", startUs = 4_000_000, durationUs = 400_000, effectId = "zoom_punch", intensity = 0.7f)),
            ),
        ),
    )

    /**
     * The P1-05 scroll check (spec → QA compares, Measured): 20 main clips (videos of three shapes and a photo, 80 s)
     * and three more lanes: captions, meme sounds (the last one runs 2 s past the end) and the first clip's detached
     * sound, labelled "Original audio".
     */
    private fun timelineCheck(): Project {
        val pattern = listOf(
            Triple(clipA, 0L, 6_000_000L),
            Triple(clipB, 1_000_000L, 4_000_000L),
            Triple(clip1080p, 0L, 5_000_000L),
            Triple(photo, 0L, 2_000_000L),
        )
        var startUs = 0L
        val mainClips = (0 until TIMELINE_CHECK_CLIPS).map { index ->
            val (source, trimInUs, trimOutUs) = pattern[index % pattern.size]
            MediaClip("timeline-clip-$index", startUs, source, trimInUs, trimOutUs, audioDetached = index == 0).also { startUs += it.durationUs }
        }
        val lengthUs = startUs
        val captions = (0 until lengthUs / 10_000_000).map { index ->
            TextItem("timeline-caption-$index", startUs = index * 10_000_000, durationUs = 3_000_000, "Caption ${index + 1}", CAPTION)
        }
        val sounds = (0 until lengthUs / 7_000_000).map { index ->
            AudioClip("timeline-beep-$index", startUs = index * 7_000_000 + 2_000_000, source = sound, trimInUs = 0, trimOutUs = 1_000_000)
        } + AudioClip("timeline-past-end", startUs = lengthUs - 2_000_000, source = clipA, trimInUs = 0, trimOutUs = 4_000_000)
        return project(
            TIMELINE_CHECK,
            mainClips,
            extraTracks = listOf(
                Track("timeline-text", TrackKind.TEXT, captions),
                Track("timeline-sounds", TrackKind.MEME_SOUND, sounds),
                Track("timeline-original", TrackKind.AUDIO, listOf(AudioClip("timeline-original-0", 0, clipA, trimInUs = 0, trimOutUs = 6_000_000))),
            ),
        )
    }

    /**
     * Many tracks (spec P1-05 → QA compares 2): the preview check's six tracks plus an overlay and a second meme-sound
     * lane whose sound runs 3 s past the end, so the lanes scroll on a phone.
     */
    private fun timelineTracks(): Project {
        val base = previewCheck()
        val video = base.video ?: return base
        val extra = listOf(
            Track("tracks-overlay", TrackKind.OVERLAY, listOf(MediaClip("tracks-overlay-b", startUs = 6_000_000, source = clipB, trimInUs = 0, trimOutUs = 2_000_000))),
            Track("tracks-sounds-2", TrackKind.MEME_SOUND, listOf(AudioClip("tracks-past-end", startUs = 28_000_000, source = clipA, trimInUs = 0, trimOutUs = 5_000_000))),
        )
        return base.copy(id = TIMELINE_TRACKS, name = "Editor check: $TIMELINE_TRACKS", video = video.copy(tracks = video.tracks + extra))
    }

    /** An hour of video (spec P1-05 → States, very long project): the 1080p clip's first 30 s, 120 times. */
    private fun hourLong() = project(
        HOUR_LONG,
        mainClips = (0 until HOUR_LONG_CLIPS).map { index ->
            MediaClip("hour-$index", startUs = index * 30_000_000L, source = clip1080p, trimInUs = 0, trimOutUs = 30_000_000)
        },
    )

    /** Two main clips that overlap: a damaged project the engine refuses, so the editor shows "The preview stopped". */
    private fun previewError() = project(
        PREVIEW_ERROR,
        mainClips = listOf(
            MediaClip("error-a", startUs = 0, source = clipA, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("error-b", startUs = 2_000_000, source = clipB, trimInUs = 0, trimOutUs = 3_000_000),
        ),
    )

    /** Clip A, then 3 s from a file that isn't there (plays black, with the one-time message), then clip B. */
    private fun missingMedia() = project(
        MISSING_MEDIA,
        mainClips = listOf(
            MediaClip("missing-a", startUs = 0, source = clipA, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("missing-gone", startUs = 3_000_000, source = missingFile, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("missing-b", startUs = 6_000_000, source = clipB, trimInUs = 0, trimOutUs = 3_000_000),
        ),
    )

    /**
     * The P1-10 Done when (spec P1-10 → QA compares → Measured): 9 s of clip A, clip B and the photo, with six captions
     * covering every font, Devanagari, accented Latin and emoji, outline on and off, scale 50%, 100% and 250%, rotation
     * −15°, 0° and 30°, one partly off the frame and two overlapping (on two lanes, the lower drawn on top). Pause at
     * 1.0 s, 4.0 s and 7.0 s and compare with the exported frames.
     */
    private fun textCheck(): Project {
        val clips = listOf(
            MediaClip("text-clip-a", 0, clipA, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("text-clip-b", 3_000_000, clipB, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("text-photo", 6_000_000, photo, trimInUs = 0, trimOutUs = 3_000_000),
        )
        fun caption(id: String, startS: Int, endS: Int, text: String, style: CaptionStyle, transform: Transform) =
            TextItem(id, startS * 1_000_000L, (endS - startS) * 1_000_000L, text, style, transform)
        val yellow = ArgbColor(0xFFFFD60A)
        val white = ArgbColor(0xFFFFFFFF)
        val classic = caption("text-classic", 0, 9, "जब BUILD PASS हो 😂", CAPTION, Transform(0.5f, 0.2f))
        val modern = caption("text-modern", 0, 4, "Ação rápida, ¿sí? ¡Ñandú!", CaptionStyle("poppins", yellow, null), Transform(0.5f, 0.45f, scale = 0.5f, rotationDegrees = -15f))
        val serif = caption("text-serif", 5, 9, "THE END", CaptionStyle("rozha", white, null), Transform(0.5f, 0.45f))
        val handwritten = caption("text-handwritten", 0, 5, "me: हाँ, sure", CaptionStyle("kalam", ArgbColor(0xFF64D2FF), BLACK), Transform(0.5f, 0.75f))
        // Over THE END on the frame, on a lane below it, so it's drawn on top.
        val over = caption("text-over", 6, 9, "OVERLAP", CaptionStyle("anton", ArgbColor(0xFFFF3B30), BLACK), Transform(0.55f, 0.47f))
        // Partly off the frame's right edge: clipped there.
        val bubbly = caption("text-bubbly", 3, 9, "BUBBLY\nTWO LINES", CaptionStyle("baloo2", white, ArgbColor(0xFFAF52DE)), Transform(0.85f, 0.7f, scale = 2.5f, rotationDegrees = 30f))
        return project(
            TEXT_CHECK,
            clips,
            extraTracks = listOf(
                Track("text-lane-1", TrackKind.TEXT, listOf(classic)),
                Track("text-lane-2", TrackKind.TEXT, listOf(modern, serif)),
                Track("text-lane-3", TrackKind.TEXT, listOf(handwritten, over)),
                Track("text-lane-4", TrackKind.TEXT, listOf(bubbly)),
            ),
        )
    }

    /**
     * The P2-11 Done when (spec P2-11 → QA compares → Measured): `text-check`'s three clips with the seven captions of
     * `photo-text-shadow-box` on their own lanes for all 9 s, in shadow, box and both. Pause at 1.0 s, compare with the
     * exported frame (and the photo editor's render of the same captions).
     */
    private fun textShadowCheck(): Project {
        val clips = listOf(
            MediaClip("sb-clip-a", 0, clipA, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("sb-clip-b", 3_000_000, clipB, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("sb-photo", 6_000_000, photo, trimInUs = 0, trimOutUs = 3_000_000),
        )
        val lanes = ShadowBoxCheckCaptions.all.mapIndexed { index, caption ->
            Track("sb-lane-${index + 1}", TrackKind.TEXT, listOf(TextItem(caption.id, 0, 9_000_000, caption.text, caption.style, caption.transform)))
        }
        return project(TEXT_SHADOW_CHECK, clips, extraTracks = lanes)
    }

    /**
     * The P1-11 checks (spec P1-11 → QA compares, request 10): a 16:9 video, a 9:16 video and a 4:3 photo, Fit on black,
     * with four captions on their own lanes for all 9 s: a large two-line one near the top at 200% (pulled in by 16:9),
     * one turned 30° near the right edge, one half off the left edge on purpose (never moved) and one in the middle.
     */
    private fun canvasCheck(): Project {
        val clips = listOf(
            MediaClip("canvas-wide", 0, clipA, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("canvas-tall", 3_000_000, clipB, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("canvas-photo", 6_000_000, photo4x3, trimInUs = 0, trimOutUs = 3_000_000),
        )
        fun caption(id: String, text: String, transform: Transform) = TextItem(id, 0, 9_000_000, text, CAPTION, transform)
        val captions = listOf(
            caption("canvas-top", "BUILD\nPASSED", Transform(0.5f, 0.18f, scale = 2f)),
            caption("canvas-turned", "TURNED", Transform(0.8f, 0.5f, rotationDegrees = 30f)),
            caption("canvas-off", "OFF THE EDGE", Transform(0f, 0.62f)),
            caption("canvas-middle", "MIDDLE", Transform(0.5f, 0.5f)),
        )
        return project(CANVAS_CHECK, clips, extraTracks = captions.mapIndexed { index, item -> Track("canvas-lane-${index + 1}", TrackKind.TEXT, listOf(item)) })
    }

    /**
     * The P2-12 check: `canvas-check`'s three clips (16:9 video, 9:16 video, 4:3 photo, all Fit) on a 9:16 canvas over the
     * patterned background picture, no captions, so the bars show the picture and a shift of it would show: compare the
     * preview with the export (spec P2-12 → QA compares 3). Remove the picture in the Canvas panel for the black baseline.
     */
    private fun canvasImageCheck(): Project {
        val clips = listOf(
            MediaClip("canvas-wide", 0, clipA, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("canvas-tall", 3_000_000, clipB, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("canvas-photo", 6_000_000, photo4x3, trimInUs = 0, trimOutUs = 3_000_000),
        )
        val withPicture = project(CANVAS_IMAGE_CHECK, clips)
        return withPicture.copy(canvas = withPicture.canvas.copy(background = CanvasBackground.Image(PhotoCheckProjects.backgroundMedia(missing = false))))
    }

    /**
     * The P4-01a overlay check: 10 s of the 1080p clip with five overlays on five layers (bottom to top: a wide video, a tall video
     * turned 12°, a square photo turned −10° at 60%, a 4:3 photo, and the 1080p clip small in the corner), each at its own place,
     * size, opacity and time. The media carry their measured sizes and lengths, so the export hook sees them without the editor
     * having opened the draft. `docs/qa/references/P4-01-overlays/` is this layout drawn from the planner's own numbers.
     */
    /**
     * The P4-02 motion check: the 10 s 1080p clip (silent), a grid picture overlay that moves, scales, turns and fades from 1 s to 4 s
     * (smooth), a caption that pops from 50% to 100% in 1 s, and a 1 kHz tone whose volume ramps 0 to 100% over 2 s, holds, then dips to
     * 25% (linear). Steps and the preview-versus-export comparison: docs/qa/phase-4/engineer-hand-checks.md → P4-02a.
     */
    private fun keyframeCheck(): Project {
        val overlay = MediaClip(
            "keyframe-overlay", startUs = 1_000_000, source = gridMeasured, trimInUs = 0, trimOutUs = 6_000_000, volume = 0f,
            keyframes = listOf(
                Keyframe(0, ItemLook(0.2f, 0.2f, 0.4f, 0f, 1f)),
                Keyframe(3_000_000, ItemLook(0.8f, 0.8f, 0.8f, 180f, 0.3f)),
            ),
        )
        val caption = TextItem(
            "keyframe-caption", startUs = 5_000_000, durationUs = 4_000_000, text = "POP", style = CAPTION, transform = Transform(0.5f, 0.2f),
            keyframes = listOf(Keyframe(0, ItemLook(0.5f, 0.2f, 0.5f)), Keyframe(1_000_000, ItemLook(0.5f, 0.2f, 1f))),
        )
        val toneClip = AudioClip(
            "keyframe-tone", startUs = 0, source = toneMeasured, trimInUs = 0, trimOutUs = 10_000_000,
            keyframes = listOf(
                Keyframe(0, ItemLook(volume = 0f), Easing.LINEAR),
                Keyframe(2_000_000, ItemLook(volume = 1f), Easing.LINEAR),
                Keyframe(6_000_000, ItemLook(volume = 1f), Easing.LINEAR),
                Keyframe(8_000_000, ItemLook(volume = 0.25f), Easing.LINEAR),
            ),
        )
        return project(
            KEYFRAME_CHECK,
            // Silent, so only the tone is heard.
            listOf(MediaClip("keyframe-main", 0, clip1080pMeasured, trimInUs = 0, trimOutUs = 10_000_000, volume = 0f)),
            listOf(
                Track("keyframe-overlay-layer", TrackKind.OVERLAY, listOf(overlay)),
                Track("keyframe-text", TrackKind.TEXT, listOf(caption)),
                Track("keyframe-sounds", TrackKind.AUDIO, listOf(toneClip)),
            ),
        )
    }

    /**
     * The P4-04 green screen check: the 10 s 1080p clip with three `chroma-check` pictures over it (spec docs/ux/specs/P4-04-green-screen.md →
     * Requests 7): the green one and the off-green one (`#6BB536`, for the eyedropper) not keyed yet, the blue one keyed with the Blue
     * preset. Steps: docs/qa/phase-4/engineer-hand-checks.md → P4-04. To check a video instead of a picture, make
     * `chroma-check.mp4` from the picture with the ffmpeg command there and swap the media in.
     */
    private fun greenScreenCheck(): Project {
        fun layer(name: String, source: MediaRef, centerY: Float, key: ChromaKey?) = Track(
            "gs-$name-layer",
            TrackKind.OVERLAY,
            listOf(MediaClip("gs-$name", 1_000_000, source, trimInUs = 0, trimOutUs = 8_000_000, volume = 0f, transform = Transform(0.5f, centerY, 0.9f, 0f), chromaKey = key)),
        )
        val layers = listOf(
            layer("green", chromaGreen, 0.2f, key = null),
            layer("blue", chromaBlue, 0.5f, key = ChromaKeyCatalog.keyOf(ChromaKeyCatalog.BLUE_ARGB, ChromaKeyCatalog.DEFAULT_STRENGTH, ChromaKeyCatalog.DEFAULT_SOFTNESS)),
            layer("off-green", chromaOffGreen, 0.8f, key = null),
        )
        return project(GREENSCREEN_CHECK, listOf(MediaClip("gs-main", 0, clip1080pMeasured, trimInUs = 0, trimOutUs = 10_000_000, volume = 0f)), layers)
    }

    /** The P4-04 main-clip check: the green picture as the main clip (3 s) over the canvas Image background of P2-12. */
    private fun greenScreenMain(): Project {
        val base = project(GREENSCREEN_MAIN, listOf(MediaClip("gs-main-picture", 0, chromaGreen, trimInUs = 0, trimOutUs = 3_000_000)))
        return base.copy(canvas = base.canvas.copy(background = CanvasBackground.Image(PhotoCheckProjects.backgroundMedia(missing = false))))
    }

    /**
     * The P4-03b mask check (spec docs/ux/specs/P4-03b-shape-masks-and-blend.md → Requests 6; the blend half waits for P4-03a): the 10 s
     * 1080p clip with four `mask-grid` overlays at the corners, each masked with one shape at its defaults (a Rectangle with 50% rounded corners,
     * a Circle with 50% edge softness, a Linear turned 30 degrees and inverted, a Mirror turned 45 degrees with 25% edge softness), and a fifth, unmasked
     * one in the middle to pick shapes on by hand. Steps: docs/qa/phase-4/engineer-hand-checks.md → P4-03b.
     */
    private fun maskCheck(): Project {
        fun layer(name: String, centerX: Float, centerY: Float, mask: ClipMask?) = Track(
            "mask-$name-layer",
            TrackKind.OVERLAY,
            listOf(MediaClip("mask-$name", 1_000_000, maskGrid, trimInUs = 0, trimOutUs = 8_000_000, volume = 0f, transform = Transform(centerX, centerY, 0.4f, 0f), mask = mask)),
        )
        val layers = listOf(
            layer("rect", 0.27f, 0.2f, MaskCatalog.starting(MaskShape.RECTANGLE).copy(cornerRoundness = 0.5f)),
            layer("circle", 0.73f, 0.2f, MaskCatalog.starting(MaskShape.CIRCLE, softness = 0.5f)),
            layer("linear", 0.27f, 0.8f, MaskCatalog.starting(MaskShape.LINEAR, invert = true).copy(rotationDegrees = 30f)),
            layer("mirror", 0.73f, 0.8f, MaskCatalog.starting(MaskShape.MIRROR, softness = 0.25f).copy(rotationDegrees = 45f)),
            layer("free", 0.5f, 0.5f, null),
        )
        return project(MASK_CHECK, listOf(MediaClip("mask-main", 0, clip1080pMeasured, trimInUs = 0, trimOutUs = 10_000_000, volume = 0f)), layers)
    }

    /**
     * The P4-07 filters check (spec docs/ux/specs/P4-07-video-filters-addendum.md; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-07): three
     * main clips (the 1080p video, the grid picture, the patterned 3:2 picture) and one overlay video over them, none with a look, to open Filters from the
     * main bar (every main clip) and from each clip's bar (that clip). With [withLooks] (`filters-mixed`) the clips already differ: the video has
     * Cinema at 80% and a vignette, the photo has Mono, the grid none, and the overlay has Vivid, so the mixed state shows at once.
     */
    /**
     * The P4-06a effects scene (spec docs/ux/specs/P4-06-video-effects.md → QA compares): the 4 s, 9:16, 1080 x 1920 `effects-check.mp4` (a 12 x 12 lettered grid
     * over colour bars with a white square that moves; the ffmpeg command is in engineer-hand-checks.md → P4-06a), the caption "CHECK" and a sticker (the sticker lane
     * draws from P4-12, so it only shows on its lane), plus [effects]. `stack-two` has a zoom punch on lane 1 and a Deep-fry on lane 2 over the same second, `stack-two-reverse`
     * the other way round: lane order is application order, so the two frames differ.
     */
    private fun effectsCheck(id: String, effects: List<Track>): Project = project(
        id,
        mainClips = listOf(MediaClip("fx-main", startUs = 0, source = effectsClip, trimInUs = 0, trimOutUs = 4_000_000)),
        extraTracks = listOf(
            Track("fx-text", TrackKind.TEXT, listOf(TextItem("fx-caption", startUs = 0, durationUs = 4_000_000, "CHECK", CAPTION, Transform(centerX = 0.5f, centerY = 0.25f)))),
            Track("fx-sticker", TrackKind.STICKER, listOf(StickerItem("fx-sticker-item", startUs = 500_000, durationUs = 2_000_000, photoMeasured, Transform(centerX = 0.5f, centerY = 0.5f, scale = 0.5f)))),
        ) + effects,
    )

    /**
     * The P4-12a stickers scene (spec docs/ux/specs/P4-12-stickers-in-video.md → QA compares; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-12a): the 8 s grid picture with
     * four moving stickers over the same seconds on four lanes (the spinning star as a GIF and as a WebP, the bouncing ball, the pulsing heart: the most the editor allows at once, so
     * adding a fifth from the sheet shows the refusal), two stills (a skull, a crown with half its opacity), and one moving sticker later on a lane of its own. No sound.
     */
    private fun stickerCheck(media: StickerSceneMedia): Project {
        fun item(id: String, startUs: Long, durationUs: Long, source: MediaRef, centerX: Float, centerY: Float, scale: Float = 1f, opacity: Float = 1f) =
            StickerItem(id, startUs, durationUs, source, Transform(centerX, centerY, scale), opacity = opacity)
        return project(
            STICKER_CHECK,
            mainClips = listOf(MediaClip("stk-main", startUs = 0, source = maskGrid, trimInUs = 0, trimOutUs = 8_000_000)),
            extraTracks = listOf(
                Track("stk-lane-1", TrackKind.STICKER, listOf(item("stk-star-gif", 1_000_000, 4_800_000, media.starGif, 0.3f, 0.3f), item("stk-heart-late", 6_000_000, 2_000_000, media.heartGif, 0.5f, 0.5f))),
                Track("stk-lane-2", TrackKind.STICKER, listOf(item("stk-ball-gif", 1_000_000, 4_000_000, media.ballGif, 0.7f, 0.3f))),
                Track("stk-lane-3", TrackKind.STICKER, listOf(item("stk-heart-gif", 1_000_000, 5_000_000, media.heartGif, 0.3f, 0.7f))),
                Track("stk-lane-4", TrackKind.STICKER, listOf(item("stk-star-webp", 1_000_000, 4_800_000, media.starWebp, 0.7f, 0.7f))),
                Track("stk-lane-5", TrackKind.STICKER, listOf(item("stk-skull", 0, 8_000_000, media.skull, 0.5f, 0.5f, scale = 0.6f), item("stk-crown", 2_000_000, 3_000_000, media.crown, 0.5f, 0.2f, opacity = 0.5f))),
            ),
        )
    }

    /**
     * The P4-12b photo GIF scene `photo-gif-check` (spec docs/ux/specs/P4-12-stickers-in-video.md → Measured: Photo GIF export): a 4:5 canvas with the grid picture, the numbered
     * `sticker-loop-check` (12 frames of 100 ms, 1.2 s loop) at scale 2 in the middle, the bouncing ball and the pulsing heart (other loops, so the GIF is the longest of them), a
     * still skull, and a caption. Open it in the photo editor (Pause / Play), export JPG, PNG and GIF, and compare frame 0 of the GIF with the PNG.
     */
    private fun photoGifCheck(media: StickerSceneMedia): Project {
        fun sticker(id: String, source: MediaRef, centerX: Float, centerY: Float, scale: Float) = StickerLayer(id, source, Transform(centerX, centerY, scale))
        val layers = listOf<Layer>(
            ImageLayer("gif-photo", maskGrid, Transform()),
            sticker("gif-loop", media.loop, 0.5f, 0.45f, 2f),
            sticker("gif-ball", media.ballGif, 0.25f, 0.8f, 1f),
            sticker("gif-heart", media.heartGif, 0.75f, 0.8f, 1f),
            sticker("gif-skull", media.skull, 0.85f, 0.12f, 0.5f),
        )
        return Project(
            id = PHOTO_GIF_CHECK,
            type = ProjectType.PHOTO,
            name = "Editor check: $PHOTO_GIF_CHECK",
            canvas = Canvas(CanvasRatio.RATIO_4_5, 1080, 1350, CanvasBackground.Solid(ArgbColor(0xFF000000))),
            photo = PhotoScene(layers),
            createdAtEpochUs = 1_793_102_400_000_000L,
            updatedAtEpochUs = 1_793_102_400_000_000L,
        )
    }

    /**
     * The P4-12a sync scene (spec → Measured): the 6 s grid picture and the numbered sticker `sticker-loop-check` (12 frames of 100 ms, the number burned in) placed at 0.5 s for
     * 4.8 s (four loops). The frame shown at timeline time t is the number floor(((t - 0.5) mod 1.2) / 0.1), in the paused, stepped preview and in the export.
     */
    private fun stickerLoopCheck(media: StickerSceneMedia): Project = project(
        STICKER_LOOP_CHECK,
        mainClips = listOf(MediaClip("loop-main", startUs = 0, source = maskGrid, trimInUs = 0, trimOutUs = 6_000_000)),
        extraTracks = listOf(Track("loop-lane", TrackKind.STICKER, listOf(StickerItem("loop-sticker", 500_000, 4_800_000, media.loop, Transform(0.5f, 0.5f, 2f))))),
    )

    /**
     * The P4-08 transition scenes (spec docs/ux/specs/P4-08-transitions.md → QA compares; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-08): two 3 s
     * clips with a cut at 3.0 s, A with a 440 Hz tone over the lettered grid, B with an 880 Hz tone over colour bars (the 6 s `transition-a.mp4` and
     * `transition-b.mp4`; the ffmpeg commands are in the hand checks), and a meme sound across the cut. `transitions-check` trims both from 1.5 s, so each has real
     * footage on both sides of the cut (spare media); `transitions-hold` plays each from its start to its end of a 3 s file, so the edge frames are held.
     * No transition is set: the checker taps one.
     */
    private fun transitionsCheck(id: String, withSpareMedia: Boolean): Project {
        val inUs = if (withSpareMedia) 1_500_000L else 0L
        val a = if (withSpareMedia) transitionA else transitionA.copy(durationUs = 3_000_000)
        val b = if (withSpareMedia) transitionB else transitionB.copy(durationUs = 3_000_000)
        return project(
            id,
            mainClips = listOf(
                MediaClip("tr-a", startUs = 0, source = a, trimInUs = inUs, trimOutUs = inUs + 3_000_000),
                MediaClip("tr-b", startUs = 3_000_000, source = b, trimInUs = inUs, trimOutUs = inUs + 3_000_000),
            ),
            extraTracks = listOf(Track("tr-sounds", TrackKind.MEME_SOUND, listOf(AudioClip("tr-beep", startUs = 3_500_000, source = sound, trimInUs = 500_000, trimOutUs = 1_000_000)))),
        )
    }

    // Two stills (the 12 x 12 grid and the patterned 3:2 picture), 3 s each: the photo-to-photo case, where each side of the cut is the same picture.
    private fun transitionsPhotos(): Project = project(
        TRANSITIONS_PHOTOS,
        mainClips = listOf(
            MediaClip("tr-photo-a", startUs = 0, source = maskGrid, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("tr-photo-b", startUs = 3_000_000, source = photo4x3Measured, trimInUs = 0, trimOutUs = 3_000_000),
        ),
    )

    // Three clips with two transitions already set, so the cut cues show at once: Dissolve 0.5 s after the first, Push left 1 s after the second; the
    // middle clip is 1.2 s long, so a trim under 1 s shortens a transition (the toast) and one more removes it.
    private fun transitionsSet(): Project = project(
        TRANSITIONS_SET,
        mainClips = listOf(
            MediaClip("tr-set-a", startUs = 0, source = transitionA, trimInUs = 1_500_000, trimOutUs = 4_500_000, transitionOut = Transition("dissolve", 500_000)),
            MediaClip("tr-set-b", startUs = 3_000_000, source = transitionB, trimInUs = 1_500_000, trimOutUs = 2_700_000, transitionOut = Transition("push_left", 1_000_000)),
            MediaClip("tr-set-c", startUs = 4_200_000, source = transitionA, trimInUs = 0, trimOutUs = 3_000_000),
        ),
    )

    /**
     * The P4-09a speed scenes (spec docs/ux/specs/P4-09-speed.md → QA compares; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-09a), all from the 10 s, 1080 x 1920
     * `speed-check.mp4` (a burned-in source time to the centisecond over a lettered grid, a 1 kHz tone whose level steps every second;
     * `docs/qa/references/P4-09-speed/make-speed-check.sh` makes it). `speed-check` has three clips: seconds 0 to 2 at 0.25x (8 s), 2 to 6 at 2x (2 s) and 6 to 10 at 4x with
     * Mute (1 s), so one export reads all three speeds and Mute; the main clips ripple, so the sounds that sit on the timeline keep their times.
     */
    private fun speedCheck(): Project = project(
        SPEED_CHECK,
        mainClips = listOf(
            MediaClip("speed-a", startUs = 0, source = speedClip, trimInUs = 0, trimOutUs = 2_000_000, speed = 0.25f),
            MediaClip("speed-b", startUs = 8_000_000, source = speedClip, trimInUs = 2_000_000, trimOutUs = 6_000_000, speed = 2f),
            MediaClip("speed-c", startUs = 10_000_000, source = speedClip, trimInUs = 6_000_000, trimOutUs = 10_000_000, speed = 4f, soundMode = SpeedSound.MUTE),
        ),
        extraTracks = listOf(Track("speed-sounds", TrackKind.MEME_SOUND, listOf(AudioClip("speed-beep", startUs = 8_500_000, source = sound, trimInUs = 500_000, trimOutUs = 1_000_000)))),
    )

    /**
     * The P4-10 reverse scenes (spec docs/ux/specs/P4-10-reverse-and-freeze.md → QA compares, Measured; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-10), from the 10 s
     * `reverse-check.mp4` (the source time burned in as seconds and frame number, a sine sweep falling in pitch; `docs/qa/references/P4-10-reverse-freeze/make-reverse-check.sh`).
     * `reverse-check` has the whole clip reversed, so the first play shows the "Reversing" wait and then the burned-in time falling one frame per frame; `reverse-plain` has it at
     * 1x in two clips (0 to 6 s, 6 to 10 s) for the Reverse switch, Split and Freeze frame by hand; `reverse-long` is a 61 s file for the 60 s limit.
     */
    private fun reverseCheck(): Project = project(
        REVERSE_CHECK,
        mainClips = listOf(MediaClip("reverse-a", startUs = 0, source = reverseClip, trimInUs = 0, trimOutUs = 10_000_000, reversed = true)),
    )

    private fun reversePlain(): Project = project(
        REVERSE_PLAIN,
        mainClips = listOf(
            MediaClip("reverse-p1", startUs = 0, source = reverseClip, trimInUs = 0, trimOutUs = 6_000_000),
            MediaClip("reverse-p2", startUs = 6_000_000, source = reverseClip, trimInUs = 6_000_000, trimOutUs = 10_000_000),
        ),
    )

    private fun reverseLong(): Project = project(REVERSE_LONG, mainClips = listOf(MediaClip("reverse-l", startUs = 0, source = reverseLongClip, trimInUs = 0, trimOutUs = 61_000_000)))

    /**
     * The P4-16 framing scene (spec docs/ux/specs/P4-16-clip-crop-rotate-flip-fit.md → Reference renders; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-16), from the 4 s,
     * 1920 x 1080 `framing-check.mp4` (a 12 x 12 grid of cells, each with its column letter and row number, an orange triangle top-left, a blue circle bottom-right;
     * `docs/qa/references/P4-16-framing/make-framing-check.sh`) in a 9:16 canvas. Eight 2 s clips, one reference scene each, compared 1.0 s into each (1.0, 3.0, 5.0 s and so on):
     * identity Fit, identity Fill, a square crop on the right (Fit), one turn right (Fit), mirrored left to right (Fit), crop, turn and mirror (Fill), 150% at (0.3, 0.7) turned 15
     * degrees (Fit), and a Fit clip under an overlay at 50% cropped to a square and mirrored. The first two are also the `mixed-fit-fill` check: one clip's setting never touches the other.
     */
    private fun framingCheck(): Project {
        fun scene(id: String, index: Int, fit: FrameFit = FrameFit.FIT, edit: ImageEdit? = null, transform: Transform = Transform()) =
            MediaClip(id, startUs = index * FRAMING_SCENE_US, source = framingClip, trimInUs = 0, trimOutUs = FRAMING_SCENE_US, fit = fit, edit = edit, transform = transform)
        val clips = listOf(
            scene("fc-identity-fit", 0),
            scene("fc-identity-fill", 1, fit = FrameFit.FILL),
            scene("fc-crop-square-right", 2, edit = ImageEdit(crop = squareOnTheRight)),
            scene("fc-rotate-right", 3, edit = ImageEdit(quarterTurns = 1)),
            scene("fc-flip-h", 4, edit = ImageEdit(flipH = true)),
            scene("fc-all-three", 5, fit = FrameFit.FILL, edit = ImageEdit(quarterTurns = 1, flipH = true, crop = squareOnTheRight.turnedRight().mirroredAcross())),
            scene("fc-framing", 6, transform = Transform(centerX = 0.3f, centerY = 0.7f, scale = 1.5f, rotationDegrees = 15f)),
            scene("fc-overlay-base", 7),
        )
        val overlay = MediaClip(
            "fc-overlay", startUs = 7 * FRAMING_SCENE_US, source = framingClip, trimInUs = 0, trimOutUs = FRAMING_SCENE_US,
            transform = Transform(0.5f, 0.5f, 0.5f, 0f), edit = ImageEdit(flipH = true, crop = squareOnTheRight.mirroredAcross()),
        )
        return project(FRAMING_CHECK, clips, extraTracks = listOf(Track("fc-overlay-layer", TrackKind.OVERLAY, listOf(overlay))))
    }

    /**
     * The P4-11 scene (spec docs/ux/specs/P4-11-text-animations-and-looks.md → QA compares; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-11): the lettered grid picture held for 4 s in a 9:16
     * canvas with six captions on six lanes, each already animated so one play shows several kinds at once: Latin, accented Latin, Devanagari (the cluster check) and an emoji, a two-line one, and a boxed one.
     * Each lasts the whole 4 s, so the QA pauses or steps to any instant. To measure one animation by hand, Clear a caption and set the one under test in the Animate panel.
     */
    private fun textAnimCheck(): Project {
        val white = ArgbColor(0xFFFFFFFF)
        val yellow = ArgbColor(0xFFFFD60A)
        fun caption(id: String, text: String, y: Float, style: CaptionStyle, animIn: TextAnim?, animOut: TextAnim?, animLoop: TextAnim?) =
            TextItem(id, startUs = 0, durationUs = 4_000_000, text = text, style = style, transform = Transform(0.5f, y), animIn = animIn, animOut = animOut, animLoop = animLoop)
        val typeLength = 40_000L
        val items = listOf(
            caption("ta-latin", "BUILD PASSED", 0.12f, CAPTION, TextAnim("in_pop", 500_000), TextAnim("out_fade", 500_000), TextAnim("loop_pulse", 1_000_000)),
            caption("ta-accented", "Ação rápida, ¿sí? ¡Ñandú!", 0.27f, CaptionStyle("poppins", yellow, null), TextAnim("in_typewriter", 25 * typeLength), TextAnim("out_erase", 25 * typeLength), null),
            caption("ta-devanagari", "जब BUILD PASS हो", 0.42f, CAPTION, TextAnim("in_typewriter", 16 * typeLength), TextAnim("out_erase", 16 * typeLength), null),
            caption("ta-emoji", "Ship it 🚀🔥", 0.57f, CaptionStyle("baloo2", white, BLACK), TextAnim("in_drop", 500_000), TextAnim("out_shrink", 500_000), TextAnim("loop_bounce", 1_000_000)),
            caption("ta-two-line", "Slide up\nand away", 0.72f, CAPTION, TextAnim("in_slide_up", 500_000), TextAnim("out_slide_down", 500_000), TextAnim("loop_float", 1_000_000)),
            caption("ta-boxed", "BOXED CAPTION", 0.88f, CaptionStyle("poppins", BLACK, null, box = CaptionBox(yellow, BoxCorners.ROUNDED)), TextAnim("in_slide_left", 500_000), TextAnim("out_fall", 500_000), TextAnim("loop_wobble", 1_000_000)),
        )
        return project(
            TEXT_ANIM_CHECK,
            mainClips = listOf(MediaClip("ta-grid", startUs = 0, source = gridMeasured, trimInUs = 0, trimOutUs = 4_000_000, fit = FrameFit.FILL)),
            extraTracks = items.mapIndexed { index, item -> Track("ta-lane-${index + 1}", TrackKind.TEXT, listOf(item)) },
        )
    }

    /**
     * The P4-14 scene (spec docs/ux/specs/P4-14-meme-shortcuts.md → QA compares; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-14): a 12 s clip with a 120 BPM click
     * track (a beat every 0.5 s with the beat number burned in; the ffmpeg command is in the hand checks), then a 3 s clip and a photo (so Top & bottom has three clips to
     * span), and three effects over 6.0 to 7.0 s on three lanes, so a Sound + zoom landing at 6.5 s shows the refusal. The first marker pair is not pre-placed: tap them in.
     */
    private fun shortcutsCheck(): Project {
        fun effect(id: String, effectId: String) = Track("sc-$id", TrackKind.EFFECT, listOf(EffectItem(id, startUs = 6_000_000, durationUs = 1_000_000, effectId = effectId, intensity = 0.5f)))
        return project(
            SHORTCUTS_CHECK,
            mainClips = listOf(
                MediaClip("sc-click", startUs = 0, source = shortcutsClip, trimInUs = 0, trimOutUs = 12_000_000),
                MediaClip("sc-short", startUs = 12_000_000, source = maskGrid, trimInUs = 0, trimOutUs = 3_000_000),
                MediaClip("sc-photo", startUs = 15_000_000, source = photoMeasured, trimInUs = 0, trimOutUs = 3_000_000),
            ),
            extraTracks = listOf(effect("sc-fx-1", "mono"), effect("sc-fx-2", "film_grain"), effect("sc-fx-3", "shake")),
        )
    }

    // The whole clip at 1x: the checker sets the speed by hand (tiles, slider, Sound), exports, and compares the length and the tone.
    /**
     * The P4-13a scenes (spec docs/ux/specs/P4-13-video-background-removal.md → QA compares; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-13a), from the clips
     * `docs/qa/references/P4-13-cutout-video/make-cutout-check.sh` makes (a person on a flat green wall; push them to `files/debug-media/`, or film a real one as `cutout-check.mp4`):
     * `cutout-check` is the whole clip with no cut-out (tap Remove BG), `cutout-done` the same with the setting already in the draft and no cache (the cache-lost path: it starts
     * by itself, with its toast, and Export waits), `cutout-leaves` has the person walk out at 4 s, `cutout-empty` has nobody, `cutout-long` is the 61 s clip (the over-60-seconds
     * toast), `cutout-overlay` has the person clip as a full-frame overlay over the 1080p clip (the base shows through the cut).
     */
    private fun cutOutCheck(id: String, source: MediaRef, cutOut: VideoCutOut?): Project =
        project(id, mainClips = listOf(MediaClip("$id-a", startUs = 0, source = source, trimInUs = 0, trimOutUs = source.durationUs ?: 10_000_000L, cutOut = cutOut)))

    private fun cutOutOverlay(): Project {
        val layer = overlayLayer("cutout", cutOutClip, startUs = 0, lengthUs = 10_000_000, Transform(0.5f, 0.5f, 1f, 0f), opacity = 1f)
        return project(CUTOUT_OVERLAY, listOf(MediaClip("cutout-base", 0, clip1080pMeasured, trimInUs = 0, trimOutUs = 10_000_000)), listOf(layer))
    }

    /**
     * The P4-13b scenes (steps in docs/qa/phase-4/engineer-hand-checks.md → P4-13b), from the same `cutout-check.mp4`: `cutout-refined` has the setting in the draft with no cache (the cache is
     * made on open) and every refine at its far end (Edge softness 0, Edge size +3, Steady edges 100%) with an Erase and a Restore stroke, so one export reads all four parts of the refine;
     * `cutout-framed` is a clip turned a quarter and cropped, so a stroke painted on the stage has to land in the file's own picture through the turn and the crop.
     */
    private val refinedCutOut = VideoCutOut(
        softness = 0f,
        edgeSize = 3,
        steady = 1f,
        strokes = listOf(
            Stroke(StrokeMode.ERASE, null, CutOutCatalog.BRUSH_SIZES[3], listOf(-200, -300, 200, -300)),
            Stroke(StrokeMode.DRAW, null, CutOutCatalog.BRUSH_SIZES[2], listOf(0, 100, 0, 250)),
        ),
    )

    private fun cutOutFramed(): Project {
        val framed = MediaClip("$CUTOUT_FRAMED-a", startUs = 0, source = cutOutClip, trimInUs = 0, trimOutUs = 10_000_000, cutOut = VideoCutOut(), edit = ClipGeometry(quarterTurns = 1, crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f)).toEdit())
        return project(CUTOUT_FRAMED, mainClips = listOf(framed))
    }

    private fun speedPlain(): Project = project(SPEED_PLAIN, mainClips = listOf(MediaClip("speed-plain", startUs = 0, source = speedClip, trimInUs = 0, trimOutUs = 10_000_000)))

    /**
     * The P4-09b speed curve scene (spec docs/ux/specs/P4-09-speed.md → Curve; steps in docs/qa/phase-4/engineer-hand-checks.md → P4-09b), from the same `speed-check.mp4`: seconds 0 to 4
     * with the Bullet preset, 4 to 8 with Pulse and 8 to 10 with a custom four-point curve (0.5x, 3x, 0.3x, 2x), so one export reads three curves and the audio's level steps (every second
     * of the source) show where each piece of each curve lands. The clips lie back to back at the lengths the curves give them.
     */
    private fun speedCurveCheck(): Project {
        val bullet = MediaClip("curve-a", startUs = 0, source = speedClip, trimInUs = 0, trimOutUs = 4_000_000, speedCurve = SpeedPreset.BULLET.points)
        val pulse = MediaClip("curve-b", startUs = bullet.durationUs, source = speedClip, trimInUs = 4_000_000, trimOutUs = 8_000_000, speedCurve = SpeedPreset.PULSE.points)
        val custom = listOf(SpeedPoint(0f, 0.5f), SpeedPoint(0.3f, 3f), SpeedPoint(0.7f, 0.3f), SpeedPoint(1f, 2f))
        val last = MediaClip("curve-c", startUs = pulse.startUs + pulse.durationUs, source = speedClip, trimInUs = 8_000_000, trimOutUs = 10_000_000, speedCurve = custom)
        return project(SPEED_CURVE_CHECK, mainClips = listOf(bullet, pulse, last))
    }

    // The main clip at 1x and a half-size overlay of the same file at 2x, starting at 1 s: the overlay lane rule (slow it into the next one) and the video overlay's Speed tool.
    private fun speedOverlay(): Project = project(
        SPEED_OVERLAY,
        mainClips = listOf(MediaClip("speed-overlay-main", startUs = 0, source = speedClip, trimInUs = 0, trimOutUs = 10_000_000, volume = 0f)),
        extraTracks = listOf(
            Track(
                "speed-overlay-layer",
                TrackKind.OVERLAY,
                listOf(
                    MediaClip("speed-overlay-a", 1_000_000, speedClip, trimInUs = 0, trimOutUs = 4_000_000, transform = Transform(0.5f, 0.75f, 0.5f, 0f), speed = 2f),
                    MediaClip("speed-overlay-b", 3_200_000, speedClip, trimInUs = 4_000_000, trimOutUs = 6_000_000, transform = Transform(0.5f, 0.75f, 0.5f, 0f)),
                ),
            ),
        ),
    )

    private fun stackedEffects(zoomFirst: Boolean): List<Track> {
        val zoom = EffectItem("fx-zoom", startUs = 1_000_000, durationUs = 600_000, effectId = "zoom_punch", intensity = 1f)
        val fry = EffectItem("fx-fry", startUs = 1_000_000, durationUs = 2_000_000, effectId = "deep_fry", intensity = 0.7f)
        val ordered = if (zoomFirst) listOf(zoom, fry) else listOf(fry, zoom)
        return ordered.mapIndexed { index, item -> Track("fx-lane-$index", TrackKind.EFFECT, listOf(item)) }
    }

    private fun filtersCheck(withLooks: Boolean): Project {
        fun look(filter: FilterRef?, adjust: ImageAdjust = ImageAdjust()) = if (withLooks) ImageEdit(adjust = adjust, filter = filter) else null
        val main = listOf(
            MediaClip("filters-video", 0, clip1080pMeasured, trimInUs = 0, trimOutUs = 4_000_000, volume = 0f, edit = look(FilterRef("cinema", 0.8f), ImageAdjust(vignette = 0.6f))),
            MediaClip("filters-grid", 4_000_000, maskGrid, trimInUs = 0, trimOutUs = 3_000_000),
            MediaClip("filters-photo", 7_000_000, PhotoCheckProjects.backgroundMedia(missing = false), trimInUs = 0, trimOutUs = 3_000_000, edit = look(FilterRef("mono"))),
        )
        val overlay = Track(
            "filters-overlay-layer",
            TrackKind.OVERLAY,
            listOf(MediaClip("filters-overlay", 1_000_000, clipAMeasured, trimInUs = 0, trimOutUs = 5_000_000, volume = 0f, transform = Transform(0.5f, 0.75f, 0.5f, 0f), edit = look(FilterRef("vivid")))),
        )
        return project(if (withLooks) FILTERS_MIXED else FILTERS_CHECK, main, listOf(overlay))
    }

    /** The P4-03b main-clip check: the grid picture as the main clip (3 s), a Circle at its defaults, over the canvas Image background of P2-12. */
    private fun maskMain(): Project {
        val clip = MediaClip("mask-main-picture", 0, maskGrid, trimInUs = 0, trimOutUs = 3_000_000, mask = MaskCatalog.starting(MaskShape.CIRCLE))
        val base = project(MASK_MAIN, listOf(clip))
        return base.copy(canvas = base.canvas.copy(background = CanvasBackground.Image(PhotoCheckProjects.backgroundMedia(missing = false))))
    }

    private fun overlayCheck(): Project {
        val layers = listOf(
            overlayLayer("a", clipAMeasured, startUs = 1_000_000, lengthUs = 6_000_000, Transform(0.30f, 0.25f, 0.5f, 0f), opacity = 1f),
            overlayLayer("b", clipBMeasured, startUs = 2_000_000, lengthUs = 6_000_000, Transform(0.70f, 0.30f, 0.45f, 12f), opacity = 0.8f),
            overlayLayer("photo", photoMeasured, startUs = 1_000_000, lengthUs = 8_000_000, Transform(0.50f, 0.55f, 0.6f, -10f), opacity = 0.6f),
            overlayLayer("photo43", photo4x3Measured, startUs = 3_000_000, lengthUs = 6_000_000, Transform(0.25f, 0.80f, 0.4f, 0f), opacity = 1f),
            overlayLayer("corner", clip1080pMeasured, startUs = 4_000_000, lengthUs = 6_000_000, Transform(0.75f, 0.80f, 0.35f, 0f), opacity = 0.9f, trimInUs = 10_000_000),
        )
        return project(OVERLAY_CHECK, listOf(MediaClip("overlay-main", 0, clip1080pMeasured, trimInUs = 0, trimOutUs = 10_000_000)), layers)
    }

    /**
     * The P4-01 performance check ("five overlays at 1080p preview at 30 fps or more"): 10 s of the 1080p clip with five more 1080p
     * videos over it at the same time, so six videos decode at once, each at a different place and size.
     */
    private fun overlayPerf(): Project {
        val places = listOf(
            Transform(0.28f, 0.22f, 0.45f, 0f), Transform(0.72f, 0.22f, 0.45f, 0f), Transform(0.28f, 0.50f, 0.45f, 0f),
            Transform(0.72f, 0.50f, 0.45f, 0f), Transform(0.50f, 0.78f, 0.45f, 0f),
        )
        val layers = places.mapIndexed { index, place ->
            overlayLayer("perf-$index", clip1080pMeasured, startUs = 0, lengthUs = 10_000_000, place, opacity = 1f, trimInUs = 2_000_000L * index)
        }
        return project(OVERLAY_PERF, listOf(MediaClip("overlay-main", 0, clip1080pMeasured, trimInUs = 0, trimOutUs = 10_000_000)), layers)
    }

    private fun overlayLayer(
        name: String,
        source: MediaRef,
        startUs: Long,
        lengthUs: Long,
        transform: Transform,
        opacity: Float,
        trimInUs: Long = 0,
    ) = Track(
        "overlay-$name-layer",
        TrackKind.OVERLAY,
        listOf(
            MediaClip(
                "overlay-$name",
                startUs,
                source,
                trimInUs = if (source.kind == MediaKind.IMAGE) 0 else trimInUs,
                trimOutUs = if (source.kind == MediaKind.IMAGE) lengthUs else trimInUs + lengthUs,
                volume = 0f,
                transform = transform,
                opacity = opacity,
            ),
        ),
    )

    private fun project(id: String, mainClips: List<MediaClip>, extraTracks: List<Track> = emptyList()) = Project(
        id = id,
        type = ProjectType.VIDEO,
        name = "Editor check: $id",
        canvas = Canvas(CanvasRatio.RATIO_9_16, widthPx = 1080, heightPx = 1920, background = CanvasBackground.Solid(BLACK)),
        video = VideoTimeline(listOf(Track("$id-main", TrackKind.MAIN_VIDEO, mainClips)) + extraTracks),
        createdAtEpochUs = EDITED_AT_EPOCH_US,
        updatedAtEpochUs = EDITED_AT_EPOCH_US,
    )

    companion object {
        const val TAG = "MemixEditorCheck"
        const val EXPORT_CHECK = ExportCheckProject.ID
        const val PREVIEW_CHECK = "preview-check"
        const val PREVIEW_ERROR = "preview-error"
        const val MISSING_MEDIA = "missing-media"
        const val EMPTY = "empty"
        const val TIMELINE_CHECK = "timeline-check"
        const val TIMELINE_TRACKS = "timeline-tracks"
        const val HOUR_LONG = "hour-long"
        const val SOUND_SYNC = "sound-sync"
        const val TEXT_CHECK = "text-check"
        const val TEXT_SHADOW_CHECK = "text-shadow-check"
        const val CANVAS_CHECK = "canvas-check"
        const val CANVAS_IMAGE_CHECK = "canvas-image-check"
        const val OVERLAY_CHECK = "overlay-check"
        const val OVERLAY_PERF = "overlay-perf"
        const val KEYFRAME_CHECK = "keyframe-check"
        const val GREENSCREEN_CHECK = "greenscreen-check"
        const val GREENSCREEN_MAIN = "greenscreen-main"
        const val MASK_CHECK = "mask-check"
        const val MASK_MAIN = "mask-main"
        const val FILTERS_CHECK = "filters-check"
        const val FILTERS_MIXED = "filters-mixed"
        const val EFFECTS_CHECK = "effects-check"
        const val STACK_TWO = "stack-two"
        const val STACK_TWO_REVERSE = "stack-two-reverse"
        const val TRANSITIONS_CHECK = "transitions-check"
        const val TRANSITIONS_HOLD = "transitions-hold"
        const val TRANSITIONS_PHOTOS = "transitions-photos"
        const val TRANSITIONS_SET = "transitions-set"
        const val SPEED_CHECK = "speed-check"
        const val REVERSE_CHECK = "reverse-check"
        const val REVERSE_PLAIN = "reverse-plain"
        const val REVERSE_LONG = "reverse-long"
        const val SPEED_PLAIN = "speed-plain"
        const val SPEED_OVERLAY = "speed-overlay"
        const val SPEED_CURVE_CHECK = "speed-curve-check"
        const val FRAMING_CHECK = "framing-check"
        const val TEXT_ANIM_CHECK = "text-anim-check"
        const val SHORTCUTS_CHECK = "shortcuts-check"
        const val CUTOUT_CHECK = "cutout-check"
        const val CUTOUT_DONE = "cutout-done"
        const val CUTOUT_LEAVES = "cutout-leaves"
        const val CUTOUT_EMPTY = "cutout-empty"
        const val CUTOUT_LONG = "cutout-long"
        const val CUTOUT_OVERLAY = "cutout-overlay"
        const val CUTOUT_REFINED = "cutout-refined"
        const val CUTOUT_FRAMED = "cutout-framed"
        const val STICKER_CHECK = "sticker-check"
        const val STICKER_LOOP_CHECK = "sticker-loop-check"
        const val PHOTO_GIF_CHECK = "photo-gif-check"
        private val STICKER_SCENES = setOf(STICKER_CHECK, STICKER_LOOP_CHECK, PHOTO_GIF_CHECK)
        private val FILTER_SCENES = setOf(FILTERS_CHECK, FILTERS_MIXED)
        private val NAMES = listOf(
            EXPORT_CHECK, PREVIEW_CHECK, PREVIEW_ERROR, MISSING_MEDIA, EMPTY, TIMELINE_CHECK, TIMELINE_TRACKS, HOUR_LONG, SOUND_SYNC, TEXT_CHECK,
            TEXT_SHADOW_CHECK, CANVAS_CHECK, CANVAS_IMAGE_CHECK, OVERLAY_CHECK, OVERLAY_PERF, KEYFRAME_CHECK, GREENSCREEN_CHECK, GREENSCREEN_MAIN, MASK_CHECK, MASK_MAIN, FILTERS_CHECK, FILTERS_MIXED, EFFECTS_CHECK, STACK_TWO, STACK_TWO_REVERSE,
            TRANSITIONS_CHECK, TRANSITIONS_HOLD, TRANSITIONS_PHOTOS, TRANSITIONS_SET, SPEED_CHECK, SPEED_PLAIN, SPEED_OVERLAY, SPEED_CURVE_CHECK, REVERSE_CHECK, REVERSE_PLAIN, REVERSE_LONG, FRAMING_CHECK, TEXT_ANIM_CHECK, SHORTCUTS_CHECK, CUTOUT_CHECK, CUTOUT_DONE, CUTOUT_LEAVES, CUTOUT_EMPTY, CUTOUT_LONG, CUTOUT_OVERLAY, CUTOUT_REFINED, CUTOUT_FRAMED, STICKER_CHECK, STICKER_LOOP_CHECK, PHOTO_GIF_CHECK,
        ) + PhotoCheckProjects.NAMES
        private const val SOUND_SYNC_PHOTOS = 4
        private const val TIMELINE_CHECK_CLIPS = 20
        private const val HOUR_LONG_CLIPS = 120

        // 8 Oct 2026, 12:00:00 UTC; saving sets the real edit time.
        private const val EDITED_AT_EPOCH_US = 1_791_460_800_000_000L
        private val BLACK = ArgbColor(0xFF000000)
        private val CAPTION = CaptionStyle(fontId = "anton", color = ArgbColor(0xFFFFFFFF), outlineColor = BLACK)

        private val clip1080p = media("clip-1080p.mp4", MediaKind.VIDEO)
        private val clipA = media("clip-a.mp4", MediaKind.VIDEO)
        private val clipB = media("clip-b.mp4", MediaKind.VIDEO)
        private val photo = media("photo.png", MediaKind.IMAGE)
        private val photo4x3 = media("photo-4x3.png", MediaKind.IMAGE)
        private val missingFile = media("missing.mp4", MediaKind.VIDEO)

        // The same files with the facts the editor measures at import (P1-03's ffmpeg commands make them), for the overlay checks.
        private val clip1080pMeasured = clip1080p.copy(durationUs = 32_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        private val clipAMeasured = clipA.copy(durationUs = 6_000_000, pixelSize = PixelSize(1280, 720), hasAudio = true)
        private val clipBMeasured = clipB.copy(durationUs = 6_000_000, pixelSize = PixelSize(720, 1280), hasAudio = true)
        private val photoMeasured = photo.copy(pixelSize = PixelSize(1080, 1080), hasAudio = false)
        // The 12 x 12 lettered grid picture and the 1 kHz tone of P4-02 (desktop-made, steps in the hand checks); measured like the others.
        private val chromaSize = PixelSize(ChromaCheckFixture.WIDTH_PX, ChromaCheckFixture.HEIGHT_PX)
        private val chromaGreen = media("chroma-check.png", MediaKind.IMAGE).copy(pixelSize = chromaSize, hasAudio = false)
        private val chromaBlue = media("chroma-check-blue.png", MediaKind.IMAGE).copy(pixelSize = chromaSize, hasAudio = false)
        private val chromaOffGreen = media("chroma-check-offgreen.png", MediaKind.IMAGE).copy(pixelSize = chromaSize, hasAudio = false)
        private val maskGrid = media("mask-grid.png", MediaKind.IMAGE).copy(pixelSize = PixelSize(MaskCheckFixture.SIZE_PX, MaskCheckFixture.SIZE_PX), hasAudio = false)
        private val grid = media("grid-12.png", MediaKind.IMAGE)
        private val gridMeasured = grid.copy(pixelSize = PixelSize(1080, 1080), hasAudio = false)
        private val toneMeasured = MediaRef(
            MediaOrigin.CatalogItem("debug-tone-1k"), MediaKind.AUDIO, cachedCopyPath = "${ExportCheckProject.MEDIA_DIR}/tone-1k.m4a", durationUs = 10_000_000,
        )
        // The 12 s click-track clip of P4-14 (desktop-made; the ffmpeg command is in the hand checks): 1080 x 1920 with the beat number burned in and a tick every 0.5 s.
        private val shortcutsClip = media("shortcuts-check.mp4", MediaKind.VIDEO).copy(durationUs = 12_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        // The 4 s effects scene of P4-06a (desktop-made; the ffmpeg command is in the hand checks), measured like the others.
        private val effectsClip = media("effects-check.mp4", MediaKind.VIDEO).copy(durationUs = 4_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = false)
        // The 6 s transition scene clips of P4-08 (desktop-made; the ffmpeg commands are in the hand checks): 1080 x 1920, each with its own tone.
        private val transitionA = media("transition-a.mp4", MediaKind.VIDEO).copy(durationUs = 6_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        private val transitionB = media("transition-b.mp4", MediaKind.VIDEO).copy(durationUs = 6_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        // The 10 s speed scene clip of P4-09a (desktop-made; make-speed-check.sh): 1080 x 1920, a burned-in source time and a stepped 1 kHz tone.
        private val speedClip = media("speed-check.mp4", MediaKind.VIDEO).copy(durationUs = 10_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        // The 10 s reverse scene clip of P4-10 (desktop-made; make-reverse-check.sh): 1080 x 1920 at 30 fps, the source time burned in to the frame number and a falling tone sweep; and its 61 s sibling.
        private val reverseClip = media("reverse-check.mp4", MediaKind.VIDEO).copy(durationUs = 10_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        private val reverseLongClip = media("reverse-long.mp4", MediaKind.VIDEO).copy(durationUs = 61_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        // The P4-13a person clips (desktop-made; make-cutout-check.sh): 1080 x 1920 at 30 fps, a person on a green wall, one who walks out at 4 s, and a wall with nobody (4 s).
        private val cutOutClip = media("cutout-check.mp4", MediaKind.VIDEO).copy(durationUs = 10_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        private val cutOutLeavesClip = media("cutout-leaves.mp4", MediaKind.VIDEO).copy(durationUs = 10_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        private val cutOutEmptyClip = media("cutout-empty.mp4", MediaKind.VIDEO).copy(durationUs = 4_000_000, pixelSize = PixelSize(1080, 1920), hasAudio = true)
        // The 4 s framing scene clip of P4-16 (desktop-made; make-framing-check.sh): 1920 x 1080, no sound; each reference scene plays 2 s of it.
        private val framingClip = media("framing-check.mp4", MediaKind.VIDEO).copy(durationUs = 4_000_000, pixelSize = PixelSize(1920, 1080), hasAudio = false)
        private const val FRAMING_SCENE_US = 2_000_000L
        // The square on the clip's right edge: columns G to L, 1080 of its 1920 px.
        private val squareOnTheRight = CropRect(left = 1f - 1080f / 1920f, top = 0f, right = 1f, bottom = 1f)
        private val photo4x3Measured = photo4x3.copy(pixelSize = PixelSize(1440, 1080), hasAudio = false)
        private val sound = MediaRef(MediaOrigin.CatalogItem("debug-beep"), MediaKind.AUDIO, cachedCopyPath = "${ExportCheckProject.MEDIA_DIR}/sound.m4a")

        // Pushed by hand, so the origin is a stand-in; the engine plays the copy.
        private fun media(fileName: String, kind: MediaKind) = MediaRef(
            MediaOrigin.GalleryUri("content://app.memix.debug/$fileName"),
            kind,
            cachedCopyPath = "${ExportCheckProject.MEDIA_DIR}/$fileName",
        )
    }
}
