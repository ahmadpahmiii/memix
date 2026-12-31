package app.memix.core.domain

import app.memix.core.domain.community.SharedPicture
import app.memix.core.domain.hub.HubReaction
import app.memix.core.domain.hub.HubReportReason
import app.memix.core.domain.mysound.MySoundFailure
import app.memix.core.domain.mysound.MySoundSource
import app.memix.core.domain.project.MemeStory
import app.memix.core.domain.sticker.StickerImportFailure
import app.memix.core.domain.sticker.StickerShelfKind
import app.memix.core.domain.photo.PhotoExportAction
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.model.AppLanguage
import app.memix.core.model.project.ImportedLook
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.TrackKind
import app.memix.core.model.template.TemplateKind
import kotlin.math.roundToLong

/**
 * Product analytics (Firebase Analytics on Android). Implemented in :platform:services.
 *
 * Events carry no personal data: no file names, URIs, text the user typed or ids of their media. Parameters stay within
 * Firebase's limits (40-character names, 100-character values, 25 parameters: [limitProblems]). Collection follows the
 * user's consent choice ([app.memix.core.domain.consent.ConsentGate] switches it, P5-01 and P5-04), so callers log every
 * event and never check consent themselves. Safe to call from any thread; it never blocks.
 */
interface Analytics {
    fun log(event: AnalyticsEvent)

    /**
     * Turns collection on or off (P5-01, P5-04) as one decision: on grants the analytics consent and starts collecting, off
     * denies it and stops. Off by default until the consent gate decides ([app.memix.core.domain.consent.ConsentGate]); while
     * off, an event passed to [log] is dropped, not kept for later. Crash reports are separate and stay on.
     */
    fun setCollectionEnabled(enabled: Boolean)
}

/** The events and parameters listed in PRD → Metrics and analytics; names and values are the PRD's, exactly. */
sealed interface AnalyticsEvent {
    val name: String
    val params: Map<String, String>

    /** A project starts: logged when a new project is first saved with something in it. */
    data class ProjectCreate(val editor: ProjectType, val source: ProjectSource, val templateId: String? = null) : AnalyticsEvent {
        override val name = "project_create"
        // The catalog id of the template (P4-05b), a fixed catalog value; never a name, caption or path.
        override val params = mapOf("editor" to editor.eventValue, "source" to source.eventValue) + listOfNotNull(templateId?.let { "template_id" to it })
    }

    /**
     * A tool changed the project: one event per committed step, never during a drag (PM, 8 Oct 2026). [tool] must be
     * one with a [EditorTool.eventValue]. [font] is the caption font id, sent only with `add_text` and `text_font`
     * (owner, 9 Oct 2026: PRD → Analytics). [value] is the choice a canvas tool made, sent only with `canvas_ratio`
     * (`9:16` … `16:9` or `custom`, never the custom numbers), `canvas_fit` (`fit`, `fill`) and `canvas_background`
     * (`blur`, `color`, never the color itself) (owner, 21 Oct 2026), and with `move` and `trim`: what was moved ([TrackKind.eventValue], P6-16), so sounds that people time by hand can be counted. [filter] is the filter id, sent only with `filter` (`none` when removed; owner, 2 Nov 2026). The photo editor sends `editor: photo` (P2-01).
     */
    data class ToolUse(val editor: ProjectType, val tool: EditorTool, val font: String? = null, val value: String? = null, val filter: String? = null, val packId: String? = null, val count: Int? = null) : AnalyticsEvent {
        override val name = "tool_use"
        override val params = buildMap {
            put("editor", editor.eventValue)
            put("tool", requireNotNull(tool.eventValue))
            if (font != null) put("font", font)
            if (value != null) put("value", value)
            // An imported look is only "imported": its id is made on this phone.
            if (filter != null) put("filter", if (filter.startsWith(ImportedLook.ID_PREFIX)) "imported" else filter)
            if (packId != null) put("pack_id", packId)
            if (count != null) put("count", count.toString())
        }
    }

    /**
     * A sticker file import ended (P4-12a, spec → Analytics): [format] is the file's real type, [reason] only on failure. Never a file name, path or size. Logged once per
     * attempt that ends: placed, or refused.
     */
    data class StickerImport(val success: Boolean, val format: String?, val reason: StickerImportFailure?) : AnalyticsEvent {
        override val name = "sticker_import"
        override val params = buildMap {
            put("success", success.toString())
            if (format != null) put("format", format)
            if (reason != null) put("reason", reason.code)
        }
    }

    /** The segmenter finished (a success or a failure) on a photo; [durationMillis] counts a model download too (PM, 5 Nov 2026; spec P2-07 → Analytics). */
    data class BgRemove(
        val editor: ProjectType,
        val success: Boolean,
        val durationMillis: Long,
        /** Video only (P4-13): why it ended without a cut: cancelled, no_person, unavailable, offline, memory, storage or thermal. */
        val reason: String? = null,
        /** Video only: the source range's length in whole seconds, never clip content. */
        val clipSeconds: Int? = null,
    ) : AnalyticsEvent {
        override val name = "bg_remove"
        override val params = buildMap {
            put("editor", editor.eventValue)
            put("success", success.toString())
            put("duration_ms", durationMillis.toString())
            if (reason != null) put("reason", reason)
            if (clipSeconds != null) put("clip_s", clipSeconds.toString())
        }
    }

    /** A cut-out was saved to My stickers (PM, 5 Nov 2026). */
    data class SaveSticker(val editor: ProjectType) : AnalyticsEvent {
        override val name = "save_sticker"
        override val params = mapOf("editor" to editor.eventValue)
    }

    /** A meme sound landed on the timeline from the sounds sheet; not for duplicates (spec P1-06 → Analytics). */
    data class SoundAdd(val soundId: String, val tab: SoundTab, val editor: ProjectType) : AnalyticsEvent {
        override val name = "sound_add"
        override val params = mapOf("sound_id" to soundId, "tab" to tab.eventValue, "editor" to editor.eventValue)
    }

    /** A sound started playing in the sounds sheet. */
    data class SoundPreview(val soundId: String, val tab: SoundTab) : AnalyticsEvent {
        override val name = "sound_preview"
        override val params = mapOf("sound_id" to soundId, "tab" to tab.eventValue)
    }

    /** A sound search settled (P3-02): how many sounds it found and whether it only searched the saved ones. Never the text. */
    data class SoundSearch(val results: Int, val offline: Boolean) : AnalyticsEvent {
        override val name = "sound_search"
        override val params = mapOf("results" to results.toString(), "offline" to offline.toString())
    }

    /** A template search settled (L-28): how many templates it found and whether the catalog could be asked. Never the text. */
    data class TemplateSearch(val results: Int, val offline: Boolean) : AnalyticsEvent {
        override val name = "template_search"
        override val params = mapOf("results" to results.toString(), "offline" to offline.toString())
    }

    /** The picture search was opened (L-28, L-35); [results] is how many templates Memix had for the same words. Never the text. */
    data class TemplateWebSearch(val results: Int) : AnalyticsEvent {
        override val name = "template_web_search"
        override val params = mapOf("results" to results.toString())
    }

    /** A card tap opened the Template screen (P4-05a). [kind] is the catalog kind (`video_preset` ... `photo_template`); the id is the catalog's, never user content. */
    data class TemplateOpen(val templateId: String, val kind: TemplateKind) : AnalyticsEvent {
        override val name = "template_open"
        override val params = mapOf("template_id" to templateId, "type" to kind.wireName)
    }

    /** The first confirm of the Region sheet, at first launch (P3-11): the language and the region code the user ended with, not the phone's. */
    data class OnboardingComplete(val language: AppLanguage, val regionCode: String) : AnalyticsEvent {
        override val name = "onboarding_complete"
        override val params = mapOf("language" to language.code, "region" to regionCode)
    }

    /** The Region sheet was saved with a different language or region after first launch (P3-11). Not sent for opening or dismissing it. */
    data class RegionChange(val language: AppLanguage, val regionCode: String) : AnalyticsEvent {
        override val name = "region_change"
        override val params = mapOf("language" to language.code, "region" to regionCode)
    }

    /** A report of a library sound reached the server (P3-10): the reason's code only, never the note. */
    data class SoundReported(val soundId: String, val reason: SoundReportReason) : AnalyticsEvent {
        override val name = "sound_report"
        override val params = mapOf("sound_id" to soundId, "reason" to reason.code)
    }

    /** The server took a sound the user shared with everyone (L-22): what its picture is, never its name or anything from it. */
    data class SoundSubmitted(val picture: SharedPicture) : AnalyticsEvent {
        override val name = "sound_submit"
        override val params = mapOf("picture" to picture.code)
    }

    /** The server took a meme the user shared as a template (L-27): which editor it came from, never its name or anything from it. */
    data class TemplateSubmitted(val editor: ProjectType) : AnalyticsEvent {
        override val name = "template_submit"
        override val params = mapOf("editor" to editor.eventValue)
    }

    /** The server took a sticker the user shared with everyone (L-33): its file type, never its name or anything from it. */
    data class StickerSubmitted(val format: String) : AnalyticsEvent {
        override val name = "sticker_submit"
        override val params = mapOf("format" to format)
    }

    /** A report of a community sticker reached the server (L-33), or one of a GIF reached KLIPY (L-34). */
    data class StickerReported(val shelf: StickerShelfKind, val stickerId: String, val reason: SoundReportReason) : AnalyticsEvent {
        override val name = "sticker_report"
        override val params = mapOf("shelf" to shelf.code, "sticker_id" to stickerId, "reason" to reason.code)
    }

    /** The meme hub (L-73): its full screen opened. None of its events says which post, or whose. */
    data object HubOpen : AnalyticsEvent {
        override val name = "hub_open"
        override val params = emptyMap<String, String>()
    }

    /** One post on its own screen (L-73). */
    data object HubPostView : AnalyticsEvent {
        override val name = "hub_post_view"
        override val params = emptyMap<String, String>()
    }

    /** The server took a reaction; taking one back is not counted (L-73, L-74). */
    data class HubReact(val reaction: HubReaction) : AnalyticsEvent {
        override val name = "hub_react"
        override val params = mapOf("kind" to reaction.code)
    }

    /** The server took a comment (L-74): a ready-made reply or the user's own words, never which. */
    data class HubComment(val isReady: Boolean) : AnalyticsEvent {
        override val name = "hub_comment"
        override val params = mapOf("kind" to if (isReady) "ready" else "words")
    }

    /** A tap on "Answer with a meme" (L-74). */
    data object HubAnswerStart : AnalyticsEvent {
        override val name = "hub_answer_start"
        override val params = emptyMap<String, String>()
    }

    /** A video of a post was played (L-75). */
    data object HubVideoPlay : AnalyticsEvent {
        override val name = "hub_video_play"
        override val params = emptyMap<String, String>()
    }

    /** A tap on "Make my version" (L-73). */
    data object HubVersionStart : AnalyticsEvent {
        override val name = "hub_version_start"
        override val params = emptyMap<String, String>()
    }

    /** The server took a meme for the hub (L-73): photo or video, and whether it is a version of another or an answer to it; never its words, name or picture. */
    data class HubPostSubmit(val isVideo: Boolean, val isVersion: Boolean, val isAnswer: Boolean) : AnalyticsEvent {
        override val name = "hub_post_submit"
        override val params = mapOf("kind" to if (isVideo) "video" else "photo", "from" to if (isVersion) "version" else if (isAnswer) "answer" else "none")
    }

    /** A report of a hub post or comment reached the server (L-73, L-74). */
    data class HubReport(val reason: HubReportReason, val isComment: Boolean) : AnalyticsEvent {
        override val name = "hub_report"
        override val params = mapOf("reason" to reason.code, "what" to if (isComment) "comment" else "post")
    }

    /** A report of somebody's username or photo reached the server (L-77). */
    data object HubPersonReport : AnalyticsEvent {
        override val name = "hub_report"
        override val params = mapOf("reason" to "profile", "what" to "person")
    }

    /** The server took a username, with a new photo or without (L-77); never which. */
    data class HubProfileSave(val hasNewPhoto: Boolean) : AnalyticsEvent {
        override val name = "hub_profile_save"
        override val params = mapOf("photo" to if (hasNewPhoto) "new" else "none")
    }

    /** The user blocked the maker of a hub post on this phone (L-73). */
    data object HubBlock : AnalyticsEvent {
        override val name = "hub_block"
        override val params = emptyMap<String, String>()
    }

    /** A report of a template reached the server (L-27). */
    data class TemplateReported(val templateId: String, val reason: SoundReportReason) : AnalyticsEvent {
        override val name = "template_report"
        override val params = mapOf("template_id" to templateId, "reason" to reason.code)
    }

    /**
     * An import to My sounds ended (P3-07, PM 11 Nov 2026): [source] `file` or `video`, [reason] only on failure. Never a file
     * name, path, length or size.
     */
    data class SoundImport(val source: MySoundSource, val success: Boolean, val reason: MySoundFailure?) : AnalyticsEvent {
        override val name = "sound_import"
        override val params = buildMap {
            put("source", source.code)
            put("success", success.toString())
            if (reason != null) put("reason", reason.code)
        }
    }

    /** Export video was tapped and the export started (PM, 20 Oct 2026). [resolution] as named ("1080p"). */
    data class ExportStart(val editor: ProjectType, val resolution: String, val fps: Int, val lengthSeconds: Long) : AnalyticsEvent {
        override val name = "export_start"
        override val params = mapOf(
            "editor" to editor.eventValue,
            "format" to MP4,
            "resolution" to resolution,
            "fps" to fps.toString(),
            "length_s" to lengthSeconds.toString(),
        )
    }

    /**
     * A photo Save to gallery or Copy began (spec P2-08 → Analytics). [resolution] is the canvas's shorter side in pixels
     * (`1080`, `2160`); [quality] is sent for JPG only. `action` and `quality` are additions to the PRD's list (PM, 5 Nov 2026).
     */
    data class PhotoExportStart(val format: PhotoExportFormat, val shortSidePx: Int, val action: PhotoExportAction, val quality: Int?, val gifLengthSeconds: Long? = null) : AnalyticsEvent {
        override val name = "export_start"
        override val params = buildMap {
            put("editor", ProjectType.PHOTO.eventValue)
            put("format", format.eventValue)
            put("resolution", shortSidePx.toString())
            put("action", action.eventValue)
            if (quality != null) put("quality", quality.toString())
            if (gifLengthSeconds != null) put("length_s", gifLengthSeconds.toString())
        }
    }

    /** The file is in the gallery (or on the clipboard): [timeMs] from start to done, [sizeMb] its size; [format] is `mp4` for video. */
    data class ExportComplete(
        val editor: ProjectType,
        val timeMs: Long,
        val sizeMb: Double,
        val format: String = MP4,
        /** A photo GIF's size (480 or 720) and length, which its start event has too (P4-12b); null for the others. */
        val resolution: Int? = null,
        val lengthSeconds: Long? = null,
        /** Where the meme started, its number of meme sounds and how long it took (P6-16). */
        val story: MemeStory,
    ) : AnalyticsEvent {
        override val name = "export_complete"
        override val params = buildMap {
            put("editor", editor.eventValue)
            put("format", format)
            put("time_ms", timeMs.toString())
            // One decimal, as the sheet shows sizes.
            put("size_mb", ((sizeMb * TENTHS).roundToLong() / TENTHS).toString())
            if (resolution != null) put("resolution", resolution.toString())
            if (lengthSeconds != null) put("length_s", lengthSeconds.toString())
            put("source", story.source?.eventValue ?: "draft")
            if (story.sounds != null) put("sounds", story.sounds.toString())
            // Rounded up to a step: enough to see quick from slow, and it groups in a report.
            if (story.editSeconds != null) put("edit_s", EDIT_STEPS.firstOrNull { story.editSeconds <= it }?.toString() ?: "over_${EDIT_STEPS.last()}")
        }
    }

    /** The export failed; [errorCode] is one of `ExportError`'s values (spec P1-12 → Analytics). */
    data class ExportFail(val editor: ProjectType, val errorCode: String) : AnalyticsEvent {
        override val name = "export_fail"
        override val params = mapOf("editor" to editor.eventValue, "error_code" to errorCode)
    }

    /** The user stopped an export at [progress] whole percent (owner, 21 Oct 2026). */
    data class ExportCancel(val editor: ProjectType, val progress: Int) : AnalyticsEvent {
        override val name = "export_cancel"
        override val params = mapOf("editor" to editor.eventValue, "progress" to progress.toString())
    }

    /** A rewarded ad granted its reward, once per ad (P5-02): the next export of this [editor] goes out without the watermark. */
    data class WatermarkRemoved(val editor: ProjectType) : AnalyticsEvent {
        override val name = "watermark_removed"
        override val params = mapOf("editor" to editor.eventValue)
    }

    /** A share target was opened: `tiktok`, `instagram`, `whatsapp`, `youtube_shorts`, `gallery` or `more` (P5-05; the sticker pack screen sends `whatsapp`). */
    data class ShareTarget(val target: String) : AnalyticsEvent {
        override val name = "share_target"
        override val params = mapOf("target" to target)
    }
}

private const val MP4 = "mp4"
private const val TENTHS = 10.0

/** Seconds: half a minute to an hour. */
private val EDIT_STEPS = listOf(30L, 60L, 120L, 300L, 600L, 1_800L, 3_600L)

/**
 * `tool_use.tool`: lowercase ids, the same id for the same action in both editors (PM acceptance log, 8 Oct
 * 2026). Each editor ticket adds the tools it builds (P1-08: move, P1-09: volume, mute_original, ...).
 */
enum class EditorTool(val eventValue: String?) {
    UNDO("undo"),
    REDO("redo"),
    SPLIT("split"),
    TRIM("trim"),
    DELETE("delete"),
    DUPLICATE("duplicate"),
    REORDER("reorder"),
    MOVE("move"),
    VOLUME("volume"),

    /** An undo step with no `tool_use`: a landed meme sound is counted by `sound_add` instead (spec P1-06 → Analytics). */
    ADD_SOUND(null),

    /** One pick added from the editor, however many items went in (P1-16). */
    ADD_MEDIA("add_media"),

    /** L-64: a clip from Memix's own camera went to the import (`value` "clip"); `add_media` follows once it lands. */
    CAMERA("camera"),
    REPLACE_CLIP("replace_clip"),
    REPLACE_PHOTO("replace_photo"),

    /** P3-08: once per voiceover take that lands in the project (PM, 11 Nov 2026); a discarded or empty take sends nothing. */
    VOICEOVER("voiceover"),

    /**
     * P3-09: the Audio effects panel (PM, 11 Nov 2026), one event per recorded step. `audio_reset` is one event for a whole Reset.
     * `audio_voice` also sends `value`, the preset id (`VoicePreset.eventValue`, `none` for None; never anything about the file).
     */
    AUDIO_FADE_IN("audio_fade_in"),
    AUDIO_FADE_OUT("audio_fade_out"),
    AUDIO_PITCH("audio_pitch"),
    AUDIO_SPEED("audio_speed"),
    AUDIO_BASS("audio_bass"),
    AUDIO_DISTORTION("audio_distortion"),
    AUDIO_ECHO("audio_echo"),
    AUDIO_ECHO_LENGTH("audio_echo_length"),
    AUDIO_VOICE("audio_voice"),
    AUDIO_RESET("audio_reset"),

    /** P1-09: one id per direction of the original-audio toggle (PM, 8 Oct), and Detach audio. */
    MUTE_ORIGINAL("mute_original"),
    UNMUTE_ORIGINAL("unmute_original"),
    DETACH_AUDIO("detach_audio"),

    /** P1-10: captions (PM, 9 Oct; `move_text` became `position_text`). `add_text` and `text_font` also send `font`. */
    ADD_TEXT("add_text"),
    EDIT_TEXT("edit_text"),
    TEXT_FONT("text_font"),
    TEXT_COLOR("text_color"),
    TEXT_OUTLINE("text_outline"),

    /** P2-11: one id per Style panel row, with no parameter (PM, 2 Nov 2026); a softness or corners step counts as its row. */
    TEXT_SHADOW("text_shadow"),
    TEXT_BOX("text_box"),

    /** The alignment, the two spacings and the curve of a caption, photo text or bubble (L-44); a slider counts once, when it is let go. */
    TEXT_ALIGN("text_align"),
    TEXT_LETTER_SPACING("text_letter_spacing"),
    TEXT_LINE_SPACING("text_line_spacing"),
    TEXT_CURVE("text_curve"),

    /**
     * P2-04: the image tools (PM, 2 Nov 2026), the ids P4-07 and P4-16 reuse. A crop screen's Done sends one event per part
     * that changed; `filter` also sends the optional `filter` parameter (the filter id, `none` when removed).
     */
    CROP("crop"),
    ROTATE_IMAGE("rotate_image"),
    FLIP_IMAGE("flip_image"),
    STRAIGHTEN("straighten"),
    ADJUST_BRIGHTNESS("adjust_brightness"),
    ADJUST_CONTRAST("adjust_contrast"),
    ADJUST_SATURATION("adjust_saturation"),
    ADJUST_WARMTH("adjust_warmth"),
    ADJUST_SHARPEN("adjust_sharpen"),
    ADJUST_VIGNETTE("adjust_vignette"),

    /** L-19 to L-21: the color tools both editors gained; [ADJUST_AUTO] is one tap on Auto, whatever it changed. */
    ADJUST_HIGHLIGHTS("adjust_highlights"),
    ADJUST_SHADOWS("adjust_shadows"),
    ADJUST_WHITES("adjust_whites"),
    ADJUST_BLACKS("adjust_blacks"),
    ADJUST_VIBRANCE("adjust_vibrance"),
    ADJUST_TINT("adjust_tint"),
    ADJUST_FADE("adjust_fade"),
    ADJUST_AUTO("adjust_auto"),
    COLOR_MIX("color_mix"),
    COLOR_CURVE("color_curve"),
    COLOR_WHEELS("color_wheels"),

    /** Names every color tool's undo step ("Adjust"); the events logged are the tools that changed (no event of its own). */
    ADJUST(null),
    FILTER("filter"),

    /** Filter on every main clip at once (P4-07): names that undo step ("Filter, all clips"); the event logged is [FILTER] (no event of its own). */
    FILTER_ALL(null),
    DEEP_FRY("deep_fry"),

    /** A tab's Reset in the Edit photo panel: names the undo step; the events logged are the parts it changed (no event of its own). */
    EDIT_PHOTO_RESET(null),
    POSITION_TEXT("position_text"),

    /**
     * P4-01b: overlay layers in the video editor (spec docs/ux/specs/P4-01b-overlay-layers.md → Analytics, PRD). `add_overlay` is one
     * landing per pick, `transform_overlay` a stage gesture's release, `position_overlay` one Position-panel step, `overlay_opacity`
     * a slider release, `overlay_order` one Bring forward or Send back. No parameters.
     */
    ADD_OVERLAY("add_overlay"),
    TRANSFORM_OVERLAY("transform_overlay"),
    POSITION_OVERLAY("position_overlay"),
    OVERLAY_OPACITY("overlay_opacity"),
    OVERLAY_ORDER("overlay_order"),
    TRANSFORM_TEXT("transform_text"),

    /**
     * P4-02b: keyframes (PRD, PM 17 Nov 2026), once per committed step. `keyframe_add` is the Add tool or any edit that creates a
     * keyframe; an edit that only updates one logs its own id. No parameters.
     */
    KEYFRAME_ADD("keyframe_add"),
    KEYFRAME_REMOVE("keyframe_remove"),
    KEYFRAME_MOVE("keyframe_move"),
    KEYFRAME_EASING("keyframe_easing"),
    KEYFRAME_CLEAR("keyframe_clear"),

    /**
     * P4-04: green screen (spec docs/ux/specs/P4-04-green-screen.md → Analytics), once per committed step. `green_screen` is keying turning
     * on, a swatch, a pick or a slider release; `green_screen_off` is Turn off. The key color is content and is never sent; no `value`.
     */
    GREEN_SCREEN("green_screen"),
    GREEN_SCREEN_OFF("green_screen_off"),

    /**
     * P4-03b: shape masks (spec docs/ux/specs/P4-03b-shape-masks-and-blend.md → Analytics), once per committed step. `mask` is a shape tile that
     * changes the mask (None too) and sends `value` = `none`, `rectangle`, `circle`, `linear` or `mirror`; `mask_adjust` is a slider release,
     * Invert, a stage gesture's release or a Position tab step, with no `value`. The undo history names them Mask (the shape tile, a slider
     * release, Invert) and Mask position (a stage gesture, a Position tab step), so a Position step has its own entry sending the same `mask_adjust`.
     */
    MASK("mask"),
    /** P4-03a: how an overlay mixes with what is beneath it was picked (`value` = the blend's id). */
    BLEND("blend"),
    MASK_ADJUST("mask_adjust"),
    MASK_POSITION("mask_adjust"),

    /**
     * P4-06a: video effects (spec docs/ux/specs/P4-06-video-effects.md → Analytics), once per committed step, `editor: "video"`. `effect_add` and
     * `effect_change` send `value` = the effect id (a fixed catalog id, never user content); `effect_intensity` is an Intensity release,
     * `effect_delete` Delete on an effect item. A lane change is named "Move effect" in the undo history and logs the shared `move`.
     */
    EFFECT_ADD("effect_add"),
    EFFECT_CHANGE("effect_change"),
    EFFECT_INTENSITY("effect_intensity"),
    EFFECT_DELETE("effect_delete"),
    EFFECT_MOVE("move"),

    /**
     * P4-14: meme shortcuts (spec docs/ux/specs/P4-14-meme-shortcuts.md → Analytics), once per committed step, `editor: "video"`. `sound_zoom` is an Add that landed the
     * sound and its zoom (the zoom's own `effect_add` goes with it, `value` = the effect id); `quick_caption` sends `value` = `both`, `top` or `bottom` and `font`;
     * `beat_marker` is a tap-along session or a paused add (`value` = `tap` or `paused`, `count` = the markers in the step), `beat_remove` and `beat_clear` have none.
     */
    SOUND_ZOOM("sound_zoom"),
    /** L-31: a meme moment landed; `value` is its id (a fixed catalog id). Its parts log nothing of their own. */
    MOMENT("moment"),
    /** L-38: a mouth says a sound; the value is `voice`, `sound`, `video` or `none`. */
    TALK("talk"),
    /** L-42: a thumbnail was saved for a finished video; `value` is what is under its title: `frame` or `photo`. Never the title. */
    THUMBNAIL("thumbnail"),
    /** L-41: words tapped along with the video landed; `value` is how many, never which, and 0 when they were all taken out. */
    WORDS("tap_words"),

    /** L-56: captions the phone wrote down landed; `value` is the language's tag and `lines` or `words`, and `remove` when they were taken out. Never what was said. */
    AUTO_CAPTIONS("auto_captions"),

    /** L-63: the captions were translated; `value` is the two languages' tags and `under` or `instead`, `id_en_under` for example, and `remove` when the translation was taken out. Never the words. */
    TRANSLATE("translate_captions"),

    /** L-57: captions were read aloud; `value` is the voice's language and `one` or `all`, `id-ID_all` for example. Never the words or the voice's name. */
    READ_ALOUD("read_aloud"),

    /** L-40: the clips got their countdown, or it was made again; `value` is how many clips, never their names. */
    COUNTDOWN("countdown"),

    /** L-54, L-55: something is drawn around the cut-out person, or its color or strength changed; `value` is the effect id. */
    BODY_EFFECT("body_effect"),
    BODY_EFFECT_OFF("body_effect_off"),

    /** L-53: a sound was cleaned up; `value` is `noise`, `loudness` or `every` (every part of the recording got the setting). */
    CLEAN_UP("clean_up_sound"),

    /** L-52: the clips were cut to the beat; `value` is the pace and what is between the clips, `normal_zoom_through` for example, and each other choice counts again. */
    AUTO_CUT("auto_cut"),

    /** L-65: parts of a long video became drafts of their own; `value` is how long they were asked to be, `count` how many. No undo step: this project stays as it is. */
    SHORT_CLIPS("short_clips"),

    /** L-51: a clip fills the frame and moves to keep someone in it; `value` is `face` or `square`, never where. */
    REFRAME("reframe"),

    /** L-58: a video plays without the camera's shake; `value` is the level (`light`, `medium`, `strong`) or `off`. */
    STEADY("steady"),

    /** L-68: a person's eyes look at the camera; `value` is `on`, `off`, or `sideways` or `up` when the look was moved on. */
    EYE_CONTACT("eye_contact"),

    /** L-50: a clip's look went to the other clips; `value` is what went along: `color`, `frame`, `animation`, joined by `_`. */
    COPY_LOOK("copy_look"),

    /** L-39: a chat story landed or was made again; `value` is how many messages it has, never their words. */
    CHAT("chat"),
    /** L-37: the last two seconds play again. */
    REPLAY("replay"),
    /** L-36: a reaction landed next to the video (`value` = `video` or `photo`), and a layout was picked for it or for any overlay (`value` = the layout's id). */
    ADD_REACTION("add_reaction"),
    REACT_LAYOUT("react_layout"),
    /**
     * L-30: a Motion effect was given a spot, or the whole picture back, and a sticker or caption was made to follow one. `value` says where the square was: `face` (as Memix
     * proposed it), `square` (put there by hand) or, for an effect, `whole`.
     */
    EFFECT_SPOT("effect_spot"),
    FOLLOW("follow"),
    QUICK_CAPTION("quick_caption"),
    BEAT_MARKER("beat_marker"),
    BEAT_REMOVE("beat_remove"),
    BEAT_CLEAR("beat_clear"),

    /** L-45: the beat of the music was found and marked, `value` = `found` and `count` = the markers added, or `value` = `none` when nothing kept time; and every second marker went. */
    BEAT_FIND("beat_find"),
    BEAT_FEWER("beat_fewer"),

    /**
     * P4-08: transitions between main clips (spec docs/ux/specs/P4-08-transitions.md → Analytics), once per committed step, `editor: "video"`.
     * `transition` is a tile that changes the cut and sends `value` = the transition id (a fixed catalog id); `transition_remove` is the None
     * tile; `transition_duration` is a Duration release. A shortening by another edit folds into that edit and logs nothing of its own.
     */
    TRANSITION("transition"),
    TRANSITION_DURATION("transition_duration"),
    TRANSITION_REMOVE("transition_remove"),

    /**
     * P4-11: text looks and animations (spec docs/ux/specs/P4-11-text-animations-and-looks.md → Analytics), once per committed step, `editor: "video"`; opening
     * the sheet or panel and replaying a preview log nothing. `text_look` sends `value` = the look id; `text_animation` a tile (None too) with `value` = the
     * animation id or `in_none`, `out_none`, `loop_none`; `text_animation_length` a Duration release with `in` or `out`; `text_animation_speed` a loop speed
     * with `slow`, `normal` or `fast`; `text_animation_clear` has none. Values are fixed catalog ids, never user content.
     */
    TEXT_LOOK("text_look"),
    TEXT_ANIMATION("text_animation"),
    TEXT_ANIMATION_LENGTH("text_animation_length"),
    TEXT_ANIMATION_SPEED("text_animation_speed"),
    TEXT_ANIMATION_CLEAR("text_animation_clear"),

    /** L-43: the Animate panel of a clip, an overlay or a sticker. `value` = the animation id (`in_pop`, `in_none`), `length_in`, `length_out`, `speed_slow`, `speed_normal`, `speed_fast` or `clear`. */
    CLIP_ANIMATION("clip_animation"),

    /**
     * P4-09a: the Speed panel (spec docs/ux/specs/P4-09-speed.md → Analytics), once per committed step, `editor: "video"`, never while dragging. `speed` sends
     * `value` = the rounded multiplier ("0.5", "2"); `speed_sound` sends `keep` or `mute`; `speed_reset` has none. P4-09b adds `speed_curve`.
     */
    SPEED("speed"),
    SPEED_SOUND("speed_sound"),

    /** The Face panel (L-17, L-60): the value is a ready-made face, `none`, the slider, or `reset`. */
    FACE("face"),

    /** The Light panel (L-66): the value is a ready-made light, `none`, the slider (`strength`, `dark`), `color`, `move` or `reach`. */
    LIGHT("light"),

    /** Smooth slow motion in the Speed panel (L-59). */
    SMOOTH_SLOW("smooth_slow"),
    SPEED_RESET("speed_reset"),
    SPEED_CURVE("speed_curve"),

    /**
     * P4-10: Reverse and Freeze frame (spec docs/ux/specs/P4-10-reverse-and-freeze.md → Analytics), once per committed step, `editor: "video"`; a tap that only
     * explains logs nothing. `reverse` sends `value` = `on` or `off`; `freeze_frame` has none.
     */
    REVERSE("reverse"),
    FREEZE_FRAME("freeze_frame"),

    /**
     * P4-16: a clip's framing in the video editor (spec docs/ux/specs/P4-16-clip-crop-rotate-flip-fit.md → Analytics; PRD), once per committed step, no `value`.
     * The Crop screen's Done sends one of `crop_clip`, `rotate_clip`, `flip_clip` for each part that changed; Fill or Fit on one clip sends `clip_fill` or
     * `clip_fit`; a stage gesture on a main clip `transform_clip`; a Position step `position_clip`; Reset `reset_position_clip`.
     */
    CROP_CLIP("crop_clip"),
    ROTATE_CLIP("rotate_clip"),
    FLIP_CLIP("flip_clip"),
    CLIP_FILL("clip_fill"),
    CLIP_FIT("clip_fit"),
    TRANSFORM_CLIP("transform_clip"),
    POSITION_CLIP("position_clip"),
    RESET_POSITION_CLIP("reset_position_clip"),

    /**
     * P1-11: the Canvas panel (PM, 20 Oct), each with a `value`. Fit and Fill are one event, `canvas_fit` with `value`
     * `fit` or `fill`, but two entries, so the undo history can say "Undo: Fill".
     */
    CANVAS_RATIO("canvas_ratio"),
    CANVAS_FIT("canvas_fit"),
    CANVAS_FILL("canvas_fit"),
    CANVAS_BACKGROUND("canvas_background"),

    /**
     * P2-01: the photo editor's layer tools (PM, 27 Oct 2026). `transform_layer` is a gesture's release, `position_layer`
     * one Position-panel step, as video has `transform_text` and `position_text`. `move` and `reorder` already mean time
     * order in the video editor, so layers have their own ids; delete, duplicate, undo, redo and the canvas tools are shared.
     */
    TRANSFORM_LAYER("transform_layer"),
    POSITION_LAYER("position_layer"),
    LAYER_OPACITY("layer_opacity"),
    LOCK_LAYER("lock_layer"),
    UNLOCK_LAYER("unlock_layer"),
    HIDE_LAYER("hide_layer"),
    SHOW_LAYER("show_layer"),
    REORDER_LAYER("reorder_layer"),

    /** P2-13: a photo landed as a new top layer, once per pick. */
    ADD_PHOTO("add_photo"),

    /**
     * P2-02: meme formats (PM, 29 Oct 2026): one id per format, none with a parameter; `format_plain` is going back to plain.
     * `add_bubble` sends no `font` (a bubble's font change is `text_font`).
     */
    FORMAT_PLAIN("format_plain"),
    FORMAT_CLASSIC("format_classic"),
    FORMAT_CAPTION_BAR("format_caption_bar"),
    FORMAT_PANELS("format_panels"),
    FORMAT_DEMOTIVATIONAL("format_demotivational"),
    FORMAT_BUBBLES("format_bubbles"),
    PANELS_LAYOUT("panels_layout"),
    PANELS_DIVIDER("panels_divider"),
    ADD_CELL_PHOTO("add_cell_photo"),
    REMOVE_CELL_PHOTO("remove_cell_photo"),

    /** A Panels cell's pan or zoom: P2-01's ids (PM), but their own entries so the undo history says "Panel photo". */
    CELL_TRANSFORM("transform_layer"),
    CELL_POSITION("position_layer"),
    ADD_BUBBLE("add_bubble"),
    BUBBLE_SHAPE("bubble_shape"),
    BUBBLE_FILL("bubble_fill"),
    BUBBLE_TAIL("bubble_tail"),

    /** P2-05: a brush or eraser stroke, one event per committed stroke (PM, 2 Nov 2026); nothing for brush color or size. */
    DRAW_STROKE("draw_stroke"),
    ERASE_STROKE("erase_stroke"),

    /** P2-05b: a censor added with its mode, or its mode changed (PM, 2 Nov 2026): the mode it now has. Shape, strength and size send nothing. */
    CENSOR_BLUR("censor_blur"),

    /** P2-07 (PM, 5 Nov 2026): Apply on the cut-out screen, and Remove cut-out. Strokes and softness fire nothing. */
    REMOVE_BG("remove_bg"),

    /** L-16: Apply on the Erase object screen; its strokes and erases fire nothing of their own. */
    ERASE_OBJECT("erase_object"),

    /** L-69: Apply on the Make HD screen. */
    MAKE_HD("make_hd"),

    /** P2-14 (PM, 5 Nov 2026): a sticker lands from My stickers; `delete_sticker` when a deletion becomes final (an Undo fires nothing). */
    ADD_STICKER("add_sticker"),

    /** P4-12a (spec → Analytics): Replace in a sticker's bar, a stage gesture or Size step, a Position step, an Opacity release. */
    REPLACE_STICKER("replace_sticker"),
    TRANSFORM_STICKER("transform_sticker"),
    POSITION_STICKER("position_sticker"),
    STICKER_OPACITY("sticker_opacity"),
    DELETE_STICKER("delete_sticker"),
    CLEAR_CUTOUT("clear_cutout"),

    /**
     * P4-13b (spec docs/ux/specs/P4-13-video-background-removal.md → Analytics), `editor: "video"`, once per committed step: `cutout_adjust` on a slider release of the video
     * cut-out's Edges tab (`value` = `softness`, `edge_size` or `steady`), `cutout_brush` on a committed brush stroke. The tap that starts a cut-out is `remove_bg`.
     */
    CUTOUT_ADJUST("cutout_adjust"),
    CUTOUT_BRUSH("cutout_brush"),

    /** P2-09 (PM, 5 Nov 2026): the pack builder opens; Add or Update in WhatsApp is tapped and the pack is ready. Names, emojis and counts send nothing. */
    MAKE_PACK("make_pack"),
    ADD_TO_WHATSAPP("add_to_whatsapp"),
    CENSOR_PIXELATE("censor_pixelate"),
    CENSOR_BAR("censor_bar"),

    /** P2-10 (spec): the new video project exists and the video editor opens; sent with `editor: photo`, and no `project_create`. */
    MAKE_VIDEO("make_video"),

    /** Undo names for the censor steps that send no event of their own (the mode's id is logged through `loggedAs`). */
    ADD_CENSOR(null),
    CENSOR_MODE(null),
    CENSOR_SHAPE(null),
    CENSOR_STRENGTH(null),
}

/**
 * `sound_add.tab` and `sound_preview.tab`: where in the sounds UI it happened. The editor's picker (P3-05) uses the same
 * values as the Sounds screen's tabs, its Recently used section and search results (PRD → analytics, P3-02).
 */
enum class SoundTab(val eventValue: String) {
    TRENDING("trending"),
    LOCAL("local"),
    GLOBAL("global"),

    /** Sounds other people shared (L-22). */
    COMMUNITY("community"),
    FAVORITES("favorites"),
    RECENT("recent"),
    MY_SOUNDS("my_sounds"),
    SEARCH("search"),

    /** The Home screen's trending row (P3-14). */
    HOME("home"),
}

/** Where a new project came from (`project_create.source`). */
enum class ProjectSource(val eventValue: String) {
    /** The photo editor's blank layout. */
    BLANK("blank"),
    TEMPLATE("template"),

    /** Media picked from the gallery. */
    GALLERY("gallery"),

    /** Another like this (L-26): a copy of a meme the user made, with the words and pictures to change. */
    COPY("copy"),

    /** A picture the user chose on the picture search's page (L-35). Never its address. */
    WEB("web"),

    /** A chat story without a video under it (L-39). */
    CHAT("chat"),

    /** A video's thumbnail opened in the photo editor (L-42). */
    THUMBNAIL("thumbnail"),
}

/** What a `move` or `trim` was made to (P6-16); `sound` is a meme sound, `audio` any other. */
val TrackKind.eventValue: String
    get() = when (this) {
        TrackKind.MAIN_VIDEO -> "clip"
        TrackKind.OVERLAY -> "overlay"
        TrackKind.TEXT -> "text"
        TrackKind.STICKER -> "sticker"
        TrackKind.MEME_SOUND -> "sound"
        TrackKind.AUDIO -> "audio"
        TrackKind.EFFECT -> "effect"
    }

private val ProjectType.eventValue: String
    get() = when (this) {
        ProjectType.VIDEO -> "video"
        ProjectType.PHOTO -> "photo"
    }
