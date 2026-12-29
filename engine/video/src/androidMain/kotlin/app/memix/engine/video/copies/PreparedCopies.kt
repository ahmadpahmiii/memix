package app.memix.engine.video.copies

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import app.memix.core.domain.Logger
import app.memix.core.model.project.MediaRef
import app.memix.engine.video.voice.VoiceMaker
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Where one prepared copy stands (P4-10, L-59, L-61). */
internal sealed interface CopyState {
    /** The copy is on disk: [file] is what [range] asks for, the part it holds included. */
    data class Ready(val file: File, val range: CopyKey) : CopyState

    /** Being made; [percent] is 0 to 100. */
    data class Preparing(val percent: Int) : CopyState

    /** The file has pictures enough for the slow clip as it is, so no copy is made (L-59). */
    data object NotNeeded : CopyState

    /** Making it failed; the clip plays without it until the editor switches what it was for off ([noSpace]: the phone is full). */
    data class Failed(val noSpace: Boolean, val tooLong: Boolean = false) : CopyState
}

/**
 * The prepared copies of the app (reversed P4-10, smooth L-59) and the files that say where the voice is in a sound (L-61): a cache folder of finished copies with stable names, and the one background worker that makes the missing ones.
 * The preview and the export both ask through [request]; a copy no one asks for any more is cancelled at once (switching it off, Undo, closing the editor), a
 * finished one is kept for a week or until the folder passes [CACHE_LIMIT_BYTES]. Copies are made one at a time: each holds a decoder, an encoder and GL.
 */
internal class PreparedCopies(
    private val context: Context,
    private val folder: File,
    ioDispatcher: CoroutineDispatcher,
    private val maker: CopyMaker,
    private val voiceMaker: VoiceMaker,
    private val logger: Logger,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val oneAtATime = Mutex()
    private val lock = Any()
    private val wanted = HashMap<Any, Map<CopyKey, Uri>>()
    private val jobs = HashMap<CopyKey, Job>()
    private val percents = ConcurrentHashMap<CopyKey, Int>()
    private val failures = ConcurrentHashMap<CopyKey, CopyState.Failed>()
    private val notNeeded = ConcurrentHashMap.newKeySet<CopyKey>()
    @Volatile private var tidied = false

    private val mutableChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Emits when any copy's progress moved, one finished or one failed. */
    val changes: SharedFlow<Unit> = mutableChanges.asSharedFlow()

    /**
     * [owner] needs these ranges ([sources] has each one's file) and nothing else: missing copies start being made, and copies no owner needs any more are
     * cancelled and forgotten. Reads the cache folder: call off the main thread. Returns each range's state.
     */
    fun request(owner: Any, sources: Map<CopyKey, Uri>): Map<CopyKey, CopyState> {
        tidyOnce()
        synchronized(lock) {
            wanted[owner] = sources
            for ((key, uri) in sources) {
                if (stateOf(key) == null) startJob(key, uri)
            }
            dropUnwanted()
        }
        return sources.keys.associateWith { stateOf(it) ?: CopyState.Preparing(0) }
    }

    /** [owner] needs nothing: every copy only it wanted is cancelled. */
    fun release(owner: Any) {
        synchronized(lock) {
            wanted.remove(owner)
            dropUnwanted()
        }
    }

    /**
     * Waits until every range of [sources] is a finished copy, for the export; [onProgress] gets 0 to 1 of the slowest. Throws [CopyException] when one
     * fails. Cancelling the caller releases what only it wanted.
     */
    suspend fun awaitAll(owner: Any, sources: Map<CopyKey, Uri>, onProgress: (Float) -> Unit): Map<CopyKey, CopyState> {
        try {
            while (true) {
                val states = request(owner, sources)
                states.values.filterIsInstance<CopyState.Failed>().firstOrNull()?.let { throw CopyException("A copy failed", noSpace = it.noSpace, tooLong = it.tooLong) }
                if (states.values.all { it is CopyState.Ready || it is CopyState.NotNeeded }) return states
                val total = states.values.sumOf { (it as? CopyState.Preparing)?.percent ?: FULL_PERCENT }
                onProgress(total / (states.size * FULL_PERCENT.toFloat()))
                // A change that lands between the check above and this wait is not replayed, so the wait is short and the states are read again.
                withTimeoutOrNull(POLL_MS) { changes.first() }
            }
        } finally {
            release(owner)
        }
    }

    /** The state of [key]: a finished copy that holds its range, else its running job, else its failure; null when nothing has been started for it. */
    fun stateOf(key: CopyKey): CopyState? {
        if (key in notNeeded) return CopyState.NotNeeded
        readyFor(key)?.let { return it }
        failures[key]?.let { return it }
        percents[key]?.let { return CopyState.Preparing(it) }
        return null
    }

    // A finished copy of the same source and kind whose range holds [key]'s: trimming a reversed clip down reuses its copy.
    private fun readyFor(key: CopyKey): CopyState.Ready? {
        val prefix = sourcePrefix(key.source)
        val files = folder.listFiles { file -> file.name.startsWith(prefix) }.orEmpty()
        for (file in files) {
            val held = keyOf(file.name, key) ?: continue
            if (held.serves(key)) {
                // Used now: the clean-up leaves it alone.
                file.setLastModified(System.currentTimeMillis())
                return CopyState.Ready(file, held)
            }
        }
        return null
    }

    private fun startJob(key: CopyKey, uri: Uri) {
        percents[key] = 0
        jobs[key] = scope.launch {
            val self = coroutineContext[Job]
            try {
                oneAtATime.withLock {
                    // Turned off and on again while an older job for this range was still running: its copy may be there now.
                    if (readyFor(key) == null) {
                        if (hasPicturesEnough(key, uri)) notNeeded += key else make(key, uri)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CopyException) {
                logger.error(TAG, "A copy failed: ${e.message}", e)
                failures[key] = CopyState.Failed(e.noSpace, e.tooLong)
            } catch (e: Exception) {
                // A codec or file error of any kind: the clip plays without its copy and the editor switches what it was for off.
                logger.error(TAG, "A copy failed", e)
                failures[key] = CopyState.Failed(noSpace = false)
            } finally {
                // Only this job's own entries: a newer job for the same range (after a cancel and a new request) keeps its.
                synchronized(lock) {
                    if (jobs[key] === self) {
                        jobs.remove(key)
                        percents.remove(key)
                    }
                }
                mutableChanges.tryEmit(Unit)
            }
        }
    }

    private suspend fun make(key: CopyKey, uri: Uri) {
        val target = File(folder, copyName(key))
        var lastPercent = 0
        val onProgress = { fraction: Float ->
            val percent = (fraction * FULL_PERCENT).toInt().coerceIn(0, FULL_PERCENT)
            if (percent != lastPercent) {
                lastPercent = percent
                percents[key] = percent
                mutableChanges.tryEmit(Unit)
            }
        }
        if (key.sound != null) voiceMaker.make(key, uri, target, onProgress) else maker.make(key, uri, target, onProgress)
        logger.debug(TAG, "Prepared ${key.spanUs / MICROS_PER_MS} ms into ${target.name} (${target.length() / BYTES_PER_KB} KB)")
        trimCache()
    }

    // Called with [lock] held: cancels the jobs no owner wants and forgets old failures, so switching it on again tries again.
    private fun dropUnwanted() {
        val needed = wanted.values.flatMap { it.keys }.toSet()
        jobs.filterKeys { it !in needed }.forEach { (key, job) ->
            job.cancel()
            jobs.remove(key)
            percents.remove(key)
        }
        failures.keys.filter { it !in needed }.forEach { failures.remove(it) }
    }

    // Once per process: unfinished files from a killed run go, then copies not used for a week, then the oldest until the folder fits.
    private fun tidyOnce() {
        if (tidied) return
        tidied = true
        val files = folder.listFiles().orEmpty()
        files.filter { it.name.endsWith(TEMP_SUFFIX) }.forEach { it.delete() }
        val now = System.currentTimeMillis()
        val copies = files.filter(::isCopy)
        copies.filter { now - it.lastModified() > MAX_AGE_MS }.forEach { it.delete() }
        trimCache()
    }

    // Oldest copies go until the folder fits; a copy a currently requested range reads from never does.
    private fun trimCache() {
        val inUse = synchronized(lock) { wanted.values.flatMap { it.keys } }
        val copies = folder.listFiles(::isCopy).orEmpty()
        var total = copies.sumOf { it.length() }
        for (file in copies.sortedBy { it.lastModified() }) {
            if (total <= CACHE_LIMIT_BYTES) break
            // Until a clip's smooth copy is there it may still play its reversed one.
            if (inUse.any { key -> servedBy(file, key) || servedBy(file, key.copy(smooth = null)) }) continue
            total -= file.length()
            file.delete()
        }
    }

    private fun isCopy(file: File) = file.name.endsWith(COPY_SUFFIX) || file.name.endsWith(VOICE_SUFFIX)

    // One file says where the voice is, for only the voice and for only the rest, forward and backward.
    private fun suffixOf(key: CopyKey) = if (key.sound != null) VOICE_SUFFIX else COPY_SUFFIX

    private fun servedBy(file: File, key: CopyKey): Boolean = file.name.startsWith(sourcePrefix(key.source)) && keyOf(file.name, key)?.serves(key) == true

    // A name that is the same on every launch: a hash of the source file, then the range it holds and what else it is.
    private fun copyName(key: CopyKey): String = "${sourcePrefix(key.source)}${key.startUs}_${key.endUs}${if (key.tag.isEmpty()) "" else "_${key.tag}"}${suffixOf(key)}"

    private fun sourcePrefix(source: MediaRef): String {
        val digest = MessageDigest.getInstance("SHA-1").digest("${source.cachedCopyPath ?: source.origin}".toByteArray())
        return digest.take(HASH_BYTES).joinToString("") { "%02x".format(it) } + "_"
    }

    // What the copy called [name] is, given that it is of [wanted]'s source; null when it is of another kind or no copy at all.
    private fun keyOf(name: String, wanted: CopyKey): CopyKey? {
        if (!name.endsWith(suffixOf(wanted))) return null
        val parts = name.removeSuffix(suffixOf(wanted)).split('_')
        if (parts.size < 3 || parts.getOrElse(3) { "" } != wanted.tag) return null
        return wanted.copy(startUs = parts[1].toLongOrNull() ?: return null, endUs = parts[2].toLongOrNull() ?: return null)
    }

    // Whether the file itself has a picture for each one the slow clip shows, as one filmed at 240 a second has at an eighth of the speed. Read from the times of its first pictures.
    private fun hasPicturesEnough(key: CopyKey, uri: Uri): Boolean {
        // A copy that is only reversed keeps 30 pictures a second of the file, so a slow clip that plays backward always gets its own.
        val smooth = key.smooth?.takeIf { !key.reversed } ?: return false
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") } ?: return false
            extractor.selectTrack(track)
            extractor.seekTo(key.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val times = ArrayList<Long>()
            while (times.size < PICTURES_LOOKED_AT && extractor.sampleTime >= 0) {
                times += extractor.sampleTime
                extractor.advance()
            }
            return times.size > 1 && (times.max() - times.min()) / (times.size - 1) <= smooth.finestGapUs * NEARLY_ENOUGH
        } finally {
            extractor.release()
        }
    }

    private companion object {
        const val TAG = "MemixCopies"
        const val PICTURES_LOOKED_AT = 60
        const val NEARLY_ENOUGH = 1.05
        const val COPY_SUFFIX = ".mp4"
        const val VOICE_SUFFIX = ".voice"
        const val TEMP_SUFFIX = ".tmp"
        const val HASH_BYTES = 10
        const val FULL_PERCENT = 100
        const val POLL_MS = 500L
        const val MICROS_PER_MS = 1_000L
        const val BYTES_PER_KB = 1024
        const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        const val CACHE_LIMIT_BYTES = 1024L * 1024 * 1024
    }
}
