package app.memix.core.data.drafts

import app.memix.core.domain.Logger
import app.memix.core.domain.drafts.AppFilePlaces
import app.memix.core.domain.drafts.BundleHead
import app.memix.core.domain.drafts.FileBundles
import app.memix.core.domain.drafts.UnpackedFile
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaPaths
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/** [FileBundles] on the phone's disk, the same bytes on Android and iOS: [MAGIC], how long the head is (4 bytes, the highest first), the head, then the files one after another. */
internal class DiskFileBundles(private val places: AppFilePlaces, private val ioDispatcher: CoroutineDispatcher, private val logger: Logger) : FileBundles {
    private val disk = SystemFileSystem

    override suspend fun pack(head: ByteArray, files: List<String>, destination: String, onProgress: (Float) -> Unit): CopyResult = onDisk {
        val sizes = files.map { disk.metadataOrNull(pathOf(it))?.size ?: throw IOException("A file is gone") }
        val bar = Bar(sizes.sum(), onProgress)
        writeWhole(destination) { sink ->
            val start = Buffer().apply {
                write(MAGIC)
                writeInt(head.size)
                write(head)
            }
            sink.write(start, start.size)
            files.forEachIndexed { at, file -> disk.source(pathOf(file)).use { copy(it, Buffer(), sink, sizes[at], bar) } }
        }
    }

    override suspend fun head(path: String): BundleHead? = withContext(ioDispatcher) {
        try {
            disk.source(pathOf(path)).buffered().use { source ->
                if (!source.request(MAGIC.size + 4L) || !source.readByteArray(MAGIC.size).contentEquals(MAGIC)) return@use null
                val size = source.readInt()
                if (size in 0..MOST_HEAD_BYTES && source.request(size.toLong())) BundleHead(source.readByteArray(size), MAGIC.size + 4L + size) else null
            }
        } catch (e: IOException) {
            null
        }
    }

    override suspend fun unpack(path: String, head: BundleHead, files: List<UnpackedFile>, onProgress: (Float) -> Unit): CopyResult = onDisk {
        val bar = Bar(files.sumOf { it.sizeBytes }, onProgress)
        disk.source(pathOf(path)).use { source ->
            // What was read past the end of one file is the start of the next.
            val ahead = Buffer()
            while (ahead.size < head.filesStartAt) if (source.readAtMostTo(ahead, CHUNK_BYTES) < 0) throw IOException("The file is shorter than its head")
            ahead.skip(head.filesStartAt)
            for (file in files) writeWhole(file.destination) { copy(source, ahead, it, file.sizeBytes, bar) }
        }
    }

    private suspend fun copy(source: RawSource, ahead: Buffer, sink: RawSink, bytes: Long, bar: Bar) {
        var left = bytes
        while (left > 0) {
            currentCoroutineContext().ensureActive()
            if (ahead.size == 0L && source.readAtMostTo(ahead, CHUNK_BYTES) < 0) throw IOException("The file ends too early")
            val part = minOf(left, ahead.size)
            sink.write(ahead, part)
            left -= part
            bar.moved(part)
        }
    }

    // Under another name until it is whole, like every copy (MediaFiles.copy).
    private suspend fun writeWhole(destination: String, write: suspend (RawSink) -> Unit) {
        val target = pathOf(destination)
        val unfinished = pathOf(destination + MediaPaths.UNFINISHED_SUFFIX)
        target.parent?.let { disk.createDirectories(it) }
        var isWhole = false
        try {
            disk.sink(unfinished).use { write(it) }
            disk.atomicMove(unfinished, target)
            isWhole = true
        } finally {
            if (!isWhole) disk.delete(unfinished, mustExist = false)
        }
    }

    private suspend fun onDisk(work: suspend () -> Unit): CopyResult = withContext(ioDispatcher) {
        try {
            work()
            CopyResult.COPIED
        } catch (e: IOException) {
            val message = e.message.orEmpty()
            if ("ENOSPC" in message || "No space left" in message) return@withContext CopyResult.STORAGE_FULL
            // Logged without the message, which can quote a path.
            logger.error(TAG, "A draft file couldn't be written or read: ${e::class.simpleName}")
            CopyResult.UNREADABLE
        }
    }

    private fun pathOf(path: String) = Path(places.absolute(path))

    private class Bar(private val total: Long, private val onProgress: (Float) -> Unit) {
        private var done = 0L

        fun moved(bytes: Long) {
            done += bytes
            onProgress(done.toFloat() / total)
        }
    }

    private companion object {
        const val TAG = "DraftFile"
        val MAGIC = "MEMIXDRAFT1\n".encodeToByteArray()
        const val CHUNK_BYTES = 256L * 1024

        /** The longest project with every list full is a few megabytes. */
        const val MOST_HEAD_BYTES = 64 * 1024 * 1024
    }
}
