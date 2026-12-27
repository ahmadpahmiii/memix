package app.memix.core.domain.image

import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.model.project.ImportedLook
import app.memix.core.model.project.MediaOrigin
import kotlin.uuid.Uuid
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** The names of the looks the user imported, newest first, kept on this phone. */
interface ImportedLooks {
    val looks: Flow<List<ImportedLook>>

    suspend fun save(looks: List<ImportedLook>)

    suspend fun saved(): List<ImportedLook>
}

/** The app file with the table of the imported look [filterId] names, or null for a built-in filter. */
fun importedLookPath(filterId: String): String? =
    filterId.takeIf { it.startsWith(ImportedLook.ID_PREFIX) }?.removePrefix(ImportedLook.ID_PREFIX)?.filter { it.isLetterOrDigit() || it == '-' }?.let { "$FOLDER/$it.lut" }

/** The user's own looks (L-21): `.cube` files from anywhere, shared by both editors. */
class ManageLooksUseCase(private val looks: ImportedLooks, private val files: MediaFiles, private val workDispatcher: CoroutineDispatcher) {
    fun observe(): Flow<List<ImportedLook>> = looks.looks

    /** The look in the picked file, saved and first in the list, or null when it isn't a 3D `.cube` look or can't be saved. */
    suspend fun import(origin: MediaOrigin): ImportedLook? {
        val picked = files.describe(origin) ?: return null
        if ((picked.sizeBytes ?: 0L) > MAX_FILE_BYTES) return null
        val id = Uuid.random().toString()
        val copy = "$FOLDER/$id.cube"
        try {
            // A provider that gave no size is still held to the limit.
            if (files.copy(origin, copy) { bytes -> if (bytes > MAX_FILE_BYTES) throw TooBigToCopy() } != CopyResult.COPIED) return null
            val text = files.read(copy) ?: return null
            val table = withContext(workDispatcher) { lutOfCube(text.decodeToString()) } ?: return null
            if (files.write(table.bytes, "$FOLDER/$id.lut") != CopyResult.COPIED) return null
            val name = picked.displayName?.substringBeforeLast('.')?.trim()?.take(MAX_NAME)?.ifEmpty { null } ?: id.take(4)
            return ImportedLook(ImportedLook.ID_PREFIX + id, name).also { looks.save(listOf(it) + looks.saved()) }
        } catch (e: TooBigToCopy) {
            return null
        } finally {
            withContext(NonCancellable) { files.delete(listOf(copy)) }
        }
    }

    // shortcut: the table's file (108 KB) stays, so drafts that use the look keep it; clean up unused ones if people import hundreds.
    /** Takes the look off the list. */
    suspend fun remove(id: String) = looks.save(looks.saved().filter { it.id != id })

    private companion object {
        /** A 65-point file is about 8 MB. */
        const val MAX_FILE_BYTES = 16_000_000L
        const val MAX_NAME = 40
    }
}

private class TooBigToCopy : CancellationException("The file is over the size limit")

private const val FOLDER = "looks"
