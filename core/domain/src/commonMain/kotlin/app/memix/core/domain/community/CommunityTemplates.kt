package app.memix.core.domain.community

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.photo.ScenePictureBaker
import app.memix.core.domain.project.CreateVideoProjectUseCase
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.project.layers
import app.memix.core.domain.project.mainTrack
import app.memix.core.domain.project.tracks
import app.memix.core.domain.template.ReadyTemplates
import app.memix.core.domain.template.TemplateBuildParts
import app.memix.core.domain.template.TemplateRepository
import app.memix.core.domain.template.buildProjectFromTemplate
import app.memix.core.domain.template.posterScene
import app.memix.core.domain.text.PrepareCaptionsUseCase
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.Layer
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.PhotoExportCatalog
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TextLayer
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.model.template.CaptionSlotSpec
import app.memix.core.model.template.EffectCueSpec
import app.memix.core.model.template.MediaSlotSpec
import app.memix.core.model.template.SoundCueSpec
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSpec
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/*
 * Community templates (spec docs/ux/specs/L-23-fast-memes.md → L-27): a finished meme becomes a template for everyone. The owner looks at each one
 * before anyone else can see it. A photo meme goes out as one new picture without its words, plus the words as slots. Of a video meme only the recipe
 * goes out (lengths, words, meme sounds, effects): no frame and no sound of the user's own leaves the phone.
 */

/** The version of the sharing statement the person agrees to (spec L-27). New words, new number, here and on the server. */
const val TEMPLATE_TERMS_VERSION = 1

/** A meme as others would get it: [posterJpeg] shows exactly that. It holds nothing about the person. */
class TemplateToShare(
    val kind: TemplateKind,
    val spec: TemplateSpec,
    val posterJpeg: ByteArray,
    /** The picture under the words, for a photo; null for a video, which others fill with their own clips. */
    val pictureJpeg: ByteArray?,
)

sealed interface MadeTemplate {
    class Made(val template: TemplateToShare) : MadeTemplate

    /** There are no words in it that others could change. */
    data object NoWords : MadeTemplate

    data object Failed : MadeTemplate
}

/** Where people send templates for others. Implemented in :core:data. Nothing is queued: one that can't be sent is sent again by the person. */
interface CommunityTemplates {
    suspend fun send(template: TemplateToShare, title: String, language: String): CommunityShareResult
}

/** Which memes can be shared as templates now: the owner switches each side on by listing its community category. Reads the phone's copy only. */
class ObserveTemplateSharingUseCase(private val repository: TemplateRepository) {
    operator fun invoke(): Flow<Set<ProjectType>> = repository.observeCategories()
        .map { listed -> CATEGORIES.filterValues { id -> listed.any { it.id == id } }.keys }
        .distinctUntilChanged()

    /** Whether [meme] can be shared as one now: its side is on and it has words others can change. */
    operator fun invoke(meme: Project): Flow<Boolean> = invoke().map { meme.type in it && meme.hasWords() }

    private fun Project.hasWords() = layers().any { it is TextLayer } || tracks().any { track -> track.items.any { it is TextItem } }

    private companion object {
        /** supabase/migrations/20261228100000_community_templates.sql */
        val CATEGORIES = mapOf(ProjectType.PHOTO to "template_photo_community", ProjectType.VIDEO to "template_video_community")
    }
}

class ShareTemplateUseCase(private val community: CommunityTemplates, private val analytics: Analytics) {
    suspend operator fun invoke(template: TemplateToShare, title: String, language: String): CommunityShareResult {
        val result = community.send(template, limitCommunityTitle(title.trim()).trim(), language)
        if (result == CommunityShareResult.SENT) {
            analytics.log(AnalyticsEvent.TemplateSubmitted(if (template.kind == TemplateKind.PHOTO_TEMPLATE) ProjectType.PHOTO else ProjectType.VIDEO))
        }
        return result
    }
}

/** Turns a saved meme into a [TemplateToShare]. The meme itself is never changed. */
class MakeTemplateUseCase(
    private val repository: ProjectRepository,
    private val baker: ScenePictureBaker,
    private val ready: ReadyTemplates,
    private val createVideoProject: CreateVideoProjectUseCase,
    private val prepareCaptions: PrepareCaptionsUseCase,
    private val logger: Logger,
) {
    suspend operator fun invoke(projectId: String): MadeTemplate {
        val meme = (repository.get(projectId) as? Outcome.Success)?.value ?: return MadeTemplate.Failed
        return try {
            prepareCaptions()
            if (meme.type == ProjectType.PHOTO) fromPhoto(meme) else fromVideo(meme)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "The template couldn't be made", e)
            MadeTemplate.Failed
        }
    }

    // Everything but the words is drawn into one new picture, which so carries nothing a photo file can say (place, time, phone).
    private suspend fun fromPhoto(meme: Project): MadeTemplate {
        val shown = meme.layers().filterNot { it.hidden }
        val words = shown.filterIsInstance<TextLayer>().filter { it.opacity >= 1f && it.text.isNotBlank() }.takeLast(MAX_ITEMS)
        if (words.isEmpty()) return MadeTemplate.NoWords
        val rest = shown.filterNot { it in words }
        val picture = draw(meme.withLayers(rest), PICTURE_SIDES, MAX_PICTURE_BYTES) ?: return MadeTemplate.Failed
        // The words end up on top, as they do when someone opens the template.
        val poster = draw(meme.withLayers(rest + words), POSTER_SIDES, MAX_POSTER_BYTES) ?: return MadeTemplate.Failed
        val spec = TemplateSpec(version = 1, captionSlots = words.mapIndexed { index, layer -> wordsSlot(index, layer.text, layer.style, layer.transform) })
        return MadeTemplate.Made(TemplateToShare(TemplateKind.PHOTO_TEMPLATE, spec, poster, picture))
    }

    private suspend fun fromVideo(meme: Project): MadeTemplate {
        val spec = recipeOf(meme)
        if (spec.captionSlots.isEmpty()) return MadeTemplate.NoWords
        // Built as the Template screen would, with our own characters as the clips.
        val cast = ready.cast().ifEmpty { return MadeTemplate.Failed }
        val parts = TemplateBuildParts(
            slotMedia = spec.mediaSlots.mapIndexed { index, slot -> slot.id to cast[index % cast.size] }.toMap(),
            mainAsset = null,
            cueSounds = emptyMap(),
            holdPictures = emptyMap(),
            captions = spec.captionSlots.associate { it.id to it.sampleFor(ENGLISH) },
        )
        val built = buildProjectFromTemplate(spec.asTemplate(), createVideoProject(), parts).posterScene()
        val poster = draw(built, POSTER_SIDES, MAX_POSTER_BYTES) ?: return MadeTemplate.Failed
        return MadeTemplate.Made(TemplateToShare(TemplateKind.VIDEO_PRESET, spec, poster, pictureJpeg = null))
    }

    /** The first of [shortSides] whose picture is small enough for the server. */
    private suspend fun draw(scene: Project, shortSides: List<Int>, maxBytes: Int): ByteArray? = shortSides.firstNotNullOfOrNull { side ->
        baker.bake(scene, PhotoExportCatalog.outputSize(scene.canvas, side))?.jpegBytes?.takeIf { it.size <= maxBytes }
    }

    private companion object {
        const val TAG = "MakeTemplate"

        // The server refuses more (supabase/functions/submit-template).
        const val MAX_PICTURE_BYTES = 1_400_000
        const val MAX_POSTER_BYTES = 300_000
        val PICTURE_SIDES = listOf(1080, 720)
        val POSTER_SIDES = listOf(540, 360)
    }
}

/** The clips, words, meme sounds and effects of a video meme, without any file: its first eight clips, and what happens while they play. */
private fun recipeOf(meme: Project): TemplateSpec {
    val lengths = mutableListOf<Long>()
    meme.mainTrack()?.items.orEmpty().filterIsInstance<MediaClip>().sortedBy { it.startUs }.forEach { clip ->
        // A held frame belongs to the clip before it: a slot longer than its clip holds the last frame.
        if (clip.freeze != null && lengths.isNotEmpty()) lengths[lengths.lastIndex] += clip.durationUs else lengths += clip.durationUs
    }
    val slots = lengths.take(MAX_ITEMS).mapIndexed { index, lengthUs -> MediaSlotSpec("clip${index + 1}", mapOf(ENGLISH to "Clip ${index + 1}"), lengthMs = lengthUs / MICROS_PER_MILLI) }
    val endMs = slots.sumOf { it.lengthMs ?: 0L }
    val items = meme.tracks().flatMap { track -> track.items.map { track.kind to it } }.sortedBy { (_, item) -> item.startUs }
    return TemplateSpec(
        version = 1,
        durationMs = endMs,
        mediaSlots = slots,
        captionSlots = items.mapNotNull { (_, item) -> item as? TextItem }.filter { it.text.isNotBlank() && it.startUs / MICROS_PER_MILLI < endMs }.take(MAX_ITEMS)
            .mapIndexed { index, item ->
                wordsSlot(index, item.text, item.style, item.transform).copy(startMs = item.startUs / MICROS_PER_MILLI, durationMs = item.durationUs / MICROS_PER_MILLI)
            },
        // Only sounds of the library: the user's own and what the clips say stay here. A cue plays from the sound's start, so a trimmed one starts earlier.
        soundCues = items.filter { (kind, _) -> kind == TrackKind.MEME_SOUND }.mapNotNull { (_, item) ->
            val sound = item as? AudioClip
            val id = (sound?.source?.origin as? MediaOrigin.CatalogItem)?.itemId ?: return@mapNotNull null
            SoundCueSpec(id, atMs = (sound.startUs - sound.trimInUs).coerceAtLeast(0) / MICROS_PER_MILLI, volume = sound.volume.coerceIn(0f, 1f))
        }.filter { it.atMs < endMs }.take(MAX_ITEMS),
        effects = items.mapNotNull { (_, item) -> item as? EffectItem }
            .map { EffectCueSpec(it.effectId, it.startUs / MICROS_PER_MILLI, it.durationUs / MICROS_PER_MILLI) }.filter { it.atMs < endMs }.take(MAX_ITEMS),
    )
}

internal fun wordsSlot(index: Int, text: String, style: CaptionStyle, transform: Transform) = CaptionSlotSpec(
    id = "text${index + 1}",
    // The owner's script gives the slots their name in every app language.
    label = mapOf(ENGLISH to "Text ${index + 1}"),
    // In whatever language it was written; English is what every other language falls back to.
    sample = mapOf(ENGLISH to text),
    centerX = transform.centerX.coerceIn(0f, 1f),
    centerY = transform.centerY.coerceIn(0f, 1f),
    style = style,
    scale = transform.scale,
    rotation = transform.rotationDegrees,
)

private fun TemplateSpec.asTemplate() = Template(
    id = "", kind = TemplateKind.VIDEO_PRESET, title = LocalizedText(emptyMap()), categoryId = "", posterPath = null, previewPath = "", assetPaths = emptyList(),
    spec = this, licenseType = "", sourceUrl = "", credit = null,
)

internal fun Project.withLayers(layers: List<Layer>) = copy(photo = photo?.copy(layers = layers))

private const val ENGLISH = "en"
private const val MICROS_PER_MILLI = 1_000L

/** The most entries the catalog takes in one list of a template (template_preset_valid). */
internal const val MAX_ITEMS = 8
