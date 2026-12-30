package app.memix.feature.videoeditor

import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.anim_name_blink
import memix.feature.video_editor.generated.resources.anim_name_bounce
import memix.feature.video_editor.generated.resources.anim_name_drop
import memix.feature.video_editor.generated.resources.anim_name_erase
import memix.feature.video_editor.generated.resources.anim_name_fade
import memix.feature.video_editor.generated.resources.anim_name_fall
import memix.feature.video_editor.generated.resources.anim_name_float
import memix.feature.video_editor.generated.resources.anim_name_pop
import memix.feature.video_editor.generated.resources.anim_name_pulse
import memix.feature.video_editor.generated.resources.anim_name_shake
import memix.feature.video_editor.generated.resources.anim_name_shrink
import memix.feature.video_editor.generated.resources.anim_name_slide_down
import memix.feature.video_editor.generated.resources.anim_name_slide_left
import memix.feature.video_editor.generated.resources.anim_name_slide_right
import memix.feature.video_editor.generated.resources.anim_name_slide_up
import memix.feature.video_editor.generated.resources.anim_name_spin
import memix.feature.video_editor.generated.resources.anim_name_typewriter
import memix.feature.video_editor.generated.resources.anim_name_wobble
import memix.feature.video_editor.generated.resources.anim_name_zoom
import org.jetbrains.compose.resources.StringResource

/** The name of caption animation [id] ([app.memix.core.model.project.TextAnimationCatalog]), or null for an id this build doesn't know. In and Out share the words they have in common. */
internal fun textAnimationNameOf(id: String): StringResource? = when (id) {
    "in_fade", "out_fade" -> Res.string.anim_name_fade
    "in_pop" -> Res.string.anim_name_pop
    "in_slide_up", "out_slide_up" -> Res.string.anim_name_slide_up
    "in_slide_down", "out_slide_down" -> Res.string.anim_name_slide_down
    "in_slide_left", "out_slide_left" -> Res.string.anim_name_slide_left
    "in_slide_right", "out_slide_right" -> Res.string.anim_name_slide_right
    "in_drop" -> Res.string.anim_name_drop
    "in_zoom", "out_zoom" -> Res.string.anim_name_zoom
    "in_spin", "out_spin", "loop_spin" -> Res.string.anim_name_spin
    "in_typewriter" -> Res.string.anim_name_typewriter
    "out_shrink" -> Res.string.anim_name_shrink
    "out_fall" -> Res.string.anim_name_fall
    "out_erase" -> Res.string.anim_name_erase
    "loop_pulse" -> Res.string.anim_name_pulse
    "loop_wobble" -> Res.string.anim_name_wobble
    "loop_shake" -> Res.string.anim_name_shake
    "loop_bounce" -> Res.string.anim_name_bounce
    "loop_float" -> Res.string.anim_name_float
    "loop_blink" -> Res.string.anim_name_blink
    else -> null
}
