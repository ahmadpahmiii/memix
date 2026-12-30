package app.memix.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import memix.core.designsystem.generated.resources.Res
import memix.core.designsystem.generated.resources.ic_auto_captions
import memix.core.designsystem.generated.resources.ic_auto_cut
import memix.core.designsystem.generated.resources.ic_adjust
import memix.core.designsystem.generated.resources.ic_animate
import memix.core.designsystem.generated.resources.ic_blend
import memix.core.designsystem.generated.resources.ic_erase_object
import memix.core.designsystem.generated.resources.ic_fewer_beats
import memix.core.designsystem.generated.resources.ic_find_beat
import memix.core.designsystem.generated.resources.ic_looks
import memix.core.designsystem.generated.resources.ic_arrow
import memix.core.designsystem.generated.resources.ic_arrow_back
import memix.core.designsystem.generated.resources.ic_arrow_left
import memix.core.designsystem.generated.resources.ic_beats
import memix.core.designsystem.generated.resources.ic_caption_bars
import memix.core.designsystem.generated.resources.ic_easing
import memix.core.designsystem.generated.resources.ic_eyedropper
import memix.core.designsystem.generated.resources.ic_green_screen
import memix.core.designsystem.generated.resources.ic_mask
import memix.core.designsystem.generated.resources.ic_keyframe
import memix.core.designsystem.generated.resources.ic_audio_effects
import memix.core.designsystem.generated.resources.ic_blur
import memix.core.designsystem.generated.resources.ic_body_effects
import memix.core.designsystem.generated.resources.ic_bubble
import memix.core.designsystem.generated.resources.ic_check
import memix.core.designsystem.generated.resources.ic_chevron_right
import memix.core.designsystem.generated.resources.ic_clean_up
import memix.core.designsystem.generated.resources.ic_close
import memix.core.designsystem.generated.resources.ic_censor
import memix.core.designsystem.generated.resources.ic_cutout
import memix.core.designsystem.generated.resources.ic_moments
import memix.core.designsystem.generated.resources.ic_sad
import memix.core.designsystem.generated.resources.ic_sad_filled
import memix.core.designsystem.generated.resources.ic_sticker
import memix.core.designsystem.generated.resources.ic_crop
import memix.core.designsystem.generated.resources.ic_draw
import memix.core.designsystem.generated.resources.ic_compare
import memix.core.designsystem.generated.resources.ic_copy_look
import memix.core.designsystem.generated.resources.ic_countdown
import memix.core.designsystem.generated.resources.ic_create
import memix.core.designsystem.generated.resources.ic_delete
import memix.core.designsystem.generated.resources.ic_detach_audio
import memix.core.designsystem.generated.resources.ic_drafts
import memix.core.designsystem.generated.resources.ic_duplicate
import memix.core.designsystem.generated.resources.ic_overlay
import memix.core.designsystem.generated.resources.ic_edit
import memix.core.designsystem.generated.resources.ic_flag
import memix.core.designsystem.generated.resources.ic_folder
import memix.core.designsystem.generated.resources.ic_edit_text
import memix.core.designsystem.generated.resources.ic_fill
import memix.core.designsystem.generated.resources.ic_fit
import memix.core.designsystem.generated.resources.ic_flip
import memix.core.designsystem.generated.resources.ic_formats
import memix.core.designsystem.generated.resources.ic_panels
import memix.core.designsystem.generated.resources.ic_globe
import memix.core.designsystem.generated.resources.ic_eye
import memix.core.designsystem.generated.resources.ic_eye_contact
import memix.core.designsystem.generated.resources.ic_eye_off
import memix.core.designsystem.generated.resources.ic_lamp
import memix.core.designsystem.generated.resources.ic_make_hd
import memix.core.designsystem.generated.resources.ic_laugh
import memix.core.designsystem.generated.resources.ic_laugh_filled
import memix.core.designsystem.generated.resources.ic_layers
import memix.core.designsystem.generated.resources.ic_lock
import memix.core.designsystem.generated.resources.ic_opacity
import memix.core.designsystem.generated.resources.ic_unlock
import memix.core.designsystem.generated.resources.ic_heart
import memix.core.designsystem.generated.resources.ic_heart_filled
import memix.core.designsystem.generated.resources.ic_home
import memix.core.designsystem.generated.resources.ic_minus
import memix.core.designsystem.generated.resources.ic_mic
import memix.core.designsystem.generated.resources.ic_more
import memix.core.designsystem.generated.resources.ic_effects
import memix.core.designsystem.generated.resources.ic_freeze
import memix.core.designsystem.generated.resources.ic_full_screen
import memix.core.designsystem.generated.resources.ic_full_screen_exit
import memix.core.designsystem.generated.resources.ic_reverse
import memix.core.designsystem.generated.resources.ic_speed
import memix.core.designsystem.generated.resources.ic_transition
import memix.core.designsystem.generated.resources.ic_move_here
import memix.core.designsystem.generated.resources.ic_pause
import memix.core.designsystem.generated.resources.ic_photo
import memix.core.designsystem.generated.resources.ic_play
import memix.core.designsystem.generated.resources.ic_plus
import memix.core.designsystem.generated.resources.ic_position
import memix.core.designsystem.generated.resources.ic_ratio_custom
import memix.core.designsystem.generated.resources.ic_react
import memix.core.designsystem.generated.resources.ic_reframe
import memix.core.designsystem.generated.resources.ic_talk
import memix.core.designsystem.generated.resources.ic_redo
import memix.core.designsystem.generated.resources.ic_reorder
import memix.core.designsystem.generated.resources.ic_replace
import memix.core.designsystem.generated.resources.ic_rotate_left
import memix.core.designsystem.generated.resources.ic_rotate_right
import memix.core.designsystem.generated.resources.ic_scale_rotate
import memix.core.designsystem.generated.resources.ic_search
import memix.core.designsystem.generated.resources.ic_share
import memix.core.designsystem.generated.resources.ic_short_clips
import memix.core.designsystem.generated.resources.ic_sounds
import memix.core.designsystem.generated.resources.ic_split
import memix.core.designsystem.generated.resources.ic_spot
import memix.core.designsystem.generated.resources.ic_face
import memix.core.designsystem.generated.resources.ic_steady
import memix.core.designsystem.generated.resources.ic_stop
import memix.core.designsystem.generated.resources.ic_style
import memix.core.designsystem.generated.resources.ic_templates
import memix.core.designsystem.generated.resources.ic_text
import memix.core.designsystem.generated.resources.ic_undo
import memix.core.designsystem.generated.resources.ic_video
import memix.core.designsystem.generated.resources.ic_volume
import memix.core.designsystem.generated.resources.ic_translate
import memix.core.designsystem.generated.resources.ic_read_aloud
import memix.core.designsystem.generated.resources.ic_words
import memix.core.designsystem.generated.resources.ic_camera
import memix.core.designsystem.generated.resources.ic_light
import memix.core.designsystem.generated.resources.ic_timer
import memix.core.designsystem.generated.resources.ic_teleprompter
import memix.core.designsystem.generated.resources.ic_volume_off
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import memix.core.designsystem.generated.resources.ic_versions
import memix.core.designsystem.generated.resources.ic_wow
import memix.core.designsystem.generated.resources.ic_wow_filled

/** The Memix-drawn icon set (docs/DESIGN_SYSTEM.md → Iconography). */
object MemixIcons {
    val Adjust = Res.drawable.ic_adjust
    val Animate = Res.drawable.ic_animate
    val Looks = Res.drawable.ic_looks
    val Effects = Res.drawable.ic_effects
    val Moments = Res.drawable.ic_moments
    val React = Res.drawable.ic_react
    val Talk = Res.drawable.ic_talk
    val Countdown = Res.drawable.ic_countdown
    val CopyLook = Res.drawable.ic_copy_look
    val Reframe = Res.drawable.ic_reframe
    val Steady = Res.drawable.ic_steady
    val EyeContact = Res.drawable.ic_eye_contact
    val Face = Res.drawable.ic_face
    val Lamp = Res.drawable.ic_lamp
    val AutoCaptions = Res.drawable.ic_auto_captions
    val Translate = Res.drawable.ic_translate
    val ReadAloud = Res.drawable.ic_read_aloud
    val Camera = Res.drawable.ic_camera
    val Light = Res.drawable.ic_light
    val Timer = Res.drawable.ic_timer
    val Teleprompter = Res.drawable.ic_teleprompter
    val AutoCut = Res.drawable.ic_auto_cut
    val ShortClips = Res.drawable.ic_short_clips
    val Words = Res.drawable.ic_words
    val Spot = Res.drawable.ic_spot
    val Transition = Res.drawable.ic_transition
    val Speed = Res.drawable.ic_speed
    val Reverse = Res.drawable.ic_reverse
    val Freeze = Res.drawable.ic_freeze
    val FullScreen = Res.drawable.ic_full_screen
    val FullScreenExit = Res.drawable.ic_full_screen_exit
    val Arrow = Res.drawable.ic_arrow
    val ArrowBack = Res.drawable.ic_arrow_back
    val ArrowLeft = Res.drawable.ic_arrow_left
    val Keyframe = Res.drawable.ic_keyframe
    val CaptionBars = Res.drawable.ic_caption_bars
    val Beats = Res.drawable.ic_beats
    val FindBeat = Res.drawable.ic_find_beat
    val FewerBeats = Res.drawable.ic_fewer_beats
    val GreenScreen = Res.drawable.ic_green_screen
    val Mask = Res.drawable.ic_mask
    val Blend = Res.drawable.ic_blend
    val Compare = Res.drawable.ic_compare
    val Eyedropper = Res.drawable.ic_eyedropper
    val Easing = Res.drawable.ic_easing
    val Blur = Res.drawable.ic_blur
    val Bubble = Res.drawable.ic_bubble
    val Check = Res.drawable.ic_check
    val ChevronRight = Res.drawable.ic_chevron_right
    val Close = Res.drawable.ic_close
    val Crop = Res.drawable.ic_crop
    val Draw = Res.drawable.ic_draw
    val Censor = Res.drawable.ic_censor
    val Cutout = Res.drawable.ic_cutout
    val EraseObject = Res.drawable.ic_erase_object
    val MakeHd = Res.drawable.ic_make_hd

    /** Something drawn around a cut-out person (L-54). */
    val BodyEffects = Res.drawable.ic_body_effects
    val Sticker = Res.drawable.ic_sticker
    val Create = Res.drawable.ic_create
    val Delete = Res.drawable.ic_delete
    val AudioEffects = Res.drawable.ic_audio_effects
    val CleanUp = Res.drawable.ic_clean_up
    val DetachAudio = Res.drawable.ic_detach_audio
    val Drafts = Res.drawable.ic_drafts
    val Duplicate = Res.drawable.ic_duplicate
    val Overlay = Res.drawable.ic_overlay
    val Edit = Res.drawable.ic_edit
    val Fill = Res.drawable.ic_fill
    val Flag = Res.drawable.ic_flag
    val Folder = Res.drawable.ic_folder
    val Mic = Res.drawable.ic_mic
    val Stop = Res.drawable.ic_stop
    val Fit = Res.drawable.ic_fit
    val Flip = Res.drawable.ic_flip
    val Formats = Res.drawable.ic_formats
    val Panels = Res.drawable.ic_panels
    val EditText = Res.drawable.ic_edit_text
    val Eye = Res.drawable.ic_eye
    val EyeOff = Res.drawable.ic_eye_off
    val Globe = Res.drawable.ic_globe
    val Heart = Res.drawable.ic_heart
    val HeartFilled = Res.drawable.ic_heart_filled
    val Home = Res.drawable.ic_home
    val Laugh = Res.drawable.ic_laugh
    val LaughFilled = Res.drawable.ic_laugh_filled

    /** The hub's two other faces (L-74). */
    val Wow = Res.drawable.ic_wow
    val WowFilled = Res.drawable.ic_wow_filled
    val Sad = Res.drawable.ic_sad
    val SadFilled = Res.drawable.ic_sad_filled

    /** Memes made from another one (L-73). */
    val Versions = Res.drawable.ic_versions
    val Layers = Res.drawable.ic_layers
    val Lock = Res.drawable.ic_lock
    val Minus = Res.drawable.ic_minus
    val More = Res.drawable.ic_more
    val MoveHere = Res.drawable.ic_move_here
    val Opacity = Res.drawable.ic_opacity
    val Pause = Res.drawable.ic_pause
    val Photo = Res.drawable.ic_photo
    val Play = Res.drawable.ic_play
    val Plus = Res.drawable.ic_plus
    val Position = Res.drawable.ic_position
    val RatioCustom = Res.drawable.ic_ratio_custom
    val Redo = Res.drawable.ic_redo
    val Reorder = Res.drawable.ic_reorder
    val Replace = Res.drawable.ic_replace
    val RotateLeft = Res.drawable.ic_rotate_left
    val RotateRight = Res.drawable.ic_rotate_right
    val ScaleRotate = Res.drawable.ic_scale_rotate
    val Search = Res.drawable.ic_search
    val Share = Res.drawable.ic_share
    val Sounds = Res.drawable.ic_sounds
    val Split = Res.drawable.ic_split
    val Style = Res.drawable.ic_style
    val Templates = Res.drawable.ic_templates
    val Text = Res.drawable.ic_text
    val Unlock = Res.drawable.ic_unlock
    val Undo = Res.drawable.ic_undo
    val Video = Res.drawable.ic_video
    val Volume = Res.drawable.ic_volume
    val VolumeOff = Res.drawable.ic_volume_off
}

/** [contentDescription] is null only when a visible label next to the icon already says the same thing. */
@Composable
fun Icon(
    icon: DrawableResource,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = ICON_SIZE,
) {
    Image(painterResource(icon), contentDescription, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** The icon grammar's canvas: every icon is drawn on 24 × 24, its shapes in the central 20 (DESIGN_SYSTEM → Iconography). */
internal val ICON_SIZE = 24.dp

/** The icon grammar's corner radius for rectangles. */
internal val ICON_CORNER = 1.dp

/** The icon grammar's share of the canvas that shapes live in: the central 20 of 24. */
internal const val ICON_SHAPE_SHARE = 20f / 24f
