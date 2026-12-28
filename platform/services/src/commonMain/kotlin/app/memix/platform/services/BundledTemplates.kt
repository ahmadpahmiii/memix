package app.memix.platform.services

import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.project.CreatePhotoProjectUseCase
import app.memix.core.domain.project.CreateVideoProjectUseCase
import app.memix.core.domain.sound.SoundLibrary
import app.memix.core.domain.template.ReadyTemplates
import app.memix.core.domain.template.TemplateBuildParts
import app.memix.core.domain.template.buildProjectFromTemplate
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.Canvas
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.CanvasRatio
import app.memix.core.model.project.CropRect
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PhotoScene
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TextLayer
import app.memix.core.model.project.Transform
import app.memix.core.model.project.fittedImageSize
import app.memix.core.model.project.shownSize
import app.memix.core.model.template.CaptionSlotSpec
import app.memix.core.model.template.EffectCueSpec
import app.memix.core.model.template.MediaSlotSpec
import app.memix.core.model.template.SlotBox
import app.memix.core.model.template.SoundCueSpec
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCatalog
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSpec
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import memix.platform.services.generated.resources.Res

/**
 * The ready templates bundled with the app (L-25): the pictures and the manifest that `content/ready-templates/build.mjs` writes into this module's
 * Compose resources. The pictures are written once per run to `ready-templates/` in the app's files, like the starter sounds: every project made
 * from a template points at the same files, and they survive app updates.
 */
internal class BundledTemplates(
    private val mediaFiles: MediaFiles,
    private val sounds: SoundLibrary,
    private val createPhotoProject: CreatePhotoProjectUseCase,
    private val createVideoProject: CreateVideoProjectUseCase,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : ReadyTemplates {
    private class Loaded(val templates: List<Template>, val categories: List<TemplateCategory>, val cast: List<MediaRef>, val chatBackdrop: MediaRef?)

    private val mutex = Mutex()
    private var loaded: Loaded? = null

    override suspend fun templates(): List<Template> = load().templates

    override suspend fun categories(): List<TemplateCategory> = load().categories

    override suspend fun cast(): List<MediaRef> = load().cast

    override suspend fun chatBackdrop(): MediaRef? = load().chatBackdrop

    private suspend fun load(): Loaded = mutex.withLock {
        loaded ?: withContext(ioDispatcher) {
            try {
                read().also { loaded = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Damaged or missing files, or a full phone: the tab then shows the catalog's templates only, and the next visit tries again.
                logger.error(TAG, "The ready templates can't be read", e)
                Loaded(emptyList(), emptyList(), emptyList(), chatBackdrop = null)
            }
        }
    }

    private suspend fun read(): Loaded {
        val manifest = json.decodeFromString(Manifest.serializer(), Res.readBytes("$BUNDLE/manifest.json").decodeToString())
        manifest.sizes.keys.forEach { file ->
            if (mediaFiles.write(Res.readBytes("$BUNDLE/$file"), pathOf(file)) != CopyResult.COPIED) error("Couldn't write $file")
        }
        val picture = { file: String -> MediaRef(MediaOrigin.CatalogItem("$ORIGIN$file"), MediaKind.IMAGE, pathOf(file), pixelSize = manifest.sizes[file]?.let { PixelSize(it.width, it.height) }) }
        val categories = manifest.categories.mapIndexed { index, category -> TemplateCategory(category.id, LocalizedText(category.name), sort = index) }
        return Loaded(manifest.photos.map { photo(it, picture) } + manifest.videos.map { video(it, picture) }, categories, manifest.cast.map(picture), picture(manifest.chat))
    }

    private fun photo(entry: PhotoEntry, picture: (String) -> MediaRef): Template {
        val canvas = Canvas(CanvasRatio.CUSTOM, entry.width, entry.height, CanvasBackground.Solid(ArgbColor(OPAQUE or entry.color.removePrefix("#").toLong(HEX))))
        val pictures = entry.pictures.mapIndexed { index, placed -> layerIn(canvas, placed.box, picture(placed.file), "picture$index") }
        val words = entry.words.map { word -> TextLayer(word.id, word.sample.getValue(ENGLISH), TemplateCatalog.captionStyleOf(word.style), Transform(word.box.x, word.box.y, rotationDegrees = word.turn)) }
        val spec = TemplateSpec(
            version = TemplateSpec.SUPPORTED_VERSION,
            mediaSlots = pictures.map { MediaSlotSpec(it.id) },
            captionSlots = entry.words.map { it.toSlot(it.id) },
            scene = createPhotoProject().copy(canvas = canvas, photo = PhotoScene(pictures + words)),
        )
        return template(entry.id, TemplateKind.PHOTO_TEMPLATE, entry.title, entry.category, entry.find, spec)
    }

    // [media] covering [box] of the canvas, cut around its middle where the shapes differ.
    private fun layerIn(canvas: Canvas, box: Box, media: MediaRef, id: String): ImageLayer {
        val size = PixelSize(canvas.widthPx, canvas.heightPx)
        val picture = media.pixelSize ?: return ImageLayer(id, media)
        val shape = (box.width * size.widthPx / (box.height * size.heightPx)) / (picture.widthPx.toFloat() / picture.heightPx)
        val crop = if (shape < 1f) CropRect(left = (1 - shape) / 2, right = (1 + shape) / 2) else CropRect(top = (1 - 1 / shape) / 2, bottom = (1 + 1 / shape) / 2)
        val edit = ImageEdit(crop = crop)
        val fitted = fittedImageSize(edit.shownSize(picture), size)
        return ImageLayer(id, media, Transform(box.x, box.y, scale = box.width * size.widthPx / fitted.width), edit = edit)
    }

    // Built by the catalog's own preset builder, with our characters as the clips; then the slots point at the clips and captions it made.
    private suspend fun video(entry: VideoEntry, picture: (String) -> MediaRef): Template {
        val slots = entry.clips.mapIndexed { index, clip -> MediaSlotSpec("clip$index", lengthMs = clip.ms) }
        val known = sounds.starterSounds().associateBy { it.id }
        val cues = entry.sounds.mapIndexedNotNull { index, cue ->
            val sound = known[cue.id] ?: return@mapIndexedNotNull null
            (sounds.fileOf(sound) as? Outcome.Success)?.value?.let { index to it.copy(durationUs = sound.durationUs) }
        }
        val preset = TemplateSpec(
            version = TemplateSpec.SUPPORTED_VERSION,
            durationMs = entry.clips.sumOf { it.ms },
            mediaSlots = slots,
            captionSlots = entry.words.map { it.toSlot(it.id) },
            soundCues = entry.sounds.map { SoundCueSpec(it.id, it.atMs) },
            effects = entry.effects.map { EffectCueSpec(it.id, it.atMs) },
        )
        val parts = TemplateBuildParts(
            slotMedia = slots.zip(entry.clips).associate { (slot, clip) -> slot.id to picture(clip.file) },
            mainAsset = null,
            cueSounds = cues.toMap(),
            holdPictures = emptyMap(),
            captions = entry.words.associate { it.id to it.sample.getValue(ENGLISH) },
        )
        val draft = template(entry.id, TemplateKind.VIDEO_PRESET, entry.title, entry.category, entry.find, preset)
        val scene = buildProjectFromTemplate(draft, createVideoProject(), parts)
        val items = scene.video?.tracks.orEmpty().flatMap { it.items }.sortedBy { it.startUs }
        val captions = items.filterIsInstance<TextItem>()
        val spec = preset.copy(
            mediaSlots = items.filterIsInstance<MediaClip>().map { MediaSlotSpec(it.id) },
            captionSlots = entry.words.mapNotNull { word -> captions.firstOrNull { it.text == word.sample[ENGLISH] }?.let { word.toSlot(it.id) } },
            soundCues = emptyList(),
            effects = emptyList(),
            scene = scene,
        )
        return draft.copy(spec = spec)
    }

    private fun Word.toSlot(itemId: String) = CaptionSlotSpec(
        id = itemId,
        sample = sample,
        centerX = box.x,
        centerY = box.y,
        startMs = atMs,
        durationMs = ms,
        styleId = style,
        box = SlotBox(box.width, box.height),
        mixedCase = mixedCase,
    )

    private fun template(id: String, kind: TemplateKind, title: Map<String, String>, category: String, find: String, spec: TemplateSpec) = Template(
        id = id,
        kind = kind,
        title = LocalizedText(title),
        categoryId = category,
        posterPath = null,
        previewPath = "",
        assetPaths = emptyList(),
        spec = spec,
        licenseType = "own",
        sourceUrl = "own:ready-templates",
        credit = null,
        searchWords = find,
        isReady = true,
    )

    private fun pathOf(file: String) = "$FOLDER/$file"

    @Serializable
    private class Manifest(
        val categories: List<Category>,
        val photos: List<PhotoEntry>,
        val videos: List<VideoEntry>,
        val cast: List<String>,
        val chat: String,
        val sizes: Map<String, Size>,
    )

    @Serializable
    private class Category(val id: String, val name: Map<String, String>)

    @Serializable
    private class Size(val width: Int, val height: Int)

    /** A center and a size, as fractions of the canvas. */
    @Serializable
    private class Box(val x: Float, val y: Float, val width: Float, val height: Float)

    @Serializable
    private class Picture(val file: String, val box: Box)

    @Serializable
    private class Word(
        val id: String,
        val box: Box,
        val sample: Map<String, String>,
        val style: String? = null,
        val turn: Float = 0f,
        val mixedCase: Boolean = false,
        val atMs: Long = 0,
        val ms: Long? = null,
    )

    @Serializable
    private class PhotoEntry(
        val id: String,
        val title: Map<String, String>,
        val category: String,
        val find: String,
        val width: Int,
        val height: Int,
        val color: String,
        val pictures: List<Picture>,
        val words: List<Word>,
    )

    @Serializable
    private class Clip(val file: String, val ms: Long)

    @Serializable
    private class Cue(val id: String, val atMs: Long)

    @Serializable
    private class VideoEntry(
        val id: String,
        val title: Map<String, String>,
        val category: String,
        val find: String,
        val clips: List<Clip>,
        val words: List<Word>,
        val sounds: List<Cue>,
        val effects: List<Cue>,
    )

    private companion object {
        const val TAG = "MemixTemplates"
        const val BUNDLE = "files/ready-templates"
        const val FOLDER = "ready-templates"
        const val ORIGIN = "ready-template/"
        const val ENGLISH = "en"
        const val HEX = 16
        const val OPAQUE = 0xFF000000
        val json = Json { ignoreUnknownKeys = true }
    }
}
