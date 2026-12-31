package app.memix.feature.videoeditor

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.ToolBar
import app.memix.core.designsystem.component.ToolBarClose
import app.memix.core.designsystem.component.ToolBarItem
import app.memix.core.designsystem.component.ToolTone
import app.memix.core.domain.SwitchableTool
import app.memix.feature.videoeditor.beats.BeatBar
import app.memix.feature.videoeditor.words.WordTapBar
import app.memix.feature.videoeditor.keyframes.KeyframeBar
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import memix.feature.video_editor.generated.resources.a11y_state_cutout
import memix.feature.video_editor.generated.resources.a11y_state_reversed
import memix.feature.video_editor.generated.resources.Res
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.body_effects
import memix.core.ui.generated.resources.tool_replace
import memix.core.ui.generated.resources.tool_crop
import memix.feature.video_editor.generated.resources.clip_tools_close
import memix.feature.video_editor.generated.resources.canvas_fill
import memix.feature.video_editor.generated.resources.canvas_fit
import memix.feature.video_editor.generated.resources.tool_clean_up
import memix.feature.video_editor.generated.resources.tool_clean_up_click
import memix.feature.video_editor.generated.resources.tool_clip_fill_click
import memix.feature.video_editor.generated.resources.tool_clip_fit_click
import memix.core.ui.generated.resources.panel_done
import memix.feature.video_editor.generated.resources.reorder_move_earlier
import memix.feature.video_editor.generated.resources.reorder_move_later
import memix.feature.video_editor.generated.resources.tool_add_media
import memix.feature.video_editor.generated.resources.tool_camera
import memix.feature.video_editor.generated.resources.tool_camera_click
import memix.feature.video_editor.generated.resources.tool_chat
import memix.feature.video_editor.generated.resources.tool_chat_click
import memix.feature.video_editor.generated.resources.tool_copy_look
import memix.feature.video_editor.generated.resources.tool_copy_look_click
import memix.feature.video_editor.generated.resources.tool_auto_captions
import memix.feature.video_editor.generated.resources.tool_auto_captions_click
import memix.feature.video_editor.generated.resources.tool_translate
import memix.feature.video_editor.generated.resources.tool_read_aloud
import memix.feature.video_editor.generated.resources.tool_read_aloud_click
import memix.feature.video_editor.generated.resources.tool_translate_click
import memix.feature.video_editor.generated.resources.tool_auto_cut
import memix.feature.video_editor.generated.resources.tool_auto_cut_click
import memix.feature.video_editor.generated.resources.tool_short_clips
import memix.feature.video_editor.generated.resources.tool_short_clips_click
import memix.feature.video_editor.generated.resources.tool_countdown
import memix.feature.video_editor.generated.resources.tool_reframe
import memix.feature.video_editor.generated.resources.tool_reframe_click
import memix.feature.video_editor.generated.resources.tool_countdown_click
import memix.feature.video_editor.generated.resources.tool_words
import memix.feature.video_editor.generated.resources.tool_words_click
import memix.feature.video_editor.generated.resources.tool_moments
import memix.feature.video_editor.generated.resources.tool_moments_click
import memix.feature.video_editor.generated.resources.tool_voiceover
import memix.core.ui.generated.resources.tool_delete
import memix.feature.video_editor.generated.resources.tool_detach_audio
import memix.core.ui.generated.resources.tool_duplicate
import memix.feature.video_editor.generated.resources.tool_edit
import memix.core.ui.generated.resources.tool_edit_text
import memix.feature.video_editor.generated.resources.tool_meme_sounds
import memix.feature.video_editor.generated.resources.tool_move_here
import memix.feature.video_editor.generated.resources.tool_move_here_a11y
import memix.core.ui.generated.resources.tool_position
import memix.feature.video_editor.generated.resources.tool_reorder
import memix.feature.video_editor.generated.resources.tool_split
import memix.core.ui.generated.resources.tool_censor
import memix.feature.video_editor.generated.resources.tool_censor_click
import memix.feature.video_editor.generated.resources.tool_spot
import memix.feature.video_editor.generated.resources.tool_spot_click
import memix.core.ui.generated.resources.tool_style
import memix.core.ui.generated.resources.tool_text
import memix.feature.video_editor.generated.resources.tool_audio_effects
import memix.feature.video_editor.generated.resources.tool_green_screen
import memix.feature.video_editor.generated.resources.tool_group_add
import memix.feature.video_editor.generated.resources.tool_group_add_click
import memix.feature.video_editor.generated.resources.tool_group_back
import memix.feature.video_editor.generated.resources.tool_group_back_main
import memix.feature.video_editor.generated.resources.tool_group_captions
import memix.feature.video_editor.generated.resources.tool_group_captions_click
import memix.feature.video_editor.generated.resources.tool_group_formats
import memix.feature.video_editor.generated.resources.tool_group_formats_click
import memix.feature.video_editor.generated.resources.tool_group_cut_out
import memix.feature.video_editor.generated.resources.tool_group_cut_out_click
import memix.feature.video_editor.generated.resources.tool_group_frame
import memix.feature.video_editor.generated.resources.tool_group_frame_click
import memix.feature.video_editor.generated.resources.tool_group_speed_click
import memix.feature.video_editor.generated.resources.tool_green_screen_click
import memix.feature.video_editor.generated.resources.tool_remove_bg
import memix.feature.video_editor.generated.resources.tool_blend
import memix.feature.video_editor.generated.resources.tool_blend_click
import memix.feature.video_editor.generated.resources.tool_body_effects_click
import memix.feature.video_editor.generated.resources.tool_remove_bg_video_click
import memix.feature.video_editor.generated.resources.tool_filters
import memix.feature.video_editor.generated.resources.tool_filters_click_all
import memix.feature.video_editor.generated.resources.tool_filters_click_clip
import memix.feature.video_editor.generated.resources.effects_change_title
import memix.feature.video_editor.generated.resources.tool_effect_change_click
import memix.core.ui.generated.resources.tool_effects
import memix.feature.video_editor.generated.resources.tool_effects_click
import memix.feature.video_editor.generated.resources.tool_intensity
import memix.feature.video_editor.generated.resources.tool_follow
import memix.feature.video_editor.generated.resources.tool_follow_click
import memix.feature.video_editor.generated.resources.tool_freeze_frame
import memix.feature.video_editor.generated.resources.tool_freeze_frame_click
import memix.feature.video_editor.generated.resources.tool_reverse
import memix.feature.video_editor.generated.resources.tool_reverse_click_off
import memix.feature.video_editor.generated.resources.tool_reverse_click_on
import memix.feature.video_editor.generated.resources.tool_speed
import memix.feature.video_editor.generated.resources.tool_speed_click
import memix.feature.video_editor.generated.resources.tool_transition
import memix.feature.video_editor.generated.resources.tool_transition_click
import memix.feature.video_editor.generated.resources.tool_mask
import memix.feature.video_editor.generated.resources.tool_mask_click
import memix.feature.video_editor.generated.resources.tool_animate
import memix.feature.video_editor.generated.resources.tool_animate_click
import memix.feature.video_editor.generated.resources.tool_animate_click_on
import memix.feature.video_editor.generated.resources.tool_looks
import memix.feature.video_editor.generated.resources.tool_looks_click
import memix.feature.video_editor.generated.resources.tool_beats
import memix.feature.video_editor.generated.resources.tool_beats_click
import memix.feature.video_editor.generated.resources.tool_quick_caption
import memix.feature.video_editor.generated.resources.tool_quick_caption_click
import memix.feature.video_editor.generated.resources.tool_keyframes
import memix.feature.video_editor.generated.resources.tool_keyframes_click
import memix.feature.video_editor.generated.resources.tool_layer_order
import memix.feature.video_editor.generated.resources.tool_layout
import memix.feature.video_editor.generated.resources.tool_layout_click
import memix.feature.video_editor.generated.resources.tool_react
import memix.feature.video_editor.generated.resources.tool_react_click
import memix.feature.video_editor.generated.resources.tool_talk
import memix.feature.video_editor.generated.resources.tool_talk_click
import memix.feature.video_editor.generated.resources.tool_talk_click_mouth
import memix.feature.video_editor.generated.resources.tool_overlay
import memix.feature.video_editor.generated.resources.tool_overlay_click
import memix.feature.video_editor.generated.resources.tool_replace_sticker_click
import memix.feature.video_editor.generated.resources.tool_eye_contact
import memix.feature.video_editor.generated.resources.tool_eye_contact_click
import memix.feature.video_editor.generated.resources.tool_steady
import memix.feature.video_editor.generated.resources.tool_steady_click
import memix.feature.video_editor.generated.resources.tool_stickers
import memix.feature.video_editor.generated.resources.tool_stickers_click
import memix.core.ui.generated.resources.tool_layer_opacity
import memix.feature.video_editor.generated.resources.tool_volume
import org.jetbrains.compose.resources.stringResource

/**
 * The tool bar over the navigation bar's space (spec P1-06 → Layout): the main tools with nothing selected, the
 * selected item's tools otherwise, or reorder mode's buttons; each switch cross-fades in 120 ms (the same with reduce
 * motion: it's a fade).
 *
 * The focused Reorder tool disappears in the cross-fade, so when reorder mode opens from it, focus moves to Move
 * earlier, and when the mode ends it comes back to the Reorder tool (spec P1-06 → Accessibility → Reorder focus). A
 * long-press lift leaves focus alone. [focusTargets] holds the requesters of the tools focus goes back to after a pick,
 * the sounds sheet or the Volume panel. [selectedIsMissing]: the selected main clip's file is gone, so Replace comes first.
 */
@Composable
internal fun ToolBarRegion(
    clipTools: ClipTools?,
    toolGroup: ToolGroup?,
    reorder: ReorderUi?,
    keyframeBar: KeyframeBarUi?,
    beatBarOpen: Boolean,
    findsBeat: Boolean,
    wordTap: WordTapUi?,
    preview: EditorPreview?,
    isEmpty: Boolean,
    hasVideoClip: Boolean,
    selectedIsMissing: Boolean,
    selectedIsReversed: Boolean,
    selectedIsFill: Boolean,
    selectedIsAnimated: Boolean,
    selectedIsCutOut: Boolean,
    selectedHasBodyEffect: Boolean,
    selectedTakesSpot: Boolean,
    selectedIsMouth: Boolean,
    canCopyLook: Boolean,
    canReadAloud: Boolean,
    hiddenTools: ImmutableSet<SwitchableTool>,
    focusTargets: EditorFocusTargets,
    onIntent: (VideoEditorIntent) -> Unit,
) {
    val moveEarlierFocus = remember { FocusRequester() }
    val reorderToolFocus = remember { FocusRequester() }
    var focusAfterSwap by remember { mutableStateOf(FocusAfterSwap.NONE) }
    var openedFromTool by remember { mutableStateOf(false) }
    // Kept while a group's tools take the bar, so closing it shows the group where it was tapped (L-14); other tools start at the first one. Null is the main bar.
    val clipToolsScrolls = remember { mutableMapOf<ClipTools?, ScrollState>() }
    LaunchedEffect(clipTools) { clipToolsScrolls.keys.retainAll { it == clipTools } }
    val reordering = reorder != null
    val fromTool = reorder?.byDrag == false
    LaunchedEffect(reordering) {
        when {
            reordering -> {
                openedFromTool = fromTool
                if (fromTool) focusAfterSwap = FocusAfterSwap.MOVE_EARLIER
            }
            openedFromTool -> {
                openedFromTool = false
                focusAfterSwap = FocusAfterSwap.REORDER_TOOL
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .background(MemixColors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        val mode = when {
            reordering -> ToolBarMode.Reorder
            wordTap != null -> ToolBarMode.Words
            beatBarOpen -> ToolBarMode.Beats
            keyframeBar != null -> ToolBarMode.Keyframes
            else -> clipTools?.let { ToolBarMode.Clip(it, toolGroup) } ?: ToolBarMode.Main(toolGroup.takeUnless { isEmpty })
        }
        Crossfade(mode, animationSpec = tween(MemixMotion.durationPress), label = "tool bar") { shown ->
            when (shown) {
                is ToolBarMode.Main -> {
                    val tools = rememberMainTools(isEmpty, hasVideoClip, shown.group, hiddenTools, focusTargets, onIntent)
                    if (shown.group == null) {
                        ToolBar(tools, scroll = remember { clipToolsScrolls.getOrPut(null) { ScrollState(0) } })
                    } else {
                        ToolBar(tools, close = ToolBarClose(stringResource(Res.string.tool_group_back_main)) { onIntent(VideoEditorIntent.CloseToolGroup) })
                    }
                }
                is ToolBarMode.Clip -> {
                    val tools = rememberClipTools(shown.tools, shown.group, selectedIsMissing, selectedIsReversed, selectedIsFill, selectedIsAnimated, selectedIsCutOut, selectedHasBodyEffect, selectedTakesSpot, selectedIsMouth, canCopyLook, canReadAloud, hiddenTools, onIntent, reorderToolFocus, focusTargets)
                    if (shown.group == null) {
                        // Remembered here, so a bar that fades out stays where it is.
                        val scroll = remember(shown.tools) { clipToolsScrolls.getOrPut(shown.tools) { ScrollState(0) } }
                        ToolBar(tools, close = ToolBarClose(stringResource(Res.string.clip_tools_close)) { onIntent(VideoEditorIntent.ClearSelection) }, scroll = scroll)
                    } else {
                        ToolBar(tools, close = ToolBarClose(stringResource(Res.string.tool_group_back)) { onIntent(VideoEditorIntent.CloseToolGroup) })
                    }
                    FocusOnce(focusAfterSwap == FocusAfterSwap.REORDER_TOOL, reorderToolFocus) { focusAfterSwap = FocusAfterSwap.NONE }
                }
                // The bar reads the newest state, so the markers and the playhead answer stay current while it fades.
                ToolBarMode.Keyframes -> keyframeBar?.let { KeyframeBar(it, clipTools, preview, focusTargets, onIntent) }
                ToolBarMode.Beats -> BeatBar(findsBeat, onIntent)
                ToolBarMode.Words -> wordTap?.let { WordTapBar(it, onIntent) }
                ToolBarMode.Reorder -> {
                    ReorderBar(onIntent, moveEarlierFocus)
                    FocusOnce(focusAfterSwap == FocusAfterSwap.MOVE_EARLIER, moveEarlierFocus) { focusAfterSwap = FocusAfterSwap.NONE }
                }
            }
        }
    }
}

private enum class FocusAfterSwap { NONE, MOVE_EARLIER, REORDER_TOOL }

/** Moves focus to [requester] once, after the bar that holds it is laid out, when [wanted]. */
@Composable
private fun FocusOnce(wanted: Boolean, requester: FocusRequester, onDone: () -> Unit) {
    if (!wanted) return
    LaunchedEffect(requester) {
        requester.requestFocus()
        onDone()
    }
}

private sealed interface ToolBarMode {
    data class Main(val group: ToolGroup?) : ToolBarMode

    data class Clip(val tools: ClipTools, val group: ToolGroup?) : ToolBarMode

    data object Reorder : ToolBarMode

    data object Keyframes : ToolBarMode

    data object Beats : ToolBarMode

    data object Words : ToolBarMode
}

/**
 * Reorder mode's bar (spec P1-06 → Reorder → Moving by taps): Move earlier and Move later move the clip one place, Done
 * applies the order. Buttons rather than icon tools, so the words carry the meaning and nothing new is drawn. At large
 * font sizes they wrap onto a second line and the bar grows, rather than cutting a label.
 */
@Composable
private fun ReorderBar(onIntent: (VideoEditorIntent) -> Unit, moveEarlierFocus: FocusRequester) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MemixSize.toolbarHeight)
            // The tool bar's top edge, so the bar doesn't lose it for the length of the mode.
            .drawBehind { drawRect(MemixColors.hairline, Offset.Zero, Size(size.width, MemixStroke.strokeHairline.toPx())) }
            .padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2, Alignment.CenterVertically),
    ) {
        Button(stringResource(Res.string.reorder_move_earlier), { onIntent(VideoEditorIntent.ReorderStep(steps = -1)) }, Modifier.focusRequester(moveEarlierFocus))
        Button(stringResource(Res.string.reorder_move_later), { onIntent(VideoEditorIntent.ReorderStep(steps = 1)) })
        // Quiet: blue for the mode's one main action, and narrow enough that all three fit one line at 360 dp in English.
        Button(stringResource(UiRes.string.panel_done), { onIntent(VideoEditorIntent.ReorderDone) }, variant = ButtonVariant.Quiet)
    }
}

/**
 * Nothing selected (spec L-72): what most memes need first, then the rest, with the special tools behind Formats, Captions and Add;
 * [group] is the open one. Meme sounds is blue (it's meme-sound UI), Voiceover isn't: a recording is not a meme sound. An empty
 * project has only Add media and Camera: nothing to select, nothing to play a sound over, caption or record against.
 */
@Composable
private fun rememberMainTools(isEmpty: Boolean, hasVideoClip: Boolean, group: ToolGroup?, hidden: ImmutableSet<SwitchableTool>, focus: EditorFocusTargets, onIntent: (VideoEditorIntent) -> Unit): ImmutableList<ToolBarItem> {
    val edit = stringResource(Res.string.tool_edit)
    val memeSounds = stringResource(Res.string.tool_meme_sounds)
    val moments = stringResource(Res.string.tool_moments)
    val momentsClickLabel = stringResource(Res.string.tool_moments_click)
    val text = stringResource(UiRes.string.tool_text)
    val addMedia = stringResource(Res.string.tool_add_media)
    val camera = stringResource(Res.string.tool_camera)
    val cameraClickLabel = stringResource(Res.string.tool_camera_click)
    val quickCaption = stringResource(Res.string.tool_quick_caption)
    val quickCaptionClickLabel = stringResource(Res.string.tool_quick_caption_click)
    val beats = stringResource(Res.string.tool_beats)
    val beatsClickLabel = stringResource(Res.string.tool_beats_click)
    val voiceover = stringResource(Res.string.tool_voiceover)
    val overlay = stringResource(Res.string.tool_overlay)
    val talk = stringResource(Res.string.tool_talk)
    val talkClickLabel = stringResource(Res.string.tool_talk_click)
    val react = stringResource(Res.string.tool_react)
    val reactClickLabel = stringResource(Res.string.tool_react_click)
    val overlayClickLabel = stringResource(Res.string.tool_overlay_click)
    val stickers = stringResource(Res.string.tool_stickers)
    val stickersClickLabel = stringResource(Res.string.tool_stickers_click)
    val filters = stringResource(Res.string.tool_filters)
    val filtersClickLabel = stringResource(Res.string.tool_filters_click_all)
    val effects = stringResource(UiRes.string.tool_effects)
    val effectsClickLabel = stringResource(Res.string.tool_effects_click)
    val cutOut = stringResource(Res.string.tool_remove_bg)
    val cutOutClickLabel = stringResource(Res.string.tool_remove_bg_video_click)
    val speed = stringResource(Res.string.tool_speed)
    val speedClickLabel = stringResource(Res.string.tool_speed_click)
    val chat = stringResource(Res.string.tool_chat)
    val chatClickLabel = stringResource(Res.string.tool_chat_click)
    val autoCut = stringResource(Res.string.tool_auto_cut)
    val autoCutClickLabel = stringResource(Res.string.tool_auto_cut_click)
    val shortClips = stringResource(Res.string.tool_short_clips)
    val shortClipsClickLabel = stringResource(Res.string.tool_short_clips_click)
    val countdown = stringResource(Res.string.tool_countdown)
    val countdownClickLabel = stringResource(Res.string.tool_countdown_click)
    val autoCaptions = stringResource(Res.string.tool_auto_captions)
    val autoCaptionsClickLabel = stringResource(Res.string.tool_auto_captions_click)
    val translate = stringResource(Res.string.tool_translate)
    val translateClickLabel = stringResource(Res.string.tool_translate_click)
    val words = stringResource(Res.string.tool_words)
    val wordsClickLabel = stringResource(Res.string.tool_words_click)
    val captions = stringResource(Res.string.tool_group_captions)
    val captionsClickLabel = stringResource(Res.string.tool_group_captions_click)
    val formats = stringResource(Res.string.tool_group_formats)
    val formatsClickLabel = stringResource(Res.string.tool_group_formats_click)
    val add = stringResource(Res.string.tool_group_add)
    val addClickLabel = stringResource(Res.string.tool_group_add_click)
    return remember(group, hidden, captions, captionsClickLabel, formats, formatsClickLabel, add, addClickLabel, shortClips, shortClipsClickLabel, camera, cameraClickLabel, translate, translateClickLabel, autoCaptions, autoCaptionsClickLabel, words, wordsClickLabel, autoCut, autoCutClickLabel, countdown, countdownClickLabel, chat, chatClickLabel, talk, talkClickLabel, react, reactClickLabel, quickCaption, quickCaptionClickLabel, beats, beatsClickLabel, isEmpty, hasVideoClip, cutOut, cutOutClickLabel, edit, memeSounds, moments, momentsClickLabel, text, addMedia, voiceover, overlay, overlayClickLabel, stickers, stickersClickLabel, filters, filtersClickLabel, effects, effectsClickLabel, speed, speedClickLabel, focus, onIntent) {
        val addMediaTool = ToolBarItem(addMedia, MemixIcons.Create, { onIntent(VideoEditorIntent.AddMediaTool) }, focusRequester = focus.addMediaTool)
        val cameraTool = ToolBarItem(camera, MemixIcons.Camera, { onIntent(VideoEditorIntent.CameraTool) }, clickLabel = cameraClickLabel)
        if (isEmpty) return@remember listOf(addMediaTool, cameraTool).without(hidden, SwitchableTool.CAMERA to cameraTool).toImmutableList()
        val autoCaptionsTool = ToolBarItem(autoCaptions, MemixIcons.AutoCaptions, { onIntent(VideoEditorIntent.AutoCaptionsTool) }, clickLabel = autoCaptionsClickLabel, focusRequester = focus.autoCaptionsTool)
        val wordsTool = ToolBarItem(words, MemixIcons.Words, { onIntent(VideoEditorIntent.WordsTool) }, clickLabel = wordsClickLabel, focusRequester = focus.wordsTool)
        val translateTool = ToolBarItem(translate, MemixIcons.Translate, { onIntent(VideoEditorIntent.TranslateTool) }, clickLabel = translateClickLabel, focusRequester = focus.translateTool)
        val reactTool = ToolBarItem(react, MemixIcons.React, { onIntent(VideoEditorIntent.ReactTool) }, clickLabel = reactClickLabel, focusRequester = focus.reactTool)
        val talkTool = ToolBarItem(talk, MemixIcons.Talk, { onIntent(VideoEditorIntent.TalkTool) }, clickLabel = talkClickLabel, focusRequester = focus.talkTool)
        val chatTool = ToolBarItem(chat, MemixIcons.Bubble, { onIntent(VideoEditorIntent.ChatTool) }, clickLabel = chatClickLabel, focusRequester = focus.chatTool)
        val countdownTool = ToolBarItem(countdown, MemixIcons.Countdown, { onIntent(VideoEditorIntent.CountdownTool) }, clickLabel = countdownClickLabel, focusRequester = focus.countdownTool)
        val autoCutTool = ToolBarItem(autoCut, MemixIcons.AutoCut, { onIntent(VideoEditorIntent.AutoCutTool) }, clickLabel = autoCutClickLabel, focusRequester = focus.autoCutTool)
        val shortClipsTool = ToolBarItem(shortClips, MemixIcons.ShortClips, { onIntent(VideoEditorIntent.ShortClipsTool) }, clickLabel = shortClipsClickLabel, focusRequester = focus.shortClipsTool)
        val overlayTool = ToolBarItem(overlay, MemixIcons.Overlay, { onIntent(VideoEditorIntent.AddOverlayTool) }, clickLabel = overlayClickLabel, focusRequester = focus.overlayTool)
        val momentsTool = ToolBarItem(moments, MemixIcons.Moments, { onIntent(VideoEditorIntent.MomentsTool) }, clickLabel = momentsClickLabel, focusRequester = focus.momentsTool)
        val effectsTool = ToolBarItem(effects, MemixIcons.Effects, { onIntent(VideoEditorIntent.EffectsTool) }, clickLabel = effectsClickLabel, focusRequester = focus.effectsTool)
        val filtersTool = ToolBarItem(filters, MemixIcons.Adjust, { onIntent(VideoEditorIntent.FiltersAllTool) }, clickLabel = filtersClickLabel, focusRequester = focus.filtersTool)
        val beatsTool = ToolBarItem(beats, MemixIcons.Beats, { onIntent(VideoEditorIntent.BeatsTool) }, clickLabel = beatsClickLabel, focusRequester = focus.beatsTool)
        val cutOutTool = ToolBarItem(cutOut, MemixIcons.Cutout, { onIntent(VideoEditorIntent.CutOutMainTool) }, clickLabel = cutOutClickLabel, focusRequester = focus.cutOutTool)
        val tools = listOfNotNull(
            // The five that show whole at 360 dp are what most memes need; Moments peeks in and says the bar scrolls.
            ToolBarItem(edit, MemixIcons.Edit, { onIntent(VideoEditorIntent.EditTool) }),
            ToolBarItem(memeSounds, MemixIcons.Sounds, { onIntent(VideoEditorIntent.MemeSoundsTool) }, ToolTone.MemeSound, focusRequester = focus.memeSoundsTool),
            ToolBarItem(text, MemixIcons.Text, { onIntent(VideoEditorIntent.TextTool) }, focusRequester = focus.textTool),
            ToolBarItem(quickCaption, MemixIcons.CaptionBars, { onIntent(VideoEditorIntent.QuickCaptionTool) }, clickLabel = quickCaptionClickLabel, focusRequester = focus.quickCaptionTool),
            ToolBarItem(stickers, MemixIcons.Sticker, { onIntent(VideoEditorIntent.StickersTool) }, clickLabel = stickersClickLabel, focusRequester = focus.stickersTool),
            momentsTool,
            effectsTool,
            reactTool,
            talkTool,
            chatTool,
            countdownTool,
            autoCutTool,
            // One long video, so only with a video clip.
            shortClipsTool.takeIf { hasVideoClip },
            autoCaptionsTool,
            wordsTool,
            translateTool,
            addMediaTool,
            cameraTool,
            overlayTool,
            filtersTool,
            ToolBarItem(voiceover, MemixIcons.Mic, { onIntent(VideoEditorIntent.VoiceoverTool) }, focusRequester = focus.voiceoverTool),
            beatsTool,
            // The last two act on the video clip under the playhead (spec P4-13, P4-09 → Entry and exit); absent with no video clip.
            cutOutTool.takeIf { hasVideoClip },
            ToolBarItem(speed, MemixIcons.Speed, { onIntent(VideoEditorIntent.SpeedMainTool) }, clickLabel = speedClickLabel, focusRequester = focus.speedTool).takeIf { hasVideoClip },
        ).without(
            hidden,
            SwitchableTool.OVERLAY to overlayTool,
            SwitchableTool.CAMERA to cameraTool,
            SwitchableTool.REACTION to reactTool,
            SwitchableTool.TALK to talkTool,
            SwitchableTool.CHAT to chatTool,
            SwitchableTool.COUNTDOWN to countdownTool,
            SwitchableTool.AUTO_CUT to autoCutTool,
            SwitchableTool.SHORT_CLIPS to shortClipsTool,
            SwitchableTool.AUTO_CAPTIONS to autoCaptionsTool,
            SwitchableTool.TAP_WORDS to wordsTool,
            SwitchableTool.TRANSLATE to translateTool,
            SwitchableTool.MOMENTS to momentsTool,
            SwitchableTool.EFFECTS to effectsTool,
            SwitchableTool.FILTERS to filtersTool,
            SwitchableTool.BEATS to beatsTool,
            SwitchableTool.VIDEO_REMOVE_BG to cutOutTool,
        )
        val groups = listOf(
            GroupedTools(
                ToolGroup.FORMATS,
                ToolBarItem(formats, MemixIcons.Formats, { onIntent(VideoEditorIntent.OpenToolGroup(ToolGroup.FORMATS)) }, clickLabel = formatsClickLabel, focusRequester = focus.formatsGroup),
                setOf(reactTool, talkTool, chatTool, countdownTool, autoCutTool, shortClipsTool),
            ),
            GroupedTools(
                ToolGroup.CAPTIONS,
                ToolBarItem(captions, MemixIcons.AutoCaptions, { onIntent(VideoEditorIntent.OpenToolGroup(ToolGroup.CAPTIONS)) }, clickLabel = captionsClickLabel, focusRequester = focus.captionsGroup),
                setOf(autoCaptionsTool, wordsTool, translateTool),
            ),
            GroupedTools(
                ToolGroup.ADD,
                ToolBarItem(add, MemixIcons.Create, { onIntent(VideoEditorIntent.OpenToolGroup(ToolGroup.ADD)) }, clickLabel = addClickLabel, focusRequester = focus.addGroup),
                setOf(addMediaTool, cameraTool, overlayTool),
            ),
        )
        tools.grouped(groups, open = group)
    }
}

/**
 * The selected item's tools in the spec's order. Split comes first on clips (the most used cut), Volume first on
 * sounds, and Delete third at most, so "Split, then Delete" works without scrolling at 360 dp. Move here moves every
 * item but main clips, which reorder instead. Replace is a main clip's last tool, and its first when the clip's file
 * is missing ([isMissing]): it's the one tool that fixes it, and the missing-file toast names it.
 */
@Composable
private fun rememberClipTools(
    clipTools: ClipTools,
    group: ToolGroup?,
    isMissing: Boolean,
    isReversed: Boolean,
    isFill: Boolean,
    isAnimated: Boolean,
    isCutOut: Boolean,
    hasBodyEffect: Boolean,
    takesSpot: Boolean,
    isMouth: Boolean,
    canCopyLook: Boolean,
    canReadAloud: Boolean,
    hidden: ImmutableSet<SwitchableTool>,
    onIntent: (VideoEditorIntent) -> Unit,
    reorderFocus: FocusRequester,
    focus: EditorFocusTargets,
): ImmutableList<ToolBarItem> {
    val split = stringResource(Res.string.tool_split)
    val delete = stringResource(UiRes.string.tool_delete)
    val duplicate = stringResource(UiRes.string.tool_duplicate)
    val reorder = stringResource(Res.string.tool_reorder)
    val volume = stringResource(Res.string.tool_volume)
    val audioEffects = stringResource(Res.string.tool_audio_effects)
    val cleanUpLabel = stringResource(Res.string.tool_clean_up)
    val cleanUpClick = stringResource(Res.string.tool_clean_up_click)
    val moveHere = stringResource(Res.string.tool_move_here)
    val moveHereClickLabel = stringResource(Res.string.tool_move_here_a11y)
    val replace = stringResource(UiRes.string.tool_replace)
    val detach = stringResource(Res.string.tool_detach_audio)
    val textTools = rememberTextTools(onIntent, focus)
    val readAloudLabel = stringResource(Res.string.tool_read_aloud)
    val readAloudClick = stringResource(Res.string.tool_read_aloud_click)
    val looksLabel = stringResource(Res.string.tool_looks)
    val looksClick = stringResource(Res.string.tool_looks_click)
    val animateLabel = stringResource(Res.string.tool_animate)
    val animateClick = stringResource(if (isAnimated) Res.string.tool_animate_click_on else Res.string.tool_animate_click)
    val position = stringResource(UiRes.string.tool_position)
    val opacity = stringResource(UiRes.string.tool_layer_opacity)
    val layerOrder = stringResource(Res.string.tool_layer_order)
    val layoutLabel = stringResource(Res.string.tool_layout)
    val blendLabel = stringResource(Res.string.tool_blend)
    val blendClick = stringResource(Res.string.tool_blend_click)
    val reframeLabel = stringResource(Res.string.tool_reframe)
    val reframeClick = stringResource(Res.string.tool_reframe_click)
    val steadyLabel = stringResource(Res.string.tool_steady)
    val steadyClick = stringResource(Res.string.tool_steady_click)
    val eyeContactLabel = stringResource(Res.string.tool_eye_contact)
    val eyeContactClick = stringResource(Res.string.tool_eye_contact_click)
    val copyLookLabel = stringResource(Res.string.tool_copy_look)
    val copyLookClick = stringResource(Res.string.tool_copy_look_click)
    val layoutClick = stringResource(Res.string.tool_layout_click)
    val keyframesLabel = stringResource(Res.string.tool_keyframes)
    val keyframesClick = stringResource(Res.string.tool_keyframes_click)
    val greenScreenLabel = stringResource(Res.string.tool_green_screen)
    val greenScreenClick = stringResource(Res.string.tool_green_screen_click)
    val cutOutLabel = stringResource(Res.string.tool_remove_bg)
    val cutOutClick = stringResource(Res.string.tool_remove_bg_video_click)
    val bodyLabel = stringResource(UiRes.string.body_effects)
    val bodyClick = stringResource(Res.string.tool_body_effects_click)
    val maskLabel = stringResource(Res.string.tool_mask)
    val maskClick = stringResource(Res.string.tool_mask_click)
    val filtersLabel = stringResource(Res.string.tool_filters)
    val filtersClick = stringResource(Res.string.tool_filters_click_clip)
    val speedLabel = stringResource(Res.string.tool_speed)
    val speedClick = stringResource(Res.string.tool_speed_click)
    val transitionLabel = stringResource(Res.string.tool_transition)
    val transitionClick = stringResource(Res.string.tool_transition_click)
    val reverseLabel = stringResource(Res.string.tool_reverse)
    val reverseClick = stringResource(if (isReversed) Res.string.tool_reverse_click_on else Res.string.tool_reverse_click_off)
    val freezeLabel = stringResource(Res.string.tool_freeze_frame)
    val freezeClick = stringResource(Res.string.tool_freeze_frame_click)
    val cropLabel = stringResource(UiRes.string.tool_crop)
    // The tool names what the tap will do: on a Fit clip it reads Fill, on a Fill clip Fit (spec P4-16 → Tool bars).
    val fillFitLabel = stringResource(if (isFill) Res.string.canvas_fit else Res.string.canvas_fill)
    val fillFitClick = stringResource(if (isFill) Res.string.tool_clip_fit_click else Res.string.tool_clip_fill_click)
    val intensityLabel = stringResource(Res.string.tool_intensity)
    val spotLabel = stringResource(if (clipTools == ClipTools.EFFECT) Res.string.tool_spot else Res.string.tool_follow)
    val spotClick = stringResource(if (clipTools == ClipTools.EFFECT) Res.string.tool_spot_click else Res.string.tool_follow_click)
    val censorLabel = stringResource(UiRes.string.tool_censor)
    val censorClick = stringResource(Res.string.tool_censor_click)
    val talkLabel = stringResource(Res.string.tool_talk)
    val talkClick = stringResource(Res.string.tool_talk_click_mouth)
    val changeEffectLabel = stringResource(Res.string.effects_change_title)
    val changeEffectClick = stringResource(Res.string.tool_effect_change_click)
    val replaceStickerClick = stringResource(Res.string.tool_replace_sticker_click)
    val frameLabel = stringResource(Res.string.tool_group_frame)
    val frameClick = stringResource(Res.string.tool_group_frame_click)
    val speedGroupClick = stringResource(Res.string.tool_group_speed_click)
    val cutOutGroupLabel = stringResource(Res.string.tool_group_cut_out)
    val cutOutGroupClick = stringResource(Res.string.tool_group_cut_out_click)
    val reversedState = stringResource(Res.string.a11y_state_reversed)
    val cutOutState = stringResource(Res.string.a11y_state_cutout)
    return remember(clipTools, group, hidden, readAloudLabel, readAloudClick, canReadAloud, cleanUpLabel, cleanUpClick, bodyLabel, bodyClick, hasBodyEffect, reframeLabel, reframeClick, steadyLabel, steadyClick, eyeContactLabel, eyeContactClick, copyLookLabel, copyLookClick, canCopyLook, layoutLabel, layoutClick, blendLabel, blendClick, spotLabel, spotClick, censorLabel, censorClick, takesSpot, isMouth, talkLabel, talkClick, frameLabel, frameClick, speedGroupClick, cutOutGroupLabel, cutOutGroupClick, reversedState, cutOutState, replaceStickerClick, isReversed, isFill, isAnimated, looksLabel, looksClick, animateLabel, animateClick, cropLabel, fillFitLabel, fillFitClick, reverseLabel, reverseClick, freezeLabel, freezeClick, speedLabel, speedClick, transitionLabel, transitionClick, intensityLabel, changeEffectLabel, changeEffectClick, isMissing, isCutOut, greenScreenLabel, greenScreenClick, cutOutLabel, cutOutClick, maskLabel, maskClick, filtersLabel, filtersClick, split, delete, duplicate, reorder, volume, audioEffects, moveHere, moveHereClickLabel, replace, detach, textTools, position, opacity, layerOrder, keyframesLabel, keyframesClick, onIntent, reorderFocus, focus) {
        val splitTool = ToolBarItem(split, MemixIcons.Split, { onIntent(VideoEditorIntent.SplitSelected) })
        val deleteTool = ToolBarItem(delete, MemixIcons.Delete, { onIntent(VideoEditorIntent.DeleteSelected) }, ToolTone.Danger)
        val duplicateTool = ToolBarItem(duplicate, MemixIcons.Duplicate, { onIntent(VideoEditorIntent.DuplicateSelected) })
        // Its name is its label; "move to playhead" follows as the click label, since "here" means the playhead (spec
        // P1-06 → Accessibility).
        val moveHereTool = ToolBarItem(moveHere, MemixIcons.MoveHere, { onIntent(VideoEditorIntent.MoveHereSelected) }, clickLabel = moveHereClickLabel)
        val volumeTool = ToolBarItem(volume, MemixIcons.Volume, { onIntent(VideoEditorIntent.VolumeTool) }, focusRequester = focus.volumeTool)
        val audioEffectsTool = ToolBarItem(audioEffects, MemixIcons.AudioEffects, { onIntent(VideoEditorIntent.AudioEffectsTool) }, focusRequester = focus.audioEffectsTool)
        // Beside Audio effects for a sound, beside Detach audio for a video (L-53).
        val cleanUpTool = ToolBarItem(cleanUpLabel, MemixIcons.CleanUp, { onIntent(VideoEditorIntent.CleanUpTool) }, clickLabel = cleanUpClick, focusRequester = focus.cleanUpTool)
        val replaceTool = ToolBarItem(replace, MemixIcons.Replace, { onIntent(VideoEditorIntent.ReplaceSelected) }, focusRequester = focus.replaceTool)
        val reorderTool = ToolBarItem(reorder, MemixIcons.Reorder, { onIntent(VideoEditorIntent.StartReorderSelected) }, focusRequester = reorderFocus)
        val positionTool = ToolBarItem(position, MemixIcons.Position, { onIntent(VideoEditorIntent.OpenOverlayPanel(OverlayPanel.POSITION)) }, focusRequester = focus.positionTool)
        val opacityTool = ToolBarItem(opacity, MemixIcons.Opacity, { onIntent(VideoEditorIntent.OpenOverlayPanel(OverlayPanel.OPACITY)) }, focusRequester = focus.opacityTool)
        val layerOrderTool = ToolBarItem(layerOrder, MemixIcons.Layers, { onIntent(VideoEditorIntent.OpenOverlayPanel(OverlayPanel.ORDER)) }, focusRequester = focus.layerOrderTool)
        val layoutTool = ToolBarItem(layoutLabel, MemixIcons.React, { onIntent(VideoEditorIntent.OpenOverlayPanel(OverlayPanel.LAYOUT)) }, clickLabel = layoutClick, focusRequester = focus.layoutTool)
        val blendTool = ToolBarItem(blendLabel, MemixIcons.Blend, { onIntent(VideoEditorIntent.OpenOverlayPanel(OverlayPanel.BLEND)) }, clickLabel = blendClick, focusRequester = focus.blendTool)
        val looksTool = ToolBarItem(looksLabel, MemixIcons.Looks, { onIntent(VideoEditorIntent.LooksTool) }, clickLabel = looksClick, focusRequester = focus.looksTool)
        // A switch like Reverse: with any animation set it takes the active look, and is spoken "Animate, on" (spec P4-11 → The tools in the bar).
        val animateTool = ToolBarItem(animateLabel, MemixIcons.Animate, { onIntent(VideoEditorIntent.AnimateTool) }, if (isAnimated) ToolTone.Active else ToolTone.Default, animateClick, focusRequester = focus.animateTool, switchOn = isAnimated)
        val keyframesTool = ToolBarItem(keyframesLabel, MemixIcons.Keyframe, { onIntent(VideoEditorIntent.KeyframesTool) }, clickLabel = keyframesClick, focusRequester = focus.keyframesTool)
        // Remove BG sits right after Green screen: both produce alpha (spec P4-13 → Entry and exit). On, it opens the panel to edit the cut.
        val cutOutTool = ToolBarItem(cutOutLabel, MemixIcons.Cutout, { onIntent(VideoEditorIntent.CutOutTool) }, if (isCutOut) ToolTone.Active else ToolTone.Default, cutOutClick, focusRequester = focus.cutOutTool, switchOn = isCutOut)
        val bodyTool = ToolBarItem(bodyLabel, MemixIcons.BodyEffects, { onIntent(VideoEditorIntent.BodyTool) }, if (hasBodyEffect) ToolTone.Active else ToolTone.Default, bodyClick, focusRequester = focus.bodyTool, switchOn = hasBodyEffect)
        val greenScreenTool = ToolBarItem(greenScreenLabel, MemixIcons.GreenScreen, { onIntent(VideoEditorIntent.GreenScreenTool) }, clickLabel = greenScreenClick, focusRequester = focus.greenScreenTool)
        val maskTool = ToolBarItem(maskLabel, MemixIcons.Mask, { onIntent(VideoEditorIntent.MaskTool) }, clickLabel = maskClick, focusRequester = focus.maskTool)
        val filtersTool = ToolBarItem(filtersLabel, MemixIcons.Adjust, { onIntent(VideoEditorIntent.FiltersTool) }, clickLabel = filtersClick, focusRequester = focus.filtersTool)
        // Right after Color and Animate, the jobs it takes to the other clips; absent when there is no other clip (spec L-50).
        val copyLookTool = ToolBarItem(copyLookLabel, MemixIcons.CopyLook, { onIntent(VideoEditorIntent.CopyLookTool) }, clickLabel = copyLookClick, focusRequester = focus.copyLookTool)
        // After Keyframes and before Duplicate: the rarer job for a meme, so Delete and Speed stay in view at 360 dp (spec P4-08 → The tool and the cut).
        val transitionTool = ToolBarItem(transitionLabel, MemixIcons.Transition, { onIntent(VideoEditorIntent.TransitionTool) }, clickLabel = transitionClick, focusRequester = focus.transitionTool)
        val speedTool = ToolBarItem(speedLabel, MemixIcons.Speed, { onIntent(VideoEditorIntent.SpeedTool) }, clickLabel = speedClick, focusRequester = focus.speedTool)
        // A switch: on takes the active look and the click label names the tap (spec P4-10 → Reverse). Freeze frame acts at once, with no panel.
        val reverseTool = ToolBarItem(reverseLabel, MemixIcons.Reverse, { onIntent(VideoEditorIntent.ReverseTool) }, if (isReversed) ToolTone.Active else ToolTone.Default, reverseClick, switchOn = isReversed)
        val freezeTool = ToolBarItem(freezeLabel, MemixIcons.Freeze, { onIntent(VideoEditorIntent.FreezeFrameTool) }, clickLabel = freezeClick)
        val cropTool = ToolBarItem(cropLabel, MemixIcons.Crop, { onIntent(VideoEditorIntent.CropTool) }, focusRequester = focus.cropTool)
        val fillFitTool = ToolBarItem(fillFitLabel, if (isFill) MemixIcons.Fit else MemixIcons.Fill, { onIntent(VideoEditorIntent.FillFitTool) }, clickLabel = fillFitClick)
        val clipPositionTool = ToolBarItem(position, MemixIcons.Position, { onIntent(VideoEditorIntent.ClipPositionTool) }, focusRequester = focus.positionTool)
        val intensityTool = ToolBarItem(intensityLabel, MemixIcons.Adjust, { onIntent(VideoEditorIntent.IntensityTool) }, focusRequester = focus.intensityTool)
        val changeEffectTool = ToolBarItem(changeEffectLabel, MemixIcons.Replace, { onIntent(VideoEditorIntent.ChangeEffectTool) }, clickLabel = changeEffectClick, focusRequester = focus.changeEffectTool)
        val spotTool = ToolBarItem(spotLabel, MemixIcons.Spot, { onIntent(VideoEditorIntent.SpotTool) }, clickLabel = spotClick, focusRequester = focus.spotTool)
        val reframeTool = ToolBarItem(reframeLabel, MemixIcons.Reframe, { onIntent(VideoEditorIntent.ReframeTool) }, clickLabel = reframeClick, focusRequester = focus.reframeTool)
        val steadyTool = ToolBarItem(steadyLabel, MemixIcons.Steady, { onIntent(VideoEditorIntent.SteadyTool) }, clickLabel = steadyClick, focusRequester = focus.steadyTool)
        val eyeContactTool = ToolBarItem(eyeContactLabel, MemixIcons.EyeContact, { onIntent(VideoEditorIntent.EyeContactTool) }, clickLabel = eyeContactClick, focusRequester = focus.eyeContactTool)
        // A mouth's first tool is what it says (L-38).
        val talkTool = ToolBarItem(talkLabel, MemixIcons.Talk, { onIntent(VideoEditorIntent.OpenOverlayPanel(OverlayPanel.TALK)) }, clickLabel = talkClick, focusRequester = focus.talkTool)
        // No bar has both, so the two share where the focus goes back to.
        val censorTool = ToolBarItem(censorLabel, MemixIcons.Censor, { onIntent(VideoEditorIntent.CensorTool) }, clickLabel = censorClick, focusRequester = focus.spotTool)
        val everyTool: ImmutableList<ToolBarItem> = when (clipTools) {
            // An effect's tools (spec P4-06 → The tool and the bars): Intensity and Delete first so both show whole at 360 dp; no Keyframes, Volume or Position.
            // Only an effect that moves the camera can happen at a spot (L-30).
            ClipTools.EFFECT -> listOfNotNull(spotTool.takeIf { takesSpot }, intensityTool, deleteTool, changeEffectTool, splitTool, moveHereTool, duplicateTool).toImmutableList()
            // The overlay's own tools (spec P4-01b → Overlay tool bar): Position (the no-drag route) and Opacity first, Delete third.
            // A missing file puts Delete first and leaves out what acts on nothing visible.
            ClipTools.VIDEO_OVERLAY -> {
                val detachTool = ToolBarItem(detach, MemixIcons.DetachAudio, { onIntent(VideoEditorIntent.DetachAudioSelected(fileMissing = isMissing)) })
                // Speed after Volume (spec P4-09 → The tool and the bars); a missing file has nothing to retime.
                // Crop after Reverse, with the picture tools (spec P4-09 → Final bars, P4-16); a missing file has nothing to crop.
                val rest = listOf(splitTool, volumeTool, speedTool, reverseTool, cropTool, steadyTool, keyframesTool, layerOrderTool, moveHereTool, duplicateTool, cleanUpTool, detachTool).filterNot { isMissing && (it === cleanUpTool || it === steadyTool || it === keyframesTool || it === speedTool || it === reverseTool || it === cropTool) }
                // Layout (L-36), then Green screen: the common overlay job is a character on green (spec P4-04 → The tool in the bars); a missing file has no picture to key.
                (if (isMissing) listOf(deleteTool) + rest else listOf(positionTool, opacityTool, deleteTool, layoutTool, blendTool, animateTool, greenScreenTool, cutOutTool, maskTool, bodyTool, censorTool, eyeContactTool, filtersTool) + rest).toImmutableList()
            }
            ClipTools.PHOTO_OVERLAY -> {
                val rest = listOf(splitTool, cropTool, keyframesTool, layerOrderTool, moveHereTool, duplicateTool).filterNot { isMissing && (it === keyframesTool || it === cropTool) }
                (if (isMissing) listOf(deleteTool) + rest else listOf(positionTool, opacityTool, deleteTool, layoutTool, blendTool, animateTool, greenScreenTool, maskTool, censorTool, filtersTool) + rest).toImmutableList()
            }
            // Volume second, because lowering the original under a meme sound is the next most common job; Detach audio
            // with the rare tools (spec P1-06 → Clip tool bar). A clip with no sound keeps both; they explain on tap.
            ClipTools.VIDEO_CLIP -> {
                val detachTool = ToolBarItem(detach, MemixIcons.DetachAudio, { onIntent(VideoEditorIntent.DetachAudioSelected(fileMissing = isMissing)) })
                // The final order (spec P4-09 → Final bars): the time tools, then the picture tools Crop, Fill or Fit, Position, Animate (L-43), Filters, Green screen, Mask, Keyframes;
                // a clip whose file is missing has nothing to crop, fit, move, filter, key, mask or animate (spec P4-16 → Tool bars).
                val usual = listOfNotNull(splitTool, volumeTool, deleteTool, speedTool.takeUnless { isMissing }, freezeTool.takeUnless { isMissing }, reverseTool.takeUnless { isMissing }, cropTool.takeUnless { isMissing }, fillFitTool.takeUnless { isMissing }, clipPositionTool.takeUnless { isMissing }, reframeTool.takeUnless { isMissing }, steadyTool.takeUnless { isMissing }, animateTool.takeUnless { isMissing }, filtersTool.takeUnless { isMissing }, copyLookTool.takeIf { canCopyLook && !isMissing }, censorTool.takeUnless { isMissing }, eyeContactTool.takeUnless { isMissing }, greenScreenTool.takeUnless { isMissing }, cutOutTool.takeUnless { isMissing }, maskTool.takeUnless { isMissing }, bodyTool.takeUnless { isMissing }, keyframesTool.takeUnless { isMissing }, transitionTool.takeUnless { isMissing }, duplicateTool, cleanUpTool.takeUnless { isMissing }, detachTool, reorderTool)
                (if (isMissing) listOf(replaceTool) + usual else usual + replaceTool).toImmutableList()
            }
            ClipTools.PHOTO_CLIP -> {
                // A photo's framing can be keyed since P4-16, so Keyframes joins the picture tools.
                val usual = listOfNotNull(splitTool, deleteTool, cropTool.takeUnless { isMissing }, fillFitTool.takeUnless { isMissing }, clipPositionTool.takeUnless { isMissing }, animateTool.takeUnless { isMissing }, filtersTool.takeUnless { isMissing }, copyLookTool.takeIf { canCopyLook && !isMissing }, censorTool.takeUnless { isMissing }, greenScreenTool.takeUnless { isMissing }, maskTool.takeUnless { isMissing }, keyframesTool.takeUnless { isMissing }, transitionTool.takeUnless { isMissing }, duplicateTool, reorderTool)
                (if (isMissing) listOf(replaceTool) + usual else usual + replaceTool).toImmutableList()
            }
            // A frozen frame is a photo clip without Replace (spec P4-10 → The freeze clip's bar): its picture is a copy of a frame, so there is no file to swap.
            ClipTools.FREEZE_CLIP -> {
                listOfNotNull(splitTool, deleteTool, cropTool, fillFitTool, clipPositionTool, animateTool, filtersTool, copyLookTool.takeIf { canCopyLook }, censorTool, greenScreenTool, maskTool, keyframesTool, transitionTool, duplicateTool, reorderTool).toImmutableList()
            }
            // Audio effects fourth, so it shows without scrolling at 360 dp (spec P3-09 → Entry and exit).
            ClipTools.SOUND -> persistentListOf(
                volumeTool,
                splitTool,
                deleteTool,
                audioEffectsTool,
                cleanUpTool,
                keyframesTool,
                moveHereTool,
                duplicateTool,
            )
            // What people do with a caption first; Delete before Split, since a caption is deleted more often than cut
            // (spec P1-10 → Text clip tools). The first four fit at 360 dp.
            ClipTools.TEXT -> {
                val readAloudTool = ToolBarItem(readAloudLabel, MemixIcons.ReadAloud, { onIntent(VideoEditorIntent.ReadAloudTool) }, clickLabel = readAloudClick, focusRequester = focus.readAloudTool)
                (textTools + listOfNotNull(deleteTool, readAloudTool.takeIf { canReadAloud }, looksTool, animateTool, spotTool, keyframesTool, splitTool, moveHereTool, duplicateTool)).toImmutableList()
            }
            // A sticker's own tools (spec P4-12 → The sticker on the timeline and the bar): Position (the no-drag route), Opacity and Delete stay whole beside Close at 360 dp.
            ClipTools.STICKER -> {
                val replaceStickerTool = ToolBarItem(replace, MemixIcons.Replace, { onIntent(VideoEditorIntent.ReplaceSelected) }, clickLabel = replaceStickerClick, focusRequester = focus.replaceTool)
                listOfNotNull(talkTool.takeIf { isMouth }, positionTool, spotTool, deleteTool, animateTool, opacityTool, splitTool, keyframesTool, moveHereTool, duplicateTool, replaceStickerTool).toImmutableList()
            }
        }
        val tools = everyTool.without(
            hidden,
            SwitchableTool.TALK to talkTool,
            SwitchableTool.REACTION to layoutTool,
            SwitchableTool.BLEND to blendTool,
            SwitchableTool.ANIMATE to animateTool,
            SwitchableTool.GREEN_SCREEN to greenScreenTool,
            SwitchableTool.VIDEO_REMOVE_BG to cutOutTool,
            SwitchableTool.MASK to maskTool,
            SwitchableTool.BODY_EFFECTS to bodyTool,
            SwitchableTool.VIDEO_CENSOR to censorTool,
            SwitchableTool.EYE_CONTACT to eyeContactTool,
            SwitchableTool.FILTERS to filtersTool,
            SwitchableTool.COPY_LOOK to copyLookTool,
            SwitchableTool.STEADY to steadyTool,
            SwitchableTool.REFRAME to reframeTool,
            SwitchableTool.KEYFRAMES to keyframesTool,
            SwitchableTool.CLEAN_UP to cleanUpTool,
            SwitchableTool.AUDIO_EFFECTS to audioEffectsTool,
            SwitchableTool.REVERSE to reverseTool,
            SwitchableTool.FREEZE_FRAME to freezeTool,
            SwitchableTool.TRANSITIONS to transitionTool,
            SwitchableTool.TEXT_LOOKS to looksTool,
            SwitchableTool.SPOT to spotTool,
            SwitchableTool.EFFECTS to intensityTool,
            SwitchableTool.EFFECTS to changeEffectTool,
        )
        // The three groups (L-14). Speed and Cut out take the active look while a switch inside them is on.
        val groups = listOfNotNull(
            GroupedTools(
                ToolGroup.SPEED,
                ToolBarItem(speedLabel, MemixIcons.Speed, { onIntent(VideoEditorIntent.OpenToolGroup(ToolGroup.SPEED)) }, if (isReversed) ToolTone.Active else ToolTone.Default, speedGroupClick, focus.speedGroup, state = reversedState.takeIf { isReversed }),
                setOf(speedTool, freezeTool, reverseTool),
            ),
            GroupedTools(
                ToolGroup.FRAME,
                ToolBarItem(frameLabel, MemixIcons.Crop, { onIntent(VideoEditorIntent.OpenToolGroup(ToolGroup.FRAME)) }, clickLabel = frameClick, focusRequester = focus.frameGroup),
                setOf(cropTool, fillFitTool, clipPositionTool, reframeTool, steadyTool),
            ),
            // Named after Remove BG, so it needs it: a photo keeps Green screen and Mask in the bar.
            GroupedTools(
                ToolGroup.CUT_OUT,
                ToolBarItem(cutOutGroupLabel, MemixIcons.Cutout, { onIntent(VideoEditorIntent.OpenToolGroup(ToolGroup.CUT_OUT)) }, if (isCutOut || hasBodyEffect) ToolTone.Active else ToolTone.Default, cutOutGroupClick, focus.cutOutGroup, state = if (isCutOut) cutOutState else bodyLabel.takeIf { hasBodyEffect }),
                setOf(greenScreenTool, cutOutTool, maskTool, bodyTool),
            ).takeIf { cutOutTool in tools },
        )
        tools.grouped(groups, open = group)
    }
}

/** The bar without the tools that are hidden (P6-14); a group left empty goes with them. */
private fun List<ToolBarItem>.without(hidden: Set<SwitchableTool>, vararg switchable: Pair<SwitchableTool, ToolBarItem>): List<ToolBarItem> {
    val gone = switchable.filter { (tool, _) -> tool in hidden }.map { (_, item) -> item }
    return filterNot { it in gone }
}

private class GroupedTools(val group: ToolGroup, val tool: ToolBarItem, val members: Set<ToolBarItem>)

/**
 * The bar with each group's tools behind the group's one tool, at the place of its first member; with [open], that group's tools
 * alone. A group with a single tool on this item stays that tool, so no tap opens a bar with one thing in it.
 */
private fun List<ToolBarItem>.grouped(groups: List<GroupedTools>, open: ToolGroup?): ImmutableList<ToolBarItem> {
    groups.firstOrNull { it.group == open }?.let { shown ->
        val members = filter { it in shown.members }
        if (members.isNotEmpty()) return members.toImmutableList()
    }
    val replacing = groups.filter { candidate -> count { it in candidate.members } > 1 }
    return map { tool -> replacing.firstOrNull { tool in it.members }?.tool ?: tool }.distinct().toImmutableList()
}

/** Edit text, Style and Position: a caption's own tools, which always act (spec P1-10 → Text clip tools). */
@Composable
private fun rememberTextTools(onIntent: (VideoEditorIntent) -> Unit, focus: EditorFocusTargets): List<ToolBarItem> {
    val editText = stringResource(UiRes.string.tool_edit_text)
    val style = stringResource(UiRes.string.tool_style)
    val position = stringResource(UiRes.string.tool_position)
    return remember(editText, style, position, onIntent, focus) {
        listOf(
            ToolBarItem(editText, MemixIcons.EditText, { onIntent(VideoEditorIntent.EditTextSelected) }),
            ToolBarItem(style, MemixIcons.Style, { onIntent(VideoEditorIntent.OpenTextPanel(TextPanel.STYLE)) }, focusRequester = focus.styleTool),
            ToolBarItem(position, MemixIcons.Position, { onIntent(VideoEditorIntent.OpenTextPanel(TextPanel.POSITION)) }, focusRequester = focus.positionTool),
        )
    }
}

/**
 * The controls focus goes back to after a surface closes (spec P1-06 → Accessibility): the opener of a pick, the sounds
 * sheet or the Volume panel, or the Volume tool of a sound that just landed. Remembered once per editor screen.
 */
@Stable
internal class EditorFocusTargets {
    val addMediaTool = FocusRequester()
    val addMediaTile = FocusRequester()
    val replaceTool = FocusRequester()
    val memeSoundsTool = FocusRequester()
    val addSoundPill = FocusRequester()
    val volumeTool = FocusRequester()
    val audioEffectsTool = FocusRequester()
    val cleanUpTool = FocusRequester()
    val voiceoverTool = FocusRequester()
    val textTool = FocusRequester()
    val quickCaptionTool = FocusRequester()
    val beatsTool = FocusRequester()
    val styleTool = FocusRequester()
    val positionTool = FocusRequester()
    val selectedCaption = FocusRequester()
    val ratioPill = FocusRequester()
    val overlayTool = FocusRequester()
    val opacityTool = FocusRequester()
    val layerOrderTool = FocusRequester()
    val selectedOverlay = FocusRequester()
    val keyframesTool = FocusRequester()
    val addKeyframeTool = FocusRequester()
    val easingTool = FocusRequester()
    val greenScreenTool = FocusRequester()
    val cutOutTool = FocusRequester()
    val bodyTool = FocusRequester()
    val maskTool = FocusRequester()
    val filtersTool = FocusRequester()
    val effectsTool = FocusRequester()
    val changeEffectTool = FocusRequester()
    val intensityTool = FocusRequester()
    val transitionTool = FocusRequester()
    val speedTool = FocusRequester()
    val looksTool = FocusRequester()
    val animateTool = FocusRequester()
    val cropTool = FocusRequester()
    val stickersTool = FocusRequester()
    val momentsTool = FocusRequester()
    val reactTool = FocusRequester()
    val talkTool = FocusRequester()
    val chatTool = FocusRequester()
    val autoCutTool = FocusRequester()
    val shortClipsTool = FocusRequester()
    val countdownTool = FocusRequester()
    val copyLookTool = FocusRequester()
    val reframeTool = FocusRequester()
    val steadyTool = FocusRequester()
    val eyeContactTool = FocusRequester()
    val wordsTool = FocusRequester()
    val autoCaptionsTool = FocusRequester()
    val translateTool = FocusRequester()
    val readAloudTool = FocusRequester()
    val layoutTool = FocusRequester()
    val blendTool = FocusRequester()
    val spotTool = FocusRequester()
    val selectedSticker = FocusRequester()
    val speedGroup = FocusRequester()
    val frameGroup = FocusRequester()
    val cutOutGroup = FocusRequester()
    val captionsGroup = FocusRequester()
    val formatsGroup = FocusRequester()
    val addGroup = FocusRequester()

    /** Moves focus to [target]'s control, or to the group it is in while that is closed (L-14); nothing happens when neither is on screen. */
    fun moveTo(target: FocusTarget) {
        val control = when (target) {
            FocusTarget.TEXT_TOOL -> textTool
            FocusTarget.QUICK_CAPTION_TOOL -> quickCaptionTool
            FocusTarget.BEATS_TOOL -> beatsTool
            FocusTarget.STYLE_TOOL -> styleTool
            FocusTarget.POSITION_TOOL -> positionTool
            FocusTarget.SELECTED_CAPTION -> selectedCaption
            FocusTarget.ADD_MEDIA_TOOL -> addMediaTool
            FocusTarget.ADD_MEDIA_TILE -> addMediaTile
            FocusTarget.REPLACE_TOOL -> replaceTool
            FocusTarget.MEME_SOUNDS_TOOL -> memeSoundsTool
            FocusTarget.ADD_SOUND_PILL -> addSoundPill
            FocusTarget.VOLUME_TOOL -> volumeTool
            FocusTarget.AUDIO_EFFECTS_TOOL -> audioEffectsTool
            FocusTarget.VOICEOVER_TOOL -> voiceoverTool
            FocusTarget.RATIO_PILL -> ratioPill
            FocusTarget.OVERLAY_TOOL -> overlayTool
            FocusTarget.OPACITY_TOOL -> opacityTool
            FocusTarget.LAYER_ORDER_TOOL -> layerOrderTool
            FocusTarget.KEYFRAMES_TOOL -> keyframesTool
            FocusTarget.ADD_KEYFRAME_TOOL -> addKeyframeTool
            FocusTarget.EASING_TOOL -> easingTool
            FocusTarget.GREEN_SCREEN_TOOL -> greenScreenTool
            FocusTarget.CUTOUT_TOOL -> cutOutTool
            FocusTarget.BODY_TOOL -> bodyTool
            FocusTarget.MASK_TOOL -> maskTool
            FocusTarget.FILTERS_TOOL -> filtersTool
            FocusTarget.EFFECTS_TOOL -> effectsTool
            FocusTarget.CHANGE_EFFECT_TOOL -> changeEffectTool
            FocusTarget.INTENSITY_TOOL -> intensityTool
            FocusTarget.TRANSITION_TOOL -> transitionTool
            FocusTarget.SPEED_TOOL -> speedTool
            FocusTarget.LOOKS_TOOL -> looksTool
            FocusTarget.ANIMATE_TOOL -> animateTool
            FocusTarget.CROP_TOOL -> cropTool
            FocusTarget.STICKERS_TOOL -> stickersTool
            FocusTarget.MOMENTS_TOOL -> momentsTool
            FocusTarget.REACT_TOOL -> reactTool
            FocusTarget.TALK_TOOL -> talkTool
            FocusTarget.CHAT_TOOL -> chatTool
            FocusTarget.AUTO_CUT_TOOL -> autoCutTool
            FocusTarget.SHORT_CLIPS_TOOL -> shortClipsTool
            FocusTarget.COUNTDOWN_TOOL -> countdownTool
            FocusTarget.COPY_LOOK_TOOL -> copyLookTool
            FocusTarget.REFRAME_TOOL -> reframeTool
            FocusTarget.STEADY_TOOL -> steadyTool
            FocusTarget.EYE_CONTACT_TOOL -> eyeContactTool
            FocusTarget.CLEAN_UP_TOOL -> cleanUpTool
            FocusTarget.WORDS_TOOL -> wordsTool
            FocusTarget.AUTO_CAPTIONS_TOOL -> autoCaptionsTool
            FocusTarget.TRANSLATE_TOOL -> translateTool
            FocusTarget.READ_ALOUD_TOOL -> readAloudTool
            FocusTarget.LAYOUT_TOOL -> layoutTool
            FocusTarget.BLEND_TOOL -> blendTool
            FocusTarget.SPOT_TOOL -> spotTool
            FocusTarget.SELECTED_STICKER -> selectedSticker
            FocusTarget.SPEED_GROUP -> speedGroup
            FocusTarget.FRAME_GROUP -> frameGroup
            FocusTarget.CUT_OUT_GROUP -> cutOutGroup
            FocusTarget.CAPTIONS_GROUP -> captionsGroup
            FocusTarget.FORMATS_GROUP -> formatsGroup
            FocusTarget.ADD_GROUP -> addGroup
        }
        if (control.requestFocus(FocusDirection.Enter)) return
        when (target) {
            FocusTarget.SPEED_TOOL -> speedGroup
            FocusTarget.CUTOUT_TOOL, FocusTarget.GREEN_SCREEN_TOOL, FocusTarget.MASK_TOOL, FocusTarget.BODY_TOOL -> cutOutGroup
            FocusTarget.CROP_TOOL, FocusTarget.POSITION_TOOL, FocusTarget.REFRAME_TOOL, FocusTarget.STEADY_TOOL -> frameGroup
            FocusTarget.AUTO_CAPTIONS_TOOL, FocusTarget.WORDS_TOOL, FocusTarget.TRANSLATE_TOOL -> captionsGroup
            FocusTarget.REACT_TOOL, FocusTarget.TALK_TOOL, FocusTarget.CHAT_TOOL, FocusTarget.COUNTDOWN_TOOL, FocusTarget.AUTO_CUT_TOOL, FocusTarget.SHORT_CLIPS_TOOL -> formatsGroup
            FocusTarget.ADD_MEDIA_TOOL, FocusTarget.OVERLAY_TOOL -> addGroup
            else -> null
        }?.requestFocus(FocusDirection.Enter)
    }
}
