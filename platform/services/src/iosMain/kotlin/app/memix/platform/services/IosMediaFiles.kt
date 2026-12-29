@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import app.memix.core.domain.Logger
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.media.PickedFile
import app.memix.core.model.project.MediaOrigin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileHandle
import platform.Foundation.fileHandleForReadingFromURL
import platform.Foundation.fileHandleForWritingToURL
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSFileType
import platform.Foundation.NSFileTypeDirectory
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLVolumeAvailableCapacityForImportantUsageKey
import platform.Foundation.NSUnderlyingErrorKey
import platform.Foundation.NSDataReadingMappedIfSafe
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile

/**
 * Picked media and the app's own copies on iOS. A picked item reaches [copy] as a file the pickers already staged in the temporary folder (`StagedPicks`:
 * PHPicker and the document picker both hand out files that vanish with their callback), so a copy here is file to file, with the same rules as Android's:
 * a `.part` name until complete, synced, then renamed; cancelling deletes the unfinished file. Every path is relative to Application Support ([AppFileSystem]).
 */
internal class IosMediaFiles(
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : MediaFiles {
    private val fileManager: NSFileManager get() = NSFileManager.defaultManager

    override suspend fun describe(origin: MediaOrigin): PickedFile? = withContext(ioDispatcher) {
        origin.pickedItem()?.let { return@withContext it.describe() }
        val path = origin.stagedPath() ?: return@withContext null
        if (!fileManager.isReadableFileAtPath(path)) return@withContext null
        val extension = path.substringAfterLast('.', missingDelimiterValue = "").lowercase().ifEmpty { null }
        PickedFile(
            displayName = path.substringAfterLast('/'),
            mimeType = extension?.let(::mimeTypeOfExtension),
            sizeBytes = sizeAt(path),
            extension = extension,
        )
    }

    override suspend fun copy(origin: MediaOrigin, destination: String, onBytesCopied: (Long) -> Unit): CopyResult =
        withContext(ioDispatcher) {
            val picked = origin.pickedItem()
            if (picked != null) copyPicked(origin, picked, destination, onBytesCopied) else copyStaged(origin.stagedPath(), destination, onBytesCopied)
        }

    override suspend fun deletePicked(origin: MediaOrigin) {
        withContext(ioDispatcher) { origin.stagedPath()?.let(StagedPicks::deleteIfStaged) }
    }

    override suspend fun write(bytes: ByteArray, destination: String): CopyResult = withContext(ioDispatcher) {
        if (!AppFileSystem.prepareFolderFor(destination)) return@withContext CopyResult.UNREADABLE
        val target = AppFileSystem.absolutePath(destination)
        val unfinished = target + MediaPaths.UNFINISHED_SUFFIX
        val written = bytes.toNSData().writeToFile(unfinished, atomically = false)
        if (written && replace(unfinished, target)) return@withContext CopyResult.COPIED
        fileManager.removeItemAtPath(unfinished, null)
        if (freeBytes() < bytes.size) CopyResult.STORAGE_FULL else CopyResult.UNREADABLE
    }

    // A hard link inside the app's container is allowed on iOS, so a duplicated draft costs nothing.
    override suspend fun link(source: String, destination: String): Boolean = withContext(ioDispatcher) {
        val from = AppFileSystem.absolutePath(source)
        if (!AppFileSystem.exists(from) || !AppFileSystem.prepareFolderFor(destination)) return@withContext false
        fileManager.linkItemAtPath(from, toPath = AppFileSystem.absolutePath(destination), error = null)
    }

    override suspend fun copyFile(source: String, destination: String, onBytesCopied: (Long) -> Unit): CopyResult =
        withContext(ioDispatcher) { copyFileTo(AppFileSystem.absolutePath(source), destination, onBytesCopied) }

    override suspend fun sizeOf(path: String): Long? = withContext(ioDispatcher) {
        sizeAt(AppFileSystem.absolutePath(path))?.takeIf { !isFolder(AppFileSystem.absolutePath(path)) }
    }

    override suspend fun read(path: String): ByteArray? = withContext(ioDispatcher) {
        NSData.dataWithContentsOfFile(AppFileSystem.absolutePath(path), NSDataReadingMappedIfSafe, error = null)?.toByteArray()
    }

    override suspend fun delete(paths: List<String>) = withContext(ioDispatcher) {
        for (path in paths) {
            val file = AppFileSystem.absolutePath(path)
            fileManager.removeItemAtPath(file, null)
            // Only the project folder it sat in, never the media root above it.
            val folder = path.substringBeforeLast('/', missingDelimiterValue = "")
            if (folder.contains('/') && fileManager.contentsOfDirectoryAtPath(AppFileSystem.absolutePath(folder), null)?.isEmpty() == true) {
                fileManager.removeItemAtPath(AppFileSystem.absolutePath(folder), null)
            }
        }
    }

    override suspend fun listFolders(parent: String): List<String> = withContext(ioDispatcher) {
        namesIn(parent).filter { isFolder(AppFileSystem.absolutePath("$parent/$it")) }
    }

    override suspend fun listFiles(folder: String): List<String> = withContext(ioDispatcher) {
        namesIn(folder).filter { !isFolder(AppFileSystem.absolutePath("$folder/$it")) }.map { "$folder/$it" }
    }

    override suspend fun deleteFolder(path: String) {
        withContext(ioDispatcher) { fileManager.removeItemAtPath(AppFileSystem.absolutePath(path), null) }
    }

    override suspend fun deleteUnfinishedCopies(parent: String) = withContext(ioDispatcher) {
        val base = AppFileSystem.absolutePath(parent)
        val names = fileManager.subpathsAtPath(base).orEmpty().filterIsInstance<String>()
        names.filter { it.endsWith(MediaPaths.UNFINISHED_SUFFIX) }.forEach { fileManager.removeItemAtPath("$base/$it", null) }
    }

    override suspend fun allocatableBytes(): Long = withContext(ioDispatcher) { freeBytes() }

    // iOS makes room itself: "important usage" capacity already counts what the system would purge, and it purges when the write needs it.
    override suspend fun reserveBytes(bytes: Long): Boolean = withContext(ioDispatcher) { freeBytes() >= bytes }

    // A document-picker file is deleted once copied (a retry after a full disk keeps it, as the import copies the same origin again).
    private suspend fun copyStaged(path: String?, destination: String, onBytesCopied: (Long) -> Unit): CopyResult =
        copyFileTo(path, destination, onBytesCopied).also { if (it == CopyResult.COPIED && path != null) StagedPicks.deleteIfStaged(path) }

    // A PHPicker item: load it first (an iCloud video downloads here, with no bytes reported, while the import screen shows its waiting look), then copy
    // the staged file. The staged file goes whatever happens; a retry after a full disk loads the item again.
    private suspend fun copyPicked(origin: MediaOrigin, item: PickedItem, destination: String, onBytesCopied: (Long) -> Unit): CopyResult {
        var finished = false
        var staged: NSURL? = null
        try {
            staged = loadStaged(item)
            val result = copyFileTo(staged?.path, destination, onBytesCopied)
            finished = result != CopyResult.STORAGE_FULL
            return result
        } finally {
            staged?.path?.let(StagedPicks::deleteIfStaged)
            // Cancelled counts as finished: the discarded batch never copies this item again.
            if (finished || !currentCoroutineContext().isActive) (origin as? MediaOrigin.GalleryUri)?.let { PickedItems.remove(it.uri) }
        }
    }

    private suspend fun loadStaged(item: PickedItem): NSURL? = suspendCancellableCoroutine { continuation ->
        val progress = item.provider.loadFileRepresentationForTypeIdentifier(item.typeIdentifier) { url, _ ->
            // The system deletes `url` when this callback returns, so it is moved out right here.
            val staged = url?.let(StagedPicks::stagedFile)
            if (continuation.isActive) continuation.resume(staged) else staged?.path?.let(StagedPicks::deleteIfStaged)
        }
        continuation.invokeOnCancellation { progress.cancel() }
    }

    private suspend fun copyFileTo(sourcePath: String?, destination: String, onBytesCopied: (Long) -> Unit): CopyResult {
        if (sourcePath == null || !AppFileSystem.prepareFolderFor(destination)) return CopyResult.UNREADABLE
        val target = AppFileSystem.absolutePath(destination)
        val unfinished = target + MediaPaths.UNFINISHED_SUFFIX
        var complete = false
        try {
            val reader = openForReading(sourcePath) ?: return CopyResult.UNREADABLE
            fileManager.createFileAtPath(unfinished, null, null)
            val writer = openForWriting(unfinished)
            if (writer == null) {
                closeQuietly(reader)
                // A disk with no room for even the empty file is the likeliest reason this fails.
                return if (freeBytes() < COPY_CHUNK_BYTES.toLong()) CopyResult.STORAGE_FULL else CopyResult.UNREADABLE
            }
            val result = try {
                copyChunks(reader, writer, onBytesCopied)
            } finally {
                closeQuietly(reader)
                closeQuietly(writer)
            }
            if (result != CopyResult.COPIED) return result
            complete = replace(unfinished, target)
            return if (complete) CopyResult.COPIED else CopyResult.UNREADABLE
        } finally {
            if (!complete) fileManager.removeItemAtPath(unfinished, null)
        }
    }

    // One chunk per autorelease pool: the NSData chunks of a 1 GB video would otherwise all stay alive until the thread's pool drains.
    private suspend fun copyChunks(reader: NSFileHandle, writer: NSFileHandle, onBytesCopied: (Long) -> Unit): CopyResult {
        var copied = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            var step: CopyResult? = null
            var chunkSize = 0L
            autoreleasepool {
                val (chunk, readError) = withError { reader.readDataUpToLength(COPY_CHUNK_BYTES, error = it) }
                if (chunk == null) {
                    logger.error(TAG, "Media copy read failed: ${readError?.code}")
                    step = CopyResult.UNREADABLE
                    return@autoreleasepool
                }
                chunkSize = chunk.length.toLong()
                if (chunkSize == 0L) return@autoreleasepool
                val (written, writeError) = withError { writer.writeData(chunk, error = it) }
                if (!written) {
                    logger.error(TAG, "Media copy write failed: ${writeError?.code}")
                    step = if (writeError.isOutOfSpace() || freeBytes() < COPY_CHUNK_BYTES.toLong()) CopyResult.STORAGE_FULL else CopyResult.UNREADABLE
                }
            }
            step?.let { return it }
            if (chunkSize == 0L) break
            copied += chunkSize
            onBytesCopied(copied)
        }
        val (synced, _) = withError { writer.synchronizeAndReturnError(it) }
        return if (synced) CopyResult.COPIED else CopyResult.UNREADABLE
    }

    // Replaces an existing file in one step, so nothing ever sees the target missing.
    private fun replace(from: String, to: String): Boolean =
        if (fileManager.fileExistsAtPath(to)) {
            fileManager.replaceItemAtURL(NSURL.fileURLWithPath(to), withItemAtURL = NSURL.fileURLWithPath(from), backupItemName = null, options = 0u, resultingItemURL = null, error = null)
        } else {
            fileManager.moveItemAtPath(from, toPath = to, error = null)
        }

    private fun openForReading(path: String): NSFileHandle? = withError { NSFileHandle.fileHandleForReadingFromURL(NSURL.fileURLWithPath(path), error = it) }.first

    private fun openForWriting(path: String): NSFileHandle? = withError { NSFileHandle.fileHandleForWritingToURL(NSURL.fileURLWithPath(path), error = it) }.first

    private fun closeQuietly(handle: NSFileHandle) {
        withError { handle.closeAndReturnError(it) }
    }

    private fun namesIn(folder: String): List<String> =
        fileManager.contentsOfDirectoryAtPath(AppFileSystem.absolutePath(folder), null).orEmpty().filterIsInstance<String>()

    private fun sizeAt(path: String): Long? = (fileManager.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue

    private fun isFolder(path: String): Boolean = fileManager.attributesOfItemAtPath(path, null)?.get(NSFileType) == NSFileTypeDirectory

    private fun freeBytes(): Long {
        val url = NSURL.fileURLWithPath(AppFileSystem.rootPath.takeIf { AppFileSystem.exists(it) } ?: NSHomeDirectory())
        val values = url.resourceValuesForKeys(listOf(NSURLVolumeAvailableCapacityForImportantUsageKey), error = null)
        return (values?.get(NSURLVolumeAvailableCapacityForImportantUsageKey) as? NSNumber)?.longLongValue ?: 0L
    }

    private companion object {
        const val TAG = "MediaImport"

        // Large enough that a 1 GB video takes about 4,000 reads, small enough to check for Cancel often (as on Android).
        val COPY_CHUNK_BYTES = 256UL * 1024UL
    }
}

/** The file a picker staged for [this], as a path; null for any other origin. Accepts a `file://` URL or a plain path. */
private fun MediaOrigin.pickedItem(): PickedItem? = (this as? MediaOrigin.GalleryUri)?.uri?.let(PickedItems::find)

private fun MediaOrigin.stagedPath(): String? {
    val uri = (this as? MediaOrigin.GalleryUri)?.uri ?: return null
    return if (uri.startsWith("file:")) NSURL.URLWithString(uri)?.path else uri
}

// iOS reports a full disk as a Cocoa write error (640), or a POSIX ENOSPC underneath it.
private fun NSError?.isOutOfSpace(): Boolean {
    if (this == null) return false
    val underlying = userInfo[NSUnderlyingErrorKey] as? NSError
    return code == COCOA_OUT_OF_SPACE || underlying?.code == POSIX_ENOSPC
}

private const val COCOA_OUT_OF_SPACE = 640L
private const val POSIX_ENOSPC = 28L

/** Runs an Objective-C call that reports failure through an `NSError **`, and returns its result with the error. */
private inline fun <T> withError(call: (kotlinx.cinterop.CPointer<ObjCObjectVar<NSError?>>) -> T): Pair<T, NSError?> = memScoped {
    val error = alloc<ObjCObjectVar<NSError?>>()
    val result = call(error.ptr)
    result to error.value
}
