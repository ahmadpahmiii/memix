package app.memix.feature.videoeditor

import app.memix.core.domain.EditorTool
import app.memix.core.model.project.Project

/**
 * The video editor's edits, each one undo step named by its [tool] (the `tool_use` id), turned back into words for
 * "Undo: Split" and "Delete: clip 2".
 */
enum class VideoEdit(val tool: EditorTool) {
    SPLIT(EditorTool.SPLIT),
    TRIM(EditorTool.TRIM),
    DELETE(EditorTool.DELETE),
    DUPLICATE(EditorTool.DUPLICATE),
    REORDER(EditorTool.REORDER),
    MOVE(EditorTool.MOVE),
    VOLUME(EditorTool.VOLUME),
    FADE_IN(EditorTool.AUDIO_FADE_IN),
    FADE_OUT(EditorTool.AUDIO_FADE_OUT),
    PITCH(EditorTool.AUDIO_PITCH),
    SPEED(EditorTool.AUDIO_SPEED),
    BASS(EditorTool.AUDIO_BASS),
    DISTORTION(EditorTool.AUDIO_DISTORTION),
    ECHO(EditorTool.AUDIO_ECHO),
    ECHO_LENGTH(EditorTool.AUDIO_ECHO_LENGTH),
    VOICE(EditorTool.AUDIO_VOICE),
    RESET_EFFECTS(EditorTool.AUDIO_RESET),
    ADD_SOUND(EditorTool.ADD_SOUND),
    ADD_SOUND_ZOOM(EditorTool.SOUND_ZOOM),
    MOMENT(EditorTool.MOMENT),
    REPLAY(EditorTool.REPLAY),
    TALK(EditorTool.TALK),
    CHAT(EditorTool.CHAT),
    COUNTDOWN(EditorTool.COUNTDOWN),
    WORDS(EditorTool.WORDS),
    ADD_REACTION(EditorTool.ADD_REACTION),
    REACT_LAYOUT(EditorTool.REACT_LAYOUT),
    EFFECT_SPOT(EditorTool.EFFECT_SPOT),
    FOLLOW(EditorTool.FOLLOW),
    CENSOR(EditorTool.ADD_CENSOR),
    QUICK_CAPTION(EditorTool.QUICK_CAPTION),
    BEAT_MARKERS(EditorTool.BEAT_MARKER),
    BEAT_REMOVE(EditorTool.BEAT_REMOVE),
    BEAT_CLEAR(EditorTool.BEAT_CLEAR),
    BEAT_FIND(EditorTool.BEAT_FIND),
    BEAT_FEWER(EditorTool.BEAT_FEWER),
    ADD_MEDIA(EditorTool.ADD_MEDIA),
    REPLACE(EditorTool.REPLACE_CLIP),
    MUTE_ORIGINAL(EditorTool.MUTE_ORIGINAL),
    UNMUTE_ORIGINAL(EditorTool.UNMUTE_ORIGINAL),
    DETACH_AUDIO(EditorTool.DETACH_AUDIO),
    VOICEOVER(EditorTool.VOICEOVER),
    ADD_TEXT(EditorTool.ADD_TEXT),
    EDIT_TEXT(EditorTool.EDIT_TEXT),
    TEXT_FONT(EditorTool.TEXT_FONT),
    TEXT_COLOR(EditorTool.TEXT_COLOR),
    TEXT_OUTLINE(EditorTool.TEXT_OUTLINE),
    TEXT_SHADOW(EditorTool.TEXT_SHADOW),
    TEXT_BOX(EditorTool.TEXT_BOX),
    TEXT_ALIGN(EditorTool.TEXT_ALIGN),
    TEXT_LETTER_SPACING(EditorTool.TEXT_LETTER_SPACING),
    TEXT_LINE_SPACING(EditorTool.TEXT_LINE_SPACING),
    TEXT_CURVE(EditorTool.TEXT_CURVE),
    TEXT_LOOK(EditorTool.TEXT_LOOK),
    TEXT_ANIMATION(EditorTool.TEXT_ANIMATION),
    TEXT_ANIMATION_LENGTH(EditorTool.TEXT_ANIMATION_LENGTH),
    TEXT_ANIMATION_SPEED(EditorTool.TEXT_ANIMATION_SPEED),
    TEXT_ANIMATION_CLEAR(EditorTool.TEXT_ANIMATION_CLEAR),
    CLIP_ANIMATION(EditorTool.CLIP_ANIMATION),
    CLIP_ANIMATION_LENGTH(EditorTool.CLIP_ANIMATION),
    CLIP_ANIMATION_SPEED(EditorTool.CLIP_ANIMATION),
    CLIP_ANIMATION_CLEAR(EditorTool.CLIP_ANIMATION),
    POSITION_TEXT(EditorTool.POSITION_TEXT),
    TRANSFORM_TEXT(EditorTool.TRANSFORM_TEXT),
    ADD_OVERLAY(EditorTool.ADD_OVERLAY),
    TRANSFORM_OVERLAY(EditorTool.TRANSFORM_OVERLAY),
    POSITION_OVERLAY(EditorTool.POSITION_OVERLAY),
    OVERLAY_OPACITY(EditorTool.OVERLAY_OPACITY),
    OVERLAY_ORDER(EditorTool.OVERLAY_ORDER),
    ADD_STICKER(EditorTool.ADD_STICKER),
    REPLACE_STICKER(EditorTool.REPLACE_STICKER),
    TRANSFORM_STICKER(EditorTool.TRANSFORM_STICKER),
    POSITION_STICKER(EditorTool.POSITION_STICKER),
    STICKER_OPACITY(EditorTool.STICKER_OPACITY),
    CLIP_CUTOUT(EditorTool.REMOVE_BG),
    CLIP_CUTOUT_OFF(EditorTool.CLEAR_CUTOUT),
    CLIP_CUTOUT_EDGES(EditorTool.CUTOUT_ADJUST),
    CLIP_CUTOUT_BRUSH(EditorTool.CUTOUT_BRUSH),
    GREEN_SCREEN(EditorTool.GREEN_SCREEN),
    GREEN_SCREEN_OFF(EditorTool.GREEN_SCREEN_OFF),
    MASK(EditorTool.MASK),
    MASK_ADJUST(EditorTool.MASK_ADJUST),
    MASK_POSITION(EditorTool.MASK_POSITION),
    FILTER(EditorTool.FILTER),
    FILTER_ALL(EditorTool.FILTER_ALL),
    ADJUST(EditorTool.ADJUST),
    RESET_LOOK(EditorTool.EDIT_PHOTO_RESET),
    EFFECT_ADD(EditorTool.EFFECT_ADD),
    EFFECT_CHANGE(EditorTool.EFFECT_CHANGE),
    EFFECT_INTENSITY(EditorTool.EFFECT_INTENSITY),
    EFFECT_MOVE(EditorTool.EFFECT_MOVE),
    EFFECT_DELETE(EditorTool.EFFECT_DELETE),
    TRANSITION(EditorTool.TRANSITION),
    TRANSITION_DURATION(EditorTool.TRANSITION_DURATION),
    TRANSITION_REMOVE(EditorTool.TRANSITION_REMOVE),
    // A video clip's speed (P4-09a); SPEED above is a sound's (P3-09).
    CLIP_SPEED(EditorTool.SPEED),
    CLIP_SPEED_SOUND(EditorTool.SPEED_SOUND),
    CLIP_SPEED_RESET(EditorTool.SPEED_RESET),
    CLIP_SPEED_CURVE(EditorTool.SPEED_CURVE),
    CLIP_REVERSE(EditorTool.REVERSE),
    FREEZE_FRAME(EditorTool.FREEZE_FRAME),
    KEYFRAME_ADD(EditorTool.KEYFRAME_ADD),
    KEYFRAME_REMOVE(EditorTool.KEYFRAME_REMOVE),
    KEYFRAME_MOVE(EditorTool.KEYFRAME_MOVE),
    KEYFRAME_EASING(EditorTool.KEYFRAME_EASING),
    KEYFRAME_CLEAR(EditorTool.KEYFRAME_CLEAR),
    // A clip's framing (P4-16): the Crop screen's Done (one step, however many of crop, turn and mirror it applies), Fill or Fit of one clip, a stage gesture or a
    // Position step on a main clip, and Reset.
    CROP(EditorTool.CROP_CLIP),
    CLIP_FILL(EditorTool.CLIP_FILL),
    CLIP_FIT(EditorTool.CLIP_FIT),
    CLIP_TRANSFORM(EditorTool.TRANSFORM_CLIP),
    CLIP_POSITION(EditorTool.POSITION_CLIP),
    CLIP_RESET_POSITION(EditorTool.RESET_POSITION_CLIP),
    CANVAS_RATIO(EditorTool.CANVAS_RATIO),
    CANVAS_FIT(EditorTool.CANVAS_FIT),
    CANVAS_FILL(EditorTool.CANVAS_FILL),
    CANVAS_BACKGROUND(EditorTool.CANVAS_BACKGROUND),
    ;

    companion object {
        /** The edit [tool] names, or null for tools that aren't edits of this editor (undo, redo). */
        fun of(tool: EditorTool?): VideoEdit? = entries.firstOrNull { it.tool == tool }
    }
}

/**
 * A test edit the composition root gives debug and benchmark builds, so undo, redo, their toasts and the save banner
 * can be checked by hand with a long-press on the timecode. Release builds pass none.
 */
fun interface EditorDebugEdit {
    fun apply(project: Project): Project
}
