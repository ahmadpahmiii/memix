package app.memix.core.domain.shorts

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.drafts.UpdateDraftThumbnailUseCase
import app.memix.core.domain.drafts.copyName
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.ImportMediaUseCase
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.media.mediaCopyPaths
import app.memix.core.domain.media.withMediaCopyPaths
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.project.nowEpochUs
import app.memix.core.domain.project.part
import app.memix.core.domain.project.tracks
import app.memix.core.domain.project.withTracks
import app.memix.core.domain.project.withoutUnusedMeasures
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import app.memix.core.model.project.TimelineItem
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** What came of [SaveShortClipsUseCase]: how many drafts were made, and what stopped it before the last one. */
class SavedShortClips(val made: Int, val error: AppError?)

/**
 * Makes a draft of its own from every chosen part of a project, with everything that is on it there (L-65). The project itself stays as it is.
 *
 * A draft owns its files. A long video isn't copied for each of them: where the phone allows it the drafts share it by a hard link (iPhone), else only the stretch that is used is cut out of it,
 * with a little more on both sides to trim into (Android). Only a file that can't be cut is copied whole.
 */
class SaveShortClipsUseCase(
    private val repository: ProjectRepository,
    private val mediaFiles: MediaFiles,
    private val videoEngine: VideoEngine,
    private val leftoverCleaner: LeftoverMediaCleaner,
    private val updateThumbnail: UpdateDraftThumbnailUseCase,
    private val clock: Clock,
) {
    /** Named after [project], with a number ("Cat fail 1"). [onProgress] gets how many are done. */
    suspend operator fun invoke(project: Project, parts: List<BestPart>, onProgress: (Int) -> Unit): SavedShortClips {
        // The cleanup at start deletes folders without a saved draft, which these are until the end.
        leftoverCleaner.awaitDone()
        val nowUs = clock.nowEpochUs()
        val takenNames = repository.observeSummaries().first().mapTo(mutableSetOf()) { it.name }
        parts.forEachIndexed { index, part ->
            onProgress(index)
            val name = copyName(project.name, takenNames) { name, number -> "$name $number" }.also { takenNames += it }
            // The first is on top of the drafts, as it is the first here.
            val draft = project.part(part.startUs, part.endUs) { Uuid.random().toString() }.withoutUnusedMeasures()
                .copy(id = Uuid.random().toString(), name = name, createdAtEpochUs = nowUs, updatedAtEpochUs = nowUs - index)
            save(project.id, draft)?.let { return SavedShortClips(index, it) }
        }
        return SavedShortClips(parts.size, error = null)
    }

    private suspend fun save(fromId: String, draft: Project): AppError? {
        val folder = MediaPaths.projectFolder(draft.id)
        try {
            var own = draft
            for (path in draft.mediaCopyPaths().filter { MediaPaths.isInFolderOf(fromId, it) }) {
                own = when (val brought = own.bring(path)) {
                    is Outcome.Success -> brought.value
                    is Outcome.Failure -> return brought.error.also { mediaFiles.deleteFolder(folder) }
                }
            }
            val saved = repository.save(own)
            if (saved is Outcome.Failure) return saved.error.also { mediaFiles.deleteFolder(folder) }
            updateThumbnail(own)
            return null
        } catch (e: CancellationException) {
            withContext(NonCancellable) { mediaFiles.deleteFolder(folder) }
            throw e
        }
    }

    // This draft with the file at [path] in its own folder.
    private suspend fun Project.bring(path: String): Outcome<Project> {
        val linked = MediaPaths.inFolderOf(id, path)
        if (mediaFiles.link(path, linked)) return Outcome.Success(withMediaCopyPaths { if (it == path) linked else it })
        val size = mediaFiles.sizeOf(path)
        val span = spanIn(path)
        val source = span?.source
        val fileUs = source?.durationUs ?: 0L
        if (size != null && source != null && span.lengthUs * WORTH_CUTTING < fileUs) {
            val needed = (size.toDouble() * (span.lengthUs + 2 * SPARE_US) / fileUs).toLong()
            if (!hasRoomFor(needed)) return Outcome.Failure(AppError.StorageFull)
            val cut = MediaPaths.newCopy(id, MediaKind.VIDEO, extension = null)
            val held = videoEngine.cutPart(source, max(0L, span.fromUs - SPARE_US), min(fileUs, span.untilUs + SPARE_US), cut)
            if (held is Outcome.Success) return Outcome.Success(withTracks(tracks().map { track -> track.copy(items = track.items.map { it.movedTo(cut, path, held.value) }) }))
            if ((held as Outcome.Failure).error == AppError.StorageFull) return held
        }
        // A missing file stays missing in the new draft, as it is in this one.
        if (size != null) {
            if (!hasRoomFor(size)) return Outcome.Failure(AppError.StorageFull)
            if (mediaFiles.copyFile(path, linked) {} == CopyResult.STORAGE_FULL) return Outcome.Failure(AppError.StorageFull)
        }
        return Outcome.Success(withMediaCopyPaths { if (it == path) linked else it })
    }

    private suspend fun hasRoomFor(bytes: Long): Boolean {
        val needed = bytes + ImportMediaUseCase.HEADROOM_BYTES
        return mediaFiles.allocatableBytes() >= needed && mediaFiles.reserveBytes(needed)
    }

    private class Span(val source: MediaRef, val fromUs: Long, val untilUs: Long) {
        val lengthUs: Long get() = untilUs - fromUs
    }

    // What this draft plays of the video file at [path]; null when it isn't one, or when something else is kept in that file's own time (the shake of a steady clip, the eyes of one with eye contact).
    private fun Project.spanIn(path: String): Span? {
        val items = tracks().flatMap { it.items }.filter { it.sourceAt(path) != null }
        if (items.isEmpty() || items.any { it is MediaClip && (it.steady != null || it.eyeContact != null) }) return null
        val source = items.first().sourceAt(path)?.takeIf { it.kind == MediaKind.VIDEO } ?: return null
        return Span(source, items.minOf { it.trims().first }, items.maxOf { it.trims().last })
    }

    private fun TimelineItem.sourceAt(path: String): MediaRef? = when (this) {
        is MediaClip -> source
        is AudioClip -> source
        else -> null
    }?.takeIf { it.cachedCopyPath == path }

    private fun TimelineItem.trims(): LongRange = when (this) {
        is MediaClip -> trimInUs..trimOutUs
        is AudioClip -> trimInUs..trimOutUs
        else -> LongRange.EMPTY
    }

    // The same item, playing the same moments from the file at [cut], which holds only [held] of the one at [path].
    private fun TimelineItem.movedTo(cut: String, path: String, held: LongRange): TimelineItem {
        val moved = sourceAt(path)?.copy(cachedCopyPath = cut, durationUs = held.last - held.first) ?: return this
        return when (this) {
            is MediaClip -> copy(source = moved, trimInUs = trimInUs - held.first, trimOutUs = trimOutUs - held.first)
            is AudioClip -> copy(source = moved, trimInUs = trimInUs - held.first, trimOutUs = trimOutUs - held.first)
            else -> this
        }
    }

    private companion object {
        /** Room to make the clip longer again on both sides. */
        const val SPARE_US = 3_000_000L

        /** A file less than this many times as long as what is used of it is copied whole. */
        const val WORTH_CUTTING = 2
    }
}
