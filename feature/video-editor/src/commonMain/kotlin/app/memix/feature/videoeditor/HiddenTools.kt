package app.memix.feature.videoeditor

import app.memix.core.domain.SwitchableTool

/** The tool this intent opens, when it is one that can be hidden (P6-14). The ViewModel drops the intent while it is, so no way in is left: not the bar, not a screen reader's action. */
internal val VideoEditorIntent.switchableTool: SwitchableTool?
    get() = when (this) {
        VideoEditorIntent.AddOverlayTool -> SwitchableTool.OVERLAY
        VideoEditorIntent.CameraTool -> SwitchableTool.CAMERA
        VideoEditorIntent.ReactTool -> SwitchableTool.REACTION
        VideoEditorIntent.TalkTool -> SwitchableTool.TALK
        VideoEditorIntent.ChatTool -> SwitchableTool.CHAT
        VideoEditorIntent.CountdownTool -> SwitchableTool.COUNTDOWN
        VideoEditorIntent.AutoCutTool -> SwitchableTool.AUTO_CUT
        VideoEditorIntent.ShortClipsTool -> SwitchableTool.SHORT_CLIPS
        VideoEditorIntent.AutoCaptionsTool -> SwitchableTool.AUTO_CAPTIONS
        VideoEditorIntent.WordsTool -> SwitchableTool.TAP_WORDS
        VideoEditorIntent.TranslateTool -> SwitchableTool.TRANSLATE
        VideoEditorIntent.CleanUpTool -> SwitchableTool.CLEAN_UP
        VideoEditorIntent.BodyTool -> SwitchableTool.BODY_EFFECTS
        VideoEditorIntent.ReframeTool -> SwitchableTool.REFRAME
        VideoEditorIntent.SteadyTool -> SwitchableTool.STEADY
        VideoEditorIntent.EyeContactTool -> SwitchableTool.EYE_CONTACT
        VideoEditorIntent.CopyLookTool -> SwitchableTool.COPY_LOOK
        VideoEditorIntent.SpotTool -> SwitchableTool.SPOT
        VideoEditorIntent.CensorTool -> SwitchableTool.VIDEO_CENSOR
        VideoEditorIntent.MomentsTool -> SwitchableTool.MOMENTS
        VideoEditorIntent.EffectsTool, VideoEditorIntent.ChangeEffectTool, VideoEditorIntent.IntensityTool -> SwitchableTool.EFFECTS
        VideoEditorIntent.TransitionTool -> SwitchableTool.TRANSITIONS
        VideoEditorIntent.FiltersTool, VideoEditorIntent.FiltersAllTool -> SwitchableTool.FILTERS
        VideoEditorIntent.GreenScreenTool -> SwitchableTool.GREEN_SCREEN
        VideoEditorIntent.CutOutTool, VideoEditorIntent.CutOutMainTool -> SwitchableTool.VIDEO_REMOVE_BG
        VideoEditorIntent.MaskTool -> SwitchableTool.MASK
        VideoEditorIntent.KeyframesTool -> SwitchableTool.KEYFRAMES
        VideoEditorIntent.ReverseTool -> SwitchableTool.REVERSE
        VideoEditorIntent.FreezeFrameTool -> SwitchableTool.FREEZE_FRAME
        VideoEditorIntent.AudioEffectsTool -> SwitchableTool.AUDIO_EFFECTS
        VideoEditorIntent.BeatsTool -> SwitchableTool.BEATS
        VideoEditorIntent.LooksTool -> SwitchableTool.TEXT_LOOKS
        VideoEditorIntent.AnimateTool -> SwitchableTool.ANIMATE
        is VideoEditorIntent.OpenOverlayPanel -> when (panel) {
            OverlayPanel.TALK -> SwitchableTool.TALK
            OverlayPanel.LAYOUT -> SwitchableTool.REACTION
            OverlayPanel.BLEND -> SwitchableTool.BLEND
            else -> null
        }
        else -> null
    }
