package app.memix.core.domain.template

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.ProjectSource
import app.memix.core.domain.SoundTab
import app.memix.core.domain.catalog.SoundCatalogRepository
import app.memix.core.domain.drafts.UpdateDraftThumbnailUseCase
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.project.CreatePhotoProjectUseCase
import app.memix.core.domain.project.CreateVideoProjectUseCase
import app.memix.core.domain.project.SaveProjectUseCase
import app.memix.core.domain.sound.PickedSound
import app.memix.core.domain.sound.PlaceSoundInProjectUseCase
import app.memix.core.domain.sound.PrepareSoundUseCase
import app.memix.core.domain.sound.SoundDownloads
import app.memix.core.domain.sound.SoundLibrary
import app.memix.core.domain.video.ReadFreezePictureUseCase
import app.memix.core.model.catalog.CatalogSound
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSide
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "OpenTemplate"

/** The project [OpenTemplateInEditorUseCase] saved: which editor opens it. */
data class OpenedTemplate(val projectId: String, val type: ProjectType)

/**
 * Open in editor (spec P4-05 → Open in editor): turns [Template] and the user's [TemplateFill] into a saved draft the matching editor
 * opens. The template's own files, its sound cues and the last-frame stills for short clips are put into the new project's folder
 * first, so the project survives a cleared cache ([buildProjectFromTemplate] then makes the ordinary project, which is saved once).
 * Nothing is saved when anything fails, and the files made for it are deleted; the user's clips stay in the fill.
 *
 * Fails with [AppError.NotFound] when the template's files are not on the phone (the screen asks for them first) or a clip slot is empty,
 * [AppError.StorageFull] when the phone has no room, [AppError.Unexpected] when the save fails. A sound or still that cannot be made is left out, like a refused edit.
 */
class OpenTemplateInEditorUseCase(
    private val assets: TemplateAssets,
    private val mediaFiles: MediaFiles,
    private val inspector: MediaInspector,
    private val soundLibrary: SoundLibrary,
    private val soundCatalog: SoundCatalogRepository,
    private val soundDownloads: SoundDownloads,
    private val prepareSound: PrepareSoundUseCase,
    private val placeSound: PlaceSoundInProjectUseCase,
    private val readFreezePicture: ReadFreezePictureUseCase,
    private val createVideoProject: CreateVideoProjectUseCase,
    private val createPhotoProject: CreatePhotoProjectUseCase,
    private val saveProject: SaveProjectUseCase,
    private val updateThumbnail: UpdateDraftThumbnailUseCase,
    private val leftoverCleaner: LeftoverMediaCleaner,
    private val fills: TemplateFills,
    private val analytics: Analytics,
    private val logger: Logger,
) {
    suspend operator fun invoke(template: Template, fill: TemplateFill): Outcome<OpenedTemplate> {
        val spec = template.spec
        if (spec.mediaSlots.any { fill.media[it.id] == null }) return Outcome.Failure(AppError.NotFound)
        fills.beginOpen(template.id)
        // Paths of every file made for the project besides the user's clips; a failure or a cancel (Back while it runs) deletes them.
        val made = mutableListOf<String>()
        var saved = false
        try {
            // The launch cleanup deletes folders of unsaved projects, which this one is until it is saved.
            leftoverCleaner.awaitDone()
            val parts = when (val result = makeParts(template, fill, made)) {
                is Outcome.Failure -> return result
                is Outcome.Success -> result.value
            }
            val project = buildProjectFromTemplate(template, emptyProject(template, fill.projectId), parts)
            // Saving and letting go of the fill are one step: a cancel between them would leave a saved project whose id the next open reuses, overwriting the user's edits.
            return withContext(NonCancellable) {
                when (val result = saveProject(project)) {
                    is Outcome.Failure -> result
                    is Outcome.Success -> {
                        saved = true
                        fills.finish(template.id)
                        analytics.log(AnalyticsEvent.ProjectCreate(editor = project.type, source = ProjectSource.TEMPLATE, templateId = template.id))
                        updateThumbnail(project)
                        Outcome.Success(OpenedTemplate(project.id, project.type))
                    }
                }
            }
        } finally {
            fills.endOpen(template.id)
            if (!saved) withContext(NonCancellable) { mediaFiles.delete(made) }
        }
    }

    private fun emptyProject(template: Template, projectId: String): Project {
        val empty = if (template.kind.side == TemplateSide.VIDEO) createVideoProject() else createPhotoProject()
        return empty.copy(id = projectId)
    }

    // Every file the project will own besides the user's clips; [made] collects them so a failure can delete them.
    private suspend fun makeParts(template: Template, fill: TemplateFill, made: MutableList<String>): Outcome<TemplateBuildParts> {
        // The cache may be trimmed at any time, so its files are held until the copy is made.
        val mainAsset = when (val copied = assets.whileInUse(template) { copyMainAsset(template, fill.projectId, made) }) {
            is Outcome.Failure -> return copied
            is Outcome.Success -> copied.value
        }
        val cueSounds = placeCueSounds(template, fill.projectId, made) ?: return Outcome.Failure(AppError.StorageFull)
        val holds = makeHoldPictures(template, fill, made) ?: return Outcome.Failure(AppError.StorageFull)
        return Outcome.Success(TemplateBuildParts(fill.media, mainAsset, cueSounds, holds, fill.captions))
    }

    // The template's video (green screen, character) or ready picture is the first of its files; the other kinds build from the user's media alone.
    private suspend fun copyMainAsset(template: Template, projectId: String, made: MutableList<String>): Outcome<MediaRef?> {
        if (template.kind == TemplateKind.VIDEO_PRESET || template.kind == TemplateKind.PHOTO_FORMAT) return Outcome.Success(null)
        val assetPath = template.assetPaths.firstOrNull() ?: return Outcome.Failure(AppError.NotFound)
        // Ready does not keep the files: a trim since then may have taken them, so fetch them once more before giving up.
        val source = assets.fileOf(template, assetPath) ?: fetchAgain(template, assetPath) ?: return Outcome.Failure(AppError.NotFound)
        val kind = kindOfFile(source) ?: return Outcome.Failure(AppError.NotFound)
        val destination = MediaPaths.newCopy(projectId, kind, source.substringAfterLast('.', ""))
        made += destination
        // Link where the platform allows it (most phones refuse), else copy. Either way the project's file is independent of the cache: a trim never touches it.
        if (!mediaFiles.link(source, destination)) {
            when (mediaFiles.copyFile(source, destination) { }) {
                CopyResult.COPIED -> Unit
                CopyResult.STORAGE_FULL -> return Outcome.Failure(AppError.StorageFull)
                CopyResult.UNREADABLE -> return Outcome.Failure(AppError.NotFound)
            }
        }
        val facts = inspector.inspect(destination, kind)
        if (facts == null) {
            mediaFiles.delete(listOf(destination))
            return Outcome.Failure(AppError.NotFound)
        }
        return Outcome.Success(
            MediaRef(MediaOrigin.CatalogItem("$ORIGIN_PREFIX${template.id}"), kind, destination, facts.durationUs, facts.pixelSize, facts.hasAudio),
        )
    }

    private suspend fun fetchAgain(template: Template, assetPath: String): String? {
        if (assets.prepare(template).last() !is TemplateAssetsState.Ready) return null
        return assets.fileOf(template, assetPath)
    }

    // A cue is a starter-pack or library sound by its catalog id; one the phone does not have and can't get is skipped. Null: the phone is full.
    private suspend fun placeCueSounds(template: Template, projectId: String, made: MutableList<String>): Map<Int, MediaRef>? {
        if (template.spec.soundCues.isEmpty()) return emptyMap()
        val starters = soundLibrary.starterSounds().associateBy { it.id }
        val known = starters + fetchLibrarySounds(template.spec.soundCues.mapTo(HashSet()) { it.soundId } - starters.keys)
        val placed = HashMap<Int, MediaRef>()
        template.spec.soundCues.forEachIndexed { index, cue ->
            val sound = known[cue.soundId] ?: return@forEachIndexed logger.debug(TAG, "Sound cue $index skipped: not on this phone")
            val prepared = (prepareSound(sound) as? Outcome.Success)?.value ?: return@forEachIndexed logger.debug(TAG, "Sound cue $index skipped: it won't play")
            val picked = PickedSound(sound.id, sound.title, prepared.media, SoundTab.GLOBAL, prepared.bundled)
            when (val file = placeSound(projectId, picked)) {
                is Outcome.Success -> {
                    placed[index] = file.value
                    if (!prepared.bundled) file.value.cachedCopyPath?.let(made::add)
                }
                is Outcome.Failure -> if (file.error == AppError.StorageFull) return null else logger.debug(TAG, "Sound cue $index skipped")
            }
        }
        return placed
    }

    // Without a connection, or after [SOUND_WAIT], the template opens with the sounds that are here.
    private suspend fun fetchLibrarySounds(ids: Set<String>): Map<String, CatalogSound> {
        val sounds = withTimeoutOrNull(SOUND_WAIT) { soundCatalog.soundsOf(ids) }.orEmpty()
        withTimeoutOrNull(SOUND_WAIT) { sounds.forEach { if (soundDownloads.downloadedFile(it.id) == null) soundDownloads.download(it).last() } }
        return sounds.associate { it.id to it.toCatalogSound() }
    }

    // A still of the last frame for every clip shorter than its slot. Null: the phone is full.
    private suspend fun makeHoldPictures(template: Template, fill: TemplateFill, made: MutableList<String>): Map<String, MediaRef>? {
        val pictures = HashMap<String, MediaRef>()
        for (slot in template.spec.mediaSlots) {
            val clip = fill.media[slot.id] ?: continue
            if (holdUsOf(slot, clip) <= 0L) continue
            val lastFrameUs = ((clip.durationUs ?: continue) - ONE_FRAME_US).coerceAtLeast(0L)
            when (val picture = readFreezePicture(fill.projectId, clip, lastFrameUs)) {
                is Outcome.Success -> {
                    pictures[slot.id] = picture.value
                    picture.value.cachedCopyPath?.let(made::add)
                }
                is Outcome.Failure -> if (picture.error == AppError.StorageFull) return null else logger.debug(TAG, "No still for slot ${slot.id}: the clip plays on its own")
            }
        }
        return pictures
    }

    private fun kindOfFile(path: String): MediaKind? = when (path.substringAfterLast('.', "").lowercase()) {
        "mp4", "mov", "webm", "mkv", "3gp" -> MediaKind.VIDEO
        "webp", "png", "jpg", "jpeg" -> MediaKind.IMAGE
        else -> null
    }

    private companion object {
        const val ORIGIN_PREFIX = "template/"
        val SOUND_WAIT = 15.seconds
    }
}
