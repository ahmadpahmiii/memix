package app.memix.platform.services

import app.memix.core.domain.Logger
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.sticker.CatalogSticker
import app.memix.core.domain.sticker.CatalogStickerFile
import app.memix.core.domain.sticker.CatalogStickerPack
import app.memix.core.domain.sticker.CatalogStickerSource
import app.memix.core.model.catalog.LocalizedText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import memix.platform.services.generated.resources.Res

/**
 * The moving stickers bundled with the app (L-29): the files and the manifest that `content/moving-stickers/build.mjs` writes into this module's Compose resources. A
 * sticker's file is written to `moving-stickers/` in the app's files the first time in a run that a tile or a project asks for it.
 */
internal class BundledStickers(private val mediaFiles: MediaFiles, private val logger: Logger, private val ioDispatcher: CoroutineDispatcher) : CatalogStickerSource {
    private val mutex = Mutex()
    private var packs: List<CatalogStickerPack>? = null
    private val written = HashSet<String>()

    override suspend fun packs(): List<CatalogStickerPack> = mutex.withLock {
        packs ?: orNull("The bundled stickers can't be read") {
            val manifest = json.decodeFromString(Manifest.serializer(), Res.readBytes("$BUNDLE/manifest.json").decodeToString())
            manifest.packs.map { pack -> CatalogStickerPack(pack.id, LocalizedText(pack.title), pack.credit, pack.stickers.map { CatalogSticker(it.id, animated = it.delaysMs.size > 1) }) }
        }?.also { packs = it } ?: emptyList()
    }

    override suspend fun fileOf(packId: String, stickerId: String): CatalogStickerFile {
        val path = "$FOLDER/$stickerId.webp"
        val ready = mutex.withLock {
            val isThere = path in written || orNull("Couldn't write $path") { mediaFiles.write(Res.readBytes("$BUNDLE/$stickerId.webp"), path) == CopyResult.COPIED } == true
            if (isThere) written += path
            isThere
        }
        return if (ready) CatalogStickerFile.Ready(path) else CatalogStickerFile.Failed
    }

    private suspend fun <T> orNull(problem: String, block: suspend () -> T): T? = withContext(ioDispatcher) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, problem, e)
            null
        }
    }

    @Serializable
    private class Manifest(val packs: List<Pack>)

    @Serializable
    private class Pack(val id: String, val title: Map<String, String>, val credit: String? = null, val stickers: List<Sticker>)

    @Serializable
    private class Sticker(val id: String, val delaysMs: List<Int> = emptyList())

    private companion object {
        const val TAG = "Stickers"
        const val BUNDLE = "files/moving-stickers"
        const val FOLDER = "moving-stickers"
        val json = Json { ignoreUnknownKeys = true }
    }
}
