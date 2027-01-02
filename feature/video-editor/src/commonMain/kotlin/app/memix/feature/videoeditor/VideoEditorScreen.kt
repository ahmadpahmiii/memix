package app.memix.feature.videoeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.SettingPill
import app.memix.core.designsystem.component.Toast
import app.memix.core.designsystem.component.ToastAction
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.video.CopyKind
import app.memix.core.domain.video.PreviewSession
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.MemeShortcutCatalog
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.editor.CanvasFrame
import app.memix.core.ui.editor.EXPLANATION_TOAST_MILLIS
import app.memix.core.ui.editor.FrameEdge
import app.memix.core.ui.editor.SaveBanner
import app.memix.core.ui.editor.SavedAgainAnnouncement
import app.memix.core.ui.editor.SpokenOnly
import app.memix.core.ui.editor.UnsavedChangesSheet
import app.memix.core.ui.editor.WHAT_HAPPENED_TOAST_MILLIS
import app.memix.core.ui.editor.recommendedTimeoutMillis
import app.memix.core.ui.formatTimecode
import app.memix.core.ui.layers.CanvasFrameRect
import app.memix.core.ui.layers.GestureTarget
import app.memix.core.ui.layers.LayerGestureEvents
import app.memix.core.ui.layers.LayerStageState
import app.memix.core.ui.layers.LayerTouchSizes
import app.memix.core.ui.layers.detectLayerGestures
import app.memix.core.ui.look.FilterThumbnails
import app.memix.core.ui.panels.BackgroundUi
import app.memix.core.ui.quick.QuickFillRow
import app.memix.core.ui.scene.ImageToolRenderer
import app.memix.core.ui.scene.SceneCaptions
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneThumbnails
import app.memix.core.ui.spokenTime
import app.memix.core.ui.spokenTimeOf
import app.memix.core.ui.text.TextEntryBar
import app.memix.feature.mediaimport.ImportSheet
import app.memix.feature.mediaimport.ImportWording
import app.memix.feature.mediaimport.showsSheet
import app.memix.feature.videoeditor.canvas.CanvasPanel
import app.memix.feature.videoeditor.captions.CaptionLayer
import app.memix.feature.videoeditor.captions.CaptionStandInSlot
import app.memix.feature.videoeditor.captions.TextPanels
import app.memix.feature.videoeditor.clipframe.ClipCropOverlay
import app.memix.feature.videoeditor.clipframe.ClipPositionPanel
import app.memix.feature.videoeditor.clipframe.MainClipLayer
import app.memix.feature.videoeditor.cutout.BrushLayer
import app.memix.feature.videoeditor.cutout.CutOutPanel
import app.memix.feature.videoeditor.effects.EffectPanel
import app.memix.feature.videoeditor.effects.EffectsSheet
import app.memix.feature.videoeditor.export.ExportSheet
import app.memix.feature.videoeditor.greenscreen.GreenScreenPanel
import app.memix.feature.videoeditor.greenscreen.PickLayer
import app.memix.feature.videoeditor.keyframes.EasingPanel
import app.memix.feature.videoeditor.keyframes.easingNameOf
import app.memix.feature.videoeditor.looks.LookPanel
import app.memix.feature.videoeditor.masks.MaskPanel
import app.memix.feature.videoeditor.masks.MaskStage
import app.memix.feature.videoeditor.chat.ChatSheet
import app.memix.feature.videoeditor.copylook.CopyLookSheet
import app.memix.feature.videoeditor.autocut.AutoCutPanel
import app.memix.feature.videoeditor.shortclips.ShortClipsPanel
import app.memix.feature.videoeditor.countdown.CountdownSheet
import app.memix.feature.videoeditor.words.AutoCaptionsSheet
import app.memix.feature.videoeditor.words.TranslateSheet
import app.memix.feature.videoeditor.words.ReadAloudSheet
import app.memix.feature.videoeditor.words.WordsSheet
import app.memix.feature.videoeditor.moments.MomentsSheet
import app.memix.feature.videoeditor.moments.momentNameOf
import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.MouthCatalog
import app.memix.feature.videoeditor.timeline.ItemLabel
import app.memix.feature.videoeditor.spot.SpotPanel
import app.memix.feature.videoeditor.spot.SpotStage
import app.memix.feature.videoeditor.overlays.OverlayLayer
import app.memix.feature.videoeditor.overlays.OverlayPanels
import app.memix.feature.videoeditor.speed.SpeedPanel
import app.memix.feature.videoeditor.stickers.StickerLayer
import app.memix.feature.videoeditor.stickers.StickerPictures
import app.memix.feature.stickers.StickerSheet
import app.memix.feature.videoeditor.textanim.AnimatePanel
import app.memix.feature.videoeditor.textanim.LooksSheet
import app.memix.feature.videoeditor.timeline.Timeline
import app.memix.feature.videoeditor.timeline.TimelineThumbnails
import app.memix.feature.videoeditor.timeline.spokenName
import app.memix.feature.videoeditor.timeline.timelineMinHeight
import app.memix.feature.videoeditor.transitions.TransitionPanel
import app.memix.feature.videoeditor.transitions.TransitionTiles
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.a11y_canvas_image_removed
import memix.core.ui.generated.resources.a11y_canvas_image_set
import memix.core.ui.generated.resources.a11y_degrees
import memix.core.ui.generated.resources.a11y_edit_on_item
import memix.core.ui.generated.resources.a11y_layer_order
import memix.core.ui.generated.resources.a11y_text_position
import memix.core.ui.generated.resources.a11y_text_transformed
import memix.core.ui.generated.resources.canvas_image_missing_toast
import memix.core.ui.generated.resources.canvas_pill_a11y
import memix.core.ui.generated.resources.draft_newer_parts
import memix.core.ui.generated.resources.edit_add_text
import memix.core.ui.generated.resources.edit_adjust
import memix.core.ui.generated.resources.edit_canvas_background
import memix.core.ui.generated.resources.edit_canvas_ratio
import memix.core.ui.generated.resources.edit_crop
import memix.core.ui.generated.resources.edit_delete
import memix.core.ui.generated.resources.edit_duplicate
import memix.core.ui.generated.resources.edit_edit_text
import memix.core.ui.generated.resources.edit_filter
import memix.core.ui.generated.resources.edit_layer_opacity
import memix.core.ui.generated.resources.edit_photo_reset
import memix.core.ui.generated.resources.edit_reorder
import memix.core.ui.generated.resources.edit_text_box
import memix.core.ui.generated.resources.edit_text_color
import memix.core.ui.generated.resources.edit_text_font
import memix.core.ui.generated.resources.edit_text_outline
import memix.core.ui.generated.resources.edit_text_shadow
import memix.core.ui.generated.resources.edit_transform_layer
import memix.core.ui.generated.resources.editor_close
import memix.core.ui.generated.resources.editor_export
import memix.core.ui.generated.resources.editor_redo
import memix.core.ui.generated.resources.editor_redo_toast
import memix.core.ui.generated.resources.editor_undo
import memix.core.ui.generated.resources.editor_undo_toast
import memix.core.ui.generated.resources.explain_canvas_max
import memix.core.ui.generated.resources.explain_canvas_min
import memix.core.ui.generated.resources.explain_canvas_tallest
import memix.core.ui.generated.resources.explain_canvas_widest
import memix.core.ui.generated.resources.explain_text_biggest
import memix.core.ui.generated.resources.explain_text_smallest
import memix.core.ui.generated.resources.export_stopped_toast
import memix.core.ui.generated.resources.import_free_up_space
import memix.core.ui.generated.resources.look_not_read
import memix.core.ui.generated.resources.position_size_value
import memix.core.ui.generated.resources.sound_dl_storage_toast
import memix.core.ui.generated.resources.style_align
import memix.core.ui.generated.resources.style_curve
import memix.core.ui.generated.resources.style_letter_spacing
import memix.core.ui.generated.resources.style_line_spacing
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.a11y_audio_effects_reset
import memix.feature.video_editor.generated.resources.a11y_beat_added_at
import memix.feature.video_editor.generated.resources.a11y_beats_added
import memix.feature.video_editor.generated.resources.a11y_crop_applied
import memix.feature.video_editor.generated.resources.a11y_chat_added
import memix.feature.video_editor.generated.resources.a11y_countdown_added
import memix.feature.video_editor.generated.resources.a11y_words_added
import memix.feature.video_editor.generated.resources.a11y_cutout_video_ready
import memix.feature.video_editor.generated.resources.a11y_effect_added
import memix.feature.video_editor.generated.resources.a11y_freeze_added
import memix.feature.video_editor.generated.resources.a11y_green_screen_picked
import memix.feature.video_editor.generated.resources.a11y_keyframe_node
import memix.feature.video_editor.generated.resources.a11y_keyframe_removed
import memix.feature.video_editor.generated.resources.a11y_look_applied
import memix.feature.video_editor.generated.resources.a11y_mask_height
import memix.feature.video_editor.generated.resources.a11y_mask_rotation
import memix.feature.video_editor.generated.resources.a11y_mask_width
import memix.feature.video_editor.generated.resources.a11y_media_added
import memix.feature.video_editor.generated.resources.a11y_overlay_added
import memix.feature.video_editor.generated.resources.a11y_overlay_opacity
import memix.feature.video_editor.generated.resources.a11y_quick_caption_added
import memix.feature.video_editor.generated.resources.a11y_reorder_position
import memix.feature.video_editor.generated.resources.a11y_reverse_ready
import memix.feature.video_editor.generated.resources.a11y_smooth_ready
import memix.feature.video_editor.generated.resources.a11y_voice_ready
import memix.feature.video_editor.generated.resources.a11y_sound_added
import memix.feature.video_editor.generated.resources.a11y_sound_added_unnamed
import memix.feature.video_editor.generated.resources.a11y_sound_zoom_added
import memix.feature.video_editor.generated.resources.a11y_sound_zoom_added_unnamed
import memix.feature.video_editor.generated.resources.a11y_sticker_added_at
import memix.feature.video_editor.generated.resources.a11y_text_added
import memix.feature.video_editor.generated.resources.a11y_voiceover_added
import memix.feature.video_editor.generated.resources.anim_nothing_to_clear
import memix.feature.video_editor.generated.resources.anim_too_short
import memix.feature.video_editor.generated.resources.beat_find
import memix.feature.video_editor.generated.resources.beat_hint_first
import memix.feature.video_editor.generated.resources.canvas_layers_moved
import memix.feature.video_editor.generated.resources.clean_up_title
import memix.feature.video_editor.generated.resources.cutout_video_full
import memix.feature.video_editor.generated.resources.cutout_video_main_hint
import memix.feature.video_editor.generated.resources.cutout_video_redo
import memix.feature.video_editor.generated.resources.cutout_video_working
import memix.feature.video_editor.generated.resources.cutout_view_note
import memix.feature.video_editor.generated.resources.edit_add_media
import memix.feature.video_editor.generated.resources.edit_add_overlay
import memix.feature.video_editor.generated.resources.edit_add_sound
import memix.feature.video_editor.generated.resources.edit_add_sticker
import memix.feature.video_editor.generated.resources.edit_animation_clear
import memix.feature.video_editor.generated.resources.edit_animation_length
import memix.feature.video_editor.generated.resources.edit_animation_speed
import memix.feature.video_editor.generated.resources.edit_beat_clear
import memix.feature.video_editor.generated.resources.edit_beat_fewer
import memix.feature.video_editor.generated.resources.edit_beat_markers
import memix.feature.video_editor.generated.resources.edit_beat_remove
import memix.feature.video_editor.generated.resources.edit_canvas_fill
import memix.feature.video_editor.generated.resources.edit_canvas_fit
import memix.feature.video_editor.generated.resources.edit_body_effect
import memix.feature.video_editor.generated.resources.edit_cutout_brush
import memix.feature.video_editor.generated.resources.edit_remove_body_effect
import memix.feature.video_editor.generated.resources.edit_cutout_edges
import memix.feature.video_editor.generated.resources.edit_detach_audio
import memix.feature.video_editor.generated.resources.edit_effect_add
import memix.feature.video_editor.generated.resources.edit_effect_delete
import memix.feature.video_editor.generated.resources.edit_effect_move
import memix.feature.video_editor.generated.resources.edit_filter_all
import memix.feature.video_editor.generated.resources.edit_freeze_frame
import memix.feature.video_editor.generated.resources.edit_fx_echo_length
import memix.feature.video_editor.generated.resources.edit_fx_reset
import memix.feature.video_editor.generated.resources.edit_fx_voice
import memix.feature.video_editor.generated.resources.edit_green_screen_off
import memix.feature.video_editor.generated.resources.edit_keyframe_clear
import memix.feature.video_editor.generated.resources.edit_keyframe_move
import memix.feature.video_editor.generated.resources.edit_look
import memix.feature.video_editor.generated.resources.edit_mask_position
import memix.feature.video_editor.generated.resources.edit_moment
import memix.feature.video_editor.generated.resources.edit_move
import memix.feature.video_editor.generated.resources.edit_move_text
import memix.feature.video_editor.generated.resources.edit_mute_original
import memix.feature.video_editor.generated.resources.edit_overlay_order
import memix.feature.video_editor.generated.resources.edit_add_reaction
import memix.feature.video_editor.generated.resources.edit_react_layout
import memix.feature.video_editor.generated.resources.edit_position_sticker
import memix.feature.video_editor.generated.resources.edit_quick_caption
import memix.feature.video_editor.generated.resources.edit_remove_bg_video
import memix.feature.video_editor.generated.resources.edit_remove_cutout
import memix.feature.video_editor.generated.resources.edit_replace
import memix.feature.video_editor.generated.resources.edit_replace_sticker
import memix.feature.video_editor.generated.resources.edit_chat
import memix.feature.video_editor.generated.resources.edit_countdown
import memix.feature.video_editor.generated.resources.look_copied
import memix.feature.video_editor.generated.resources.tool_blend
import memix.feature.video_editor.generated.resources.tool_reframe
import memix.feature.video_editor.generated.resources.tool_eye_contact
import memix.feature.video_editor.generated.resources.tool_steady
import memix.feature.video_editor.generated.resources.tool_auto_captions
import memix.feature.video_editor.generated.resources.tool_translate
import memix.feature.video_editor.generated.resources.tool_read_aloud
import memix.feature.video_editor.generated.resources.read_done
import memix.feature.video_editor.generated.resources.read_done_cut
import memix.feature.video_editor.generated.resources.explain_read_no_words
import memix.feature.video_editor.generated.resources.translate_done
import memix.feature.video_editor.generated.resources.translate_done_google
import memix.feature.video_editor.generated.resources.explain_translate_no_captions
import memix.feature.video_editor.generated.resources.captions_added
import memix.feature.video_editor.generated.resources.captions_added_cut
import memix.feature.video_editor.generated.resources.explain_captions_no_sound
import memix.feature.video_editor.generated.resources.tool_auto_cut
import memix.feature.video_editor.generated.resources.explain_auto_cut_too_few
import memix.feature.video_editor.generated.resources.explain_short_clips_failed
import memix.feature.video_editor.generated.resources.explain_short_clips_no_space
import memix.feature.video_editor.generated.resources.explain_short_clips_silent
import memix.feature.video_editor.generated.resources.explain_short_clips_too_short
import memix.feature.video_editor.generated.resources.short_clips_made
import memix.feature.video_editor.generated.resources.reframed
import memix.feature.video_editor.generated.resources.explain_reframe_same
import memix.feature.video_editor.generated.resources.tool_copy_look
import memix.feature.video_editor.generated.resources.edit_talk
import memix.feature.video_editor.generated.resources.edit_reset_position
import memix.feature.video_editor.generated.resources.edit_reverse
import memix.feature.video_editor.generated.resources.edit_sound_zoom
import memix.feature.video_editor.generated.resources.edit_speed
import memix.feature.video_editor.generated.resources.edit_speed_curve
import memix.feature.video_editor.generated.resources.edit_speed_reset
import memix.feature.video_editor.generated.resources.edit_speed_sound
import memix.feature.video_editor.generated.resources.edit_split
import memix.feature.video_editor.generated.resources.edit_text_animation
import memix.feature.video_editor.generated.resources.edit_transform_sticker
import memix.feature.video_editor.generated.resources.edit_transform_text
import memix.feature.video_editor.generated.resources.edit_transition_duration
import memix.feature.video_editor.generated.resources.edit_transition_remove
import memix.feature.video_editor.generated.resources.edit_trim
import memix.feature.video_editor.generated.resources.edit_unmute_original
import memix.feature.video_editor.generated.resources.edit_voiceover
import memix.feature.video_editor.generated.resources.edit_volume
import memix.feature.video_editor.generated.resources.editor_empty_body_add
import memix.feature.video_editor.generated.resources.editor_empty_title
import memix.feature.video_editor.generated.resources.editor_full_screen
import memix.feature.video_editor.generated.resources.editor_full_screen_exit
import memix.feature.video_editor.generated.resources.editor_missing_media
import memix.feature.video_editor.generated.resources.editor_missing_overlay
import memix.feature.video_editor.generated.resources.editor_pause
import memix.feature.video_editor.generated.resources.editor_play
import memix.feature.video_editor.generated.resources.editor_preview_a11y
import memix.feature.video_editor.generated.resources.editor_preview_error_body
import memix.feature.video_editor.generated.resources.editor_preview_retry
import memix.feature.video_editor.generated.resources.editor_preview_updating
import memix.feature.video_editor.generated.resources.effects_change_title
import memix.feature.video_editor.generated.resources.explain_beat_fewer_none
import memix.feature.video_editor.generated.resources.explain_beat_max
import memix.feature.video_editor.generated.resources.explain_beat_no_sound
import memix.feature.video_editor.generated.resources.explain_beat_none_next
import memix.feature.video_editor.generated.resources.explain_beat_none_prev
import memix.feature.video_editor.generated.resources.explain_beat_not_found
import memix.feature.video_editor.generated.resources.explain_beat_remove_none
import memix.feature.video_editor.generated.resources.explain_canvas_reorder
import memix.feature.video_editor.generated.resources.explain_clean_up_every
import memix.feature.video_editor.generated.resources.explain_eyes_failed
import memix.feature.video_editor.generated.resources.explain_eyes_long
import memix.feature.video_editor.generated.resources.explain_eyes_none
import memix.feature.video_editor.generated.resources.explain_eyes_part
import memix.feature.video_editor.generated.resources.explain_steady_failed
import memix.feature.video_editor.generated.resources.explain_steady_long
import memix.feature.video_editor.generated.resources.explain_steady_part
import memix.feature.video_editor.generated.resources.explain_clean_up_unheard
import memix.feature.video_editor.generated.resources.explain_voice_space
import memix.feature.video_editor.generated.resources.explain_clip_edge
import memix.feature.video_editor.generated.resources.explain_clip_fit_same
import memix.feature.video_editor.generated.resources.explain_crop_frame_failed
import memix.feature.video_editor.generated.resources.explain_cutout_video_long
import memix.feature.video_editor.generated.resources.explain_cutout_video_space
import memix.feature.video_editor.generated.resources.explain_detach_reversed
import memix.feature.video_editor.generated.resources.explain_detach_speed
import memix.feature.video_editor.generated.resources.explain_detached
import memix.feature.video_editor.generated.resources.explain_detached_muted
import memix.feature.video_editor.generated.resources.explain_easing_last
import memix.feature.video_editor.generated.resources.explain_easing_none
import memix.feature.video_editor.generated.resources.explain_effect_flash
import memix.feature.video_editor.generated.resources.explain_effect_max
import memix.feature.video_editor.generated.resources.explain_export_cutout_busy
import memix.feature.video_editor.generated.resources.explain_export_empty
import memix.feature.video_editor.generated.resources.explain_export_no_res
import memix.feature.video_editor.generated.resources.explain_export_no_shape
import memix.feature.video_editor.generated.resources.explain_export_no_space
import memix.feature.video_editor.generated.resources.explain_export_shape
import memix.feature.video_editor.generated.resources.explain_fit_keyed
import memix.feature.video_editor.generated.resources.explain_react_keyed
import memix.feature.video_editor.generated.resources.explain_freeze_failed
import memix.feature.video_editor.generated.resources.explain_freeze_outside
import memix.feature.video_editor.generated.resources.explain_keyframe_max
import memix.feature.video_editor.generated.resources.explain_keyframe_move_blocked
import memix.feature.video_editor.generated.resources.explain_keyframe_move_none
import memix.feature.video_editor.generated.resources.explain_keyframe_none_next
import memix.feature.video_editor.generated.resources.explain_keyframe_none_prev
import memix.feature.video_editor.generated.resources.explain_keyframe_outside
import memix.feature.video_editor.generated.resources.explain_last_clip
import memix.feature.video_editor.generated.resources.explain_layer_order_back
import memix.feature.video_editor.generated.resources.explain_layer_order_front
import memix.feature.video_editor.generated.resources.explain_mask_edge
import memix.feature.video_editor.generated.resources.explain_mask_max
import memix.feature.video_editor.generated.resources.explain_mask_min
import memix.feature.video_editor.generated.resources.explain_mask_none
import memix.feature.video_editor.generated.resources.explain_moment_partly
import memix.feature.video_editor.generated.resources.explain_replay_no_video
import memix.feature.video_editor.generated.resources.explain_replay_too_early
import memix.feature.video_editor.generated.resources.explain_chat_hurried
import memix.feature.video_editor.generated.resources.explain_chat_no_room
import memix.feature.video_editor.generated.resources.explain_countdown_too_few
import memix.feature.video_editor.generated.resources.explain_countdown_too_many
import memix.feature.video_editor.generated.resources.explain_talk_quiet
import memix.feature.video_editor.generated.resources.moment_replay
import memix.feature.video_editor.generated.resources.a11y_spot_followed
import memix.core.ui.generated.resources.tool_censor
import memix.feature.video_editor.generated.resources.a11y_censored
import memix.feature.video_editor.generated.resources.censor_followed
import memix.feature.video_editor.generated.resources.explain_censor_lost
import memix.feature.video_editor.generated.resources.explain_spot_lost
import memix.feature.video_editor.generated.resources.explain_spot_plain
import memix.feature.video_editor.generated.resources.explain_spot_still
import memix.feature.video_editor.generated.resources.spot_face_found
import memix.feature.video_editor.generated.resources.tool_follow
import memix.feature.video_editor.generated.resources.tool_spot
import memix.feature.video_editor.generated.resources.explain_no_sound
import memix.feature.video_editor.generated.resources.explain_overlay_edge
import memix.feature.video_editor.generated.resources.explain_reorder_first
import memix.feature.video_editor.generated.resources.explain_reorder_last
import memix.feature.video_editor.generated.resources.explain_reorder_one
import memix.feature.video_editor.generated.resources.explain_replace_detached
import memix.feature.video_editor.generated.resources.explain_replace_too_short
import memix.feature.video_editor.generated.resources.explain_reverse_long
import memix.feature.video_editor.generated.resources.explain_reverse_space
import memix.feature.video_editor.generated.resources.explain_smooth_long
import memix.feature.video_editor.generated.resources.explain_smooth_space
import memix.feature.video_editor.generated.resources.explain_sound_unreadable
import memix.feature.video_editor.generated.resources.explain_speed_points_max
import memix.feature.video_editor.generated.resources.explain_speed_too_long
import memix.feature.video_editor.generated.resources.explain_speed_too_short
import memix.feature.video_editor.generated.resources.explain_split
import memix.feature.video_editor.generated.resources.explain_sticker_animated_max
import memix.feature.video_editor.generated.resources.explain_text_edge
import memix.feature.video_editor.generated.resources.explain_transition_last
import memix.feature.video_editor.generated.resources.explain_transition_short
import memix.feature.video_editor.generated.resources.explain_zoom_skipped
import memix.feature.video_editor.generated.resources.export_fps
import memix.feature.video_editor.generated.resources.fx_bass
import memix.feature.video_editor.generated.resources.fx_distortion
import memix.feature.video_editor.generated.resources.fx_echo
import memix.feature.video_editor.generated.resources.fx_fade_in
import memix.feature.video_editor.generated.resources.fx_fade_out
import memix.feature.video_editor.generated.resources.fx_fade_too_short
import memix.feature.video_editor.generated.resources.fx_missing_explain
import memix.feature.video_editor.generated.resources.fx_moved_lane_toast
import memix.feature.video_editor.generated.resources.fx_nothing_to_reset
import memix.feature.video_editor.generated.resources.fx_pitch
import memix.feature.video_editor.generated.resources.fx_speed
import memix.feature.video_editor.generated.resources.green_screen_nothing
import memix.feature.video_editor.generated.resources.green_screen_pick_hint
import memix.feature.video_editor.generated.resources.green_screen_pick_miss
import memix.feature.video_editor.generated.resources.keyframe_add
import memix.feature.video_editor.generated.resources.keyframe_added
import memix.feature.video_editor.generated.resources.keyframe_easing
import memix.feature.video_editor.generated.resources.keyframe_on
import memix.feature.video_editor.generated.resources.keyframe_remove
import memix.feature.video_editor.generated.resources.make_video_note
import memix.feature.video_editor.generated.resources.make_video_note_ok
import memix.feature.video_editor.generated.resources.overlay_skipped_toast
import memix.feature.video_editor.generated.resources.picker_overhang_toast
import memix.feature.video_editor.generated.resources.reverse_failed
import memix.feature.video_editor.generated.resources.reverse_preparing
import memix.feature.video_editor.generated.resources.smooth_failed
import memix.feature.video_editor.generated.resources.smooth_preparing
import memix.feature.video_editor.generated.resources.voice_failed
import memix.feature.video_editor.generated.resources.voice_preparing
import memix.feature.video_editor.generated.resources.speed_slow
import memix.feature.video_editor.generated.resources.speed_moved_lane_toast
import memix.feature.video_editor.generated.resources.speed_nothing_to_reset
import memix.feature.video_editor.generated.resources.speed_point_end
import memix.feature.video_editor.generated.resources.templates_editor_hint
import memix.feature.video_editor.generated.resources.toast_export_fps_lowered
import memix.feature.video_editor.generated.resources.toast_export_res_lowered
import memix.feature.video_editor.generated.resources.tool_green_screen
import memix.feature.video_editor.generated.resources.tool_intensity
import memix.feature.video_editor.generated.resources.tool_mask
import memix.feature.video_editor.generated.resources.tool_transition
import memix.feature.video_editor.generated.resources.tool_words
import memix.feature.video_editor.generated.resources.transition_removed_toast
import memix.feature.video_editor.generated.resources.transition_shortened_toast
import memix.feature.video_editor.generated.resources.use_sound_missing_toast
import memix.feature.video_editor.generated.resources.voiceover_at_end_explain
import memix.feature.video_editor.generated.resources.voiceover_busy_toast
import memix.feature.video_editor.generated.resources.voiceover_end_toast
import memix.feature.video_editor.generated.resources.voiceover_interrupted_toast
import memix.feature.video_editor.generated.resources.voiceover_no_space_toast
import memix.feature.video_editor.generated.resources.voiceover_silent_toast
import memix.feature.video_editor.generated.resources.voiceover_stop_first_toast
import memix.feature.video_editor.generated.resources.voiceover_too_short_toast
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The video editor frame (spec P1-04 → Layout): top bar, preview stage, transport row, the timeline (P1-05) and the
 * tool bar (P1-06). The stage and timeline split their shared space 60/40 by window size only, so the preview never
 * jumps while editing.
 *
 * [previewSurface] draws a preview session's picture and [captionStandIn] one caption with the engine's renderer: the
 * composition root passes the engine's, which a feature can't depend on. [onFreeUpSpace] opens the phone's storage manager, asking for the given number of bytes.
 * The picker for Add media and Replace is the app's too: it opens the one in [VideoEditorUiState.mediaPicker]. So is the sound picker ([soundPicker], P3-05).
 */
@Composable
fun VideoEditorScreen(
    state: VideoEditorUiState,
    onIntent: (VideoEditorIntent) -> Unit,
    previewSurface: @Composable (PreviewSession, Modifier) -> Unit,
    captionStandIn: CaptionStandInSlot,
    imageSource: SceneImageSource,
    imageTools: ImageToolRenderer,
    captions: SceneCaptions,
    soundPicker: SoundPickerSlot,
    microphone: MicrophoneHooks,
    onFreeUpSpace: (requestedBytes: Long) -> Unit,
    onAddLook: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // System back closes the editor through the app's own navigation, which saves on the way out. The editor takes
    // back itself while something inside it comes first (a selection clears before the editor closes, spec P1-04 →
    // System back order) or while saving fails, to ask first; an open sheet handles its own back.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = !state.unsavedSheetOpen &&
            (state.textEntry != null || state.fullPreview || state.reorder != null || state.selectedItemId != null || state.clipCrop != null || state.isSaveFailing),
        onBackCompleted = { onIntent(VideoEditorIntent.Back) },
    )
    // The sounds sheet, the import sheet and the Volume panel take back and Escape themselves while they're open.
    val ownsEscape = !state.unsavedSheetOpen && !state.sounds.isOpen && state.effectsSheet == null && state.momentsSheet == null && state.chatSheet == null && state.countdownSheet == null && state.copyLookSheet == null && state.autoCaptions == null && state.translate == null && state.readAloud == null && state.wordsSheet == null && state.looksSheet == null && !state.isImporting && state.exportSheet == null && state.stickerSheet == null
    LifecycleEventEffect(Lifecycle.Event.ON_START) { onIntent(VideoEditorIntent.AppStarted) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onIntent(VideoEditorIntent.AppStopped) }
    // Back from Settings (or the dialog) the permission may have changed; the panel answers without starting a take.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { onIntent(VideoEditorIntent.MicrophoneChecked(microphone.isGranted())) }
    // The phone's own dialog, once, at the first Record tap (spec P3-08 → Permission).
    val askMicrophone = state.voiceover?.askMicrophone == true
    LaunchedEffect(askMicrophone) {
        if (askMicrophone) microphone.request { granted -> onIntent(VideoEditorIntent.MicrophoneAnswered(granted)) }
    }
    // A save needs little room; ask for the import's headroom, so the next import fits too (spec P1-04 → Saving).
    val freeUpSpaceForSave = remember(onFreeUpSpace) { { onFreeUpSpace(ImportMediaUseCase.HEADROOM_BYTES) } }
    val hasCutOut = remember(state.timeline) { state.timeline.tracks.any { track -> track.items.any { it.cutOut || it.hasBodyEffect } } }
    val focusTargets = remember { EditorFocusTargets() }
    val backgroundThumbnails = rememberBackgroundThumbnails(imageSource, state.canvas?.background, onIntent)
    val stickerPictures = remember(imageSource) { StickerPictures(imageSource) }
    val lookTiles = rememberLookTiles(imageTools)
    val transitionTiles = rememberTransitionTiles(imageTools)
    val panelOpen = state.autoCut != null || state.shortClips != null || state.volumePanel != null || state.audioEffects != null || state.cleanUp != null || state.steadyPanel != null || state.eyeContact != null || state.voiceover != null || state.textPanel != null || state.canvasPanel != null || state.overlayPanel != null || state.clipPosition != null || state.greenScreen != null || state.cutOutPanel != null || state.maskPanel != null || state.lookPanel != null || state.effectPanel != null || state.spotPanel != null || state.transitionPanel != null || state.speedPanel != null || state.animatePanel != null || state.keyframeBar?.easingOpen == true
    val sheetOpen = state.sounds.isOpen || state.stickerSheet != null || state.effectsSheet != null || state.momentsSheet != null || state.chatSheet != null || state.countdownSheet != null || state.copyLookSheet != null || state.autoCaptions != null || state.translate != null || state.readAloud != null || state.wordsSheet != null || state.looksSheet != null || state.unsavedSheetOpen || state.exportSheet != null || importSheetShown(state.mediaImport)
    ReturnFocus(state.returnFocus, focusTargets)
    // Typing (spec P1-10 → Typing): the field's words live here, so only the field and the stand-in redraw per key.
    val entry = state.textEntry
    val entryField = remember(entry?.serial) { TextFieldState(entry?.initialText.orEmpty(), TextRange(entry?.initialText.orEmpty().length)) }
    val captionLayer = remember { LayerStageState() }
    val typingFrame = remember { TypingFrame() }
    CancelCaptionGestureOnBack(captionLayer, onIntent)

    Box(
        modifier
            .fillMaxSize()
            .background(MemixColors.canvas)
            // Escape does what system back does (spec P1-04 → Interactions); the open sheet handles its own.
            .onPreviewKeyEvent { event ->
                val goesBack = event.key == Key.Escape && ownsEscape
                if (goesBack && event.type == KeyEventType.KeyUp) onIntent(VideoEditorIntent.Back)
                goesBack
            },
    ) {
        // An open sheet hides the whole editor behind it from TalkBack and the keyboard (P1-08 review, F1).
        Column(
            Modifier
                .fillMaxSize()
                .coveredByModal(sheetOpen)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            if (!state.fullPreview) TopBar(state.canvas, state.canvasPanel, state.textEntry != null, focusTargets, onIntent)
            EditorLayout(
                stage = { PreviewStage(if (state.fullPreview) state.copy(selectedItemId = null) else state, onIntent, previewSurface, captionStandIn, stickerPictures, captionLayer, typingFrame, { entryField.text.toString() }, focusTargets, freeUpSpaceForSave) },
                transport = { TransportRow(state, canEnterFullPreview = state.canPlay && !panelOpen, onIntent) },
                timeline = {
                    Box(Modifier.coveredByModal(panelOpen), propagateMinConstraints = true) {
                        Timeline(
                            state.timeline,
                            state.selectedItemId,
                            state.keyframeBar,
                            state.beatBarOpen,
                            state.selectedBeatUs,
                            state.trimRanges,
                            state.reorder,
                            state.landed,
                            state.revealed,
                            state.preview,
                            state.thumbnails,
                            state.waveforms,
                            state.originalAudio,
                            state.cutOutPercents,
                            state.hiddenTools,
                            focusTargets.addSoundPill,
                            focusTargets.addMediaTile,
                            onIntent,
                        )
                    }
                },
                tools = {
                    Column(Modifier.coveredByModal(panelOpen)) {
                        // Not while a mode has the bar: reorder, keyframes, beats, words.
                        if (state.reorder == null && state.keyframeBar == null && !state.beatBarOpen && state.wordTap == null) {
                            state.quickFill?.let { QuickFillRow(it, backgroundThumbnails, { intent -> onIntent(VideoEditorIntent.Quick(intent)) }) }
                        }
                        ToolBarRegion(state.clipTools, state.toolGroup, state.reorder, state.keyframeBar, state.beatBarOpen, state.findsBeat, state.wordTap, state.preview, state.timeline.isEmpty, hasVideoClip(state), selectedIsMissing(state), selectedIsReversed(state), selectedIsFill(state), selectedIsAnimated(state), selectedIsCutOut(state), selectedHasBodyEffect(state), selectedTakesSpot(state), selectedIsMouth(state), hasOtherMainClip(state), state.canReadAloud, state.hiddenTools, focusTargets, onIntent)
                    }
                },
                panel = {
                    VolumePanel(state.volumePanel, state.originalAudio?.muted == true, onIntent, Modifier.fillMaxSize())
                    AudioEffectsPanel(state.audioEffects, onIntent, Modifier.fillMaxSize())
                    CleanUpPanel(state.cleanUp, onIntent, Modifier.fillMaxSize())
                    SteadyPanel(state.steadyPanel, onIntent, Modifier.fillMaxSize())
                    EyeContactPanel(state.eyeContact, onIntent, Modifier.fillMaxSize())
                    VoiceoverPanel(state.voiceover, microphone, onIntent, Modifier.fillMaxSize())
                    // A keyed item's Position panel reads its place under the playhead, sampled at most ten times a second and only for a keyed item.
                    val panelPlayhead = rememberSampledPlayhead(state.preview, enabled = selectedIsKeyed(state))
                    val panelCaption = selectedCaption(state)
                    TextPanels(state.textPanel, panelCaption?.style, panelCaption?.text.orEmpty(), panelCaption?.let { caption -> { timeUs: Long -> caption.atTime(timeUs).transform } }, panelPlayhead, panelCaption != null && (panelCaption.keyframes.isNotEmpty() || state.keyframeBar?.itemId == panelCaption.itemId), onIntent, Modifier.fillMaxSize())
                    EasingPanel(state.keyframeBar, onIntent, Modifier.fillMaxSize())
                    GreenScreenPanel(state.greenScreen, onIntent, Modifier.fillMaxSize())
                    CutOutPanel(state.cutOutPanel, onIntent, Modifier.fillMaxSize())
                    MaskPanel(state.maskPanel, onIntent, Modifier.fillMaxSize())
                    LookPanel(state.lookPanel, state.importedLooks, lookTiles, onAddLook, onIntent, Modifier.fillMaxSize())
                    EffectPanel(state.effectPanel, onIntent, Modifier.fillMaxSize())
                    SpotPanel(state.spotPanel, state.spotPanel?.let { state.timeline.item(it.itemId)?.censors }.orEmpty(), onIntent, Modifier.fillMaxSize())
                    TransitionPanel(state.transitionPanel, transitionTiles, onIntent, Modifier.fillMaxSize())
                    SpeedPanel(state.speedPanel, onIntent, Modifier.fillMaxSize())
                    AnimatePanel(state.animatePanel, onIntent, Modifier.fillMaxSize())
                    OverlayPanels(state.overlayPanel, state.timeline, imageSource, { timeUs -> selectedOverlayTransform(state, timeUs) }, panelPlayhead, onIntent, Modifier.fillMaxSize())
                    ClipPositionPanel(state.clipPosition, { timeUs -> selectedClipTransform(state, timeUs) }, panelPlayhead, onIntent, Modifier.fillMaxSize())
                    AutoCutPanel(state.autoCut, onIntent, Modifier.fillMaxSize())
                    ShortClipsPanel(state.shortClips, onIntent, Modifier.fillMaxSize())
                    CanvasPanel(state.canvasPanel, state.canvas, backgroundThumbnails, onIntent, Modifier.fillMaxSize())
                },
                entryBar = entry?.let { { TextEntryBar(it, entryField, onChanged = { text -> onIntent(VideoEditorIntent.TextEntryChanged(text)) }, onDone = { onIntent(VideoEditorIntent.TextEntryDone) }, onNext = { onIntent(VideoEditorIntent.TextEntryNext) }) } },
                fullPreview = state.fullPreview,
                timelineMinHeight = timelineMinHeight(),
                // While typing, the layout ends at the keyboard: the entry bar rides on it.
                modifier = Modifier.weight(1f).then(if (entry != null) Modifier.windowInsetsPadding(WindowInsets.ime) else Modifier),
            )
        }
        ClipCropOverlay(state.clipCrop, onIntent, Modifier.fillMaxSize())
        MemeSoundsSheet(state.sounds, !state.timeline.isEmpty, soundPicker, onIntent)
        EffectsSheet(state.effectsSheet, imageTools, onIntent)
        MomentsSheet(state.momentsSheet, imageSource, onIntent)
        ChatSheet(state.chatSheet, onIntent)
        CountdownSheet(state.countdownSheet, onIntent)
        CopyLookSheet(state.copyLookSheet, onIntent)
        AutoCaptionsSheet(state.autoCaptions, microphone, onIntent)
        TranslateSheet(state.translate, onIntent)
        ReadAloudSheet(state.readAloud, onIntent)
        WordsSheet(state.wordsSheet, onIntent)
        StickerSheet(state.stickerSheet, { onIntent(VideoEditorIntent.StickerSheet(it)) }, imageSource)
        LooksSheet(state.looksSheet, captions, onIntent)
        state.mediaImport?.let { EditorImportSheet(it, state.importWording, onIntent, onFreeUpSpace) }
        UnsavedChangesSheet(
            state.unsavedSheetOpen,
            onStay = { onIntent(VideoEditorIntent.StayInEditor) },
            onLeave = { onIntent(VideoEditorIntent.LeaveAnyway) },
            onFreeUpSpace = freeUpSpaceForSave.takeIf { state.canFreeUpSpace },
        )
        ExportSheet(state.exportSheet, state.watermarkAd, state.missingMedia, hasCutOut, onIntent, onFreeUpSpace.takeIf { state.canFreeUpSpace })
    }
}

// The Transition panel's 21 tiles, made from the cut's two frames (spec P4-08 → The Transition panel); emptied when the panel closes.
@Composable
private fun rememberTransitionTiles(imageTools: ImageToolRenderer): TransitionTiles {
    val scope = rememberCoroutineScope()
    return remember(imageTools) { TransitionTiles(imageTools, scope) }
}

// The Filters panel's 21 tiles, made from a frame of the clip (spec P4-07 → The panel); they live as long as the screen and are emptied when the panel closes.
@Composable
private fun rememberLookTiles(imageTools: ImageToolRenderer): FilterThumbnails {
    val scope = rememberCoroutineScope()
    return remember(imageTools) { FilterThumbnails(source = null, tools = imageTools, scope = scope) }
}

/**
 * The small pictures of the Canvas panel's Image swatch, and the watch on the background picture's file: when its thumbnail
 * can't be decoded the editor is told once, so the swatch, the panel and a toast say it is missing (spec P2-12 → States).
 */
@Composable
private fun rememberBackgroundThumbnails(imageSource: SceneImageSource, background: BackgroundUi?, onIntent: (VideoEditorIntent) -> Unit): SceneThumbnails {
    val scope = rememberCoroutineScope()
    val thumbnails = remember(imageSource) { SceneThumbnails(imageSource, scope) }
    DisposableEffect(thumbnails) { onDispose { thumbnails.release() } }
    val path = (background as? BackgroundUi.Image)?.path
    val currentOnIntent by rememberUpdatedState(onIntent)
    LaunchedEffect(path, thumbnails) {
        if (path == null) return@LaunchedEffect
        thumbnails.request(path)
        snapshotFlow { thumbnails.failed(path) }.first { it }
        currentOnIntent(VideoEditorIntent.BackgroundImageUnreadable(path))
    }
    return thumbnails
}

/**
 * The import sheet of Add media, Replace and the background picture (spec P1-06 → Add media: P1-02's sheet over the editor, with its own scrim).
 * It reads the import's progress itself, so only it redraws while copying.
 */
@Composable
private fun EditorImportSheet(mediaImport: EditorMediaImportUi, wording: ImportWording, onIntent: (VideoEditorIntent) -> Unit, onFreeUpSpace: (Long) -> Unit) {
    val importState by mediaImport.state.collectAsState()
    ImportSheet(
        state = importState,
        onIntent = { onIntent(VideoEditorIntent.Import(it)) },
        onPickAgain = { onIntent(VideoEditorIntent.PickAgain) },
        onFreeUpSpace = onFreeUpSpace,
        drawScrim = true,
        wording = wording,
    )
}

/**
 * Whether the import sheet of Add media and Replace is up. Only that answer is read here, so the screen doesn't
 * recompose with each progress step.
 */
@Composable
private fun importSheetShown(mediaImport: EditorMediaImportUi?): Boolean {
    val importState = mediaImport?.state?.collectAsState() ?: return false
    val shown by remember(importState) { derivedStateOf { importState.value.showsSheet } }
    return shown
}

/**
 * Moves focus where [returnFocus] says once a surface has closed: back to the opener of a pick, the sheet or the panel,
 * or to a landed sound's Volume tool (spec P1-06 → Accessibility).
 */
@Composable
private fun ReturnFocus(returnFocus: ReturnFocus?, focusTargets: EditorFocusTargets) {
    LaunchedEffect(returnFocus) {
        val target = returnFocus ?: return@LaunchedEffect
        // One frame, so the control the surface covered, or a tool bar that just swapped in, is laid out. A closing
        // sheet lets focus leave during its exit.
        withFrameNanos { }
        focusTargets.moveTo(target.target)
    }
}

/** The selected caption has an animation: its Animate tool takes the active look (P4-11). */
private fun selectedIsAnimated(state: VideoEditorUiState): Boolean = state.selectedItemId?.let { state.timeline.item(it)?.animation } != null

/** Copy look needs a clip to copy to (L-50). */
private fun hasOtherMainClip(state: VideoEditorUiState): Boolean = state.timeline.tracks.any { it.kind == TrackKind.MAIN_VIDEO && it.items.size > 1 }

/** The selected main clip's file is missing (its thumbnails couldn't find it), so Replace comes first. */
@Composable
private fun selectedIsMissing(state: VideoEditorUiState): Boolean {
    val media = state.selectedItemId?.let { state.timeline.item(it)?.media } ?: return false
    return state.thumbnails?.missingSources?.contains(media) == true
}

private fun selectedIsCutOut(state: VideoEditorUiState): Boolean = state.selectedItemId?.let { state.timeline.item(it)?.cutOut } == true

private fun selectedHasBodyEffect(state: VideoEditorUiState): Boolean = state.selectedItemId?.let { state.timeline.item(it)?.hasBodyEffect } == true

/** Whether the selected effect can happen at a picked spot (L-30). */
private fun selectedTakesSpot(state: VideoEditorUiState): Boolean =
    (state.selectedItemId?.let { state.timeline.item(it)?.label } as? ItemLabel.Effect)?.let { EffectCatalog.takesSpot(it.effectId) } == true

/** The selected sticker is a mouth: it can say a sound (L-38). */
private fun selectedIsMouth(state: VideoEditorUiState): Boolean = state.stickers.firstOrNull { it.itemId == state.selectedItemId }?.let { MouthCatalog.idOf(it.media) } != null

/** The selected clip plays backward: the Reverse tool is on (P4-10). */
private fun selectedIsReversed(state: VideoEditorUiState): Boolean = state.selectedItemId?.let { state.timeline.item(it)?.reversed } == true

/** The selected main clip fills the canvas: its Fill or Fit tool then reads Fit (P4-16). */
private fun selectedIsFill(state: VideoEditorUiState): Boolean = state.mainClips.firstOrNull { it.itemId == state.selectedItemId }?.fit == FrameFit.FILL

/** Whether the main track holds a video clip: the main bar's Speed shows only then (spec P4-09 → Entry and exit). */
private fun hasVideoClip(state: VideoEditorUiState): Boolean =
    state.timeline.tracks.firstOrNull { it.kind == TrackKind.MAIN_VIDEO }?.items?.any { !it.isPhoto } == true

private fun shownRatio(canvas: CanvasUi?, panel: CanvasPanelUi?): String =
    panel?.shownTerms?.lowest()?.toString() ?: canvas?.ratioLabel ?: DEFAULT_RATIO_LABEL

/**
 * Close at the start, the ratio pill in the center of the screen (spec P1-11 → The ratio pill) and Export at the end
 * (spec P1-12, the screen's one primary action). The pill shows a custom ratio in lowest terms, also while its stepper
 * is held. A custom [Layout], not overlapping aligns: the pill stays at the true center until a long Export label (es
 * "Exportar" at 200% font) would cover it, then it moves left to clear its neighbors by `space-2`; Close and Export
 * never move or shrink (spec P1-12 → Export button, at large font).
 */
@Composable
private fun TopBar(canvas: CanvasUi?, canvasPanel: CanvasPanelUi?, typing: Boolean, focusTargets: EditorFocusTargets, onIntent: (VideoEditorIntent) -> Unit) {
    val gap = MemixSpacing.space2
    Layout(
        content = {
            IconButton(MemixIcons.Close, stringResource(UiRes.string.editor_close), { onIntent(VideoEditorIntent.Close) })
            Button(stringResource(UiRes.string.editor_export), { onIntent(VideoEditorIntent.ExportTool) }, variant = ButtonVariant.Primary)
            if (canvas != null) {
                val label = shownRatio(canvas, canvasPanel)
                SettingPill(
                    label,
                    stringResource(UiRes.string.canvas_pill_a11y, label),
                    expanded = canvasPanel != null,
                    onClick = { onIntent(VideoEditorIntent.RatioPill) },
                    modifier = Modifier.focusRequester(focusTargets.ratioPill),
                    // Inert while a caption is typed: the canvas mustn't change under the keyboard (spec P2-03 → Typing).
                    enabled = !typing,
                )
            }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space1),
    ) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val close = measurables[0].measure(loose)
        val export = measurables[1].measure(loose)
        val pill = measurables.getOrNull(2)?.measure(loose)
        val width = constraints.maxWidth
        val height = maxOf(close.height, export.height, pill?.height ?: 0)
        layout(width, height) {
            close.place(0, (height - close.height) / 2)
            export.place(width - export.width, (height - export.height) / 2)
            if (pill != null) {
                val centered = (width - pill.width) / 2
                val rightmost = width - export.width - gapPx - pill.width
                val leftmost = close.width + gapPx
                pill.place(centered.coerceAtMost(rightmost).coerceAtLeast(leftmost), (height - pill.height) / 2)
            }
        }
    }
}

/**
 * Stage on top, transport row, timeline, tool bar at the bottom. The transport row and the tool bar take what they
 * need (both grow at large font sizes); the timeline takes 40% of the rest but never less than [timelineMinHeight],
 * and the stage everything else. A tool [panel] covers exactly the timeline and the tool bar (ToolPanel), so the
 * preview never moves or resizes while it's open.
 */
/**
 * The editor's regions. While typing ([entryBar] not null) only the stage and the entry bar are placed: the stage takes
 * the space above the bar, and the transport row, timeline and tool bar are under the keyboard (spec P1-10 → Typing).
 */
@Composable
private fun EditorLayout(
    stage: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    timeline: @Composable () -> Unit,
    tools: @Composable () -> Unit,
    panel: @Composable () -> Unit,
    entryBar: (@Composable () -> Unit)?,
    fullPreview: Boolean,
    timelineMinHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(stage, transport, timeline, tools, panel, entryBar ?: {}), modifier) { parts, constraints ->
        val (stageParts, transportParts, timelineParts, toolParts, panelParts) = parts
        val entryParts = parts[ENTRY_BAR_SLOT]
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = Constraints(minWidth = width, maxWidth = width)
        val entry = entryParts.firstOrNull()?.measure(loose)
        if (entry != null) {
            val stageHeight = (height - entry.height).coerceAtLeast(0)
            val stageBox = stageParts.first().measure(Constraints.fixed(width, stageHeight))
            return@Layout layout(width, height) {
                stageBox.place(0, 0)
                entry.place(0, stageHeight)
            }
        }
        val transportRow = transportParts.first().measure(loose)
        // The full-screen preview (L-15): the stage takes the timeline's and the tool bar's space; they keep their state, not placed.
        if (fullPreview) {
            val stageHeight = (height - transportRow.height).coerceAtLeast(0)
            val stageBox = stageParts.first().measure(Constraints.fixed(width, stageHeight))
            return@Layout layout(width, height) {
                stageBox.place(0, 0)
                transportRow.place(0, stageHeight)
            }
        }
        val toolBar = toolParts.first().measure(loose)
        val sharedHeight = (height - transportRow.height - toolBar.height).coerceAtLeast(0)
        val timelineHeight = max((sharedHeight * TIMELINE_SHARE).roundToInt(), timelineMinHeight.roundToPx()).coerceAtMost(sharedHeight)
        val stageHeight = sharedHeight - timelineHeight
        val stageBox = stageParts.first().measure(Constraints.fixed(width, stageHeight))
        val timelineBox = timelineParts.first().measure(Constraints.fixed(width, timelineHeight))
        val timelineTop = stageHeight + transportRow.height
        // Nothing to measure while the panel is closed: its slot emits no layout then.
        val panelBoxes = panelParts.map { it.measure(Constraints.fixed(width, (height - timelineTop).coerceAtLeast(0))) }
        layout(width, height) {
            stageBox.place(0, 0)
            transportRow.place(0, stageHeight)
            timelineBox.place(0, timelineTop)
            toolBar.place(0, timelineTop + timelineHeight)
            panelBoxes.forEach { it.place(0, timelineTop) }
        }
    }
}

@Composable
private fun PreviewStage(
    state: VideoEditorUiState,
    onIntent: (VideoEditorIntent) -> Unit,
    previewSurface: @Composable (PreviewSession, Modifier) -> Unit,
    captionStandIn: CaptionStandInSlot,
    stickerPictures: StickerPictures,
    captionLayer: LayerStageState,
    typingFrame: TypingFrame,
    entryText: () -> String,
    focusTargets: EditorFocusTargets,
    onFreeUpSpace: () -> Unit,
) {
    val canvas = state.canvas
    val playLabel = stringResource(if (state.isPlaying) Res.string.editor_pause else Res.string.editor_play)
    val previewLabel = canvas?.let { stringResource(Res.string.editor_preview_a11y, it.ratioLabel) }.orEmpty()
    // A tap anywhere on the stage plays or pauses; screen readers hear one node, "Preview, 9:16", whose action is
    // "Play" or "Pause". With nothing to play (empty draft, preview error) the stage takes no taps and has no action.
    val playOnTap = if (state.canPlay) {
        Modifier.clickable(interactionSource = null, indication = null, onClickLabel = playLabel) { onIntent(VideoEditorIntent.PlayPause) }
    } else {
        Modifier
    }
    val visibleCaptions = rememberVisibleCaptions(state.captions, state.preview)
    // A keyed overlay or caption follows its keyframes under the playhead: read in draw and layout lambdas only, never in composition.
    val playheadState = state.preview?.positionUs?.collectAsState()
    val playheadUs: () -> Long = remember(playheadState) { { playheadState?.value ?: 0L } }
    // Overlays left out of the preview are on their lane only: no frame, handle, touch area, node or picture on the stage.
    val stageOverlays = remember(state.overlays, state.skippedOverlayIds) { state.overlays.filter { it.itemId !in state.skippedOverlayIds }.toImmutableList() }
    val visibleOverlays = rememberVisibleOverlays(stageOverlays, state.preview, state.thumbnails)
    val visibleStickers = rememberVisibleStickers(state.stickers, state.preview)
    // The selected main clip takes the stage's gestures (spec P4-16 D4) while the playhead is inside it: a clip that isn't selected can't be moved by accident.
    val selectedMainClip = rememberSelectedMainClip(state.mainClips, state.selectedItemId, state.preview)
    // A traversal group, so screen readers reach the save banner before the preview (spec P1-04 → Accessibility).
    // Clipped, so a caption's frame and its TalkBack bounds never draw over the top bar, transport row or entry bar
    // (P1-10 review M1).
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(MemixColors.stage).semantics { isTraversalGroup = true }) {
        val frame = rememberCanvasFrame(canvas, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), typing = state.textEntry != null, captionLayer, typingFrame)
        // With the Canvas panel open, a tap anywhere on the stage plays or pauses, even over a caption (spec P1-11).
        // With the Mask panel open, the stage's touches edit the mask, not the clip (spec P4-03b → The mask on the stage).
        val gesturesOn = canvas != null && state.textEntry == null && state.stage == StageContent.VIDEO && state.canvasPanel == null && state.maskPanel == null && state.spotPanel == null && !state.fullPreview
        Box(
            Modifier
                .matchParentSize()
                .then(playOnTap)
                // Inside the stage's tap, so a touch on a caption is the caption's (spec P1-10 → On the preview).
                .stageGestures(gesturesOn, captionLayer, selectedMainClip, visibleOverlays, visibleStickers, visibleCaptions, playheadUs, state, onIntent)
                .clearAndSetSemantics { contentDescription = previewLabel },
        ) {
            if (canvas != null) {
                CanvasFrame(frame) {
                    state.preview?.let { previewSurface(it.session, Modifier.fillMaxSize()) }
                    // Takes taps off the player's own view, so they reach the stage.
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {})
                    when {
                        // The empty frame until the first picture: static, no spinner (spec P1-04 → Preview stage).
                        state.stage == StageContent.OPENING -> Box(Modifier.fillMaxSize().background(MemixColors.surfaceRaised))
                        // No picture of the wrong shape after a ratio change, and an empty project: the canvas background
                        // (black for blur) fills the frame (spec P1-11 → States).
                        state.pictureOutOfShape || state.stage == StageContent.EMPTY -> Box(Modifier.fillMaxSize().background(backgroundColorOf(canvas)))
                    }
                }
            }
        }
        if (canvas != null) {
            FrameEdge({ frame }, visible = state.canvasPanel != null || captionLayer.gesture != null || state.maskPanel?.mask != null)
            // Under the captions, which are in front of every overlay (spec P4-01b → Rendering rules).
            OverlayLayer(
                captionLayer,
                canvas,
                visibleOverlays.value,
                stageOverlays,
                // The overlay's white frame and handle go while the eyedropper is on (spec P4-04 → The selected item on the stage).
                state.selectedItemId.takeUnless { state.greenScreen?.picking == true },
                state.overlayStandIn,
                state.hiddenOverlayId,
                state.overlayFrames,
                state.preview,
                focusTargets.selectedOverlay,
                interactive = state.canvasPanel == null && state.textEntry == null && state.maskPanel == null && state.spotPanel == null && !state.fullPreview,
                playheadUs = playheadUs,
                onIntent = onIntent,
            )
            // Over the overlays and under the captions (spec P4-12 → The sticker on the timeline).
            StickerLayer(
                captionLayer,
                canvas,
                visibleStickers.value,
                state.stickers,
                state.selectedItemId,
                state.stickerStandIn,
                stickerPictures,
                state.preview,
                focusTargets.selectedSticker,
                interactive = state.canvasPanel == null && state.textEntry == null && state.maskPanel == null && state.spotPanel == null && !state.fullPreview,
                playheadUs = playheadUs,
                onIntent = onIntent,
            )
            // Under the overlays and captions in front of it, which take a touch first (spec P4-16 → The selected main clip on the preview).
            MainClipLayer(captionLayer, canvas, selectedMainClip.value, interactive = state.canvasPanel == null && state.textEntry == null && state.maskPanel == null && state.spotPanel == null && state.greenScreen?.picking != true, playheadUs = playheadUs)
            CaptionLayer(
                captionLayer,
                canvas,
                visibleCaptions.value,
                state.selectedItemId,
                state.textEntry,
                entryText,
                state.captionStandIn,
                state.captionMeasure,
                captionStandIn,
                focusTargets.selectedCaption,
                interactive = state.canvasPanel == null && state.spotPanel == null && !state.fullPreview,
                playheadUs = playheadUs,
                onIntent = onIntent,
            )
            // The eyedropper (spec P4-04 → Pick mode) takes every touch on the preview, over the clips and captions.
            state.greenScreen?.takeIf { it.picking }?.let { PickLayer(frame, it.colorAt, onIntent) }
            // The brush (spec P4-13 → Brush tab): while the Brush tab of a ready cut-out is open, one finger paints over the clips and captions.
            state.cutOutPanel?.takeIf { it.tab == CutOutTab.BRUSH && it.phase == CutOutPhase.Ready }?.let { BrushLayer(frame, it, onIntent) }
            // The mask's frame and handles, over the clips and captions, only while its panel is open and a shape is picked.
            state.maskPanel?.let { MaskStage(it, canvas, frame, playheadUs, state.canPlay, onIntent) }
            // The square of Pick a spot, over everything too, while its panel is open (L-30).
            state.spotPanel?.let { SpotStage(it, frame, onIntent) }
            FrameMessage(state.stage, frame, onRetry = { onIntent(VideoEditorIntent.RetryPreview) })
        }
        // The Checkerboard view shows this clip alone: a quiet pill at the stage's top says so, above the toasts (spec P4-13 amendments).
        val alone = state.cutOutPanel?.takeIf { it.phase == CutOutPhase.Ready && it.view == CutOutView.CHECKERBOARD }
        val pillHeight = with(LocalDensity.current) { MemixTheme.type.label.lineHeight.toDp() } + MemixSpacing.space1 * 2
        FadingToast(alone) { ViewNote(Modifier.align(Alignment.TopCenter).padding(top = MemixSpacing.space2)) }
        StageMessages(
            state,
            onIntent,
            onFreeUpSpace,
            Modifier.align(Alignment.TopCenter).padding(top = if (alone != null) pillHeight + MemixSpacing.space2 else 0.dp).semantics { traversalIndex = -1f },
        )
    }
}

/** The selected main clip while the playhead is inside it; the stage recomposes only when that changes, not every frame. */
@Composable
private fun rememberSelectedMainClip(clips: ImmutableList<MainClipUi>, selectedItemId: String?, preview: EditorPreview?): State<MainClipUi?> {
    val position = preview?.positionUs?.collectAsState()
    return remember(clips, selectedItemId, position) {
        derivedStateOf {
            val clip = clips.firstOrNull { it.itemId == selectedItemId } ?: return@derivedStateOf null
            clip.takeIf { it.isShownAt(position?.value ?: 0L) }
        }
    }
}

/** The stickers shown at the preview's time, back to front; the stage recomposes only when that set changes, not every frame. */
@Composable
private fun rememberVisibleStickers(stickers: ImmutableList<StickerUi>, preview: EditorPreview?): State<List<StickerUi>> {
    val position = preview?.positionUs?.collectAsState()
    return remember(stickers, position) {
        derivedStateOf {
            val timeUs = position?.value ?: 0L
            stickers.filter { it.isShownAt(timeUs) }
        }
    }
}

/** The captions shown at the preview's time; the stage recomposes only when that set changes, not every frame. */
@Composable
private fun rememberVisibleCaptions(captions: ImmutableList<CaptionUi>, preview: EditorPreview?): State<List<CaptionUi>> {
    val position = preview?.positionUs?.collectAsState()
    return remember(captions, position) {
        derivedStateOf {
            val timeUs = position?.value ?: 0L
            captions.filter { it.isShownAt(timeUs) }
        }
    }
}

/**
 * The overlays shown at the preview's time, back to front, without those whose file is missing (they aren't drawn, so nothing
 * on the stage stands for them); the stage recomposes only when that set changes, not every frame.
 */
@Composable
private fun rememberVisibleOverlays(overlays: ImmutableList<OverlayUi>, preview: EditorPreview?, thumbnails: TimelineThumbnails?): State<List<OverlayUi>> {
    val position = preview?.positionUs?.collectAsState()
    return remember(overlays, position, thumbnails) {
        derivedStateOf {
            val timeUs = position?.value ?: 0L
            val missing = thumbnails?.missingSources.orEmpty()
            overlays.filter { it.isShownAt(timeUs) && it.media !in missing }
        }
    }
}

/**
 * The canvas frame on a stage [stageWidth] × [stageHeight]: the largest rectangle of the canvas ratio, `space-2` in from
 * every side. While typing it never gets bigger, and doesn't move, than it was before (spec P1-10 → Typing).
 */
@Composable
private fun rememberCanvasFrame(
    canvas: CanvasUi?,
    stageWidth: Float,
    stageHeight: Float,
    typing: Boolean,
    layer: LayerStageState,
    typingFrame: TypingFrame,
): CanvasFrameRect {
    val inset = with(LocalDensity.current) { MemixSpacing.space2.toPx() }
    val normalHeight = typingFrame.normalStageHeight
    val areaHeight = if (typing && normalHeight > 0f) min(stageHeight, normalHeight) else stageHeight
    val frame = canvas?.let { CanvasFrameRect.fit(stageWidth, areaHeight, it.aspectRatio, inset) } ?: CanvasFrameRect.Empty
    SideEffect {
        if (!typing) typingFrame.normalStageHeight = stageHeight
        layer.frame = frame
        layer.stageWidth = stageWidth
        layer.stageHeight = stageHeight
    }
    return frame
}

private fun Modifier.stageGestures(
    enabled: Boolean,
    layer: LayerStageState,
    mainClip: State<MainClipUi?>,
    overlays: State<List<OverlayUi>>,
    stickers: State<List<StickerUi>>,
    captions: State<List<CaptionUi>>,
    playheadUs: () -> Long,
    state: VideoEditorUiState,
    onIntent: (VideoEditorIntent) -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val sizes = remember(density) {
        with(density) { LayerTouchSizes(MemixSize.touchTarget.toPx(), MemixSpacing.space1.toPx(), MemixSpacing.space2.toPx(), MemixSize.canvasHandleSize.toPx() / 2) }
    }
    val selected by rememberUpdatedState(state.selectedItemId)
    val canvasWidth by rememberUpdatedState(state.canvas?.widthPx ?: 0)
    val currentOnIntent by rememberUpdatedState(onIntent)
    val currentHaptics by rememberUpdatedState(haptics)
    // The visible lists are derived states that are made again with every project change, so the gesture reads them through these holders: a
    // pointerInput block started once would keep the first ones (a new overlay would not be hit).
    val currentMainClip by rememberUpdatedState(mainClip)
    val currentOverlays by rememberUpdatedState(overlays)
    val currentStickers by rememberUpdatedState(stickers)
    val currentCaptions by rememberUpdatedState(captions)
    val currentPlayheadUs by rememberUpdatedState(playheadUs)
    val isOverlay = { layerId: String -> currentOverlays.value.any { it.itemId == layerId } }
    val isSticker = { layerId: String -> currentStickers.value.any { it.itemId == layerId } }
    val isMainClip = { layerId: String -> currentMainClip.value?.itemId == layerId }
    val events = remember { StageGestureEvents(isOverlay, isSticker, isMainClip) { currentOnIntent(it) } }
    pointerInput(layer, sizes) {
        // Back to front: the overlays, then the captions in front of them, so a touch finds a caption first (spec P4-01b → Gestures).
        detectLayerGestures(layer, { currentTargets(currentMainClip.value, currentOverlays.value, currentStickers.value, currentCaptions.value, currentPlayheadUs()) }, { selected }, { canvasWidth }, sizes, { currentHaptics }, events)
    }
}

// Back to front, each as it looks under the playhead, so a gesture starts from where a keyed item is drawn.
private fun currentTargets(mainClip: MainClipUi?, overlays: List<OverlayUi>, stickers: List<StickerUi>, captions: List<CaptionUi>, timeUs: Long): List<GestureTarget> {
    val targets = ArrayList<GestureTarget>(overlays.size + stickers.size + captions.size + 1)
    // Behind everything: a touch finds a caption or an overlay first, then the selected main clip (spec P4-16 → Gestures).
    if (mainClip != null) targets += mainClip.atTime(timeUs)
    for (overlay in overlays) targets += overlay.atTime(timeUs)
    for (sticker in stickers) targets += sticker.atTime(timeUs)
    for (caption in captions) targets += caption.atTime(timeUs)
    return targets
}

/** The stage's gestures as the video editor's intents for captions and overlays; [isOverlay] says which a layer id is. */
private class StageGestureEvents(
    private val isOverlay: (String) -> Boolean,
    private val isSticker: (String) -> Boolean,
    private val isMainClip: (String) -> Boolean,
    private val onIntent: (VideoEditorIntent) -> Unit,
) : LayerGestureEvents {
    // A tap on the selected main clip is a tap on the stage: it plays or pauses.
    override fun onTap(layerId: String) = onIntent(
        when {
            isMainClip(layerId) -> VideoEditorIntent.ClipTapped
            isOverlay(layerId) -> VideoEditorIntent.OverlayTapped(layerId)
            isSticker(layerId) -> VideoEditorIntent.StickerTapped(layerId)
            else -> VideoEditorIntent.CaptionTapped(layerId)
        },
    )

    override fun onStarted(layerId: String) = onIntent(
        when {
            isMainClip(layerId) -> VideoEditorIntent.ClipGestureStarted(layerId)
            isOverlay(layerId) -> VideoEditorIntent.OverlayGestureStarted(layerId)
            isSticker(layerId) -> VideoEditorIntent.StickerGestureStarted(layerId)
            else -> VideoEditorIntent.CaptionGestureStarted(layerId)
        },
    )

    // Only a main clip is drawn live by the preview while the fingers move; overlays and captions have the editor's stand-ins.
    override fun onMoved(layerId: String, transform: Transform) {
        if (isMainClip(layerId)) onIntent(VideoEditorIntent.ClipGestureMoved(layerId, transform))
    }

    override fun onEnded(layerId: String, transform: Transform) = onIntent(
        when {
            isMainClip(layerId) -> VideoEditorIntent.ClipGestureEnded(layerId, transform)
            isOverlay(layerId) -> VideoEditorIntent.OverlayGestureEnded(layerId, transform)
            isSticker(layerId) -> VideoEditorIntent.StickerGestureEnded(layerId, transform)
            else -> VideoEditorIntent.CaptionGestureEnded(layerId, transform)
        },
    )

    // Nothing in a video is locked.
    override fun onLockedTouch(layerId: String) = Unit
}

/** The stage height before typing began; typing keeps the frame inside it (spec P1-10 → Typing). */
private class TypingFrame {
    var normalStageHeight = 0f
}

/** System back during a gesture on a caption cancels it: the caption goes back to where it was (spec P1-04 back order). */
@Composable
private fun CancelCaptionGestureOnBack(layer: LayerStageState, onIntent: (VideoEditorIntent) -> Unit) {
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = layer.gesture != null,
        onBackCompleted = {
            layer.gesture?.cancelled = true
            layer.gesture = null
            onIntent(VideoEditorIntent.StageGestureCancelled)
        },
    )
}

/** The preview's position, refreshed at most ten times a second while [enabled]; for panels that show a keyed item's values under the playhead. */
@OptIn(FlowPreview::class)
@Composable
private fun rememberSampledPlayhead(preview: EditorPreview?, enabled: Boolean): State<Long> {
    val sampled = remember(preview) { mutableLongStateOf(preview?.positionUs?.value ?: 0L) }
    LaunchedEffect(preview, enabled) {
        if (!enabled || preview == null) return@LaunchedEffect
        sampled.longValue = preview.positionUs.value
        preview.positionUs.sample(PANEL_REFRESH).collect { sampled.longValue = it }
    }
    return sampled
}

private val PANEL_REFRESH = 100.milliseconds

/** The selected overlay's place as the Position panel shows it: a held arrow's or a commit's stand-in while one is on its way. */
private fun selectedIsKeyed(state: VideoEditorUiState): Boolean {
    val itemId = state.selectedItemId ?: return false
    if (state.keyframeBar?.itemId == itemId) return true
    return state.overlays.firstOrNull { it.itemId == itemId }?.keyframes?.isNotEmpty() == true ||
        state.stickers.firstOrNull { it.itemId == itemId }?.keyframes?.isNotEmpty() == true ||
        state.mainClips.firstOrNull { it.itemId == itemId }?.keyframes?.isNotEmpty() == true ||
        state.captions.firstOrNull { it.itemId == itemId }?.keyframes?.isNotEmpty() == true
}

/** The selected main clip's framing as its Position panel shows it, from its keyframes at [playheadUs] when it has them. */
private fun selectedClipTransform(state: VideoEditorUiState, playheadUs: Long): Transform? {
    val itemId = state.clipPosition?.itemId ?: return null
    return state.mainClips.firstOrNull { it.itemId == itemId }?.atTime(playheadUs)?.transform
}

private fun selectedOverlayTransform(state: VideoEditorUiState, playheadUs: Long): Transform? {
    val itemId = state.selectedItemId ?: return null
    state.stickerStandIn?.takeIf { it.itemId == itemId }?.let { return it.transform }
    state.stickers.firstOrNull { it.itemId == itemId }?.let { return it.atTime(playheadUs).transform }
    return state.overlayStandIn?.takeIf { it.itemId == itemId }?.transform ?: state.overlays.firstOrNull { it.itemId == itemId }?.atTime(playheadUs)?.transform
}

/** The selected caption as its panels show it: the stand-in's values while a hold or a commit is on its way. */
private fun selectedCaption(state: VideoEditorUiState): CaptionUi? {
    val itemId = state.selectedItemId ?: return null
    return state.captionStandIn?.takeIf { it.itemId == itemId } ?: state.captions.firstOrNull { it.itemId == itemId }
}

/** The canvas background as the frame shows it without a picture: the color, or black for blur. User content, not chrome. */
private fun backgroundColorOf(canvas: CanvasUi): Color = (canvas.background as? BackgroundUi.Solid)?.let { Color(it.argb.toInt()) } ?: MemixColors.stage

/** What the frame says instead of a picture; drawn over the stage's tap area so its button can be pressed. */
@Composable
private fun FrameMessage(stage: StageContent, frame: CanvasFrameRect, onRetry: () -> Unit) {
    when (stage) {
        StageContent.ERROR -> CanvasFrame(frame) { PreviewError(onRetry) }
        // The frame has no picture and the canvas is black like the stage, so the message takes the stage's whole width
        // (P1-16 review, P6): Hindi at 200% isn't cut.
        StageContent.EMPTY -> Box(Modifier.fillMaxSize().padding(MemixSpacing.space2)) { EmptyDraft() }
        StageContent.OPENING, StageContent.VIDEO -> Unit
    }
}

// `surface`, not `surface-raised`: the Secondary button's own fill is `surface-raised` and would lose its shape.
@Composable
private fun PreviewError(onRetry: () -> Unit) {
    CenteredMessage(Modifier.background(MemixColors.surface)) {
        Text(stringResource(Res.string.editor_preview_error_body), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        Button(stringResource(Res.string.editor_preview_retry), onRetry)
    }
}

// The canvas background shows behind it (spec P1-11 → States, "Empty project").
@Composable
private fun EmptyDraft() {
    CenteredMessage {
        Text(stringResource(Res.string.editor_empty_title), MemixTheme.type.title, textAlign = TextAlign.Center)
        // The Add media tool and the tile below are the way on (spec P1-04 → States, with P1-16).
        Text(stringResource(Res.string.editor_empty_body_add), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
    }
}

// Scrolls rather than cutting text off in a small frame at large font sizes.
@Composable
private fun CenteredMessage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MemixSpacing.space3),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

/**
 * The save banner, else the latest toast, `space-2` below the top of the stage. They never stack: a toast under the
 * banner is spoken to screen readers only (spec P1-04 → Saving).
 */
@Composable
private fun StageMessages(
    state: VideoEditorUiState,
    onIntent: (VideoEditorIntent) -> Unit,
    onFreeUpSpace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val toast = state.toast
    if (toast != null) ToastTimer(toast, onTimedOut = { onIntent(VideoEditorIntent.ToastTimedOut(it)) })
    val banner = state.saveBanner
    // The one-time note after Make it a video meme waits while a toast that explains something (a sound that can't be read) has the slot.
    VideoMemeNoteTimer(state.videoMemeNote, onTimedOut = { onIntent(VideoEditorIntent.DismissVideoMemeNote) })
    val noteShown = state.videoMemeNote && banner == null
    val ratioLabel = shownRatio(state.canvas, state.canvasPanel)
    val shownToast = toast?.takeIf { banner == null && !it.isSpokenOnly }
    // The quietest message: only when nothing else is in the slot, and never announced (spec P1-06 → Preview catching up).
    val updatingShown = state.previewUpdating && banner == null && shownToast == null
    Box(modifier.padding(top = MemixSpacing.space2, start = MemixSpacing.space4, end = MemixSpacing.space4)) {
        // Scrolls rather than cutting a message off when a large font makes it taller than a small stage.
        Box(Modifier.verticalScroll(rememberScrollState())) {
            FadingToast(banner) { problem ->
                SaveBanner(
                    problem,
                    onFreeUpSpace = onFreeUpSpace.takeIf { state.canFreeUpSpace },
                    onDismiss = { onIntent(VideoEditorIntent.DismissSaveBanner) },
                )
            }
            val freeUpLabel = stringResource(UiRes.string.import_free_up_space)
            FadingToast(shownToast) { shown ->
                // A full phone offers the way out right on the toast (spec P4-13 amendments: Free up space), where the phone has a storage screen to open.
                val freeUp = ToastAction(freeUpLabel) { onFreeUpSpace() }.takeIf { state.canFreeUpSpace && (shown.message as? ToastMessage.Explain)?.explanation == Explanation.CUTOUT_SPACE }
                Toast(toastText(shown.message, ratioLabel), Modifier.spokenAs(spokenText(shown.message)), action = freeUp)
            }
            FadingToast((noteShown && shownToast == null).takeIf { it }) {
                Toast(
                    stringResource(Res.string.make_video_note),
                    action = ToastAction(stringResource(Res.string.make_video_note_ok)) { onIntent(VideoEditorIntent.DismissVideoMemeNote) },
                )
            }
            // The Green screen panel's own line (spec P4-04 → States): how to pick, a miss, or "nothing to remove"; the one stage slot, under any toast.
            FadingToast(state.greenScreen?.hint?.takeIf { banner == null && shownToast == null }) { hint -> Toast(greenScreenHintText(hint)) }
            FadingToast(if (updatingShown) PreviewUpdating else null) { Toast(stringResource(Res.string.editor_preview_updating), announce = false) }
            // "Reversing 40%" (spec P4-10 → Preparing the reversed picture), "Smoothing 40%" (L-59) or "Finding the voice 40%" (L-61): after a second, in the same one slot, under every other
            // message; its percent is announced by the spoken-only toasts every 25%, so the line itself is silent.
            val preparing = CopyKind.entries.firstOrNull { it in state.copyPercents }
            var lastPercent by remember { mutableIntStateOf(0) }
            if (preparing != null) lastPercent = state.copyPercents.getValue(preparing)
            FadingToast(preparing?.takeIf { banner == null && shownToast == null && !updatingShown }) { kind -> Toast(stringResource(preparingText(kind), lastPercent), announce = false) }
            // "Removing background 40%" (spec P4-13 → Status in the stage's one slot): after a second of work, only while the panel is closed, under the Reverse line; spoken every quarter by the editor.
            val removing = state.cutOutPercent
            var lastRemovedPercent by remember { mutableIntStateOf(0) }
            if (removing != null) lastRemovedPercent = removing
            val slotFree = banner == null && shownToast == null && !updatingShown && preparing == null
            FadingToast(if (removing != null && state.cutOutPanel == null && slotFree) CutOutStatus else null) { Toast(stringResource(Res.string.cutout_video_working, lastRemovedPercent), announce = false) }
        }
        // A new node per toast, so the same text twice ("Undo: Trim") is announced twice.
        if (toast != null && toast.isSpokenOnly) key(toast.id) { SpokenOnly(toastText(toast.message, ratioLabel)) }
        SavedAgainAnnouncement(state.savedAgainCount)
    }
}

@Composable
private fun maskStepText(message: ToastMessage.MaskStepped): String = when (message.reading) {
    MaskReading.WIDTH -> stringResource(Res.string.a11y_mask_width, message.value)
    MaskReading.HEIGHT -> stringResource(Res.string.a11y_mask_height, message.value)
    MaskReading.ROTATION -> stringResource(Res.string.a11y_mask_rotation, message.value)
}

@Composable
private fun greenScreenHintText(hint: GreenScreenHint): String = stringResource(
    when (hint) {
        GreenScreenHint.PICK -> Res.string.green_screen_pick_hint
        GreenScreenHint.PICK_MISS -> Res.string.green_screen_pick_miss
        GreenScreenHint.NOTHING -> Res.string.green_screen_nothing
    },
)

/** The note stays [VIDEO_MEME_NOTE_MILLIS], or longer when the user's "Time to take action" setting asks for it (the Got it button ends it sooner). */
@Composable
private fun VideoMemeNoteTimer(shown: Boolean, onTimedOut: () -> Unit) {
    val accessibilityManager = LocalAccessibilityManager.current
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        delay(recommendedTimeoutMillis(accessibilityManager, VIDEO_MEME_NOTE_MILLIS))
        onTimedOut()
    }
}

private const val VIDEO_MEME_NOTE_MILLIS = 8_000L

/** A transition shortened or removed by another edit says so for three seconds (spec P4-08 → States). */
private const val TRANSITION_TOAST_MILLIS = 3_000L

/**
 * Hides [toast] after its time: 2 s for what happened, 4 s for an explanation, or longer when the user's "Time to
 * take action" setting asks for it. It runs even while the save banner hides the toast.
 */
@Composable
private fun ToastTimer(toast: EditorToast, onTimedOut: (id: Long) -> Unit) {
    val accessibilityManager = LocalAccessibilityManager.current
    LaunchedEffect(toast.id) {
        val baseMillis = when (toast.message) {
            is ToastMessage.Undone, is ToastMessage.Redone, is ToastMessage.Edited, ToastMessage.FreezeAdded, is ToastMessage.CopyReady, is ToastMessage.CopyProgress, ToastMessage.CutOutReady, is ToastMessage.CutOutProgress, is ToastMessage.ReorderPosition, is ToastMessage.SoundAdded, is ToastMessage.SoundZoomAdded, ToastMessage.QuickCaptionAdded, is ToastMessage.BeatAdded, is ToastMessage.BeatsAdded,
            is ToastMessage.MediaAdded, ToastMessage.OverlayAdded, ToastMessage.EffectAdded, is ToastMessage.MomentAdded, is ToastMessage.ChatAdded, is ToastMessage.CountdownAdded, is ToastMessage.LookCopied, is ToastMessage.WordsAdded, ToastMessage.SpotOnFace, ToastMessage.SpotFollowed, ToastMessage.Censored, ToastMessage.CensorFollowed, ToastMessage.Reframed, ToastMessage.LookApplied, is ToastMessage.OverlayOpacity, is ToastMessage.OverlayLayer, ToastMessage.NothingToReset, ToastMessage.CropApplied, ToastMessage.AudioEffectsReset, is ToastMessage.VoiceoverAdded, is ToastMessage.TextAdded, is ToastMessage.StickerAdded, is ToastMessage.TextTransformed, is ToastMessage.TextPositioned, is ToastMessage.MaskStepped, is ToastMessage.KeyframeAdded, is ToastMessage.KeyframePicked, ToastMessage.GreenScreenPicked, ToastMessage.KeyframeRemoved, is ToastMessage.EasingChanged,
            -> WHAT_HAPPENED_TOAST_MILLIS
            is ToastMessage.RatioStepped, ToastMessage.ExportStopped, ToastMessage.BackgroundImageSet, ToastMessage.BackgroundImageRemoved -> WHAT_HAPPENED_TOAST_MILLIS
            is ToastMessage.TransitionSettled -> TRANSITION_TOAST_MILLIS
            is ToastMessage.ShortClipsMade, is ToastMessage.CaptionsWritten, is ToastMessage.CaptionsTranslated, is ToastMessage.ReadAloud, ToastMessage.LookNotRead, is ToastMessage.ExportFrameRateLowered, is ToastMessage.ExportResolutionLowered, is ToastMessage.ExportCantDo,
            is ToastMessage.ExportShapeCantDo,
            -> EXPLANATION_TOAST_MILLIS
            // An unexpected move, so it stays as long as an explanation.
            ToastMessage.KeyframesOn, ToastMessage.MissingMedia, ToastMessage.MissingOverlay, ToastMessage.OverlaysSkipped, is ToastMessage.Explain, is ToastMessage.ReplaceTooShort, ToastMessage.CutOutMainHint, ToastMessage.CutOutRedo, ToastMessage.LayersMoved, ToastMessage.SoundMovedLane, ToastMessage.SpeedMovedLane, is ToastMessage.SoundPastEnd, is ToastMessage.BackgroundMissing -> EXPLANATION_TOAST_MILLIS
        }
        delay(recommendedTimeoutMillis(accessibilityManager, baseMillis))
        onTimedOut(toast.id)
    }
}

// What a screen reader hears when it differs from the words on the toast: the landing before the trim-or-move advice.
@Composable
private fun spokenText(message: ToastMessage): String? = when (message) {
    is ToastMessage.SoundPastEnd -> soundAddedText(message.title, message.atUs) + " " + stringResource(Res.string.picker_overhang_toast)
    else -> null
}

// "{name} added at {time}", or without the name when the sound has none (a sound the catalog copy doesn't know).
@Composable
private fun soundAddedText(title: LocalizedText?, atUs: Long): String {
    val name = title?.inLanguage(appLanguageCode()).orEmpty()
    return if (name.isBlank()) stringResource(Res.string.a11y_sound_added_unnamed, spokenTime(atUs))
    else stringResource(Res.string.a11y_sound_added, name, spokenTime(atUs))
}

@Composable
private fun soundZoomAddedText(title: LocalizedText?, atUs: Long): String {
    val name = title?.inLanguage(appLanguageCode()).orEmpty()
    return if (name.isBlank()) stringResource(Res.string.a11y_sound_zoom_added_unnamed, spokenTime(atUs))
    else stringResource(Res.string.a11y_sound_zoom_added, name, spokenTime(atUs))
}

private fun Modifier.spokenAs(text: String?): Modifier = if (text == null) this else semantics { contentDescription = text }

private fun preparingText(kind: CopyKind): StringResource = when (kind) {
    CopyKind.REVERSE -> Res.string.reverse_preparing
    CopyKind.SMOOTH -> Res.string.smooth_preparing
    CopyKind.VOICE -> Res.string.voice_preparing
}

@Composable
private fun toastText(message: ToastMessage, ratioLabel: String): String = when (message) {
    ToastMessage.FreezeAdded -> stringResource(Res.string.a11y_freeze_added)
    is ToastMessage.CopyReady -> stringResource(
        when (message.kind) {
            CopyKind.REVERSE -> Res.string.a11y_reverse_ready
            CopyKind.SMOOTH -> Res.string.a11y_smooth_ready
            CopyKind.VOICE -> Res.string.a11y_voice_ready
        },
    )
    ToastMessage.CutOutReady -> stringResource(Res.string.a11y_cutout_video_ready)
    is ToastMessage.CutOutProgress -> stringResource(Res.string.cutout_video_working, message.percent)
    ToastMessage.CutOutMainHint -> stringResource(Res.string.cutout_video_main_hint, ratioLabel)
    ToastMessage.CutOutRedo -> stringResource(Res.string.cutout_video_redo)
    is ToastMessage.CopyProgress -> stringResource(preparingText(message.kind), message.percent)
    is ToastMessage.Undone -> stringResource(UiRes.string.editor_undo_toast, editName(message.edit))
    is ToastMessage.Redone -> stringResource(UiRes.string.editor_redo_toast, editName(message.edit))
    ToastMessage.MissingMedia -> stringResource(Res.string.editor_missing_media)
    ToastMessage.MissingOverlay -> stringResource(Res.string.editor_missing_overlay)
    ToastMessage.OverlaysSkipped -> stringResource(Res.string.overlay_skipped_toast)
    ToastMessage.OverlayAdded -> stringResource(Res.string.a11y_overlay_added)
    ToastMessage.EffectAdded -> stringResource(Res.string.a11y_effect_added)
    is ToastMessage.MomentAdded -> stringResource(Res.string.a11y_sound_added, momentNameOf(message.momentId)?.let { stringResource(it) }.orEmpty(), spokenTime(message.atUs))
    is ToastMessage.ChatAdded -> stringResource(Res.string.a11y_chat_added, message.count, spokenTime(message.atUs))
    is ToastMessage.ShortClipsMade -> pluralStringResource(Res.plurals.short_clips_made, message.count, message.count)
    is ToastMessage.LookCopied -> pluralStringResource(Res.plurals.look_copied, message.count, message.count)
    is ToastMessage.CountdownAdded -> stringResource(Res.string.a11y_countdown_added, message.count)
    is ToastMessage.CaptionsWritten -> if (message.isCut) stringResource(Res.string.captions_added_cut, message.count) else pluralStringResource(Res.plurals.captions_added, message.count, message.count)
    is ToastMessage.CaptionsTranslated -> stringResource(if (message.isGoogle) Res.string.translate_done_google else Res.string.translate_done)
    is ToastMessage.ReadAloud -> stringResource(if (message.isCut) Res.string.read_done_cut else Res.string.read_done)
    is ToastMessage.WordsAdded -> stringResource(Res.string.a11y_words_added, message.count, spokenTime(message.atUs))
    ToastMessage.SpotOnFace -> stringResource(Res.string.spot_face_found)
    ToastMessage.SpotFollowed -> stringResource(Res.string.a11y_spot_followed)
    ToastMessage.Censored -> stringResource(Res.string.a11y_censored)
    ToastMessage.CensorFollowed -> stringResource(Res.string.censor_followed)
    ToastMessage.Reframed -> stringResource(Res.string.reframed)
    ToastMessage.LookApplied -> stringResource(Res.string.a11y_look_applied)
    is ToastMessage.OverlayOpacity -> stringResource(Res.string.a11y_overlay_opacity, message.percent)
    is ToastMessage.OverlayLayer -> stringResource(UiRes.string.a11y_layer_order, message.layer, message.count)
    is ToastMessage.Explain -> explanationText(message.explanation, ratioLabel)
    is ToastMessage.TransitionSettled -> stringResource(if (message.removed) Res.string.transition_removed_toast else Res.string.transition_shortened_toast)
    is ToastMessage.KeyframeAdded -> stringResource(Res.string.keyframe_added, formatTimecode(message.atUs))
    ToastMessage.KeyframesOn -> stringResource(Res.string.keyframe_on)
    ToastMessage.KeyframeRemoved -> stringResource(Res.string.a11y_keyframe_removed)
    ToastMessage.GreenScreenPicked -> stringResource(Res.string.a11y_green_screen_picked)
    is ToastMessage.MaskStepped -> maskStepText(message)
    is ToastMessage.KeyframePicked -> stringResource(Res.string.a11y_keyframe_node, message.position, message.count, spokenTime(message.atUs), stringResource(easingNameOf(message.easing)))
    is ToastMessage.EasingChanged -> stringResource(easingNameOf(message.easing))
    is ToastMessage.Edited -> stringResource(UiRes.string.a11y_edit_on_item, editName(message.edit), spokenName(message.item))
    is ToastMessage.ReorderPosition -> stringResource(Res.string.a11y_reorder_position, message.position, message.count)
    is ToastMessage.SoundAdded -> soundAddedText(message.title, message.atUs)
    is ToastMessage.SoundZoomAdded -> soundZoomAddedText(message.title, message.atUs)
    is ToastMessage.MediaAdded -> pluralStringResource(Res.plurals.a11y_media_added, message.count, message.count)
    is ToastMessage.VoiceoverAdded -> stringResource(Res.string.a11y_voiceover_added, spokenTime(message.atUs), spokenTime(message.lengthUs))
    is ToastMessage.TextAdded -> stringResource(Res.string.a11y_text_added, spokenTime(message.atUs))
    ToastMessage.QuickCaptionAdded -> stringResource(Res.string.a11y_quick_caption_added)
    is ToastMessage.BeatAdded -> stringResource(Res.string.a11y_beat_added_at, spokenTime(message.atUs))
    is ToastMessage.BeatsAdded -> pluralStringResource(Res.plurals.a11y_beats_added, message.count, message.count)
    is ToastMessage.StickerAdded -> stringResource(Res.string.a11y_sticker_added_at, spokenTime(message.atUs))
    is ToastMessage.TextPositioned -> stringResource(UiRes.string.a11y_text_position, message.acrossPercent, message.downPercent)
    is ToastMessage.TextTransformed -> stringResource(
        UiRes.string.a11y_text_transformed,
        stringResource(UiRes.string.position_size_value, message.scalePercent),
        pluralStringResource(UiRes.plurals.a11y_degrees, message.degrees, message.degrees),
    )
    // The timecode is never translated (spec P1-06 → Copy).
    is ToastMessage.ReplaceTooShort -> stringResource(Res.string.explain_replace_too_short, formatTimecode(message.clipLengthUs))
    ToastMessage.LayersMoved -> stringResource(Res.string.canvas_layers_moved)
    is ToastMessage.SoundPastEnd -> stringResource(Res.string.picker_overhang_toast)
    ToastMessage.SoundMovedLane -> stringResource(Res.string.fx_moved_lane_toast)
    ToastMessage.SpeedMovedLane -> stringResource(Res.string.speed_moved_lane_toast)
    ToastMessage.NothingToReset -> stringResource(Res.string.fx_nothing_to_reset)
    ToastMessage.LookNotRead -> stringResource(UiRes.string.look_not_read)
    ToastMessage.CropApplied -> stringResource(Res.string.a11y_crop_applied)
    ToastMessage.AudioEffectsReset -> stringResource(Res.string.a11y_audio_effects_reset)
    is ToastMessage.BackgroundMissing -> stringResource(UiRes.string.canvas_image_missing_toast, message.ratioLabel)
    ToastMessage.BackgroundImageSet -> stringResource(UiRes.string.a11y_canvas_image_set)
    ToastMessage.BackgroundImageRemoved -> stringResource(UiRes.string.a11y_canvas_image_removed)
    // Ratios are never translated (spec P1-11 → Copy).
    is ToastMessage.RatioStepped -> message.label
    is ToastMessage.ExportFrameRateLowered ->
        stringResource(Res.string.toast_export_fps_lowered, message.resolutionLabel, stringResource(Res.string.export_fps, message.frameRate))
    is ToastMessage.ExportResolutionLowered ->
        stringResource(Res.string.toast_export_res_lowered, stringResource(Res.string.export_fps, message.frameRate), message.resolutionLabel)
    is ToastMessage.ExportCantDo ->
        stringResource(Res.string.explain_export_no_res, message.resolutionLabel ?: stringResource(Res.string.export_fps, message.frameRate ?: 0))
    is ToastMessage.ExportShapeCantDo -> stringResource(Res.string.explain_export_shape, message.resolutionLabel, message.highestLabel, ratioLabel)
    ToastMessage.ExportStopped -> stringResource(UiRes.string.export_stopped_toast)
}

@Composable
private fun editName(edit: VideoEdit): String = stringResource(
    when (edit) {
        VideoEdit.SPLIT -> Res.string.edit_split
        VideoEdit.TRIM -> Res.string.edit_trim
        VideoEdit.DELETE -> UiRes.string.edit_delete
        VideoEdit.DUPLICATE -> UiRes.string.edit_duplicate
        VideoEdit.REORDER -> UiRes.string.edit_reorder
        VideoEdit.MOVE -> Res.string.edit_move
        VideoEdit.VOLUME -> Res.string.edit_volume
        VideoEdit.CLEAN_UP -> Res.string.clean_up_title
        VideoEdit.FADE_IN -> Res.string.fx_fade_in
        VideoEdit.FADE_OUT -> Res.string.fx_fade_out
        VideoEdit.PITCH -> Res.string.fx_pitch
        VideoEdit.SPEED -> Res.string.fx_speed
        VideoEdit.BASS -> Res.string.fx_bass
        VideoEdit.DISTORTION -> Res.string.fx_distortion
        VideoEdit.ECHO -> Res.string.fx_echo
        VideoEdit.ECHO_LENGTH -> Res.string.edit_fx_echo_length
        VideoEdit.VOICE -> Res.string.edit_fx_voice
        VideoEdit.RESET_EFFECTS -> Res.string.edit_fx_reset
        VideoEdit.ADD_SOUND -> Res.string.edit_add_sound
        VideoEdit.ADD_SOUND_ZOOM -> Res.string.edit_sound_zoom
        VideoEdit.MOMENT -> Res.string.edit_moment
        VideoEdit.REPLAY -> Res.string.moment_replay
        VideoEdit.TALK -> Res.string.edit_talk
        VideoEdit.CHAT -> Res.string.edit_chat
        VideoEdit.COUNTDOWN -> Res.string.edit_countdown
        VideoEdit.COPY_LOOK -> Res.string.tool_copy_look
        VideoEdit.REFRAME -> Res.string.tool_reframe
        VideoEdit.STEADY -> Res.string.tool_steady
        VideoEdit.EYE_CONTACT -> Res.string.tool_eye_contact
        VideoEdit.AUTO_CUT -> Res.string.tool_auto_cut
        VideoEdit.WORDS -> Res.string.tool_words
        VideoEdit.AUTO_CAPTIONS -> Res.string.tool_auto_captions
        VideoEdit.TRANSLATE -> Res.string.tool_translate
        VideoEdit.READ_ALOUD -> Res.string.tool_read_aloud
        VideoEdit.EFFECT_SPOT -> Res.string.tool_spot
        VideoEdit.FOLLOW -> Res.string.tool_follow
        VideoEdit.CENSOR -> UiRes.string.tool_censor
        VideoEdit.QUICK_CAPTION -> Res.string.edit_quick_caption
        VideoEdit.BEAT_MARKERS -> Res.string.edit_beat_markers
        VideoEdit.BEAT_REMOVE -> Res.string.edit_beat_remove
        VideoEdit.BEAT_CLEAR -> Res.string.edit_beat_clear
        VideoEdit.BEAT_FIND -> Res.string.beat_find
        VideoEdit.BEAT_FEWER -> Res.string.edit_beat_fewer
        VideoEdit.ADD_MEDIA -> Res.string.edit_add_media
        VideoEdit.REPLACE -> Res.string.edit_replace
        VideoEdit.MUTE_ORIGINAL -> Res.string.edit_mute_original
        VideoEdit.UNMUTE_ORIGINAL -> Res.string.edit_unmute_original
        VideoEdit.DETACH_AUDIO -> Res.string.edit_detach_audio
        VideoEdit.VOICEOVER -> Res.string.edit_voiceover
        VideoEdit.ADD_TEXT -> UiRes.string.edit_add_text
        VideoEdit.EDIT_TEXT -> UiRes.string.edit_edit_text
        VideoEdit.TEXT_FONT -> UiRes.string.edit_text_font
        VideoEdit.TEXT_COLOR -> UiRes.string.edit_text_color
        VideoEdit.TEXT_OUTLINE -> UiRes.string.edit_text_outline
        VideoEdit.TEXT_SHADOW -> UiRes.string.edit_text_shadow
        VideoEdit.TEXT_BOX -> UiRes.string.edit_text_box
        VideoEdit.TEXT_ALIGN -> UiRes.string.style_align
        VideoEdit.TEXT_LETTER_SPACING -> UiRes.string.style_letter_spacing
        VideoEdit.TEXT_LINE_SPACING -> UiRes.string.style_line_spacing
        VideoEdit.TEXT_CURVE -> UiRes.string.style_curve
        VideoEdit.POSITION_TEXT -> Res.string.edit_move_text
        VideoEdit.TRANSFORM_TEXT -> Res.string.edit_transform_text
        VideoEdit.ADD_OVERLAY -> Res.string.edit_add_overlay
        VideoEdit.TRANSFORM_OVERLAY, VideoEdit.POSITION_OVERLAY -> UiRes.string.edit_transform_layer
        VideoEdit.OVERLAY_OPACITY -> UiRes.string.edit_layer_opacity
        VideoEdit.OVERLAY_ORDER -> Res.string.edit_overlay_order
        VideoEdit.ADD_REACTION -> Res.string.edit_add_reaction
        VideoEdit.REACT_LAYOUT -> Res.string.edit_react_layout
        VideoEdit.OVERLAY_BLEND -> Res.string.tool_blend
        VideoEdit.ADD_STICKER -> Res.string.edit_add_sticker
        VideoEdit.REPLACE_STICKER -> Res.string.edit_replace_sticker
        VideoEdit.POSITION_STICKER -> Res.string.edit_position_sticker
        VideoEdit.TRANSFORM_STICKER -> Res.string.edit_transform_sticker
        VideoEdit.STICKER_OPACITY -> UiRes.string.edit_layer_opacity
        VideoEdit.CLIP_CUTOUT -> Res.string.edit_remove_bg_video
        VideoEdit.CLIP_CUTOUT_OFF -> Res.string.edit_remove_cutout
        VideoEdit.CLIP_CUTOUT_EDGES -> Res.string.edit_cutout_edges
        VideoEdit.CLIP_CUTOUT_BRUSH -> Res.string.edit_cutout_brush
        VideoEdit.BODY_EFFECT -> Res.string.edit_body_effect
        VideoEdit.BODY_EFFECT_OFF -> Res.string.edit_remove_body_effect
        VideoEdit.GREEN_SCREEN -> Res.string.tool_green_screen
        VideoEdit.GREEN_SCREEN_OFF -> Res.string.edit_green_screen_off
        VideoEdit.MASK, VideoEdit.MASK_ADJUST -> Res.string.tool_mask
        VideoEdit.FILTER -> UiRes.string.edit_filter
        VideoEdit.FILTER_ALL -> Res.string.edit_filter_all
        VideoEdit.ADJUST -> UiRes.string.edit_adjust
        VideoEdit.RESET_LOOK -> UiRes.string.edit_photo_reset
        VideoEdit.MASK_POSITION -> Res.string.edit_mask_position
        VideoEdit.EFFECT_ADD -> Res.string.edit_effect_add
        VideoEdit.EFFECT_CHANGE -> Res.string.effects_change_title
        VideoEdit.EFFECT_INTENSITY -> Res.string.tool_intensity
        VideoEdit.EFFECT_MOVE -> Res.string.edit_effect_move
        VideoEdit.EFFECT_DELETE -> Res.string.edit_effect_delete
        VideoEdit.KEYFRAME_ADD -> Res.string.keyframe_add
        VideoEdit.KEYFRAME_REMOVE -> Res.string.keyframe_remove
        VideoEdit.KEYFRAME_MOVE -> Res.string.edit_keyframe_move
        VideoEdit.KEYFRAME_EASING -> Res.string.keyframe_easing
        VideoEdit.KEYFRAME_CLEAR -> Res.string.edit_keyframe_clear
        VideoEdit.TEXT_LOOK -> Res.string.edit_look
        VideoEdit.TEXT_ANIMATION, VideoEdit.CLIP_ANIMATION -> Res.string.edit_text_animation
        VideoEdit.TEXT_ANIMATION_LENGTH, VideoEdit.CLIP_ANIMATION_LENGTH -> Res.string.edit_animation_length
        VideoEdit.TEXT_ANIMATION_SPEED, VideoEdit.CLIP_ANIMATION_SPEED -> Res.string.edit_animation_speed
        VideoEdit.TEXT_ANIMATION_CLEAR, VideoEdit.CLIP_ANIMATION_CLEAR -> Res.string.edit_animation_clear
        VideoEdit.TRANSITION -> Res.string.tool_transition
        VideoEdit.TRANSITION_DURATION -> Res.string.edit_transition_duration
        VideoEdit.TRANSITION_REMOVE -> Res.string.edit_transition_remove
        VideoEdit.CLIP_SPEED -> Res.string.edit_speed
        VideoEdit.CLIP_SPEED_SOUND -> Res.string.edit_speed_sound
        VideoEdit.CLIP_SMOOTH_SLOW -> Res.string.speed_slow
        VideoEdit.CLIP_SPEED_RESET -> Res.string.edit_speed_reset
        VideoEdit.CLIP_SPEED_CURVE -> Res.string.edit_speed_curve
        VideoEdit.CLIP_REVERSE -> Res.string.edit_reverse
        VideoEdit.FREEZE_FRAME -> Res.string.edit_freeze_frame
        VideoEdit.CROP -> UiRes.string.edit_crop
        VideoEdit.CLIP_FILL -> Res.string.edit_canvas_fill
        VideoEdit.CLIP_FIT -> Res.string.edit_canvas_fit
        VideoEdit.CLIP_TRANSFORM, VideoEdit.CLIP_POSITION -> UiRes.string.edit_transform_layer
        VideoEdit.CLIP_RESET_POSITION -> Res.string.edit_reset_position
        VideoEdit.CANVAS_RATIO -> UiRes.string.edit_canvas_ratio
        VideoEdit.CANVAS_FIT -> Res.string.edit_canvas_fit
        VideoEdit.CANVAS_FILL -> Res.string.edit_canvas_fill
        VideoEdit.CANVAS_BACKGROUND -> UiRes.string.edit_canvas_background
    },
)

@Composable
private fun explanationText(explanation: Explanation, ratioLabel: String): String {
    // Explanations that fill a value into their copy: Beat max, Remove BG max seconds, and the top ratio pill.
    if (explanation == Explanation.BEAT_MAX) return stringResource(Res.string.explain_beat_max, MemeShortcutCatalog.BEAT_MARKERS_MAX)
    if (explanation == Explanation.CUTOUT_LONG) return stringResource(Res.string.explain_cutout_video_long, CutOutVideoCatalog.MAX_SOURCE_SECONDS)
    if (explanation == Explanation.EXPORT_NO_SHAPE) return stringResource(Res.string.explain_export_no_shape, ratioLabel)
    return stringResource(explanationResource(explanation))
}

private fun explanationResource(explanation: Explanation): StringResource =
    when (explanation) {
        Explanation.CUTOUT_LONG -> Res.string.explain_cutout_video_long
        Explanation.CUTOUT_SPACE -> Res.string.explain_cutout_video_space
        Explanation.CUTOUT_BRUSH_FULL -> Res.string.cutout_video_full
        Explanation.EXPORT_CUTOUT_BUSY -> Res.string.explain_export_cutout_busy
        Explanation.NEWER_PARTS -> UiRes.string.draft_newer_parts
        Explanation.SPLIT_OUTSIDE -> Res.string.explain_split
        Explanation.STICKER_ANIMATED_MAX -> Res.string.explain_sticker_animated_max
        Explanation.KEYFRAME_MAX -> Res.string.explain_keyframe_max
        Explanation.KEYFRAME_OUTSIDE -> Res.string.explain_keyframe_outside
        Explanation.KEYFRAME_NONE_PREVIOUS -> Res.string.explain_keyframe_none_prev
        Explanation.KEYFRAME_NONE_NEXT -> Res.string.explain_keyframe_none_next
        Explanation.EASING_NONE -> Res.string.explain_easing_none
        Explanation.EASING_LAST -> Res.string.explain_easing_last
        Explanation.KEYFRAME_MOVE_NONE -> Res.string.explain_keyframe_move_none
        Explanation.KEYFRAME_MOVE_BLOCKED -> Res.string.explain_keyframe_move_blocked
        Explanation.LAST_CLIP -> Res.string.explain_last_clip
        Explanation.REORDER_ONE_CLIP -> Res.string.explain_reorder_one
        Explanation.ALREADY_FIRST -> Res.string.explain_reorder_first
        Explanation.ALREADY_LAST -> Res.string.explain_reorder_last
        Explanation.SOUND_UNREADABLE -> Res.string.explain_sound_unreadable
        Explanation.SOUND_NO_SPACE -> UiRes.string.sound_dl_storage_toast
        Explanation.SOUND_MISSING -> Res.string.use_sound_missing_toast
        Explanation.TEMPLATE_HINT -> Res.string.templates_editor_hint
        Explanation.REPLACE_DETACHED -> Res.string.explain_replace_detached
        Explanation.NO_SOUND -> Res.string.explain_no_sound
        Explanation.DETACH_SPEED -> Res.string.explain_detach_speed
        Explanation.SPEED_NOTHING_TO_RESET -> Res.string.speed_nothing_to_reset
        Explanation.SPEED_POINTS_MAX -> Res.string.explain_speed_points_max
        Explanation.SPEED_POINT_END -> Res.string.speed_point_end
        Explanation.SPEED_TOO_LONG -> Res.string.explain_speed_too_long
        Explanation.SPEED_TOO_SHORT -> Res.string.explain_speed_too_short
        Explanation.DETACH_REVERSED -> Res.string.explain_detach_reversed
        Explanation.REVERSE_LONG -> Res.string.explain_reverse_long
        Explanation.REVERSE_NO_SPACE -> Res.string.explain_reverse_space
        Explanation.REVERSE_FAILED -> Res.string.reverse_failed
        Explanation.SMOOTH_LONG -> Res.string.explain_smooth_long
        Explanation.SMOOTH_NO_SPACE -> Res.string.explain_smooth_space
        Explanation.SMOOTH_FAILED -> Res.string.smooth_failed
        Explanation.FREEZE_OUTSIDE -> Res.string.explain_freeze_outside
        Explanation.FREEZE_FAILED -> Res.string.explain_freeze_failed
        Explanation.DETACHED -> Res.string.explain_detached
        Explanation.DETACHED_MUTED -> Res.string.explain_detached_muted
        Explanation.TEXT_SMALLEST -> UiRes.string.explain_text_smallest
        Explanation.TEXT_BIGGEST -> UiRes.string.explain_text_biggest
        Explanation.TEXT_EDGE -> Res.string.explain_text_edge
        Explanation.OVERLAY_EDGE -> Res.string.explain_overlay_edge
        Explanation.CLIP_EDGE -> Res.string.explain_clip_edge
        Explanation.CLIP_FIT_SAME -> Res.string.explain_clip_fit_same
        Explanation.CLIP_FIT_KEYED -> Res.string.explain_fit_keyed
        Explanation.REACT_KEYED -> Res.string.explain_react_keyed
        Explanation.CROP_FRAME_FAILED -> Res.string.explain_crop_frame_failed
        Explanation.EFFECT_MAX -> Res.string.explain_effect_max
        Explanation.ZOOM_SKIPPED -> Res.string.explain_zoom_skipped
        Explanation.MOMENT_PARTLY -> Res.string.explain_moment_partly
        Explanation.REPLAY_NO_VIDEO -> Res.string.explain_replay_no_video
        Explanation.REPLAY_TOO_EARLY -> Res.string.explain_replay_too_early
        Explanation.TALK_QUIET -> Res.string.explain_talk_quiet
        Explanation.CHAT_HURRIED -> Res.string.explain_chat_hurried
        Explanation.CHAT_NO_ROOM -> Res.string.explain_chat_no_room
        Explanation.CAPTIONS_NO_SOUND -> Res.string.explain_captions_no_sound
        Explanation.TRANSLATE_NO_CAPTIONS -> Res.string.explain_translate_no_captions
        Explanation.READ_NO_WORDS -> Res.string.explain_read_no_words
        Explanation.AUTO_CUT_TOO_FEW -> Res.string.explain_auto_cut_too_few
        Explanation.SHORT_CLIPS_TOO_SHORT -> Res.string.explain_short_clips_too_short
        Explanation.SHORT_CLIPS_SILENT -> Res.string.explain_short_clips_silent
        Explanation.SHORT_CLIPS_NO_SPACE -> Res.string.explain_short_clips_no_space
        Explanation.SHORT_CLIPS_FAILED -> Res.string.explain_short_clips_failed
        Explanation.COUNTDOWN_TOO_FEW -> Res.string.explain_countdown_too_few
        Explanation.COUNTDOWN_TOO_MANY -> Res.string.explain_countdown_too_many
        Explanation.SPOT_STILL -> Res.string.explain_spot_still
        Explanation.SPOT_PLAIN -> Res.string.explain_spot_plain
        Explanation.SPOT_LOST -> Res.string.explain_spot_lost
        Explanation.CENSOR_LOST -> Res.string.explain_censor_lost
        Explanation.REFRAME_SAME -> Res.string.explain_reframe_same
        Explanation.STEADY_LONG -> Res.string.explain_steady_long
        Explanation.STEADY_FAILED -> Res.string.explain_steady_failed
        Explanation.STEADY_PART -> Res.string.explain_steady_part
        Explanation.EYES_LONG -> Res.string.explain_eyes_long
        Explanation.EYES_NONE -> Res.string.explain_eyes_none
        Explanation.EYES_FAILED -> Res.string.explain_eyes_failed
        Explanation.EYES_PART -> Res.string.explain_eyes_part
        Explanation.CLEAN_UP_UNHEARD -> Res.string.explain_clean_up_unheard
        Explanation.CLEAN_UP_EVERY -> Res.string.explain_clean_up_every
        Explanation.VOICE_NO_SPACE -> Res.string.explain_voice_space
        Explanation.VOICE_FAILED -> Res.string.voice_failed
        Explanation.BEAT_NONE_PREVIOUS -> Res.string.explain_beat_none_prev
        Explanation.BEAT_NONE_NEXT -> Res.string.explain_beat_none_next
        Explanation.BEAT_REMOVE_NONE -> Res.string.explain_beat_remove_none
        Explanation.BEAT_MAX -> Res.string.explain_beat_max
        Explanation.BEAT_NO_SOUND -> Res.string.explain_beat_no_sound
        Explanation.BEAT_NOT_FOUND -> Res.string.explain_beat_not_found
        Explanation.BEAT_FEWER_NONE -> Res.string.explain_beat_fewer_none
        Explanation.BEAT_HINT -> Res.string.beat_hint_first
        Explanation.EFFECT_FLASH -> Res.string.explain_effect_flash
        Explanation.TRANSITION_LAST -> Res.string.explain_transition_last
        Explanation.TRANSITION_SHORT -> Res.string.explain_transition_short
        Explanation.ANIM_TOO_SHORT -> Res.string.anim_too_short
        Explanation.ANIM_NOTHING_TO_CLEAR -> Res.string.anim_nothing_to_clear
        Explanation.MASK_NONE -> Res.string.explain_mask_none
        Explanation.MASK_MIN -> Res.string.explain_mask_min
        Explanation.MASK_MAX -> Res.string.explain_mask_max
        Explanation.MASK_EDGE -> Res.string.explain_mask_edge
        Explanation.LAYER_ORDER_FRONT -> Res.string.explain_layer_order_front
        Explanation.LAYER_ORDER_BACK -> Res.string.explain_layer_order_back
        Explanation.CANVAS_WIDEST -> UiRes.string.explain_canvas_widest
        Explanation.CANVAS_TALLEST -> UiRes.string.explain_canvas_tallest
        Explanation.CANVAS_MIN -> UiRes.string.explain_canvas_min
        Explanation.CANVAS_MAX -> UiRes.string.explain_canvas_max
        Explanation.CANVAS_REORDER -> Res.string.explain_canvas_reorder
        Explanation.VOICEOVER_AT_END -> Res.string.voiceover_at_end_explain
        Explanation.VOICEOVER_END -> Res.string.voiceover_end_toast
        Explanation.VOICEOVER_INTERRUPTED -> Res.string.voiceover_interrupted_toast
        Explanation.VOICEOVER_TOO_SHORT -> Res.string.voiceover_too_short_toast
        Explanation.VOICEOVER_SILENT -> Res.string.voiceover_silent_toast
        Explanation.VOICEOVER_BUSY -> Res.string.voiceover_busy_toast
        Explanation.VOICEOVER_NO_SPACE -> Res.string.voiceover_no_space_toast
        Explanation.VOICEOVER_STOP_FIRST -> Res.string.voiceover_stop_first_toast
        Explanation.AUDIO_EFFECTS_MISSING -> Res.string.fx_missing_explain
        Explanation.FADE_TOO_SHORT -> Res.string.fx_fade_too_short
        Explanation.EXPORT_EMPTY -> Res.string.explain_export_empty
        Explanation.EXPORT_NO_SHAPE -> Res.string.explain_export_no_shape
        Explanation.EXPORT_NO_SPACE -> Res.string.explain_export_no_space
    }

@Composable
private fun TransportRow(state: VideoEditorUiState, canEnterFullPreview: Boolean, onIntent: (VideoEditorIntent) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            // In full screen this is the lowest row: the tool bar, which keeps clear of the navigation bar otherwise, isn't there.
            .then(
                if (state.fullPreview) {
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                } else {
                    Modifier.drawBehind { drawBottomHairline() }
                },
            )
            .heightIn(min = MemixSize.touchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val onDebugEdit = if (state.canMakeDebugEdit) ({ onIntent(VideoEditorIntent.DebugEdit) }) else null
        // Equal side slots keep the play button on the screen's center line, over the timeline's playhead.
        Timecode(state.preview, state.lengthUs, onDebugEdit, Modifier.weight(1f).padding(start = MemixSpacing.space4))
        IconButton(
            if (state.isPlaying) MemixIcons.Pause else MemixIcons.Play,
            stringResource(if (state.isPlaying) Res.string.editor_pause else Res.string.editor_play),
            { onIntent(VideoEditorIntent.PlayPause) },
            enabled = state.canPlay,
        )
        // No gaps: three touch targets are all that fits beside the play button at 360 dp.
        Row(Modifier.weight(1f).padding(end = MemixSpacing.space2), horizontalArrangement = Arrangement.End) {
            if (!state.fullPreview) {
                IconButton(MemixIcons.Undo, stringResource(UiRes.string.editor_undo), { onIntent(VideoEditorIntent.Undo) }, enabled = state.canUndo)
                IconButton(MemixIcons.Redo, stringResource(UiRes.string.editor_redo), { onIntent(VideoEditorIntent.Redo) }, enabled = state.canRedo)
            }
            // One button for both ways, so TalkBack's focus stays on it.
            IconButton(
                if (state.fullPreview) MemixIcons.FullScreenExit else MemixIcons.FullScreen,
                stringResource(if (state.fullPreview) Res.string.editor_full_screen_exit else Res.string.editor_full_screen),
                { onIntent(VideoEditorIntent.ToggleFullPreview) },
                enabled = state.fullPreview || canEnterFullPreview,
            )
        }
    }
}

private fun DrawScope.drawBottomHairline() {
    val strokePx = MemixStroke.strokeHairline.toPx()
    drawRect(MemixColors.hairline, topLeft = Offset(0f, size.height - strokePx), size = Size(size.width, strokePx))
}

/**
 * "00:03.20 / 00:08.00" on one line: the time on screen in `text`, then " / " and the length in `text-muted`. When
 * that doesn't fit (large fonts, hour-long projects), the length goes under the time, without the slash (spec P1-04
 * → Transport row). Screen readers hear "3.2 seconds of 8 seconds" instead of the digits; it isn't a live region,
 * because it changes every frame.
 */
@Composable
private fun Timecode(preview: EditorPreview?, lengthUs: Long, onDebugEdit: (() -> Unit)?, modifier: Modifier = Modifier) {
    val position = (preview?.positionUs ?: NoPosition).collectAsState()
    // Only the spoken text depends on this, and it changes ten times a second at most.
    val spokenPositionUs by remember(position) { derivedStateOf { position.value / MICROS_PER_TENTH * MICROS_PER_TENTH } }
    val spoken = spokenTimeOf(spokenPositionUs, lengthUs)
    val debugEditGesture = if (onDebugEdit == null) {
        Modifier
    } else {
        Modifier.pointerInput(onDebugEdit) { detectTapGestures(onLongPress = { onDebugEdit() }) }
    }
    val length = formatTimecode(lengthUs)
    val style = MemixTheme.type.timecode
    Layout(
        content = {
            CurrentTime(position)
            Text(TIMECODE_SEPARATOR + length, style, color = MemixColors.textMuted)
            Text(length, style, color = MemixColors.textMuted)
            // Measured, never drawn: the widest the one-line timecode gets (see TimecodeMeasurePolicy).
            Text(length + TIMECODE_SEPARATOR + length, style)
        },
        modifier = modifier.then(debugEditGesture).clearAndSetSemantics { contentDescription = spoken },
        measurePolicy = TimecodeMeasurePolicy,
    )
}

/**
 * Lays out [Timecode]: the time and " / length" side by side when they fit, else the time over the length alone.
 * The fit is decided by the fourth text, the length twice as one line: the time is never wider than the length
 * (Space Mono gives every digit the same width, and the time never passes the length), so the row doesn't jump when
 * the time gains a digit, and one text is measured the way the spec counts it (two texts can round 1 px wider, and
 * at 360 dp the line fits by less than 1 dp).
 */
private val TimecodeMeasurePolicy = MeasurePolicy { measurables, constraints ->
    val (time, separatorAndLength, lengthAlone, widestOneLine) = measurables
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val fitsOnOneLine = widestOneLine.maxIntrinsicWidth(Constraints.Infinity) <= constraints.maxWidth
    val timeText = time.measure(loose)
    if (fitsOnOneLine) {
        val rest = separatorAndLength.measure(loose)
        layout(constraints.constrainWidth(timeText.width + rest.width), constraints.constrainHeight(max(timeText.height, rest.height))) {
            timeText.placeRelative(0, 0)
            rest.placeRelative(timeText.width, 0)
        }
    } else {
        val below = lengthAlone.measure(loose)
        layout(constraints.constrainWidth(max(timeText.width, below.width)), constraints.constrainHeight(timeText.height + below.height)) {
            timeText.placeRelative(0, 0)
            below.placeRelative(0, timeText.height)
        }
    }
}

// Reads the time on its own, so a playing frame redraws this text and nothing else.
@Composable
private fun CurrentTime(position: State<Long>) {
    Text(formatTimecode(position.value), MemixTheme.type.timecode)
}

private val NoPosition: StateFlow<Long> = MutableStateFlow(0L)

/** The key FadingToast keeps while "Updating the preview" fades out. */
private object PreviewUpdating

/** The same for "Reversing 40%" (P4-10). */
private object CutOutStatus

private object CutOutViewNote

/** The timeline's share of the space it splits with the stage (spec P1-04 → Layout). */
private const val TIMELINE_SHARE = 0.4f

/** Between the time and the length on one line, with real spaces; a timecode, so it is never translated. */
private const val TIMECODE_SEPARATOR = " / "

/** Fallback ratio text if a toast fires before the canvas ratio is loaded; never translated. */
private const val DEFAULT_RATIO_LABEL = "9:16"

private const val MICROS_PER_TENTH = 100_000L

// EditorLayout's slots, in order: stage, transport, timeline, tools, panel, entry bar.
private const val ENTRY_BAR_SLOT = 5

// The pill: `surface-raised`, `radius-full`, `label` text (spec P4-13 → The Remove background panel, View). Output only.
@Composable
private fun ViewNote(modifier: Modifier = Modifier) {
    Text(
        stringResource(Res.string.cutout_view_note),
        MemixTheme.type.label,
        color = MemixColors.text,
        modifier = modifier.clip(MemixShapes.radiusFull).background(MemixColors.surfaceRaised).padding(horizontal = MemixSpacing.space3, vertical = MemixSpacing.space1),
    )
}
