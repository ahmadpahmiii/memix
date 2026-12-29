package app.memix.feature.export

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.Outcome
import app.memix.core.domain.photo.PhotoRenderOutcome
import app.memix.core.domain.photo.RenderedPhoto
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.text.MeasureCaptionUseCase
import app.memix.core.domain.text.PrepareCaptionsUseCase
import app.memix.core.domain.thumbnail.MakeThumbnailUseCase
import app.memix.core.domain.thumbnail.MAX_TITLE_CHARACTERS
import app.memix.core.domain.thumbnail.ThumbnailPicture
import app.memix.core.domain.thumbnail.ThumbnailTitle
import app.memix.core.domain.thumbnail.TitlePlace
import app.memix.core.domain.thumbnail.asMedia
import app.memix.core.domain.thumbnail.thumbnailLayers
import app.memix.core.domain.video.ExportError
import app.memix.core.domain.video.ExportJobState
import app.memix.core.domain.video.ExportVideoUseCase
import app.memix.core.domain.video.SavedTo
import app.memix.core.domain.video.StartThumbnailsUseCase
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.Canvas
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.Layer
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.TextLookCatalog
import app.memix.core.model.text.takeGraphemes
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The thumbnail of the video that was just exported (L-42, spec docs/ux/specs/L-42-thumbnail.md). It only reads the finished file. */
class ThumbnailViewModel(
    export: ExportVideoUseCase,
    startThumbnails: StartThumbnailsUseCase,
    private val thumbnail: MakeThumbnailUseCase,
    private val prepareCaptions: PrepareCaptionsUseCase,
    measureCaption: MeasureCaptionUseCase,
) : MemixViewModel<ThumbnailUiState, ThumbnailIntent>(ThumbnailUiState()) {
    private val done = export.state.value as? ExportJobState.Done
    private val video: MediaRef? = done?.video?.asMedia()
    private val lengthUs = done?.video?.durationUs ?: 0L
    private val reader = startThumbnails()
    private val measure = CaptionBlockMeasure { text, style, width, height, look -> measureCaption(text, style, width, height, look) }

    // A state flow, so while a frame is read only the newest place of the finger waits.
    private val wantedUs = MutableStateFlow(lengthUs / 2)
    private var ownPhoto: ThumbnailPicture? = null
    private var working: Job? = null

    init {
        addCloseable(reader)
        val project = done?.job?.project
        if (project == null) {
            // The app came back with no export: nothing to make one of.
            updateState { it.copy(exit = ThumbnailExit.Back) }
        } else {
            change { it.copy(canvas = project.canvas.copy(background = CanvasBackground.Solid(BLACK)), lengthUs = lengthUs, positionUs = wantedUs.value) }
            viewModelScope.launch {
                // Before the fonts are read, a title is measured with the phone's own.
                prepareCaptions()
                change { it }
            }
            viewModelScope.launch { wantedUs.collect(::showFrame) }
            viewModelScope.launch { loadStrip() }
        }
    }

    override fun onIntent(intent: ThumbnailIntent) {
        when (intent) {
            is ThumbnailIntent.PickMoment -> pickMoment(intent.atUs)
            is ThumbnailIntent.PhotoPicked -> usePhoto(intent.origin)
            is ThumbnailIntent.Type -> change { it.copy(text = intent.text.takeGraphemes(MAX_TITLE_CHARACTERS)) }
            is ThumbnailIntent.PickLook -> change { it.copy(lookId = intent.id) }
            is ThumbnailIntent.PickPlace -> change { it.copy(place = intent.place) }
            ThumbnailIntent.Save -> save()
            ThumbnailIntent.MoreTools -> openInEditor()
            ThumbnailIntent.ChangeIt -> updateState { it.copy(saved = null) }
            ThumbnailIntent.Back -> leave(ThumbnailExit.Back)
        }
    }

    private fun pickMoment(atUs: Long) {
        if (state.value.isWorking) return
        val moment = atUs.coerceIn(0L, lengthUs)
        val hadPhoto = ownPhoto != null
        ownPhoto = null
        updateState { it.copy(positionUs = moment, problem = null) }
        if (hadPhoto && wantedUs.value == moment) viewModelScope.launch { showFrame(moment) } else wantedUs.value = moment
    }

    private suspend fun showFrame(atUs: Long) {
        val source = video ?: return
        val frame = (reader.frame(source, atUs, PREVIEW_LONG_SIDE_PX) as? Outcome.Success)?.value ?: return
        // A photo was picked meanwhile: it stays.
        if (ownPhoto == null) change { it.copy(picture = frame.jpegBytes, pictureSize = null) }
    }

    private suspend fun loadStrip() {
        val source = video ?: return
        repeat(STRIP_FRAMES) { index ->
            val atUs = lengthUs * (2 * index + 1) / (2 * STRIP_FRAMES)
            val tile = (reader.thumbnail(source, atUs, STRIP_TILE_PX) as? Outcome.Success)?.value?.jpegBytes ?: return@repeat
            updateState { state -> state.copy(strip = state.strip.mapIndexed { at, old -> if (at == index) tile else old }.toImmutableList()) }
        }
    }

    private fun usePhoto(origin: MediaOrigin) = work {
        val photo = thumbnail.readPhoto(origin, reader)
        if (photo == null) return@work updateState { it.copy(problem = ThumbnailProblem.PHOTO) }
        ownPhoto = photo
        change { it.copy(picture = photo.bytes, pictureSize = photo.size) }
    }

    private fun save() = work {
        val job = done?.job ?: return@work
        val canvas = state.value.canvas ?: return@work
        val picture = fullPicture(canvas) ?: return@work updateState { it.copy(problem = ThumbnailProblem.OTHER) }
        when (val outcome = thumbnail.save(canvas, picture, state.value.title(), job.watermark, measure)) {
            is PhotoRenderOutcome.Failed -> updateState { it.copy(problem = if (outcome.error == ExportError.STORAGE_FULL) ThumbnailProblem.NO_SPACE else ThumbnailProblem.OTHER) }
            is PhotoRenderOutcome.Done -> when (outcome.photo.savedTo) {
                SavedTo.GALLERY, SavedTo.PHOTOS -> updateState { it.copy(saved = outcome.photo) }
                SavedTo.NOT_SAVED -> updateState { it.copy(problem = ThumbnailProblem.NO_ACCESS) }
                SavedTo.SAVE_FAILED -> updateState { it.copy(problem = ThumbnailProblem.OTHER) }
            }
        }
    }

    private fun openInEditor() = work {
        val canvas = state.value.canvas ?: return@work
        val picture = fullPicture(canvas) ?: return@work updateState { it.copy(problem = ThumbnailProblem.OTHER) }
        when (val opened = thumbnail.openInEditor(canvas, picture, state.value.title(), measure)) {
            is Outcome.Success -> leave(ThumbnailExit.Editor(opened.value))
            is Outcome.Failure -> updateState { it.copy(problem = ThumbnailProblem.OTHER) }
        }
    }

    // The preview's frame is only as big as the screen needs; the file gets it at full size.
    private suspend fun fullPicture(canvas: Canvas): ThumbnailPicture? {
        ownPhoto?.let { return it }
        val frame = reader.frame(video ?: return null, state.value.positionUs, MakeThumbnailUseCase.LONG_SIDE_PX) as? Outcome.Success ?: return null
        return ThumbnailPicture(frame.value.jpegBytes, PixelSize(canvas.widthPx, canvas.heightPx), isOwnPhoto = false)
    }

    private fun work(block: suspend () -> Unit) {
        if (working?.isActive == true || state.value.exit != null) return
        updateState { it.copy(isWorking = true, problem = null) }
        working = viewModelScope.launch {
            try {
                block()
            } finally {
                updateState { it.copy(isWorking = false) }
            }
        }
    }

    private fun leave(exit: ThumbnailExit) = updateState { if (it.exit == null) it.copy(exit = exit) else it }

    // Every change of the picture or the words lays the thumbnail out again.
    private fun change(transform: (ThumbnailUiState) -> ThumbnailUiState) = updateState { old ->
        val new = transform(old)
        val canvas = new.canvas ?: return@updateState new
        val picture = MediaRef(MediaOrigin.CatalogItem(PREVIEW_PATH), MediaKind.IMAGE, cachedCopyPath = PREVIEW_PATH, pixelSize = new.pictureSize)
        new.copy(layers = thumbnailLayers(canvas, picture, new.title(), measure).toImmutableList())
    }

    private fun ThumbnailUiState.title() = ThumbnailTitle(text, (TextLookCatalog.byId(lookId) ?: TextLookCatalog.all.first()).style, place)

    private companion object {
        /** About the height of the stage on a phone. */
        const val PREVIEW_LONG_SIDE_PX = 1080
        const val STRIP_TILE_PX = 128

        /** No file: the screen draws [ThumbnailUiState.picture] for it. */
        const val PREVIEW_PATH = "thumbnail-preview"
        val BLACK = ArgbColor(0xFF000000)
    }
}

/** How many frames the strip shows. */
internal const val STRIP_FRAMES = 8

@Immutable
data class ThumbnailUiState(
    /** Null until the video is known. */
    val canvas: Canvas? = null,
    val lengthUs: Long = 0L,
    val positionUs: Long = 0L,
    /** The picture under the title, encoded; null until the first frame is read. */
    val picture: ByteArray? = null,
    /** The size of the user's own photo; null for a frame of the video. */
    val pictureSize: PixelSize? = null,
    val strip: ImmutableList<ByteArray?> = List<ByteArray?>(STRIP_FRAMES) { null }.toImmutableList(),
    val text: String = "",
    val lookId: String = TextLookCatalog.all.first().id,
    val place: TitlePlace = TitlePlace.BOTTOM,
    /** The thumbnail as it will be saved. */
    val layers: ImmutableList<Layer> = persistentListOf(),
    val isWorking: Boolean = false,
    val problem: ThumbnailProblem? = null,
    /** The picture in the gallery, once saved. */
    val saved: RenderedPhoto? = null,
    val exit: ThumbnailExit? = null,
)

enum class ThumbnailProblem { NO_SPACE, NO_ACCESS, PHOTO, OTHER }

sealed interface ThumbnailExit {
    data object Back : ThumbnailExit

    /** More tools: the photo editor with draft [projectId]. */
    data class Editor(val projectId: String) : ThumbnailExit
}

sealed interface ThumbnailIntent {
    data class PickMoment(val atUs: Long) : ThumbnailIntent

    data class PhotoPicked(val origin: MediaOrigin) : ThumbnailIntent

    data class Type(val text: String) : ThumbnailIntent

    data class PickLook(val id: String) : ThumbnailIntent

    data class PickPlace(val place: TitlePlace) : ThumbnailIntent

    data object Save : ThumbnailIntent

    data object MoreTools : ThumbnailIntent

    /** After saving: back to the choices. */
    data object ChangeIt : ThumbnailIntent

    data object Back : ThumbnailIntent
}
