package app.memix.feature.photoeditor

import androidx.lifecycle.viewModelScope
import app.memix.core.designsystem.MemixMotion
import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.EditorTool
import app.memix.core.domain.HiddenToolsUseCase
import app.memix.core.domain.Outcome
import app.memix.core.domain.ProjectSource
import app.memix.core.domain.ads.RemoveWatermarkUseCase
import app.memix.core.domain.drafts.UpdateDraftThumbnailUseCase
import app.memix.core.domain.image.ManageLooksUseCase
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.photo.ExportPhotoUseCase
import app.memix.core.domain.image.MakeHdUseCase
import app.memix.core.domain.photo.KeepPictureUseCase
import app.memix.core.domain.photo.MakeVideoMemeUseCase
import app.memix.core.domain.photo.PhotoExportSheetFactsUseCase
import app.memix.core.domain.photo.animatedStickerLayers
import app.memix.core.domain.photo.movesTooManyStickers
import app.memix.core.domain.project.BubbleLook
import app.memix.core.domain.project.CanvasRatioChange
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.CreatePhotoProjectUseCase
import app.memix.core.domain.project.EditPhotoTab
import app.memix.core.domain.project.LayerEdit
import app.memix.core.domain.project.LayerRefusal
import app.memix.core.domain.project.OpenPhotoDraftUseCase
import app.memix.core.domain.project.ProjectEditSession
import app.memix.core.domain.project.ProjectEditState
import app.memix.core.domain.project.StartEditSessionUseCase
import app.memix.core.domain.project.StrokeResult
import app.memix.core.domain.project.TEXT_SIZE_LADDER
import app.memix.core.domain.project.addBubbleLayer
import app.memix.core.domain.project.addCensorLayer
import app.memix.core.domain.project.addImageLayer
import app.memix.core.domain.project.addStickerLayer
import app.memix.core.domain.project.addStroke
import app.memix.core.domain.project.addTextLayer
import app.memix.core.domain.project.backgroundImage
import app.memix.core.domain.project.bubbleLandingCenterY
import app.memix.core.domain.project.changedColorTools
import app.memix.core.domain.project.changedGeometryTools
import app.memix.core.domain.project.cutOutOf
import app.memix.core.domain.project.deleteLayer
import app.memix.core.domain.project.duplicateLayer
import app.memix.core.domain.project.editBubbleText
import app.memix.core.domain.project.editTextLayer
import app.memix.core.domain.project.family
import app.memix.core.domain.project.hasUnknownParts
import app.memix.core.domain.project.imageEditOf
import app.memix.core.domain.project.isEmptyDraft
import app.memix.core.domain.project.layer
import app.memix.core.domain.project.layers
import app.memix.core.domain.project.makePanelsEven
import app.memix.core.domain.project.moveLayerDown
import app.memix.core.domain.project.moveLayerUp
import app.memix.core.domain.project.nextTextSlot
import app.memix.core.domain.project.photoBackgroundShows
import app.memix.core.domain.project.photoTextLandingCenterY
import app.memix.core.domain.project.removeBackgroundImage
import app.memix.core.domain.project.removeCellPhoto
import app.memix.core.domain.project.reorderLayer
import app.memix.core.domain.project.resetBubbleTail
import app.memix.core.domain.project.resetTab
import app.memix.core.domain.project.setBackgroundImage
import app.memix.core.domain.project.setBubbleFill
import app.memix.core.domain.project.setBubbleShape
import app.memix.core.domain.project.setBubbleStyle
import app.memix.core.domain.project.setBubbleTail
import app.memix.core.domain.project.setCanvasBackground
import app.memix.core.domain.project.setCellPhoto
import app.memix.core.domain.project.setCellView
import app.memix.core.domain.project.setCensorMode
import app.memix.core.domain.project.setCensorShape
import app.memix.core.domain.project.setCensorSize
import app.memix.core.domain.project.setCensorStrength
import app.memix.core.domain.project.setCutOut
import app.memix.core.domain.project.setImageEdit
import app.memix.core.domain.project.withFaces
import app.memix.core.domain.project.setLayerHidden
import app.memix.core.domain.project.setLayerLocked
import app.memix.core.domain.project.setLayerOpacity
import app.memix.core.domain.project.setLayerTransform
import app.memix.core.domain.project.setPanelsDivider
import app.memix.core.domain.project.setPanelsLayout
import app.memix.core.domain.project.setPhotoCanvasRatio
import app.memix.core.domain.project.setPhotoFormat
import app.memix.core.domain.project.setPicture
import app.memix.core.domain.project.insideCanvas
import app.memix.core.domain.project.spotIn
import app.memix.core.domain.project.withSpotKept
import app.memix.core.domain.spot.FindFacesUseCase
import app.memix.core.domain.spot.FindHeadsUseCase
import app.memix.core.domain.project.setTextLayerStyle
import app.memix.core.domain.segmentation.CutoutProgress as CutOutProgress
import app.memix.core.domain.segmentation.CutoutResult as CutOutResult
import app.memix.core.domain.segmentation.RemoveBackgroundUseCase
import app.memix.core.domain.segmentation.SegmentationFailure
import app.memix.core.domain.sticker.SaveStickerUseCase
import app.memix.core.domain.sticker.StickerSave
import app.memix.core.domain.sticker.StickerSheetUseCases
import app.memix.core.domain.stickerpack.GetStickerPacksRowUseCase
import app.memix.core.domain.template.QuickFill
import app.memix.core.domain.template.QuickFills
import app.memix.core.domain.template.QuickSlot
import app.memix.core.domain.template.fillWords
import app.memix.core.domain.template.pictureOf
import app.memix.core.domain.template.swapPicture
import app.memix.core.domain.template.withWords
import app.memix.core.domain.template.wordsOf
import app.memix.core.domain.text.MeasureCaptionUseCase
import app.memix.core.domain.text.PrepareCaptionsUseCase
import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.ImageEffect
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.BodyEffect
import app.memix.core.model.project.BoxSize
import app.memix.core.model.project.BubbleLayer
import app.memix.core.model.project.BubblePoint
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.CanvasCatalog
import app.memix.core.model.project.CanvasRatio
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.CensorCatalog
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.CensorShape
import app.memix.core.model.project.CutOut
import app.memix.core.model.project.DrawCatalog
import app.memix.core.model.project.FilterRef
import app.memix.core.model.project.FormatSlot
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PanelFamily
import app.memix.core.model.project.PanelLayouts
import app.memix.core.model.project.PanelsFormat
import app.memix.core.model.project.PhotoCatalog
import app.memix.core.model.project.PhotoFormatCatalog
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.RatioTerms
import app.memix.core.model.project.SizeLadder
import app.memix.core.model.project.SlotKind
import app.memix.core.model.project.StickerAnimationCatalog
import app.memix.core.model.project.Stroke
import app.memix.core.model.project.StrokeMode
import app.memix.core.model.project.TextLayer
import app.memix.core.model.project.Transform
import app.memix.core.model.project.bubbleBodySize
import app.memix.core.model.project.clampedTail
import app.memix.core.model.project.clampedToCover
import app.memix.core.model.project.dividerPositions
import app.memix.core.model.project.emptySlots
import app.memix.core.model.project.geometry
import app.memix.core.model.project.isFilledBy
import app.memix.core.model.project.mainPhoto
import app.memix.core.model.project.pictureArea
import app.memix.core.model.project.pictureRect
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.size
import app.memix.core.model.project.slots
import app.memix.core.model.project.spec
import app.memix.core.model.project.withDivider
import app.memix.core.ui.MemixViewModel
import app.memix.core.ui.editor.SaveProblem
import app.memix.core.ui.panels.CanvasLimit
import app.memix.core.ui.panels.PositionLimit
import app.memix.core.ui.panels.PositionStep
import app.memix.core.ui.panels.RatioStep
import app.memix.core.ui.panels.changesPlace
import app.memix.core.ui.panels.customTermsAfterChange
import app.memix.core.ui.panels.limit
import app.memix.core.ui.panels.steppedBy
import app.memix.core.ui.panels.steppedTerms
import app.memix.core.ui.quick.QuickChipUi
import app.memix.core.ui.quick.QuickFillIntent
import app.memix.core.ui.quick.QuickFillUi
import app.memix.feature.stickers.StickerSheetController
import app.memix.feature.stickers.StickerSheetHost
import app.memix.feature.stickers.StickerSheetToast
import app.memix.feature.stickers.StickerSheetUi
import app.memix.core.ui.text.EntryWords
import app.memix.core.ui.text.TextEntryUi
import app.memix.core.ui.text.TextSlider
import app.memix.feature.mediaimport.ImportIntent
import app.memix.feature.mediaimport.ImportUiState
import app.memix.feature.mediaimport.LandingResult
import app.memix.feature.mediaimport.ProjectImportUi
import app.memix.feature.mediaimport.ProjectPickImport
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The photo editor (spec docs/ux/specs/P2-01-photo-editor-shell.md): opens a draft (or starts a blank canvas, [newBlank]),
 * edits it through a [ProjectEditSession] (undo, redo, auto-save) and shows it as one [PhotoEditorUiState].
 *
 * The edits themselves are the domain's (LayerEdits, PhotoCanvasEdits); this class picks the layer, explains when a tool
 * can't act, and announces what happened. A gesture, a held arrow or the opacity slider keeps its in-between values in the
 * screen; the project changes once, on release, as one undo step.
 */
class PhotoEditorViewModel(
    private val projectId: String,
    private val newBlank: Boolean,
    private val openPhotoDraft: OpenPhotoDraftUseCase,
    private val createPhotoProject: CreatePhotoProjectUseCase,
    private val startEditSession: StartEditSessionUseCase,
    private val updateDraftThumbnail: UpdateDraftThumbnailUseCase,
    importMedia: ImportMediaUseCase,
    private val prepareCaptions: PrepareCaptionsUseCase,
    private val measureCaption: MeasureCaptionUseCase,
    private val removeBackground: RemoveBackgroundUseCase,
    private val keepPicture: KeepPictureUseCase,
    private val analytics: Analytics,
    private val saveSticker: SaveStickerUseCase,
    private val manageLooks: ManageLooksUseCase,
    stickerUseCases: StickerSheetUseCases,
    private val getStickerPacksRow: GetStickerPacksRowUseCase,
    exportPhoto: ExportPhotoUseCase,
    exportFacts: PhotoExportSheetFactsUseCase,
    removeWatermark: RemoveWatermarkUseCase,
    makeVideoMeme: MakeVideoMemeUseCase,
    private val quickFills: QuickFills,
    private val findHeads: FindHeadsUseCase,
    private val findFaces: FindFacesUseCase,
    hiddenTools: HiddenToolsUseCase,
) : MemixViewModel<PhotoEditorUiState, PhotoEditorIntent>(PhotoEditorUiState()) {
    // A picked photo's copy, its sheet and its landing (spec P2-12); P2-13 adds Add photo to the same pick.
    private val pick = ProjectPickImport(importMedia, viewModelScope, projectId, PickLanding())
    private val draftOpened = CompletableDeferred<Unit>()
    private var editSession: ProjectEditSession? = null
    private var shownProject: Project? = null
    private var saveFailure: AppError? = null
    private var bannerDismissed = false
    private var missingMediaShown = false
    private var backgroundMissingShown = false
    // The background picture's file that couldn't be read, so a replaced picture isn't called missing.
    private var missingBackgroundPath: String? = null
    private var gestureActive = false
    // The segmenter run behind the cut-out screen (P2-07); cancelled when the screen closes or tries again.
    private var segmentJob: kotlinx.coroutines.Job? = null
    private var noticeJob: kotlinx.coroutines.Job? = null
    // The cut-out last saved as a sticker, so the same one twice answers "already saved" (spec P2-07).
    private var lastSavedStickerKey: String? = null
    // A finger is down in Draw mode: Undo and Redo wait for it (spec P2-05 → Interactions).
    private var strokeActive = false
    private var drawSessionStrokes = 0
    // The blank route found its draft already saved: it edits that draft, it isn't a new blank any more.
    private var restoredBlank = false
    private var nextToastId = 0L

    // Typing (spec P2-03 → Typing): the words in the field now, and the last style used in this visit (a new text takes it).
    private val captionMeasure = CaptionBlockMeasure { text, style, width, height, look ->
        measureCaption(text, style, width, height, look)
    }
    private var nextEntrySerial = 0L
    // The format's text place being typed, so Next knows where to go on (L-23); null for any other typing.
    private var entrySlot: FormatSlot? = null
    private var looksClosed = false
    // What to change first (L-25): the list, the place being typed, and what was typed in each place, to go on from there on a second tap.
    private var quickFill: QuickFill? = null
    private var quickTyping: QuickSlot.Words? = null
    private val quickTyped = HashMap<String, String>()
    private var entryText = ""
    private var lastStyle: CaptionStyle = CaptionCatalog.defaultStyle

    // The Export sheet (spec P2-08); it follows the app-scope export from the start, so a save finished while the screen was away still opens the Exported screen.
    private val exportHost = object : PhotoExportHost {
        override fun currentProject(): Project? = this@PhotoEditorViewModel.currentProject()

        override fun updateUiState(transform: (PhotoEditorUiState) -> PhotoEditorUiState) = updateState(transform)

        override val uiState: PhotoEditorUiState get() = state.value

        override fun showToast(message: PhotoToastMessage, spokenOnly: Boolean) = this@PhotoEditorViewModel.showToast(message, spokenOnly)

        override fun commitTyping() = commitEntry()
    }
    private val export = PhotoExportControl(viewModelScope, exportPhoto, exportFacts, removeWatermark, exportHost)

    // The Stickers sheet (spec P4-12): the shared sheet's lists, import and delete; landing is this editor's.
    private val stickerSheet = StickerSheetController(
        object : StickerSheetHost {
            override val scope = viewModelScope
            override val editor = ProjectType.PHOTO
            override var sheet: StickerSheetUi?
                get() = state.value.stickerSheet
                set(value) = updateState { it.copy(stickerSheet = value) }

            override fun openFilePicker() = updateState { it.copy(stickerPickRequest = it.stickerPickRequest + 1) }

            override fun land(media: MediaRef, source: String, packId: String?) = landSticker(media)
        },
        projectId,
        stickerUseCases,
    )

    // Make it a video meme (spec P2-10): converts the draft as it is at the tap; the photo draft stays.
    private val makeVideo = MakeVideoControl(
        viewModelScope,
        makeVideoMeme,
        object : MakeVideoHost {
            override fun currentProject(): Project? = this@PhotoEditorViewModel.currentProject()

            override fun updateUiState(transform: (PhotoEditorUiState) -> PhotoEditorUiState) = updateState(transform)

            override val uiState: PhotoEditorUiState get() = state.value

            override fun showToast(message: PhotoToastMessage) = this@PhotoEditorViewModel.showToast(message)

            override fun commitTyping() = commitEntry()

            override fun saveNow() {
                editSession?.saveNow()
            }
        },
    )

    init {
        viewModelScope.launch { manageLooks.observe().collect { saved -> updateState { it.copy(importedLooks = saved.toImmutableList()) } } }
        export.follow()
        addCloseable(AutoCloseable { export.release() })
        updateState { it.copy(photoImport = ProjectImportUi(pick.state), captionMeasure = PhotoCaptionMeasure(measureCaption)) }
        viewModelScope.launch {
            // The caption fonts load first, so every text's box is measured with the real fonts.
            prepareCaptions()
            // Before the draft shows, so no tool comes or goes while someone edits.
            val hidden = hiddenTools().toImmutableSet()
            updateState { it.copy(hiddenTools = hidden) }
            when (val opened = openProject()) {
                is Outcome.Success -> if (opened.value.photo != null) startEditing(opened.value) else couldntOpen()
                // A damaged draft, one from a newer app, or one deleted meanwhile: the app says "This draft can't be opened".
                is Outcome.Failure -> couldntOpen()
            }
        }
    }

    // A blank route carries its project id. After the process was killed with the app in the background, the saved draft (a
    // text was added) opens first; a blank canvas that was never saved starts again as a new one, never a second draft.
    private suspend fun openProject(): Outcome<Project> {
        if (!newBlank) return openPhotoDraft(projectId)
        val saved = openPhotoDraft(projectId)
        if (saved is Outcome.Success && saved.value.photo != null) {
            restoredBlank = true
            return saved
        }
        return Outcome.Success(createPhotoProject().copy(id = projectId))
    }

    override fun onIntent(intent: PhotoEditorIntent) {
        if (intent.switchableTool?.let { it in state.value.hiddenTools } == true) return
        when (intent) {
            // Export ends Draw mode as Done does and closes an open panel as Done does, then opens the sheet (spec P2-08 → Entry).
            PhotoEditorIntent.ExportTool -> {
                drawDone()
                closePanel()
                export.open()
            }
            is PhotoEditorIntent.Export -> export.onIntent(intent.intent)
            PhotoEditorIntent.ExportedScreenOpened -> updateState { it.copy(openExportedScreen = false) }
            PhotoEditorIntent.MakeVideo -> makeVideo.start()
            PhotoEditorIntent.VideoMemeOpened -> makeVideo.opened()
            PhotoEditorIntent.Undo -> undo()
            PhotoEditorIntent.Redo -> redo()
            // Close commits and closes while typing (spec P2-03 → Typing).
            PhotoEditorIntent.Close -> { commitEntry(); requestClose() }
            PhotoEditorIntent.Back -> goBack()
            is PhotoEditorIntent.OpenCrop -> openCrop(intent.layerId)
            is PhotoEditorIntent.CropDone -> applyCrop(intent.edit)
            is PhotoEditorIntent.OpenEditPhoto -> openEditPhoto(intent.layerId)
            is PhotoEditorIntent.SetFilter -> restyleImage(PhotoEdit.FILTER, filter = intent.id ?: NO_FILTER) { it.copy(filter = intent.id?.let { id -> FilterRef(id) }) }
            is PhotoEditorIntent.SetFilterIntensity -> restyleImage(PhotoEdit.FILTER, filter = null) { edit -> edit.filter?.let { edit.copy(filter = it.copy(intensity = intent.intensity.coerceIn(0f, 1f))) } ?: edit }
            is PhotoEditorIntent.SetAdjust -> restyleImage(PhotoEdit.ADJUST, isAuto = intent.isAuto) { it.copy(adjust = intent.adjust) }
            is PhotoEditorIntent.LookFilePicked -> importLook(intent.origin)
            is PhotoEditorIntent.LookRemoved -> removeLook(intent.id)
            is PhotoEditorIntent.SetDeepFry -> restyleImage(PhotoEdit.DEEP_FRY) { it.copy(deepFry = intent.amount.coerceIn(0f, 1f)) }
            is PhotoEditorIntent.ResetEditTab -> resetEditTab(intent.tab)
            is PhotoEditorIntent.OpenEffects -> openEditPhoto(intent.layerId, PhotoPanel.EFFECTS)
            is PhotoEditorIntent.SetEffect -> restyleImage(PhotoEdit.EFFECT) { it.copy(effect = intent.id?.let { id -> effectOf(id, it.effect) }) }
            is PhotoEditorIntent.SetEffectIntensity -> restyleImage(PhotoEdit.EFFECT) { it.copy(effect = it.effect?.copy(intensity = intent.intensity.coerceIn(0f, 1f))) }
            is PhotoEditorIntent.SetEffectSpot -> restyleImage(PhotoEdit.EFFECT) { it.copy(effect = it.effect?.copy(spot = intent.spot)) }
            is PhotoEditorIntent.LookForHead -> lookForHead(intent)
            is PhotoEditorIntent.OpenFaces -> openEditPhoto(intent.layerId, PhotoPanel.FACE)
            is PhotoEditorIntent.LookForFaces -> lookForFaces(intent)
            is PhotoEditorIntent.ChooseFace -> updateState { it.copy(chosenFace = intent.face) }
            is PhotoEditorIntent.SetFaces -> restyleImage(PhotoEdit.FACE, what = intent.what) { it.withFaces(intent.faces) }
            is PhotoEditorIntent.OpenLight -> {
                updateState { it.copy(chosenLamp = 0) }
                openEditPhoto(intent.layerId, PhotoPanel.LIGHT)
            }
            is PhotoEditorIntent.ChooseLamp -> updateState { it.copy(chosenLamp = intent.lamp) }
            is PhotoEditorIntent.SetLight -> restyleImage(PhotoEdit.LIGHT, what = intent.what) { it.copy(light = intent.light) }
            PhotoEditorIntent.CropClosed -> updateState { it.copy(cropLayerId = null) }
            is PhotoEditorIntent.OpenCutOut -> openCutOut(intent.layerId)
            PhotoEditorIntent.CutOutRetry -> state.value.cutOut?.let { startSegmenting(it.layerId) }
            is PhotoEditorIntent.CutOutApply -> applyCutOut(intent.strokes, intent.softness, intent.body)
            PhotoEditorIntent.CutOutRemove -> removeCutOut()
            PhotoEditorIntent.OpenStickers -> openStickers()
            PhotoEditorIntent.OpenStickerPacks -> openStickerPacks()
            PhotoEditorIntent.StickerPacksOpened -> updateState { it.copy(openStickerPacks = false) }
            is PhotoEditorIntent.StickerSheet -> stickerSheet.onAction(intent.action)
            PhotoEditorIntent.StickersEmptyAction -> stickersEmptyAction()
            PhotoEditorIntent.CutOutInertTapped -> explainInertCutOut()
            is PhotoEditorIntent.CutOutSaveSticker -> saveCutOutSticker(intent)
            PhotoEditorIntent.CutOutClosed -> closeCutOut()
            is PhotoEditorIntent.OpenPictureTool -> openPictureTool(intent.tool, intent.layerId)
            is PhotoEditorIntent.PictureToolApply -> applyPictureTool(intent.png, intent.size)
            PhotoEditorIntent.PictureToolClosed -> updateState { it.copy(pictureTool = null) }
            PhotoEditorIntent.MakeHdFailed -> {
                updateState { it.copy(pictureTool = null) }
                explain(PhotoExplanation.HD_FAILED)
            }
            PhotoEditorIntent.LeaveAnyway -> updateState { it.copy(unsavedSheetOpen = false, isClosing = true) }
            PhotoEditorIntent.StayInEditor -> updateState { it.copy(unsavedSheetOpen = false) }
            PhotoEditorIntent.DismissSaveBanner -> dismissSaveBanner()
            PhotoEditorIntent.FreeUpSpaceUnavailable -> {
                updateState { it.copy(canFreeUpSpace = false) }
                pick.onIntent(ImportIntent.FreeUpSpaceUnavailable)
            }
            PhotoEditorIntent.AppStarted -> {
                if (saveFailure != null) editSession?.saveNow()
                // Back from the storage screen or another app: the Export sheet's free-space check runs again.
                export.onIntent(PhotoExportIntent.RecheckSpace)
            }
            PhotoEditorIntent.AppStopped -> goToBackground()
            is PhotoEditorIntent.ToastTimedOut -> updateState { if (it.toast?.id == intent.id) it.copy(toast = null) else it }
            is PhotoEditorIntent.MediaMissing -> showMissing(intent.paths)
            is PhotoEditorIntent.SelectLayer -> tapLayer(intent.layerId)
            PhotoEditorIntent.ClearSelection -> select(null)
            is PhotoEditorIntent.ShowImprove -> updateState { it.copy(improveOpen = intent.open) }
            is PhotoEditorIntent.LayerGestureStarted -> startGesture(intent.layerId)
            is PhotoEditorIntent.LayerGestureEnded -> endGesture(intent.layerId, intent.transform)
            PhotoEditorIntent.LayerGestureCancelled -> gestureActive = false
            is PhotoEditorIntent.LockedLayerTouched -> explain(PhotoExplanation.LAYER_LOCKED)
            is PhotoEditorIntent.OpenPanel -> openPanel(intent.panel)
            // Done on the Divider panel also lets go of the divider (its panel is its only tool).
            PhotoEditorIntent.ClosePanel -> closePanel()
            is PhotoEditorIntent.OpacityCommitted -> setOpacity(intent.layerId, intent.opacity)
            is PhotoEditorIntent.PositionStepped -> stepPosition(intent.layerId, intent.step, intent.repeats)
            is PhotoEditorIntent.PositionStepHeld -> holdPosition(intent.layerId, intent.step, intent.repeats)
            is PhotoEditorIntent.DeleteLayer -> deleteLayer(intent.layerId)
            is PhotoEditorIntent.DuplicateLayer -> duplicateLayer(intent.layerId)
            is PhotoEditorIntent.SetLocked -> setLocked(intent.layerId, intent.locked)
            is PhotoEditorIntent.SetHidden -> setHidden(intent.layerId, intent.hidden)
            is PhotoEditorIntent.MoveLayer -> moveLayer(intent.layerId, intent.towardFront)
            is PhotoEditorIntent.ReorderLayer -> reorder(intent.layerId, intent.indexFromFront)
            // Inert while typing: the canvas mustn't change under the keyboard (spec P2-03 → Typing).
            PhotoEditorIntent.RatioPill -> if (state.value.textEntry == null && state.value.draw == null) toggleCanvasPanel()
            PhotoEditorIntent.AddText -> startNewText()
            is PhotoEditorIntent.StartLook -> startLook(intent.choice)
            PhotoEditorIntent.CloseLooks -> {
                looksClosed = true
                updateState { it.copy(looks = persistentListOf()) }
            }
            PhotoEditorIntent.TextEntryNext -> if (quickTyping != null) typeNextWords() else typeNextSlot()
            is PhotoEditorIntent.Quick -> onQuick(intent.intent)
            is PhotoEditorIntent.SetFormat -> setFormat(intent.choice)
            is PhotoEditorIntent.TapSlot -> if (intent.slot.kind == SlotKind.BUBBLE) startNewBubble(intent.slot) else startNewText(intent.slot)
            PhotoEditorIntent.AddBubble -> startNewBubble()
            is PhotoEditorIntent.TapCell -> tapCell(intent.index)
            PhotoEditorIntent.ReplaceCell -> state.value.selectedCell?.let { requestPick(PhotoPickRequest.Cell(it)) }
            PhotoEditorIntent.RemoveCell -> removeCell()
            is PhotoEditorIntent.CellViewReleased -> commitCellView(intent.index, intent.zoom, intent.centerX, intent.centerY, PhotoEdit.PANEL_PHOTO_TRANSFORM)
            is PhotoEditorIntent.CellStepped -> stepCell(intent.index, intent.step, intent.repeats, hold = false)
            is PhotoEditorIntent.CellStepHeld -> stepCell(intent.index, intent.step, intent.repeats, hold = true)
            is PhotoEditorIntent.SelectDivider -> selectDivider(intent.index)
            is PhotoEditorIntent.DividerMoved -> commit(PhotoEdit.PANELS_DIVIDER) { it.setPanelsDivider(intent.index, intent.position) }.also { updateState { s -> s.copy(heldFormat = null, gestureEndCount = s.gestureEndCount + 1) } }
            is PhotoEditorIntent.DividerStepped -> stepDivider(intent.index, intent.direction, intent.repeats, hold = false)
            is PhotoEditorIntent.DividerStepHeld -> stepDivider(intent.index, intent.direction, intent.repeats, hold = true)
            is PhotoEditorIntent.DividerEven -> evenDivider(intent.index)
            is PhotoEditorIntent.SetPanelCount -> setPanelsLayoutTo(intent.count, null)
            is PhotoEditorIntent.SetPanelFamily -> setPanelsLayoutTo(null, intent.family)
            PhotoEditorIntent.MakePanelsEven -> commit(PhotoEdit.PANELS_LAYOUT) { it.makePanelsEven() }
            is PhotoEditorIntent.SetBubbleShape -> restyleBubble(PhotoEdit.BUBBLE_SHAPE) { project, id -> project.setBubbleShape(id, intent.shape) }
            is PhotoEditorIntent.SetBubbleFill -> restyleBubble(PhotoEdit.BUBBLE_FILL) { project, id -> project.setBubbleFill(id, ArgbColor(intent.argb)) }
            is PhotoEditorIntent.TailMoved -> moveTail(intent.layerId, intent.tailX, intent.tailY)
            is PhotoEditorIntent.TailStepped -> stepTail(intent.layerId, intent.step, intent.repeats)
            is PhotoEditorIntent.TailStepHeld -> holdTail(intent.layerId, intent.step, intent.repeats)
            is PhotoEditorIntent.ResetTail -> resetTail(intent.layerId)
            PhotoEditorIntent.EditText -> editSelectedText()
            is PhotoEditorIntent.TextEntryChanged -> entryText = intent.text
            PhotoEditorIntent.TextEntryDone -> commitEntry()
            is PhotoEditorIntent.SetTextFont -> restyle(PhotoEdit.TEXT_FONT, font = intent.fontId) { it.copy(fontId = intent.fontId) }
            is PhotoEditorIntent.SetTextColor -> restyle(PhotoEdit.TEXT_COLOR) { it.copy(color = ArgbColor(intent.argb)) }
            is PhotoEditorIntent.SetTextOutline -> restyle(PhotoEdit.TEXT_OUTLINE) { it.copy(outlineColor = intent.argb?.let(::ArgbColor)) }
            is PhotoEditorIntent.SetTextShadow -> restyle(PhotoEdit.TEXT_SHADOW) { it.copy(shadow = intent.shadow) }
            is PhotoEditorIntent.SetTextBox -> restyle(PhotoEdit.TEXT_BOX) { it.copy(box = intent.box) }
            is PhotoEditorIntent.SetTextAlign -> restyle(PhotoEdit.TEXT_ALIGN) { it.copy(align = intent.align) }
            is PhotoEditorIntent.SetTextShape -> setTextShape(intent.slider, intent.value)
            is PhotoEditorIntent.SetCanvasRatio -> setRatio(intent.ratio)
            is PhotoEditorIntent.CanvasStepped -> stepRatio(intent.step, intent.repeats)
            is PhotoEditorIntent.CanvasStepHeld -> holdRatio(intent.step, intent.repeats)
            is PhotoEditorIntent.SetCanvasBackground -> setBackground(intent.argb)
            PhotoEditorIntent.AddCensor -> addCensor()
            is PhotoEditorIntent.SetCensorMode -> setCensorMode(intent.mode)
            is PhotoEditorIntent.SetCensorShape -> setCensorShape(intent.shape)
            is PhotoEditorIntent.SetCensorStrength -> setCensorStrength(intent.layerId, intent.strength)
            is PhotoEditorIntent.CensorResized -> resizeCensor(intent.layerId, intent.widthS, intent.heightS, intent.transform)
            is PhotoEditorIntent.CensorSizeStepped -> stepCensorSize(intent.layerId, intent.widthSteps, intent.heightSteps)
            PhotoEditorIntent.OpenDraw -> openDraw()
            PhotoEditorIntent.DrawDone -> drawDone()
            is PhotoEditorIntent.SetEraser -> updateState { it.copy(brush = it.brush.copy(erasing = intent.erasing)) }
            is PhotoEditorIntent.SetBrushColor -> updateState { it.copy(brush = it.brush.copy(colorIndex = intent.index.coerceIn(CaptionCatalog.palette.indices))) }
            is PhotoEditorIntent.SetBrushSize -> setBrushSize(intent.index)
            PhotoEditorIntent.StrokeStarted -> strokeActive = true
            PhotoEditorIntent.StrokeCancelled -> strokeActive = false
            is PhotoEditorIntent.StrokeFinished -> finishStroke(intent)
            PhotoEditorIntent.PickBackgroundImage -> requestPick(PhotoPickRequest.Background)
            PhotoEditorIntent.AddPhoto -> requestPick(PhotoPickRequest.AddLayer)
            PhotoEditorIntent.RemoveBackgroundImage -> removeBackgroundImage()
            PhotoEditorIntent.PickerOpened -> updateState { it.copy(pickRequest = null) }
            PhotoEditorIntent.PickerUnavailable -> pickerUnavailable()
            is PhotoEditorIntent.PhotoPicked -> onPhotoPicked(intent.request, intent.items)
            is PhotoEditorIntent.Import -> pick.onIntent(intent.intent)
            PhotoEditorIntent.PickAgain -> pickAgain()
        }
    }

    private fun startEditing(project: Project) {
        val session = startEditSession(project, if (newBlank && !restoredBlank) ProjectSource.BLANK else null)
        addCloseable(session)
        // The drafts list's cover follows the lowest image layer; it's checked as the editor goes, after the last save starts.
        addCloseable(AutoCloseable { currentProject()?.takeUnless { it.isEmptyDraft() }?.let { updateDraftThumbnail(it) } })
        editSession = session
        draftOpened.complete(Unit)
        quickFill = quickFills.take(projectId)
        showEditState(session.state.value)
        if (project.hasUnknownParts()) showToast(PhotoToastMessage.Explain(PhotoExplanation.NEWER_PARTS))
        // Only the words change in most memes, so typing them is the first thing that happens.
        quickFill?.takeIf { it.typesAtOnce }?.slots?.firstNotNullOfOrNull { it as? QuickSlot.Words }?.let(::typeWords)
        viewModelScope.launch { session.state.collect(::showEditState) }
    }

    private fun couldntOpen() = updateState { it.copy(isClosing = true, couldntOpen = true) }

    private fun showEditState(edit: ProjectEditState) {
        if (edit.project !== shownProject) showProject(edit.project)
        showSaveState(edit.saveFailure)
        updateState { it.copy(canUndo = edit.canUndo, canRedo = edit.canRedo) }
    }

    private fun showProject(project: Project) {
        shownProject = project
        val canvasSize = project.canvas.size()
        val layers = project.layers().map { it.toUi(canvasSize) { text, style, w, h, look -> measureCaption(text, style, w, h, look) } }.toImmutableList()
        val ids = layers.map { it.id }.toSet()
        updateState { state ->
            // The selection outlives edits, undo and redo while its layer exists; a panel about a layer goes with it.
            val selected = state.selectedLayerId?.takeIf { it in ids }
            val panel = state.panel?.takeUnless { it.needsSelection && selected == null }
            state.copy(
                scene = SceneUi(project.canvas, project.layers().toImmutableList(), project.photo?.format),
                layers = layers,
                hadLayers = state.hadLayers || layers.isNotEmpty(),
                format = project.photo?.format,
                emptySlots = project.photo?.format.emptySlots(canvasSize, project.layers()).toImmutableList(),
                looks = if (state.scene?.canvas == project.canvas && state.scene.layers == project.layers() && state.scene.format == project.photo?.format) state.looks else looksOf(project),
                quickFill = quickFillOf(project, state.quickFill?.choosingFor),
                formatHintRoom = photoLeavesRoom(project),
                backgroundShows = project.photoBackgroundShows(),
                backgroundMissing = project.backgroundImage()?.cachedCopyPath?.let { it == missingBackgroundPath } == true,
                selectedLayerId = selected,
                panel = panel,
                canvasPanel = if (panel == PhotoPanel.CANVAS) state.canvasPanel else null,
                missingLayerIds = state.missingLayerIds.filter { it in ids }.toImmutableSet(),
                selectedCell = state.selectedCell?.takeIf { cell -> (project.photo?.format as? PanelsFormat)?.cells?.getOrNull(cell)?.source != null },
                selectedDivider = state.selectedDivider?.takeIf { divider -> (project.photo?.format as? PanelsFormat)?.dividerPositions()?.let { divider < it.size } == true },
                missingCells = state.missingCells.filter { cell -> (project.photo?.format as? PanelsFormat)?.cells?.getOrNull(cell)?.source != null }.toImmutableSet(),
            )
        }
        updateState { state ->
            val canvasPanel = state.canvasPanel ?: return@updateState state
            val terms = canvasPanel.customTerms ?: return@updateState state
            val shown = customTermsAfterChange(project.canvas, terms)
            if (shown == terms) state else state.copy(canvasPanel = canvasPanel.copy(customTerms = shown, heldTerms = null))
        }
    }

    // Selection --------------------------------------------------------------------------------------------------

    // A tap on the selected text opens typing (spec P2-03 → Gestures), only with no panel open; locked, it explains instead.
    private fun tapLayer(layerId: String) {
        val current = state.value
        val layer = layerOf(layerId)
        if ((layer?.kind == LayerKind.TEXT || layer?.kind == LayerKind.BUBBLE) && current.selectedLayerId == layerId && current.panel == null && current.textEntry == null) {
            return editSelectedText()
        }
        select(layerId)
    }

    private fun select(layerId: String?) = updateState { state ->
        val selected = layerId?.takeIf { id -> state.layers.any { it.id == id } }
        state.copy(
            selectedLayerId = selected,
            selectedCell = null,
            selectedDivider = null,
            improveOpen = state.improveOpen && selected == state.selectedLayerId,
            panel = state.panel?.takeUnless { (it.needsSelection && selected == null) || (selected != null && it.isPanelsPanel) },
        )
    }

    private fun startGesture(layerId: String) {
        gestureActive = true
        if (state.value.selectedLayerId != layerId) select(layerId)
    }

    private fun endGesture(layerId: String, transform: Transform) {
        gestureActive = false
        val tool = if (layerOf(layerId)?.kind == LayerKind.TEXT) PhotoEdit.TRANSFORM_TEXT else PhotoEdit.TRANSFORM
        editLayer(tool) { it.setLayerTransform(layerId, transform) }
        // Even when nothing changed (locked, same place), the stage lets go of the layer it held.
        updateState { it.copy(gestureEndCount = it.gestureEndCount + 1) }
    }

    // Drawing (spec P2-05) -------------------------------------------------------------------------------------------

    /**
     * Opens Draw mode. A selected drawing layer gets the new strokes; with any other selection or none, the first stroke makes a
     * new drawing layer. Nothing is created here, so opening and leaving with no stroke leaves no layer and no step.
     */
    private fun openDraw() {
        val current = state.value
        if (current.draw != null || current.textEntry != null || current.cropLayerId != null || current.cutOut != null || current.pictureTool != null) return
        val drawing = current.selectedLayer?.takeIf { it.kind == LayerKind.DRAWING }
        if (drawing?.locked == true) return explain(PhotoExplanation.LAYER_LOCKED)
        drawSessionStrokes = 0
        updateState {
            it.copy(
                draw = DrawModeUi(Uuid.random().toString()),
                selectedLayerId = drawing?.id,
                selectedCell = null,
                selectedDivider = null,
                panel = null,
                canvasPanel = null,
            )
        }
        showToast(PhotoToastMessage.DrawMode, spokenOnly = true)
    }

    // Done on the Divider panel also lets go of the divider (its panel is its only tool).
    private fun closePanel() {
        if (state.value.panel == null) return
        updateState { it.copy(panel = null, canvasPanel = null, selectedDivider = if (it.panel == PhotoPanel.DIVIDER) null else it.selectedDivider) }
    }

    private fun drawDone() {
        if (state.value.draw == null) return
        strokeActive = false
        updateState { it.copy(draw = null) }
        if (drawSessionStrokes > 0) showToast(PhotoToastMessage.DrawSaved, spokenOnly = true)
    }

    private fun setBrushSize(index: Int) {
        val size = index.coerceIn(DrawCatalog.BRUSH_SIZES.indices)
        updateState { it.copy(brush = if (it.brush.erasing) it.brush.copy(eraserSizeIndex = size) else it.brush.copy(brushSizeIndex = size)) }
    }

    /** One stroke, one step (an undo of the stroke that made the layer removes the layer). Explains instead when it can't be added. */
    private fun finishStroke(stroke: PhotoEditorIntent.StrokeFinished) {
        strokeActive = false
        val draw = state.value.draw ?: return
        val result = arrayOfNulls<StrokeResult>(1)
        val mode = if (stroke.erasing) StrokeMode.ERASE else StrokeMode.DRAW
        val color = if (stroke.erasing) null else CaptionCatalog.palette[stroke.colorIndex.coerceIn(CaptionCatalog.palette.indices)]
        commit(if (stroke.erasing) PhotoEdit.ERASE_STROKE else PhotoEdit.DRAW_STROKE) { project ->
            val added = project.addStroke(stroke.layerId, draw.newLayerId, mode, color, stroke.widthS, stroke.xs, stroke.ys, stroke.count)
            result[0] = added
            (added as? StrokeResult.Added)?.project ?: project
        }
        val outcome = result[0]
        when (outcome) {
            is StrokeResult.Added -> {
                drawSessionStrokes++
                // The stroke stays on the stage until the project has it; a new layer is selected and the next new one gets a fresh id.
                updateState { it.copy(draw = DrawModeUi(Uuid.random().toString())) }
                select(outcome.layerId)
                if (outcome.truncated) explain(PhotoExplanation.DRAW_FULL)
            }
            StrokeResult.Locked -> explain(PhotoExplanation.LAYER_LOCKED)
            StrokeResult.NothingToErase -> explain(PhotoExplanation.DRAW_NOTHING)
            StrokeResult.Full -> explain(PhotoExplanation.DRAW_FULL)
            null -> Unit
        }
        // A stroke that was refused leaves nothing for the project to show: the stage lets go of it now.
        if (outcome !is StrokeResult.Added) updateState { it.copy(gestureEndCount = it.gestureEndCount + 1) }
    }

    // Censor (spec P2-05 → The censor layer) --------------------------------------------------------------------------

    private fun censorModeTool(mode: CensorMode): EditorTool = when (mode) {
        CensorMode.BLUR -> EditorTool.CENSOR_BLUR
        CensorMode.PIXELATE -> EditorTool.CENSOR_PIXELATE
        CensorMode.BAR -> EditorTool.CENSOR_BAR
    }

    private fun selectedCensorId(): String? = state.value.selectedLayer?.takeIf { it.kind == LayerKind.CENSOR }?.id

    /** A new censor in the middle (Pixelate, 50%), selected, with its panel open: one step "Add censor", logged as its mode. */
    private fun addCensor() {
        if (state.value.draw != null || state.value.textEntry != null || state.value.cropLayerId != null) return
        val id = Uuid.random().toString()
        if (!commit(PhotoEdit.ADD_CENSOR, loggedAs = listOf(censorModeTool(CensorCatalog.DEFAULT_MODE))) { it.addCensorLayer(id) }) return
        select(id)
        updateState { it.copy(panel = PhotoPanel.CENSOR) }
        showToast(PhotoToastMessage.CensorAdded, spokenOnly = true)
    }

    private fun setCensorMode(mode: CensorMode) {
        val id = selectedCensorId() ?: return
        editLayer(PhotoEdit.CENSOR_MODE, loggedAs = listOf(censorModeTool(mode))) { it.setCensorMode(id, mode) }
    }

    private fun setCensorShape(shape: CensorShape) {
        val id = selectedCensorId() ?: return
        editLayer(PhotoEdit.CENSOR_SHAPE) { it.setCensorShape(id, shape) }
    }

    private fun setCensorStrength(layerId: String, strength: Float) {
        editLayer(PhotoEdit.CENSOR_STRENGTH) { it.setCensorStrength(layerId, strength) }
        updateState { it.copy(gestureEndCount = it.gestureEndCount + 1) }
    }

    private fun resizeCensor(layerId: String, widthS: Float, heightS: Float, transform: Transform) {
        editLayer(PhotoEdit.TRANSFORM) { it.setCensorSize(layerId, widthS, heightS, transform) }
        updateState { it.copy(gestureEndCount = it.gestureEndCount + 1) }
    }

    /** Width and Height taps (spec → The Position panel for a censor): at a limit they explain, with no step. */
    private fun stepCensorSize(layerId: String, widthSteps: Int, heightSteps: Int) {
        val censor = layerOf(layerId)?.censor ?: return
        if (layerOf(layerId)?.locked == true) return explain(PhotoExplanation.LAYER_LOCKED)
        val width = (censor.widthS + widthSteps * CensorCatalog.SIZE_STEP_S).coerceIn(CensorCatalog.SIZE_RANGE)
        val height = (censor.heightS + heightSteps * CensorCatalog.SIZE_STEP_S).coerceIn(CensorCatalog.SIZE_RANGE)
        if (width == censor.widthS && height == censor.heightS) {
            explain(if (widthSteps + heightSteps < 0) PhotoExplanation.CENSOR_MIN else PhotoExplanation.CENSOR_MAX)
        } else {
            editLayer(PhotoEdit.POSITION) { it.setCensorSize(layerId, width, height) }
        }
        updateState { it.copy(gestureEndCount = it.gestureEndCount + 1) }
    }

    // Layer tools -------------------------------------------------------------------------------------------------

    private fun setOpacity(layerId: String, opacity: Float) {
        val changed = editLayer(PhotoEdit.OPACITY) { it.setLayerOpacity(layerId, opacity) }
        updateState { it.copy(gestureEndCount = it.gestureEndCount + 1) }
        // A refusal has already explained itself; the spoken result would replace that toast.
        if (changed) showToast(PhotoToastMessage.OpacityChanged((opacity * PERCENT).roundToInt()), spokenOnly = true)
    }

    /** One Position tap, or a held arrow's release: one step, or an explanation at a limit (spec → Position panel). */
    private fun stepPosition(layerId: String, step: PositionStep, repeats: Int) {
        val layer = layerOf(layerId) ?: return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        val stepped = layer.transform.steppedBy(step, repeats, ladderOf(layer))
        if (stepped == null) return explain(explanationOf(step.limit))
        if (!editLayer(if (layer.kind == LayerKind.TEXT) PhotoEdit.POSITION_TEXT else PhotoEdit.POSITION) { it.setLayerTransform(layerId, stepped) }) {
            updateState { it.copy(held = null) }
            return
        }
        updateState { it.copy(held = null) }
        // The result is spoken, never only seen (P1-10 review P3).
        val result = if (step.changesPlace) {
            PhotoToastMessage.PositionMoved((stepped.centerX * PERCENT).roundToInt(), (stepped.centerY * PERCENT).roundToInt())
        } else {
            PhotoToastMessage.PositionTransformed((stepped.scale * PERCENT).roundToInt(), stepped.rotationDegrees.roundToInt())
        }
        showToast(result, spokenOnly = true)
    }

    /** A held Move arrow: the layer shows [repeats] steps along; the release commits. Nothing is committed here. */
    private fun holdPosition(layerId: String, step: PositionStep, repeats: Int) {
        val layer = layerOf(layerId)?.takeUnless { it.locked } ?: return
        val stepped = layer.transform.steppedBy(step, repeats, ladderOf(layer)) ?: return
        updateState { it.copy(held = HeldTransform(layerId, stepped)) }
    }

    private fun deleteLayer(layerId: String) {
        val position = positionOf(layerId)
        if (editLayer(PhotoEdit.DELETE) { it.deleteLayer(layerId) }) announce(PhotoEdit.DELETE, position.first, position.second)
    }

    private fun duplicateLayer(layerId: String) {
        val layer = layerOf(layerId) ?: return
        if (layer.id in state.value.missingLayerIds) return explain(PhotoExplanation.LAYER_MISSING)
        val newId = Uuid.random().toString()
        if (!commit(PhotoEdit.DUPLICATE) { it.duplicateLayer(layerId, newId) }) return
        select(newId)
        val position = positionOf(newId)
        announce(PhotoEdit.DUPLICATE, position.first, position.second)
    }

    private fun setLocked(layerId: String, locked: Boolean) {
        val edit = if (locked) PhotoEdit.LOCK else PhotoEdit.UNLOCK
        if (commit(edit) { it.setLayerLocked(layerId, locked) }) positionOf(layerId).let { announce(edit, it.first, it.second) }
    }

    private fun setHidden(layerId: String, hidden: Boolean) {
        val edit = if (hidden) PhotoEdit.HIDE else PhotoEdit.SHOW
        if (commit(edit) { it.setLayerHidden(layerId, hidden) }) positionOf(layerId).let { announce(edit, it.first, it.second) }
    }

    private fun moveLayer(layerId: String, towardFront: Boolean) {
        val moved = editLayer(PhotoEdit.REORDER) { if (towardFront) it.moveLayerUp(layerId) else it.moveLayerDown(layerId) }
        if (moved) positionOf(layerId).let { showToast(PhotoToastMessage.LayerOrder(it.first, it.second), spokenOnly = true) }
    }

    private fun reorder(layerId: String, indexFromFront: Int) {
        if (editLayer(PhotoEdit.REORDER) { it.reorderLayer(layerId, indexFromFront) }) {
            positionOf(layerId).let { showToast(PhotoToastMessage.LayerOrder(it.first, it.second), spokenOnly = true) }
        }
    }

    // Text (spec P2-03) ---------------------------------------------------------------------------------------------

    /**
     * The Text tool: typing a new text. While a format with text slots is active it goes in [slot], or the format's first empty
     * text slot, with the slot's style and size (Classic's slots keep the last style used); otherwise in the last style at the
     * first free landing slot (top, bottom, middle).
     */
    private fun startNewText(slot: FormatSlot? = null) {
        val project = currentProject() ?: return
        if (state.value.textEntry != null) return
        val inSlot = slot ?: project.nextTextSlot()
        val transform = if (inSlot != null) Transform(inSlot.centerX, inSlot.centerY, inSlot.scale) else Transform(centerX = 0.5f, centerY = project.photoTextLandingCenterY())
        entryText = ""
        entrySlot = inSlot
        updateState {
            it.copy(
                textEntry = TextEntryUi(
                    nextEntrySerial++, itemId = null, initialText = "", inSlot?.style ?: lastStyle, transform,
                    slotLabel = inSlot?.let { slot -> typingLabel(slot.id) },
                    hasNext = inSlot != null && project.slotAfter(inSlot) != null,
                    offersStarters = inSlot == null || inSlot == project.textSlots().first(),
                ),
                panel = null, canvasPanel = null,
            )
        }
    }

    private fun Project.textSlots(): List<FormatSlot> = photo?.format.slots(canvas.size()).filter { it.kind == SlotKind.TEXT }

    private fun Project.slotAfter(slot: FormatSlot): FormatSlot? =
        textSlots().dropWhile { it.id != slot.id }.drop(1).firstOrNull { !it.isFilledBy(layers()) }

    /** Next or Skip (L-23): the words go in as Done puts them, then the format's next empty place is typed. */
    private fun typeNextSlot() {
        val typed = entrySlot
        commitEntry()
        val next = typed?.let { currentProject()?.slotAfter(it) } ?: return
        select(null)
        startNewText(next)
    }

    // What to change first (spec L-23 → L-25) -----------------------------------------------------------------------

    private fun onQuick(intent: QuickFillIntent) {
        val fill = quickFill ?: return
        val choosing = state.value.quickFill?.choosingFor
        when (intent) {
            is QuickFillIntent.Words -> fill.slots.firstNotNullOfOrNull { slot -> (slot as? QuickSlot.Words)?.takeIf { it.itemId == intent.itemId } }?.let(::typeWords)
            is QuickFillIntent.Picture -> if (fill.cast.isEmpty()) requestPick(PhotoPickRequest.Swap(intent.itemId)) else showChoicesFor(intent.itemId)
            QuickFillIntent.OwnPhoto -> choosing?.let { requestPick(PhotoPickRequest.Swap(it)) }
            is QuickFillIntent.Cast -> if (choosing != null) fill.cast.getOrNull(intent.index)?.let { swap(choosing, it) }
            QuickFillIntent.BackToChips -> showChoicesFor(null)
            QuickFillIntent.Close -> {
                quickFill = null
                updateState { it.copy(quickFill = null) }
            }
        }
    }

    private fun showChoicesFor(itemId: String?) = updateState { it.copy(quickFill = it.quickFill?.copy(choosingFor = itemId)) }

    private fun swap(itemId: String, photo: MediaRef): Boolean = commit(PhotoEdit.REPLACE_PHOTO) { it.swapPicture(itemId, photo) }

    private fun quickFillOf(project: Project, choosingFor: String?): QuickFillUi? {
        val fill = quickFill ?: return null
        val chips = fill.slots.mapNotNull { slot ->
            when (slot) {
                is QuickSlot.Words -> project.wordsOf(slot.itemId)?.let { QuickChipUi(slot.itemId, words = it) }
                is QuickSlot.Picture -> project.pictureOf(slot.itemId)?.let { QuickChipUi(slot.itemId, picturePath = it.cachedCopyPath) }
            }
        }
        if (chips.isEmpty()) return null
        return QuickFillUi(chips.toImmutableList(), fill.cast.mapNotNull { it.cachedCopyPath }.toImmutableList(), choosingFor?.takeIf { id -> chips.any { it.itemId == id } })
    }

    /** Typing new words for [slot]: the field starts empty, or with what was typed there before, and the words on the picture stay until the first letter. */
    private fun typeWords(slot: QuickSlot.Words) {
        val project = currentProject() ?: return
        if (state.value.textEntry != null) return
        val layer = project.layers().firstOrNull { it.id == slot.itemId } ?: return
        val style = (layer as? TextLayer)?.style ?: (layer as? BubbleLayer)?.style ?: return
        val words = project.wordsOf(slot.itemId) ?: return
        entryText = quickTyped[slot.itemId].orEmpty()
        quickTyping = slot
        select(null)
        val fit = { typed: String ->
            val filled = if (typed.isBlank()) layer else layer.withWords(slot, typed, project.canvas.size(), captionMeasure)
            EntryWords(if (typed.isBlank()) words else (filled as? TextLayer)?.text ?: typed, filled.transform)
        }
        updateState {
            it.copy(
                textEntry = TextEntryUi(nextEntrySerial++, layer.id, entryText, style, layer.transform, hasNext = wordsAfter(slot) != null, sample = words.replace('\n', ' '), fit = fit),
                panel = null, canvasPanel = null,
            )
        }
    }

    private fun wordsAfter(slot: QuickSlot.Words): QuickSlot.Words? {
        val project = currentProject() ?: return null
        return quickFill?.slots.orEmpty().filterIsInstance<QuickSlot.Words>().dropWhile { it.itemId != slot.itemId }.drop(1).firstOrNull { project.wordsOf(it.itemId) != null }
    }

    private fun typeNextWords() {
        val next = quickTyping?.let(::wordsAfter)
        commitEntry()
        next?.let(::typeWords)
    }

    // Left blank, the words on the picture stay.
    private fun fillQuickWords(slot: QuickSlot.Words, typed: String) {
        if (typed.isBlank()) return
        quickTyped[slot.itemId] = typed
        commit(PhotoEdit.EDIT_TEXT) { it.fillWords(slot, typed, captionMeasure) }
    }

    /** A tile of "Start with a look": its format, then straight to the words (a bubble's, a text's) or to the second photo of Panels. */
    private fun startLook(choice: FormatChoice) {
        setFormat(choice)
        when (choice) {
            FormatChoice.PANELS -> requestPick(PhotoPickRequest.Cell(1))
            FormatChoice.BUBBLES -> startNewBubble()
            else -> startNewText()
        }
    }

    // The photo in each format, with a text where its words go. Only for a photo nothing was done to yet: any layer that isn't a photo, or a format, ends it.
    private fun looksOf(project: Project): ImmutableList<LookUi> {
        val untouched = project.photo?.format == null && project.layers().isNotEmpty() && project.layers().all { it is ImageLayer }
        if (looksClosed || !untouched) return persistentListOf()
        return LOOKS.map { choice ->
            var look = project.setPhotoFormat(choice.toFormat(), restoredPhotoId = "").project
            look.photo?.format.slots(look.canvas.size()).forEach { slot ->
                look = if (slot.kind == SlotKind.BUBBLE) {
                    look.addBubbleLayer(LOOK_WORDS, BubbleLook.Default, slot.id.name)
                } else {
                    look.addTextLayer(LOOK_WORDS, slot.style ?: CaptionCatalog.defaultStyle, slot.id.name, Transform(slot.centerX, slot.centerY, slot.scale))
                }
            }
            LookUi(choice, SceneUi(look.canvas, look.layers().toImmutableList(), look.photo?.format))
        }.toImmutableList()
    }

    /** Edit text on the bar, or a tap on the selected text: typing its words. A locked text explains instead. */
    private fun editSelectedText() {
        val layer = state.value.selectedLayer?.takeIf { it.kind == LayerKind.TEXT || it.kind == LayerKind.BUBBLE } ?: return
        if (state.value.textEntry != null) return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        val text = layer.text.orEmpty()
        val style = layer.style ?: return
        entryText = text
        updateState { it.copy(textEntry = TextEntryUi(nextEntrySerial++, layer.id, text, style, layer.transform), panel = null, canvasPanel = null) }
    }

    /** Every way out of typing keeps the words (spec → Typing → commit). A blank new text adds nothing and records nothing. */
    private fun commitEntry() {
        val entry = state.value.textEntry ?: return
        val bubble = state.value.bubbleEntry
        updateState { it.copy(textEntry = null, bubbleEntry = null) }
        val text = entryText
        val layerId = entry.itemId
        val quick = quickTyping
        quickTyping = null
        when {
            quick != null -> fillQuickWords(quick, text)
            layerId != null -> commitTextEdit(layerId, text)
            bubble != null -> addNewBubble(text, entry, bubble)
            else -> addNewText(text, entry.style, entry.transform)
        }
    }

    private fun addNewText(text: String, style: CaptionStyle, transform: Transform) {
        if (text.isBlank()) return
        val newId = Uuid.random().toString()
        if (!commit(PhotoEdit.ADD_TEXT, font = style.fontId) { it.addTextLayer(text, style, newId, transform) }) return
        select(newId)
        showToast(PhotoToastMessage.TextAdded, spokenOnly = true)
    }

    // Changed words are "Edit text"; cleared to blank the layer goes, as one Delete step (undo brings it back).
    private fun commitTextEdit(layerId: String, text: String) {
        val position = positionOf(layerId)
        val edit = if (text.isBlank()) PhotoEdit.DELETE else PhotoEdit.EDIT_TEXT
        val isBubble = layerOf(layerId)?.kind == LayerKind.BUBBLE
        if (!editLayer(edit) { if (isBubble) it.editBubbleText(layerId, text) else it.editTextLayer(layerId, text) }) return
        if (edit == PhotoEdit.DELETE) {
            select(null)
            announce(PhotoEdit.DELETE, position.first, position.second)
        }
    }

    // A font, color or outline tap: one undo step, or nothing when it is the current one (spec → Style panel).
    private fun restyle(edit: PhotoEdit, font: String? = null, change: (CaptionStyle) -> CaptionStyle) {
        val layer = state.value.selectedLayer?.takeIf { it.kind == LayerKind.TEXT || it.kind == LayerKind.BUBBLE } ?: return
        val current = layer.style ?: return
        val style = change(current)
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        if (layer.kind == LayerKind.BUBBLE) {
            lastBubbleLook = lastBubbleLook.copy(style = style)
            if (style != current) editLayer(edit, font = font) { it.setBubbleStyle(layer.id, style) }
            return
        }
        lastStyle = style
        if (style == current) return
        editLayer(edit, font = font) { it.setTextLayerStyle(layer.id, style) }
    }

    // A Style slider was let go (L-44); the stage then lets go of the look it held.
    private fun setTextShape(slider: TextSlider, value: Float) {
        val edit = when (slider) {
            TextSlider.LETTER_SPACING -> PhotoEdit.TEXT_LETTER_SPACING
            TextSlider.LINE_SPACING -> PhotoEdit.TEXT_LINE_SPACING
            TextSlider.CURVE -> PhotoEdit.TEXT_CURVE
        }
        restyle(edit) { slider.setIn(it, value) }
        updateState { it.copy(gestureEndCount = it.gestureEndCount + 1) }
    }

    // Bubbles (spec P2-02 → Bubbles) --------------------------------------------------------------------------------

    private var lastBubbleLook = BubbleLook.Default

    /** The Add bubble tool, or a tap on the bubble slot's hint: typing a new bubble at the first free landing slot (or in [slot]), in the last bubble look. */
    private fun startNewBubble(slot: FormatSlot? = null) {
        val project = currentProject() ?: return
        if (state.value.textEntry != null) return
        val transform = Transform(centerX = 0.5f, centerY = slot?.centerY ?: project.bubbleLandingCenterY())
        entryText = ""
        updateState {
            it.copy(
                textEntry = TextEntryUi(nextEntrySerial++, itemId = null, initialText = "", lastBubbleLook.style, transform),
                bubbleEntry = BubbleEntryUi(lastBubbleLook.shape, lastBubbleLook.fill),
                panel = null, canvasPanel = null,
            )
        }
    }

    // A blank new bubble adds nothing; its body is measured for a thought bubble's longer default tail.
    private fun addNewBubble(text: String, entry: TextEntryUi, look: BubbleEntryUi) {
        if (text.isBlank()) return
        val canvas = currentProject()?.canvas ?: return
        val size = canvas.size()
        val block = measureCaption(text, entry.style, size.widthPx, size.heightPx, CaptionLook.Bubble)
        val body = bubbleBodySize(block.widthPx, block.heightPx, size)
        val bubbleLook = BubbleLook(look.shape, look.fill, entry.style)
        val newId = Uuid.random().toString()
        if (!commit(PhotoEdit.ADD_BUBBLE) { it.addBubbleLayer(text, bubbleLook, newId, body) }) return
        lastBubbleLook = bubbleLook
        select(newId)
        showToast(PhotoToastMessage.BubbleAdded, spokenOnly = true)
    }

    private fun restyleBubble(edit: PhotoEdit, change: (Project, String) -> LayerEdit) {
        val layer = state.value.selectedLayer?.takeIf { it.kind == LayerKind.BUBBLE } ?: return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        if (editLayer(edit) { change(it, layer.id) }) {
            val bubble = currentProject()?.layer(layer.id) as? BubbleLayer ?: return
            lastBubbleLook = lastBubbleLook.copy(shape = bubble.shape, fill = bubble.fill)
        }
    }

    // The tail handle's release: one "Tail" step.
    private fun moveTail(layerId: String, tailX: Float, tailY: Float) {
        editLayer(PhotoEdit.BUBBLE_TAIL) { it.setBubbleTail(layerId, tailX, tailY) }
        updateState { it.copy(gestureEndCount = it.gestureEndCount + 1, heldTail = null) }
    }

    /** One Tail arrow tap, or a held arrow's release: the tip moves 1% of the canvas per step, on screen; one step, or an explanation at the limit. */
    private fun stepTail(layerId: String, step: PositionStep, repeats: Int) {
        val layer = layerOf(layerId)?.takeIf { it.bubble != null } ?: return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        val tip = tailAfter(layer, step, repeats)
        updateState { it.copy(heldTail = null) }
        val bubble = layer.bubble ?: return
        if (tip == null || (tip.x == bubble.tailX && tip.y == bubble.tailY)) return explain(PhotoExplanation.LAYER_EDGE)
        editLayer(PhotoEdit.BUBBLE_TAIL) { it.setBubbleTail(layerId, tip.x, tip.y) }
    }

    private fun holdTail(layerId: String, step: PositionStep, repeats: Int) {
        val layer = layerOf(layerId)?.takeUnless { it.locked } ?: return
        val tip = tailAfter(layer, step, repeats) ?: return
        updateState { it.copy(heldTail = HeldTail(layerId, tip.x, tip.y)) }
    }

    private fun resetTail(layerId: String) {
        val layer = layerOf(layerId)?.takeIf { it.bubble != null } ?: return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        val body = layer.bubble?.let { BoxSize(it.bodyWidthPx, it.bodyHeightPx) }
        editLayer(PhotoEdit.BUBBLE_TAIL) { it.resetBubbleTail(layerId, body) }
    }

    // The tip after [repeats] steps of [step] in screen directions: the canvas-space move is turned back into the bubble's own axes.
    private fun tailAfter(layer: SceneLayerUi, step: PositionStep, repeats: Int): BubblePoint? {
        val bubble = layer.bubble ?: return null
        val canvas = currentProject()?.canvas ?: return null
        val unitX = when (step) { PositionStep.MOVE_LEFT -> -1f; PositionStep.MOVE_RIGHT -> 1f; else -> 0f }
        val unitY = when (step) { PositionStep.MOVE_UP -> -1f; PositionStep.MOVE_DOWN -> 1f; else -> 0f }
        if (unitX == 0f && unitY == 0f) return null
        val dx = unitX * repeats * PhotoFormatCatalog.TAIL_STEP_OF_CANVAS * canvas.widthPx
        val dy = unitY * repeats * PhotoFormatCatalog.TAIL_STEP_OF_CANVAS * canvas.heightPx
        val radians = -layer.transform.rotationDegrees * (kotlin.math.PI.toFloat() / 180f)
        val scale = layer.transform.scale
        val localX = (dx * kotlin.math.cos(radians) - dy * kotlin.math.sin(radians)) / scale
        val localY = (dx * kotlin.math.sin(radians) + dy * kotlin.math.cos(radians)) / scale
        if (bubble.bodyWidthPx <= 0f || bubble.bodyHeightPx <= 0f) return null
        return clampedTail(bubble.tailX + localX / bubble.bodyWidthPx, bubble.tailY + localY / bubble.bodyHeightPx)
    }

    // Meme formats (spec P2-02) ------------------------------------------------------------------------------------

    /** A tile: one "Format" step that places the main photo and keeps every layer; the active tile does nothing, records nothing. */
    private fun setFormat(choice: FormatChoice) {
        val project = currentProject() ?: return
        if (choice == project.photo?.format.toChoice()) return
        val change = project.setPhotoFormat(choice.toFormat(), Uuid.random().toString())
        if (!commit(choice.edit) { change.project }) return
        updateState { it.copy(selectedLayerId = null) }
        // The toast says photos left the meme (visible); otherwise the new format is only spoken.
        showToast(if (change.droppedPhotos) PhotoToastMessage.PanelPhotosDropped else PhotoToastMessage.FormatSet(choice), spokenOnly = !change.droppedPhotos)
    }

    // Caption bar and Demotivational: the photo is placed whole in the picture area; when it doesn't reach the area's sides the
    // canvas background shows beside it, and the panel says a taller canvas gives it more room.
    private fun photoLeavesRoom(project: Project): Boolean {
        val area = project.photo?.format.pictureArea(project.canvas.size()) ?: return false
        // The shape the photo shows, so a crop counts (spec P2-04).
        val main = project.layers().mainPhoto() ?: return false
        val photo = main.source.pixelSize?.let(main::shownSize) ?: return false
        if (photo.widthPx <= 0 || photo.heightPx <= 0) return false
        val placedWidth = photo.widthPx * minOf(area.width / photo.widthPx, area.height / photo.heightPx)
        return placedWidth < area.width * (1f - PhotoCatalog.PRESET_TOLERANCE)
    }

    // Panels (spec P2-02 → Panels) ----------------------------------------------------------------------------------

    private fun panelsOf(project: Project?): PanelsFormat? = project?.photo?.format as? PanelsFormat

    // An empty (or missing) cell opens the picker; a filled one is selected, and a layer or divider selection goes.
    private fun tapCell(index: Int) {
        val panels = panelsOf(currentProject()) ?: return
        val cell = panels.cells.getOrNull(index) ?: return
        if (cell.source == null || index in state.value.missingCells) return requestPick(PhotoPickRequest.Cell(index))
        updateState { it.copy(selectedCell = index, selectedDivider = null, selectedLayerId = null, panel = null) }
    }

    private fun selectDivider(index: Int) = updateState { it.copy(selectedDivider = index, selectedCell = null, selectedLayerId = null, panel = PhotoPanel.DIVIDER) }

    private fun removeCell() {
        val index = state.value.selectedCell ?: return
        if (commit(PhotoEdit.REMOVE_CELL_PHOTO) { it.removeCellPhoto(index) }) updateState { it.copy(selectedCell = null, panel = null) }
    }

    // A count or family tap: one "Layout" step; photos keep their numbers, a lower count drops the last ones (toast, Undo brings them back).
    private fun setPanelsLayoutTo(count: Int?, family: PanelFamily?) {
        val project = currentProject() ?: return
        val panels = panelsOf(project) ?: return
        val change = project.setPanelsLayout(count ?: panels.spec()?.cellCount ?: PanelLayouts.default.cellCount, family ?: panels.family())
        if (!commit(PhotoEdit.PANELS_LAYOUT) { change.project }) return
        if (change.droppedPhotos) showToast(PhotoToastMessage.PanelPhotosDropped)
    }

    private fun cellRectOf(project: Project, index: Int) = panelsOf(project)?.geometry(project.canvas.size())?.cells?.getOrNull(index)

    // A pan or pinch release, or a Position step: one "Panel photo" step with the view kept covering the cell.
    private fun commitCellView(index: Int, zoom: Float, centerX: Float, centerY: Float, edit: PhotoEdit): Boolean {
        val project = currentProject() ?: return false
        val cell = panelsOf(project)?.cells?.getOrNull(index) ?: return false
        val rect = cellRectOf(project, index)
        val photo = cell.source?.pixelSize
        var view = cell.copy(zoom = zoom, centerX = centerX, centerY = centerY)
        if (rect != null && photo != null) view = view.clampedToCover(rect, photo)
        updateState { it.copy(heldFormat = null, gestureEndCount = it.gestureEndCount + 1) }
        return commit(edit) { it.setCellView(index, view.zoom, view.centerX, view.centerY) }
    }

    // The cell's Position panel: Size on the zoom ladder, Move in 1% of the cell, Center. Held arrows show the result until the release.
    private fun stepCell(index: Int, step: PositionStep, repeats: Int, hold: Boolean) {
        val project = currentProject() ?: return
        val panels = panelsOf(project) ?: return
        val cell = panels.cells.getOrNull(index)?.takeIf { it.source != null } ?: return
        val rect = cellRectOf(project, index) ?: return
        val photo = cell.source?.pixelSize
        val ladder = SizeLadder(PhotoFormatCatalog.CELL_ZOOM_STEPS)
        var view = cell
        when (step) {
            PositionStep.SMALLER -> view = cell.copy(zoom = ladder.below(cell.zoom) ?: return explain(PhotoExplanation.SIZE_SMALLEST))
            PositionStep.BIGGER -> view = cell.copy(zoom = ladder.above(cell.zoom) ?: return explain(PhotoExplanation.SIZE_BIGGEST))
            PositionStep.CENTER -> view = cell.copy(centerX = 0.5f, centerY = 0.5f)
            PositionStep.MOVE_LEFT, PositionStep.MOVE_RIGHT, PositionStep.MOVE_UP, PositionStep.MOVE_DOWN -> {
                if (photo == null) return
                val picture = cell.pictureRect(rect, photo)
                val unit = PhotoFormatCatalog.CELL_MOVE_STEP_OF_CELL * repeats
                // The picture moves the way the arrow points, so its center point moves the other way.
                view = when (step) {
                    PositionStep.MOVE_LEFT -> cell.copy(centerX = cell.centerX + unit * rect.width / picture.width)
                    PositionStep.MOVE_RIGHT -> cell.copy(centerX = cell.centerX - unit * rect.width / picture.width)
                    PositionStep.MOVE_UP -> cell.copy(centerY = cell.centerY + unit * rect.height / picture.height)
                    else -> cell.copy(centerY = cell.centerY - unit * rect.height / picture.height)
                }
            }
            PositionStep.ROTATE_LEFT, PositionStep.ROTATE_RIGHT -> return
        }
        if (photo != null) view = view.clampedToCover(rect, photo)
        if (hold) {
            val shown = panels.copy(cells = panels.cells.mapIndexed { i, c -> if (i == index) view else c })
            return updateState { it.copy(heldFormat = shown) }
        }
        updateState { it.copy(heldFormat = null) }
        if (view == cell) return explain(PhotoExplanation.LAYER_EDGE)
        commit(PhotoEdit.PANEL_PHOTO_POSITION) { it.setCellView(index, view.zoom, view.centerX, view.centerY) }
    }

    private fun stepDivider(index: Int, direction: Int, repeats: Int, hold: Boolean) {
        val project = currentProject() ?: return
        val panels = panelsOf(project) ?: return
        val divider = panels.geometry(project.canvas.size())?.dividers?.firstOrNull { it.index == index } ?: return
        val moved = panels.withDivider(project.canvas.size(), index, divider.position + direction * repeats * PhotoFormatCatalog.DIVIDER_STEP_OF_EXTENT)
        if (hold) return updateState { it.copy(heldFormat = moved) }
        updateState { it.copy(heldFormat = null) }
        if (moved == panels) return explain(PhotoExplanation.LAYER_EDGE)
        commit(PhotoEdit.PANELS_DIVIDER) { it.setPanelsDivider(index, divider.position + direction * repeats * PhotoFormatCatalog.DIVIDER_STEP_OF_EXTENT) }
    }

    private fun evenDivider(index: Int) {
        val project = currentProject() ?: return
        val divider = panelsOf(project)?.geometry(project.canvas.size())?.dividers?.firstOrNull { it.index == index } ?: return
        commit(PhotoEdit.PANELS_DIVIDER) { it.setPanelsDivider(index, divider.even) }
    }

    // Panels and the canvas ---------------------------------------------------------------------------------------

    // The Crop tool (spec P2-04 → Entry and exit): a locked or missing layer explains; from the main bar it selects the main photo.
    private fun openCrop(layerId: String?) {
        val id = photoToWorkOn(layerId)?.id ?: return
        updateState { it.copy(cropLayerId = id) }
    }

    // The Remove BG tool (spec P2-07 → D2): a locked or missing layer explains; from the main bar it selects the main photo. A layer that
    // already has a cut-out opens on it; otherwise the segmenter runs at once.
    private fun openCutOut(layerId: String?) {
        val id = photoToWorkOn(layerId)?.id ?: return
        val saved = currentProject()?.cutOutOf(id)
        if (saved != null) {
            updateState { it.copy(cutOut = CutOutSessionUi(id, CutOutPhase.Ready, saved, hadCutOut = true)) }
        } else {
            startSegmenting(id)
        }
    }

    // The image layer a full screen of its own opens on, selected and with the panels closed; from the main bar (null) the main photo. A locked or missing one explains.
    private fun photoToWorkOn(layerId: String?): SceneLayerUi? {
        val id = layerId ?: currentProject()?.layers()?.mainPhoto()?.id ?: return null
        val layer = layerOf(id)?.takeIf { it.kind == LayerKind.IMAGE } ?: return null
        val problem = if (layer.locked) PhotoExplanation.LAYER_LOCKED else PhotoExplanation.LAYER_MISSING.takeIf { id in state.value.missingLayerIds }
        if (problem != null) {
            explain(problem)
            return null
        }
        select(id)
        updateState { it.copy(panel = null, canvasPanel = null) }
        return layer
    }

    private fun openPictureTool(tool: PhotoEdit, layerId: String?) {
        val layer = photoToWorkOn(layerId) ?: return
        val path = layer.path ?: return
        val size = (currentProject()?.layer(layer.id) as? ImageLayer)?.source?.pixelSize
        if (tool == PhotoEdit.MAKE_HD && size != null && max(size.widthPx, size.heightPx) > MakeHdUseCase.MOST_LONG_SIDE_PX) return explain(PhotoExplanation.HD_ALREADY)
        updateState { it.copy(pictureTool = PictureToolUi(tool, layer.id, path)) }
    }

    // The finished picture becomes a new file, and the layer shows it: one step "Erase object" (L-16) or "Make HD" (L-69). The old file stays, for Undo.
    private fun applyPictureTool(png: ByteArray?, size: PixelSize) {
        val session = state.value.pictureTool ?: return
        viewModelScope.launch {
            val path = png?.let { keepPicture(projectId, it) }
            if (state.value.pictureTool?.layerId != session.layerId) return@launch
            if (path == null) return@launch updateState { it.copy(pictureTool = it.pictureTool?.copy(failures = session.failures + 1)) }
            updateState { it.copy(pictureTool = null) }
            editLayer(session.tool) { it.setPicture(session.layerId, path, size) }
        }
    }

    // Runs the check, the model download and the segmenter for [layerId]'s picture; each end is one distinct card (spec → States).
    private fun startSegmenting(layerId: String) {
        val path = layerOf(layerId)?.path ?: return
        segmentJob?.cancel()
        updateState { it.copy(cutOut = CutOutSessionUi(layerId, CutOutPhase.Working)) }
        segmentJob = viewModelScope.launch {
            val result = removeBackground(projectId, path) { progress -> showCutOutProgress(layerId, progress) }
            // The segmenter's own end is the event, whatever the screen does next (spec → Analytics); nothing found counts as no success.
            val millis = when (result) {
                is CutOutResult.Done -> result.durationMillis
                is CutOutResult.NothingFound -> result.durationMillis
                is CutOutResult.Failed -> result.durationMillis
                CutOutResult.Cancelled -> 0L
            }
            analytics.log(AnalyticsEvent.BgRemove(ProjectType.PHOTO, result is CutOutResult.Done, millis))
            if (state.value.cutOut?.layerId != layerId) return@launch
            updateState { it.copy(cutOut = CutOutSessionUi(layerId, phaseOf(result), cutOutOf(result))) }
        }
    }

    // The mask of a finished run: the saved file, or none when nothing was found (the brush then cuts by hand from everything kept).
    private fun cutOutOf(result: CutOutResult): CutOut? = when (result) {
        is CutOutResult.Done -> CutOut(result.maskPath, result.maskSize)
        is CutOutResult.NothingFound -> CutOut(maskPath = null, maskSize = null)
        is CutOutResult.Failed, CutOutResult.Cancelled -> null
    }

    private fun showCutOutProgress(layerId: String, progress: CutOutProgress) {
        updateState { current ->
            val session = current.cutOut?.takeIf { it.layerId == layerId } ?: return@updateState current
            val phase = when (progress) {
                is CutOutProgress.Preparing -> CutOutPhase.Preparing(progress.fraction, (session.phase as? CutOutPhase.Preparing)?.slow == true)
                CutOutProgress.TakingLonger -> CutOutPhase.Preparing((session.phase as? CutOutPhase.Preparing)?.fraction, slow = true)
                CutOutProgress.Working -> CutOutPhase.Working
            }
            current.copy(cutOut = session.copy(phase = phase))
        }
    }

    private fun phaseOf(result: CutOutResult): CutOutPhase = when (result) {
        is CutOutResult.Done -> CutOutPhase.Ready
        is CutOutResult.NothingFound -> CutOutPhase.NothingFound
        CutOutResult.Cancelled -> CutOutPhase.Failed(CutOutProblem.UNAVAILABLE)
        is CutOutResult.Failed -> CutOutPhase.Failed(
            when (result.failure) {
                SegmentationFailure.OFFLINE -> CutOutProblem.OFFLINE
                SegmentationFailure.OUT_OF_MEMORY -> CutOutProblem.MEMORY
                SegmentationFailure.SLOW -> CutOutProblem.SLOW
                SegmentationFailure.UNSUPPORTED, SegmentationFailure.NO_PLAY_SERVICES, SegmentationFailure.MODEL_UNAVAILABLE,
                SegmentationFailure.SOURCE_UNREADABLE, SegmentationFailure.STORAGE_FULL, SegmentationFailure.UNEXPECTED,
                -> CutOutProblem.UNAVAILABLE
            },
        )
    }

    // Apply: the mask, the strokes and the softness are one step "Remove background" (spec → Leaving).
    private fun applyCutOut(strokes: List<Stroke>, softness: Float, body: BodyEffect?) {
        val session = state.value.cutOut ?: return
        val base = session.cutOut
        closeCutOut()
        if (base == null || (base.maskPath == null && strokes.isEmpty())) return
        val updated = base.copy(strokes = strokes, softness = softness, body = body)
        val before = currentProject()?.cutOutOf(session.layerId)
        if (updated == before) return
        val loggedAs = listOfNotNull(PhotoEdit.REMOVE_BG.tool, EditorTool.BODY_EFFECT.takeIf { body != null && body != before?.body })
        editLayer(PhotoEdit.REMOVE_BG, loggedAs = loggedAs) { it.setCutOut(session.layerId, updated) }
    }

    // The Stickers sheet (spec docs/ux/specs/P2-14-sticker-picker.md, P4-12) -------------------------------------------------------

    private fun openStickers() {
        if (state.value.stickerSheet != null) return
        updateState { it.copy(panel = null, canvasPanel = null, stickerPacksRow = null) }
        stickerSheet.open(afterLoad = {
            val packs = getStickerPacksRow()?.packCount
            updateState { it.copy(stickerPacksRow = packs) }
        })
    }

    // The WhatsApp packs row: the sheet closes and the app pushes the packs screen over the editor (spec P2-09 → Entry and exit).
    private fun openStickerPacks() {
        closeStickers()
        updateState { it.copy(openStickerPacks = true) }
    }

    private fun closeStickers() = stickerSheet.close()

    // A tap lands the sticker: its file was copied into the project, then one step "Add sticker" puts it at the front, selected. At most four stickers move at once.
    private fun landSticker(media: MediaRef) {
        val movingAlready = currentProject()?.animatedStickerLayers()?.size ?: 0
        if ((media.animation?.frameCount ?: 0) > 1 && movingAlready >= StickerAnimationCatalog.MAX_MOVING_AT_ONCE) {
            closeStickers()
            return showToast(PhotoToastMessage.Explain(PhotoExplanation.STICKER_ANIMATED_MAX))
        }
        val newId = Uuid.random().toString()
        if (!commit(PhotoEdit.ADD_STICKER) { it.addStickerLayer(media, newId) }) return stickerSheet.showToast(StickerSheetToast.AddFailed)
        select(newId)
        closeStickers()
        showToast(PhotoToastMessage.StickerAdded, spokenOnly = true)
    }

    // The empty state's one button: Remove background when there is a photo to cut, otherwise Add photo (spec → Empty state).
    private fun stickersEmptyAction() {
        val hasImage = state.value.layers.any { it.kind == LayerKind.IMAGE }
        closeStickers()
        if (hasImage) openCutOut(null) else requestPick(PhotoPickRequest.AddLayer)
    }

    // Save as sticker (spec → Save as sticker): the same cut-out twice says it is saved already; it doesn't close the screen or apply anything.
    private fun saveCutOutSticker(request: PhotoEditorIntent.CutOutSaveSticker) {
        if (state.value.cutOut == null) return
        if (request.couldNotEncode) return showCutOutNotice(CutOutNotice.FAILED)
        val png = request.png ?: return showCutOutNotice(CutOutNotice.EMPTY)
        if (request.key == lastSavedStickerKey) return showCutOutNotice(CutOutNotice.ALREADY_SAVED)
        viewModelScope.launch {
            when (saveSticker(png)) {
                is StickerSave.Saved -> {
                    lastSavedStickerKey = request.key
                    analytics.log(AnalyticsEvent.SaveSticker(ProjectType.PHOTO))
                    showCutOutNotice(CutOutNotice.SAVED)
                }
                StickerSave.Failed -> showCutOutNotice(CutOutNotice.FAILED)
            }
        }
    }

    // Apply and Save as sticker keep their look while they can't act, and a tap says why (a failure card has its own Try again).
    private fun explainInertCutOut() {
        when (state.value.cutOut?.phase) {
            is CutOutPhase.Preparing, CutOutPhase.Working -> showCutOutNotice(CutOutNotice.NOT_READY)
            CutOutPhase.NothingFound -> showCutOutNotice(CutOutNotice.NOTHING_TO_APPLY)
            CutOutPhase.Ready, is CutOutPhase.Failed, null -> Unit
        }
    }

    private fun showCutOutNotice(notice: CutOutNotice) {
        updateState { current -> current.cutOut?.let { current.copy(cutOut = it.copy(notice = notice)) } ?: current }
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(CUTOUT_NOTICE_MILLIS)
            updateState { current -> current.cutOut?.let { current.copy(cutOut = it.copy(notice = null)) } ?: current }
        }
    }

    private fun removeCutOut() {
        val session = state.value.cutOut ?: return
        closeCutOut()
        editLayer(PhotoEdit.CLEAR_CUTOUT) { it.setCutOut(session.layerId, null) }
    }

    // Close, back and Escape discard the screen's changes; a model download or a segmentation in flight stops.
    private fun closeCutOut() {
        segmentJob?.cancel()
        segmentJob = null
        updateState { it.copy(cutOut = null) }
    }

    // The Edit photo tool (spec P2-04 → Entry and exit): a locked or missing layer explains; a hidden one opens (the panel says so);
    // from the main bar it selects the main photo.
    private fun openEditPhoto(layerId: String?, panel: PhotoPanel = PhotoPanel.EDIT_PHOTO) {
        val project = currentProject() ?: return
        val id = layerId ?: project.layers().mainPhoto()?.id ?: return
        val layer = layerOf(id)?.takeIf { it.kind == LayerKind.IMAGE } ?: return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        if (id in state.value.missingLayerIds) return explain(PhotoExplanation.LAYER_MISSING)
        select(id)
        updateState { it.copy(panel = panel, canvasPanel = null) }
    }

    // The biggest head of a photo, by layer id (L-62): where an effect with a middle lands.
    private val heads = HashMap<String, EffectSpot?>()

    private fun lookForHead(intent: PhotoEditorIntent.LookForHead) {
        viewModelScope.launch { heads[intent.layerId] = findHeads(intent.picture).firstOrNull()?.spotIn(intent.size)?.insideCanvas() }
    }

    private fun lookForFaces(intent: PhotoEditorIntent.LookForFaces) {
        viewModelScope.launch {
            val shapes = intent.picture?.let { findFaces(it, intent.quarterTurns) }.orEmpty()
            updateState { it.copy(foundFaces = FoundFaces(intent.path, intent.quarterTurns, shapes), chosenFace = null) }
        }
    }

    // A tile of effect [id]: at its own strength, and where the effect [before] was, else on the head, else around the photo's middle.
    private fun effectOf(id: String, before: ImageEffect?): ImageEffect = ImageEffect(
        id,
        EffectCatalog.of(id)?.defaultIntensity ?: 1f,
        if (EffectCatalog.takesSpot(id)) before?.spot ?: heads[state.value.selectedLayerId] ?: EffectSpot(size = MIDDLE_SPOT) else null,
    )

    // A filter tap, a slider release, a Deep-fry release: one step on the selected image layer, or nothing when it changed nothing.
    private fun restyleImage(edit: PhotoEdit, filter: String? = null, isAuto: Boolean = false, what: String? = null, change: (ImageEdit) -> ImageEdit) {
        val layer = state.value.selectedLayer?.takeIf { it.kind == LayerKind.IMAGE } ?: return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        val before = currentProject()?.imageEditOf(layer.id) ?: ImageEdit.NONE
        val after = change(before)
        if (after == before) return
        val logged = filterParam(before, after, filter)
        val tools = if (isAuto) listOf(EditorTool.ADJUST_AUTO) else changedColorTools(before, after)
        editLayer(edit, value = what ?: after.effect?.id.takeIf { EditorTool.EFFECT_ADD in tools }, filter = logged, loggedAs = tools) { it.setImageEdit(layer.id, after) }
    }

    // Add a look (L-21): the picked `.cube` file goes on the strip and on the layer at once; a file that isn't one is explained.
    private fun importLook(origin: MediaOrigin?) {
        if (origin == null) return
        viewModelScope.launch {
            val look = manageLooks.import(origin) ?: return@launch explain(PhotoExplanation.LOOK_NOT_READ)
            onIntent(PhotoEditorIntent.SetFilter(look.id))
        }
    }

    private fun removeLook(id: String) {
        onIntent(PhotoEditorIntent.SetFilter(null))
        viewModelScope.launch { manageLooks.remove(id) }
    }

    // `filter` carries the filter id (`none` when removed); an intensity release names the filter that stays.
    private fun filterParam(before: ImageEdit, after: ImageEdit, tapped: String?): String? = when {
        before.filter == after.filter && before.filter?.intensity == after.filter?.intensity -> null
        else -> tapped ?: after.filter?.id ?: NO_FILTER
    }

    // A tab's Reset: one step "Reset", one event for each part it changed (spec P2-04 → Analytics).
    private fun resetEditTab(tab: EditPhotoTab) {
        val layer = state.value.selectedLayer?.takeIf { it.kind == LayerKind.IMAGE } ?: return
        if (layer.locked) return explain(PhotoExplanation.LAYER_LOCKED)
        val before = currentProject()?.imageEditOf(layer.id) ?: ImageEdit.NONE
        val after = before.resetTab(tab)
        val parts = changedColorTools(before, after)
        if (parts.isEmpty()) return
        editLayer(PhotoEdit.EDIT_RESET, filter = if (EditorTool.FILTER in parts) NO_FILTER else null, loggedAs = parts) { it.setImageEdit(layer.id, after) }
    }

    // Done: everything made on the screen is one "Crop" step; one event for each part that changed (spec → Analytics).
    private fun applyCrop(edit: ImageEdit) {
        val id = state.value.cropLayerId ?: return
        updateState { it.copy(cropLayerId = null) }
        val before = currentProject()?.imageEditOf(id) ?: ImageEdit.NONE
        val parts = changedGeometryTools(before, edit)
        if (parts.isEmpty()) return
        val after = layerOf(id)?.pictureSize?.let { before.withSpotKept(edit, it) } ?: edit
        editLayer(PhotoEdit.CROP, loggedAs = parts) { it.setImageEdit(id, after.takeUnless { e -> e.isNeutral }) }
    }

    private fun openPanel(panel: PhotoPanel) {
        // Panels never stack: another one closes, its changes already applied. A tool on an empty canvas explains.
        if (panel == PhotoPanel.LAYERS && state.value.layers.isEmpty()) return explain(PhotoExplanation.LAYERS_EMPTY)
        if (panel.needsSelection && state.value.selectedLayerId == null) return
        updateState { it.copy(panel = panel, canvasPanel = null) }
    }

    private fun toggleCanvasPanel() {
        if (state.value.panel == PhotoPanel.CANVAS) return updateState { it.copy(panel = null, canvasPanel = null) }
        val canvas = currentProject()?.canvas ?: return
        val terms = if (canvas.ratio == CanvasRatio.CUSTOM) RatioTerms.of(canvas.size()) else null
        updateState { it.copy(panel = PhotoPanel.CANVAS, canvasPanel = PhotoCanvasPanelUi(customTerms = terms)) }
    }

    private fun setRatio(ratio: CanvasRatio) {
        if (ratio == CanvasRatio.CUSTOM) return selectCustom()
        val label = CanvasCatalog.presetSize(ratio)?.let(RatioTerms::of)?.toString() ?: return
        updateState { it.copy(canvasPanel = it.canvasPanel?.copy(customTerms = null, heldTerms = null)) }
        commitRatio(ratio, null, label)?.let { if (it.movedLayers) showToast(PhotoToastMessage.LayersMoved) }
    }

    // The Custom tile: the steppers show, filled with the current ratio's terms. Nothing changes until the first step.
    private fun selectCustom() {
        val canvas = currentProject()?.canvas ?: return
        val panel = state.value.canvasPanel ?: return
        if (panel.customTerms != null) return
        updateState { it.copy(canvasPanel = panel.copy(customTerms = RatioTerms.of(canvas.size()))) }
    }

    private fun holdRatio(step: RatioStep, repeats: Int) {
        val panel = state.value.canvasPanel ?: return
        val terms = panel.customTerms ?: return
        updateState { it.copy(canvasPanel = panel.copy(heldTerms = steppedTerms(terms, step, repeats).terms)) }
    }

    private fun stepRatio(step: RatioStep, repeats: Int) {
        val panel = state.value.canvasPanel ?: return
        val terms = panel.customTerms ?: return
        val result = steppedTerms(terms, step, repeats)
        updateState { it.copy(canvasPanel = panel.copy(customTerms = result.terms, heldTerms = null)) }
        val change = if (result.terms != terms) commitRatio(CanvasRatio.CUSTOM, result.terms, CUSTOM_VALUE) else null
        val limit = result.limit
        when {
            change != null && change.movedLayers -> showToast(PhotoToastMessage.LayersMoved)
            limit != null -> explain(explanationOf(limit))
            change != null -> showToast(PhotoToastMessage.RatioStepped(result.terms.lowest().toString()), spokenOnly = true)
        }
    }

    // One "Ratio" step; null when it changed nothing.
    private fun commitRatio(ratio: CanvasRatio, customTerms: RatioTerms?, analyticsValue: String): CanvasRatioChange? {
        val change = currentProject()?.setPhotoCanvasRatio(ratio, customTerms, captionMeasure) ?: return null
        return change.takeIf { commit(PhotoEdit.CANVAS_RATIO, analyticsValue) { change.project } }
    }

    private fun setBackground(argb: Long) {
        commit(PhotoEdit.CANVAS_BACKGROUND, "color") { it.setCanvasBackground(CanvasBackground.Solid(ArgbColor(argb))) }
    }

    // The background picture (spec P2-12) ------------------------------------------------------------------------

    // One pick at a time; the app opens the picker for the request.
    private fun requestPick(request: PhotoPickRequest) {
        if (editSession == null || state.value.pickRequest != null || pick.state.value != ImportUiState.Idle) return
        updateState { it.copy(pickRequest = request) }
    }

    private fun pickerUnavailable() {
        val request = state.value.pickRequest ?: return
        updateState { it.copy(pickRequest = null) }
        pick.pickerUnavailable(request)
    }

    private fun onPhotoPicked(request: PhotoPickRequest, items: List<MediaOrigin>) {
        updateState { it.copy(pickRequest = null) }
        if (items.isEmpty()) pick.nothingPicked(request) else pick.start(request, items.take(1))
    }

    // The sheet slides away first, then the same picker opens (spec P1-02 → States, "Pick again").
    private fun pickAgain() {
        val request = pick.pickAgain() ?: return
        viewModelScope.launch {
            delay(MemixMotion.durationSheet.milliseconds)
            updateState { it.copy(pickRequest = request) }
        }
    }

    // Remove: the editor's default color goes back, one "Background" step with value "color" (the result is a color).
    private fun removeBackgroundImage() {
        if (commit(PhotoEdit.CANVAS_BACKGROUND, "color") { it.removeBackgroundImage() }) showToast(PhotoToastMessage.BackgroundImageRemoved, spokenOnly = true)
    }

    private inner class PickLanding : ProjectPickImport.Landing<PhotoPickRequest> {
        override suspend fun land(request: PhotoPickRequest, added: List<MediaRef>): LandingResult {
            draftOpened.await()
            return when (request) {
                PhotoPickRequest.Background -> landBackground(added.firstOrNull { it.kind == MediaKind.IMAGE })
                PhotoPickRequest.AddLayer -> landLayer(added.firstOrNull { it.kind == MediaKind.IMAGE })
                is PhotoPickRequest.Cell -> landCell(request.index, added.firstOrNull { it.kind == MediaKind.IMAGE })
                is PhotoPickRequest.Swap -> {
                    val photo = added.firstOrNull { it.kind == MediaKind.IMAGE }
                    if (photo != null && swap(request.itemId, photo)) LandingResult.Landed else LandingResult.Declined
                }
            }
        }

        // The photo goes on top of the stack, fitted inside the frame, and becomes the selection (spec P2-13 → What lands).
        private fun landLayer(photo: MediaRef?): LandingResult {
            if (photo == null) return LandingResult.Declined
            val newId = Uuid.random().toString()
            if (!commit(PhotoEdit.ADD_PHOTO) { it.addImageLayer(photo, newId) }) return LandingResult.Declined
            select(newId)
            return LandingResult.Landed
        }

        // The photo goes into the cell (a pick or Replace), centered at zoom 100%, and the cell is selected.
        private fun landCell(index: Int, photo: MediaRef?): LandingResult {
            if (photo == null) return LandingResult.Declined
            if (!commit(PhotoEdit.ADD_CELL_PHOTO) { it.setCellPhoto(index, photo) }) return LandingResult.Declined
            updateState { it.copy(selectedCell = index, selectedDivider = null, selectedLayerId = null, missingCells = (it.missingCells - index).toImmutableSet()) }
            return LandingResult.Landed
        }

        // The Canvas panel is still open under the pick; the new picture shows on the canvas and the swatch.
        private fun landBackground(photo: MediaRef?): LandingResult {
            if (photo == null) return LandingResult.Declined
            return if (commit(PhotoEdit.CANVAS_BACKGROUND, "image") { it.setBackgroundImage(photo) }) LandingResult.Landed else LandingResult.Declined
        }

        override fun showLanding(request: PhotoPickRequest, afterSheet: Boolean) {
            viewModelScope.launch {
                if (afterSheet) delay(MemixMotion.durationSheet.milliseconds)
                val spoken = when (request) {
                    PhotoPickRequest.Background -> PhotoToastMessage.BackgroundImageSet
                    PhotoPickRequest.AddLayer -> PhotoToastMessage.LayerAdded
                    is PhotoPickRequest.Cell, is PhotoPickRequest.Swap -> null
                }
                if (spoken != null) showToast(spoken, spokenOnly = true)
            }
        }

        override fun onPickEnded(request: PhotoPickRequest) = Unit
    }

    // Editing -----------------------------------------------------------------------------------------------------

    /** Applies [change] as one [edit] step; false when it changed nothing (no step, no `tool_use`). */
    private fun commit(edit: PhotoEdit, value: String? = null, font: String? = null, filter: String? = null, loggedAs: List<EditorTool> = listOf(edit.tool), change: (Project) -> Project): Boolean {
        val session = editSession ?: return false
        // No edit may take the canvas past four moving stickers (Show, Duplicate, a landing): the session's own rule for the video editor (EffectRefusal.MOVING_STICKERS).
        currentProject()?.let { before ->
            if (movesTooManyStickers(before, change(before))) {
                showToast(PhotoToastMessage.Explain(PhotoExplanation.STICKER_ANIMATED_MAX))
                return false
            }
        }
        val recorded = session.commit(edit.tool, font = font, value = value, filter = filter, loggedAs = loggedAs, edit = change)
        if (recorded) showEditState(session.state.value)
        return recorded
    }

    /** Commits a layer edit, or explains why it was refused. True when a step was recorded. */
    private fun editLayer(edit: PhotoEdit, value: String? = null, font: String? = null, filter: String? = null, loggedAs: List<EditorTool> = listOf(edit.tool), change: (Project) -> LayerEdit): Boolean {
        val project = currentProject() ?: return false
        return when (val result = change(project)) {
            is LayerEdit.Refused -> {
                explain(explanationOf(result.reason))
                false
            }
            is LayerEdit.Edited -> commit(edit, value = value, font = font, filter = filter, loggedAs = loggedAs) { result.project }
        }
    }

    private fun undo() {
        val session = editSession ?: return
        // Inert during a gesture and while typing: the typed words aren't in the project yet (spec P2-03 → Typing).
        if (gestureActive || strokeActive || state.value.textEntry != null) return
        val tool = session.state.value.takeIf { it.canUndo }?.undoTool ?: return
        session.undo()
        PhotoEdit.of(tool)?.let { showToast(PhotoToastMessage.Undone(it)) }
    }

    private fun redo() {
        val session = editSession ?: return
        if (gestureActive || strokeActive || state.value.textEntry != null) return
        val tool = session.state.value.takeIf { it.canRedo }?.redoTool ?: return
        session.redo()
        PhotoEdit.of(tool)?.let { showToast(PhotoToastMessage.Redone(it)) }
    }

    // The innermost thing first (spec → System back order): a panel, then the selection, then the editor. A gesture in
    // progress is cancelled by the stage itself, before this runs.
    private fun goBack() {
        val current = state.value
        when {
            // Making the video can't be interrupted from here: back is ignored until the video editor opens (spec P2-10 → While it works).
            current.makingVideo -> Unit
            // The Crop screen is a mode: back discards it (spec P2-04 → The Crop screen).
            current.cropLayerId != null -> updateState { it.copy(cropLayerId = null) }
            // The Stickers sheet closes first (it is the topmost thing).
            current.stickerSheet != null -> closeStickers()
            // The cut-out screen is a mode too: back discards it (spec P2-07 → Leaving).
            current.cutOut != null -> closeCutOut()
            current.pictureTool != null -> updateState { it.copy(pictureTool = null) }
            // Typing commits and the keyboard closes first (spec P2-03 → Typing → back order).
            current.textEntry != null -> commitEntry()
            // A stroke in progress was cancelled by the stage first; then back leaves Draw mode (spec P2-05 → Back order).
            current.draw != null -> drawDone()
            current.panel != null -> updateState { it.copy(panel = null, canvasPanel = null) }
            // Undo can take the last photo away under the open group; the bar then shows no group to close.
            current.showsImprove -> updateState { it.copy(improveOpen = false) }
            current.selectedLayerId != null || current.selectedCell != null || current.selectedDivider != null -> select(null)
            else -> requestClose()
        }
    }

    // Leaving saves by itself; only changes that can't be saved make it ask first (spec P1-04 → Saving).
    private fun requestClose() {
        if (saveFailure != null) updateState { it.copy(unsavedSheetOpen = true) } else updateState { it.copy(isClosing = true) }
    }

    private fun goToBackground() {
        // The keyboard goes with the app: typed words are kept, as on Done (spec P2-03 → Typing → commit).
        commitEntry()
        // A delete still inside its Undo window becomes final: the process may be gone before the 8 s end.
        stickerSheet.settleDelete()
        // Android may end a background app without warning, so the newest change is written now.
        editSession?.saveNow()
        currentProject()?.takeUnless { it.isEmptyDraft() }?.let { updateDraftThumbnail(it) }
    }

    // Messages ----------------------------------------------------------------------------------------------------

    private fun showMissing(paths: Set<String>) {
        showMissingBackground(paths)
        val cells = panelsOf(currentProject())?.cells?.withIndex()?.filter { it.value.source?.cachedCopyPath in paths }?.map { it.index }.orEmpty()
        if (cells.isNotEmpty()) updateState { it.copy(missingCells = (it.missingCells + cells).toImmutableSet()) }
        val layerIds = state.value.layers.filter { it.path in paths }.map { it.id }
        if (layerIds.isEmpty() && cells.isEmpty()) return
        if (layerIds.isNotEmpty()) updateState { it.copy(missingLayerIds = (it.missingLayerIds + layerIds).toImmutableSet()) }
        if (!missingMediaShown) {
            missingMediaShown = true
            showToast(PhotoToastMessage.MissingMedia)
        }
    }

    // The background picture can't be read: the canvas draws black, the panel says so, and a toast names the way out once per open.
    private fun showMissingBackground(paths: Set<String>) {
        val picture = currentProject()?.backgroundImage()?.cachedCopyPath?.takeIf { it in paths } ?: return
        missingBackgroundPath = picture
        updateState { it.copy(backgroundMissing = true) }
        if (backgroundMissingShown) return
        backgroundMissingShown = true
        showToast(PhotoToastMessage.BackgroundMissing(state.value.scene?.ratioLabel.orEmpty()))
    }

    private fun showSaveState(failure: AppError?) {
        val failedBefore = saveFailure != null
        saveFailure = failure
        when {
            failure != null -> updateState { it.copy(isSaveFailing = true, saveBanner = if (bannerDismissed) null else saveProblemOf(failure)) }
            failedBefore -> {
                // The banner can come back if a later save fails again.
                bannerDismissed = false
                updateState { it.copy(isSaveFailing = false, saveBanner = null, unsavedSheetOpen = false, savedAgainCount = it.savedAgainCount + 1) }
            }
        }
    }

    private fun dismissSaveBanner() {
        bannerDismissed = true
        updateState { it.copy(saveBanner = null) }
    }

    private fun explain(explanation: PhotoExplanation) = showToast(PhotoToastMessage.Explain(explanation))

    // The save banner owns the one message slot: a toast that arrives under it is spoken, not shown or queued.
    private fun showToast(message: PhotoToastMessage, spokenOnly: Boolean = false) {
        val id = nextToastId++
        updateState { it.copy(toast = PhotoToast(id, message, isSpokenOnly = spokenOnly || it.saveBanner != null)) }
    }

    private fun announce(edit: PhotoEdit, position: Int, count: Int) {
        if (count > 0) showToast(PhotoToastMessage.Edited(edit, position, count), spokenOnly = true)
    }

    private fun saveProblemOf(failure: AppError): SaveProblem =
        if (failure == AppError.StorageFull) SaveProblem.STORAGE_FULL else SaveProblem.OTHER

    private fun currentProject(): Project? = editSession?.state?.value?.project

    private fun layerOf(layerId: String): SceneLayerUi? = state.value.layers.firstOrNull { it.id == layerId }

    // A layer's place from the front (1 is the front) and how many there are, for what is spoken.
    private fun positionOf(layerId: String): Pair<Int, Int> {
        val layers = state.value.layers
        val index = layers.indexOfFirst { it.id == layerId }
        return if (index < 0) 0 to layers.size else layers.size - index to layers.size
    }

    private fun explanationOf(reason: LayerRefusal): PhotoExplanation = when (reason) {
        LayerRefusal.LOCKED -> PhotoExplanation.LAYER_LOCKED
        LayerRefusal.ONLY_LAYER -> PhotoExplanation.LAYER_ONE
        LayerRefusal.ALREADY_FRONT -> PhotoExplanation.LAYER_FRONT
        LayerRefusal.ALREADY_BACK -> PhotoExplanation.LAYER_BACK
    }

    private fun explanationOf(limit: PositionLimit): PhotoExplanation = when (limit) {
        PositionLimit.SMALLEST -> PhotoExplanation.SIZE_SMALLEST
        PositionLimit.BIGGEST -> PhotoExplanation.SIZE_BIGGEST
        PositionLimit.EDGE -> PhotoExplanation.LAYER_EDGE
    }

    private fun explanationOf(limit: CanvasLimit): PhotoExplanation = when (limit) {
        CanvasLimit.WIDEST -> PhotoExplanation.CANVAS_WIDEST
        CanvasLimit.TALLEST -> PhotoExplanation.CANVAS_TALLEST
        CanvasLimit.MIN -> PhotoExplanation.CANVAS_MIN
        CanvasLimit.MAX -> PhotoExplanation.CANVAS_MAX
    }

    private val PhotoPanel.needsSelection: Boolean get() = this == PhotoPanel.OPACITY || this == PhotoPanel.POSITION || this == PhotoPanel.STYLE || this == PhotoPanel.EDIT_PHOTO || this == PhotoPanel.EFFECTS || this == PhotoPanel.FACE || this == PhotoPanel.LIGHT

    private val PhotoPanel.isPanelsPanel: Boolean get() = this == PhotoPanel.DIVIDER || this == PhotoPanel.CELL_POSITION

    // Text keeps P1-10's size ladder (25 to 500%); images and stickers the wider one (10 to 500%).
    private fun ladderOf(layer: SceneLayerUi): SizeLadder = if (layer.kind == LayerKind.TEXT || layer.kind == LayerKind.BUBBLE) TEXT_SIZE_LADDER else IMAGE_LADDER

    private companion object {
        /** The `filter` parameter when a filter is removed (spec P2-04 → Analytics). */
        const val NO_FILTER = "none"

        /** The ring of an effect on a photo with no face: most of the picture. */
        const val MIDDLE_SPOT = 0.65f

        /** The tiles of "Start with a look" (L-23). */
        val LOOKS = listOf(FormatChoice.CLASSIC, FormatChoice.CAPTION_BAR, FormatChoice.BUBBLES, FormatChoice.PANELS, FormatChoice.DEMOTIVATIONAL)

        /** Stands where the words go until the tile puts the sample in the user's language there. */
        const val LOOK_WORDS = "…"
        const val PERCENT = 100
        /** `tool_use.value` for a custom ratio: never its numbers (spec → Analytics). */
        const val CUSTOM_VALUE = "custom"
        const val CUTOUT_NOTICE_MILLIS = 3000L
        const val STICKER_UNDO_MILLIS = 8000L
        val IMAGE_LADDER = SizeLadder(PhotoCatalog.IMAGE_SIZE_STEPS)
    }
}
