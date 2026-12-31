package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import app.memix.core.domain.SwitchableTool
import app.memix.core.domain.project.AutoCut
import app.memix.core.domain.project.BrushUnits
import app.memix.core.domain.project.EditPhotoTab
import app.memix.core.domain.project.LaneTarget
import app.memix.core.domain.project.LookPart
import app.memix.core.domain.project.MaskStep
import app.memix.core.domain.project.MediaPlace
import app.memix.core.domain.project.TrimEdge
import app.memix.core.domain.sound.PickedSound
import app.memix.core.domain.speech.SpokenIn
import app.memix.core.domain.shorts.PartLength
import app.memix.core.domain.video.CopyKind
import app.memix.core.domain.video.ExportChoice
import app.memix.core.domain.video.ExportEstimate
import app.memix.core.domain.video.PostingAdvice
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.video.VideoCodec
import app.memix.core.domain.voiceover.VoiceRoute
import app.memix.core.model.ads.WatermarkAdState
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.AudioEffects
import app.memix.core.model.project.AudioEffectsCatalog
import app.memix.core.model.project.CanvasRatio
import app.memix.core.model.project.CaptionAlign
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionShadow
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipBlend
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.BodyEffect
import app.memix.core.model.project.CutOutCatalog
import app.memix.core.model.project.EchoLength
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.EyeContact
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.ImageAdjust
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImportedLook
import app.memix.core.model.project.MaskShape
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.RatioTerms
import app.memix.core.model.project.ReactLayout
import app.memix.core.model.project.KeptSound
import app.memix.core.model.project.SoundCleanUp
import app.memix.core.model.project.SteadyLevel
import app.memix.core.model.project.SpeedPreset
import app.memix.core.model.project.Transform
import app.memix.core.model.project.VideoCutOut
import app.memix.core.model.project.VoicePreset
import app.memix.core.ui.editor.SaveProblem
import app.memix.core.ui.panels.BackgroundUi
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.RatioStep
import app.memix.core.ui.quick.QuickFillIntent
import app.memix.core.ui.quick.QuickFillUi
import app.memix.feature.stickers.StickerSheetAction
import app.memix.feature.stickers.StickerSheetUi
import app.memix.core.ui.text.TextEntryUi
import app.memix.core.ui.text.TextSlider
import app.memix.feature.mediaimport.ImportIntent
import app.memix.feature.mediaimport.ImportUiState
import app.memix.feature.mediaimport.ImportWording
import app.memix.feature.videoeditor.timeline.ItemName
import app.memix.feature.videoeditor.timeline.TimelineThumbnails
import app.memix.feature.videoeditor.timeline.TimelineUi
import app.memix.feature.videoeditor.timeline.TimelineWaveforms
import app.memix.feature.videoeditor.timeline.TrimRanges
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.StateFlow

/** What the video editor shows (spec docs/ux/specs/P1-04-editor-and-preview.md → States). */
@Immutable
data class VideoEditorUiState(
    /** Null until the draft has opened. */
    val canvas: CanvasUi? = null,
    /** How long the project plays, in µs: where its last main video clip ends. */
    val lengthUs: Long = 0,
    val stage: StageContent = StageContent.OPENING,
    /**
     * The picture on screen has another canvas's shape: a ratio change whose first frame hasn't shown yet. The frame
     * shows the background color instead, never a stretched picture (spec P1-11 → States, "Preview catching up").
     */
    val pictureOutOfShape: Boolean = false,
    /** The live preview, once the draft has opened and has clips. */
    val preview: EditorPreview? = null,
    /** The project's tracks and items as the timeline draws them (spec P1-05). */
    val timeline: TimelineUi = TimelineUi.Empty,
    /** The one selected timeline item; null when nothing is. Kept through edits and undo while the item exists. */
    val selectedItemId: String? = null,
    /** The clip tool bar's tools for the selected item; null shows the main tool bar (spec P1-06 → Layout). */
    val clipTools: ClipTools? = null,
    /** The group whose tools the clip tool bar shows (L-14), or null for all of the item's tools. */
    val toolGroup: ToolGroup? = null,
    /** The preview fills the screen and the editing tools are hidden (L-15). */
    val fullPreview: Boolean = false,
    /** Where the selected item's handles can trim it to; null with nothing selected. */
    val trimRanges: TrimRanges? = null,
    /** Reorder mode (spec P1-06 → Reorder): the main clips as tiles in their new order; null otherwise. */
    val reorder: ReorderUi? = null,
    /** What just landed (a duplicate, a meme sound, added media): the timeline bonks it once per new [LandedItems.serial]. */
    val landed: LandedItems? = null,
    /** The Meme sounds sheet and the starter pack it lists (spec P1-06 → Meme sounds sheet). */
    val sounds: SoundsSheetUi = SoundsSheetUi(),
    /** The Volume panel over the timeline and tool bar, or null when it's closed (spec P1-06 → Volume panel). */
    val volumePanel: VolumePanelUi? = null,
    /** The Audio effects panel over the timeline and tool bar, or null when it's closed (spec P3-09). */
    val audioEffects: AudioEffectsPanelUi? = null,
    /** The Clean up panel over the timeline and tool bar, or null when it's closed (spec L-53). */
    val cleanUp: CleanUpUi? = null,
    /** The Steady panel over the timeline and tool bar, or null when it's closed (spec L-58). */
    val steadyPanel: SteadyUi? = null,
    /** The Eye contact panel over the timeline and tool bar, or null when it's closed (spec L-68). */
    val eyeContact: EyeContactUi? = null,
    /** The Voiceover panel over the timeline and tool bar, or null when it's closed (spec P3-08). */
    val voiceover: VoiceoverPanelUi? = null,
    /** The Canvas panel over the timeline and tool bar, or null when it's closed (spec P1-11). */
    val canvasPanel: CanvasPanelUi? = null,
    /** The Export sheet (spec P1-12), or null when it's closed. */
    val exportSheet: ExportSheetUi? = null,
    /** What the Export sheet's watermark row shows (rewarded ad, spec P5-02); lives outside [exportSheet], which is rebuilt as the settings change. */
    val watermarkAd: WatermarkAdState = WatermarkAdState.Available,
    /** An export just started: the app opens the Exporting screen, then sends [VideoEditorIntent.ExportScreenOpened]. */
    val openExportScreen: Boolean = false,
    /** The app opens the camera (L-64), then sends [VideoEditorIntent.CameraOpened]. */
    val openCamera: Boolean = false,
    /** At least one clip's media file is missing (the preview plays it black); the Export sheet says so. */
    val missingMedia: Boolean = false,
    /**
     * The original audio (the sound in the user's own videos, P1-09): whether every clip's is muted. Null when no main
     * clip plays its own sound, so there's nothing to mute and the timeline shows no toggle.
     */
    val originalAudio: OriginalAudioUi? = null,
    /**
     * Add media and Replace (P1-16): the import sheet's state, which only the sheet reads (its progress changes up to
     * ten times a second). Compared by identity.
     */
    val mediaImport: EditorMediaImportUi? = null,
    /** The words of the import sheet: a background picture is "your photo", Add media and Replace are "your media" (spec P2-12 → Entry and exit). */
    val importWording: ImportWording = ImportWording.MEDIA,
    /** From a pick until its import sheet is gone; tools that start another pick wait (spec P1-06 → Entry and exit). */
    val isImporting: Boolean = false,
    /** The picker the app should open now; the app opens it and sends [VideoEditorIntent.PickerOpened]. */
    val mediaPicker: MediaPickRequest? = null,
    /**
     * Where focus goes after a surface closes: the control that opened a pick, the sheet or the panel, or the new
     * sound's Volume tool (spec P1-06 → Accessibility).
     */
    val returnFocus: ReturnFocus? = null,
    /** The captions on the preview (P1-10), laid out by the engine's renderer; empty until the draft has opened. */
    val captions: ImmutableList<CaptionUi> = persistentListOf(),
    /** Measures a caption as it's typed, with the renderer that draws it; null until the draft has opened. */
    val captionMeasure: EditorCaptionMeasure? = null,
    /** Typing a caption over the keyboard (spec P1-10 → Typing); null otherwise. */
    val textEntry: TextEntryUi? = null,
    /** What to change first, for a meme made from a template or from another one (L-25); null for any other draft, or once closed. */
    val quickFill: QuickFillUi? = null,
    /** The Style or Position panel of the selected caption, or null when neither is open. */
    val textPanel: TextPanel? = null,
    /**
     * A caption edit the preview hasn't shown yet: the editor's stand-in draws it from the commit until the preview's
     * new frame takes over, so nothing jumps or flashes (spec P1-10 → Live editing). Null otherwise.
     */
    val captionStandIn: CaptionUi? = null,
    /** The overlays on the stage (P4-01b), back to front; empty until the draft has opened. */
    val overlays: ImmutableList<OverlayUi> = persistentListOf(),
    /** The Position, Opacity or Layer order panel of the selected overlay, or null when none is open. */
    val overlayPanel: OverlayPanelUi? = null,
    /** The stickers on the stage (P4-12a), back to front (lane order, then start); empty until the draft has opened. */
    val stickers: ImmutableList<StickerUi> = persistentListOf(),
    /** A sticker a finger or a held arrow moved, or a commit the preview hasn't shown yet: the editor's stand-in draws it from there until the preview's new frame takes over. Null otherwise. */
    val stickerStandIn: StickerStandInUi? = null,
    /** The Stickers sheet (P4-12a), from the main bar (add) or a sticker's bar (replace), or null when it is closed. */
    val stickerSheet: StickerSheetUi? = null,
    /** Asks the composition root to open the system file picker for a sticker (P4-12a); a new value opens it again, 0 asks nothing. */
    val stickerPickRequest: Int = 0,
    /** The main clips on the stage (P4-16), in time order; the selected one is framed and can be moved, sized and turned. Empty until the draft has opened. */
    val mainClips: ImmutableList<MainClipUi> = persistentListOf(),
    /** The Crop screen over the editor for the selected clip (P4-16), or null when it is closed. */
    val clipCrop: ClipCropUi? = null,
    /** The Position panel of the selected main clip (P4-16), or null when it is closed. */
    val clipPosition: ClipPositionUi? = null,
    /** The Green screen panel of the selected main clip or overlay (P4-04), or null when it is closed. */
    val greenScreen: GreenScreenUi? = null,
    /** The Mask panel of the selected main clip or overlay (P4-03b), or null when it is closed. */
    val maskPanel: MaskUi? = null,
    /** The Filters panel (P4-07), from the main bar (every main clip) or a clip's bar (that clip), or null when it is closed. */
    val lookPanel: LookUi? = null,
    /** The looks the user brought in (L-21), first on the Filters strip. */
    val importedLooks: ImmutableList<ImportedLook> = persistentListOf(),
    /** The Effects sheet (P4-06), from the main bar (add) or an effect item's bar (replace), or null when it is closed. */
    val effectsSheet: EffectsSheetUi? = null,
    /** The Moments sheet (L-31), or null when it is closed. */
    val momentsSheet: MomentsSheetUi? = null,
    /** The Chat story sheet (L-39), or null when it is closed. */
    val chatSheet: ChatSheetUi? = null,
    /** The Auto cut panel (L-52), or null when it is closed. */
    val autoCut: AutoCutUi? = null,
    /** The Short clips panel (L-65), or null when it is closed. */
    val shortClips: ShortClipsUi? = null,

    /** The Countdown sheet (L-40), or null when it is closed. */
    val countdownSheet: CountdownSheetUi? = null,
    /** The Auto captions sheet (L-56), or null when it is closed. */
    val autoCaptions: AutoCaptionsUi? = null,
    /** The Translate sheet (L-63), or null when it is closed. */
    val translate: TranslateUi? = null,
    /** Whether captions can be read aloud (L-57), and that sheet, or null when it is closed. */
    val canReadAloud: Boolean = false,

    /** The tools this build or Remote Config hides (P6-14). */
    val hiddenTools: ImmutableSet<SwitchableTool> = persistentSetOf(),
    val readAloud: ReadAloudUi? = null,
    /** The Copy look sheet (L-50), or null when it is closed. */
    val copyLookSheet: CopyLookSheetUi? = null,
    /** Tap the words (L-41): its sheet, then the bar the words are tapped on in place of the tools; null when closed. */
    val wordsSheet: WordsSheetUi? = null,
    val wordTap: WordTapUi? = null,
    /** The Intensity panel of the selected effect item (P4-06), or null when it is closed. */
    val effectPanel: EffectPanelUi? = null,
    /** The Pick a spot panel and its square (L-30), or null when it is closed. */
    val spotPanel: SpotUi? = null,
    /** The Transition panel of the selected main clip's cut (P4-08), or null when it is closed. */
    val transitionPanel: TransitionPanelUi? = null,
    /** The Speed panel of the selected video clip (P4-09a), or null when it is closed. */
    val speedPanel: SpeedPanelUi? = null,
    /** The Animate panel of the selected caption (P4-11), or null when it is closed. */
    val animatePanel: AnimatePanelUi? = null,
    /** The Looks sheet of the selected caption (P4-11), or null when it is closed. */
    val looksSheet: LooksSheetUi? = null,
    /**
     * An overlay a finger or a held arrow moved, or a commit the preview hasn't shown yet: the editor's stand-in draws it from
     * there until the preview's new frame takes over, so it never shows twice or jumps (spec P4-01b → Live feedback). Null otherwise.
     */
    val overlayStandIn: OverlayStandInUi? = null,
    /** Overlay videos the phone can't decode together with the rest: left out of the preview and the export, so they are on their lane only, never on the stage. */
    val skippedOverlayIds: ImmutableSet<String> = persistentSetOf(),
    /** A clip the timeline's lanes scroll to show (after Layer order moved it); a new serial scrolls again. */
    val revealed: LandedItems? = null,
    /** The overlay the preview leaves out because the stand-in draws it now (a finger, a held arrow or a commit not shown yet). */
    val hiddenOverlayId: String? = null,
    /** The pictures the stand-in draws overlays with, once the draft has opened. Compared by identity. */
    val overlayFrames: OverlayFrames? = null,
    /** The keyframe bar of the selected item (P4-02b), or null when it isn't open; it replaces the tool bar. */
    val keyframeBar: KeyframeBarUi? = null,
    /** The beat bar (P4-14) is open: it replaces the tool bar, and the timeline draws a line behind the items at every marker. */
    val beatBarOpen: Boolean = false,
    /** Find beat is listening to the sounds (L-45). */
    val findsBeat: Boolean = false,
    /** The selected beat marker (P4-14): Remove acts on it, the ruler draws it larger and white. A time in [Project.beatMarkersUs], or null. */
    val selectedBeatUs: Long? = null,
    /** The thumbnail tiles of the timeline's strips, once the draft has opened. Compared by identity. */
    val thumbnails: TimelineThumbnails? = null,
    /** The waveforms of the timeline's sounds, once the draft has opened. Compared by identity. */
    val waveforms: TimelineWaveforms? = null,
    /** The play button shows Pause; switches as soon as play is asked for. */
    val isPlaying: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** True while the latest changes aren't saved; leaving then asks first. */
    val isSaveFailing: Boolean = false,
    /** The banner on the stage while saving fails; null once the user dismissed it. */
    val saveBanner: SaveProblem? = null,
    /** Goes up by one each time saving works again after failing, so a screen reader hears "Changes saved". */
    val savedAgainCount: Int = 0,
    /** False once the phone's storage screen failed to open: Free up space then hides (never a button that does nothing). */
    val canFreeUpSpace: Boolean = true,
    val toast: EditorToast? = null,
    /** The one-time note after Make it a video meme is up, with its Got it button (spec P2-10 → Arriving); dismissed by the button or its time. */
    val videoMemeNote: Boolean = false,
    /**
     * "Updating the preview" in the stage's message slot: an edit hasn't reached the preview after a second (spec
     * P1-06 → Preview catching up). Shown only when the save banner and toasts leave the slot free.
     */
    val previewUpdating: Boolean = false,
    /** How far what the engine prepares for a clip is, 0 to 100, by kind, once it has taken a second ("Reversing 40%"); empty when nothing is being prepared or it is still quick. */
    val copyPercents: ImmutableMap<CopyKind, Int> = persistentMapOf(),
    /** The Remove background panel of the selected video clip (P4-13); null when closed. */
    val cutOutPanel: CutOutPanelUi? = null,
    /** How far the background removal is, 0 to 100, once it has taken a second and while its panel is closed ("Removing background 40%"); null otherwise. */
    val cutOutPercent: Int? = null,
    /** The percent of each clip whose cut is running, for the clip chips (P4-13b). */
    val cutOutPercents: ImmutableMap<String, Int> = persistentMapOf(),
    /** "Your latest changes aren't saved": leaving while saving fails. */
    val unsavedSheetOpen: Boolean = false,
    /** The editor is done; the app closes the screen. */
    val isClosing: Boolean = false,
    /** Closing because the draft couldn't be opened (damaged, from a newer app, or deleted meanwhile): the app says so. */
    val couldntOpen: Boolean = false,
    /** Debug and benchmark builds: a long-press on the timecode makes one test edit, for the P1-07 hand checks. */
    val canMakeDebugEdit: Boolean = false,
) {
    /** Play/Pause and a tap on the stage work; disabled when there's nothing to play (empty draft, preview error). */
    val canPlay: Boolean get() = stage != StageContent.EMPTY && stage != StageContent.ERROR
}

/**
 * The project's frame: its width-to-height ratio, the ratio as shown and spoken ("9:16", a custom one in lowest terms),
 * its size in pixels (captions are laid out in it), and what the Canvas panel shows of it (spec P1-11): the [ratio]
 * choice, the background (a color, blur or a picture, [background]), the fit every main clip shares ([clipsFit],
 * null when they differ) and whether the background can show around any clip ([backgroundShows]).
 */
@Immutable
data class CanvasUi(
    val aspectRatio: Float,
    val ratioLabel: String,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val ratio: CanvasRatio = CanvasRatio.RATIO_9_16,
    val background: BackgroundUi = BackgroundUi.Solid(BLACK_ARGB),
    val clipsFit: FrameFit? = FrameFit.FIT,
    val backgroundShows: Boolean = true,
)

private const val BLACK_ARGB = 0xFF000000

/**
 * The Export sheet (spec P1-12 → Export sheet): the [choice] shown (the remembered one, stepped down to what the phone can
 * do for this canvas), the codec the facts line names, the estimate (null while unknown), and the notices: the
 * setting [loweredTo] when the remembered one isn't possible here, the bytes to free ([spaceShortBytes], rounded up to
 * 10 MB), and nothing possible for this canvas at all. A missing clip's notice reads [VideoEditorUiState.missingMedia].
 */
@Immutable
data class ExportSheetUi(
    val choice: ExportChoice,
    val codec: VideoCodec = VideoCodec.H264,
    val estimate: ExportEstimate? = null,
    val loweredTo: ExportChoice? = null,
    val spaceShortBytes: Long? = null,
    /** The total the export needs free: what Free up space asks the storage screen for (never [spaceShortBytes]). */
    val spaceNeededBytes: Long = 0L,
    val nothingPossible: Boolean = false,
    /** Custom is picked: Resolution and Frame rate show. Off is "Best for posting" (L-18), which is [ExportSheetFactsUseCase.DEFAULT_CHOICE]. */
    val custom: Boolean = false,
    /** What will look bad once an app compresses the post, or null. */
    val advice: PostingAdvice? = null,
)

/**
 * The Canvas panel's own state for this visit (spec P1-11 → Interactions). [customTerms]: the Custom tile is selected
 * and its steppers show these numbers as stepped (10 and 16, not 5:8), null when a preset is. [heldTerms]: a stepper is
 * held, and the readout and the pill show these until the release commits them.
 */
@Immutable
data class CanvasPanelUi(val customTerms: RatioTerms? = null, val heldTerms: RatioTerms? = null) {
    /** What the steppers and the pill show now. */
    val shownTerms: RatioTerms? get() = heldTerms ?: customTerms
}

/** What the canvas frame on the stage shows. */
enum class StageContent {
    /** The draft or the first frame isn't ready: an empty `surface-raised` frame, nothing moving. */
    OPENING,

    /** The preview's picture. */
    VIDEO,

    /** The preview couldn't be built or played: a message and Try again. Edits keep working. */
    ERROR,

    /** No clip on the main video track (defensive: the app never makes one, and leaving deletes it). */
    EMPTY,
}

/**
 * Which tools the clip tool bar shows for the selected item, in the spec's order (P1-06 → Clip tool bar). P1-09 adds
 * Volume and Detach audio for video clips, P1-10 the text tools.
 */
enum class ClipTools {
    /** A video clip on the main track: Split, Volume, Delete, Duplicate, Detach audio, Reorder, Replace (Replace first when its file is missing). */
    VIDEO_CLIP,

    /** A photo clip on the main track: Split, Delete, Duplicate, Reorder, Replace (no sound, so no Volume or Detach audio). */
    PHOTO_CLIP,

    /** A frozen frame on the main track (P4-10): a photo clip without Replace. */
    FREEZE_CLIP,

    /** A caption: Edit text, Style, Position, Delete, Split, Move here, Duplicate (spec P1-10 → Text clip tools). */
    TEXT,

    /** A meme sound or detached audio: Volume, Split, Delete, Audio effects, Move here, Duplicate. */
    SOUND,

    /** A video overlay: Position, Opacity, Delete, Split, Volume, Layer order, Move here, Duplicate, Detach audio (spec P4-01b → Overlay tool bar). */
    VIDEO_OVERLAY,

    /** A photo overlay: Position, Opacity, Delete, Split, Layer order, Move here, Duplicate. */
    PHOTO_OVERLAY,

    /** An effect item (P4-06): Intensity, Delete, Change effect, Split, Move here, Duplicate. */
    EFFECT,

    /** A sticker (P4-12a): Position, Opacity, Delete, Split, Keyframes, Move here, Duplicate, Replace. */
    STICKER,
}

/**
 * Tools that share one place in the bar, for a selected item (L-14) and with nothing selected (L-72); a tap shows them in a bar of their own. An item that has only one of a
 * group's tools shows that tool itself.
 */
enum class ToolGroup {
    /** Speed, Freeze frame, Reverse. */
    SPEED,

    /** Crop, Fill or Fit, Position, Auto reframe. */
    FRAME,

    /** Green screen, Remove BG, Mask. */
    CUT_OUT,

    /** Main bar (L-72): Auto captions, Words, Translate. */
    CAPTIONS,

    /** Main bar (L-72): React, Talk, Chat, Countdown, Auto cut, Short clips. */
    FORMATS,

    /** Main bar (L-72): Add media, Camera, Overlay. */
    ADD,
}

/**
 * Whether the Meme sounds sheet is open (spec P3-05). What it shows, plays and downloads is the picker's own state
 * in `:feature:sounds`; the editor only opens it and lands the sound it hands over.
 */
@Immutable
data class SoundsSheetUi(val isOpen: Boolean = false, val zoomOn: Boolean = false)

/**
 * The Volume panel of item [itemId]: [volume] follows the slider while it moves (1 = 100%). [isVideoClip]: a main video
 * clip, labelled "This clip" with the "Mute original audio of every clip" row under the slider, unless it is an overlay's ([isOverlay]:
 * that row belongs to the main track); sounds read "This sound".
 */
@Immutable
data class VolumePanelUi(
    val itemId: String,
    val volume: Float,
    val isVideoClip: Boolean = false,
    val isOverlay: Boolean = false,
    val keyed: Boolean = false,
    /** The clip's Sound is Mute in Speed (P4-09): the panel says so at the top and keeps working. */
    val soundOffBySpeed: Boolean = false,
)

/**
 * The Clean up panel of the sound of [itemId] (L-53): [setting] follows the sliders while they move and is null while the file is being heard. [kept]: the one part that plays (L-61), null
 * for all of it. [othersDiffer]: the recording was cut into
 * parts and not all of them are cleaned up like this one.
 */
@Immutable
data class CleanUpUi(val itemId: String, val setting: SoundCleanUp?, val kept: KeptSound?, val othersDiffer: Boolean)

/** The Steady panel of the video clip [itemId] (L-58): [level] is null for Off; [progress], 0 to 1, while the shake is being measured. */
@Immutable
data class SteadyUi(val itemId: String, val level: SteadyLevel?, val progress: Float? = null)

/** The Eye contact panel of the video clip [itemId] (L-68): [contact] is null for Off and follows the sliders while they move; [progress], 0 to 1, while the eyes are being looked for. */
@Immutable
data class EyeContactUi(val itemId: String, val contact: EyeContact?, val progress: Float? = null)

/** The two sliders of the Eye contact panel; [analyticsValue] goes with `tool_use`. */
enum class EyeSide(val analyticsValue: String) { SIDEWAYS("sideways"), UP("up") }

/** The two sliders of the Clean up panel; [eventValue] goes with `tool_use`. */
enum class CleanUpPart(val eventValue: String) { NOISE("noise"), LOUDNESS("loudness") }

/**
 * The Green screen panel of clip [itemId] (P4-04): [key] follows the sliders while they move; [picking] is the eyedropper mode
 * (stage taps pick a color); [colorAt] reads the color under a finger in that mode; [hint] the one stage banner this panel owns.
 */
@Immutable
data class GreenScreenUi(
    val itemId: String,
    val key: ChromaKey,
    val picking: Boolean = false,
    /** The color under canvas fractions (fx, fy) in pick mode, or null outside the clip or before the frame is read; read by the pick layer's own state. */
    val colorAt: ((Float, Float) -> Int?)? = null,
    val hint: GreenScreenHint? = null,
)

/**
 * The Remove background panel of video clip [itemId] (P4-13): what the work is doing ([phase]) and which [view] the stage shows. The view is an aid of this visit:
 * never saved, never exported. [isBody]: it is the Body effects panel (L-54) instead, which needs the same cut and always shows the whole video.
 */
@Immutable
data class CutOutPanelUi(
    val itemId: String,
    val phase: CutOutPhase,
    val isBody: Boolean = false,
    val view: CutOutView = if (isBody) CutOutView.IN_VIDEO else CutOutView.CHECKERBOARD,
    /** The Edges sliders' values: the clip's settings, moved live while a thumb is down (P4-13b). */
    val settings: VideoCutOut = VideoCutOut(),
    val tab: CutOutTab = CutOutTab.EDGES,
    val erasing: Boolean = true,
    val brushSizeIndex: Int = CutOutCatalog.DEFAULT_BRUSH_INDEX,
    /** Where a stage point lands in the clip's picture, in brush units; read by the brush layer under the finger so a move never recomposes the editor. */
    val unitsAt: ((Float, Float) -> BrushUnits?)? = null,
)

/** The Remove background panel's tabs (P4-13b). */
enum class CutOutTab { EDGES, BRUSH }

/** The three Edges sliders; the analytics `value` of `cutout_adjust` is [analyticsValue]. */
enum class CutOutEdge(val analyticsValue: String) { SOFTNESS("softness"), EDGE_SIZE("edge_size"), STEADY("steady") }

/** What the Remove background panel shows. */
sealed interface CutOutPhase {
    /** The cut is running: [percent] of the clip's frames are done. */
    data class Working(val percent: Int) : CutOutPhase

    /** The phone is hot and the work waits. */
    data object Cooling : CutOutPhase

    /** The cut is made: the View choice shows. */
    data object Ready : CutOutPhase

    /** The cut ended without a result; the step was undone and [card] says why and what to do. */
    data class Failed(val card: CutOutCard) : CutOutPhase
}

/** The calm cards of a cut that ended without a result (spec P4-13 → States). */
enum class CutOutCard { NOTHING_FOUND, UNAVAILABLE, OFFLINE, MEMORY }

/** The panel's View choice: this clip alone on a checkerboard, or the composition as it will export. */
enum class CutOutView { CHECKERBOARD, IN_VIDEO }

/** What the Green screen banner says: how to pick, that a release missed the clip, or that nothing in the picture is removed. */
enum class GreenScreenHint { PICK, PICK_MISS, NOTHING }

/**
 * The Position, Opacity, Blend, Layer order, Layout or Talk [panel] of overlay [itemId]; [opacity] follows the slider while it moves (1 = fully drawn); [keyed]: the overlay has keyframes, so the
 * panel says so and its ranges widen (P4-02b). [layout] is where it sits next to the video now, null when that is none of them; [isWhole]: its halves show whole pictures (L-36). [blend] is how it mixes
 * with what is beneath it (P4-03a).
 */
@Immutable
data class OverlayPanelUi(
    val panel: OverlayPanel,
    val itemId: String,
    val opacity: Float,
    val keyed: Boolean = false,
    val layout: ReactLayout? = null,
    val isWhole: Boolean = false,
    val talk: TalkUi? = null,
    val blend: ClipBlend = ClipBlend.NORMAL,
)

/** What the Talk panel shows (L-38): the [mouths], the one the sticker is, the timeline's sounds it can say and the one it says; null [soundId]: it opens and shuts by itself. */
@Immutable
data class TalkUi(val mouths: ImmutableList<MouthTileUi>, val mouthId: String?, val soundIds: ImmutableList<String>, val soundId: String?)

/** One mouth; its picture is null until the file is there. */
@Immutable
data class MouthTileUi(val id: String, val picturePath: String?)

/**
 * The Audio effects panel of sound [itemId] (spec P3-09): the open [tab] (kept for the visit), and the [effects] as the sliders
 * show them, which follow a drag before it's committed. [clipLengthUs] is the clip's length on the timeline: what its two fades share.
 */
@Immutable
data class AudioEffectsPanelUi(val itemId: String, val tab: AudioEffectsTab, val effects: AudioEffects, val clipLengthUs: Long) {
    /** Under [AudioEffectsCatalog.MIN_FADEABLE_US] the clip is too short to fade. */
    val canFade: Boolean get() = clipLengthUs >= AudioEffectsCatalog.MIN_FADEABLE_US
}

/** The Audio effects panel's tabs, in the order they show (spec P3-09 → Layout). */
enum class AudioEffectsTab { VOICE, TONE, BASS, ECHO, FADES }

/** The sliders of the Audio effects panel: each release commits one step named for it. */
enum class AudioEffectPart { PITCH, SPEED, FADE_IN, FADE_OUT, BASS, DISTORTION, ECHO }

/**
 * The Voiceover panel (spec P3-08). [countdown] is the 3, 2, 1 while [phase] counts down; [savedAtUs] is where the last take of this
 * visit landed ("Voiceover added at 0:03"); [microphoneDenied] swaps Record for the explanation and Open settings;
 * [askMicrophone] asks the screen to show Android's own dialog, once; [quiet] shows the covered-microphone hint. The level
 * and the take's length change many times a second, so they are in [live], which only the views that draw them read.
 */
@Immutable
data class VoiceoverPanelUi(
    val phase: VoicePhase,
    val route: VoiceRoute,
    val live: VoiceoverLive,
    val countdown: Int = 0,
    val savedAtUs: Long? = null,
    val microphoneDenied: Boolean = false,
    val askMicrophone: Boolean = false,
    val quiet: Boolean = false,
) {
    /** A countdown or a take runs without touches, so the screen must not go dark. */
    val keepsScreenOn: Boolean get() = phase != VoicePhase.READY
}

enum class VoicePhase { READY, COUNTING_DOWN, RECORDING }

/** The take's microphone level (0 to 1) and length so far; read only in the meter's and the timecode's own draw or layout. Compared by identity. */
@Stable
class VoiceoverLive {
    var level: Float by mutableFloatStateOf(0f)
    var elapsedUs: Long by mutableLongStateOf(0L)
}

/** The original audio's one setting: [muted] when every main clip's own sound is off (`Track.muted`). */
@Immutable
data class OriginalAudioUi(val muted: Boolean)

/**
 * Reorder mode: the main clips' ids in the order the tiles show now, the clip being moved, and whether a long-press
 * drag started it (the tool bar's Reorder starts it for taps). Nothing is committed until Done or the drop; back
 * cancels and the clips stay in [originalOrder].
 */
@Immutable
data class ReorderUi(
    val order: ImmutableList<String>,
    val movingId: String,
    val byDrag: Boolean,
    val originalOrder: ImmutableList<String>,
) {
    val movingIndex: Int get() = order.indexOf(movingId)
}

/**
 * Items that just landed on the timeline, bonking together; a new [serial] bonks them again, even the same items. A
 * meme sound ([isSound]) also gets the Confirm haptic, the "tick when a sound lands" (spec P1-06 → Motion and haptics).
 */
@Immutable
data class LandedItems(val itemIds: ImmutableSet<String>, val serial: Long, val isSound: Boolean = false)

/**
 * The picker the editor wants opened (spec P1-06 → Add media, Replace), and what the pick is for. The app keeps it
 * while the picker is open and hands it back with the result ([VideoEditorIntent.MediaPicked]), so a pick still lands
 * where it should after Android restarted the app behind the picker.
 */
@Immutable
sealed interface MediaPickRequest {
    /** Up to 35 videos and photos, landing at [place] on the main track. */
    data class Add(val place: MediaPlace) : MediaPickRequest

    /** One video or photo for main clip [itemId]. */
    data class Replace(val itemId: String) : MediaPickRequest

    /** One photo for the canvas background (P2-12: the Canvas panel's Image swatch and Replace). */
    data object Background : MediaPickRequest

    /** One video or photo for a new overlay (P4-01b), landing at [atUs]: where the playhead was when the Overlay tool was tapped. */
    data class Overlay(val atUs: Long) : MediaPickRequest

    /** One video or photo that answers the main clip at [atUs] (L-36): where the playhead was when React was tapped. */
    data class Reaction(val atUs: Long) : MediaPickRequest

    /** The clips to cut to the beat (L-52), landing at the end of the main track. */
    data object AutoCut : MediaPickRequest

    /** The clips of a countdown (L-40), landing at the end of the main track. */
    data object Countdown : MediaPickRequest
}

/** Which control gets focus; a new [serial] moves it there again. */
@Immutable
data class ReturnFocus(val target: FocusTarget, val serial: Long)

/** The controls focus can be sent back to. */
enum class FocusTarget {
    /** The Add media tool on the main tool bar. */
    ADD_MEDIA_TOOL,

    /** The Add media tile at the end of the main track (P1-05 → Trailing area). */
    ADD_MEDIA_TILE,

    /** The Replace tool of the selected clip. */
    REPLACE_TOOL,

    /** The Meme sounds tool on the main tool bar. */
    MEME_SOUNDS_TOOL,

    /** The "Add a meme sound" pill on the timeline. */
    ADD_SOUND_PILL,

    /** The Volume tool of the selected sound. */
    VOLUME_TOOL,

    /** The Audio effects tool of the selected sound, after its panel closes (P3-09). */
    AUDIO_EFFECTS_TOOL,

    /** The Voiceover tool on the main tool bar (P3-08), after its panel closes. */
    VOICEOVER_TOOL,

    /** The Text tool on the main tool bar (P1-10): after typing a blank new caption. */
    TEXT_TOOL,
    QUICK_CAPTION_TOOL,
    BEATS_TOOL,

    /** The selected caption's Style and Position tools, after their panels close. */
    STYLE_TOOL,
    POSITION_TOOL,

    /** The selected caption's node on the preview, after typing commits (spec P1-10 → Accessibility). */
    SELECTED_CAPTION,

    /** The ratio pill in the top bar, after the Canvas panel closes (P1-11). */
    RATIO_PILL,

    /** The Overlay tool on the main tool bar (P4-01b): after a pick that added nothing. */
    OVERLAY_TOOL,

    /** The selected overlay's Opacity and Layer order tools, after their panels close. */
    OPACITY_TOOL,
    LAYER_ORDER_TOOL,

    /** The selected item's Keyframes tool (after the keyframe bar closes) and the bar's Add keyframe tool and Easing tool (P4-02b). */
    KEYFRAMES_TOOL,
    ADD_KEYFRAME_TOOL,
    EASING_TOOL,

    /** The selected item's Green screen tool, after its panel closes (P4-04). */
    GREEN_SCREEN_TOOL,

    /** The selected clip's Remove BG tool, after its panel closes (P4-13). */
    CUTOUT_TOOL,
    BODY_TOOL,

    /** The selected clip's Mask tool, after its panel closes (P4-03b). */
    MASK_TOOL,

    /** The Filters tool, on the main bar or the selected clip's bar, after its panel closes (P4-07). */
    FILTERS_TOOL,

    /** The Effects tool on the main bar, after the sheet closes with nothing changed (P4-06); an effect item's Change effect and Intensity tools likewise. */
    EFFECTS_TOOL,
    CHANGE_EFFECT_TOOL,
    INTENSITY_TOOL,

    /** The selected caption's Looks and Animate tools, after their sheet and panel close (P4-11). */
    LOOKS_TOOL,
    ANIMATE_TOOL,

    /** The selected main clip's Transition tool, after its panel closes (P4-08). */
    TRANSITION_TOOL,

    /** The selected video clip's Speed tool, after its panel closes (P4-09a). */
    SPEED_TOOL,

    /** The selected clip's Crop tool, after the Crop screen closes (P4-16). A main clip's Position panel returns to [POSITION_TOOL]. */
    CROP_TOOL,

    /** The Stickers tool of the main bar, and the sticker landed or replaced by the sheet (P4-12a). */
    STICKERS_TOOL,
    MOMENTS_TOOL,
    REACT_TOOL,
    TALK_TOOL,
    CHAT_TOOL,
    COUNTDOWN_TOOL,
    COPY_LOOK_TOOL,
    REFRAME_TOOL,
    STEADY_TOOL,
    EYE_CONTACT_TOOL,
    CLEAN_UP_TOOL,
    AUTO_CUT_TOOL,
    SHORT_CLIPS_TOOL,
    WORDS_TOOL,
    AUTO_CAPTIONS_TOOL,
    TRANSLATE_TOOL,
    READ_ALOUD_TOOL,
    LAYOUT_TOOL,
    BLEND_TOOL,
    SPOT_TOOL,
    SELECTED_STICKER,

    /** The bars' groups (L-14, L-72), focused when one closes. */
    SPEED_GROUP,
    FRAME_GROUP,
    CUT_OUT_GROUP,
    CAPTIONS_GROUP,
    FORMATS_GROUP,
    ADD_GROUP,
}

/** What a spoken mask step reads out: the width or height in percent, or the turn in degrees (a move is read as a place). */
enum class MaskReading { WIDTH, HEIGHT, ROTATION }

/** Why a tool explains instead of acting (spec P1-06 → Clip tool bar: tools stay enabled and explain on tap). */
enum class Explanation {
    SPLIT_OUTSIDE,
    LAST_CLIP,
    REORDER_ONE_CLIP,
    ALREADY_FIRST,
    ALREADY_LAST,
    SOUND_UNREADABLE,

    /** The phone has no room to copy a library sound into the project (P3-05; the Sounds screen's full-phone line). */
    SOUND_NO_SPACE,

    /** The editor opened from a Use flow without the sound that was meant to come along (P3-15). */
    SOUND_MISSING,

    /** The editor opened from a template (P4-05b): the result waits paused at 0:00, and this says to press play. */
    TEMPLATE_HINT,
    REPLACE_DETACHED,

    /** Volume or Detach audio on a video with no sound track (P1-09). */
    NO_SOUND,

    /** Volume or Detach audio on a clip whose sound is already on its own track. */
    DETACHED,

    /** After detaching while every clip was muted: the new clip starts at 0%. */
    DETACHED_MUTED,

    /** Position panel limits (P1-10): Smaller at 25%, Bigger at 500%, a Move arrow with the center at that edge. */
    TEXT_SMALLEST,
    TEXT_BIGGEST,
    TEXT_EDGE,

    /** Overlays (P4-01b): a Move arrow with the center at that edge; Bring forward or Send back with no overlay in that direction sharing a moment. */
    OVERLAY_EDGE,

    /**
     * A main clip's framing (P4-16): a Move arrow with the center at the canvas edge; Fill or Fit on a clip already the canvas's shape, or whose keyframes frame it;
     * the Crop screen's frame couldn't be read.
     */
    CLIP_EDGE,
    CLIP_FIT_SAME,
    CLIP_FIT_KEYED,

    /** Layout on an overlay that moves with keyframes (L-36): a fixed place would undo them. */
    REACT_KEYED,
    CROP_FRAME_FAILED,

    /** Mask Position tab (P4-03b): no shape picked yet, the smallest and biggest size, a Move arrow with the center at the box's edge. */
    MASK_NONE,
    MASK_MIN,
    MASK_MAX,
    MASK_EDGE,
    LAYER_ORDER_FRONT,
    LAYER_ORDER_BACK,

    /** Keyframes (P4-02b): the limit, Add outside the item, Previous or Next with none that way, Easing with nothing to ease, Move here with nothing selected or blocked. */
    KEYFRAME_MAX,
    KEYFRAME_OUTSIDE,
    KEYFRAME_NONE_PREVIOUS,
    KEYFRAME_NONE_NEXT,
    EASING_NONE,
    EASING_LAST,
    KEYFRAME_MOVE_NONE,
    KEYFRAME_MOVE_BLOCKED,

    /** Custom ratio limits (P1-11): past 2.39:1 either way, below 1, above 99. */
    CANVAS_WIDEST,
    CANVAS_TALLEST,
    CANVAS_MIN,
    CANVAS_MAX,

    /** The ratio pill or Export in reorder mode: "Tap Done to finish reordering first." */
    CANVAS_REORDER,

    /**
     * Voiceover (P3-08): Record at the end of the video; a take that reached the end, was interrupted, was too short or
     * silent; the microphone busy or the phone full; a control that waits for Stop.
     */
    VOICEOVER_AT_END,
    VOICEOVER_END,
    VOICEOVER_INTERRUPTED,
    VOICEOVER_TOO_SHORT,
    VOICEOVER_SILENT,
    VOICEOVER_BUSY,
    VOICEOVER_NO_SPACE,
    VOICEOVER_STOP_FIRST,

    /** Audio effects (P3-09): the sound's file is missing, or too short to fade. */
    AUDIO_EFFECTS_MISSING,
    FADE_TOO_SHORT,

    /** Detach audio on a clip whose speed the new sound clip can't follow: a curve, outside 0.5x to 2x, or Mute (P4-09). */
    DETACH_SPEED,

    /** Reset in the Speed panel with nothing set (P4-09). */
    SPEED_NOTHING_TO_RESET,

    /** Add point at the curve's 8-point limit (P4-09b). */
    SPEED_POINTS_MAX,

    /** A speed, tile, preset or curve edit that would make the clip longer than 10 minutes (P4-09). */
    SPEED_TOO_LONG,
    SPEED_TOO_SHORT,

    /** Remove on the curve's first or last point (P4-09b). */
    SPEED_POINT_END,

    /** Detach audio on a reversed clip: a sound clip has no direction (P4-10). */
    DETACH_REVERSED,

    /** Remove BG on a clip whose trimmed source is over 60 s; the phone has no room for the cut; Export while a background removal is unfinished (P4-13). */
    CUTOUT_LONG,
    CUTOUT_SPACE,
    CUTOUT_BRUSH_FULL,
    EXPORT_CUTOUT_BUSY,

    /** Once per open: the draft came from a newer Memix and has an effect this one can't draw (P6-14). */
    NEWER_PARTS,

    /** Reverse on a clip whose trimmed source is over 60 s; the phone is full; the copy couldn't be made (the flag is switched off again) (P4-10). */
    REVERSE_LONG,
    REVERSE_NO_SPACE,
    REVERSE_FAILED,

    /** Smooth slow motion on a clip that plays for over 2 minutes; the phone is full; the pictures couldn't be drawn (it is switched off again) (L-59). */
    SMOOTH_LONG,
    SMOOTH_NO_SPACE,
    SMOOTH_FAILED,

    /** Freeze frame with the playhead off the selected clip; the frame couldn't be read or saved (P4-10). */
    FREEZE_OUTSIDE,
    FREEZE_FAILED,

    /** Transition tool (P4-08): on the last clip (nothing follows it), or on a cut whose two clips are too short to give 0.1 s. */
    TRANSITION_LAST,
    TRANSITION_SHORT,

    /** Animate (P4-11): a caption with no room for another In or Out; Clear on a caption with no animation. */
    ANIM_TOO_SHORT,
    ANIM_NOTHING_TO_CLEAR,

    /** A fourth effect would overlap three others: an add, move, trim or duplicate that would make one is refused (P4-06). */
    EFFECT_MAX,
    EFFECT_FLASH,

    /** Sound + zoom (P4-14): the sound landed, three effects already overlap so there is no zoom. */
    ZOOM_SKIPPED,

    /** A meme moment landed without the parts the stacking rules refuse, or without its held frame (L-31). */
    MOMENT_PARTLY,

    /** Replay on a photo or a held frame, and before anything has played (L-37). */
    REPLAY_NO_VIDEO,
    REPLAY_TOO_EARLY,

    /** The sound a mouth should say is silence, or can't be read (L-38). */
    TALK_QUIET,

    /** A chat story in a video too short to read it in, and in one too short for it at all (L-39). */
    CHAT_HURRIED,
    CHAT_NO_ROOM,

    /** Auto captions (L-56) with only photos and silent clips: there is nothing to listen to. */
    CAPTIONS_NO_SOUND,
    TRANSLATE_NO_CAPTIONS,

    /** Read aloud (L-57) of a caption of signs only. */
    READ_NO_WORDS,

    /** An Auto cut needs at least two clips (L-52). */
    AUTO_CUT_TOO_FEW,

    /** Short clips (L-65): the video is too short or has no sound to go by; and no room, or a draft that couldn't be saved. */
    SHORT_CLIPS_TOO_SHORT,
    SHORT_CLIPS_SILENT,
    SHORT_CLIPS_NO_SPACE,
    SHORT_CLIPS_FAILED,

    /** A countdown takes 3 to 5 clips (L-40). */
    COUNTDOWN_TOO_FEW,
    COUNTDOWN_TOO_MANY,

    /** Pick a spot (L-30): a photo or a freeze frame has nothing to follow, the square is on something plain, and what was followed went out of sight. */
    SPOT_STILL,
    SPOT_PLAIN,
    SPOT_LOST,

    /** Auto reframe (L-51): the clip has the canvas's shape, so nothing of it is hidden. */
    REFRAME_SAME,

    /** Steady video (L-58): the clip is over three minutes, its file can't be gone through, and it was trimmed longer than the part that is steady. */
    STEADY_LONG,
    STEADY_FAILED,
    STEADY_PART,

    /** Eye contact (L-68): the clip is over three minutes, nobody's eyes are big enough in it, its file can't be gone through, and it was trimmed longer than the part that was. */
    EYES_LONG,
    EYES_NONE,
    EYES_FAILED,
    EYES_PART,

    /** Clean up sound (L-53): the file is too short or too silent to tell its noise; every part of the recording has the setting now. */
    CLEAN_UP_UNHEARD,
    CLEAN_UP_EVERY,
    VOICE_NO_SPACE,
    VOICE_FAILED,

    /** What a censor hid (L-46) couldn't be followed any further than the playhead, which moved there. */
    CENSOR_LOST,

    /** Beat markers (P4-14): Previous and Next with none that way, Remove with nothing selected, the 500 limit. */
    BEAT_NONE_PREVIOUS,
    BEAT_NONE_NEXT,
    BEAT_REMOVE_NONE,
    BEAT_MAX,

    /** Find beat (L-45): there is no sound to listen to, nothing in it keeps time, and Fewer with less than two markers. */
    BEAT_NO_SOUND,
    BEAT_NOT_FOUND,
    BEAT_FEWER_NONE,

    /** The first time the beat bar opens in a visit (P4-14): how to use it. */
    BEAT_HINT,

    /** A fifth animated sticker at one moment: an add, move, trim, duplicate or split into an overlap is refused (P4-12a). */
    STICKER_ANIMATED_MAX,

    /** Export (P1-12): an empty draft, no resolution for this shape, not enough space. */
    EXPORT_EMPTY,
    EXPORT_NO_SHAPE,
    EXPORT_NO_SPACE,
}

/**
 * A toast on the stage; a new [id] restarts its timer, even for the same message. [isSpokenOnly] when it arrived
 * while the save banner was up: it isn't shown (it would be stale once the banner goes), only spoken to screen
 * readers (spec P1-04 → Saving).
 */
@Immutable
data class EditorToast(val id: Long, val message: ToastMessage, val isSpokenOnly: Boolean = false)

sealed interface ToastMessage {
    data class Undone(val edit: VideoEdit) : ToastMessage

    data class Redone(val edit: VideoEdit) : ToastMessage

    /** Once per open, when a clip's media file is missing. */
    data object MissingMedia : ToastMessage

    /** Once per open, when only overlay files are missing (P4-01b). */
    data object MissingOverlay : ToastMessage

    /** When overlay videos are left out because the phone can't play that many at once (P4-01b); once for each new set. */
    data object OverlaysSkipped : ToastMessage

    /** A keyframe was made by an edit, at [atUs] (2 s); or the first one of this item this visit (4 s, [KeyframesOn]). */
    data class KeyframeAdded(val atUs: Long) : ToastMessage

    data object KeyframesOn : ToastMessage

    /** Spoken only, after Previous, Next or a tap picked keyframe number [position] of [count]: "Keyframe 2 of 3, at 0:02.0, Smooth". */
    data class KeyframePicked(val position: Int, val count: Int, val atUs: Long, val easing: app.memix.core.model.project.Easing) : ToastMessage

    /** Spoken only, after a Position tab step on the mask (P4-03b): [value] is the new width or height in percent, or the turn in degrees. */
    data class MaskStepped(val reading: MaskReading, val value: Int) : ToastMessage

    /** Spoken only, after the eyedropper picked a color (P4-04). */
    data object GreenScreenPicked : ToastMessage

    /** Spoken only, after Remove keyframe. */
    data object KeyframeRemoved : ToastMessage

    /** Spoken only, after a keyframe's easing changed: its name. */
    data class EasingChanged(val easing: app.memix.core.model.project.Easing) : ToastMessage

    /** Spoken only, after an overlay landed. */
    data object OverlayAdded : ToastMessage

    /** Spoken only, after a sticker landed at [atUs] ("Sticker added at 3.2 seconds"). */
    data class StickerAdded(val atUs: Long) : ToastMessage

    /** Spoken only, after Freeze frame landed a still (P4-10). */
    data object FreezeAdded : ToastMessage

    /** The first background removal of a main clip: the background is gone, so what shows behind it is the canvas (P4-13). */
    data object CutOutMainHint : ToastMessage

    /** A cut-out clip's cache was lost and is being made again (P4-13). */
    data object CutOutRedo : ToastMessage

    /** Spoken only, as the background removal passes each quarter, and when it is done (P4-13). */
    data class CutOutProgress(val percent: Int) : ToastMessage

    data object CutOutReady : ToastMessage

    /** Spoken only, when a prepared copy is ready (P4-10, L-59). */
    data class CopyReady(val kind: CopyKind) : ToastMessage

    /** Spoken only, as a prepared copy passes each quarter (P4-10, L-59): "Reversing 50%". */
    data class CopyProgress(val kind: CopyKind, val percent: Int) : ToastMessage

    /** A speed change made an overlay overlap its neighbor, so it moved to a free layer (P4-09; 4 s). */
    data object SpeedMovedLane : ToastMessage

    /** An edit shortened a transition to fit, or removed it ([removed]) because its clips got too short (P4-08); 3 s. */
    data class TransitionSettled(val removed: Boolean) : ToastMessage

    /** Spoken only, after an effect landed on the timeline (P4-06). */
    data object EffectAdded : ToastMessage

    /** Spoken only, after meme moment [momentId] landed at [atUs] (L-31). */
    data class MomentAdded(val momentId: String, val atUs: Long) : ToastMessage

    /** Spoken only: a chat story of [count] messages landed at [atUs] (L-39). */
    data class ChatAdded(val count: Int, val atUs: Long) : ToastMessage

    /** Spoken only: [count] clips have their numbers (L-40). */
    data class CountdownAdded(val count: Int) : ToastMessage

    /** [count] parts of this video are drafts of their own now (L-65). */
    data class ShortClipsMade(val count: Int) : ToastMessage

    /** The look of one clip is on [count] others (L-50): shown, since the others aren't on the stage. */
    data class LookCopied(val count: Int) : ToastMessage

    /** Spoken only: [count] tapped words landed from [atUs] on (L-41). */
    data class WordsAdded(val count: Int, val atUs: Long) : ToastMessage

    /** [count] captions were written down (L-56), and where to change one; [isCut]: there was more talking than one video holds captions for. */
    data class CaptionsWritten(val count: Int, val isCut: Boolean) : ToastMessage

    /** The captions have their translation (L-63): by whom, as Google asks to be named, and how to change a line. */
    data class CaptionsTranslated(val isGoogle: Boolean) : ToastMessage

    /** A voice reads the captions now (L-57). [isCut]: the video ends before the voice does. */
    data class ReadAloud(val isCut: Boolean) : ToastMessage

    /** Spoken only (L-30): the square moved to a face Memix found, and a sticker or caption follows its spot now. */
    data object SpotOnFace : ToastMessage
    data object SpotFollowed : ToastMessage

    /** The clip hides what is in the square now (L-46): spoken only for one that stands still; one that follows asks to watch it before sharing, since no tracker is right every time. */
    data object Censored : ToastMessage
    data object CensorFollowed : ToastMessage
    data object Reframed : ToastMessage

    /** Spoken only, after a text look was applied and its sheet closed (P4-11). */
    data object LookApplied : ToastMessage

    /** Spoken only, after the Opacity slider was released at [percent]. */
    data class OverlayOpacity(val percent: Int) : ToastMessage

    /** Spoken only, after Bring forward or Send back: "Layer 2 of 3", 1 being the front-most. */
    data class OverlayLayer(val layer: Int, val count: Int) : ToastMessage

    /** Once per open, when the background picture's file is missing; [ratioLabel] is the pill's text ("9:16"). */
    data class BackgroundMissing(val ratioLabel: String) : ToastMessage

    /** Spoken only, after a background picture landed. */
    data object BackgroundImageSet : ToastMessage

    /** Spoken only, after Remove. */
    data object BackgroundImageRemoved : ToastMessage

    /** A tool that can't act right now says why. */
    data class Explain(val explanation: Explanation) : ToastMessage

    /** After each edit, for screen readers only: "Delete: clip 2" (spec P1-06 → Accessibility). */
    data class Edited(val edit: VideoEdit, val item: ItemName) : ToastMessage

    /** In reorder mode, after each move, for screen readers only: "Clip 2 of 3". */
    data class ReorderPosition(val position: Int, val count: Int) : ToastMessage

    /** After a meme sound lands, for screen readers only: "Boom added at 3.2 seconds" ([atUs] is where it starts). A sound with no known [title] is "Sound added at 3.2 seconds". */
    data class SoundAdded(val title: LocalizedText?, val atUs: Long) : ToastMessage

    /** After Sound + zoom landed both items, for screen readers only: "Boom and zoom added at 3.2 seconds" (P4-14). */
    data object QuickCaptionAdded : ToastMessage

    /** A beat marker landed at [atUs], for screen readers only (P4-14). */
    data class BeatAdded(val atUs: Long) : ToastMessage

    /** A tap-along run of [count] beat markers ended, for screen readers only. */
    data class BeatsAdded(val count: Int) : ToastMessage

    /** After Sound + zoom landed both items, for screen readers only: "Boom and zoom added at 3.2 seconds" (P4-14). */
    data class SoundZoomAdded(val title: LocalizedText?, val atUs: Long) : ToastMessage

    /** After a library sound landed with more than half a second past the end of the video: shown as the trim-or-move toast, spoken with the name and time (P3-05). */
    data class SoundPastEnd(val title: LocalizedText?, val atUs: Long) : ToastMessage

    /** After a Speed change made a sound longer than the room it had: it moved to another track (P3-09 rule 4). */
    data object SoundMovedLane : ToastMessage

    /** Reset with no effect set (P3-09). */
    data object NothingToReset : ToastMessage

    /** The picked file isn't a 3D .cube look (L-21). */
    data object LookNotRead : ToastMessage

    /** Spoken after the Crop screen's Done (P4-16): "Crop applied". */
    data object CropApplied : ToastMessage

    /** After a slider or Reset of the Audio effects panel, for screen readers only: "Audio effects reset" (P3-09). */
    data object AudioEffectsReset : ToastMessage

    /** After a voiceover take lands, for screen readers only: "Voiceover added at 3.2 seconds, 4 seconds long" ([atUs] is where it starts). */
    data class VoiceoverAdded(val atUs: Long, val lengthUs: Long) : ToastMessage

    /** After a new caption lands, for screen readers only: "Text added at 3.2 seconds" ([atUs] is where it starts). */
    data class TextAdded(val atUs: Long) : ToastMessage

    /** After a size or rotation step, for screen readers only: "120%, 15 degrees". */
    data class TextTransformed(val scalePercent: Int, val degrees: Int) : ToastMessage

    /** After a Move step or Center, for screen readers only: "50% across, 30% down" (the caption's center). */
    data class TextPositioned(val acrossPercent: Int, val downPercent: Int) : ToastMessage

    /** After Add media lands, for screen readers only: "3 clips added". */
    data class MediaAdded(val count: Int) : ToastMessage

    /** Replace refused a video shorter than the clip, whose length ([clipLengthUs]) the toast names. */
    data class ReplaceTooShort(val clipLengthUs: Long) : ToastMessage

    /** A ratio change moved or shrank a caption to keep it inside the frame (P1-11). */
    data object LayersMoved : ToastMessage

    /** After a custom ratio step, for screen readers only: the new ratio in lowest terms ("5:8"). */
    data class RatioStepped(val label: String) : ToastMessage

    /** A resolution was tapped and the frame rate stepped down to [frameRate] to make it work (P1-12). */
    data class ExportFrameRateLowered(val resolutionLabel: String, val frameRate: Int) : ToastMessage

    /** A frame rate was tapped and the resolution stepped down to [resolutionLabel]. */
    data class ExportResolutionLowered(val frameRate: Int, val resolutionLabel: String) : ToastMessage

    /** The phone can't export this resolution, or this frame rate, at all. One of the two is set. */
    data class ExportCantDo(val resolutionLabel: String?, val frameRate: Int?) : ToastMessage

    /** The phone exports [resolutionLabel] at 16:9 but not in this shape; [highestLabel] is the best this shape gets. */
    data class ExportShapeCantDo(val resolutionLabel: String, val highestLabel: String) : ToastMessage

    /** Back from a cancelled export: "Export stopped." */
    data object ExportStopped : ToastMessage
}

/**
 * The editor's import (Add media and Replace): its sheet's state, read only by the sheet. Compared by identity: one
 * per editor.
 */
@Stable
class EditorMediaImportUi internal constructor(internal val state: StateFlow<ImportUiState>)

/**
 * The editor's live preview: the engine session behind the picture, and the time on screen. The time changes with
 * every frame while playing, so only the views that draw it read it; it never goes through [VideoEditorUiState].
 * Compared by identity: a new preview (Try again) is a new instance.
 */
@Stable
class EditorPreview internal constructor(internal val session: PreviewSession) {
    internal val positionUs: StateFlow<Long> get() = session.positionUs
}

sealed interface VideoEditorIntent {
    /** The editor made from a photo (Make it a video meme) has finished arriving: the Meme sounds sheet opens by itself. */
    data object ArrivedFromPhoto : VideoEditorIntent

    /** The editor opened from the Template screen (P4-05b) and has arrived: a toast says to press play. */
    data object ArrivedFromTemplate : VideoEditorIntent

    /** The editor opened from the Sounds tab's Use flow (P3-15) and has arrived: its sound at 0:00 bonks once and the phone ticks. */
    data object ArrivedWithSound : VideoEditorIntent

    /** The same, but the sound did not come along: a toast says so. */
    data object ArrivedWithoutSound : VideoEditorIntent

    /** Got it on the one-time note, or its time ran out. */
    data object DismissVideoMemeNote : VideoEditorIntent

    /** The play button or a tap on the stage. */
    data object PlayPause : VideoEditorIntent

    data object Undo : VideoEditorIntent

    data object Redo : VideoEditorIntent

    /** The Close button, system back or Escape. */
    data object Close : VideoEditorIntent

    /** "Leave anyway" on the unsaved-changes sheet. */
    data object LeaveAnyway : VideoEditorIntent

    /** The unsaved-changes sheet closed by its close button, the scrim or back: stay in the editor. */
    data object StayInEditor : VideoEditorIntent

    /** The × on the save banner. */
    data object DismissSaveBanner : VideoEditorIntent

    /** Free up space was tapped, but the phone has no storage screen that opens. */
    data object FreeUpSpaceUnavailable : VideoEditorIntent

    /** "Try again" after the preview stopped. */
    data object RetryPreview : VideoEditorIntent

    data class ToastTimedOut(val id: Long) : VideoEditorIntent

    /** The app is in the foreground again, maybe back from the storage manager. */
    data object AppStarted : VideoEditorIntent

    /** The app went to the background. */
    data object AppStopped : VideoEditorIntent

    /** Debug and benchmark builds only (see [VideoEditorUiState.canMakeDebugEdit]). */
    data object DebugEdit : VideoEditorIntent

    /** A finger landed on the timeline: playback pauses (spec P1-05 → Scroll, zoom and scrub). */
    data object TimelineTouched : VideoEditorIntent

    /** The timeline started moving time under the playhead (a drag, then maybe a fling). */
    data object ScrubStarted : VideoEditorIntent

    /** The time under the playhead while the timeline moves, µs; many arrive per second. */
    data class ScrubTo(val positionUs: Long) : VideoEditorIntent

    /** The timeline stopped at [positionUs]: the preview shows that exact frame. */
    data class ScrubEnded(val positionUs: Long) : VideoEditorIntent

    /** A tap on the ruler, or a screen reader's step or jump: pause and show [positionUs]. */
    data class SeekTo(val positionUs: Long) : VideoEditorIntent

    /** A tap on a timeline item. */
    data class SelectItem(val itemId: String) : VideoEditorIntent

    /** A tap on an empty part of the timeline, or Close clip tools. */
    data object ClearSelection : VideoEditorIntent

    /** System back or Escape inside the editor: undoes the innermost thing first, then closes (spec P1-04 back order). */
    data object Back : VideoEditorIntent

    /** One of the bar's groups (L-14, L-72): its own tools take the bar until [CloseToolGroup] or back. */
    data class OpenToolGroup(val group: ToolGroup) : VideoEditorIntent

    data object CloseToolGroup : VideoEditorIntent

    /** The full-screen preview (L-15), opened and closed from the transport row; back closes it too. */
    data object ToggleFullPreview : VideoEditorIntent

    /** The Edit tool: selects the main clip under the playhead, or the last one at the very end. */
    data object EditTool : VideoEditorIntent

    /** The selected item's tools (or its screen-reader actions). */
    data object SplitSelected : VideoEditorIntent

    data object DeleteSelected : VideoEditorIntent

    data object DuplicateSelected : VideoEditorIntent

    /** Moves the selected main clip [steps] places later (negative: earlier); the screen-reader route to reorder. */
    data class MoveSelectedClip(val steps: Int) : VideoEditorIntent

    /** A finger took [edge]'s handle of [itemId] (spec P1-06 → Trim): playback pauses, the preview follows the edge. */
    data class TrimStarted(val itemId: String, val edge: TrimEdge) : VideoEditorIntent

    /** The dragged edge is at [edgeUs] now; many arrive per second. */
    data class TrimMoved(val edgeUs: Long) : VideoEditorIntent

    /** The finger lifted with the edge at [edgeUs]: one Trim step. [playheadUs] is where the timeline's playhead is. */
    data class TrimEnded(val itemId: String, val edge: TrimEdge, val edgeUs: Long, val playheadUs: Long) : VideoEditorIntent

    /** The drag was cancelled (system back); nothing changes. */
    data class TrimCancelled(val playheadUs: Long) : VideoEditorIntent

    /** A handle's screen-reader step (one frame) or Trim to playhead: one Trim step without a drag. */
    data class TrimTo(val itemId: String, val edge: TrimEdge, val edgeUs: Long) : VideoEditorIntent

    /** The Reorder tool on the selected main clip. */
    data object StartReorderSelected : VideoEditorIntent

    /** A long-press on main clip [itemId] that goes on as a drag ([byDrag] true), or the Reorder tool (false). */
    data class StartReorder(val itemId: String, val byDrag: Boolean) : VideoEditorIntent

    /** In reorder mode: the moving clip goes to place [index] (a drag passed a neighbor, or a tap on another tile). */
    data class ReorderMoveTo(val index: Int) : VideoEditorIntent

    /** Move earlier (-1) or Move later (+1) in reorder mode. */
    data class ReorderStep(val steps: Int) : VideoEditorIntent

    /** Done, or the drop: the new order is one Reorder step (none if nothing moved). */
    data object ReorderDone : VideoEditorIntent

    /** The Meme sounds tool: opens the sounds sheet. */
    data object MemeSoundsTool : VideoEditorIntent

    /** The "Add a meme sound" pill: clears the selection and opens the sounds sheet (spec P1-05 → Add a meme sound). */
    data object AddMemeSoundRow : VideoEditorIntent

    /** The sheet's close button, scrim, drag, back or Escape: nothing is added. */
    data object CloseSoundsSheet : VideoEditorIntent

    /** The picker's sound would not play (a damaged file): the editor shows its "won't play" toast above the sheet's scrim. */
    data object SoundUnplayable : VideoEditorIntent

    /** The "+ Zoom" switch in the picker's title row (P4-14): with it on, Add places the sound and a zoom punch. Kept for the editor visit only. */
    data object ToggleSoundZoom : VideoEditorIntent

    /** The picker handed over a sound with its file ready (a row's Add block, or "Add to video"): it lands at the playhead. */
    data class AddSound(val sound: PickedSound) : VideoEditorIntent

    /** The Keyframes tool of the selected item: opens the keyframe bar (P4-02b). */
    data object KeyframesTool : VideoEditorIntent

    /** The keyframe bar's Close, or system back with it open. */
    data object CloseKeyframeBar : VideoEditorIntent

    data object KeyframePrevious : VideoEditorIntent

    data object KeyframeNext : VideoEditorIntent

    /** The bar's Add keyframe / Remove keyframe tool: one tool, which removes when the playhead is on a keyframe. */
    data object KeyframeToggle : VideoEditorIntent

    data object KeyframeEasingTool : VideoEditorIntent

    data object CloseEasingPanel : VideoEditorIntent

    /** An Easing tile: one step if it changes the easing, and the segment plays either way. */
    data class KeyframeEasingChosen(val easing: app.memix.core.model.project.Easing) : VideoEditorIntent

    /** Move here in the keyframe bar: the selected keyframe goes to the playhead. */
    data object KeyframeMoveHere : VideoEditorIntent

    data object KeyframeClear : VideoEditorIntent

    /** A tap on the diamond at [timeUs] (the timeline moves the playhead): it is the selected keyframe. */
    data class KeyframeSelected(val timeUs: Long) : VideoEditorIntent

    /** A diamond's drag released: the keyframe at [fromUs] goes to [toUs], one step. */
    data class KeyframeMoved(val fromUs: Long, val toUs: Long) : VideoEditorIntent

    /** A diamond's screen-reader actions: Remove and Easing for the keyframe at [timeUs]. */
    data class KeyframeRemoveAt(val timeUs: Long) : VideoEditorIntent

    data class KeyframeEasingAt(val timeUs: Long) : VideoEditorIntent

    /** The Volume tool of the selected sound: opens the Volume panel. */
    data object VolumeTool : VideoEditorIntent

    /** The Volume slider moved to [volume] (1 = 100%); heard at once, nothing committed yet. */
    data class VolumeChanged(val volume: Float) : VideoEditorIntent

    /** The slider was let go (or stepped): the panel's volume is one Volume step (none if it's where it began). */
    data object VolumeReleased : VideoEditorIntent

    /** Done, system back or Escape on the Volume panel. */
    data object CloseVolumePanel : VideoEditorIntent

    /** The Steady tool of the selected video clip (L-58): opens its panel. */
    data object SteadyTool : VideoEditorIntent

    /** A chip of the Steady panel; null is Off. */
    data class ChooseSteady(val level: SteadyLevel?) : VideoEditorIntent

    /** Done, Cancel, system back or Escape on the Steady panel. */
    data object CloseSteady : VideoEditorIntent

    /** The Eye contact tool of the selected video clip (L-68): opens its panel. */
    data object EyeContactTool : VideoEditorIntent

    /** Off or On on the Eye contact panel. */
    data class TurnEyeContact(val isOn: Boolean) : VideoEditorIntent

    /** A slider of the Eye contact panel moved (live, no step); [value] is -10 to 10. */
    data class EyeContactMoved(val side: EyeSide, val value: Float) : VideoEditorIntent

    /** That slider was let go: one step. */
    data class EyeContactReleased(val side: EyeSide) : VideoEditorIntent

    /** Done, Cancel, system back or Escape on the Eye contact panel. */
    data object CloseEyeContact : VideoEditorIntent

    /** The Clean up tool of the selected sound or video clip (L-53): opens its panel, or explains. */
    data object CleanUpTool : VideoEditorIntent

    /** Done, system back or Escape on the Clean up panel. */
    data object CloseCleanUp : VideoEditorIntent

    /** A slider of the Clean up panel moved to [value], 0 to 1; nothing committed yet. */
    data class CleanUpChanged(val part: CleanUpPart, val value: Float) : VideoEditorIntent

    /** The slider of [part] was let go (or stepped): one step, none if it's where it began. */
    data class CleanUpReleased(val part: CleanUpPart) : VideoEditorIntent

    /** Clean up → Everything (null), Only voice or Only music (L-61). */
    data class KeepSound(val kept: KeptSound?) : VideoEditorIntent

    /** The setting goes to every part this recording was cut into: one step. */
    data object CleanUpEveryPart : VideoEditorIntent

    /** The Audio effects tool of the selected sound: opens its panel (P3-09), or explains when the sound's file is gone. */
    data object AudioEffectsTool : VideoEditorIntent

    /** Done, system back or Escape on the Audio effects panel. */
    data object CloseAudioEffects : VideoEditorIntent

    /** A tab of the Audio effects panel; it stays for the visit. */
    data class AudioEffectsTabSelected(val tab: AudioEffectsTab) : VideoEditorIntent

    /** A slider of the Audio effects panel moved to [value] (semitones, speed, seconds of fade, or 0 to 1 for bass, distortion and echo); nothing committed yet. */
    data class AudioEffectChanged(val part: AudioEffectPart, val value: Float) : VideoEditorIntent

    /** The slider of [part] was let go (or stepped): its value is one step, named for it (none if it's where it began). */
    data class AudioEffectReleased(val part: AudioEffectPart) : VideoEditorIntent

    /** A tile of the Voice tab: one step ("Voice"), none if it is the voice already set. */
    data class AudioVoiceSelected(val preset: VoicePreset) : VideoEditorIntent

    /** A segment of the Echo tab's length: one step ("Echo length"), none if it is the one already set. */
    data class AudioEchoLengthSelected(val length: EchoLength) : VideoEditorIntent

    /** Reset in the Audio effects panel: every effect of the clip back to its default, one step. */
    data object ResetAudioEffects : VideoEditorIntent

    /** The Voiceover tool: opens its panel (the microphone is not asked yet). */
    data object VoiceoverTool : VideoEditorIntent

    /** Record: [microphoneGranted] is the phone's permission right now. Starts the 3 second countdown, or asks, or explains. */
    data class VoiceoverRecord(val microphoneGranted: Boolean) : VideoEditorIntent

    /** Cancel during the countdown, or Stop while recording. */
    data object VoiceoverStop : VideoEditorIntent

    /** Done, system back or Escape on the Voiceover panel: stops what runs, or closes when nothing does. */
    data object CloseVoiceoverPanel : VideoEditorIntent

    /** Android's microphone dialog closed with this answer. */
    data class MicrophoneAnswered(val granted: Boolean) : VideoEditorIntent

    /** The editor is back on screen (or the panel opened): the phone's microphone permission is [granted] now. */
    data class MicrophoneChecked(val granted: Boolean) : VideoEditorIntent

    /** Move here on the selected item: it starts at the playhead (spec P1-06 → Move). */
    data object MoveHereSelected : VideoEditorIntent

    /** A long-press lifted item [itemId] to move it (spec P1-06 → Move → By drag): playback pauses, it's selected. */
    data class MoveStarted(val itemId: String) : VideoEditorIntent

    /** The moved item was dropped to start at [startUs] on [lane]: one Move step (none if it's where it was). */
    data class MoveEnded(val itemId: String, val startUs: Long, val lane: LaneTarget) : VideoEditorIntent

    /** The move was cancelled (system back, a lost gesture); nothing changes. */
    data object MoveCancelled : VideoEditorIntent

    /** The Add media tool: the pick lands after the main clip under the playhead (spec P1-06 → Add media). */
    data object AddMediaTool : VideoEditorIntent

    /** The Camera tool on the main bar (L-64). */
    data object CameraTool : VideoEditorIntent

    /** The app opened the camera for [VideoEditorUiState.openCamera]. */
    data object CameraOpened : VideoEditorIntent

    /** The camera's clip at [location], a `file:` address, for after the clip the playhead was on. */
    data class CameraClip(val location: String) : VideoEditorIntent

    /** The Add media tile at the end of the main track: the pick lands at the end. */
    data object AddMediaTile : VideoEditorIntent

    /** The Replace tool of the selected main clip: one video or photo takes its place (spec P1-06 → Replace). */
    data object ReplaceSelected : VideoEditorIntent

    /** The app opened the picker for [VideoEditorUiState.mediaPicker]. */
    data object PickerOpened : VideoEditorIntent

    /** The phone has no app that picks media: the import sheet says so. */
    data object PickerUnavailable : VideoEditorIntent

    /** The picker returned [items] for [request] (empty when nothing was picked: nothing changes). */
    data class MediaPicked(val request: MediaPickRequest, val items: List<MediaOrigin>) : VideoEditorIntent

    /** Something on the editor's import sheet (Cancel, Continue, Close, back from the storage screen, ...). */
    data class Import(val intent: ImportIntent) : VideoEditorIntent

    /** "Pick again" on the import sheet: it closes, then the same picker opens again. */
    data object PickAgain : VideoEditorIntent

    /** The timeline's original-audio toggle or the Volume panel's row: mutes or unmutes every clip's own sound. */
    data object ToggleOriginalAudio : VideoEditorIntent

    /**
     * Detach audio on the selected video clip: its sound moves to its own audio clip (spec P1-06 → Detach audio).
     * [fileMissing] when the screen knows the clip's file is gone (the thumbnails' missing sources): it explains instead.
     */
    data class DetachAudioSelected(val fileMissing: Boolean) : VideoEditorIntent

    /** The Text tool: typing a new caption starts (spec P1-10 → Main tool bar). */
    data object TextTool : VideoEditorIntent

    /** The Top & bottom tool (P4-14): typing the top line, then the bottom line, of a caption pair that spans the clip under the playhead. */
    data object QuickCaptionTool : VideoEditorIntent

    /** The Beats tool: opens the beat bar (P4-14). */
    data object BeatsTool : VideoEditorIntent

    /** Close in the beat bar. */
    data object CloseBeatBar : VideoEditorIntent

    /** The Tap beat pad went down (or Enter on it): a marker at the playhead as it is now. */
    data object BeatTap : VideoEditorIntent

    data object BeatPrevious : VideoEditorIntent

    data object BeatNext : VideoEditorIntent

    data object BeatRemove : VideoEditorIntent

    data object BeatClear : VideoEditorIntent

    /** Marks the beat of the music by itself (L-45). */
    data object BeatFind : VideoEditorIntent

    /** Every second marker goes. */
    data object BeatFewer : VideoEditorIntent

    /** A tap on a marker's triangle on the ruler, or its Select action: selects it and moves the playhead to it. */
    data class BeatSelect(val timeUs: Long) : VideoEditorIntent

    /** The playhead's "Add beat marker here" action (the route that needs no rhythm). */
    data object BeatAddHere : VideoEditorIntent

    /** Next or Skip on the top line of Top & bottom: the bottom line comes next. */
    data object TextEntryNext : VideoEditorIntent

    /** A tap in the row of what to change first (L-25). */
    data class Quick(val intent: QuickFillIntent) : VideoEditorIntent

    /** Edit text on the selected caption, or a tap on it on the preview: typing its words starts. */
    data object EditTextSelected : VideoEditorIntent

    /** The words in the field changed to [text] (already within the 250-character limit); nothing is committed yet. */
    data class TextEntryChanged(val text: String) : VideoEditorIntent

    /** Done, back, Escape or the keyboard going away: the words are committed (spec P1-10 → Typing → commit). */
    data object TextEntryDone : VideoEditorIntent

    /** The Style or Position tool of the selected caption. */
    data class OpenTextPanel(val panel: TextPanel) : VideoEditorIntent

    /** Done, back or Escape on the Style or Position panel. */
    data object CloseTextPanel : VideoEditorIntent

    /** A font tile: caption font [fontId] for the selected caption. */
    data class SetCaptionFont(val fontId: String) : VideoEditorIntent

    /** A color swatch: the selected caption's letters in [argb]. */
    data class SetCaptionColor(val argb: Long) : VideoEditorIntent

    /** An outline swatch: the selected caption's outline in [argb], or none when it's null. */
    data class SetCaptionOutline(val argb: Long?) : VideoEditorIntent

    /** Shadow and box (P2-11): the new setting, or null for "No shadow" / "No box". */
    data class SetCaptionShadow(val shadow: CaptionShadow?) : VideoEditorIntent
    data class SetCaptionBox(val box: CaptionBox?) : VideoEditorIntent

    /** The Style panel's alignment, a slider under the finger (shown, not recorded) and a slider let go (L-44). */
    data class SetCaptionAlign(val align: CaptionAlign) : VideoEditorIntent
    data class CaptionSliderMoved(val slider: TextSlider, val value: Float) : VideoEditorIntent
    data class CaptionSliderReleased(val slider: TextSlider, val value: Float) : VideoEditorIntent

    /** A Position panel tap, or the end of a held Move arrow ([repeats] steps in all). */
    data class PositionStepped(val step: PositionStep, val repeats: Int = 1) : VideoEditorIntent

    /** A held Move arrow repeated: the caption shows [repeats] steps along, nothing committed yet. */
    data class PositionStepHeld(val step: PositionStep, val repeats: Int) : VideoEditorIntent

    /** A tap on caption [itemId] on the preview: selects it, or opens typing when it's already selected. */
    data class CaptionTapped(val itemId: String) : VideoEditorIntent

    /** A drag, pinch or handle drag on caption [itemId] began: playback pauses, it's selected, the stand-in draws it. */
    data class CaptionGestureStarted(val itemId: String) : VideoEditorIntent

    /** The gesture on [itemId] ended at [transform]: one Position or Size and rotation step (none if unchanged). */
    data class CaptionGestureEnded(val itemId: String, val transform: Transform) : VideoEditorIntent

    /** The gesture was cancelled (system back, a lost gesture); nothing changes. */
    data object StageGestureCancelled : VideoEditorIntent

    /** The Overlay tool: pauses and opens the picker for one video or photo (spec P4-01b → Entry and exit). */
    data object AddOverlayTool : VideoEditorIntent

    /** React on the main bar, and a tile or the switch of its Layout panel (L-36). */
    data object ReactTool : VideoEditorIntent
    /** A tile of the selected overlay's Blend panel (P4-03a). */
    data class BlendPicked(val blend: ClipBlend) : VideoEditorIntent
    data class ReactLayoutPicked(val layout: ReactLayout, val isWhole: Boolean) : VideoEditorIntent

    /** Make it talk (L-38): the main bar's tool, then its panel: a mouth, what it says (a recording, a meme sound, a sound of the timeline). */
    data object TalkTool : VideoEditorIntent

    /** The Chat tool (L-39), and Create → Chat story once its new draft is on screen. */
    data object ChatTool : VideoEditorIntent
    data object CloseChatSheet : VideoEditorIntent

    /** The words of message [id] as they are now; more than one line is that many messages (Enter, or a pasted chat). */
    data class ChatTyped(val id: Long, val lines: List<String>) : VideoEditorIntent
    data object ChatMessageAdded : VideoEditorIntent
    data class ChatSideSwapped(val id: Long) : VideoEditorIntent
    data class ChatPopsChanged(val on: Boolean) : VideoEditorIntent
    data object MakeChat : VideoEditorIntent

    /** The Auto cut tool (L-52), its panel's Done or Back, and a choice in it. */
    data object AutoCutTool : VideoEditorIntent
    data object CloseAutoCut : VideoEditorIntent
    data class ChooseAutoCut(val how: AutoCut) : VideoEditorIntent

    /** The Short clips tool (L-65), its panel's Done, Back or Stop, how long the parts should be, a tap on part [index]'s picture and on its tick, and the button that makes the drafts. */
    data object ShortClipsTool : VideoEditorIntent
    data object CloseShortClips : VideoEditorIntent
    data class SetShortClipLength(val length: PartLength) : VideoEditorIntent
    data class PlayShortClip(val index: Int) : VideoEditorIntent
    data class TickShortClip(val index: Int) : VideoEditorIntent
    data object MakeShortClips : VideoEditorIntent

    /** The Countdown tool (L-40). */
    data object CountdownTool : VideoEditorIntent
    data object CloseCountdownSheet : VideoEditorIntent

    /** Add countdown: the words as they are in the fields, [names] in play order. */
    data class MakeCountdown(val title: String, val names: List<String>) : VideoEditorIntent

    /** Copy look on a main clip (L-50), and its sheet: [CopyLook] puts [CopyLook.parts] of it on every other main clip. */
    data object CopyLookTool : VideoEditorIntent
    data object CloseCopyLook : VideoEditorIntent
    data class CopyLook(val parts: Set<LookPart>) : VideoEditorIntent

    data object TranslateTool : VideoEditorIntent
    data class TranslateFrom(val tag: String) : VideoEditorIntent
    data class TranslateTo(val tag: String) : VideoEditorIntent
    data class TranslateUnder(val isUnder: Boolean) : VideoEditorIntent
    data object Translate : VideoEditorIntent
    data object CloseTranslate : VideoEditorIntent
    data object RemoveTranslations : VideoEditorIntent

    /** Read aloud (L-57): the caption's tool, its sheet's choices, the button and closing it. */
    data object ReadAloudTool : VideoEditorIntent
    data class ReadAloudLanguage(val tag: String) : VideoEditorIntent
    data class ReadAloudVoice(val id: String) : VideoEditorIntent
    data class ReadAloudAll(val isAll: Boolean) : VideoEditorIntent
    data object ReadAloud : VideoEditorIntent
    data object CloseReadAloud : VideoEditorIntent

    /** Tap the words (L-41): the tool, and what the sheet's text was when it closed, was cleared of tapped words, or started. */
    data object AutoCaptionsTool : VideoEditorIntent
    data class CaptionLanguage(val tag: String) : VideoEditorIntent
    data class CaptionPlace(val place: SpokenIn) : VideoEditorIntent
    data class CaptionLines(val inLines: Boolean) : VideoEditorIntent
    data object WriteCaptions : VideoEditorIntent
    data object CaptionsRefused : VideoEditorIntent
    data object CloseAutoCaptions : VideoEditorIntent
    data object RemoveAutoCaptions : VideoEditorIntent
    data object TapWordsInstead : VideoEditorIntent
    data object WordsTool : VideoEditorIntent
    data class CloseWordsSheet(val text: String) : VideoEditorIntent
    data class RemoveTappedWords(val text: String) : VideoEditorIntent
    data class StartWordTap(val text: String) : VideoEditorIntent

    /** Words on the voice (L-67): where to listen, short lines or one word at a time, and go. */
    data class WordsPlace(val place: SpokenIn) : VideoEditorIntent
    data class WordsInLines(val inLines: Boolean) : VideoEditorIntent
    data class PlaceWords(val text: String) : VideoEditorIntent

    /** The bar: the pad went down, back a little, Done, and Close. */
    data object WordTap : VideoEditorIntent
    data object WordTapBack : VideoEditorIntent
    data object FinishWordTap : VideoEditorIntent
    data object CancelWordTap : VideoEditorIntent
    data class TalkMouthPicked(val mouthId: String) : VideoEditorIntent
    data object TalkRecord : VideoEditorIntent
    data object TalkSounds : VideoEditorIntent
    data class TalkSoundPicked(val soundId: String) : VideoEditorIntent

    /** A tap on overlay [itemId] on the preview: selects it; on the selected overlay, plays or pauses. */
    data class OverlayTapped(val itemId: String) : VideoEditorIntent

    /** The Stickers tool of the main bar: pauses and opens the sheet (P4-12a). */
    data object StickersTool : VideoEditorIntent

    /** Something the user did in the Stickers sheet. */
    data class StickerSheet(val action: StickerSheetAction) : VideoEditorIntent

    /** A tap on sticker [itemId] on the preview: selects it; on the selected sticker, plays or pauses. */
    data class StickerTapped(val itemId: String) : VideoEditorIntent

    /** A drag, pinch or handle drag on sticker [itemId] began: playback pauses, it's selected, the stand-in draws it. */
    data class StickerGestureStarted(val itemId: String) : VideoEditorIntent

    /** The gesture on sticker [itemId] ended at [transform]: one "Position" or "Size and rotation" step (none if unchanged). */
    data class StickerGestureEnded(val itemId: String, val transform: Transform) : VideoEditorIntent

    /** The Crop tool of the selected main or overlay clip: pauses and opens the Crop screen over a frame of the clip (P4-16). */
    data object CropTool : VideoEditorIntent

    /** Done on the Crop screen: one "Crop" step with the turns, mirrors and crop it ended with. */
    data class CropDone(val edit: ImageEdit) : VideoEditorIntent

    /** Close, system back or Escape on the Crop screen: nothing is applied. */
    data object CropClosed : VideoEditorIntent

    /** The Fill or Fit tool of the selected main clip: switches that clip only, framing back at the standard place (P4-16). */
    data object FillFitTool : VideoEditorIntent

    /** The Position tool of the selected main clip: opens its panel (P4-16). */
    data object ClipPositionTool : VideoEditorIntent

    /** Done, system back or Escape on the main clip's Position panel. */
    data object CloseClipPosition : VideoEditorIntent

    /** Reset in the main clip's Position panel: back at the standard place, one step. */
    data object ClipPositionReset : VideoEditorIntent

    /** A tap on the selected main clip's box on the preview: plays or pauses, as a tap anywhere does. */
    data object ClipTapped : VideoEditorIntent

    /** A drag, pinch or handle drag on main clip [itemId] began: playback pauses. */
    data class ClipGestureStarted(val itemId: String) : VideoEditorIntent

    /** The fingers moved main clip [itemId] to [transform]: drawn live by the preview, nothing committed yet. */
    data class ClipGestureMoved(val itemId: String, val transform: Transform) : VideoEditorIntent

    /** The gesture on main clip [itemId] ended at [transform]: one "Position and size" step (none if unchanged). */
    data class ClipGestureEnded(val itemId: String, val transform: Transform) : VideoEditorIntent

    /** A drag, pinch or handle drag on overlay [itemId] began: playback pauses, it's selected, the stand-in draws it. */
    data class OverlayGestureStarted(val itemId: String) : VideoEditorIntent

    /** The gesture on overlay [itemId] ended at [transform]: one "Position and size" step (none if unchanged). */
    data class OverlayGestureEnded(val itemId: String, val transform: Transform) : VideoEditorIntent

    /** The Position, Opacity or Layer order tool of the selected overlay. */
    data class OpenOverlayPanel(val panel: OverlayPanel) : VideoEditorIntent

    /** Done, system back or Escape on an overlay panel. */
    data object CloseOverlayPanel : VideoEditorIntent

    /** The Opacity slider moved to [opacity] (0.1 to 1); seen at once, nothing committed yet. */
    data class OverlayOpacityChanged(val opacity: Float) : VideoEditorIntent

    /** The slider was let go (or stepped): one "Opacity" step, none if it is where it began. */
    data object OverlayOpacityReleased : VideoEditorIntent

    /** The Green screen tool of the selected clip: keying turns on at the defaults when it isn't on (spec P4-04 → Entry and exit). */
    data object GreenScreenTool : VideoEditorIntent

    /** The Mask tool of the selected clip: the panel opens on its Shape tab (spec P4-03b → Entry and exit). */
    data object MaskTool : VideoEditorIntent

    /** Done, system back or Escape on the Mask panel. */
    data object CloseMask : VideoEditorIntent

    data class MaskTabSelected(val tab: MaskTab) : VideoEditorIntent

    /** A shape tile (null is None): one "Mask" step. */
    data class MaskShapePicked(val shape: MaskShape?) : VideoEditorIntent

    /** Edge softness or Rounded corners moved: seen at once, nothing committed yet. */
    data class MaskSoftnessChanged(val softness: Float) : VideoEditorIntent
    data class MaskCornersChanged(val roundness: Float) : VideoEditorIntent

    /** A mask slider was let go (or stepped): one step, none if unchanged. */
    data object MaskSliderReleased : VideoEditorIntent

    /** Moments on the main bar, its sheet's close (Close, the scrim, back, Escape) and a tile (L-31). */
    data object MomentsTool : VideoEditorIntent
    data object CloseMomentsSheet : VideoEditorIntent
    data class MomentPicked(val momentId: String) : VideoEditorIntent

    /** Effects on the main bar: the sheet opens to add an effect at the playhead (P4-06). */
    data object EffectsTool : VideoEditorIntent

    /** Close, the scrim, back or Escape on the Effects sheet. */
    data object CloseEffectsSheet : VideoEditorIntent

    data class EffectsTabSelected(val tab: app.memix.core.model.project.EffectTab) : VideoEditorIntent

    /** A tile: lands the effect, or in replace mode swaps the selected item's. */
    data class EffectPicked(val effectId: String) : VideoEditorIntent

    /** Change effect on the selected effect item: the sheet in replace mode. */
    data object ChangeEffectTool : VideoEditorIntent

    /** Intensity on the selected effect item, and Done, back or Escape on its panel. */
    data object IntensityTool : VideoEditorIntent
    data object CloseIntensity : VideoEditorIntent

    /** The Intensity slider moved: seen at once, nothing committed yet; and let go (or stepped): one step. */
    data class EffectIntensityChanged(val intensity: Float) : VideoEditorIntent
    data object EffectIntensityReleased : VideoEditorIntent

    /** Pick a spot on a Motion effect, Follow on a sticker or caption (L-30); Done, Whole picture, and back, Escape or Cancel on its panel. */
    data object SpotTool : VideoEditorIntent

    /** Auto reframe on a main video clip (L-51): the square is what stays in the frame. */
    data object ReframeTool : VideoEditorIntent
    data object SpotDone : VideoEditorIntent
    data object SpotWholePicture : VideoEditorIntent
    data object CloseSpot : VideoEditorIntent

    /** The square was dropped at [spot], moved to the next face, or stepped by a button ([isHeld]: an arrow still down). Nothing is committed yet. */
    data class SpotMoved(val spot: EffectSpot) : VideoEditorIntent
    data object SpotNextFace : VideoEditorIntent

    /** Censor on a clip (L-46); then in its panel: a square the clip has ([id]) or a new one, how it hides, the square kept in one place, and the chosen square deleted. */
    data object CensorTool : VideoEditorIntent
    data class ChooseCensor(val id: String?) : VideoEditorIntent
    data class SetCensorMode(val mode: CensorMode) : VideoEditorIntent
    data object KeepCensorStill : VideoEditorIntent
    data object DeleteCensor : VideoEditorIntent
    data class SpotStepped(val step: PositionStep, val repeats: Int, val isHeld: Boolean) : VideoEditorIntent

    /** Transition on the selected main clip's bar: the panel for the cut after it opens, or the tool says why it can't (P4-08). */
    data object TransitionTool : VideoEditorIntent

    /** Speed on a video clip's bar (or an overlay's): the panel opens (P4-09a). */
    data object SpeedTool : VideoEditorIntent

    /** Speed on the main bar: it selects the video clip under the playhead and opens its panel. */
    data object SpeedMainTool : VideoEditorIntent

    /** Reverse on a video clip's bar (main or overlay): switches it on or off, one step (P4-10). */
    data object ReverseTool : VideoEditorIntent

    /** Freeze frame on a main video clip's bar: holds the picture at the playhead (P4-10). */
    data object FreezeFrameTool : VideoEditorIntent

    /** Done, system back or Escape on the Speed panel. */
    data object CloseSpeed : VideoEditorIntent

    /** A tile: that speed, one step. */
    data class SpeedTilePicked(val speed: Float) : VideoEditorIntent

    /** The slider moved (the readout follows, nothing committed), and was let go or stepped (one step). */
    data class SpeedChanged(val speed: Float) : VideoEditorIntent
    data object SpeedReleased : VideoEditorIntent

    /** The Sound choice: Keep or Mute. */
    data class SpeedSoundSelected(val keep: Boolean) : VideoEditorIntent

    /** Normal or Smooth in the Speed panel of a clip that plays slowly: one step (L-59). */
    data class SmoothSlowSelected(val smooth: Boolean) : VideoEditorIntent

    /** Reset in the Speed panel. */
    data object ResetSpeed : VideoEditorIntent

    /** The Normal or Curve tab of the Speed panel (P4-09b). Nothing is committed by looking. */
    data class SpeedTabSelected(val tab: SpeedTab) : VideoEditorIntent

    /** A preset tile of the Curve tab: its points on the clip, one step. */
    data class SpeedPresetPicked(val preset: SpeedPreset) : VideoEditorIntent

    /** A point, drag, tap, stepper or button of the Curve tab. */
    data class SpeedCurveChanged(val action: SpeedCurveAction) : VideoEditorIntent

    /** Looks on the selected caption's bar: the sheet of ten looks opens (P4-11). */
    data object LooksTool : VideoEditorIntent

    /** Close, the scrim, back or Escape on the Looks sheet: nothing changes. */
    data object CloseLooksSheet : VideoEditorIntent

    /** A look tile: the whole look in one step, the sheet closes. */
    data class LookPicked(val lookId: String) : VideoEditorIntent

    /** Animate on the selected caption's bar: the panel opens (P4-11). */
    data object AnimateTool : VideoEditorIntent

    /** Done, system back or Escape on the Animate panel. */
    data object CloseAnimatePanel : VideoEditorIntent

    data class AnimateTabSelected(val kind: app.memix.core.model.project.TextAnimKind) : VideoEditorIntent

    /** A tile of the open tab; [id] null is None. One step, then the stage plays it once. */
    data class AnimationPicked(val kind: app.memix.core.model.project.TextAnimKind, val id: String?) : VideoEditorIntent

    /** The Duration slider moved (readout only), and was let go (one step). */
    data class AnimationLengthChanged(val kind: app.memix.core.model.project.TextAnimKind, val durationUs: Long) : VideoEditorIntent
    data class AnimationLengthReleased(val kind: app.memix.core.model.project.TextAnimKind) : VideoEditorIntent

    /** A loop speed segment: [cycleUs] is one of the catalog's cycles. */
    data class AnimationSpeedPicked(val cycleUs: Long) : VideoEditorIntent

    /** Clear in the Animate panel's header: all three animations, one step. */
    data object ClearAnimations : VideoEditorIntent

    /** Done, system back or Escape on the Transition panel. */
    data object CloseTransition : VideoEditorIntent

    /** A tile (null is None): one step, then the cut plays once. */
    data class TransitionPicked(val id: String?) : VideoEditorIntent

    /** The Duration slider moved (µs, seen at once, nothing committed), and was let go or stepped (one step). */
    data class TransitionDurationChanged(val durationUs: Long) : VideoEditorIntent
    data object TransitionDurationReleased : VideoEditorIntent

    /** Filters on the main bar: the panel opens for every main clip (spec P4-07 → The tool and its scope). */
    data object FiltersAllTool : VideoEditorIntent

    /** Filters on the selected clip's bar: the panel opens for that clip. */
    data object FiltersTool : VideoEditorIntent

    /** Done, system back or Escape on the Filters panel. */
    data object CloseLook : VideoEditorIntent

    data class LookTabSelected(val tab: EditPhotoTab) : VideoEditorIntent

    /** A filter tile (null is None): one "Filter" step. */
    data class LookFilterPicked(val id: String?) : VideoEditorIntent

    /** The Intensity slider moved: seen at once, nothing committed yet. */
    data class LookIntensityChanged(val intensity: Float) : VideoEditorIntent
    data object LookIntensityReleased : VideoEditorIntent

    /** A color tool moved ([adjust] is the whole new state) or was let go: seen at once, then one step on release. */
    data class LookAdjustChanged(val adjust: ImageAdjust) : VideoEditorIntent
    data object LookAdjustReleased : VideoEditorIntent

    /** Auto (L-19), worked out from the panel's picture: one step. */
    data class LookAuto(val adjust: ImageAdjust) : VideoEditorIntent

    /** The compare button is held ([before] true: the clips without their look) or let go. */
    data class LookCompare(val before: Boolean) : VideoEditorIntent

    /** The file picked for Add a look (L-21), or null when nothing was picked. */
    data class LookFilePicked(val origin: MediaOrigin?) : VideoEditorIntent

    /** Remove this look: off the strip and off the panel's clips; the drafts that use it keep it. */
    data class LookRemoved(val id: String) : VideoEditorIntent

    /** Reset in the Filters panel's header: the open tab's part goes back to normal, one step. */
    data object LookReset : VideoEditorIntent

    data class MaskInvertChanged(val invert: Boolean) : VideoEditorIntent

    /** A Position tab tap or a held arrow's release: one "Mask position" step ([repeats] taps), or an explanation. */
    data class MaskStepped(val step: MaskStep, val repeats: Int) : VideoEditorIntent

    /** A held Position tab arrow, [repeats] taps along: shown, not committed. */
    data class MaskStepHeld(val step: MaskStep, val repeats: Int) : VideoEditorIntent

    /** A finger went down on the stage's mask; the mask under the fingers, drawn at once; the fingers lifted with the mask where they left it. */
    data object MaskGestureStarted : VideoEditorIntent
    data class MaskGestureMoved(val mask: ClipMask) : VideoEditorIntent
    data class MaskGestureEnded(val mask: ClipMask) : VideoEditorIntent

    /** The Remove BG tool of the selected clip (a clip or overlay bar): the step, the work and the panel (P4-13). */
    data object CutOutTool : VideoEditorIntent

    /** The Remove BG tool of the main bar: acts on the video clip under the playhead. */
    data object CutOutMainTool : VideoEditorIntent

    /** Done, system back or Escape on the Remove background panel; the work goes on. */
    data object CloseCutOut : VideoEditorIntent

    /** Remove cut-out in the panel's header: one step, the panel closes. */
    data object RemoveCutOut : VideoEditorIntent

    /** The View choice: Checkerboard or In video. */
    data class CutOutViewSelected(val view: CutOutView) : VideoEditorIntent

    /** Try again on a failure card. */
    data object CutOutRetry : VideoEditorIntent

    /** Body effects on the selected clip (L-54): the panel, and a white outline to start with. */
    data object BodyTool : VideoEditorIntent

    /** A tile or a color of the Body effects panel. */
    data class BodyPicked(val effect: BodyEffect) : VideoEditorIntent

    /** Its Strength slider, on its way and let go. */
    data class BodyStrengthMoved(val value: Float) : VideoEditorIntent
    data object BodyStrengthReleased : VideoEditorIntent

    /** Cancel on the working panel: stops the cut and takes "Remove background" back (P4-13b). */
    data object CutOutCancel : VideoEditorIntent

    data class CutOutTabSelected(val tab: CutOutTab) : VideoEditorIntent

    /** An Edges slider moved (live, no step); [value] is 0 to 1 for Edge softness and Steady edges, -5 to 5 for Edge size. */
    data class CutOutEdgeMoved(val edge: CutOutEdge, val value: Float) : VideoEditorIntent

    /** The thumb of an Edges slider was released: one undo step "Cut-out edges". */
    data class CutOutEdgeReleased(val edge: CutOutEdge) : VideoEditorIntent

    data class CutOutBrushMode(val erasing: Boolean) : VideoEditorIntent

    data class CutOutBrushSize(val index: Int) : VideoEditorIntent

    /** A finished brush path: [count] points of [xs] and [ys] in brush units; one undo step "Cut-out brush". */
    class CutOutPath(val xs: FloatArray, val ys: FloatArray, val count: Int) : VideoEditorIntent

    /** Done, system back or Escape on the Green screen panel (in pick mode the first back ends the mode). */
    data object CloseGreenScreen : VideoEditorIntent

    /** Turn off in the panel's header: one step, and the panel closes. */
    data object GreenScreenOff : VideoEditorIntent

    /** A key swatch (Green, Blue): one step. */
    data class GreenScreenColor(val argb: Int) : VideoEditorIntent

    /** Strength or Edge softness moved: seen at once, nothing committed yet. */
    data class GreenScreenStrengthChanged(val strength: Float) : VideoEditorIntent
    data class GreenScreenSoftnessChanged(val softness: Float) : VideoEditorIntent

    /** The slider was let go (or stepped): one step, none if unchanged. */
    data object GreenScreenReleased : VideoEditorIntent

    /** The eyedropper swatch: starts pick mode, or ends it. */
    data object GreenScreenPickToggled : VideoEditorIntent

    /** In pick mode the finger was lifted at that point: picks the color there, or misses. */
    data class GreenScreenPickReleased(val canvasFx: Float, val canvasFy: Float) : VideoEditorIntent

    /** Bring forward ([forward]) or Send back on the selected overlay: one "Layer order" step, or an explanation. */
    data class OverlayOrder(val forward: Boolean) : VideoEditorIntent

    /** The ratio pill: opens the Canvas panel, or closes it when it's open (spec P1-11). */
    data object RatioPill : VideoEditorIntent

    /** Done, system back or Escape on the Canvas panel. */
    data object CloseCanvasPanel : VideoEditorIntent

    /** A ratio tile: a preset applies at once; Custom shows the steppers. */
    data class SetCanvasRatio(val ratio: CanvasRatio) : VideoEditorIntent

    /** A custom stepper tap, or the release of a held one after [repeats] steps: one Ratio step. */
    data class CanvasStepped(val step: RatioStep, val repeats: Int = 1) : VideoEditorIntent

    /** A held custom stepper repeated: the readout and the pill show [repeats] steps along, nothing committed yet. */
    data class CanvasStepHeld(val step: RatioStep, val repeats: Int) : VideoEditorIntent

    /** Fit or Fill: every main clip at once. */
    data class SetClipsFit(val fit: FrameFit) : VideoEditorIntent

    /** A background swatch: the color [argb] (0xAARRGGBB), or blur when it's null. */
    data class SetCanvasBackground(val argb: Long?) : VideoEditorIntent

    /** The Image swatch with no picture yet, or Replace: the picker for the background picture opens (P2-12). */
    data object PickBackgroundImage : VideoEditorIntent

    /** Remove: the default color goes back. */
    data object RemoveBackgroundImage : VideoEditorIntent

    /** The background picture's file couldn't be read (decoding its thumbnail failed). */
    data class BackgroundImageUnreadable(val path: String) : VideoEditorIntent

    /** Export in the top bar: opens the Export sheet (spec P1-12). */
    data object ExportTool : VideoEditorIntent

    /** The Export sheet's close, scrim, drag, back or Escape. */
    data object CloseExportSheet : VideoEditorIntent

    /** "Best for posting" ([custom] false) or "Custom" at the top of the Export sheet (L-18). */
    data class ExportPresetTapped(val custom: Boolean) : VideoEditorIntent

    /** A resolution segment, by its index in ExportResolution order. */
    data class ExportResolutionTapped(val index: Int) : VideoEditorIntent

    /** A frame rate segment, by its index in EXPORT_FRAME_RATES. */
    data class ExportFrameRateTapped(val index: Int) : VideoEditorIntent

    /** Export video in the sheet. */
    data object ExportVideo : VideoEditorIntent

    /** Remove (or Try again) on the Export sheet's watermark row (P5-02). */
    data object RemoveWatermark : VideoEditorIntent

    /** The app opened the Exporting screen for [VideoEditorUiState.openExportScreen]. */
    data object ExportScreenOpened : VideoEditorIntent
}
