package app.memix.core.data.template

import app.memix.core.data.db.MemixDatabase
import app.memix.core.data.nowEpochUs
import app.memix.core.domain.Logger
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.template.TemplateAssetPaths
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "TemplateFileCache"

/** Files found on disk with no row (downloaded before L-10) count as the least recently used, so a trim takes them first. */
private const val ADOPTED_LAST_USED_EPOCH_US = 0L

/**
 * What the phone knows about the files under `templates/`: the `template_file` rows (TemplateFiles.sq) with each file's size and
 * last use, and the trim that keeps their total within [limitBytes] by removing the least recently used first (L-10). The sound
 * cache's rule (FileSoundDownloads), over its own table: a template's files are protected by folder through [hold], where sounds
 * are protected by id through pins.
 *
 * A row is written after its file is whole ([recorded]); the trim removes the row before the file, so a crash in between leaves a
 * stray file (adopted by the next [sweep]), never a row without a file. Every function does its disk and database work on
 * [ioDispatcher] and logs a failure instead of throwing: the cache is an optimization, a download never fails because of it.
 */
internal class TemplateFileCache(
    database: Lazy<MemixDatabase>,
    private val mediaFiles: MediaFiles,
    private val clock: Clock,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
    private val limitBytes: Long,
) {
    private val queries by lazy { database.value.templateFilesQueries }
    private val trimMutex = Mutex()
    private val holds = MutableStateFlow<Map<String, Int>>(emptyMap())

    /**
     * Protects the files of [templateId] from the trim until the matching [release]. Calls nest. Takes the trim's lock, so a hold can never
     * land between the trim's check of the holds and its delete: a trim running now finishes first, a later one sees the hold.
     */
    suspend fun hold(templateId: String) = trimMutex.withLock {
        holds.update {
            val folder = TemplateAssetPaths.folderOf(templateId)
            it + (folder to ((it[folder] ?: 0) + 1))
        }
    }

    fun release(templateId: String) = holds.update {
        val folder = TemplateAssetPaths.folderOf(templateId)
        val left = (it[folder] ?: 0) - 1
        if (left > 0) it + (folder to left) else it - folder
    }

    /** The file at [path] was written whole: remember its size, as used now. */
    suspend fun recorded(path: String, sizeBytes: Long) {
        guarded("record $path") { queries.insertFile(path, folderOf(path), sizeBytes, clock.nowEpochUs()) }
    }

    /** The file at [path] was used (shown as ready, or read to copy into a project). A path with no row is ignored. */
    suspend fun used(path: String) {
        guarded("mark $path used") { queries.touchFile(clock.nowEpochUs(), path) }
    }

    /** The file at [path] is gone from the disk: forget its row. */
    suspend fun forget(path: String) {
        guarded("forget $path") { queries.deleteFile(path) }
    }

    /**
     * At launch, before any download writes: removes copies cut short by a crash, drops the rows of files that are gone, adopts the
     * files that have no row, then trims. Run once per process. Callers that read or write files ([FileTemplateAssets]) join it first: that
     * is what makes the row deletions and adoptions safe, since no download or use can race with them, and a temporary file in progress is
     * never taken for a leftover.
     */
    suspend fun sweep() {
        guarded("sweep the template files") {
            mediaFiles.deleteUnfinishedCopies(TemplateAssetPaths.FOLDER)
            val (present, gone) = queries.selectPaths().executeAsList().partition { mediaFiles.sizeOf(it) != null }
            gone.forEach { queries.deleteFile(it) }
            val known = present.toSet()
            for (folder in mediaFiles.listFolders(TemplateAssetPaths.FOLDER)) {
                val folderPath = "${TemplateAssetPaths.FOLDER}/$folder"
                for (path in mediaFiles.listFiles(folderPath).filter { it !in known }) {
                    val size = mediaFiles.sizeOf(path) ?: continue
                    queries.insertFileIfNew(path, folderPath, size, ADOPTED_LAST_USED_EPOCH_US)
                }
            }
        }
        trim()
    }

    /**
     * Removes the least recently used files until the total is at most the limit. Skips every folder that is [hold]-ed; the rows of
     * files that are gone are dropped and not counted, so a missing file never causes a good one to be removed.
     */
    suspend fun trim() {
        guarded("trim the template files") {
            trimMutex.withLock {
                if (queries.selectTotalBytes().executeAsOne() <= limitBytes) return@withLock
                val present = queries.selectFilesOldestFirst().executeAsList().filter { row ->
                    (mediaFiles.sizeOf(row.path) != null).also { if (!it) queries.deleteFile(row.path) }
                }
                var total = present.sumOf { it.size_bytes }
                for (row in present) {
                    if (total <= limitBytes) break
                    if (row.folder in holds.value) continue
                    queries.deleteFile(row.path)
                    mediaFiles.delete(listOf(row.path))
                    total -= row.size_bytes
                }
            }
        }
    }

    private fun folderOf(path: String): String = path.substringBeforeLast('/')

    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        withContext(ioDispatcher) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "Could not $what", e)
            }
        }
    }
}
