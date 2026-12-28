package app.memix.core.data.sticker

import app.memix.core.data.sound.SoundFileSource
import app.memix.core.data.sound.SoundFileUnavailableException
import app.memix.core.data.withStallWatch
import app.memix.core.domain.Logger
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.sticker.CatalogStickerFile
import app.memix.core.domain.sticker.StickerDownloads
import app.memix.core.domain.sticker.StickerFileFacts
import app.memix.core.domain.sticker.refusal
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Fetches the files of online stickers into `sticker-downloads/`, each once while the app runs; what the last run left there is deleted first. Only a file that really
 * is a GIF, WebP or PNG the editors can play is kept, named by what it is.
 *
 * shortcut: a preview is fetched again after a restart; keep the files of the community shelf between runs if the server's traffic ever costs money.
 */
internal class FileStickerDownloads(
    private val source: SoundFileSource,
    private val mediaFiles: MediaFiles,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : StickerDownloads {
    private val mutex = Mutex()
    private val ready = HashMap<String, String>()
    private var isEmptied = false

    override suspend fun fileOf(url: String): CatalogStickerFile = withContext(ioDispatcher) {
        val known = mutex.withLock {
            if (!isEmptied) mediaFiles.deleteFolder(FOLDER)
            isEmptied = true
            ready[url]
        }
        if (known != null) return@withContext CatalogStickerFile.Ready(known)
        val bytes = try {
            withStallWatch(STALL_TIME) { sawBytes -> source.fetch(url, MAX_BYTES) { received, _ -> sawBytes(received) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SoundFileUnavailableException) {
            return@withContext CatalogStickerFile.Failed
        } catch (e: Exception) {
            // The class only: a message can hold the address.
            logger.debug(TAG, "A sticker didn't arrive: ${e::class.simpleName}")
            return@withContext CatalogStickerFile.Offline
        }
        keep(url, bytes)
    }

    private suspend fun keep(url: String, bytes: ByteArray): CatalogStickerFile {
        val facts = StickerFileFacts.read(bytes)?.takeIf { it.refusal() == null } ?: return CatalogStickerFile.Failed
        val path = "$FOLDER/${Uuid.random()}.${facts.format.extension}"
        if (mediaFiles.write(bytes, path) != CopyResult.COPIED) return CatalogStickerFile.Failed
        mutex.withLock { ready[url] = path }
        return CatalogStickerFile.Ready(path)
    }

    private companion object {
        const val TAG = "StickerDownloads"
        const val FOLDER = "sticker-downloads"

        /** The catalog takes 2 MB at most; a GIF service's biggest is a little more. */
        const val MAX_BYTES = 6_000_000L
        val STALL_TIME = 15.seconds
    }
}
