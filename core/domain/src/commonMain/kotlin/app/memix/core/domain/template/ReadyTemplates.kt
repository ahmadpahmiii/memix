package app.memix.core.domain.template

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Outcome
import app.memix.core.domain.ProjectSource
import app.memix.core.domain.drafts.DuplicateDraftUseCase
import app.memix.core.domain.drafts.DuplicateOutcome
import app.memix.core.domain.drafts.UpdateDraftThumbnailUseCase
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.CreatePhotoProjectUseCase
import app.memix.core.domain.photo.ScenePictureBaker
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.project.SaveProjectUseCase
import app.memix.core.domain.project.mainTrack
import app.memix.core.domain.text.MeasureCaptionUseCase
import app.memix.core.domain.text.PrepareCaptionsUseCase
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PhotoScene
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TextLayer
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The templates that are part of the app (L-25): the famous ways to tell a joke, drawn new with our own characters. They need no internet and list
 * before the catalog's ([TemplateRepository]). Implemented in :platform:services from the files `content/ready-templates/` makes.
 */
interface ReadyTemplates {
    /** Every one, with its [app.memix.core.model.template.TemplateSpec.scene]; its pictures are on the phone when this returns. Empty when the app's files can't be read. */
    suspend fun templates(): List<Template>

    suspend fun categories(): List<TemplateCategory>

    /** Our characters, for changing a picture without a photo of your own. */
    suspend fun cast(): List<MediaRef>

    /** The picture behind a chat story that has no video (L-39). Null when the app's files can't be read. */
    suspend fun chatBackdrop(): MediaRef?
}

/** This template's meme with its sample words in [languageCode]: what its card shows, and what opens in the editor. Null when it isn't a whole meme. */
fun Template.sampleScene(languageCode: String, measure: CaptionBlockMeasure): Project? =
    spec.scene?.let { scene ->
        spec.captionSlots.fold(scene) { project, slot -> project.fillWords(QuickSlot.Words(slot.id, slot.box, slot.mixedCase), slot.sampleFor(languageCode), measure) }
    }

/** One picture that stands for this video: the clip and all the words that show when its last words come in. Photo projects are their own picture. */
internal fun Project.posterScene(): Project {
    val items = video?.tracks.orEmpty().flatMap { it.items }
    val lastWords = items.filterIsInstance<TextItem>().maxByOrNull { it.startUs } ?: return this
    val clip = mainTrack()?.items.orEmpty().filterIsInstance<MediaClip>().lastOrNull { it.startUs <= lastWords.startUs } ?: return this
    val words = items.filterIsInstance<TextItem>().filter { it.startUs <= lastWords.startUs && it.startUs + it.durationUs > lastWords.startUs }
    val layers = listOf(ImageLayer(clip.id, clip.source, clip.transform)) + words.map { TextLayer(it.id, it.text, it.style, it.transform) }
    return copy(type = ProjectType.PHOTO, canvas = canvas.copy(background = CanvasBackground.Solid(ArgbColor(BLACK_ARGB))), photo = PhotoScene(layers), video = null)
}

private const val BLACK_ARGB = 0xFF000000

/**
 * The picture on a ready template's card, as JPEG bytes: the meme itself with its sample words in the user's language, drawn once per app run by the
 * renderer of the photo export. One at a time, so a grid scrolled fast never fills the memory. Null when it can't be drawn; the card then shows its name.
 */
class ReadyTemplatePosters(
    private val ready: ReadyTemplates,
    private val baker: ScenePictureBaker,
    private val prepareCaptions: PrepareCaptionsUseCase,
    private val measureCaption: MeasureCaptionUseCase,
) {
    private val drawn = HashMap<String, ByteArray>()
    private val lock = Mutex()

    suspend fun posterOf(templateId: String, languageCode: String): ByteArray? = lock.withLock {
        val key = "$templateId $languageCode"
        drawn[key] ?: ready.templates().firstOrNull { it.id == templateId }?.let { template ->
            prepareCaptions()
            val scene = template.sampleScene(languageCode, measureCaption.asBlockMeasure())?.posterScene() ?: return@let null
            val output = PixelSize(POSTER_WIDTH_PX, POSTER_WIDTH_PX * scene.canvas.heightPx / scene.canvas.widthPx)
            baker.bake(scene, output)?.jpegBytes?.also { drawn[key] = it }
        }
    }

    private companion object {
        /** A card is half the screen wide: sharp on a 3x phone. */
        const val POSTER_WIDTH_PX = 540
    }
}

internal fun MeasureCaptionUseCase.asBlockMeasure() = CaptionBlockMeasure { text, style, width, height, look -> invoke(text, style, width, height, look) }

/**
 * Opens a ready template in its editor at once (spec docs/ux/specs/L-23-fast-memes.md → L-25): a new draft with the sample words in the user's language,
 * and the list of what to change ([QuickFill]). Its pictures are the app's own files, so nothing is copied. A draft opened this way before and left
 * unchanged is deleted, so looking through templates doesn't fill Drafts.
 */
class OpenReadyTemplateUseCase(
    private val ready: ReadyTemplates,
    private val createProject: CreatePhotoProjectUseCase,
    private val saveProject: SaveProjectUseCase,
    private val updateThumbnail: UpdateDraftThumbnailUseCase,
    private val repository: ProjectRepository,
    private val prepareCaptions: PrepareCaptionsUseCase,
    private val measureCaption: MeasureCaptionUseCase,
    private val fills: QuickFills,
    private val analytics: Analytics,
) {
    suspend operator fun invoke(template: Template, languageCode: String): Outcome<OpenedTemplate>? {
        prepareCaptions()
        val scene = template.sampleScene(languageCode, measureCaption.asBlockMeasure()) ?: return null
        val new = createProject()
        val project = scene.copy(id = new.id, name = template.title.inLanguage(languageCode), createdAtEpochUs = new.createdAtEpochUs, updatedAtEpochUs = new.updatedAtEpochUs)
        val cast = ready.cast()
        return withContext(NonCancellable) {
            dropUnchanged()
            when (val saved = saveProject(project)) {
                is Outcome.Failure -> saved
                is Outcome.Success -> {
                    fills.lastReady = (repository.get(project.id) as? Outcome.Success)?.value
                    fills.put(project.id, QuickFill(template.spec.quickSlots(), cast, typesAtOnce = project.type == ProjectType.PHOTO))
                    analytics.log(AnalyticsEvent.ProjectCreate(editor = project.type, source = ProjectSource.TEMPLATE, templateId = template.id))
                    updateThumbnail(project)
                    Outcome.Success(OpenedTemplate(project.id, project.type))
                }
            }
        }
    }

    private suspend fun dropUnchanged() {
        val last = fills.lastReady ?: return
        fills.lastReady = null
        if ((repository.get(last.id) as? Outcome.Success)?.value == last) repository.delete(last.id)
    }
}

/**
 * Another meme like the draft [invoke] gets (spec docs/ux/specs/L-23-fast-memes.md → L-26): a copy with its own files, named "Monday 2" after "Monday",
 * whose editor opens with every text and picture to change in a row. The original stays as it is.
 */
class MakeAnotherUseCase(
    private val duplicate: DuplicateDraftUseCase,
    private val repository: ProjectRepository,
    private val fills: QuickFills,
    private val analytics: Analytics,
) {
    suspend operator fun invoke(draftId: String, onProgress: (Float) -> Unit = {}): MadeAnother {
        val copied = duplicate(draftId, { name, number -> "$name ${number + 1}" }, onProgress)
        if (copied !is DuplicateOutcome.Duplicated) return MadeAnother.Failed(copied)
        val copy = when (val read = repository.get(copied.copyId)) {
            is Outcome.Success -> read.value
            is Outcome.Failure -> return MadeAnother.Failed(DuplicateOutcome.Failed(read.error))
        }
        fills.put(copy.id, QuickFill(copy.quickSlots()))
        analytics.log(AnalyticsEvent.ProjectCreate(editor = copy.type, source = ProjectSource.COPY))
        return MadeAnother.Opened(OpenedTemplate(copy.id, copy.type))
    }
}

sealed interface MadeAnother {
    data class Opened(val project: OpenedTemplate) : MadeAnother

    data class Failed(val reason: DuplicateOutcome) : MadeAnother
}
