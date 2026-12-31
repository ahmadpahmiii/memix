package app.memix.core.domain

import app.memix.core.domain.ToolRelease.LATER
import app.memix.core.domain.ToolRelease.SUPPORTING
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Whether a tool is in the first release (P6-14). The core tools, which no meme can do without, are in no list: they are always shown. */
enum class ToolRelease {
    /** In the product plan from the start: shown, and switched off only when it fails on a phone. */
    SUPPORTING,

    /** Never run on a phone, or known not to work well enough yet: hidden until its checks pass. */
    LATER,
}

/**
 * The tools that can be hidden without an update, by their [id] in the Remote Config value `tools_off` (P6-14; docs/runbooks/tool-visibility.md). A hidden tool
 * has no button; a draft that uses it still opens, plays and exports. An id is never renamed: the console has it.
 */
enum class SwitchableTool(val id: String, val release: ToolRelease) {
    MOMENTS("moments", SUPPORTING),
    EFFECTS("effects", SUPPORTING),
    FILTERS("filters", SUPPORTING),
    GREEN_SCREEN("green_screen", SUPPORTING),
    VIDEO_REMOVE_BG("video_remove_bg", SUPPORTING),
    MASK("mask", SUPPORTING),
    KEYFRAMES("keyframes", SUPPORTING),
    REVERSE("reverse", SUPPORTING),
    FREEZE_FRAME("freeze_frame", SUPPORTING),
    AUDIO_EFFECTS("audio_effects", SUPPORTING),
    BEATS("beats", SUPPORTING),
    TEXT_LOOKS("text_looks", SUPPORTING),
    ANIMATE("animate", SUPPORTING),
    PHOTO_REMOVE_BG("photo_remove_bg", SUPPORTING),
    DRAW("draw", SUPPORTING),
    PHOTO_CENSOR("photo_censor", SUPPORTING),

    /** A video or picture on top of the clips, and the change between two clips: the Media3 beta that repairs their frozen preview hasn't passed on a phone yet (BUG-012; P6-20). */
    OVERLAY("overlay", LATER),
    TRANSITIONS("transitions", LATER),
    CAMERA("camera", LATER),
    REACTION("reaction", LATER),
    TALK("talk", LATER),
    CHAT("chat", LATER),
    COUNTDOWN("countdown", LATER),
    AUTO_CUT("auto_cut", LATER),
    SHORT_CLIPS("short_clips", LATER),
    AUTO_CAPTIONS("auto_captions", LATER),
    TAP_WORDS("tap_words", LATER),
    TRANSLATE("translate_captions", LATER),
    CLEAN_UP("clean_up_sound", LATER),
    BODY_EFFECTS("body_effects", LATER),
    BLEND("blend", LATER),
    REFRAME("reframe", LATER),
    STEADY("steady", LATER),
    EYE_CONTACT("eye_contact", LATER),
    COPY_LOOK("copy_look", LATER),

    /** Pick a spot for an effect, and a caption or sticker that follows something. */
    SPOT("spot", LATER),
    VIDEO_CENSOR("video_censor", LATER),
    PHOTO_EFFECTS("photo_effects", LATER),
    FACE("face", LATER),
    LIGHT("light", LATER),
    ERASE_OBJECT("erase_object", LATER),
    MAKE_HD("make_hd", LATER),

    /** Google's picture pages inside Memix: hidden until a lawyer has cleared it, whatever the phone checks say. */
    PICTURE_SEARCH("picture_search", LATER),
}

/**
 * The tools to hide now. Remote Config `tools_off` is the whole list; without one, the [ToolRelease.LATER] tools of this build. An id nobody knows is skipped, so
 * the word `none` shows every tool. Builds made on a computer show them all, or nobody could test them there.
 */
class HiddenToolsUseCase(private val appConfig: AppConfig, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(): Set<SwitchableTool> = withContext(dispatcher) {
        if (appConfig.versionCode == AppConfig.LOCAL_VERSION_CODE) return@withContext emptySet()
        val ids = appConfig.toolsOff.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        SwitchableTool.entries.filter { if (ids.isEmpty()) it.release == LATER else it.id in ids }.toSet()
    }
}
