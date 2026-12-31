package app.memix.feature.videoeditor

import androidx.lifecycle.viewModelScope
import app.memix.core.designsystem.MemixMotion
import app.memix.core.domain.AppError
import app.memix.core.domain.EditorTool
import app.memix.core.domain.HiddenToolsUseCase
import app.memix.core.domain.Outcome
import app.memix.core.domain.drafts.UpdateDraftThumbnailUseCase
import app.memix.core.domain.eyes.ReadEyesUseCase
import app.memix.core.domain.image.ManageLooksUseCase
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.photo.VideoMemeNoteUseCase
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.EffectRefusal
import app.memix.core.domain.project.MediaPlace
import app.memix.core.domain.project.OpenVideoDraftUseCase
import app.memix.core.domain.project.ProjectEditSession
import app.memix.core.domain.project.ProjectEditState
import app.memix.core.domain.project.StartEditSessionUseCase
import app.memix.core.domain.project.TransitionSettling
import app.memix.core.domain.project.TrimEdge
import app.memix.core.domain.project.backgroundImage
import app.memix.core.domain.project.backgroundShows
import app.memix.core.domain.project.canDelete
import app.memix.core.domain.project.canSplit
import app.memix.core.domain.project.deleteItem
import app.memix.core.domain.project.duplicateItem
import app.memix.core.domain.project.effectItem
import app.memix.core.domain.project.hasKeyframes
import app.memix.core.domain.project.hasNoClips
import app.memix.core.domain.project.hasOriginalAudio
import app.memix.core.domain.project.hasUnknownParts
import app.memix.core.domain.project.isOriginalMuted
import app.memix.core.domain.project.mainClip
import app.memix.core.domain.project.mainClipIds
import app.memix.core.domain.project.moveMainClip
import app.memix.core.domain.project.overlayClip
import app.memix.core.domain.project.pictureClip
import app.memix.core.domain.project.reorderMainClips
import app.memix.core.domain.project.sharedClipsFit
import app.memix.core.domain.project.splitItem
import app.memix.core.domain.project.stickerItem
import app.memix.core.domain.project.trimItem
import app.memix.core.domain.project.trimRange
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.sticker.StickerSheetUseCases
import app.memix.feature.stickers.StickerSheetAction
import app.memix.core.domain.template.QuickFills
import app.memix.core.domain.speech.PlaceWordsUseCase
import app.memix.core.domain.speech.WriteCaptionsUseCase
import app.memix.core.domain.translate.TranslateCaptionsUseCase
import app.memix.core.domain.spot.FindHeadsUseCase
import app.memix.core.domain.steady.ReadShakeUseCase
import app.memix.core.domain.video.ExportJobState
import app.memix.core.domain.video.ExportSettings
import app.memix.core.domain.video.PreviewPlayback
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.video.PreviewStatus
import app.memix.core.domain.video.ReadClipFrameUseCase
import app.memix.core.domain.video.ReadFreezePictureUseCase
import app.memix.core.domain.video.ReadWaveformUseCase
import app.memix.core.domain.video.StartPreviewUseCase
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.model.project.ItemLook
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.RatioTerms
import app.memix.core.model.project.SpeedCatalog
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.pictureChangeAtEnd
import app.memix.core.model.project.pictureTakenFromStart
import app.memix.core.model.project.size
import app.memix.core.ui.MemixViewModel
import app.memix.core.ui.editor.SaveProblem
import app.memix.core.ui.panels.toUi
import app.memix.feature.mediaimport.ImportIntent
import app.memix.feature.mediaimport.ImportWording
import app.memix.feature.videoeditor.timeline.ItemName
import app.memix.feature.videoeditor.timeline.TimelineThumbnails
import app.memix.feature.videoeditor.timeline.TimelineWaveforms
import app.memix.feature.videoeditor.timeline.TrimRanges
import app.memix.feature.videoeditor.timeline.nameOf
import app.memix.feature.videoeditor.timeline.timelineUiOf
import app.memix.feature.videoeditor.timeline.trackOf
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The video editor (specs docs/ux/specs/P1-04-editor-and-preview.md, P1-05-timeline.md and
 * P1-06-clip-edits-and-audio.md): opens a draft, edits it through a [ProjectEditSession] (undo, redo, auto-save),
 * shows it in a live [PreviewSession] and on the timeline.
 *
 * Every edit pauses playback, commits one step and shows on the timeline at once; the preview catches up by itself
 * and keeps its last frame meanwhile (spec P1-06 → Preview after an edit). The edits themselves are the domain's
 * (TimelineEdits); this class picks the item, explains when a tool can't act, and announces what happened.
 *
 * The session's state, the preview's playback, the timeline's items and the selection are copied into the one
 * UiState; the preview's time is not (it changes every frame, see [EditorPreview]), and neither are the timeline's
 * scroll and zoom (the timeline keeps them). The sessions and the thumbnail reader close with this ViewModel: the
 * edit session saves on the way out (or deletes a draft left with no clips), the preview frees its decoders and the
 * thumbnails their open files. [decodeDispatcher] decodes thumbnail pictures off the main thread.
 *
 * Tool areas live in helpers that reach the editor through one [EditorHost]: meme sounds ([EditorSoundTools]), the
 * Volume panel ([VolumePanelControl]), Move ([MoveControl]), original audio ([OriginalAudioControl]) and captions
 * ([CaptionControl], measured with [captionRendering]), overlays ([OverlayControl]), the Canvas panel ([CanvasPanelControl]) and the Export sheet
 * ([ExportSheetControl]); Add media and Replace copy through [importMedia]
 * ([EditorMediaImport]).
 */
class VideoEditorViewModel(
    projectId: String,
    openVideoDraft: OpenVideoDraftUseCase,
    private val startEditSession: StartEditSessionUseCase,
    private val startPreview: StartPreviewUseCase,
    private val startThumbnails: StartThumbnailsUseCase,
    manageLooks: ManageLooksUseCase,
    private val readWaveform: ReadWaveformUseCase,
    readFreezePicture: ReadFreezePictureUseCase,
    readClipFrame: ReadClipFrameUseCase,
    private val sounds: EditorSounds,
    voiceover: EditorVoiceover,
    private val captionRendering: EditorCaptionRendering,
    private val export: EditorExport,
    cutOutUseCases: EditorCutOut,
    stickerUseCases: StickerSheetUseCases,
    importMedia: ImportMediaUseCase,
    private val updateDraftThumbnail: UpdateDraftThumbnailUseCase,
    private val videoMemeNote: VideoMemeNoteUseCase,
    private val decodeDispatcher: CoroutineDispatcher,
    private val debugEdit: EditorDebugEdit?,
    private val quickFills: QuickFills,
    findHeads: FindHeadsUseCase,
    readShake: ReadShakeUseCase,
    readEyes: ReadEyesUseCase,
    writeCaptions: WriteCaptionsUseCase,
    placeWords: PlaceWordsUseCase,
    translateCaptions: TranslateCaptionsUseCase,
    readAloudTools: EditorReadAloud,
    shortClipTools: EditorShortClips,
    hiddenTools: HiddenToolsUseCase,
) : MemixViewModel<VideoEditorUiState, VideoEditorIntent>(VideoEditorUiState(canMakeDebugEdit = debugEdit != null)) {

    private var editSession: ProjectEditSession? = null
    private var preview: PreviewSession? = null
    private var previewWatch: Job? = null
    private var shownProject: Project? = null
    private var saveFailure: AppError? = null
    private var bannerDismissed = false
    private val missingMediaNotice = MissingMediaNotice()
    private val skippedOverlayNotice = SkippedOverlayNotice()
    // A pick for an overlay that landed one; without it the pick's end sends focus back to the Overlay tool.
    private var overlayLanded = false

    /** Where the playhead was when the camera opened (L-64): its clip lands after the clip there. */
    private var cameraAtUs: Long? = null
    private var backgroundMissingShown = false
    // The background picture's file that couldn't be read, so a replaced picture isn't called missing.
    private var missingBackgroundPath: String? = null
    private var nextToastId = 0L
    private var nextLandingSerial = 0L
    // Runs from the first edit the preview hasn't shown yet; one second later the stage says it's updating.
    private var catchUpTimer: Job? = null
    // The trim being dragged: its video or photo clip as it was when the drag began, so each preview frame is a seek
    // in one composition. Null when nothing is dragged or the item has no picture (sounds, captions).
    private var trimmedClip: MediaClip? = null
    private var trimmedEdge = TrimEdge.START
    // Completes once the draft is open; a pick that comes back after Android restarted the app waits for it.
    private val draftOpened = CompletableDeferred<ProjectEditSession>()
    private val mediaImport = EditorMediaImport(importMedia, viewModelScope, projectId, MediaImportEditor())
    private var nextFocusSerial = 0L
    // Arrived from Make it a video meme: once the sounds sheet that opened itself closes, the one-time note may show (spec P2-10).
    private var noteWaitsForSheet = false
    private val host = Host()
    private val soundTools = EditorSoundTools(sounds, host)
    private val volumePanel = VolumePanelControl(host)
    private val audioEffects = AudioEffectsControl(host)
    private val cleanUp = CleanUpControl(host, sounds.readWaveform)
    private val move = MoveControl(host)
    private val originalAudio = OriginalAudioControl(host)
    private val voiceoverControl = VoiceoverControl(host, projectId, voiceover)
    private val captions = CaptionControl(host)
    private val overlays = OverlayControl(host)
    private val stickers = StickerControl(host)
    private val stickerSheet = StickerSheetControl(host, projectId, stickerUseCases)
    private val keyframes = KeyframeControl(host)
    private val beats = BeatControl(host, sounds.findBeats, decodeDispatcher)
    private val greenScreen = GreenScreenControl(host, startThumbnails, decodeDispatcher)
    private val cutOut = CutOutControl(host, cutOutUseCases)
    private val masks = MaskControl(host)
    private val looks = LookControl(host, manageLooks, startThumbnails, decodeDispatcher)
    private val effects = EffectControl(host, startThumbnails, decodeDispatcher)
    private val spots = SpotControl(host, startThumbnails, findHeads, decodeDispatcher)
    private val steady = SteadyControl(host, readShake)
    private val eyeContact = EyeContactControl(host, readEyes)
    private val transitions = TransitionControl(host, startThumbnails, decodeDispatcher)
    private val speed = SpeedControl(host)
    private val textAnimation = TextAnimationControl(host, captions, startThumbnails, decodeDispatcher)
    private val reverse = ReverseControl(host)
    private val freeze = FreezeControl(host, readFreezePicture)
    private val moments = MomentControl(host, sounds.prepareMoment, stickerUseCases.catalogFile, readFreezePicture, soundTools)
    private val talk = TalkControl(host, projectId, stickerUseCases, sounds.readWaveform, stickers, spots, soundTools, voiceoverControl)
    private val chat = ChatControl(host, sounds) { text, style, widthPx, heightPx, look -> captionRendering.measure(text, style, widthPx, heightPx, look) }
    private val autoCaptions = AutoCaptionControl(host, writeCaptions) { text, style, widthPx, heightPx, look -> captionRendering.measure(text, style, widthPx, heightPx, look) }
    private val translation = TranslateControl(host, translateCaptions) { text, style, widthPx, heightPx, look -> captionRendering.measure(text, style, widthPx, heightPx, look) }
    private val readAloud = ReadAloudControl(host, projectId, readAloudTools)
    private val wordTap = WordTapControl(host, placeWords) { text, style, widthPx, heightPx, look -> captionRendering.measure(text, style, widthPx, heightPx, look) }
    private val countdown = CountdownControl(host, { text, style, widthPx, heightPx, look -> captionRendering.measure(text, style, widthPx, heightPx, look) }, startThumbnails, decodeDispatcher) {
        requestPick(MediaPickRequest.Countdown)
    }
    private val copyLook = CopyLookControl(host)
    private val autoCut = AutoCutControl(host, sounds.findBeats, decodeDispatcher, soundTools) { requestPick(MediaPickRequest.AutoCut) }
    private val shortClips = ShortClipsControl(host, shortClipTools, startThumbnails, decodeDispatcher)
    private val clipFrame = ClipFrameControl(host, readClipFrame, decodeDispatcher)
    private val captionBlocks = CaptionBlockMeasure { text, style, widthPx, heightPx, look -> captionRendering.measure(text, style, widthPx, heightPx, look) }
    private val canvasPanel = CanvasPanelControl(host, captionBlocks)
    private val quickFill = QuickFillControl(host, captions, captionBlocks) { itemId -> requestPick(MediaPickRequest.Replace(itemId)) }
    private val exportSheet = ExportSheetControl(host, export)
    // The canvas size of the picture on screen, as the preview last reported it.
    private var shownCanvasSize: PixelSize? = null

    init {
        updateState { it.copy(mediaImport = mediaImport.ui, captionMeasure = EditorCaptionMeasure(captionRendering.measure), canReadAloud = readAloud.isOn) }
        // First, so a tap-along run still in progress logs its event before anything is torn down.
        addCloseable(AutoCloseable { beats.endRun() })
        addCloseable(AutoCloseable { preview?.close() })
        addCloseable(AutoCloseable { voiceoverControl.release() })
        addCloseable(AutoCloseable { readAloud.release() })
        addCloseable(AutoCloseable { exportSheet.release() })
        addCloseable(greenScreen)
        addCloseable(cutOut)
        addCloseable(looks)
        addCloseable(effects)
        addCloseable(transitions)
        addCloseable(textAnimation)
        viewModelScope.launch { state.map { it.lookPanel == null }.distinctUntilChanged().collect { gone -> if (gone) looks.release() } }
        // However the Remove background panel closes (Done, back, a selection that moved), the stage shows the whole composition again.
        viewModelScope.launch { state.map { it.cutOutPanel == null }.distinctUntilChanged().collect { gone -> if (gone) preview?.showOnlyClip(null) } }
        // Auto reframe shows the whole picture while its panel is open (L-51); however that closes, the stage shows the draft as it is again.
        viewModelScope.launch { state.map { it.spotPanel?.reframes == true }.distinctUntilChanged().collect { shown -> if (!shown) currentProject()?.takeUnless { it.hasNoClips() }?.let { preview?.update(it) } } }
        // The selected main clip is built movable, so its first drag on the stage is drawn live (P4-16).
        viewModelScope.launch { state.map { it.selectedMainClipId() }.distinctUntilChanged().collect { preview?.armClipFraming(it) } }
        viewModelScope.launch { manageLooks.observe().collect { saved -> updateState { it.copy(importedLooks = saved.toImmutableList()) } } }
        viewModelScope.launch { loadStarterSounds() }
        viewModelScope.launch { export.export.state.collect(::showExportEnded) }
        viewModelScope.launch { export.watermark.state.collect { row -> updateState { it.copy(watermarkAd = row) } } }
        viewModelScope.launch {
            // Before the draft shows, so no tool comes or goes while someone edits.
            val hidden = hiddenTools().toImmutableSet()
            updateState { it.copy(hiddenTools = hidden) }
            when (val opened = openVideoDraft(projectId)) {
                is Outcome.Success -> startEditing(opened.value)
                // A damaged draft, one from a newer app, or one deleted meanwhile (P1-12's "Open draft" toast): the app
                // shows "This draft can't be opened" (spec P1-14 → States). The repository has logged why.
                is Outcome.Failure -> updateState { it.copy(isClosing = true, couldntOpen = true) }
            }
        }
    }

    override fun onIntent(intent: VideoEditorIntent) {
        // While a take records, what would change the project explains instead of acting (spec P3-08 → What recording does).
        if (voiceoverControl.isRecording && intent.waitsForStop()) return showToast(ToastMessage.Explain(Explanation.VOICEOVER_STOP_FIRST))
        if (intent.switchableTool?.let { it in state.value.hiddenTools } == true) return
        when (intent) {
            VideoEditorIntent.PlayPause -> togglePlayback()
            // Undo and Redo wait while a finger is down on the stage's mask (spec P4-03b → Gestures).
            VideoEditorIntent.Undo -> if (!masks.fingerDown) undo()
            VideoEditorIntent.Redo -> if (!masks.fingerDown) redo()
            VideoEditorIntent.Close -> requestClose()
            VideoEditorIntent.LeaveAnyway -> updateState { it.copy(unsavedSheetOpen = false, isClosing = true) }
            VideoEditorIntent.StayInEditor -> updateState { it.copy(unsavedSheetOpen = false) }
            VideoEditorIntent.DismissSaveBanner -> dismissSaveBanner()
            VideoEditorIntent.FreeUpSpaceUnavailable -> {
                updateState { it.copy(canFreeUpSpace = false) }
                mediaImport.onIntent(ImportIntent.FreeUpSpaceUnavailable)
            }
            VideoEditorIntent.RetryPreview -> retryPreview()
            is VideoEditorIntent.ToastTimedOut -> updateState { if (it.toast?.id == intent.id) it.copy(toast = null) else it }
            VideoEditorIntent.AppStarted -> {
                voiceoverControl.appStarted()
                retryFailedSave()
                exportSheet.recheckSpace()
            }
            VideoEditorIntent.AppStopped -> goToBackground()
            VideoEditorIntent.DebugEdit -> makeDebugEdit()
            VideoEditorIntent.TimelineTouched -> preview?.pause()
            VideoEditorIntent.ScrubStarted -> startScrubbing()
            is VideoEditorIntent.ScrubTo -> preview?.seekTo(intent.positionUs)
            is VideoEditorIntent.ScrubEnded -> endScrubbing(intent.positionUs)
            is VideoEditorIntent.SeekTo -> seekTo(intent.positionUs)
            is VideoEditorIntent.SelectItem -> selectItem(intent.itemId)
            VideoEditorIntent.ClearSelection -> {
                overlays.cancelHeldArrow()
                stickers.cancelHeldArrow()
                clipFrame.cancelHeldArrow()
                updateState { it.withSelection(null, null) }
            }
            VideoEditorIntent.Back -> goBack()
            is VideoEditorIntent.OpenToolGroup -> {
                updateState { it.copy(toolGroup = intent.group) }
                returnFocusTo(intent.group.firstTool)
            }
            VideoEditorIntent.CloseToolGroup -> closeToolGroup()
            VideoEditorIntent.ToggleFullPreview -> updateState { it.copy(fullPreview = !it.fullPreview) }
            VideoEditorIntent.EditTool -> selectClipUnderPlayhead()
            VideoEditorIntent.SplitSelected -> splitSelected()
            VideoEditorIntent.DeleteSelected -> deleteSelected()
            VideoEditorIntent.DuplicateSelected -> duplicateSelected()
            is VideoEditorIntent.MoveSelectedClip -> moveSelectedClip(intent.steps)
            is VideoEditorIntent.TrimStarted -> startTrim(intent.itemId, intent.edge)
            is VideoEditorIntent.TrimMoved -> showTrimFrame(intent.edgeUs)
            is VideoEditorIntent.TrimEnded -> endTrim(intent.itemId, intent.edge, intent.edgeUs, intent.playheadUs)
            is VideoEditorIntent.TrimCancelled -> cancelTrim(intent.playheadUs)
            is VideoEditorIntent.TrimTo -> trimTo(intent.itemId, intent.edge, intent.edgeUs)
            VideoEditorIntent.StartReorderSelected -> state.value.selectedItemId?.let { startReorder(it, byDrag = false) }
            is VideoEditorIntent.StartReorder -> startReorder(intent.itemId, intent.byDrag)
            is VideoEditorIntent.ReorderMoveTo -> moveInReorder(intent.index)
            is VideoEditorIntent.ReorderStep -> stepInReorder(intent.steps)
            VideoEditorIntent.ReorderDone -> finishReorder()
            VideoEditorIntent.MemeSoundsTool -> soundTools.openSheet(FocusTarget.MEME_SOUNDS_TOOL)
            VideoEditorIntent.AddMemeSoundRow -> {
                // Two taps to any sound, even with a clip selected (spec P1-05 → Add a meme sound).
                updateState { it.withSelection(null, null) }
                soundTools.openSheet(FocusTarget.ADD_SOUND_PILL)
            }
            VideoEditorIntent.ArrivedFromPhoto -> {
                noteWaitsForSheet = true
                soundTools.openSheet(FocusTarget.MEME_SOUNDS_TOOL)
            }
            VideoEditorIntent.ArrivedFromTemplate -> showToast(ToastMessage.Explain(Explanation.TEMPLATE_HINT))
            VideoEditorIntent.ArrivedWithSound -> soundTools.showStartingSound()
            VideoEditorIntent.ArrivedWithoutSound -> showToast(ToastMessage.Explain(Explanation.SOUND_MISSING))
            VideoEditorIntent.CloseSoundsSheet -> {
                soundTools.dismissSheet()
                showVideoMemeNoteOnce()
            }
            VideoEditorIntent.DismissVideoMemeNote -> {
                updateState { it.copy(videoMemeNote = false) }
                viewModelScope.launch { videoMemeNote.dismissed() }
            }
            VideoEditorIntent.SoundUnplayable -> showToast(ToastMessage.Explain(Explanation.SOUND_UNREADABLE))
            VideoEditorIntent.ToggleSoundZoom -> soundTools.toggleZoom()
            is VideoEditorIntent.AddSound -> {
                soundTools.add(intent.sound)
                showVideoMemeNoteOnce()
            }
            VideoEditorIntent.KeyframesTool -> keyframes.open()
            VideoEditorIntent.CloseKeyframeBar -> keyframes.close()
            VideoEditorIntent.KeyframePrevious -> keyframes.previous()
            VideoEditorIntent.KeyframeNext -> keyframes.next()
            VideoEditorIntent.KeyframeToggle -> keyframes.toggle()
            VideoEditorIntent.KeyframeEasingTool -> keyframes.openEasing()
            VideoEditorIntent.CloseEasingPanel -> keyframes.closeEasing()
            is VideoEditorIntent.KeyframeEasingChosen -> keyframes.chooseEasing(intent.easing)
            VideoEditorIntent.KeyframeMoveHere -> keyframes.moveHere()
            VideoEditorIntent.KeyframeClear -> keyframes.clear()
            is VideoEditorIntent.KeyframeSelected -> keyframes.select(intent.timeUs)
            is VideoEditorIntent.KeyframeMoved -> keyframes.moved(intent.fromUs, intent.toUs)
            is VideoEditorIntent.KeyframeRemoveAt -> keyframes.removeAt(intent.timeUs)
            is VideoEditorIntent.KeyframeEasingAt -> keyframes.openEasingAt(intent.timeUs)
            VideoEditorIntent.VolumeTool -> volumePanel.open()
            is VideoEditorIntent.VolumeChanged -> volumePanel.change(intent.volume)
            VideoEditorIntent.VolumeReleased -> volumePanel.commit()
            VideoEditorIntent.CloseVolumePanel -> volumePanel.close()
            VideoEditorIntent.CleanUpTool -> cleanUp.open()
            VideoEditorIntent.CloseCleanUp -> cleanUp.close()
            is VideoEditorIntent.CleanUpChanged -> cleanUp.change(intent.part, intent.value)
            is VideoEditorIntent.CleanUpReleased -> cleanUp.release(intent.part)
            is VideoEditorIntent.KeepSound -> cleanUp.keep(intent.kept)
            VideoEditorIntent.CleanUpEveryPart -> cleanUp.useOnEveryPart()
            VideoEditorIntent.AudioEffectsTool -> audioEffects.open()
            VideoEditorIntent.CloseAudioEffects -> audioEffects.close()
            is VideoEditorIntent.AudioEffectsTabSelected -> audioEffects.selectTab(intent.tab)
            is VideoEditorIntent.AudioEffectChanged -> audioEffects.change(intent.part, intent.value)
            is VideoEditorIntent.AudioEffectReleased -> audioEffects.release(intent.part)
            is VideoEditorIntent.AudioVoiceSelected -> audioEffects.selectVoice(intent.preset)
            is VideoEditorIntent.AudioEchoLengthSelected -> audioEffects.selectEchoLength(intent.length)
            VideoEditorIntent.ResetAudioEffects -> audioEffects.reset()
            VideoEditorIntent.VoiceoverTool -> voiceoverControl.open()
            is VideoEditorIntent.VoiceoverRecord -> voiceoverControl.record(intent.microphoneGranted)
            VideoEditorIntent.VoiceoverStop -> voiceoverControl.stop()
            VideoEditorIntent.CloseVoiceoverPanel -> voiceoverControl.close()
            is VideoEditorIntent.MicrophoneAnswered -> voiceoverControl.microphoneAnswered(intent.granted)
            is VideoEditorIntent.MicrophoneChecked -> voiceoverControl.microphoneChecked(intent.granted)
            VideoEditorIntent.MoveHereSelected -> move.moveSelectedToPlayhead()
            is VideoEditorIntent.MoveStarted -> move.start(intent.itemId)
            is VideoEditorIntent.MoveEnded -> move.end(intent.itemId, intent.startUs, intent.lane)
            VideoEditorIntent.MoveCancelled -> Unit
            // The tool adds after the clip under the playhead; the tile at the end appends (spec P1-06 → Add media).
            VideoEditorIntent.AddMediaTool -> requestPick(MediaPickRequest.Add(MediaPlace.AfterClipAt(currentPositionUs())))
            VideoEditorIntent.CameraTool -> openCamera()
            VideoEditorIntent.CameraOpened -> updateState { it.copy(openCamera = false) }
            is VideoEditorIntent.CameraClip -> landCameraClip(intent.location)
            VideoEditorIntent.AddMediaTile -> requestPick(MediaPickRequest.Add(MediaPlace.End))
            VideoEditorIntent.ReplaceSelected -> state.value.selectedItemId?.let { if (stickers.selectedSticker() != null) stickerSheet.open(replacing = it) else requestPick(MediaPickRequest.Replace(it)) }
            VideoEditorIntent.PickerOpened -> updateState { it.copy(mediaPicker = null) }
            VideoEditorIntent.PickerUnavailable -> pickerUnavailable()
            is VideoEditorIntent.MediaPicked -> onMediaPicked(intent.request, intent.items)
            is VideoEditorIntent.Import -> mediaImport.onIntent(intent.intent)
            VideoEditorIntent.PickAgain -> pickAgain()
            VideoEditorIntent.ToggleOriginalAudio -> originalAudio.toggleMute()
            is VideoEditorIntent.DetachAudioSelected -> originalAudio.detachSelected(intent.fileMissing)
            VideoEditorIntent.TextTool -> captions.startNew()
            VideoEditorIntent.QuickCaptionTool -> captions.startQuick()
            VideoEditorIntent.BeatsTool -> beats.open()
            VideoEditorIntent.CloseBeatBar -> beats.close()
            VideoEditorIntent.BeatTap, VideoEditorIntent.BeatAddHere -> beats.tap()
            VideoEditorIntent.BeatPrevious -> beats.previous()
            VideoEditorIntent.BeatNext -> beats.next()
            VideoEditorIntent.BeatRemove -> beats.remove()
            VideoEditorIntent.BeatClear -> beats.clearAll()
            VideoEditorIntent.BeatFind -> beats.find()
            VideoEditorIntent.BeatFewer -> beats.fewer()
            is VideoEditorIntent.BeatSelect -> beats.select(intent.timeUs)
            VideoEditorIntent.TextEntryNext -> captions.advanceSlot()?.let(quickFill::typeAfter) ?: captions.advanceQuick()
            is VideoEditorIntent.Quick -> quickFill.onIntent(intent.intent)
            VideoEditorIntent.EditTextSelected -> captions.editSelected()
            is VideoEditorIntent.TextEntryChanged -> captions.changeEntry(intent.text)
            VideoEditorIntent.TextEntryDone -> captions.commitEntry()
            is VideoEditorIntent.OpenTextPanel -> captions.openPanel(intent.panel)
            VideoEditorIntent.CloseTextPanel -> captions.closePanel()
            is VideoEditorIntent.SetCaptionFont -> captions.setFont(intent.fontId)
            is VideoEditorIntent.SetCaptionColor -> captions.setColor(intent.argb)
            is VideoEditorIntent.SetCaptionOutline -> captions.setOutline(intent.argb)
            is VideoEditorIntent.SetCaptionShadow -> captions.setShadow(intent.shadow)
            is VideoEditorIntent.SetCaptionBox -> captions.setBox(intent.box)
            is VideoEditorIntent.SetCaptionAlign -> captions.setAlign(intent.align)
            is VideoEditorIntent.CaptionSliderMoved -> captions.slide(intent.slider, intent.value)
            is VideoEditorIntent.CaptionSliderReleased -> captions.slideEnd(intent.slider, intent.value)
            // One Position panel for captions and overlays: the selection says whose.
            is VideoEditorIntent.PositionStepped -> when {
                overlays.selectedOverlay() != null -> overlays.step(intent.step, intent.repeats)
                stickers.selectedSticker() != null -> stickers.step(intent.step, intent.repeats)
                state.value.clipPosition != null -> clipFrame.step(intent.step, intent.repeats)
                else -> captions.step(intent.step, intent.repeats)
            }
            is VideoEditorIntent.PositionStepHeld -> when {
                overlays.selectedOverlay() != null -> overlays.stepHeld(intent.step, intent.repeats)
                stickers.selectedSticker() != null -> stickers.stepHeld(intent.step, intent.repeats)
                state.value.clipPosition != null -> clipFrame.stepHeld(intent.step, intent.repeats)
                else -> captions.stepHeld(intent.step, intent.repeats)
            }
            is VideoEditorIntent.CaptionTapped -> captions.tap(intent.itemId)
            is VideoEditorIntent.CaptionGestureStarted -> captions.startGesture(intent.itemId)
            is VideoEditorIntent.CaptionGestureEnded -> captions.endGesture(intent.itemId, intent.transform)
            VideoEditorIntent.StageGestureCancelled -> {
                captions.cancelGesture()
                stickers.cancelGesture()
                overlays.cancelGesture()
                clipFrame.cancelGesture()
            }
            VideoEditorIntent.CropTool -> clipFrame.openCrop()
            is VideoEditorIntent.CropDone -> clipFrame.cropDone(intent.edit)
            VideoEditorIntent.CropClosed -> clipFrame.cropClosed()
            VideoEditorIntent.FillFitTool -> clipFrame.toggleFit()
            VideoEditorIntent.ClipPositionTool -> clipFrame.openPosition()
            VideoEditorIntent.CloseClipPosition -> clipFrame.closePosition()
            VideoEditorIntent.ClipPositionReset -> clipFrame.reset()
            VideoEditorIntent.ClipTapped -> togglePlayback()
            is VideoEditorIntent.ClipGestureStarted -> clipFrame.startGesture(intent.itemId)
            is VideoEditorIntent.ClipGestureMoved -> clipFrame.gestureMoved(intent.itemId, intent.transform)
            is VideoEditorIntent.ClipGestureEnded -> clipFrame.endGesture(intent.itemId, intent.transform)
            VideoEditorIntent.AddOverlayTool -> requestPick(MediaPickRequest.Overlay(currentPositionUs()))
            VideoEditorIntent.ReactTool -> requestPick(MediaPickRequest.Reaction(currentPositionUs()))
            is VideoEditorIntent.BlendPicked -> overlays.blend(intent.blend)
            is VideoEditorIntent.ReactLayoutPicked -> overlays.layout(intent.layout, intent.isWhole)
            VideoEditorIntent.TalkTool -> talk.start()
            VideoEditorIntent.ChatTool -> chat.open()
            VideoEditorIntent.CloseChatSheet -> chat.close()
            is VideoEditorIntent.ChatTyped -> chat.typed(intent.id, intent.lines)
            VideoEditorIntent.ChatMessageAdded -> chat.addMessage()
            is VideoEditorIntent.ChatSideSwapped -> chat.swapSide(intent.id)
            is VideoEditorIntent.ChatPopsChanged -> chat.setPops(intent.on)
            VideoEditorIntent.MakeChat -> chat.make()
            VideoEditorIntent.AutoCutTool -> autoCut.start()
            VideoEditorIntent.CloseAutoCut -> autoCut.close()
            is VideoEditorIntent.ChooseAutoCut -> autoCut.choose(intent.how)
            VideoEditorIntent.ShortClipsTool -> shortClips.open()
            VideoEditorIntent.CloseShortClips -> shortClips.close()
            is VideoEditorIntent.SetShortClipLength -> shortClips.setLength(intent.length)
            is VideoEditorIntent.PlayShortClip -> shortClips.play(intent.index)
            is VideoEditorIntent.TickShortClip -> shortClips.tick(intent.index)
            VideoEditorIntent.MakeShortClips -> shortClips.make()
            VideoEditorIntent.CountdownTool -> countdown.start()
            VideoEditorIntent.CloseCountdownSheet -> countdown.close()
            is VideoEditorIntent.MakeCountdown -> countdown.make(intent.title, intent.names)
            VideoEditorIntent.CopyLookTool -> copyLook.open()
            VideoEditorIntent.CloseCopyLook -> copyLook.close()
            is VideoEditorIntent.CopyLook -> copyLook.copy(intent.parts)
            VideoEditorIntent.TranslateTool -> translation.open()
            is VideoEditorIntent.TranslateFrom -> translation.pickFrom(intent.tag)
            is VideoEditorIntent.TranslateTo -> translation.pickTo(intent.tag)
            is VideoEditorIntent.TranslateUnder -> translation.pickPlace(intent.isUnder)
            VideoEditorIntent.Translate -> translation.start()
            VideoEditorIntent.CloseTranslate -> translation.close()
            VideoEditorIntent.RemoveTranslations -> translation.remove()
            VideoEditorIntent.ReadAloudTool -> readAloud.open()
            is VideoEditorIntent.ReadAloudLanguage -> readAloud.pickLanguage(intent.tag)
            is VideoEditorIntent.ReadAloudVoice -> readAloud.pickVoice(intent.id)
            is VideoEditorIntent.ReadAloudAll -> readAloud.pickAll(intent.isAll)
            VideoEditorIntent.ReadAloud -> readAloud.start()
            VideoEditorIntent.CloseReadAloud -> readAloud.close()
            VideoEditorIntent.AutoCaptionsTool -> autoCaptions.open()
            is VideoEditorIntent.CaptionLanguage -> autoCaptions.pickLanguage(intent.tag)
            is VideoEditorIntent.CaptionPlace -> autoCaptions.pickPlace(intent.place)
            is VideoEditorIntent.CaptionLines -> autoCaptions.pickLines(intent.inLines)
            VideoEditorIntent.WriteCaptions -> autoCaptions.write()
            VideoEditorIntent.CaptionsRefused -> autoCaptions.refused()
            VideoEditorIntent.CloseAutoCaptions -> autoCaptions.close()
            VideoEditorIntent.RemoveAutoCaptions -> autoCaptions.remove()
            VideoEditorIntent.TapWordsInstead -> {
                autoCaptions.close()
                wordTap.open()
            }
            VideoEditorIntent.WordsTool -> wordTap.open()
            is VideoEditorIntent.CloseWordsSheet -> wordTap.closeSheet(intent.text)
            is VideoEditorIntent.RemoveTappedWords -> wordTap.removeTapped(intent.text)
            is VideoEditorIntent.StartWordTap -> wordTap.start(intent.text)
            is VideoEditorIntent.WordsPlace -> wordTap.pickPlace(intent.place)
            is VideoEditorIntent.WordsInLines -> wordTap.pickLines(intent.inLines)
            is VideoEditorIntent.PlaceWords -> wordTap.place(intent.text)
            VideoEditorIntent.WordTap -> wordTap.tap()
            VideoEditorIntent.WordTapBack -> wordTap.back()
            VideoEditorIntent.FinishWordTap -> wordTap.finish()
            VideoEditorIntent.CancelWordTap -> wordTap.cancel()
            is VideoEditorIntent.TalkMouthPicked -> talk.pickMouth(intent.mouthId)
            VideoEditorIntent.TalkRecord -> talk.record()
            VideoEditorIntent.TalkSounds -> talk.openSounds()
            is VideoEditorIntent.TalkSoundPicked -> talk.pickSound(intent.soundId)
            is VideoEditorIntent.OverlayTapped -> tapOverlay(intent.itemId)
            is VideoEditorIntent.OverlayGestureStarted -> overlays.startGesture(intent.itemId)
            is VideoEditorIntent.OverlayGestureEnded -> overlays.endGesture(intent.itemId, intent.transform)
            VideoEditorIntent.CutOutTool -> cutOut.open()
            VideoEditorIntent.CutOutMainTool -> cutOut.openFromMainBar()
            VideoEditorIntent.CloseCutOut -> cutOut.closePanel()
            VideoEditorIntent.RemoveCutOut -> cutOut.removeCutOut()
            is VideoEditorIntent.CutOutViewSelected -> cutOut.selectView(intent.view)
            VideoEditorIntent.CutOutRetry -> cutOut.retry()
            VideoEditorIntent.BodyTool -> cutOut.openBody()
            is VideoEditorIntent.BodyPicked -> cutOut.pickBody(intent.effect)
            is VideoEditorIntent.BodyStrengthMoved -> cutOut.moveBodyStrength(intent.value)
            VideoEditorIntent.BodyStrengthReleased -> cutOut.releaseBodyStrength()
            VideoEditorIntent.CutOutCancel -> cutOut.cancel()
            is VideoEditorIntent.CutOutTabSelected -> cutOut.selectTab(intent.tab)
            is VideoEditorIntent.CutOutEdgeMoved -> cutOut.moveEdge(intent.edge, intent.value)
            is VideoEditorIntent.CutOutEdgeReleased -> cutOut.releaseEdge(intent.edge)
            is VideoEditorIntent.CutOutBrushMode -> cutOut.setBrushMode(intent.erasing)
            is VideoEditorIntent.CutOutBrushSize -> cutOut.setBrushSize(intent.index)
            is VideoEditorIntent.CutOutPath -> cutOut.addPath(intent.xs, intent.ys, intent.count)
            VideoEditorIntent.GreenScreenTool -> greenScreen.open()
            VideoEditorIntent.CloseGreenScreen -> greenScreen.closePanel()
            VideoEditorIntent.GreenScreenOff -> greenScreen.turnOff()
            is VideoEditorIntent.GreenScreenColor -> greenScreen.setColor(intent.argb)
            is VideoEditorIntent.GreenScreenStrengthChanged -> greenScreen.strengthChanged(intent.strength)
            is VideoEditorIntent.GreenScreenSoftnessChanged -> greenScreen.softnessChanged(intent.softness)
            VideoEditorIntent.GreenScreenReleased -> greenScreen.released()
            VideoEditorIntent.GreenScreenPickToggled -> greenScreen.togglePick()
            is VideoEditorIntent.GreenScreenPickReleased -> greenScreen.pickReleased(intent.canvasFx, intent.canvasFy)
            VideoEditorIntent.SpeedTool -> speed.open()
            VideoEditorIntent.ReverseTool -> reverse.toggle()
            VideoEditorIntent.FreezeFrameTool -> freeze.freeze()
            VideoEditorIntent.SpeedMainTool -> speed.openFromMainBar()
            VideoEditorIntent.CloseSpeed -> speed.closePanel()
            is VideoEditorIntent.SpeedTilePicked -> speed.pickTile(intent.speed)
            is VideoEditorIntent.SpeedChanged -> speed.changed(intent.speed)
            VideoEditorIntent.SpeedReleased -> speed.released()
            is VideoEditorIntent.SpeedSoundSelected -> speed.selectSound(intent.keep)
            is VideoEditorIntent.SmoothSlowSelected -> speed.selectSmooth(intent.smooth)
            VideoEditorIntent.ResetSpeed -> speed.reset()
            is VideoEditorIntent.SpeedTabSelected -> speed.selectTab(intent.tab)
            is VideoEditorIntent.SpeedPresetPicked -> speed.pickPreset(intent.preset)
            is VideoEditorIntent.SpeedCurveChanged -> speed.editCurve(intent.action)
            VideoEditorIntent.LooksTool -> textAnimation.openLooks()
            VideoEditorIntent.CloseLooksSheet -> textAnimation.closeLooks()
            is VideoEditorIntent.LookPicked -> textAnimation.pickLook(intent.lookId)
            VideoEditorIntent.AnimateTool -> textAnimation.openAnimate()
            VideoEditorIntent.CloseAnimatePanel -> textAnimation.closeAnimate()
            is VideoEditorIntent.AnimateTabSelected -> textAnimation.selectTab(intent.kind)
            is VideoEditorIntent.AnimationPicked -> textAnimation.pick(intent.kind, intent.id)
            is VideoEditorIntent.AnimationLengthChanged -> textAnimation.lengthChanged(intent.kind, intent.durationUs)
            is VideoEditorIntent.AnimationLengthReleased -> textAnimation.lengthReleased(intent.kind)
            is VideoEditorIntent.AnimationSpeedPicked -> textAnimation.speedPicked(intent.cycleUs)
            VideoEditorIntent.ClearAnimations -> textAnimation.clear()
            VideoEditorIntent.TransitionTool -> transitions.open()
            VideoEditorIntent.CloseTransition -> transitions.closePanel()
            is VideoEditorIntent.TransitionPicked -> transitions.pick(intent.id)
            is VideoEditorIntent.TransitionDurationChanged -> transitions.durationChanged(intent.durationUs)
            VideoEditorIntent.TransitionDurationReleased -> transitions.durationReleased()
            VideoEditorIntent.MomentsTool -> moments.open()
            VideoEditorIntent.CloseMomentsSheet -> moments.close()
            is VideoEditorIntent.MomentPicked -> moments.pick(intent.momentId)
            VideoEditorIntent.EffectsTool -> effects.openSheet()
            VideoEditorIntent.CloseEffectsSheet -> effects.closeSheet()
            is VideoEditorIntent.EffectsTabSelected -> effects.selectTab(intent.tab)
            is VideoEditorIntent.EffectPicked -> effects.pick(intent.effectId)
            VideoEditorIntent.ChangeEffectTool -> effects.openChange()
            VideoEditorIntent.IntensityTool -> effects.openPanel()
            VideoEditorIntent.CloseIntensity -> effects.closePanel()
            is VideoEditorIntent.EffectIntensityChanged -> effects.intensityChanged(intent.intensity)
            VideoEditorIntent.EffectIntensityReleased -> effects.intensityReleased()
            VideoEditorIntent.SpotTool -> spots.open()
            VideoEditorIntent.ReframeTool -> spots.openReframe()
            VideoEditorIntent.SteadyTool -> steady.open()
            is VideoEditorIntent.ChooseSteady -> steady.choose(intent.level)
            VideoEditorIntent.CloseSteady -> steady.close()
            VideoEditorIntent.EyeContactTool -> eyeContact.open()
            is VideoEditorIntent.TurnEyeContact -> eyeContact.turn(intent.isOn)
            is VideoEditorIntent.EyeContactMoved -> eyeContact.move(intent.side, intent.value)
            is VideoEditorIntent.EyeContactReleased -> eyeContact.release(intent.side)
            VideoEditorIntent.CloseEyeContact -> eyeContact.close()
            VideoEditorIntent.SpotDone -> spots.done()
            VideoEditorIntent.SpotWholePicture -> spots.useWholePicture()
            VideoEditorIntent.CloseSpot -> spots.cancel()
            is VideoEditorIntent.SpotMoved -> spots.moved(intent.spot)
            VideoEditorIntent.SpotNextFace -> spots.nextHead()
            VideoEditorIntent.CensorTool -> spots.openCensor()
            is VideoEditorIntent.ChooseCensor -> spots.chooseCensor(intent.id)
            is VideoEditorIntent.SetCensorMode -> spots.setCensorMode(intent.mode)
            VideoEditorIntent.KeepCensorStill -> spots.keepCensorStill()
            VideoEditorIntent.DeleteCensor -> spots.deleteCensor()
            is VideoEditorIntent.SpotStepped -> spots.step(intent.step, intent.repeats, intent.isHeld)
            VideoEditorIntent.FiltersAllTool -> looks.openForAllClips()
            VideoEditorIntent.FiltersTool -> looks.openForSelected()
            VideoEditorIntent.CloseLook -> looks.closePanel()
            is VideoEditorIntent.LookTabSelected -> looks.selectTab(intent.tab)
            is VideoEditorIntent.LookFilterPicked -> looks.pickFilter(intent.id)
            is VideoEditorIntent.LookIntensityChanged -> looks.intensityChanged(intent.intensity)
            VideoEditorIntent.LookIntensityReleased -> looks.intensityReleased()
            is VideoEditorIntent.LookAdjustChanged -> looks.adjustChanged(intent.adjust)
            VideoEditorIntent.LookAdjustReleased -> looks.adjustReleased()
            is VideoEditorIntent.LookAuto -> looks.autoAdjusted(intent.adjust)
            is VideoEditorIntent.LookCompare -> looks.compare(intent.before)
            is VideoEditorIntent.LookFilePicked -> looks.importLook(intent.origin)
            is VideoEditorIntent.LookRemoved -> looks.removeLook(intent.id)
            VideoEditorIntent.LookReset -> looks.reset()
            VideoEditorIntent.MaskTool -> masks.open()
            VideoEditorIntent.CloseMask -> masks.close()
            is VideoEditorIntent.MaskTabSelected -> masks.selectTab(intent.tab)
            is VideoEditorIntent.MaskShapePicked -> masks.pickShape(intent.shape)
            is VideoEditorIntent.MaskSoftnessChanged -> masks.softnessChanged(intent.softness)
            is VideoEditorIntent.MaskCornersChanged -> masks.cornersChanged(intent.roundness)
            VideoEditorIntent.MaskSliderReleased -> masks.sliderReleased()
            is VideoEditorIntent.MaskInvertChanged -> masks.invertChanged(intent.invert)
            is VideoEditorIntent.MaskStepped -> masks.step(intent.step, intent.repeats)
            is VideoEditorIntent.MaskStepHeld -> masks.stepHeld(intent.step, intent.repeats)
            VideoEditorIntent.MaskGestureStarted -> masks.gestureStarted()
            is VideoEditorIntent.MaskGestureMoved -> masks.gestureMoved(intent.mask)
            is VideoEditorIntent.MaskGestureEnded -> masks.gestureEnded(intent.mask)
            // One Position, Opacity and Done for overlays and stickers: the selection says whose.
            is VideoEditorIntent.OpenOverlayPanel -> when {
                intent.panel == OverlayPanel.TALK -> talk.openPanel()
                stickers.selectedSticker() != null -> stickers.openPanel(intent.panel)
                else -> overlays.openPanel(intent.panel)
            }
            VideoEditorIntent.CloseOverlayPanel -> if (stickers.selectedSticker() != null) stickers.closePanel() else overlays.closePanel()
            is VideoEditorIntent.OverlayOpacityChanged -> if (stickers.selectedSticker() != null) stickers.opacityChanged(intent.opacity) else overlays.opacityChanged(intent.opacity)
            VideoEditorIntent.OverlayOpacityReleased -> if (stickers.selectedSticker() != null) stickers.opacityReleased() else overlays.opacityReleased()
            VideoEditorIntent.StickersTool -> stickerSheet.open(replacing = null)
            is VideoEditorIntent.StickerSheet -> stickerSheet.onAction(intent.action)
            is VideoEditorIntent.StickerTapped -> tapSticker(intent.itemId)
            is VideoEditorIntent.StickerGestureStarted -> stickers.startGesture(intent.itemId)
            is VideoEditorIntent.StickerGestureEnded -> stickers.endGesture(intent.itemId, intent.transform)
            is VideoEditorIntent.OverlayOrder -> overlays.order(intent.forward)
            // Inert while typing (spec P2-03 → Typing; before P2-03 typing committed first and the panel opened).
            VideoEditorIntent.RatioPill -> if (state.value.textEntry == null) canvasPanel.togglePanel()
            VideoEditorIntent.CloseCanvasPanel -> canvasPanel.close()
            is VideoEditorIntent.SetCanvasRatio -> canvasPanel.setRatio(intent.ratio)
            is VideoEditorIntent.CanvasStepped -> canvasPanel.step(intent.step, intent.repeats)
            is VideoEditorIntent.CanvasStepHeld -> canvasPanel.stepHeld(intent.step, intent.repeats)
            is VideoEditorIntent.SetClipsFit -> canvasPanel.setFit(intent.fit)
            is VideoEditorIntent.SetCanvasBackground -> canvasPanel.setBackground(intent.argb)
            VideoEditorIntent.PickBackgroundImage -> requestPick(MediaPickRequest.Background)
            VideoEditorIntent.RemoveBackgroundImage -> canvasPanel.removeBackgroundImage()
            is VideoEditorIntent.BackgroundImageUnreadable -> showUnreadableBackground(intent.path)
            VideoEditorIntent.ExportTool -> viewModelScope.launch {
                // A background removal still working, or whose cache was lost, holds the export back: it explains instead of opening the sheet (spec P4-13 → Export while working).
                if (cutOut.mustWaitBeforeExport()) return@launch showToast(ToastMessage.Explain(Explanation.EXPORT_CUTOUT_BUSY))
                // Typing commits first, so the export has the words (spec P1-12 → Export from other editor states).
                captions.commitEntry()
                exportSheet.open()
            }
            VideoEditorIntent.CloseExportSheet -> exportSheet.close()
            is VideoEditorIntent.ExportPresetTapped -> exportSheet.tapPreset(intent.custom)
            is VideoEditorIntent.ExportResolutionTapped -> exportSheet.tapResolution(intent.index)
            is VideoEditorIntent.ExportFrameRateTapped -> exportSheet.tapFrameRate(intent.index)
            VideoEditorIntent.ExportVideo -> exportSheet.exportVideo()
            VideoEditorIntent.RemoveWatermark -> exportSheet.removeWatermark()
            VideoEditorIntent.ExportScreenOpened -> updateState { it.copy(openExportScreen = false) }
        }
    }

    private fun startEditing(project: Project) {
        val session = startEditSession(project)
        addCloseable(session)
        // The drafts list's thumbnail follows the first clip; it's checked as the editor goes, after the last save starts.
        addCloseable(AutoCloseable { currentProject()?.takeUnless { it.hasNoClips() }?.let { updateDraftThumbnail(it) } })
        editSession = session
        draftOpened.complete(session)
        quickFill.open(quickFills.take(project.id))
        viewModelScope.launch { labelLibrarySounds(project) }
        exportSheet.warmUp(project)
        val thumbnails = TimelineThumbnails(startThumbnails(), viewModelScope, decodeDispatcher)
        addCloseable(thumbnails)
        val waveforms = TimelineWaveforms(readWaveform, viewModelScope)
        addCloseable(waveforms)
        val overlayFrames = OverlayFrames(startThumbnails(), viewModelScope, decodeDispatcher)
        addCloseable(overlayFrames)
        updateState { it.copy(canvas = canvasUiOf(project), thumbnails = thumbnails, waveforms = waveforms, overlayFrames = overlayFrames) }
        if (project.hasUnknownParts()) showToast(ToastMessage.Explain(Explanation.NEWER_PARTS))
        viewModelScope.launch { session.state.collect(::showEditState) }
        // Captions are measured with the bundled fonts once they've loaded; until then with the system font.
        viewModelScope.launch {
            captionRendering.prepare()
            currentProject()?.let(::showCaptions)
        }
    }

    private fun showEditState(edit: ProjectEditState) {
        if (edit.project !== shownProject) showProject(edit.project)
        showSaveState(edit.saveFailure)
        updateState { it.copy(canUndo = edit.canUndo, canRedo = edit.canRedo) }
    }

    private fun showProject(project: Project) {
        shownProject = project
        val timeline = timelineUiOf(project, soundTools.titles)
        // The selection outlives edits, undo and redo while its item exists (spec P1-04, P1-05 → Selection).
        // Reorder mode can't outlive a change to the clips it's ordering (an undo pressed meanwhile): it closes unapplied.
        // The Volume panel closes when its item goes (an undo).
        val clipIds = project.mainClipIds().toSet()
        val overlayUis = project.overlayUis()
        updateState {
            it.copy(
                canvas = canvasUiOf(project),
                pictureOutOfShape = isOutOfShape(shownCanvasSize, project),
                lengthUs = project.videoLengthUs(),
                timeline = timeline,
                quickFill = quickFill.uiOf(project, it.quickFill?.choosingFor),
                selectedBeatUs = it.selectedBeatUs?.takeIf { us -> us in project.beatMarkersUs },
                reorder = it.reorder?.takeIf { reorder -> reorder.originalOrder.toSet() == clipIds },
                volumePanel = it.volumePanel?.takeIf { panel -> timeline.item(panel.itemId) != null },
                overlays = overlayUis,
                stickers = project.stickerUis(),
                overlayPanel = talk.syncedWith(overlays.syncedWith(it.overlayPanel?.takeIf { panel -> timeline.item(panel.itemId) != null }, project), project),
                mainClips = project.mainClipUis(),
                // Both close with their clip (an undo of its add, a delete); the Position panel follows its keyframes.
                clipCrop = it.clipCrop?.takeIf { crop -> project.pictureClip(crop.itemId) != null },
                clipPosition = it.clipPosition?.takeIf { panel -> project.mainClip(panel.itemId) != null }?.let { panel -> panel.copy(keyed = project.hasKeyframes(panel.itemId)) },
                // Follows the project, so an undo shows in the sliders; closes with its key (Undo of the opening step, Turn off) or its clip.
                greenScreen = greenScreen.syncedWith(it.greenScreen, project),
                cutOutPanel = cutOut.syncedWith(it.cutOutPanel, project),
                maskPanel = masks.syncedWith(it.maskPanel, project, overlayUis),
                lookPanel = looks.syncedWith(it.lookPanel, project),
                effectPanel = effects.syncedWith(it.effectPanel, project),
                // Follows its own cut only: any other edit, or an undo, closes it.
                autoCut = autoCut.syncedWith(it.autoCut, project),
                shortClips = shortClips.syncedWith(it.shortClips, project),
                // Auto reframe shows the clip in a way of its own, so an undo closes it.
                spotPanel = it.spotPanel?.takeIf { panel -> timeline.item(panel.itemId) != null && !panel.reframes },
                effectsSheet = effects.sheetSyncedWith(it.effectsSheet, project),
                // Follows its cut through edits and undo; closes with its clip, or when the cut can no longer have one.
                transitionPanel = transitions.syncedWith(it.transitionPanel, project),
                // Follows its clip through edits and undo; closes with it.
                speedPanel = speed.syncedWith(it.speedPanel, project),
                // The caption's Animate panel and Looks sheet follow it through edits and undo; both close with it.
                animatePanel = textAnimation.animateSyncedWith(it.animatePanel, project),
                looksSheet = textAnimation.looksSyncedWith(it.looksSheet, project),
                // The bar follows the keyframes through edits and undo; it closes with its item.
                keyframeBar = it.keyframeBar?.let { bar -> project.keyframeBarOf(bar.itemId, bar) },
                // Follows the project, so an undo shows in the sliders; closes with its sound.
                audioEffects = audioEffects.syncedWith(it.audioEffects, project),
                cleanUp = cleanUp.syncedWith(it.cleanUp, project),
                steadyPanel = steady.syncedWith(it.steadyPanel, project),
                eyeContact = eyeContact.syncedWith(it.eyeContact, project),
                originalAudio = if (project.hasOriginalAudio()) OriginalAudioUi(muted = project.isOriginalMuted()) else null,
            ).withSelection(it.selectedItemId, project)
        }
        canvasPanel.onCanvasChanged(project.canvas)
        cutOut.onProject(project)
        steady.onProject(project)
        eyeContact.onProject(project)
        textAnimation.onProjectShown()
        overlays.dropStandInOf { itemId -> project.overlayClip(itemId) == null }
        stickers.dropStandInOf { itemId -> project.stickerItem(itemId) == null }
        showCaptions(project)
        // Peaks for the sounds on the timeline; each file is read once, off the main thread.
        state.value.waveforms?.want(timeline.soundSources())
        if (project.hasNoClips()) {
            closePreview()
            updateState { it.copy(stage = StageContent.EMPTY, isPlaying = false) }
            return
        }
        val current = preview
        if (current == null) openPreview(project) else current.update(project)
    }

    private fun showCaptions(project: Project) {
        val canvas = project.canvas
        val captionList = project.video?.tracks.orEmpty()
            .filter { it.kind == TrackKind.TEXT }
            .flatMap { track -> track.items.filterIsInstance<TextItem>() }
            .map { it.toCaptionUi(captionRendering.measure, canvas.widthPx, canvas.heightPx) }
            .toImmutableList()
        // A stand-in of a caption that's gone (deleted, undone) goes with it.
        updateState { state ->
            state.copy(captions = captionList, captionStandIn = state.captionStandIn?.takeIf { standIn -> captionList.any { it.itemId == standIn.itemId } })
        }
    }

    private fun openPreview(project: Project) {
        val session = startPreview(project)
        preview = session
        session.armClipFraming(state.value.selectedMainClipId())
        updateState { it.copy(preview = EditorPreview(session), stage = StageContent.OPENING) }
        previewWatch = viewModelScope.launch { session.playback.collect(::showPlayback) }
    }

    private fun closePreview() {
        previewWatch?.cancel()
        preview?.close()
        preview = null
        shownCanvasSize = null
        showCatchingUp(false)
        updateState { it.copy(preview = null, pictureOutOfShape = false) }
    }

    private fun showPlayback(playback: PreviewPlayback) {
        val stage = when {
            playback.status == PreviewStatus.FAILED -> StageContent.ERROR
            playback.firstFrameShown -> StageContent.VIDEO
            else -> StageContent.OPENING
        }
        shownCanvasSize = playback.shownCanvasSize
        updateState {
            it.copy(
                stage = stage,
                isPlaying = playback.isPlaying,
                pictureOutOfShape = isOutOfShape(playback.shownCanvasSize, currentProject()),
                missingMedia = playback.missingMedia,
                skippedOverlayIds = playback.skippedOverlayIds.toImmutableSet(),
            )
        }
        showCatchingUp(playback.isCatchingUp)
        reverse.onPlayback(playback)
        speed.onPlayback(playback)
        cleanUp.onPlayback(playback)
        captions.onPreviewCatchingUp(playback.isCatchingUp)
        overlays.onPreviewCatchingUp(playback.isCatchingUp)
        stickers.onPreviewCatchingUp(playback.isCatchingUp)
        showMissingMedia(playback)
        showSkippedOverlays(playback.skippedOverlayIds)
    }

    private fun showMissingMedia(playback: PreviewPlayback) {
        missingMediaNotice.toastFor(playback.missingMedia, playback.onlyOverlaysMissing)?.let(::showToast)
    }

    // The phone can't play every overlay video at once, so some are left out of the preview and the export alike: said once for each new one.
    private fun showSkippedOverlays(skipped: List<String>) {
        if (skippedOverlayNotice.hasNewlySkipped(skipped)) showToast(ToastMessage.OverlaysSkipped)
    }

    // Back in the editor after Cancel or Stop: "Export stopped." (spec P1-12 → Cancel). The editor is the one place a
    // cancelled export returns to, so it clears the ended state.
    private fun showExportEnded(state: ExportJobState) {
        if (state !is ExportJobState.Cancelled || state.job.project.id != editSession?.state?.value?.project?.id) return
        showToast(ToastMessage.ExportStopped)
        export.export.dismiss()
    }

    private fun togglePlayback() {
        val session = preview ?: return
        if (!state.value.canPlay) return
        // During a take Play/Pause is Stop; during the countdown the picture waits.
        if (voiceoverControl.isBusy) {
            if (voiceoverControl.isRecording) voiceoverControl.stop()
            return
        }
        if (session.playback.value.isPlaying) {
            session.pause()
            return
        }
        // At the end (within a frame), Play starts again from 0:00; there is no loop (spec P1-04 → Playback).
        if (session.positionUs.value >= state.value.lengthUs - END_TOLERANCE_US) session.seekTo(0)
        session.play()
    }

    // Media3's scrubbing mode shows fast nearby frames while the timeline moves; paused, as the session asks.
    private fun startScrubbing() {
        val session = preview ?: return
        session.pause()
        session.setScrubbing(true)
    }

    // The exact frame under the playhead once the timeline rests.
    private fun endScrubbing(positionUs: Long) {
        val session = preview ?: return
        session.setScrubbing(false)
        session.seekTo(positionUs)
    }

    private fun seekTo(positionUs: Long) {
        val session = preview ?: return
        session.pause()
        session.seekTo(positionUs)
    }

    private fun selectItem(itemId: String) {
        updateState { if (it.timeline.item(itemId) != null) it.withSelection(itemId, currentProject()) else it }
    }

    /**
     * The innermost thing first: reorder mode is cancelled, then the selection clears, then the editor closes (spec
     * P1-04 → System back order).
     */
    private fun goBack() {
        when {
            // Back while typing keeps the words: it commits (spec P1-10 → Typing → commit).
            state.value.textEntry != null -> captions.commitEntry()
            state.value.fullPreview -> updateState { it.copy(fullPreview = false) }
            // A sheet closes first, then the sticker's bar (spec P4-12 → Entry and exit → Back order).
            state.value.stickerSheet != null -> stickerSheet.onAction(StickerSheetAction.Dismiss)
            state.value.exportSheet != null -> exportSheet.close()
            state.value.clipCrop != null -> clipFrame.cropClosed()
            state.value.clipPosition != null -> clipFrame.closePosition()
            state.value.textPanel != null -> captions.closePanel()
            state.value.cutOutPanel != null -> cutOut.closePanel()
            state.value.greenScreen != null -> greenScreen.closePanel()
            state.value.maskPanel != null -> masks.close()
            state.value.lookPanel != null -> looks.closePanel()
            state.value.transitionPanel != null -> transitions.closePanel()
            state.value.speedPanel != null -> speed.closePanel()
            state.value.looksSheet != null -> textAnimation.closeLooks()
            state.value.animatePanel != null -> textAnimation.closeAnimate()
            state.value.effectsSheet != null -> effects.closeSheet()
            state.value.momentsSheet != null -> moments.close()
            state.value.chatSheet != null -> chat.close()
            state.value.countdownSheet != null -> countdown.close()
            state.value.autoCut != null -> autoCut.close()
            state.value.shortClips != null -> shortClips.close()
            state.value.autoCaptions != null -> autoCaptions.close()
            state.value.translate != null -> translation.close()
            state.value.readAloud != null -> readAloud.close()
            state.value.copyLookSheet != null -> copyLook.close()
            state.value.effectPanel != null -> effects.closePanel()
            state.value.spotPanel != null -> spots.cancel()
            state.value.overlayPanel != null -> if (stickers.selectedSticker() != null) stickers.closePanel() else overlays.closePanel()
            state.value.keyframeBar?.easingOpen == true -> keyframes.closeEasing()
            state.value.volumePanel != null -> volumePanel.close()
            state.value.audioEffects != null -> audioEffects.close()
            state.value.cleanUp != null -> cleanUp.close()
            state.value.steadyPanel != null -> steady.close()
            state.value.eyeContact != null -> eyeContact.close()
            state.value.voiceover != null -> voiceoverControl.close()
            state.value.canvasPanel != null -> canvasPanel.close()
            state.value.reorder != null -> updateState { it.copy(reorder = null) }
            state.value.wordTap != null -> wordTap.cancel()
            state.value.beatBarOpen -> beats.close()
            state.value.keyframeBar != null -> keyframes.close()
            // Undo can empty the video under an open group; the empty bar shows no group to close.
            state.value.toolGroup != null && !state.value.timeline.isEmpty -> closeToolGroup()
            state.value.selectedItemId != null -> updateState { it.withSelection(null, null) }
            else -> requestClose()
        }
    }

    private fun closeToolGroup() {
        val group = state.value.toolGroup ?: return
        updateState { it.copy(toolGroup = null) }
        returnFocusTo(group.groupTool)
    }

    // The tap route to clip tools, also for clips too thin to hit (spec P1-06 → Main tool bar).
    private fun selectClipUnderPlayhead() {
        val mainTrack = state.value.timeline.tracks.firstOrNull { it.kind == TrackKind.MAIN_VIDEO } ?: return
        val atUs = currentPositionUs()
        val clip = mainTrack.items.firstOrNull { atUs >= it.startUs && atUs < it.endUs } ?: mainTrack.items.lastOrNull() ?: return
        updateState { it.withSelection(clip.id, currentProject()) }
    }

    // A tap on a sticker: the first selects it, the next on the selected one plays or pauses (spec P4-12 → The stage).
    private fun tapSticker(itemId: String) {
        if (state.value.selectedItemId == itemId) togglePlayback() else stickers.select(itemId)
    }

    // A tap on an overlay: the first selects it, the next on the selected one plays or pauses (spec P4-01b → Gestures on the stage).
    private fun tapOverlay(itemId: String) {
        if (state.value.selectedItemId == itemId) togglePlayback() else overlays.select(itemId)
    }

    private fun splitSelected() {
        val itemId = state.value.selectedItemId ?: return
        val project = currentProject() ?: return
        preview?.pause()
        val atUs = currentPositionUs()
        if (!project.canSplit(itemId, atUs)) return showToast(ToastMessage.Explain(Explanation.SPLIT_OUTSIDE))
        val rightPieceId = newId()
        if (!commit(VideoEdit.SPLIT) { it.splitItem(itemId, atUs, rightPieceId) }) return
        // The piece from the playhead on is selected, so "Split, then Delete" removes everything after the playhead.
        updateState { it.withSelection(rightPieceId, currentProject()) }
        announce(VideoEdit.SPLIT, state.value.timeline.nameOf(rightPieceId))
    }

    private fun deleteSelected() {
        val itemId = state.value.selectedItemId ?: return
        val project = currentProject() ?: return
        preview?.pause()
        if (!project.canDelete(itemId)) return showToast(ToastMessage.Explain(Explanation.LAST_CLIP))
        // Named before it's gone.
        val name = state.value.timeline.nameOf(itemId)
        val edit = if (project.effectItem(itemId) != null) VideoEdit.EFFECT_DELETE else VideoEdit.DELETE
        if (!commit(edit) { it.deleteItem(itemId) }) return
        updateState { it.withSelection(null, null) }
        announce(edit, name)
    }

    private fun duplicateSelected() {
        val itemId = state.value.selectedItemId ?: return
        preview?.pause()
        val copyId = newId()
        if (!commit(VideoEdit.DUPLICATE) { it.duplicateItem(itemId, copyId, newTrackId = newId()) }) return
        // The copy is new content, so it lands with the bonk (spec P1-06 → Duplicate).
        val landed = newLanding(persistentSetOf(copyId))
        updateState { it.withSelection(copyId, currentProject()).copy(landed = landed) }
        announce(VideoEdit.DUPLICATE, state.value.timeline.nameOf(copyId))
    }

    // Screen readers' Move earlier and Move later on a main clip.
    private fun moveSelectedClip(steps: Int) {
        val itemId = state.value.selectedItemId ?: return
        val clipIds = currentProject()?.mainClipIds() ?: return
        val from = clipIds.indexOf(itemId)
        if (from < 0) return
        preview?.pause()
        val explanation = when {
            clipIds.size < 2 -> Explanation.REORDER_ONE_CLIP
            from + steps < 0 -> Explanation.ALREADY_FIRST
            from + steps > clipIds.lastIndex -> Explanation.ALREADY_LAST
            else -> null
        }
        if (explanation != null) return showToast(ToastMessage.Explain(explanation))
        if (!commit(VideoEdit.REORDER) { it.moveMainClip(itemId, steps) }) return
        // The moved clip comes into view under the playhead (spec P1-06 → Reorder → Finishing).
        state.value.timeline.item(itemId)?.let { preview?.seekTo(it.startUs) }
        announce(VideoEdit.REORDER, state.value.timeline.nameOf(itemId))
    }

    // Reorder mode (spec P1-06 → Reorder): the order lives here until Done or the drop commits it as one step.
    private fun startReorder(itemId: String, byDrag: Boolean) {
        val clipIds = currentProject()?.mainClipIds() ?: return
        if (itemId !in clipIds) return
        preview?.pause()
        if (clipIds.size < 2) return showToast(ToastMessage.Explain(Explanation.REORDER_ONE_CLIP))
        val order = clipIds.toImmutableList()
        updateState { it.withSelection(itemId, currentProject()).copy(reorder = ReorderUi(order, itemId, byDrag, order)) }
    }

    private fun moveInReorder(index: Int) {
        val reorder = state.value.reorder ?: return
        val to = index.coerceIn(0, reorder.order.lastIndex)
        if (to == reorder.movingIndex) return
        val order = reorder.order.toMutableList().apply { add(to, removeAt(reorder.movingIndex)) }.toImmutableList()
        updateState { it.copy(reorder = reorder.copy(order = order)) }
        showToast(ToastMessage.ReorderPosition(to + 1, order.size), spokenOnly = true)
    }

    private fun stepInReorder(steps: Int) {
        val reorder = state.value.reorder ?: return
        val to = reorder.movingIndex + steps
        when {
            to < 0 -> showToast(ToastMessage.Explain(Explanation.ALREADY_FIRST))
            to > reorder.order.lastIndex -> showToast(ToastMessage.Explain(Explanation.ALREADY_LAST))
            else -> moveInReorder(to)
        }
    }

    private fun finishReorder() {
        val reorder = state.value.reorder ?: return
        updateState { it.copy(reorder = null) }
        // An unchanged order records nothing.
        if (reorder.order == reorder.originalOrder) return
        if (!commit(VideoEdit.REORDER) { it.reorderMainClips(reorder.order) }) return
        // The moved clip comes into view under the playhead.
        state.value.timeline.item(reorder.movingId)?.let { preview?.seekTo(it.startUs) }
        announce(VideoEdit.REORDER, state.value.timeline.nameOf(reorder.movingId))
    }

    // The sheet that opened on arrival is closed (a sound added, or none): the note shows the first time ever (spec P2-10 → Arriving).
    private fun showVideoMemeNoteOnce() {
        if (!noteWaitsForSheet) return
        noteWaitsForSheet = false
        viewModelScope.launch {
            if (videoMemeNote.isDue()) updateState { it.copy(videoMemeNote = true) }
        }
    }

    // The starter pack labels the sounds on the timeline; a draft opened before it loaded gets its titles now.
    private suspend fun loadStarterSounds() {
        soundTools.load()
        shownProject?.let { project -> updateState { it.copy(timeline = timelineUiOf(project, soundTools.titles)) } }
    }

    // A draft reopened later labels its library sounds from the phone's copy of the catalog; the pack's titles are bundled.
    private suspend fun labelLibrarySounds(project: Project) {
        if (!soundTools.loadLibraryTitles(project)) return
        shownProject?.let { shown -> updateState { it.copy(timeline = timelineUiOf(shown, soundTools.titles)) } }
    }

    // ---- Add media and Replace (spec P1-06 → Add media, Replace) -----------------------------------------------------

    // One pick at a time; the app opens the picker for the request.
    private fun requestPick(request: MediaPickRequest) {
        if (state.value.isImporting || editSession == null) return
        preview?.pause()
        overlayLanded = false
        updateState { it.copy(isImporting = true, mediaPicker = request, importWording = importWordingOf(request)) }
    }

    // The camera (L-64) is a screen of its own over the editor; its clip comes back through the same import as a pick.
    private fun openCamera() {
        if (state.value.isImporting || editSession == null) return
        preview?.pause()
        cameraAtUs = currentPositionUs()
        updateState { it.copy(openCamera = true) }
    }

    private fun landCameraClip(location: String) {
        editSession?.logRun(EditorTool.CAMERA, "clip", count = 1)
        onMediaPicked(MediaPickRequest.Add(MediaPlace.AfterClipAt(cameraAtUs ?: currentPositionUs())), listOf(MediaOrigin.GalleryUri(location)))
    }

    private fun importWordingOf(request: MediaPickRequest): ImportWording =
        if (request == MediaPickRequest.Background) ImportWording.PHOTO else ImportWording.MEDIA

    private fun pickerUnavailable() {
        val request = state.value.mediaPicker ?: return
        updateState { it.copy(mediaPicker = null) }
        mediaImport.pickerUnavailable(request)
    }

    private fun onMediaPicked(request: MediaPickRequest, items: List<MediaOrigin>) {
        // Also here: after Android restarted the app behind the picker, the request comes back with the result.
        updateState { it.copy(isImporting = true, mediaPicker = null, importWording = importWordingOf(request)) }
        if (items.isEmpty()) mediaImport.nothingPicked(request) else mediaImport.start(request, items)
    }

    // The sheet slides away first, then the same picker opens (spec P1-02 → States, "Pick again").
    private fun pickAgain() {
        val request = mediaImport.pickAgain() ?: return
        viewModelScope.launch {
            delay(MemixMotion.durationSheet.milliseconds)
            updateState { it.copy(mediaPicker = request) }
        }
    }

    // After the sheet is gone, so the bonk is seen (spec P1-06 → Add media → After landing, Replace → Afterwards).
    private fun showMediaLanding(landing: MediaLanding, afterSheet: Boolean) {
        viewModelScope.launch {
            if (afterSheet) delay(MemixMotion.durationSheet.milliseconds)
            when (landing) {
                is MediaLanding.Added -> {
                    showAddedMedia(landing.clipIds)
                    if (landing.next == MediaPickRequest.Countdown) countdown.open()
                    if (landing.next == MediaPickRequest.AutoCut) autoCut.open()
                }
                is MediaLanding.Replaced -> showReplacedClip(landing)
                MediaLanding.Background -> showToast(ToastMessage.BackgroundImageSet, spokenOnly = true)
                is MediaLanding.Overlay -> showOverlayLanding(landing.itemId, landing.isReaction)
            }
        }
    }

    // The playhead goes to the first new clip; the selection stays as it was.
    private fun showAddedMedia(clipIds: List<String>) {
        val first = clipIds.firstNotNullOfOrNull { state.value.timeline.item(it) } ?: return
        preview?.seekTo(first.startUs)
        val landed = newLanding(clipIds.toImmutableSet())
        updateState { it.copy(landed = landed) }
        showToast(ToastMessage.MediaAdded(clipIds.size), spokenOnly = true)
    }

    // The overlay is selected, bonks on its lane, and the bar switches to its tools (spec P4-01b → What lands → Feedback); a reaction's Layout panel opens over them (L-36).
    private fun showOverlayLanding(itemId: String, isReaction: Boolean) {
        if (state.value.timeline.item(itemId) == null) return
        val landed = newLanding(persistentSetOf(itemId))
        updateState { it.withSelection(itemId, currentProject()).copy(landed = landed) }
        showToast(ToastMessage.OverlayAdded, spokenOnly = true)
        if (isReaction) overlays.openPanel(OverlayPanel.LAYOUT) else returnFocusTo(FocusTarget.POSITION_TOOL)
    }

    // The clip stays selected and the playhead stays put.
    private fun showReplacedClip(landing: MediaLanding.Replaced) {
        if (state.value.timeline.item(landing.itemId) == null) return
        val landed = newLanding(persistentSetOf(landing.itemId))
        updateState { it.copy(landed = landed) }
        announce(VideoEdit.REPLACE, state.value.timeline.nameOf(landing.itemId))
        if (landing.newSoundMuted) showToast(ToastMessage.Explain(Explanation.REPLACE_DETACHED))
    }

    // The background picture is unreadable: the swatch and the panel say so, the canvas bars are black, and a toast names the way out once per open.
    private fun showUnreadableBackground(path: String) {
        val project = currentProject() ?: return
        if (project.backgroundImage()?.cachedCopyPath != path) return
        missingBackgroundPath = path
        updateState { it.copy(canvas = canvasUiOf(project)) }
        if (backgroundMissingShown) return
        backgroundMissingShown = true
        showToast(ToastMessage.BackgroundMissing(state.value.canvas?.ratioLabel.orEmpty()))
    }

    private fun endPick(request: MediaPickRequest) {
        val opener = when (request) {
            // After a landing the bar switched to the overlay's tools (showOverlayLanding sends focus to Position).
            is MediaPickRequest.Overlay -> FocusTarget.OVERLAY_TOOL.takeUnless { overlayLanded }
            is MediaPickRequest.Reaction -> FocusTarget.REACT_TOOL.takeUnless { overlayLanded }
            MediaPickRequest.Countdown -> FocusTarget.COUNTDOWN_TOOL
            MediaPickRequest.AutoCut -> FocusTarget.AUTO_CUT_TOOL
            // The Canvas panel is still open under the pick: nothing to move focus back to until the shared helper lands (P2-12 known limit).
            MediaPickRequest.Background -> null
            is MediaPickRequest.Replace -> FocusTarget.REPLACE_TOOL
            is MediaPickRequest.Add -> when (request.place) {
                is MediaPlace.AfterClipAt -> FocusTarget.ADD_MEDIA_TOOL
                MediaPlace.End -> FocusTarget.ADD_MEDIA_TILE
            }
        }
        updateState { it.copy(isImporting = false) }
        opener?.let(::returnFocusTo)
    }

    // Serials are taken outside updateState, whose block may run again.
    private fun returnFocusTo(target: FocusTarget) {
        val returnFocus = ReturnFocus(target, nextFocusSerial++)
        updateState { it.copy(returnFocus = returnFocus) }
    }

    private fun newLanding(itemIds: ImmutableSet<String>, isSound: Boolean = false) = LandedItems(itemIds, nextLandingSerial++, isSound)

    /** What the tool helpers use of the editor ([EditorHost]). */
    private inner class Host : EditorHost {
        override val scope get() = viewModelScope
        override val uiState get() = state.value
        override fun updateUiState(transform: (VideoEditorUiState) -> VideoEditorUiState) = updateState(transform)
        override val preview get() = this@VideoEditorViewModel.preview
        override fun currentProject() = this@VideoEditorViewModel.currentProject()
        override fun currentPositionUs() = this@VideoEditorViewModel.currentPositionUs()

        override fun commit(edit: VideoEdit, pausesPlayback: Boolean, font: String?, value: String?, filter: String?, packId: String?, loggedAs: List<EditorTool>?, change: (Project) -> Project) =
            this@VideoEditorViewModel.commit(edit, pausesPlayback, font, value, filter, packId, loggedAs, change)

        override fun amendLastStep(expected: Project, change: (Project) -> Project): Boolean {
            val session = editSession ?: return false
            if (!session.amendLastStep(expected, change)) return false
            showEditState(session.state.value)
            return true
        }

        override fun logRun(tool: EditorTool, value: String?, count: Int) {
            editSession?.logRun(tool, value, count)
        }

        override fun routesThroughKeyframes(itemId: String) = keyframes.routes(itemId)

        override fun commitLook(edit: VideoEdit, itemId: String, pausesPlayback: Boolean, change: (ItemLook) -> ItemLook) =
            keyframes.commitLook(edit, itemId, pausesPlayback, change)

        override fun select(itemId: String?) = updateState { it.withSelection(itemId, currentProject()) }
        override fun announce(edit: VideoEdit, item: ItemName?) = this@VideoEditorViewModel.announce(edit, item)
        override fun showToast(message: ToastMessage, spokenOnly: Boolean) = this@VideoEditorViewModel.showToast(message, spokenOnly)
        override fun returnFocusTo(target: FocusTarget) = this@VideoEditorViewModel.returnFocusTo(target)
        override fun newLanding(itemIds: ImmutableSet<String>, isSound: Boolean) = this@VideoEditorViewModel.newLanding(itemIds, isSound)
        override fun newId() = this@VideoEditorViewModel.newId()
    }

    /** What [EditorMediaImport] needs from the editor. */
    private inner class MediaImportEditor : EditorMediaImport.Editor {
        override suspend fun openedProject(): Project = draftOpened.await().state.value.project

        override fun commit(edit: VideoEdit, value: String?, change: (Project) -> Project): Boolean = this@VideoEditorViewModel.commit(edit, value = value, change = change)

        override fun showToast(message: ToastMessage) = this@VideoEditorViewModel.showToast(message)

        override fun showLanding(landing: MediaLanding, afterSheet: Boolean) = showMediaLanding(landing, afterSheet)

        override fun onPickEnded(request: MediaPickRequest) = endPick(request)

        override fun overlayLanded() {
            this@VideoEditorViewModel.overlayLanded = true
        }
    }

    private fun startTrim(itemId: String, edge: TrimEdge) {
        preview?.pause()
        trimmedEdge = edge
        // Only main clips show their frame while trimmed; overlay clips leave the stage as it is (spec P4-01b → On the timeline).
        trimmedClip = currentProject()?.video?.tracks.orEmpty().filter { it.kind == TrackKind.MAIN_VIDEO }.firstNotNullOfOrNull { track ->
            track.items.firstOrNull { it.id == itemId } as? MediaClip
        }
    }

    // Video and photo clips show the frame at the moving edge; sounds and captions leave the preview where it is.
    private fun showTrimFrame(edgeUs: Long) {
        val clip = trimmedClip ?: return
        val sourceUs = when {
            clip.source.kind == MediaKind.IMAGE -> 0L
            // A reversed clip's start is the end of its source range, so its handles move the other end (P4-10).
            clip.reversed && trimmedEdge == TrimEdge.START -> clip.trimOutUs - pictureTakenAtStart(edgeUs - clip.startUs, clip) - FRAME_US
            clip.reversed -> clip.trimInUs - pictureChangedAtEnd(edgeUs - (clip.startUs + clip.durationUs), clip)
            trimmedEdge == TrimEdge.START -> clip.trimInUs + pictureTakenAtStart(edgeUs - clip.startUs, clip)
            // The new last frame starts one frame before the new end.
            else -> clip.trimOutUs + pictureChangedAtEnd(edgeUs - (clip.startUs + clip.durationUs), clip) - FRAME_US
        }
        preview?.showTrimFrame(clip, sourceUs.coerceAtLeast(0))
    }

    // The handles move in timeline time; the source moves by the clip's speed times that, or by what its curve says (spec P4-09 → Trim).
    private fun pictureTakenAtStart(timelineDeltaUs: Long, clip: MediaClip): Long = clip.retime.pictureTakenFromStart(timelineDeltaUs, SpeedCatalog.edgeSpeedOf(SpeedCatalog.speedOf(clip), SpeedCatalog.curveOf(clip), atEnd = false))

    private fun pictureChangedAtEnd(timelineDeltaUs: Long, clip: MediaClip): Long = clip.retime.pictureChangeAtEnd(timelineDeltaUs, SpeedCatalog.edgeSpeedOf(SpeedCatalog.speedOf(clip), SpeedCatalog.curveOf(clip), atEnd = true))

    private fun endTrim(itemId: String, edge: TrimEdge, edgeUs: Long, playheadUs: Long) {
        val trimmed = commit(VideoEdit.TRIM, value = currentProject()?.kindOf(itemId)) { it.trimItem(itemId, edge, edgeUs) }
        // After the commit, so a playhead past the old end (the trim extended the video, P1-06 review P8) isn't clamped
        // to it by the preview.
        stopTrimFrames(playheadUs)
        if (trimmed) announce(VideoEdit.TRIM, state.value.timeline.nameOf(itemId))
    }

    private fun cancelTrim(playheadUs: Long) = stopTrimFrames(playheadUs)

    // After release the preview returns to the playhead's frame (spec P1-06 → Trim → Preview while trimming).
    private fun stopTrimFrames(playheadUs: Long) {
        if (trimmedClip != null) preview?.endTrimFrames()
        trimmedClip = null
        preview?.seekTo(playheadUs)
    }

    private fun trimTo(itemId: String, edge: TrimEdge, edgeUs: Long) {
        preview?.pause()
        if (!commit(VideoEdit.TRIM, value = currentProject()?.kindOf(itemId)) { it.trimItem(itemId, edge, edgeUs) }) return
        announce(VideoEdit.TRIM, state.value.timeline.nameOf(itemId))
    }

    /**
     * Applies one edit as one undo step and shows it on the timeline at once, without waiting for the session's
     * state to come round. Returns false when the edit changed nothing (no step, no `tool_use`). Callers pause
     * playback first, except the Volume panel, where playback keeps going so the change is heard.
     */
    private fun commit(
        edit: VideoEdit,
        pausesPlayback: Boolean = true,
        font: String? = null,
        value: String? = null,
        filter: String? = null,
        packId: String? = null,
        loggedAs: List<EditorTool>? = null,
        change: (Project) -> Project,
    ): Boolean {
        val session = editSession ?: return false
        // Any other edit ends a tap-along run, so its event is logged when it happened (spec P4-14).
        if (edit != VideoEdit.BEAT_MARKERS) beats.endRun()
        if (pausesPlayback) preview?.pause()
        // The session refuses edits that break the effect rules (three at once, three flashes a second); the toast says why.
        val recorded = session.commit(edit.tool, font, value, filter, packId, loggedAs = loggedAs ?: listOf(edit.tool), edit = change)
        session.lastRefusal?.let { showToast(ToastMessage.Explain(explanationOf(it))) }
        if (recorded) {
            showEditState(session.state.value)
            session.lastTransitionSettling.toToast()?.let(::showToast)
        }
        return recorded
    }

    private fun explanationOf(refusal: EffectRefusal): Explanation = when (refusal) {
        EffectRefusal.OVERLAP -> Explanation.EFFECT_MAX
        EffectRefusal.FLASH_RATE -> Explanation.EFFECT_FLASH
        EffectRefusal.MOVING_STICKERS -> Explanation.STICKER_ANIMATED_MAX
    }

    // Polite and invisible: the timeline already shows what happened.
    private fun announce(edit: VideoEdit, item: ItemName?) {
        if (item != null) showToast(ToastMessage.Edited(edit, item), spokenOnly = true)
    }

    private fun currentProject(): Project? = editSession?.state?.value?.project

    // The preview's time is the timeline's: scrubs, seeks and playback all go through it.
    private fun currentPositionUs(): Long = preview?.positionUs?.value ?: 0L

    private fun newId(): String = Uuid.random().toString()

    private fun undo() {
        val session = editSession ?: return
        val tool = session.state.value.takeIf { it.canUndo }?.undoTool ?: return
        beats.endRun()
        preview?.pause()
        session.undo()
        VideoEdit.of(tool)?.let { showToast(ToastMessage.Undone(it)) }
    }

    private fun redo() {
        val session = editSession ?: return
        val tool = session.state.value.takeIf { it.canRedo }?.redoTool ?: return
        beats.endRun()
        preview?.pause()
        session.redo()
        VideoEdit.of(tool)?.let { showToast(ToastMessage.Redone(it)) }
    }

    private fun makeDebugEdit() {
        val edit = debugEdit ?: return
        preview?.pause()
        commit(VideoEdit.TRIM, change = edit::apply)
    }

    /** Counts one second from the first edit the preview hasn't shown; a quick run of edits doesn't restart it. */
    private fun showCatchingUp(catchingUp: Boolean) {
        if (catchingUp) {
            if (catchUpTimer == null) {
                catchUpTimer = viewModelScope.launch {
                    delay(PREVIEW_UPDATING_AFTER)
                    updateState { it.copy(previewUpdating = true) }
                }
            }
            return
        }
        catchUpTimer?.cancel()
        catchUpTimer = null
        if (state.value.previewUpdating) updateState { it.copy(previewUpdating = false) }
    }

    // Leaving saves by itself; only changes that can't be saved make it ask first (spec P1-04 → Saving).
    private fun requestClose() {
        // A running take stops and lands first, then the editor closes (spec P3-08 → Entry and exit).
        if (voiceoverControl.stopForClose(::requestClose)) return
        // Close while typing commits first, so the words are saved on the way out.
        captions.commitEntry()
        preview?.pause()
        if (saveFailure != null) updateState { it.copy(unsavedSheetOpen = true) } else updateState { it.copy(isClosing = true) }
    }

    private fun retryPreview() {
        val project = shownProject ?: return
        closePreview()
        openPreview(project)
    }

    private fun goToBackground() {
        // Before the pause below, so the stop counts as leaving the app and its message waits for the user's return.
        voiceoverControl.appStopped { editSession?.saveNow() }
        preview?.pause()
        // Android may end a background app without warning, so the newest change is written now.
        editSession?.saveNow()
        currentProject()?.takeUnless { it.hasNoClips() }?.let { updateDraftThumbnail(it) }
    }

    // Back from the storage manager, or from anywhere else: a failed save tries again.
    private fun retryFailedSave() {
        if (saveFailure != null) editSession?.saveNow()
    }

    private fun showSaveState(failure: AppError?) {
        val failedBefore = saveFailure != null
        saveFailure = failure
        when {
            failure != null -> updateState {
                it.copy(isSaveFailing = true, saveBanner = if (bannerDismissed) null else saveProblemOf(failure))
            }
            failedBefore -> {
                // The banner can come back if a later save fails again.
                bannerDismissed = false
                updateState {
                    it.copy(isSaveFailing = false, saveBanner = null, unsavedSheetOpen = false, savedAgainCount = it.savedAgainCount + 1)
                }
            }
        }
    }

    private fun dismissSaveBanner() {
        bannerDismissed = true
        updateState { it.copy(saveBanner = null) }
    }

    // The save banner owns the one message slot: a toast that arrives under it is spoken, not shown or queued.
    private fun showToast(message: ToastMessage, spokenOnly: Boolean = false) {
        val id = nextToastId++
        updateState { it.copy(toast = EditorToast(id, message, isSpokenOnly = spokenOnly || it.saveBanner != null)) }
    }

    private fun saveProblemOf(failure: AppError): SaveProblem =
        if (failure == AppError.StorageFull) SaveProblem.STORAGE_FULL else SaveProblem.OTHER

    private fun canvasUiOf(project: Project): CanvasUi {
        val canvas = project.canvas
        return CanvasUi(
            aspectRatio = canvas.widthPx.toFloat() / canvas.heightPx,
            ratioLabel = RatioTerms.of(canvas.size()).toString(),
            widthPx = canvas.widthPx,
            heightPx = canvas.heightPx,
            ratio = canvas.ratio,
            background = canvas.background.toUi(imageMissing = project.backgroundImage()?.cachedCopyPath?.let { it == missingBackgroundPath } == true),
            clipsFit = project.sharedClipsFit(),
            backgroundShows = project.backgroundShows(),
        )
    }

    // A picture whose canvas differs from the project's would show stretched in the new frame.
    private fun isOutOfShape(shown: PixelSize?, project: Project?): Boolean =
        shown != null && project != null && shown != project.canvas.size()

    private companion object {
        /** One frame at the export's frame rate: Play this close to the end counts as "at the end". */
        const val END_TOLERANCE_US = 1_000_000L / ExportSettings.DEFAULT_FRAME_RATE

        /** Up to a second a delay needs no feedback (spec P1-06 → Preview catching up, Nielsen's limits). */
        val PREVIEW_UPDATING_AFTER = 1.seconds

        /** One frame at the export's frame rate. */
        const val FRAME_US = 1_000_000L / ExportSettings.DEFAULT_FRAME_RATE
    }
}

// A trim, split or reorder that left a transition too long for its clips shortened or removed it in the same step (spec P4-08 → What fits).
private fun TransitionSettling.toToast(): ToastMessage? = when (this) {
    TransitionSettling.NOTHING -> null
    TransitionSettling.SHORTENED -> ToastMessage.TransitionSettled(removed = false)
    TransitionSettling.REMOVED -> ToastMessage.TransitionSettled(removed = true)
}

// Intents that change the project or leave the editor, which a running voiceover take makes wait for Stop.
private fun VideoEditorIntent.waitsForStop(): Boolean = when (this) {
    VideoEditorIntent.Undo, VideoEditorIntent.Redo, VideoEditorIntent.ExportTool, VideoEditorIntent.RatioPill, VideoEditorIntent.ToggleOriginalAudio,
    VideoEditorIntent.AudioEffectsTool, VideoEditorIntent.ResetAudioEffects, is VideoEditorIntent.AudioEffectReleased,
    is VideoEditorIntent.AudioVoiceSelected, is VideoEditorIntent.AudioEchoLengthSelected -> true
    else -> false
}

/**
 * [itemId] selected when the timeline holds it, with that item's clip tools and where [project] lets its handles
 * trim it; null (or a vanished item) clears all three.
 */
internal fun VideoEditorUiState.withSelection(itemId: String?, project: Project?): VideoEditorUiState {
    // A caption's panel belongs to it: it closes when the selection moves on or goes.
    val panel = textPanel?.takeIf { itemId != null && itemId == selectedItemId }
    val overlay = overlayPanel?.takeIf { itemId != null && itemId == selectedItemId }
    // The main clip's Position panel belongs to it, like the overlay's.
    val clipPositionOpen = clipPosition?.takeIf { itemId != null && itemId == selectedItemId }
    val green = greenScreen?.takeIf { itemId != null && itemId == selectedItemId }
    // The Remove background panel belongs to its clip; its work goes on when the selection moves, the panel does not.
    val cutOutOpen = cutOutPanel?.takeIf { itemId != null && itemId == it.itemId }
    val maskOpen = maskPanel?.takeIf { itemId != null && itemId == selectedItemId }
    // The every-clip Filters panel belongs to no clip, so it stays when the selection moves; a clip's own closes with its selection.
    val lookOpen = lookPanel?.takeIf { it.isAllClips || (itemId != null && itemId == it.itemId) }
    // The keyframe bar belongs to its item: selecting another one shows that item's own bar.
    val keyframes = keyframeBar?.takeIf { itemId != null && itemId == it.itemId }
    // The Intensity panel belongs to its effect item.
    val effectOpen = effectPanel?.takeIf { itemId != null && itemId == it.itemId }
    val spotOpen = spotPanel?.takeIf { itemId != null && itemId == it.itemId }
    // The Transition panel belongs to the clip before its cut.
    val transitionOpen = transitionPanel?.takeIf { itemId != null && itemId == it.clipId }
    // The Speed panel belongs to its clip.
    val speedOpen = speedPanel?.takeIf { itemId != null && itemId == it.itemId }
    // The caption's Animate panel and Looks sheet belong to it.
    val animateOpen = animatePanel?.takeIf { itemId != null && itemId == it.itemId }
    val looksOpen = looksSheet?.takeIf { itemId != null && itemId == it.itemId }
    val track = itemId?.let(timeline::trackOf) ?: return copy(selectedItemId = null, clipTools = null, toolGroup = null, trimRanges = null, textPanel = null, overlayPanel = null, clipPosition = null, greenScreen = null, cutOutPanel = null, maskPanel = null, lookPanel = lookPanel?.takeIf { it.isAllClips }, effectPanel = null, spotPanel = null, transitionPanel = null, speedPanel = null, animatePanel = null, looksSheet = null, keyframeBar = null)
    val start = project?.trimRange(itemId, TrimEdge.START)
    val end = project?.trimRange(itemId, TrimEdge.END)
    val ranges = if (start != null && end != null) TrimRanges(start, end) else null
    val mediaKind = timeline.item(itemId)?.media?.kind
    val tools = clipToolsFor(track.kind, mediaKind, frozen = timeline.item(itemId)?.frozen == true)
    // An open tool group belongs to its item, too, and to what the item is: undo can turn a video clip back into a photo.
    val group = toolGroup?.takeIf { itemId == selectedItemId && tools == clipTools }
    // Auto cut and Short clips are about every clip: picking one closes their panel, so that clip's tools can be reached.
    return copy(autoCut = null, shortClips = null, selectedItemId = itemId, clipTools = tools, toolGroup = group, trimRanges = ranges, textPanel = panel, overlayPanel = overlay, clipPosition = clipPositionOpen, greenScreen = green, cutOutPanel = cutOutOpen, maskPanel = maskOpen, lookPanel = lookOpen, effectPanel = effectOpen, spotPanel = spotOpen, transitionPanel = transitionOpen, speedPanel = speedOpen, animatePanel = animateOpen, looksSheet = looksOpen, keyframeBar = keyframes)
}

/** The selected item when it is a main clip (the one the stage can move), else null. */
private fun VideoEditorUiState.selectedMainClipId(): String? = selectedItemId?.takeIf { id -> mainClips.any { it.itemId == id } }

/** The tool focus moves to when the group opens, and the group's own tool, where it goes back to. */
private val ToolGroup.firstTool: FocusTarget
    get() = when (this) {
        ToolGroup.SPEED -> FocusTarget.SPEED_TOOL
        ToolGroup.FRAME -> FocusTarget.CROP_TOOL
        ToolGroup.CUT_OUT -> FocusTarget.GREEN_SCREEN_TOOL
        ToolGroup.CAPTIONS -> FocusTarget.AUTO_CAPTIONS_TOOL
        ToolGroup.FORMATS -> FocusTarget.REACT_TOOL
        ToolGroup.ADD -> FocusTarget.ADD_MEDIA_TOOL
    }

private val ToolGroup.groupTool: FocusTarget
    get() = when (this) {
        ToolGroup.SPEED -> FocusTarget.SPEED_GROUP
        ToolGroup.FRAME -> FocusTarget.FRAME_GROUP
        ToolGroup.CUT_OUT -> FocusTarget.CUT_OUT_GROUP
        ToolGroup.CAPTIONS -> FocusTarget.CAPTIONS_GROUP
        ToolGroup.FORMATS -> FocusTarget.FORMATS_GROUP
        ToolGroup.ADD -> FocusTarget.ADD_GROUP
    }

private fun clipToolsFor(kind: TrackKind, mediaKind: MediaKind?, frozen: Boolean): ClipTools = when (kind) {
    TrackKind.MAIN_VIDEO -> when {
        frozen -> ClipTools.FREEZE_CLIP
        mediaKind == MediaKind.IMAGE -> ClipTools.PHOTO_CLIP
        else -> ClipTools.VIDEO_CLIP
    }
    TrackKind.TEXT -> ClipTools.TEXT
    TrackKind.MEME_SOUND, TrackKind.AUDIO -> ClipTools.SOUND
    TrackKind.OVERLAY -> if (mediaKind == MediaKind.IMAGE) ClipTools.PHOTO_OVERLAY else ClipTools.VIDEO_OVERLAY
    TrackKind.EFFECT -> ClipTools.EFFECT
    TrackKind.STICKER -> ClipTools.STICKER
}
